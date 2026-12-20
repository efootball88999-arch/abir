package com.example.secret

import android.util.Base64
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Arrays
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cryptographic engine for PipChat Secret Chat.
 * - Password KDF: PBKDF2WithHmacSHA256 (120,000 iterations, random 16-byte salt)
 * - Password verifier: HMAC-SHA256(derivedKey, domainSeparator) compared in constant time
 * - Content & key-wrap encryption: AES-256-GCM with random 12-byte IV per message/chunk
 *
 * Passwords and plaintext keys are NEVER persisted to Firestore or local storage.
 */
object SecretCrypto {
    const val PBKDF2_ITERATIONS = 120_000
    private const val SALT_BYTES = 16
    private const val KEY_BITS = 256
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val VERIFY_DOMAIN = "pipchat-secret-chat-verifier-v1"

    private val secureRandom = SecureRandom()

    fun generateSalt(): ByteArray = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }

    fun generateContentKey(): ByteArray = ByteArray(32).also { secureRandom.nextBytes(it) }

    fun toBase64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

    fun fromBase64(encoded: String): ByteArray = Base64.decode(encoded, Base64.DEFAULT)

    fun derivePasswordKey(password: String, salt: ByteArray, iterations: Int = PBKDF2_ITERATIONS): ByteArray {
        val chars = password.toCharArray()
        return try {
            val spec = PBEKeySpec(chars, salt, iterations.coerceAtLeast(10_000), KEY_BITS)
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded
        } finally {
            Arrays.fill(chars, '\u0000')
        }
    }

    fun computeVerifierHash(derivedKey: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(derivedKey, "HmacSHA256"))
        return mac.doFinal(VERIFY_DOMAIN.toByteArray(Charsets.UTF_8))
    }

    fun verifyPassword(
        password: String,
        saltBase64: String,
        expectedVerifierHashBase64: String,
        iterations: Int
    ): ByteArray? {
        if (saltBase64.isBlank() || expectedVerifierHashBase64.isBlank()) return null
        val salt = runCatching { fromBase64(saltBase64) }.getOrNull() ?: return null
        val expectedHash = runCatching { fromBase64(expectedVerifierHashBase64) }.getOrNull() ?: return null
        val derived = derivePasswordKey(password, salt, iterations)
        val actualHash = computeVerifierHash(derived)
        return if (MessageDigest.isEqual(actualHash, expectedHash)) {
            derived
        } else {
            Arrays.fill(derived, 0.toByte())
            null
        }
    }

    fun encryptBytes(plain: ByteArray, keyBytes: ByteArray): ByteArray {
        val iv = ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }
        val key: SecretKey = SecretKeySpec(keyBytes, "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ct = cipher.doFinal(plain)
        return ByteArray(iv.size + ct.size).also { out ->
            System.arraycopy(iv, 0, out, 0, iv.size)
            System.arraycopy(ct, 0, out, iv.size, ct.size)
        }
    }

    fun decryptBytes(ivAndCiphertext: ByteArray, keyBytes: ByteArray): ByteArray? {
        if (ivAndCiphertext.size <= GCM_IV_BYTES + 16) return null
        return try {
            val iv = ivAndCiphertext.copyOfRange(0, GCM_IV_BYTES)
            val ct = ivAndCiphertext.copyOfRange(GCM_IV_BYTES, ivAndCiphertext.size)
            val key: SecretKey = SecretKeySpec(keyBytes, "AES")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(ct)
        } catch (_: Throwable) {
            null
        }
    }

    fun encryptToBase64(plain: ByteArray, keyBytes: ByteArray): String =
        toBase64(encryptBytes(plain, keyBytes))

    fun decryptFromBase64(encoded: String, keyBytes: ByteArray): ByteArray? {
        if (encoded.isBlank()) return null
        val raw = runCatching { fromBase64(encoded) }.getOrNull() ?: return null
        return decryptBytes(raw, keyBytes)
    }

    fun encryptText(plainText: String, keyBytes: ByteArray): String =
        encryptToBase64(plainText.toByteArray(Charsets.UTF_8), keyBytes)

    fun decryptText(encodedCipher: String, keyBytes: ByteArray): String? {
        val bytes = decryptFromBase64(encodedCipher, keyBytes) ?: return null
        return String(bytes, Charsets.UTF_8)
    }

    fun wrapContentKey(contentKey: ByteArray, passwordKey: ByteArray): String =
        encryptToBase64(contentKey, passwordKey)

    fun unwrapContentKey(wrappedBase64: String, passwordKey: ByteArray): ByteArray? =
        decryptFromBase64(wrappedBase64, passwordKey)?.takeIf { it.size == 32 }

    fun encodeEncryptedPayload(
        text: String,
        fileName: String = "",
        fileSizeBytes: Long = 0L,
        mimeType: String = "",
        durationMs: Long = 0L
    ): String {
        return JSONObject().apply {
            put("text", text)
            if (fileName.isNotBlank()) put("fileName", fileName)
            if (fileSizeBytes > 0L) put("fileSize", fileSizeBytes)
            if (mimeType.isNotBlank()) put("mimeType", mimeType)
            if (durationMs > 0L) put("durationMs", durationMs)
        }.toString()
    }

    fun decodeEncryptedPayload(jsonStr: String): DecryptedSecretPayload {
        return runCatching {
            val obj = JSONObject(jsonStr)
            DecryptedSecretPayload(
                text = obj.optString("text", ""),
                fileName = obj.optString("fileName", ""),
                fileSizeBytes = obj.optLong("fileSize", 0L),
                mimeType = obj.optString("mimeType", ""),
                durationMs = obj.optLong("durationMs", 0L)
            )
        }.getOrElse {
            DecryptedSecretPayload(text = jsonStr)
        }
    }

    fun wipeKey(bytes: ByteArray?) {
        if (bytes != null) {
            Arrays.fill(bytes, 0.toByte())
        }
    }
}

data class DecryptedSecretPayload(
    val text: String = "",
    val fileName: String = "",
    val fileSizeBytes: Long = 0L,
    val mimeType: String = "",
    val durationMs: Long = 0L
)
