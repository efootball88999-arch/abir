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
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isOnlineNow(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val atMillis = lastSeenAt?.toDate()?.time ?: return false
        return (nowMillis - atMillis) in 0L..120_000L
    }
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
    val replyToMessageId: String = "",
    val replyToSenderName: String = "",
    val replyToText: String = "",
    val reaction: String = "",
    val pollOptions: List<String> = emptyList(),
    val pollVotes: Map<String, Int> = emptyMap(),
    val starredByUids: List<String> = emptyList(),
    val readByUids: List<String> = emptyList(),
    val edited: Boolean = false,
    val deleted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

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
data class StatusUpdate(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorAvatarColor: String = "#00A884",
    val text: String = "",
    val backgroundHex: String = "#075E54",
    val viewerUids: List<String> = emptyList(),
    val viewedByUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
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
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun kind(): CallKind = CallKind.fromRaw(callType)
    fun callStatus(): CallStatus = CallStatus.fromRaw(status)

    fun isSelfCall(): Boolean = callerId.isNotBlank() && callerId == calleeId && memberUids.distinct().size <= 1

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
