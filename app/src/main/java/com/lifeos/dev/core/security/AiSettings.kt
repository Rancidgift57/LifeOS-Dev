package com.lifeos.dev.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val ALIAS = "lifeos_ai_key"
private const val TRANSFORMATION = "AES/GCM/NoPadding"
const val DEFAULT_ENDPOINT = "https://api.groq.com/openai/v1/chat/completions"
const val DEFAULT_MODEL = "openai/gpt-oss-20b"

/** The API key is stored only as AES-GCM ciphertext under an Android Keystore key. */
class AiSettings(context: Context) {
    private val prefs = context.getSharedPreferences("ai", Context.MODE_PRIVATE)

    val endpoint get() = prefs.getString("endpoint", DEFAULT_ENDPOINT).orEmpty()
    val model get() = prefs.getString("model", DEFAULT_MODEL).orEmpty()
    val hasKey get() = prefs.contains("key")

    /** A blank key keeps the old one, unless the endpoint changed. */
    fun save(endpoint: String, model: String, apiKey: String) {
        val edit = prefs.edit()
        if (apiKey.isNotBlank()) {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            val data = cipher.iv + cipher.doFinal(apiKey.trim().toByteArray())
            edit.putString("key", Base64.encodeToString(data, Base64.NO_WRAP))
        } else if (endpoint.trim() != this.endpoint) {
            edit.remove("key")
        }
        edit.putString("endpoint", endpoint.trim()).putString("model", model.trim()).apply()
    }

    fun removeKey() = prefs.edit().remove("key").apply()

    /** null if there is no key or it can no longer be decrypted. */
    fun apiKey(): String? {
        val stored = prefs.getString("key", null) ?: return null
        return try {
            val data = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, data, 0, 12))
            String(cipher.doFinal(data, 12, data.size - 12))
        } catch (e: GeneralSecurityException) {
            null
        }
    }

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return generator.generateKey()
    }
}
