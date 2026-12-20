package com.example.secret

import android.content.Context
import android.graphics.Bitmap
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Exact command parsing rules:
 * - Setup: "(4826) CONFIRM" -> strict 4 digits in parens + space + uppercase "CONFIRM"
 * - Unlock: "4826" -> strict 4 digits only
 */
sealed interface SecretCommand {
    data class Setup(val pin: String) : SecretCommand
    data class Unlock(val pin: String) : SecretCommand
    data class ChangePassword(val oldPin: String, val newPin: String) : SecretCommand
    data class Delete(val pin: String) : SecretCommand
}

object SecretCommandParser {
    private val SETUP_REGEX = Regex("^\\((\\d{4})\\)\\s+CONFIRM$")
    private val DELETE_REGEX = Regex("^\\((\\d{4})\\)\\s+DELETE$")
    private val CHANGE_REGEX = Regex("^\\((\\d{4})\\)\\s+Change\\s+\\((\\d{4})\\)$")
    private val UNLOCK_REGEX = Regex("^\\d{4}$")

    fun parse(rawInput: String): SecretCommand? {
        val trimmed = rawInput.trim()
        SETUP_REGEX.matchEntire(trimmed)?.let { match ->
            return SecretCommand.Setup(match.groupValues[1])
        }
        DELETE_REGEX.matchEntire(trimmed)?.let { match ->
            return SecretCommand.Delete(match.groupValues[1])
        }
        CHANGE_REGEX.matchEntire(trimmed)?.let { match ->
            return SecretCommand.ChangePassword(
                oldPin = match.groupValues[1],
                newPin = match.groupValues[2]
            )
        }
        if (UNLOCK_REGEX.matches(trimmed)) {
            return SecretCommand.Unlock(trimmed)
        }
        return null
    }
}

@Keep
@IgnoreExtraProperties
data class SecretChatDoc(
    @DocumentId val id: String = "",
    val parentChatId: String = "",
    val memberUids: List<String> = emptyList(),
    val createdBy: String = "",
    val keyVersion: Long = 1L,
    val bootstrapSaltBase64: String = "",
    val bootstrapVerifierHashBase64: String = "",
    val bootstrapWrappedKeyBase64: String = "",
    val bootstrapIterations: Int = SecretCrypto.PBKDF2_ITERATIONS,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SecretVaultDoc(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val saltBase64: String = "",
    val verifierHashBase64: String = "",
    val wrappedKeyBase64: String = "",
    val iterations: Int = SecretCrypto.PBKDF2_ITERATIONS,
    val sessionEpoch: Long = 1L,
    val failedAttempts: Long = 0L,
    val blockedUntilMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SecretMessageDoc(
    @DocumentId val id: String = "",
    val secretChatId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val memberUids: List<String> = emptyList(),
    val mediaType: String = "text", // text, image, video, voice, file
    val ciphertextBase64: String = "",
    val mediaCipherBase64: String = "",
    val thumbCipherBase64: String = "",
    val chunkCount: Int = 0,
    val keyVersion: Long = 1L,
    val readByUids: List<String> = emptyList(),
    val deleted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SecretMediaChunkDoc(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val memberUids: List<String> = emptyList(),
    val chunkIndex: Int = 0,
    val cipherBase64: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

/**
 * In-memory decrypted representation shown ONLY while the user holds an unlocked session.
 */
data class DecryptedSecretMessage(
    val id: String,
    val senderId: String,
    val senderName: String,
    val mediaType: String,
    val text: String,
    val fileName: String,
    val fileSizeBytes: Long,
    val mimeType: String,
    val durationMs: Long,
    val mediaCipherBase64: String,
    val thumbBitmap: Bitmap?,
    val chunkCount: Int,
    val readByUids: List<String>,
    val deleted: Boolean,
    val createdAt: Timestamp?,
    val decryptionFailed: Boolean = false
)

/**
 * Ephemeral in-memory session key holder.
 * Keys are NEVER written to disk and are securely wiped upon exit/lock/reset.
 */
class UnlockedSecretSession(
    val secretChatId: String,
    val parentChatId: String,
    val peerTitle: String,
    val sessionEpoch: Long,
    val keyVersion: Long,
    private val keyBytes: ByteArray
) {
    @Volatile
    private var wiped = false

    fun copyKey(): ByteArray? = if (wiped) null else keyBytes.copyOf()

    fun wipe() {
        if (!wiped) {
            wiped = true
            SecretCrypto.wipeKey(keyBytes)
        }
    }
}

object SecretSessionManager {
    private val sessions = ConcurrentHashMap<String, UnlockedSecretSession>()

    fun putSession(session: UnlockedSecretSession) {
        val old = sessions.put(session.secretChatId, session)
        old?.wipe()
    }

    fun getSession(secretChatId: String): UnlockedSecretSession? = sessions[secretChatId]

    fun lockAndWipe(
        secretChatId: String,
        context: Context? = null,
        expectedSession: UnlockedSecretSession? = null
    ) {
        if (expectedSession != null) {
            if (sessions.remove(secretChatId, expectedSession)) {
                expectedSession.wipe()
            } else {
                expectedSession.wipe()
                return
            }
        } else {
            sessions.remove(secretChatId)?.wipe()
        }
        if (context != null) {
            clearTempDecryptedFiles(context)
        }
    }

    fun lockAll(context: Context? = null) {
        sessions.values.forEach { it.wipe() }
        sessions.clear()
        if (context != null) {
            clearTempDecryptedFiles(context)
        }
    }

    fun clearTempDecryptedFiles(context: Context) {
        runCatching {
            val dir = File(context.cacheDir, "secret_tmp")
            if (dir.exists()) {
                dir.deleteRecursively()
            }
        }
    }
}

/**
 * Client-side lockout mirror so repeated wrong passwords stay blocked even across restarts.
 */
object SecretLockoutTracker {
    private const val PREFS_NAME = "pipchat_secret_lockout"
    private const val MAX_FREE_ATTEMPTS = 4

    private fun keyPrefix(chatId: String, uid: String) = "${chatId}_${uid}"

    fun getRemainingBlockMs(context: Context, chatId: String, uid: String): Long {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val blockedUntil = prefs.getLong("${keyPrefix(chatId, uid)}_until", 0L)
        return (blockedUntil - System.currentTimeMillis()).coerceAtLeast(0L)
    }

    fun recordFailure(context: Context, chatId: String, uid: String): Pair<Long, Long> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prefix = keyPrefix(chatId, uid)
        val nextCount = prefs.getLong("${prefix}_count", 0L) + 1L
        val blockDurationMs = when {
            nextCount <= MAX_FREE_ATTEMPTS -> 0L
            nextCount == 5L -> 30_000L
            nextCount <= 7L -> 120_000L
            else -> 300_000L
        }
        val blockedUntil = if (blockDurationMs > 0L) System.currentTimeMillis() + blockDurationMs else 0L
        prefs.edit()
            .putLong("${prefix}_count", nextCount)
            .putLong("${prefix}_until", blockedUntil)
            .apply()
        return nextCount to blockedUntil
    }

    fun getAttempts(context: Context, chatId: String, uid: String): Long {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong("${keyPrefix(chatId, uid)}_count", 0L)
    }

    fun reset(context: Context, chatId: String, uid: String) {
        val prefix = keyPrefix(chatId, uid)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove("${prefix}_count")
            .remove("${prefix}_until")
            .apply()
    }
}
