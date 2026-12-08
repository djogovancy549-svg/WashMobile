package com.example.data.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

/**
 * Modul perlindungan siber lokal:
 * 1. Enkripsi penyimpanan AES-256-GCM berbasis Android Keystore untuk data sesi & riwayat petugas.
 * 2. Verifikasi PIN dengan PBKDF2-HMAC-SHA256 dan perbandingan constant-time (anti timing attack).
 * 3. Sanitasi input untuk mencegah injeksi formula Google Sheet (=, +, -, @) dan karakter kontrol.
 */
object SecurityVault {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "absen_petugas_aes256_v1"
    private const val ENCRYPTED_PREFIX = "ENC_V1:"
    private const val GCM_IV_LENGTH = 12
    private const val GCM_TAG_BITS = 128

    fun encryptLocalPayload(plainJson: String): String {
        if (plainJson.isBlank()) return plainJson
        return runCatching {
            val secretKey = getOrCreateAesKey() ?: return@runCatching plainJson
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainJson.toByteArray(StandardCharsets.UTF_8))
            val combined = ByteArray(iv.size + encrypted.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
            ENCRYPTED_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrElse {
            plainJson
        }
    }

    fun decryptLocalPayload(storedPayload: String): String {
        if (storedPayload.isBlank()) return ""
        if (!storedPayload.startsWith(ENCRYPTED_PREFIX)) {
            // Migrasi otomatis data lama yang belum terenkripsi
            return storedPayload
        }
        return runCatching {
            val secretKey = getOrCreateAesKey() ?: return@runCatching ""
            val encoded = storedPayload.removePrefix(ENCRYPTED_PREFIX)
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= GCM_IV_LENGTH) return@runCatching ""
            val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
            val cipherBytes = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
        }.getOrElse {
            ""
        }
    }

    fun hashPin(pin: String, salt: String): ByteArray {
        val cleanPin = pin.trim().uppercase()
        val cleanSalt = salt.trim().uppercase().ifBlank { "ABSEN_PETUGAS_SALT" }
        return runCatching {
            val spec = PBEKeySpec(
                cleanPin.toCharArray(),
                cleanSalt.toByteArray(StandardCharsets.UTF_8),
                10_000,
                256
            )
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        }.getOrElse {
            MessageDigest.getInstance("SHA-256")
                .digest("$cleanSalt:$cleanPin".toByteArray(StandardCharsets.UTF_8))
        }
    }

    fun verifyPinConstantTime(enteredPin: String, expectedPin: String, salt: String): Boolean {
        val cleanInput = enteredPin.trim()
        val cleanExpected = expectedPin.trim()
        if (cleanInput.isEmpty() || cleanExpected.isEmpty()) return false
        val inputDigest = hashPin(cleanInput, salt)
        val expectedDigest = hashPin(cleanExpected, salt)
        return MessageDigest.isEqual(inputDigest, expectedDigest)
    }

    fun sanitizeForSheet(raw: String, maxLen: Int = 200): String {
        val cleaned = raw
            .replace(Regex("[\\r\\n\\t\\p{Cntrl}]"), " ")
            .trim()
            .take(maxLen)
        if (cleaned.isEmpty()) return ""
        val first = cleaned.first()
        return if (first == '=' || first == '+' || first == '-' || first == '@') {
            "'$cleaned"
        } else {
            cleaned
        }
    }

    fun isSafeRemoteImageUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith("https://", ignoreCase = true)
    }

    private fun getOrCreateAesKey(): SecretKey? {
        return runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) return@runCatching existing

            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
            generator.init(spec)
            generator.generateKey()
        }.getOrNull()
    }
}
