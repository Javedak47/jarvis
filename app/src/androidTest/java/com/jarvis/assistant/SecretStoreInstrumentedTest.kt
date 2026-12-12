package com.jarvis.assistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyStore
import org.json.JSONArray
import org.json.JSONObject

@RunWith(AndroidJUnit4::class)
class SecretStoreInstrumentedTest {
    @Test
    fun encryptsCredentialWithAndroidKeystoreAndDecryptsAcrossInstances() {
        val credential = "jarvis-device-test-secret-7f3a"
        val firstStore = SecretStore()

        val encrypted = firstStore.encrypt(credential)

        assertNotEquals("Credential must not be stored as plaintext", credential, encrypted)
        assertTrue("Encrypted value must carry the version marker", encrypted.startsWith(SecretStore.PREFIX))

        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        assertNotNull("Credential key must exist in Android Keystore", keyStore.getKey(SecretStore.KEY_ALIAS, null))

        // A second instance proves the ciphertext can be decrypted using the persisted device key,
        // rather than an in-memory object retained by the first SecretStore instance.
        assertEquals(credential, SecretStore().decrypt(encrypted))
    }

    @Test
    fun legacyPlaintextCredentialRemainsReadableForMigration() {
        val legacy = "legacy-provider-token"
        assertEquals(legacy, SecretStore().decrypt(legacy))
    }
    @Test
    fun settingsReadMigratesLegacyPlaintextProfileToEncryptedPreferences() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("jarvis", android.content.Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val credential = "legacy-provider-token"
        val profile = JSONObject()
            .put("id", "migration-test-profile")
            .put("name", "Groq")
            .put("provider", "groq")
            .put("base", "https://api.groq.com/openai/v1")
            .put("key", credential)
            .put("model", "llama-3.3-70b-versatile")
            .put("effort", "medium")
        prefs.edit().putString("profiles", JSONArray().put(profile).toString()).commit()

        val migrated = Settings(context).profiles()
        assertEquals(credential, migrated.single().apiKey)

        val stored = JSONObject(prefs.getString("profiles", "[]")!!).let { it }
        val storedProfile = org.json.JSONArray(prefs.getString("profiles", "[]")).getJSONObject(0)
        val encrypted = storedProfile.getString("key")
        assertTrue("Legacy credential must be persisted encrypted", encrypted.startsWith(SecretStore.PREFIX))
        assertNotEquals(credential, encrypted)
        assertEquals(credential, Settings(context).profiles().single().apiKey)

        prefs.edit().clear().commit()
    }

}
