package com.stratos.launcher.auth.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class DeviceCodeResponse(
    @SerialName("user_code") val userCode: String,
    @SerialName("device_code") val deviceCode: String,
    @SerialName("verification_uri") val verificationUri: String,
    @SerialName("expires_in") val expiresInSec: Int = 900,
    @SerialName("interval") val intervalSec: Int = 5,
    val message: String = ""
)

@Serializable
data class MsaTokenResponse(
    @SerialName("access_token") val accessToken: String = "",
    @SerialName("refresh_token") val refreshToken: String = "",
    @SerialName("expires_in") val expiresIn: Long = 3600L,
    val error: String? = null,
    @SerialName("error_description") val errorDescription: String? = null
)

@Serializable
data class XboxAuthResponse(
    @SerialName("Token") val token: String,
    @SerialName("DisplayClaims") val displayClaims: XboxDisplayClaims
)

@Serializable
data class XboxDisplayClaims(
    val xui: List<XboxXuiClaim> = emptyList()
)

@Serializable
data class XboxXuiClaim(
    val uhs: String
)

@Serializable
data class XstsErrorResponse(
    @SerialName("XErr") val xErr: Long = 0L,
    @SerialName("Message") val message: String = ""
)

@Serializable
data class MinecraftLoginResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("expires_in") val expiresIn: Long = 86400L
)

@Serializable
data class EntitlementsResponse(
    val items: List<EntitlementItem> = emptyList()
)

@Serializable
data class EntitlementItem(
    val name: String,
    val signature: String = ""
)

@Serializable
data class MinecraftProfileResponse(
    val id: String,
    val name: String,
    val skins: List<MinecraftSkin> = emptyList(),
    val capes: List<MinecraftCape> = emptyList()
)

@Serializable
data class MinecraftSkin(
    val id: String,
    val state: String,
    val url: String,
    val variant: String = "CLASSIC"
)

@Serializable
data class MinecraftCape(
    val id: String,
    val state: String,
    val url: String,
    val alias: String = ""
)

@Serializable
data class StoredTokenBundle(
    val uuid: String,
    val msaRefreshToken: String,
    val mcAccessToken: String,
    val mcExpiresAtEpochMs: Long,
    val xboxUserHash: String
)

sealed interface AuthResult {
    data class Authenticated(
        val uuid: String,
        val username: String,
        val accessToken: String,
        val ownsGame: Boolean,
        val isDemoOnly: Boolean
    ) : AuthResult

    data class Failure(val reason: String) : AuthResult
}
