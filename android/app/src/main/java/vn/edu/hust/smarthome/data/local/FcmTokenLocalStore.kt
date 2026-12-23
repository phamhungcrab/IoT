package vn.edu.hust.smarthome.data.local

import android.content.Context
import android.content.SharedPreferences
import java.util.UUID

interface FcmTokenLocalStore {
    fun getOrCreateDeviceIdentifier(): String
    fun currentToken(): String?
    fun saveToken(token: String)
    fun lastSyncedSignature(): String?
    fun markSynced(signature: String)
    fun clearSyncedState()
}

class SharedPrefsFcmTokenStore(
    context: Context
) : FcmTokenLocalStore {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    override fun getOrCreateDeviceIdentifier(): String {
        val existing = prefs.getString(KEY_DEVICE_IDENTIFIER, null)?.trim()
        if (!existing.isNullOrEmpty()) return existing
        val generated = "android-${UUID.randomUUID()}"
        prefs.edit().putString(KEY_DEVICE_IDENTIFIER, generated).apply()
        return generated
    }

    override fun currentToken(): String? =
        prefs.getString(KEY_CACHED_TOKEN, null)?.trim()?.takeIf { it.isNotEmpty() }

    override fun saveToken(token: String) {
        val clean = token.trim()
        if (clean.isEmpty()) return
        prefs.edit().putString(KEY_CACHED_TOKEN, clean).apply()
    }

    override fun lastSyncedSignature(): String? =
        prefs.getString(KEY_SYNCED_SIGNATURE, null)?.trim()?.takeIf { it.isNotEmpty() }

    override fun markSynced(signature: String) {
        prefs.edit().putString(KEY_SYNCED_SIGNATURE, signature).apply()
    }

    override fun clearSyncedState() {
        prefs.edit().remove(KEY_SYNCED_SIGNATURE).apply()
    }

    private companion object {
        const val PREFS_NAME = "smarthome_fcm_token_prefs"
        const val KEY_DEVICE_IDENTIFIER = "device_identifier"
        const val KEY_CACHED_TOKEN = "cached_fcm_token"
        const val KEY_SYNCED_SIGNATURE = "synced_signature"
    }
}
