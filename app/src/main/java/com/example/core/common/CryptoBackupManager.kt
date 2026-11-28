package com.example.core.common

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * Provides PBKDF2-HMAC-SHA256 PIN hashing and AES-256-GCM authenticated encryption
 * for strictly local, offline backup export/import without storing plain-text secrets.
 */
@OptIn(ExperimentalEncodingApi::class)
object CryptoBackupManager {

    private const val PBKDF2_ALGO = "PBKDF2WithHmacSHA256"
    private const val AES_ALGO = "AES/GCM/NoPadding"
    private const val ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    private val secureRandom = SecureRandom()
    private val jsonFormat = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    @Serializable
    private data class EncryptedBackupEnvelope(
        val app: String,
        val version: Int = 1,
        val kdf: String = PBKDF2_ALGO,
        val iterations: Int = ITERATIONS,
        val cipher: String = AES_ALGO,
        val salt: String,
        val iv: String,
        val payload: String
    )

    data class HashedPin(
        val hashBase64: String,
        val saltBase64: String
    )

    fun hashPin(pin: String): HashedPin {
        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)
        val hash = pbkdf2(pin.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        return HashedPin(
            hashBase64 = Base64.encode(hash),
            saltBase64 = Base64.encode(salt)
        )
    }

    fun verifyPin(pin: String, storedHashBase64: String, storedSaltBase64: String): Boolean {
        if (storedHashBase64.isBlank() || storedSaltBase64.isBlank()) return false
        return try {
            val salt = Base64.decode(storedSaltBase64)
            val expected = Base64.decode(storedHashBase64)
            val actual = pbkdf2(pin.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
            constantTimeEquals(expected, actual)
        } catch (_: Exception) {
            false
        }
    }

    fun encryptBackup(plainJson: String, passphrase: String): String {
        require(passphrase.length >= 4) { "Passphrase must be at least 4 characters" }
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val keyBytes = pbkdf2(passphrase.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        val keySpec = SecretKeySpec(keyBytes, "AES")

        val cipher = Cipher.getInstance(AES_ALGO)
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
        val cipherText = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))

        val envelope = EncryptedBackupEnvelope(
            app = "ZendegiYarAI",
            version = 1,
            kdf = PBKDF2_ALGO,
            iterations = ITERATIONS,
            cipher = AES_ALGO,
            salt = Base64.encode(salt),
            iv = Base64.encode(iv),
            payload = Base64.encode(cipherText)
        )
        return jsonFormat.encodeToString(envelope)
    }

    fun decryptBackup(encryptedEnvelope: String, passphrase: String): String {
        val envelope = jsonFormat.decodeFromString<EncryptedBackupEnvelope>(encryptedEnvelope)
        require(envelope.app == "ZendegiYarAI") { "فرمت فایل پشتیبان نامعتبر است." }
        val salt = Base64.decode(envelope.salt)
        val iv = Base64.decode(envelope.iv)
        val cipherText = Base64.decode(envelope.payload)

        val keyBytes = pbkdf2(passphrase.toCharArray(), salt, envelope.iterations, KEY_LENGTH_BITS)
        val keySpec = SecretKeySpec(keyBytes, "AES")
        val cipher = Cipher.getInstance(AES_ALGO)
        cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plainBytes = cipher.doFinal(cipherText)
        return String(plainBytes, Charsets.UTF_8)
    }

    private fun pbkdf2(chars: CharArray, salt: ByteArray, iterations: Int, keyLenBits: Int): ByteArray {
        val spec = PBEKeySpec(chars, salt, iterations, keyLenBits)
        return try {
            SecretKeyFactory.getInstance(PBKDF2_ALGO).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
        if (a.size != b.size) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].toInt() xor b[i].toInt())
        }
        return diff == 0
    }
}
