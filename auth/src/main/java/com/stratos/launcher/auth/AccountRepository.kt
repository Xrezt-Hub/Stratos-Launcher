package com.stratos.launcher.auth

import com.stratos.launcher.auth.api.MicrosoftMinecraftAuthClient
import com.stratos.launcher.auth.model.AuthResult
import com.stratos.launcher.auth.model.DeviceCodeResponse
import com.stratos.launcher.auth.model.MinecraftCape
import com.stratos.launcher.auth.model.StoredTokenBundle
import com.stratos.launcher.auth.storage.SecureTokenStorage
import com.stratos.launcher.core.db.AccountDao
import com.stratos.launcher.core.db.AccountEntity
import com.stratos.launcher.core.logging.LogBuffer
import com.stratos.launcher.core.model.LogLevel
import com.stratos.launcher.core.model.MinecraftAccount
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AccountRepository @Inject constructor(
    private val authClient: MicrosoftMinecraftAuthClient,
    private val tokenStorage: SecureTokenStorage,
    private val accountDao: AccountDao,
    private val logBuffer: LogBuffer
) {
    val accountsFlow: Flow<List<MinecraftAccount>> =
        accountDao.observeAll().map { list -> list.map { it.toDomain() } }

    val activeAccountFlow: Flow<MinecraftAccount?> =
        accountDao.observeActive().map { it?.toDomain() }

    suspend fun startDeviceCodeSignIn(): DeviceCodeResponse {
        logBuffer.append(LogLevel.INFO, "Auth", "Requesting Microsoft OAuth 2.0 device code")
        return authClient.requestDeviceCode()
    }

    suspend fun completeDeviceCodeSignIn(deviceCode: DeviceCodeResponse): AuthResult {
        val deadlineMs = System.currentTimeMillis() + (deviceCode.expiresInSec * 1000L)
        val pollIntervalMs = (deviceCode.intervalSec.coerceAtLeast(3)) * 1000L

        while (System.currentTimeMillis() < deadlineMs) {
            delay(pollIntervalMs)
            val tokenResp = runCatching { authClient.pollDeviceToken(deviceCode.deviceCode) }
                .getOrElse { return AuthResult.Failure("Network error while polling Microsoft sign-in: ${it.message}") }

            when (tokenResp.error) {
                null -> {
                    if (tokenResp.accessToken.isNotBlank()) {
                        return exchangeAndPersistTokens(
                            msaAccessToken = tokenResp.accessToken,
                            msaRefreshToken = tokenResp.refreshToken
                        )
                    }
                }
                "authorization_pending" -> continue
                "slow_down" -> {
                    delay(pollIntervalMs)
                    continue
                }
                "expired_token" -> return AuthResult.Failure("Device code expired. Start sign-in again.")
                "access_denied" -> return AuthResult.Failure("Sign-in cancelled in browser.")
                else -> return AuthResult.Failure(tokenResp.errorDescription ?: tokenResp.error)
            }
        }
        return AuthResult.Failure("Sign-in timed out before authorization completed.")
    }

    suspend fun ensureFreshSession(allowOfflineOwnerFallback: Boolean = false): AuthResult {
        val active = accountDao.getActive()?.toDomain()
            ?: return AuthResult.Failure("No account signed in. Sign in with Microsoft or start Official Demo Mode.")

        if (active.isDemoOnly && !active.ownsGame) {
            return AuthResult.Authenticated(
                uuid = active.uuid,
                username = active.username,
                accessToken = "0",
                ownsGame = false,
                isDemoOnly = true
            )
        }

        val bundle = tokenStorage.readTokens(active.uuid)
            ?: return AuthResult.Failure("Stored credentials missing. Please sign in again.")

        val now = System.currentTimeMillis()
        val bufferMs = 5 * 60 * 1000L
        if (bundle.mcAccessToken.isNotBlank() && now + bufferMs < bundle.mcExpiresAtEpochMs) {
            return AuthResult.Authenticated(
                uuid = active.uuid,
                username = active.username,
                accessToken = bundle.mcAccessToken,
                ownsGame = active.ownsGame,
                isDemoOnly = active.isDemoOnly
            )
        }

        return runCatching {
            logBuffer.append(LogLevel.INFO, "Auth", "Refreshing Microsoft session for ${active.username}")
            val refreshed = authClient.refreshMsaToken(bundle.msaRefreshToken)
            exchangeAndPersistTokens(
                msaAccessToken = refreshed.accessToken,
                msaRefreshToken = refreshed.refreshToken.ifBlank { bundle.msaRefreshToken }
            )
        }.getOrElse { error ->
            if (allowOfflineOwnerFallback && active.ownsGame) {
                logBuffer.append(LogLevel.WARN, "Auth", "Offline fallback allowed for verified owner ${active.username}: ${error.message}")
                AuthResult.Authenticated(
                    uuid = active.uuid,
                    username = active.username,
                    accessToken = bundle.mcAccessToken.ifBlank { "0" },
                    ownsGame = true,
                    isDemoOnly = false
                )
            } else {
                AuthResult.Failure("Could not refresh Microsoft session: ${error.message}")
            }
        }
    }

    suspend fun createOfficialDemoAccount(): MinecraftAccount {
        val demoUuid = UUID.nameUUIDFromBytes("StratosDemoPlayer".toByteArray()).toString().replace("-", "")
        val account = MinecraftAccount(
            uuid = demoUuid,
            username = "DemoPlayer",
            ownsGame = false,
            isDemoOnly = true,
            isActive = true,
            lastRefreshedEpochMs = System.currentTimeMillis()
        )
        accountDao.clearActiveFlags()
        accountDao.upsert(AccountEntity.fromDomain(account))
        logBuffer.append(LogLevel.INFO, "Auth", "Activated official Minecraft Demo session")
        return account
    }

    suspend fun setActiveAccount(uuid: String) {
        accountDao.setActiveAccount(uuid)
    }

    suspend fun removeAccount(uuid: String) {
        tokenStorage.deleteTokens(uuid)
        accountDao.deleteByUuid(uuid)
    }

    suspend fun fetchCapesForActive(): List<MinecraftCape> {
        val session = ensureFreshSession()
        if (session !is AuthResult.Authenticated || !session.ownsGame) return emptyList()
        return runCatching { authClient.fetchProfile(session.accessToken)?.capes.orEmpty() }
            .getOrDefault(emptyList())
    }

    suspend fun uploadSkinForActive(skinFile: File, slimModel: Boolean): Result<MinecraftAccount> = runCatching {
        val session = ensureFreshSession()
        require(session is AuthResult.Authenticated && session.ownsGame) {
            "A verified Minecraft: Java Edition account is required to change skins."
        }
        val profile = authClient.uploadSkin(
            mcAccessToken = session.accessToken,
            skinFile = skinFile,
            variant = if (slimModel) "slim" else "classic"
        )
        val activeSkin = profile.skins.firstOrNull { it.state.equals("ACTIVE", ignoreCase = true) }
        val activeCape = profile.capes.firstOrNull { it.state.equals("ACTIVE", ignoreCase = true) }
        val existing = accountDao.getByUuid(profile.id)?.toDomain()
        val updated = (existing ?: MinecraftAccount(
            uuid = profile.id,
            username = profile.name,
            ownsGame = true,
            isDemoOnly = false,
            isActive = true
        )).copy(
            skinUrl = activeSkin?.url,
            skinModel = activeSkin?.variant ?: if (slimModel) "SLIM" else "CLASSIC",
            capeUrl = activeCape?.url,
            activeCapeId = activeCape?.id,
            lastRefreshedEpochMs = System.currentTimeMillis()
        )
        accountDao.upsert(AccountEntity.fromDomain(updated))
        updated
    }

    suspend fun selectCapeForActive(capeId: String?): Result<MinecraftAccount> = runCatching {
        val session = ensureFreshSession()
        require(session is AuthResult.Authenticated && session.ownsGame) {
            "A verified Minecraft: Java Edition account is required to change capes."
        }
        val profile = authClient.setActiveCape(session.accessToken, capeId)
        val activeCape = profile.capes.firstOrNull { it.state.equals("ACTIVE", ignoreCase = true) }
        val existing = accountDao.getByUuid(profile.id)?.toDomain()
            ?: error("Active account not found in database")
        val updated = existing.copy(
            capeUrl = activeCape?.url,
            activeCapeId = activeCape?.id,
            lastRefreshedEpochMs = System.currentTimeMillis()
        )
        accountDao.upsert(AccountEntity.fromDomain(updated))
        updated
    }

    private suspend fun exchangeAndPersistTokens(
        msaAccessToken: String,
        msaRefreshToken: String
    ): AuthResult = runCatching {
        val xbl = authClient.authenticateXboxLive(msaAccessToken)
        val uhs = xbl.displayClaims.xui.firstOrNull()?.uhs
            ?: return AuthResult.Failure("Xbox Live response missing user hash (uhs).")

        val xsts = authClient.authorizeXsts(xbl.token)
        val xstsUhs = xsts.displayClaims.xui.firstOrNull()?.uhs ?: uhs

        val mcLogin = authClient.loginMinecraftWithXbox(xstsUhs, xsts.token)
        val ownsGame = authClient.verifyOwnership(mcLogin.accessToken)
        val profile = authClient.fetchProfile(mcLogin.accessToken)

        val uuid = profile?.id ?: UUID.nameUUIDFromBytes("demo-$xstsUhs".toByteArray()).toString().replace("-", "")
        val username = profile?.name ?: "DemoPlayer"
        val isDemo = !ownsGame || profile == null

        val activeSkin = profile?.skins?.firstOrNull { it.state.equals("ACTIVE", ignoreCase = true) }
        val activeCape = profile?.capes?.firstOrNull { it.state.equals("ACTIVE", ignoreCase = true) }

        val account = MinecraftAccount(
            uuid = uuid,
            username = username,
            ownsGame = ownsGame && profile != null,
            isDemoOnly = isDemo,
            skinUrl = activeSkin?.url,
            skinModel = activeSkin?.variant ?: "CLASSIC",
            capeUrl = activeCape?.url,
            activeCapeId = activeCape?.id,
            isActive = true,
            lastRefreshedEpochMs = System.currentTimeMillis()
        )

        tokenStorage.saveTokens(
            StoredTokenBundle(
                uuid = uuid,
                msaRefreshToken = msaRefreshToken,
                mcAccessToken = mcLogin.accessToken,
                mcExpiresAtEpochMs = System.currentTimeMillis() + (mcLogin.expiresIn * 1000L),
                xboxUserHash = xstsUhs
            )
        )

        accountDao.clearActiveFlags()
        accountDao.upsert(AccountEntity.fromDomain(account))

        logBuffer.append(
            LogLevel.INFO,
            "Auth",
            "Signed in as $username (ownsGame=${account.ownsGame}, demo=${account.isDemoOnly})"
        )

        AuthResult.Authenticated(
            uuid = uuid,
            username = username,
            accessToken = mcLogin.accessToken,
            ownsGame = account.ownsGame,
            isDemoOnly = account.isDemoOnly
        )
    }.getOrElse { error ->
        logBuffer.append(LogLevel.ERROR, "Auth", "Authentication chain failed: ${error.message}")
        AuthResult.Failure(error.message ?: "Authentication failed")
    }
}
