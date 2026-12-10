package com.stratos.launcher.auth.api

import com.stratos.launcher.auth.BuildConfig
import com.stratos.launcher.auth.model.DeviceCodeResponse
import com.stratos.launcher.auth.model.EntitlementsResponse
import com.stratos.launcher.auth.model.MinecraftLoginResponse
import com.stratos.launcher.auth.model.MinecraftProfileResponse
import com.stratos.launcher.auth.model.MsaTokenResponse
import com.stratos.launcher.auth.model.XboxAuthResponse
import com.stratos.launcher.auth.model.XstsErrorResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MicrosoftMinecraftAuthClient @Inject constructor(
    private val httpClient: OkHttpClient,
    private val json: Json
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val clientId: String = BuildConfig.MSA_CLIENT_ID

    suspend fun requestDeviceCode(): DeviceCodeResponse = withContext(Dispatchers.IO) {
        val form = FormBody.Builder()
            .add("client_id", clientId)
            .add("scope", "XboxLive.signin offline_access")
            .build()

        val request = Request.Builder()
            .url("https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode")
            .post(form)
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Microsoft device-code request failed (${response.code}): $body")
            }
            json.decodeFromString<DeviceCodeResponse>(body)
        }
    }

    suspend fun pollDeviceToken(deviceCode: String): MsaTokenResponse = withContext(Dispatchers.IO) {
        val form = FormBody.Builder()
            .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
            .add("client_id", clientId)
            .add("device_code", deviceCode)
            .build()

        val request = Request.Builder()
            .url("https://login.microsoftonline.com/consumers/oauth2/v2.0/token")
            .post(form)
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            json.decodeFromString<MsaTokenResponse>(body)
        }
    }

    suspend fun refreshMsaToken(refreshToken: String): MsaTokenResponse = withContext(Dispatchers.IO) {
        val form = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("client_id", clientId)
            .add("refresh_token", refreshToken)
            .add("scope", "XboxLive.signin offline_access")
            .build()

        val request = Request.Builder()
            .url("https://login.microsoftonline.com/consumers/oauth2/v2.0/token")
            .post(form)
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Failed to refresh Microsoft token (${response.code}): $body")
            }
            json.decodeFromString<MsaTokenResponse>(body)
        }
    }

    suspend fun authenticateXboxLive(msaAccessToken: String): XboxAuthResponse = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("Properties", buildJsonObject {
                put("AuthMethod", "RPS")
                put("SiteName", "user.auth.xboxlive.com")
                put("RpsTicket", "d=$msaAccessToken")
            })
            put("RelyingParty", "http://auth.xboxlive.com")
            put("TokenType", "JWT")
        }.toString()

        val request = Request.Builder()
            .url("https://user.auth.xboxlive.com/user/authenticate")
            .header("Accept", "application/json")
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Xbox Live authentication failed (${response.code}): $body")
            }
            json.decodeFromString<XboxAuthResponse>(body)
        }
    }

    suspend fun authorizeXsts(xblToken: String): XboxAuthResponse = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("Properties", buildJsonObject {
                put("SandboxId", "RETAIL")
                put("UserTokens", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive(xblToken)) })
            })
            put("RelyingParty", "rp://api.minecraftservices.com/")
            put("TokenType", "JWT")
        }.toString()

        val request = Request.Builder()
            .url("https://xsts.auth.xboxlive.com/xsts/authorize")
            .header("Accept", "application/json")
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val parsed = runCatching { json.decodeFromString<XstsErrorResponse>(body) }.getOrNull()
                val friendly = when (parsed?.xErr) {
                    2148916233L -> "This Microsoft account does not have an Xbox profile yet. Sign in at xbox.com once to create a gamertag."
                    2148916235L -> "Xbox Live is not available in your region."
                    2148916236L, 2148916237L -> "Account requires adult verification on Xbox Live."
                    2148916238L -> "Child accounts must be added to a Microsoft Family group by an adult before signing in."
                    else -> "XSTS authorization failed (${response.code}): ${parsed?.message ?: body}"
                }
                throw IOException(friendly)
            }
            json.decodeFromString<XboxAuthResponse>(body)
        }
    }

    suspend fun loginMinecraftWithXbox(uhs: String, xstsToken: String): MinecraftLoginResponse = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("identityToken", "XBL3.0 x=$uhs;$xstsToken")
        }.toString()

        val request = Request.Builder()
            .url("https://api.minecraftservices.com/authentication/login_with_xbox")
            .header("Accept", "application/json")
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Minecraft services login failed (${response.code}): $body")
            }
            json.decodeFromString<MinecraftLoginResponse>(body)
        }
    }

    suspend fun verifyOwnership(mcAccessToken: String): Boolean = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://api.minecraftservices.com/entitlements/mcstore")
            .header("Authorization", "Bearer $mcAccessToken")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@withContext false
            val body = response.body?.string().orEmpty()
            val entitlements = runCatching { json.decodeFromString<EntitlementsResponse>(body) }.getOrNull()
            entitlements?.items?.any {
                it.name.equals("game_minecraft", ignoreCase = true) ||
                    it.name.equals("product_minecraft", ignoreCase = true)
            } == true
        }
    }

    suspend fun fetchProfile(mcAccessToken: String): MinecraftProfileResponse? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://api.minecraftservices.com/minecraft/profile")
            .header("Authorization", "Bearer $mcAccessToken")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (response.code == 404) return@withContext null
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Failed to fetch Minecraft profile (${response.code}): $body")
            }
            json.decodeFromString<MinecraftProfileResponse>(body)
        }
    }

    suspend fun uploadSkin(mcAccessToken: String, skinFile: File, variant: String): MinecraftProfileResponse =
        withContext(Dispatchers.IO) {
            val multipart = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("variant", variant.lowercase())
                .addFormDataPart(
                    "file",
                    skinFile.name,
                    skinFile.asRequestBody("image/png".toMediaType())
                )
                .build()

            val request = Request.Builder()
                .url("https://api.minecraftservices.com/minecraft/profile/skins")
                .header("Authorization", "Bearer $mcAccessToken")
                .post(multipart)
                .build()

            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IOException("Skin upload failed (${response.code}): $body")
                }
                json.decodeFromString<MinecraftProfileResponse>(body)
            }
        }

    suspend fun setActiveCape(mcAccessToken: String, capeId: String?): MinecraftProfileResponse =
        withContext(Dispatchers.IO) {
            val requestBuilder = Request.Builder()
                .url("https://api.minecraftservices.com/minecraft/profile/capes/active")
                .header("Authorization", "Bearer $mcAccessToken")

            val request = if (capeId.isNullOrBlank()) {
                requestBuilder.delete().build()
            } else {
                val payload = buildJsonObject { put("capeId", capeId) }.toString()
                requestBuilder.put(payload.toRequestBody(jsonMediaType)).build()
            }

            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IOException("Cape update failed (${response.code}): $body")
                }
                json.decodeFromString<MinecraftProfileResponse>(body)
            }
        }
}
