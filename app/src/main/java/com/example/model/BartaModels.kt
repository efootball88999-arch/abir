package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class ChatKind(val raw: String) {
    DIRECT("direct"),
    GROUP("group"),
    SELF("self");

    companion object {
        fun fromRaw(raw: String): ChatKind =
            entries.firstOrNull { it.raw == raw } ?: DIRECT
    }
}

enum class CallKind(val raw: String) {
    AUDIO("audio"),
    VIDEO("video");

    companion object {
        fun fromRaw(raw: String): CallKind =
            entries.firstOrNull { it.raw == raw } ?: AUDIO
    }
}

enum class CallStatus(val raw: String) {
    RINGING("ringing"),
    CONNECTED("connected"),
    ENDED("ended"),
    DECLINED("declined"),
    MISSED("missed");

    companion object {
        fun fromRaw(raw: String): CallStatus =
            entries.firstOrNull { it.raw == raw } ?: ENDED
    }
}

enum class PrivacyVisibility(val raw: String, val label: String) {
    EVERYONE("everyone", "Everyone"),
    CONTACTS("contacts", "My Contacts"),
    NOBODY("nobody", "Nobody");

    companion object {
        fun fromRaw(raw: String?): PrivacyVisibility =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: EVERYONE
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val handle: String = "",
    val about: String = "",
    val avatarColorHex: String = "#4F46E5",
    val photoUrl: String = "",
    val photoBase64: String = "",
    val coverPhotoBase64: String = "",
    val lastSeenPrivacy: String = PrivacyVisibility.EVERYONE.raw,
    val onlinePrivacy: String = PrivacyVisibility.EVERYONE.raw,
    val photoPrivacy: String = PrivacyVisibility.EVERYONE.raw,
    val bioPrivacy: String = PrivacyVisibility.EVERYONE.raw,
    val messagePermission: String = PrivacyVisibility.EVERYONE.raw,
    val twoStepEnabled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserHandle(
    @DocumentId val id: String = "",
    val userId: String = "",
    val handle: String = "",
    val displayName: String = "",
    val about: String = "",
    val avatarColorHex: String = "#4F46E5",
    val photoBase64: String = "",
    val coverPhotoBase64: String = "",
    val lastSeenPrivacy: String = PrivacyVisibility.EVERYONE.raw,
    val onlinePrivacy: String = PrivacyVisibility.EVERYONE.raw,
    val photoPrivacy: String = PrivacyVisibility.EVERYONE.raw,
    val bioPrivacy: String = PrivacyVisibility.EVERYONE.raw,
    val messagePermission: String = PrivacyVisibility.EVERYONE.raw,
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    private fun isVisibleFor(setting: String, isContact: Boolean): Boolean = when (setting) {
        PrivacyVisibility.NOBODY.raw -> false
        PrivacyVisibility.CONTACTS.raw -> isContact
        else -> true
    }

    fun isOnlineNow(nowMillis: Long = System.currentTimeMillis(), isContact: Boolean = true): Boolean {
        if (!isVisibleFor(onlinePrivacy, isContact)) return false
        val atMillis = lastSeenAt?.toDate()?.time ?: return false
        return (nowMillis - atMillis) in 0L..120_000L
    }

    fun visibleLastSeenMillis(isContact: Boolean = true): Long =
        if (!isVisibleFor(lastSeenPrivacy, isContact)) 0L
        else lastSeenAt?.toDate()?.time ?: 0L

    fun visibleBio(isContact: Boolean = true): String =
        if (!isVisibleFor(bioPrivacy, isContact)) "" else about

    fun visiblePhotoBase64(isContact: Boolean = true): String =
        if (!isVisibleFor(photoPrivacy, isContact)) "" else photoBase64

    fun canReceiveMessageFrom(isContact: Boolean): Boolean =
        isVisibleFor(messagePermission, isContact)
}

fun formatLastActiveLabel(lastSeenMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
    if (lastSeenMillis <= 0L) return ""
    val diffMs = (nowMillis - lastSeenMillis).coerceAtLeast(0L)
    if (diffMs <= 120_000L) return "Active now"

    val timeFmt = SimpleDateFormat("h:mm a", Locale.US)
    val dateFmt = SimpleDateFormat("MMM d", Locale.US)
    val seenDate = Date(lastSeenMillis)
    val timeStr = timeFmt.format(seenDate)

    val mins = diffMs / 60_000L
    val hours = diffMs / 3_600_000L

    val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    val seenCal = Calendar.getInstance().apply { timeInMillis = lastSeenMillis }
    val sameDay = nowCal.get(Calendar.YEAR) == seenCal.get(Calendar.YEAR) &&
        nowCal.get(Calendar.DAY_OF_YEAR) == seenCal.get(Calendar.DAY_OF_YEAR)

    val yesterdayCal = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        add(Calendar.DAY_OF_YEAR, -1)
    }
    val isYesterday = yesterdayCal.get(Calendar.YEAR) == seenCal.get(Calendar.YEAR) &&
        yesterdayCal.get(Calendar.DAY_OF_YEAR) == seenCal.get(Calendar.DAY_OF_YEAR)

    return when {
        mins < 60L -> "Active ${mins}m ago • $timeStr"
        sameDay -> "Active ${hours}h ago • $timeStr"
        isYesterday -> "Active yesterday • $timeStr"
        else -> "Active ${dateFmt.format(seenDate)} • $timeStr"
    }
}

@Keep
@IgnoreExtraProperties
data class Contact(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val contactUid: String = "",
    val contactHandle: String = "",
    val displayName: String = "",
    val about: String = "",
    val avatarColorHex: String = "#00B8B0",
    val favorite: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Chat(
    @DocumentId val id: String = "",
    val chatType: String = ChatKind.DIRECT.raw,
    val title: String = "",
    val createdBy: String = "",
    val memberUids: List<String> = emptyList(),
    val peerAId: String = "",
    val peerAName: String = "",
    val peerAColor: String = "#4F46E5",
    val peerBId: String = "",
    val peerBName: String = "",
    val peerBColor: String = "#00B8B0",
    val lastMessageText: String = "",
    val lastMessageSenderId: String = "",
    val lastMessageSenderName: String = "",
    val lastMessageType: String = "text",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    val pinnedByUids: List<String> = emptyList(),
    val typingUid: String = "",
    val typingName: String = "",
    @ServerTimestamp val typingAt: Timestamp? = null,
    val disappearingHours: Int = 0,
    val wallpaperTheme: String = "",
    val wallpaperBase64: String = "",
    val wallpaperUpdatedBy: String = "",
    val archivedByUids: List<String> = emptyList(),
    val mutedByUids: List<String> = emptyList(),
    val chatTheme: String = "",
    val bubbleStyle: String = "",
    val customNotifSound: String = "",
    val clearedAtByUid: Map<String, Long> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun kind(): ChatKind = ChatKind.fromRaw(chatType)

    fun displayTitle(currentUid: String, selfLabel: String): String {
        return when (kind()) {
            ChatKind.SELF -> selfLabel
            ChatKind.GROUP -> title.ifBlank { "Group Chat" }
            ChatKind.DIRECT -> {
                if (peerAId == currentUid && peerBName.isNotBlank()) peerBName
                else if (peerBId == currentUid && peerAName.isNotBlank()) peerAName
                else title.ifBlank { "Chat" }
            }
        }
    }

    fun displayColorHex(currentUid: String): String {
        return when (kind()) {
            ChatKind.SELF -> "#4F46E5"
            ChatKind.GROUP -> "#00B8B0"
            ChatKind.DIRECT -> {
                if (peerAId == currentUid) peerBColor.ifBlank { "#00B8B0" }
                else peerAColor.ifBlank { "#4F46E5" }
            }
        }
    }

    fun isPinnedBy(uid: String): Boolean = uid in pinnedByUids

    fun isArchivedBy(uid: String): Boolean = uid in archivedByUids

    fun isMutedBy(uid: String): Boolean = uid in mutedByUids

    fun clearedAtFor(uid: String): Long = clearedAtByUid[uid] ?: 0L

    fun peerUidFor(currentUid: String): String? {
        if (kind() != ChatKind.DIRECT) return null
        return when {
            peerAId == currentUid && peerBId.isNotBlank() -> peerBId
            peerBId == currentUid && peerAId.isNotBlank() -> peerAId
            else -> memberUids.firstOrNull { it != currentUid }
        }
    }

    fun isPeerTyping(currentUid: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (typingUid.isBlank() || typingUid == currentUid) return false
        val atMillis = typingAt?.toDate()?.time ?: return false
        return (nowMillis - atMillis) in 0L..9_000L
    }
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val memberUids: List<String> = emptyList(),
    val text: String = "",
    val messageType: String = "text",
    val mediaBase64: String = "",
    val thumbBase64: String = "",
    val mediaMimeType: String = "",
    val mediaDurationMs: Long = 0L,
    val videoChunkCount: Int = 0,
    val localMediaUri: String = "",
    val fileName: String = "",
    val fileSizeBytes: Long = 0L,
    val mediaWidth: Int = 0,
    val mediaHeight: Int = 0,
    val mediaBitrate: Long = 0L,
    val mediaFps: Float = 0f,
    val mediaChecksumSha256: String = "",
    val isOriginalQuality: Boolean = false,
    val uploadComplete: Boolean = true,
    val replyToMessageId: String = "",
    val replyToSenderName: String = "",
    val replyToText: String = "",
    val reaction: String = "",
    val reactions: Map<String, String> = emptyMap(),
    val pollOptions: List<String> = emptyList(),
    val pollVotes: Map<String, Int> = emptyMap(),
    val starredByUids: List<String> = emptyList(),
    val readByUids: List<String> = emptyList(),
    val edited: Boolean = false,
    val deleted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    /** Returns the merged user->emoji map, staying backward-compatible with legacy single `reaction`. */
    fun effectiveReactions(): Map<String, String> {
        if (reactions.isNotEmpty()) return reactions.filterValues { it.isNotBlank() }
        if (reaction.isNotBlank()) return mapOf("_legacy" to reaction)
        return emptyMap()
    }

    /** Returns sorted list of (emoji, count) pairs descending by count. */
    fun reactionCounts(): List<Pair<String, Int>> {
        val map = effectiveReactions()
        if (map.isEmpty()) return emptyList()
        return map.values.groupingBy { it }.eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }
    }

    fun myReactionFor(uid: String): String =
        reactions[uid]?.takeIf { it.isNotBlank() }
            ?: if (reactions.isEmpty()) reaction else ""
}

@Keep
@IgnoreExtraProperties
data class MediaChunk(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val memberUids: List<String> = emptyList(),
    val chunkIndex: Int = 0,
    val dataBase64: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallSession(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val callerId: String = "",
    val callerName: String = "",
    val callerColorHex: String = "#00A884",
    val calleeId: String = "",
    val calleeName: String = "",
    val calleeColorHex: String = "#128C7E",
    val memberUids: List<String> = emptyList(),
    val callType: String = CallKind.AUDIO.raw,
    val status: String = CallStatus.RINGING.raw,
    val callerMuted: Boolean = false,
    val calleeMuted: Boolean = false,
    val callerVideoOn: Boolean = false,
    val calleeVideoOn: Boolean = false,
    val durationSeconds: Int = 0,
    val offerSdp: String = "",
    val answerSdp: String = "",
    val mediaMode: String = "webrtc",
    val invitedUids: List<String> = emptyList(),
    val participantNames: Map<String, String> = emptyMap(),
    val privacyProtectionByUid: Map<String, Boolean> = emptyMap(),
    val lastScreenshotAlertByUid: String = "",
    val lastScreenshotAlertByName: String = "",
    val lastScreenshotAlertAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun kind(): CallKind = CallKind.fromRaw(callType)
    fun callStatus(): CallStatus = CallStatus.fromRaw(status)

    fun isSelfCall(): Boolean = callerId.isNotBlank() && callerId == calleeId && memberUids.distinct().size <= 1

    fun isPrivacyProtected(): Boolean = privacyProtectionByUid.values.any { it }

    fun isPrivacyProtectedBy(uid: String): Boolean = privacyProtectionByUid[uid] == true

    fun isIncomingFor(uid: String): Boolean =
        (calleeId == uid && callerId != uid && status == CallStatus.RINGING.raw) ||
            (uid in invitedUids && callerId != uid && status in listOf(CallStatus.RINGING.raw, CallStatus.CONNECTED.raw))

    fun participantCount(): Int = memberUids.distinct().size.coerceAtLeast(1)

    fun peerNameFor(currentUid: String): String {
        val base = if (callerId == currentUid) calleeName.ifBlank { "Friend" }
        else callerName.ifBlank { "Friend" }
        val extraCount = (memberUids.distinct().size - 2).coerceAtLeast(0)
        return if (extraCount > 0) "$base +$extraCount" else base
    }

    fun peerColorFor(currentUid: String): String =
        if (callerId == currentUid) calleeColorHex.ifBlank { "#128C7E" }
        else callerColorHex.ifBlank { "#00A884" }
}

@Keep
@IgnoreExtraProperties
data class CallIceCandidate(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val memberUids: List<String> = emptyList(),
    val role: String = "",
    val sdpMid: String = "",
    val sdpMLineIndex: Int = 0,
    val candidate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallVideoFrame(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val memberUids: List<String> = emptyList(),
    val role: String = "",
    val frameBase64: String = "",
    val seq: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallAudioChunk(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val memberUids: List<String> = emptyList(),
    val role: String = "",
    val audioBase64: String = "",
    val sampleRate: Int = 8000,
    val seq: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallTranslation(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val memberUids: List<String> = emptyList(),
    val sourceLang: String = "bn",
    val targetLang: String = "en",
    val originalText: String = "",
    val translatedText: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class ReactionAnimSize(val raw: String, val label: String, val scale: Float) {
    SMALL("small", "Small", 0.72f),
    MEDIUM("medium", "Medium", 1.0f),
    LARGE("large", "Large", 1.38f);

    companion object {
        fun fromRaw(raw: String?): ReactionAnimSize =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: MEDIUM
    }
}

object SupportedReactions {
    const val LIKE = "👍"
    const val LOVE = "❤️"
    const val HAHA = "😂"
    const val WOW = "😮"
    const val SAD = "😢"
    const val ANGRY = "😡"

    val PRIMARY = listOf(LIKE, LOVE, HAHA, WOW, SAD, ANGRY)
    val EXTRA = listOf("🙏", "🔥", "🎉", "👏", "🥰", "🤝", "💯", "✨", "😎", "🤔")

    fun normalize(emoji: String): String = emoji.trim().replace("\uFE0F", "")

    fun labelFor(emoji: String): String = when (normalize(emoji)) {
        normalize(LIKE) -> "Like"
        normalize(LOVE) -> "Love"
        normalize(HAHA) -> "Haha"
        normalize(WOW) -> "Wow"
        normalize(SAD) -> "Sad"
        normalize(ANGRY) -> "Angry"
        else -> "React"
    }

    fun keyFor(emoji: String): String = when (normalize(emoji)) {
        normalize(LIKE) -> "like"
        normalize(LOVE) -> "love"
        normalize(HAHA) -> "haha"
        normalize(WOW) -> "wow"
        normalize(SAD) -> "sad"
        normalize(ANGRY) -> "angry"
        else -> "other"
    }
}

data class ReactionSettings(
    val animationsEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val durationSeconds: Float = 2.0f,
    val size: ReactionAnimSize = ReactionAnimSize.MEDIUM,
    val soundVolume: Float = 0.8f,
    val enabledEmojis: Map<String, Boolean> = mapOf(
        "like" to true,
        "love" to true,
        "haha" to true,
        "wow" to true,
        "sad" to true,
        "angry" to true,
        "other" to true
    )
) {
    fun isEmojiEnabled(emoji: String): Boolean {
        if (!animationsEnabled) return false
        val key = SupportedReactions.keyFor(emoji)
        return enabledEmojis[key] ?: true
    }

    fun isEmojiSoundEnabled(emoji: String): Boolean {
        if (!soundEnabled || soundVolume <= 0.01f) return false
        val key = SupportedReactions.keyFor(emoji)
        return enabledEmojis[key] ?: true
    }

    companion object {
        val DURATION_OPTIONS = listOf(0.5f, 1.0f, 2.0f, 3.0f, 5.0f, 10.0f)
    }
}

@Keep
@IgnoreExtraProperties
data class UserSession(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val deviceId: String = "",
    val deviceName: String = "",
    val osVersion: String = "",
    val appVersion: String = "",
    val revoked: Boolean = false,
    @ServerTimestamp val lastActiveAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BlockedUserRecord(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val blockedUid: String = "",
    val displayName: String = "",
    val handle: String = "",
    val avatarColorHex: String = "#4F46E5",
    val restricted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ReportRecord(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val targetUid: String = "",
    val chatId: String = "",
    val reason: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

