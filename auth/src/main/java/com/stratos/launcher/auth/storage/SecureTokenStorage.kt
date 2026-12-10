package com.stratos.launcher.auth.storage

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.stratos.launcher.auth.model.StoredTokenBundle
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SecureTokenStorage @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json
) {
    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        EncryptedSharedPreferences.create(
            context,
            "stratos_secure_tokens",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun saveTokens(bundle: StoredTokenBundle) {
        prefs.edit()
            .putString(keyFor(bundle.uuid), json.encodeToString(bundle))
            .apply()
    }

    fun readTokens(uuid: String): StoredTokenBundle? {
        val raw = prefs.getString(keyFor(uuid), null) ?: return null
        return runCatching { json.decodeFromString<StoredTokenBundle>(raw) }.getOrNull()
    }

    fun deleteTokens(uuid: String) {
        prefs.edit().remove(keyFor(uuid)).apply()
    }

    private fun keyFor(uuid: String): String = "token_bundle_$uuid"
}
