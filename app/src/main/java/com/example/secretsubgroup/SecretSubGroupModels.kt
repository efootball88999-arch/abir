package com.example.secretsubgroup

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import java.util.Locale

/**
 * Isolated Secret Sub-Group living strictly inside a Main Group (`parentMainGroupId`).
 * Plaintext Secret Codes are NEVER stored here — only the normalized uppercase code key
 * (pointing to the atomic unique registry doc `secretGroupCodes/{codeKey}`) plus the
 * PBKDF2WithHmacSHA256 salted verifier hash.
 */
@Keep
@IgnoreExtraProperties
data class SecretSubGroup(
    @DocumentId val id: String = "",
    val secretGroupId: String = "",
    val parentMainGroupId: String = "",
    val groupName: String = "",
    val groupDescription: String = "",
    val groupRules: String = "",
    val groupImageBase64: String = "",
    val ownerId: String = "",
    val adminIds: List<String> = emptyList(),
    val memberIds: List<String> = emptyList(),
    val bannedIds: List<String> = emptyList(),
    val secretCodeKey: String = "",
    val secretCodeSaltBase64: String = "",
    val secretCodeHashBase64: String = "",
    val secretCodeIterations: Int = 120_000,
    val joinApprovalRequired: Boolean = true,
    val disappearingHours: Int = 0,
    val allowMemberInvite: Boolean = false,
    val allowMemberMedia: Boolean = true,
    val inviteToken: String = "",
    val inviteRevoked: Boolean = false,
    val lastMessageText: String = "",
    val lastMessageSenderId: String = "",
    val lastMessageSenderName: String = "",
    val lastMessageAt: Timestamp? = null,
    val typingUid: String = "",
    val typingName: String = "",
    val typingAt: Timestamp? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun isOwner(uid: String): Boolean = uid.isNotBlank() && uid == ownerId
    fun isAdmin(uid: String): Boolean = isOwner(uid) || uid in adminIds
    fun isMember(uid: String): Boolean = uid in memberIds && uid !in bannedIds
}

@Keep
@IgnoreExtraProperties
data class SecretGroupJoinRequest(
    @DocumentId val id: String = "",
    val requesterUid: String = "",
    val requesterName: String = "",
    val parentMainGroupId: String = "",
    val secretGroupId: String = "",
    val status: String = "pending", // pending, approved, rejected
    val codeKey: String = "",
    val verifiedCodeHash: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SecretSubGroupMessage(
    @DocumentId val id: String = "",
    val secretGroupId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val text: String = "",
    val messageType: String = "text", // text, system, image, video, voice, file, document, call
    val mediaBase64: String = "",
    val thumbBase64: String = "",
    val mediaMimeType: String = "",
    val mediaDurationMs: Long = 0L,
    val fileName: String = "",
    val fileSizeBytes: Long = 0L,
    val replyToMessageId: String = "",
    val replyToSenderName: String = "",
    val replyToText: String = "",
    val reactions: Map<String, String> = emptyMap(),
    val pinnedByUids: List<String> = emptyList(),
    val readByUids: List<String> = emptyList(),
    val edited: Boolean = false,
    val deleted: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

sealed interface CodeAvailabilityResult {
    data object Available : CodeAvailabilityResult
    data object AlreadyInUse : CodeAvailabilityResult
    data class Invalid(val reason: String) : CodeAvailabilityResult
    data class Error(val message: String) : CodeAvailabilityResult

    fun statusMessage(): String = when (this) {
        Available -> "Secret Code Available."
        AlreadyInUse -> "This Secret Code is already in use. Please choose another code."
        is Invalid -> reason
        is Error -> message
    }
}

sealed interface SecretGroupJoinOutcome {
    data class AlreadyMember(val secretGroupId: String) : SecretGroupJoinOutcome
    data class JoinedDirectly(val secretGroupId: String) : SecretGroupJoinOutcome
    data class ApprovalRequested(val secretGroupId: String) : SecretGroupJoinOutcome
    data object NotFound : SecretGroupJoinOutcome
    data object WrongCode : SecretGroupJoinOutcome
    data object Banned : SecretGroupJoinOutcome
    data class LockedOut(val remainingSeconds: Long) : SecretGroupJoinOutcome
    data class Error(val message: String) : SecretGroupJoinOutcome
}

sealed interface GroupSecretCommand {
    data class Confirm(val code: String) : GroupSecretCommand
    data class ChangeCode(val oldCode: String, val newCode: String) : GroupSecretCommand
    data class Delete(val code: String) : GroupSecretCommand
    data class CodeCandidate(val code: String) : GroupSecretCommand
}

sealed interface GroupCodeChangeResult {
    data class Changed(val secretGroupId: String, val newCodeKey: String) : GroupCodeChangeResult
    data object SameCode : GroupCodeChangeResult
    data object NewCodeInUse : GroupCodeChangeResult
    data object NotFound : GroupCodeChangeResult
    data object NotAdmin : GroupCodeChangeResult
    data object WrongCode : GroupCodeChangeResult
    data class LockedOut(val remainingSeconds: Long) : GroupCodeChangeResult
    data class Error(val message: String) : GroupCodeChangeResult
}

sealed interface GroupDeleteVerifyResult {
    data class Verified(val group: SecretSubGroup) : GroupDeleteVerifyResult
    data object NotFound : GroupDeleteVerifyResult
    data object NotOwner : GroupDeleteVerifyResult
    data object WrongCode : GroupDeleteVerifyResult
    data class LockedOut(val remainingSeconds: Long) : GroupDeleteVerifyResult
    data class Error(val message: String) : GroupDeleteVerifyResult
}

object SecretCodeValidator {
    private val VALID_CODE_REGEX = Regex("^[A-Z0-9_-]{3,32}$")
    private val GROUP_CONFIRM_REGEX = Regex("^\\(([A-Za-z0-9_-]{3,32})\\)\\s+CONFIRM$")
    private val GROUP_DELETE_REGEX = Regex("^\\(([A-Za-z0-9_-]{3,32})\\)\\s+DELETE$")
    private val GROUP_CHANGE_REGEX = Regex("^\\(([A-Za-z0-9_-]{3,32})\\)\\s+(?i:change)\\s+\\(([A-Za-z0-9_-]{3,32})\\)$")

    /**
     * Case-insensitive canonical key used as Firestore doc ID inside `secretGroupCodes/{codeKey}`.
     */
    fun normalizeCodeKey(raw: String): String = raw.trim().uppercase(Locale.US)

    /**
     * Parses all 4 Secret Chat Guide commands inside a Group Chat:
     * - Setup / Open / Join: `(4826) CONFIRM` or `(HOT786) CONFIRM` (strict uppercase `CONFIRM`)
     * - Change code: `(4826) Change (7391)` or `(HOT786) Change (HOT999)`
     * - Delete room: `(4826) DELETE` or `(HOT786) DELETE` (strict uppercase `DELETE`)
     * - Quick unlock / join: `4826` or `HOT786`
     */
    fun parseCommand(raw: String): GroupSecretCommand? {
        val trimmed = raw.trim()
        GROUP_CONFIRM_REGEX.matchEntire(trimmed)?.let { match ->
            return GroupSecretCommand.Confirm(normalizeCodeKey(match.groupValues[1]))
        }
        GROUP_DELETE_REGEX.matchEntire(trimmed)?.let { match ->
            return GroupSecretCommand.Delete(normalizeCodeKey(match.groupValues[1]))
        }
        GROUP_CHANGE_REGEX.matchEntire(trimmed)?.let { match ->
            return GroupSecretCommand.ChangeCode(
                oldCode = normalizeCodeKey(match.groupValues[1]),
                newCode = normalizeCodeKey(match.groupValues[2])
            )
        }
        if (looksLikeSecretCodeCandidate(trimmed)) {
            return GroupSecretCommand.CodeCandidate(normalizeCodeKey(trimmed))
        }
        return null
    }

    /**
     * Convenience wrapper for `(CODE) CONFIRM` parsing.
     */
    fun parseConfirmCommand(raw: String): String? =
        (parseCommand(raw) as? GroupSecretCommand.Confirm)?.code

    fun validateFormat(raw: String): String? {
        val key = normalizeCodeKey(raw)
        return when {
            key.isEmpty() -> "Please enter a Secret Code."
            key.length < 3 -> "Secret Code must be at least 3 characters."
            key.length > 32 -> "Secret Code cannot exceed 32 characters."
            !VALID_CODE_REGEX.matches(key) -> "Use only letters, numbers, '-' or '_' (no spaces)."
            else -> null
        }
    }

    /**
     * Lightweight heuristic so Group Chat only probes Firestore for plausible single-token codes.
     */
    fun looksLikeSecretCodeCandidate(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.length !in 3..32) return false
        if (trimmed.any { it.isWhitespace() }) return false
        return VALID_CODE_REGEX.matches(trimmed.uppercase(Locale.US))
    }
}
