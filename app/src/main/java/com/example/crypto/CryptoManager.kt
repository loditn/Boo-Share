package com.example.crypto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedBlob(
    val ciphertextBase64: String,
    val ivBase64: String
)

object CryptoManager {
    private const val AES_MODE = "AES/GCM/NoPadding"
    private const val GCM_TAG_LENGTH_BITS = 128
    private const val GCM_IV_LENGTH_BYTES = 12
    private const val SALT_LENGTH_BYTES = 16
    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256
    private const val KEY_CHECK_PLAINTEXT = "BOOSHARE_E2EE_VERIFIED_V1"

    private val secureRandom = SecureRandom()

    private val passphraseWords = listOf(
        "velvet", "clover", "sunset", "meadow", "harbor", "cinnamon",
        "willow", "lantern", "pebble", "amber", "orchid", "breeze",
        "honey", "cedar", "starlight", "peony", "linen", "compass",
        "mosaic", "solstice", "jasmine", "timber", "ripple", "saffron"
    )

    fun generateSaltBase64(): String {
        val bytes = ByteArray(SALT_LENGTH_BYTES)
        secureRandom.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun generateInviteCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(8) {
            repeat(8) {
                append(chars[secureRandom.nextInt(chars.length)])
            }
        }
    }

    fun generateFriendlyPassphrase(): String {
        val chosen = (0 until 3).map { passphraseWords[secureRandom.nextInt(passphraseWords.size)] }
        val suffix = 10 + secureRandom.nextInt(89)
        return "${chosen[0]}-${chosen[1]}-${chosen[2]}-$suffix"
    }

    fun deriveKey(passphrase: String, saltBase64: String): ByteArray {
        val salt = Base64.decode(saltBase64, Base64.NO_WRAP)
        val spec = PBEKeySpec(passphrase.trim().toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun createKeyCheck(keyBytes: ByteArray): EncryptedBlob {
        return encryptString(KEY_CHECK_PLAINTEXT, keyBytes)
    }

    fun verifyKeyCheck(keyBytes: ByteArray, ciphertextBase64: String, ivBase64: String): Boolean {
        return try {
            decryptString(ciphertextBase64, ivBase64, keyBytes) == KEY_CHECK_PLAINTEXT
        } catch (_: Exception) {
            false
        }
    }

    fun encryptString(plaintext: String, keyBytes: ByteArray): EncryptedBlob {
        val iv = ByteArray(GCM_IV_LENGTH_BYTES)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance(AES_MODE)
        val secretKey = SecretKeySpec(keyBytes, "AES")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return EncryptedBlob(
            ciphertextBase64 = Base64.encodeToString(encrypted, Base64.NO_WRAP),
            ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        )
    }

    fun decryptString(ciphertextBase64: String, ivBase64: String, keyBytes: ByteArray): String {
        val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
        val ciphertext = Base64.decode(ciphertextBase64, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(AES_MODE)
        val secretKey = SecretKeySpec(keyBytes, "AES")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        val plaintextBytes = cipher.doFinal(ciphertext)
        return String(plaintextBytes, Charsets.UTF_8)
    }

    fun computeSafetyFingerprint(keyBytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(keyBytes)
        val hex = digest.take(8).joinToString("") { "%02X".format(it) }
        return hex.chunked(4).joinToString(" · ")
    }
}

/**
 * Hardware-backed Android Keystore wrapper for storing derived 256-bit couple space keys
 * encrypted at rest inside app-private SharedPreferences.
 */
class KeyStoreKeyVault(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveSpaceKey(spaceId: String, rawKey: ByteArray) {
        val masterKey = getOrCreateMasterKey()
        val cipher = Cipher.getInstance(AES_MODE)
        cipher.init(Cipher.ENCRYPT_MODE, masterKey)
        val iv = cipher.iv
        val wrapped = cipher.doFinal(rawKey)
        val payload = "${Base64.encodeToString(iv, Base64.NO_WRAP)}:${Base64.encodeToString(wrapped, Base64.NO_WRAP)}"
        prefs.edit().putString(keyPrefName(spaceId), payload).apply()
    }

    fun loadSpaceKey(spaceId: String): ByteArray? {
        val stored = prefs.getString(keyPrefName(spaceId), null) ?: return null
        val parts = stored.split(":")
        if (parts.size != 2) return null
        return try {
            val masterKey = getOrCreateMasterKey()
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val wrapped = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(AES_MODE)
            cipher.init(Cipher.DECRYPT_MODE, masterKey, GCMParameterSpec(128, iv))
            cipher.doFinal(wrapped)
        } catch (_: Exception) {
            null
        }
    }

    fun clearSpaceKey(spaceId: String) {
        prefs.edit().remove(keyPrefName(spaceId)).apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    private fun keyPrefName(spaceId: String): String = "space_key_$spaceId"

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(MASTER_KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            MASTER_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val MASTER_KEY_ALIAS = "boo_share_master_key_v1"
        const val AES_MODE = "AES/GCM/NoPadding"
        const val PREFS_NAME = "boo_share_key_vault"
    }
}
