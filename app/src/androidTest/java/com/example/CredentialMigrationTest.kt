package com.example

import android.content.Context
import android.content.ContextWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.SecurePreferences
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CredentialMigrationTest {
    private fun testContext(failSecureStore: Boolean = false): Context {
        // Isolate preference files while using the device's real Android Keystore.
        return object : ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext) {
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String, mode: Int): android.content.SharedPreferences {
                if (failSecureStore && name == "auravoice_secure_prefs") error("Unavailable")
                return baseContext.getSharedPreferences("migration_test_$name", mode)
            }
        }
    }

    @Test fun unavailableSecureStoreRefusesNewCredentials() {
        val context = testContext(failSecureStore = true)
        val fallback = context.getSharedPreferences("auravoice_prefs_fallback", Context.MODE_PRIVATE)
        fallback.edit().remove("gemini_api_key").commit()
        val prefs = SecurePreferences(context)
        assertFalse(prefs.setApiKey("dummy"))
        assertFalse(fallback.contains("gemini_api_key"))
        assertFalse(prefs.hasValidApiKey())
    }

    @Test fun migratesLegacyKeyAndPrefersExistingEncryptedKey() {
        val context = testContext()
        val legacy = context.getSharedPreferences("auravoice_prefs_fallback", Context.MODE_PRIVATE)
        val prefs = SecurePreferences(context)
        prefs.clearApiKey()
        try {
            assertTrue(legacy.edit().putString("gemini_api_key", "legacy-value").commit())
            val migrated = SecurePreferences(context)
            assertEquals("legacy-value", migrated.getApiKey())
            assertFalse(legacy.contains("gemini_api_key"))
            assertTrue(migrated.setApiKey("new-value"))
            assertTrue(legacy.edit().putString("gemini_api_key", "stale-value").commit())
            assertEquals("new-value", SecurePreferences(context).getApiKey())
            assertFalse(legacy.contains("gemini_api_key"))
        } finally {
            prefs.clearApiKey()
        }
    }
}
