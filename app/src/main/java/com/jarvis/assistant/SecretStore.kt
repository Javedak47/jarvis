package com.jarvis.assistant

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts provider credentials at rest with a non-exportable Android Keystore AES key.
 * Values written by older app versions remain readable and are re-encrypted on the next save.
 */
internal class SecretStore {
    fun encrypt(value: String): String {
        // Always encrypt non-empty input. A real API key could coincidentally begin with
        // our storage marker; trusting that prefix would let such a key bypass encryption.
        if (value.isEmpty()) return value
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
            PREFIX + Base64.encodeToString(cipher.iv + encrypted, Base64.NO_WRAP)
        }.getOrElse { throw IllegalStateException("Could not protect the API credential with Android Keystore", it) }
    }

    fun decrypt(value: String): String {
        if (!value.startsWith(PREFIX)) return value // legacy plaintext; migrated on next write
        return runCatching {
            val packed = Base64.decode(value.removePrefix(PREFIX), Base64.NO_WRAP)
            require(packed.size > IV_BYTES) { "Invalid encrypted credential" }
            val iv = packed.copyOfRange(0, IV_BYTES)
            val encrypted = packed.copyOfRange(IV_BYTES, packed.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        }.getOrElse { throw IllegalStateException("Saved API credential could not be decrypted; re-enter it in Settings", it) }
    }

    private fun getOrCreateKey(): SecretKey {
        // Android Keystore keys are non-exportable; hardware backing depends on the device.
        testKey?.let { return it }
        return synchronized(KEY_LOCK) {
            testKey?.let { return@synchronized it }
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (store.getKey(KEY_ALIAS, null) as? SecretKey) ?: run {
                val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
                generator.init(
                    KeyGenParameterSpec.Builder(
                        KEY_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                    ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setRandomizedEncryptionRequired(true)
                        .build(),
                )
                generator.generateKey()
            }
        }
    }

    internal companion object {
        private val KEY_LOCK = Any()
        @Volatile private var testKey: SecretKey? = null

        /** Test-only seam; never called by application code. */
        fun setTestKey(key: SecretKey?) { testKey = key }
        const val KEY_ALIAS = "jarvis.credentials.v1"
        const val PREFIX = "enc:v1:"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
