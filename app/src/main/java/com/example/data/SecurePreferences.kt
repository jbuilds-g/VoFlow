package com.example.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * SecurePreferences manages application configuration using encrypted preferences.
 */
class SecurePreferences(context: Context) {

    private val fallback = context.getSharedPreferences("auravoice_prefs_fallback", Context.MODE_PRIVATE)
    private val secure: SharedPreferences? = try {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        EncryptedSharedPreferences.create(
            context,
            "auravoice_secure_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (e: Exception) {
        null
    }
    private val prefs = secure ?: fallback

    init {
        synchronized(credentialLock) {
            val legacyKey = fallback.getString(KEY_API_KEY, null)
            if (legacyKey != null && secure != null) {
                // Keep the encrypted value when both stores contain a credential.
                val migrated = try {
                    !secure.getString(KEY_API_KEY, null).isNullOrBlank() ||
                        secure.edit().putString(KEY_API_KEY, legacyKey).commit()
                } catch (_: Exception) {
                    false
                }
                if (migrated) {
                    fallback.edit().remove(KEY_API_KEY).commit()
                }
            }
        }
    }

    companion object {
        private val credentialLock = Any()
        private const val KEY_API_KEY = "gemini_api_key"
        private const val KEY_OVERLAY_ACTIVE = "overlay_active"
        private const val KEY_TRANSCRIPTION_MODE = "transcription_mode"
        private const val KEY_HAPTIC_FEEDBACK = "haptic_feedback"
        private const val KEY_SELECTED_MODEL = "selected_model"
        private const val KEY_EXPERIMENTAL_OPUS = "experimental_opus_enabled"
    }

    fun getApiKey(): String = try {
        secure?.getString(KEY_API_KEY, "").orEmpty()
    } catch (_: Exception) {
        ""
    }

    fun hasValidApiKey(): Boolean = getApiKey().isNotBlank()

    fun setApiKey(key: String): Boolean = synchronized(credentialLock) {
        try {
            secure?.edit()?.putString(KEY_API_KEY, key.trim())?.commit() == true
        } catch (_: Exception) {
            false
        }
    }

    fun clearApiKey() {
        synchronized(credentialLock) {
            fallback.edit().remove(KEY_API_KEY).commit()
            secure?.edit()?.remove(KEY_API_KEY)?.commit()
        }
    }

    fun isOverlayActive(): Boolean = prefs.getBoolean(KEY_OVERLAY_ACTIVE, false)

    fun setOverlayActive(active: Boolean) {
        prefs.edit().putBoolean(KEY_OVERLAY_ACTIVE, active).apply()
    }

    fun privateMode() = prefs.getBoolean("private_mode", false)
    fun setPrivateMode(enabled: Boolean) = prefs.edit().putBoolean("private_mode", enabled).apply()
    fun vocabulary() = runCatching { secure?.getString("vocabulary", "").orEmpty() }.getOrDefault("")
    fun setVocabulary(words: String): Boolean {
        val store = secure ?: return false
        return runCatching { store.edit().putString("vocabulary", words.take(1000)).apply() }.isSuccess
    }

    fun getTranscriptionMode(): String = prefs.getString(KEY_TRANSCRIPTION_MODE, "smart") ?: "smart"

    fun setTranscriptionMode(mode: String) {
        prefs.edit().putString(KEY_TRANSCRIPTION_MODE, mode).apply()
    }

    fun isHapticEnabled(): Boolean = prefs.getBoolean(KEY_HAPTIC_FEEDBACK, true)

    fun setHapticEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HAPTIC_FEEDBACK, enabled).apply()
    }

    fun getSelectedModel(): String {
        val stored = prefs.getString(KEY_SELECTED_MODEL, GeminiApiClient.DEFAULT_MODEL) ?: GeminiApiClient.DEFAULT_MODEL
        return if (stored == "auto") GeminiApiClient.DEFAULT_MODEL else stored.removePrefix("models/")
    }

    fun setSelectedModel(model: String) {
        prefs.edit().putString(KEY_SELECTED_MODEL, model).apply()
    }

    fun isExperimentalOpusEnabled(): Boolean =
        prefs.getBoolean(KEY_EXPERIMENTAL_OPUS, false)

    fun setExperimentalOpusEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_EXPERIMENTAL_OPUS, enabled).apply()
    }
}
