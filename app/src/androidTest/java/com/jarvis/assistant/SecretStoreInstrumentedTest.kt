package com.jarvis.assistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyStore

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
}
