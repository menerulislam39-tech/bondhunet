package com.bondhunet.app.data

import android.content.Context
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * AES-256-GCM encryption for message bodies at rest.
 * The 256-bit key is generated once and stored in EncryptedSharedPreferences
 * (backed by the Android Keystore via MasterKey). Ciphertext format:
 * Base64( 12-byte IV || ciphertext+tag ).
 */
class CryptoManager(context: Context) {

    private val prefs by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "bondhunet_keys",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private val key: SecretKey by lazy {
        val stored = prefs.getString(KEY_NAME, null)
        if (stored != null) {
            SecretKeySpec(Base64.decode(stored, Base64.NO_WRAP), "AES")
        } else {
            val gen = KeyGenerator.getInstance("AES")
            gen.init(256, SecureRandom())
            val fresh = gen.generateKey()
            prefs.edit()
                .putString(KEY_NAME, Base64.encodeToString(fresh.encoded, Base64.NO_WRAP))
                .apply()
            fresh
        }
    }

    fun encrypt(plain: String): String {
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val out = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val combined = iv + out
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decrypt(cipherText: String): String {
        return try {
            val combined = Base64.decode(cipherText, Base64.NO_WRAP)
            if (combined.size < 13) return ""
            val iv = combined.copyOfRange(0, 12)
            val data = combined.copyOfRange(12, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        } catch (e: Exception) {
            // A row we cannot decrypt (e.g. restored from another device) shows empty
            // instead of crashing the chat screen.
            ""
        }
    }

    companion object {
        private const val KEY_NAME = "message_aes_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
