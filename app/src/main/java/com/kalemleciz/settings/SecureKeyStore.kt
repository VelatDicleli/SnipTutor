package com.kalemleciz.settings

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * API keys are encrypted with Android Keystore AES/GCM;
 * plaintext is never written to disk or logged to logcat.
 */
class SecureKeyStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("kalemleciz_secure", Context.MODE_PRIVATE)

    private val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    fun saveApiKey(provider: String, key: String) {
        val encrypted = encrypt(key)
        prefs.edit().putString("key_$provider", encrypted).apply()
    }

    fun getApiKey(provider: String): String? {
        val encrypted = prefs.getString("key_$provider", null) ?: return null
        return runCatching { decrypt(encrypted) }.getOrNull()
    }

    fun hasApiKey(provider: String): Boolean = getApiKey(provider)?.isNotBlank() == true

    fun clearApiKey(provider: String) {
        prefs.edit().remove("key_$provider").apply()
    }

    private fun getOrCreateKey(): SecretKey {
        keyStore.getEntry(ALIAS, null)?.let { entry ->
            return (entry as KeyStore.SecretKeyEntry).secretKey
        }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        // iv (12 bytes) + ciphertext are stored together
        val combined = ByteArray(iv.size + cipherBytes.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        require(combined.size > GCM_IV_LENGTH + GCM_TAG_BYTES) { "Invalid encrypted payload" }
        val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
        val cipherBytes = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BYTES * 8, iv))
        return String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }

    companion object {
        private const val ALIAS = "kalemleciz_api_key"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_BYTES = 16
    }
}
