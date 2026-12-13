package com.jarvis.assistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyStore
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class SecretStoreInstrumentedTest {
    @Test
    fun encryptsCredentialWithAndroidKeystoreAndDecryptsAcrossInstances() {
        val credential = "jarvis-device-test-secret-7f3a"
        val encrypted = SecretStore().encrypt(credential)

        assertNotEquals("Credential must not be stored as plaintext", credential, encrypted)
        assertTrue("Encrypted value must carry the version marker", encrypted.startsWith(SecretStore.PREFIX))

        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        assertNotNull("Credential key must exist in Android Keystore", keyStore.getKey(SecretStore.KEY_ALIAS, null))
        assertEquals(credential, SecretStore().decrypt(encrypted))
    }

    @Test
    fun legacyPlaintextCredentialRemainsReadableForMigration() {
        val legacy = "legacy-provider-token"
        assertEquals(legacy, SecretStore().decrypt(legacy))
    }

    @Test
    fun unreadableEncryptedCredentialsDoNotCrashSettingsOrEraseOtherProfiles() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferenceName = "jarvis_p3_corrupt_${UUID.randomUUID()}"
        val prefs = context.getSharedPreferences(preferenceName, android.content.Context.MODE_PRIVATE)
        try {
            val profile = JSONObject()
                .put("id", "corrupt-test-profile")
                .put("name", "Groq")
                .put("provider", "groq")
                .put("base", "https://api.groq.com/openai/v1")
                .put("key", SecretStore.PREFIX + "not-valid-base64")
                .put("model", "llama-3.3-70b-versatile")
            prefs.edit()
                .putString("profiles", JSONArray().put(profile).toString())
                .putString("tts_openai_key", SecretStore.PREFIX + "broken-voice")
                .putString("runtime_key", SecretStore.PREFIX + "broken-runtime")
                .commit()

            val settings = Settings(context, preferenceName)
            assertEquals("", settings.profiles().single().apiKey)
            assertEquals("", settings.cloudVoice("openai").apiKey)
            assertEquals("", settings.runtimeApiKey)
            assertTrue(prefs.getString("profiles", "")!!.contains(SecretStore.PREFIX))
        } finally {
            prefs.edit().clear().commit()
            context.deleteSharedPreferences(preferenceName)
        }
    }

    @Test
    fun settingsMigrateLegacyModelProviderVoiceAndRuntimeCredentialsInIsolatedPreferences() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferenceName = "jarvis_p3_migration_${UUID.randomUUID()}"
        val prefs = context.getSharedPreferences(preferenceName, android.content.Context.MODE_PRIVATE)
        val profileCredential = "legacy-profile-token"
        val providerCredential = "legacy-provider-token"
        val voiceCredential = "legacy-voice-token"
        val runtimeCredential = "legacy-runtime-token"
        try {
            prefs.edit().clear().commit()
            val profile = JSONObject()
                .put("id", "migration-test-profile")
                .put("name", "Groq")
                .put("provider", "groq")
                .put("base", "https://api.groq.com/openai/v1")
                .put("key", profileCredential)
                .put("model", "llama-3.3-70b-versatile")
                .put("effort", "medium")
            prefs.edit()
                .putString("profiles", JSONArray().put(profile).toString())
                .putString("p.groq.key", providerCredential)
                .putString("p.groq.model", "llama-3.3-70b-versatile")
                .putString("provider", "groq")
                .putString("tts_openai_key", voiceCredential)
                .putString("runtime_key", runtimeCredential)
                .commit()

            val settings = Settings(context, preferenceName)
            val migrated = settings.profiles()
            assertEquals(profileCredential, migrated.single().apiKey)
            val storedProfile = JSONArray(prefs.getString("profiles", "[]")).getJSONObject(0)
            assertTrue(storedProfile.getString("key").startsWith(SecretStore.PREFIX))
            assertNotEquals(profileCredential, storedProfile.getString("key"))

            val voice = settings.cloudVoice("openai")
            assertEquals(voiceCredential, voice.apiKey)
            assertTrue(prefs.getString("tts_openai_key", "")!!.startsWith(SecretStore.PREFIX))
            assertEquals(runtimeCredential, settings.runtimeApiKey)
            assertTrue(prefs.getString("runtime_key", "")!!.startsWith(SecretStore.PREFIX))

            val legacyName = "jarvis_p3_provider_${UUID.randomUUID()}"
            val legacyPrefs = context.getSharedPreferences(legacyName, android.content.Context.MODE_PRIVATE)
            try {
                legacyPrefs.edit().putString("p.groq.key", providerCredential)
                    .putString("p.groq.model", "llama-3.3-70b-versatile").putString("provider", "groq").commit()
                val legacyProfiles = Settings(context, legacyName).profiles()
                assertEquals(providerCredential, legacyProfiles.single().apiKey)
                val encrypted = JSONArray(legacyPrefs.getString("profiles", "[]")).getJSONObject(0).getString("key")
                assertTrue(encrypted.startsWith(SecretStore.PREFIX))
                assertTrue(!legacyPrefs.contains("p.groq.key"))
            } finally {
                legacyPrefs.edit().clear().commit()
                context.deleteSharedPreferences(legacyName)
            }
        } finally {
            prefs.edit().clear().commit()
            context.deleteSharedPreferences(preferenceName)
        }
    }
}
