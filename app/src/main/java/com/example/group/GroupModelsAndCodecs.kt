package com.example.group

import com.example.model.Chat
import com.example.model.ChatMessage
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Structured, compact JSON codecs carried inside existing Firestore ChatMessage.text
 * (max 2000 chars) so all Group Chat upgrades sync in real time across every group member
 * without weakening or breaking existing Firestore security rules.
 */
object GroupCodecPrefixes {
    const val GROUP_META = "GRPM1:"       // Group description, rules, roles, slow mode, permissions, invite token, limits (hidden control event)
    const val PIN_MESSAGE = "PINM1:"      // Pin/unpin message ID (hidden control event)
    const val EDIT_HISTORY = "EDTH1:"     // Tracks previous text of an edited message (hidden control event)
    const val EVENT_RSVP = "RSVP1:"       // Interested / Going / Not Going RSVP for an event (hidden control event)
    const val TASK_STATUS = "TSTS1:"      // Status toggle for a shared to-do task (hidden control event)
    const val AUDIT_LOG = "AUDT1:"        // Admin action audit entry (hidden control event)
    const val ANNOUNCEMENT = "ANNC1:"     // Visible rich Admin Announcement card
    const val EVENT = "EVNT1:"            // Visible rich Group Event card
    const val TASK = "TASK1:"             // Visible rich Shared To-Do Task card
    const val NOTE = "NOTE1:"             // Visible rich Shared Group Note card
    const val BOOKMARK_LINK = "BMKL1:"    // Visible Bookmarked Resource / Link
    const val RICH_POLL_META = "RPOL1:"   // Rich poll metadata prefix stored in poll question text

    fun isHiddenControlMessage(text: String): Boolean {
        return text.startsWith(GROUP_META) ||
            text.startsWith(PIN_MESSAGE) ||
            text.startsWith(EDIT_HISTORY) ||
            text.startsWith(EVENT_RSVP) ||
            text.startsWith(TASK_STATUS) ||
            text.startsWith(AUDIT_LOG)
    }

    fun isVisibleCardMessage(text: String): Boolean {
        return text.startsWith(ANNOUNCEMENT) ||
            text.startsWith(EVENT) ||
            text.startsWith(TASK) ||
            text.startsWith(NOTE) ||
            text.startsWith(BOOKMARK_LINK)
    }
}

enum class GroupRole(val label: String) {
    OWNER("Owner"),
    ADMIN("Admin"),
    MODERATOR("Moderator"),
    MEMBER("Member")
}

enum class RsvpStatus(val label: String) {
    GOING("Going"),
    INTERESTED("Interested"),
    NOT_GOING("Not Going")
}

enum class TaskPriority(val label: String) {
    LOW("Low"),
    NORMAL("Normal"),
    HIGH("High")
}

data class GroupMetaState(
    val description: String = "",
    val rules: String = "",
    val coverColorHex: String = "#3B82F6",
    val groupThemeId: String = "default",
    val adminUids: Set<String> = emptySet(),
    val moderatorUids: Set<String> = emptySet(),
    val bannedUids: Set<String> = emptySet(),
    val restrictedUntilMs: Map<String, Long> = emptyMap(),
    val pendingApprovalUids: Set<String> = emptySet(),
    val slowModeSeconds: Int = 0,
    val adminOnlyMessaging: Boolean = false,
    val requireMemberApproval: Boolean = false,
    val disableForwarding: Boolean = false,
    val disableCopy: Boolean = false,
    val sensitiveMediaGuard: Boolean = false,
    val allowVoterList: Boolean = true,
    val maxMembers: Int = 20,
    val inviteCode: String = "",
    val inviteExpiresAtMs: Long = 0L,
    val inviteRevoked: Boolean = false,
    val transferredOwnerUid: String = ""
) {
    fun effectiveOwnerUid(chat: Chat): String =
        transferredOwnerUid.ifBlank { chat.createdBy }

    fun roleOf(uid: String, chat: Chat): GroupRole = when {
        uid == effectiveOwnerUid(chat) -> GroupRole.OWNER
        uid in adminUids -> GroupRole.ADMIN
        uid in moderatorUids -> GroupRole.MODERATOR
        else -> GroupRole.MEMBER
    }

    fun isAdminOrOwner(uid: String, chat: Chat): Boolean =
        roleOf(uid, chat) in setOf(GroupRole.OWNER, GroupRole.ADMIN)

    fun isStaff(uid: String, chat: Chat): Boolean =
        roleOf(uid, chat) in setOf(GroupRole.OWNER, GroupRole.ADMIN, GroupRole.MODERATOR)

    fun isRestrictedNow(uid: String, nowMs: Long = System.currentTimeMillis()): Boolean =
        (restrictedUntilMs[uid] ?: 0L) > nowMs

    fun canSendMessage(uid: String, chat: Chat, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (uid in bannedUids) return false
        if (isRestrictedNow(uid, nowMs)) return false
        if (adminOnlyMessaging && !isStaff(uid, chat)) return false
        return true
    }

    fun toJson(updatedAtMs: Long = System.currentTimeMillis()): String {
        val obj = JSONObject()
        obj.put("d", description.take(260))
        obj.put("r", rules.take(360))
        obj.put("cc", coverColorHex)
        obj.put("gt", groupThemeId)
        obj.put("adm", JSONArray(adminUids.take(15)))
        obj.put("mod", JSONArray(moderatorUids.take(15)))
        obj.put("ban", JSONArray(bannedUids.take(20)))
        val rst = JSONObject()
        restrictedUntilMs.entries.take(20).forEach { (k, v) -> rst.put(k, v) }
        obj.put("rst", rst)
        obj.put("pnd", JSONArray(pendingApprovalUids.take(20)))
        obj.put("slw", slowModeSeconds.coerceIn(0, 3600))
        obj.put("aom", adminOnlyMessaging)
        obj.put("rma", requireMemberApproval)
        obj.put("dfw", disableForwarding)
        obj.put("dcp", disableCopy)
        obj.put("smg", sensitiveMediaGuard)
        obj.put("avl", allowVoterList)
        obj.put("mx", maxMembers.coerceIn(2, 20))
        obj.put("inv", inviteCode.take(24))
        obj.put("ixp", inviteExpiresAtMs)
        obj.put("irv", inviteRevoked)
        if (transferredOwnerUid.isNotBlank()) obj.put("own", transferredOwnerUid)
        obj.put("t", updatedAtMs)
        return GroupCodecPrefixes.GROUP_META + obj.toString()
    }

    companion object {
        fun fromEncoded(raw: String): GroupMetaState? {
            if (!raw.startsWith(GroupCodecPrefixes.GROUP_META)) return null
            return runCatching {
                val obj = JSONObject(raw.removePrefix(GroupCodecPrefixes.GROUP_META))
                fun strSet(key: String): Set<String> {
                    val arr = obj.optJSONArray(key) ?: return emptySet()
                    return (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }.toSet()
                }
                val rstMap = mutableMapOf<String, Long>()
                val rstObj = obj.optJSONObject("rst")
                if (rstObj != null) {
                    val keys = rstObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        rstMap[k] = rstObj.optLong(k, 0L)
                    }
                }
                GroupMetaState(
                    description = obj.optString("d", ""),
                    rules = obj.optString("r", ""),
                    coverColorHex = obj.optString("cc", "#3B82F6"),
                    groupThemeId = obj.optString("gt", "default"),
                    adminUids = strSet("adm"),
                    moderatorUids = strSet("mod"),
                    bannedUids = strSet("ban"),
                    restrictedUntilMs = rstMap,
                    pendingApprovalUids = strSet("pnd"),
                    slowModeSeconds = obj.optInt("slw", 0),
                    adminOnlyMessaging = obj.optBoolean("aom", false),
                    requireMemberApproval = obj.optBoolean("rma", false),
                    disableForwarding = obj.optBoolean("dfw", false),
                    disableCopy = obj.optBoolean("dcp", false),
                    sensitiveMediaGuard = obj.optBoolean("smg", false),
                    allowVoterList = obj.optBoolean("avl", true),
                    maxMembers = obj.optInt("mx", 20).coerceIn(2, 20),
                    inviteCode = obj.optString("inv", ""),
                    inviteExpiresAtMs = obj.optLong("ixp", 0L),
                    inviteRevoked = obj.optBoolean("irv", false),
                    transferredOwnerUid = obj.optString("own", "")
                )
            }.getOrNull()
        }
    }
}

data class GroupAnnouncement(
    val id: String = UUID.randomUUID().toString().take(10),
    val messageId: String = "",
    val title: String,
    val body: String,
    val authorId: String = "",
    val authorName: String = "",
    val pinned: Boolean = true,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    fun encode(): String = GroupCodecPrefixes.ANNOUNCEMENT + JSONObject().apply {
        put("id", id)
        put("ti", title.take(120))
        put("bd", body.take(1200))
        put("pn", pinned)
        put("t", createdAtMs)
    }.toString()

    companion object {
        fun decode(raw: String, msg: ChatMessage? = null): GroupAnnouncement? {
            if (!raw.startsWith(GroupCodecPrefixes.ANNOUNCEMENT)) return null
            return runCatching {
                val obj = JSONObject(raw.removePrefix(GroupCodecPrefixes.ANNOUNCEMENT))
                GroupAnnouncement(
                    id = obj.optString("id", msg?.id.orEmpty()),
                    messageId = msg?.id.orEmpty(),
                    title = obj.optString("ti", "Announcement"),
                    body = obj.optString("bd", ""),
                    authorId = msg?.senderId.orEmpty(),
                    authorName = msg?.senderName.orEmpty(),
                    pinned = obj.optBoolean("pn", true),
                    createdAtMs = obj.optLong("t", msg?.createdAt?.toDate()?.time ?: 0L)
                )
            }.getOrNull()
        }
    }
}

data class GroupEvent(
    val id: String = UUID.randomUUID().toString().take(10),
    val messageId: String = "",
    val title: String,
    val description: String = "",
    val location: String = "",
    val startAtMs: Long,
    val createdByUid: String = "",
    val createdByName: String = "",
    val rsvps: Map<String, RsvpStatus> = emptyMap()
) {
    fun encode(): String = GroupCodecPrefixes.EVENT + JSONObject().apply {
        put("id", id)
        put("ti", title.take(120))
        put("ds", description.take(600))
        put("lc", location.take(140))
        put("st", startAtMs)
    }.toString()

    companion object {
        fun decode(raw: String, msg: ChatMessage? = null): GroupEvent? {
            if (!raw.startsWith(GroupCodecPrefixes.EVENT)) return null
            return runCatching {
                val obj = JSONObject(raw.removePrefix(GroupCodecPrefixes.EVENT))
                GroupEvent(
                    id = obj.optString("id", msg?.id.orEmpty()),
                    messageId = msg?.id.orEmpty(),
                    title = obj.optString("ti", "Group Event"),
                    description = obj.optString("ds", ""),
                    location = obj.optString("lc", ""),
                    startAtMs = obj.optLong("st", System.currentTimeMillis() + 3600_000L),
                    createdByUid = msg?.senderId.orEmpty(),
                    createdByName = msg?.senderName.orEmpty()
                )
            }.getOrNull()
        }

        fun encodeRsvp(eventId: String, status: RsvpStatus): String =
            GroupCodecPrefixes.EVENT_RSVP + JSONObject().apply {
                put("eid", eventId)
                put("st", status.name)
                put("t", System.currentTimeMillis())
            }.toString()

        fun decodeRsvp(raw: String): Pair<String, RsvpStatus>? {
            if (!raw.startsWith(GroupCodecPrefixes.EVENT_RSVP)) return null
            return runCatching {
                val obj = JSONObject(raw.removePrefix(GroupCodecPrefixes.EVENT_RSVP))
                val eid = obj.optString("eid")
                val st = RsvpStatus.valueOf(obj.optString("st", RsvpStatus.INTERESTED.name))
                if (eid.isBlank()) null else eid to st
            }.getOrNull()
        }
    }
}

data class GroupTaskItem(
    val id: String = UUID.randomUUID().toString().take(10),
    val messageId: String = "",
    val title: String,
    val assignedToUid: String = "",
    val assignedToName: String = "",
    val deadlineMs: Long = 0L,
    val priority: TaskPriority = TaskPriority.NORMAL,
    val completed: Boolean = false,
    val createdByUid: String = "",
    val createdByName: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
) {
    fun encode(): String = GroupCodecPrefixes.TASK + JSONObject().apply {
        put("id", id)
        put("ti", title.take(220))
        put("au", assignedToUid)
        put("an", assignedToName.take(60))
        put("dl", deadlineMs)
        put("pr", priority.name)
        put("t", createdAtMs)
    }.toString()

    companion object {
        fun decode(raw: String, msg: ChatMessage? = null): GroupTaskItem? {
            if (!raw.startsWith(GroupCodecPrefixes.TASK)) return null
            return runCatching {
                val obj = JSONObject(raw.removePrefix(GroupCodecPrefixes.TASK))
                GroupTaskItem(
                    id = obj.optString("id", msg?.id.orEmpty()),
                    messageId = msg?.id.orEmpty(),
                    title = obj.optString("ti", "Task"),
                    assignedToUid = obj.optString("au", ""),
                    assignedToName = obj.optString("an", ""),
                    deadlineMs = obj.optLong("dl", 0L),
                    priority = runCatching { TaskPriority.valueOf(obj.optString("pr", "NORMAL")) }
                        .getOrDefault(TaskPriority.NORMAL),
                    createdByUid = msg?.senderId.orEmpty(),
                    createdByName = msg?.senderName.orEmpty(),
                    createdAtMs = obj.optLong("t", msg?.createdAt?.toDate()?.time ?: 0L)
                )
            }.getOrNull()
        }

        fun encodeStatus(taskId: String, completed: Boolean): String =
            GroupCodecPrefixes.TASK_STATUS + JSONObject().apply {
                put("tid", taskId)
                put("dn", completed)
                put("t", System.currentTimeMillis())
            }.toString()

        fun decodeStatus(raw: String): Pair<String, Boolean>? {
            if (!raw.startsWith(GroupCodecPrefixes.TASK_STATUS)) return null
            return runCatching {
                val obj = JSONObject(raw.removePrefix(GroupCodecPrefixes.TASK_STATUS))
                val tid = obj.optString("tid")
                if (tid.isBlank()) null else tid to obj.optBoolean("dn", false)
            }.getOrNull()
        }
    }
}

data class GroupNoteItem(
    val id: String = UUID.randomUUID().toString().take(10),
    val messageId: String = "",
    val title: String,
    val content: String,
    val authorId: String = "",
    val authorName: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
) {
    fun encode(): String = GroupCodecPrefixes.NOTE + JSONObject().apply {
        put("id", id)
        put("ti", title.take(120))
        put("ct", content.take(1400))
        put("t", createdAtMs)
    }.toString()

    companion object {
        fun decode(raw: String, msg: ChatMessage? = null): GroupNoteItem? {
            if (!raw.startsWith(GroupCodecPrefixes.NOTE)) return null
            return runCatching {
                val obj = JSONObject(raw.removePrefix(GroupCodecPrefixes.NOTE))
                GroupNoteItem(
                    id = obj.optString("id", msg?.id.orEmpty()),
                    messageId = msg?.id.orEmpty(),
                    title = obj.optString("ti", "Note"),
                    content = obj.optString("ct", ""),
                    authorId = msg?.senderId.orEmpty(),
                    authorName = msg?.senderName.orEmpty(),
                    createdAtMs = obj.optLong("t", msg?.createdAt?.toDate()?.time ?: 0L)
                )
            }.getOrNull()
        }
    }
}

data class GroupAuditEntry(
    val action: String,
    val actorName: String,
    val targetName: String = "",
    val timestampMs: Long = System.currentTimeMillis()
) {
    fun encode(): String = GroupCodecPrefixes.AUDIT_LOG + JSONObject().apply {
        put("ac", action.take(160))
        put("an", actorName.take(60))
        put("tn", targetName.take(60))
        put("t", timestampMs)
    }.toString()

    companion object {
        fun decode(raw: String, msg: ChatMessage? = null): GroupAuditEntry? {
            if (!raw.startsWith(GroupCodecPrefixes.AUDIT_LOG)) return null
            return runCatching {
                val obj = JSONObject(raw.removePrefix(GroupCodecPrefixes.AUDIT_LOG))
                GroupAuditEntry(
                    action = obj.optString("ac", ""),
                    actorName = obj.optString("an", msg?.senderName.orEmpty()),
                    targetName = obj.optString("tn", ""),
                    timestampMs = obj.optLong("t", msg?.createdAt?.toDate()?.time ?: 0L)
                )
            }.getOrNull()
        }
    }
}

data class EditHistoryEntry(
    val targetMessageId: String,
    val previousText: String,
    val editedAtMs: Long = System.currentTimeMillis()
) {
    fun encode(): String = GroupCodecPrefixes.EDIT_HISTORY + JSONObject().apply {
        put("mid", targetMessageId)
        put("tx", previousText.take(1500))
        put("t", editedAtMs)
    }.toString()

    companion object {
        fun decode(raw: String): EditHistoryEntry? {
            if (!raw.startsWith(GroupCodecPrefixes.EDIT_HISTORY)) return null
            return runCatching {
                val obj = JSONObject(raw.removePrefix(GroupCodecPrefixes.EDIT_HISTORY))
                val mid = obj.optString("mid")
                val tx = obj.optString("tx")
                if (mid.isBlank() || tx.isBlank()) null else EditHistoryEntry(mid, tx, obj.optLong("t", 0L))
            }.getOrNull()
        }
    }
}

data class RichPollConfig(
    val question: String,
    val multipleChoice: Boolean = false,
    val anonymous: Boolean = false,
    val allowVoteChange: Boolean = true,
    val showVoters: Boolean = true,
    val closed: Boolean = false,
    val expiresAtMs: Long = 0L
) {
    fun encodeQuestion(): String {
        val obj = JSONObject().apply {
            put("q", question.take(400))
            put("mc", multipleChoice)
            put("an", anonymous)
            put("vc", allowVoteChange)
            put("sv", showVoters)
            put("cl", closed)
            put("ex", expiresAtMs)
        }
        return GroupCodecPrefixes.RICH_POLL_META + obj.toString()
    }

    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        expiresAtMs > 0L && nowMs > expiresAtMs

    companion object {
        fun decodeFromQuestion(raw: String): RichPollConfig {
            if (!raw.startsWith(GroupCodecPrefixes.RICH_POLL_META)) {
                return RichPollConfig(question = raw)
            }
            return runCatching {
                val obj = JSONObject(raw.removePrefix(GroupCodecPrefixes.RICH_POLL_META))
                RichPollConfig(
                    question = obj.optString("q", raw),
                    multipleChoice = obj.optBoolean("mc", false),
                    anonymous = obj.optBoolean("an", false),
                    allowVoteChange = obj.optBoolean("vc", true),
                    showVoters = obj.optBoolean("sv", true),
                    closed = obj.optBoolean("cl", false),
                    expiresAtMs = obj.optLong("ex", 0L)
                )
            }.getOrDefault(RichPollConfig(question = raw))
        }
    }
}

data class GroupActivityStats(
    val totalMessages: Int = 0,
    val messagesToday: Int = 0,
    val messagesLast7Days: Int = 0,
    val mediaCount: Int = 0,
    val voiceCount: Int = 0,
    val pollCount: Int = 0,
    val deletedCount: Int = 0,
    val topMembers: List<Pair<String, Int>> = emptyList()
)

data class FoldedGroupState(
    val meta: GroupMetaState = GroupMetaState(),
    val pinnedMessageIds: List<String> = emptyList(),
    val announcements: List<GroupAnnouncement> = emptyList(),
    val events: List<GroupEvent> = emptyList(),
    val tasks: List<GroupTaskItem> = emptyList(),
    val notes: List<GroupNoteItem> = emptyList(),
    val auditLogs: List<GroupAuditEntry> = emptyList(),
    val editHistoryByMessageId: Map<String, List<EditHistoryEntry>> = emptyMap(),
    val threadCountByParentId: Map<String, Int> = emptyMap(),
    val lastSentAtByUid: Map<String, Long> = emptyMap(),
    val stats: GroupActivityStats = GroupActivityStats()
)

object GroupStateFolder {
    fun encodePinToggle(messageId: String, pinned: Boolean): String =
        GroupCodecPrefixes.PIN_MESSAGE + JSONObject().apply {
            put("mid", messageId)
            put("pn", pinned)
            put("t", System.currentTimeMillis())
        }.toString()

    fun fold(chat: Chat?, messages: List<ChatMessage>): FoldedGroupState {
        if (chat == null) return FoldedGroupState()
        val ordered = messages.sortedBy { it.createdAt?.toDate()?.time ?: 0L }

        var meta = GroupMetaState()
        val pinnedSet = linkedSetOf<String>()
        val announcements = mutableListOf<GroupAnnouncement>()
        val eventsMap = linkedMapOf<String, GroupEvent>()
        val tasksMap = linkedMapOf<String, GroupTaskItem>()
        val notes = mutableListOf<GroupNoteItem>()
        val auditLogs = mutableListOf<GroupAuditEntry>()
        val editHistory = mutableMapOf<String, MutableList<EditHistoryEntry>>()
        val threadCounts = mutableMapOf<String, Int>()
        val lastSent = mutableMapOf<String, Long>()
        val countsByMember = mutableMapOf<String, Int>()

        val nowMs = System.currentTimeMillis()
        val dayMs = 86_400_000L
        var totalVisible = 0
        var today = 0
        var week = 0
        var media = 0
        var voice = 0
        var polls = 0
        var deleted = 0

        for (msg in ordered) {
            val text = msg.text
            val ts = msg.createdAt?.toDate()?.time ?: 0L
            if (msg.deleted) {
                deleted++
                continue
            }

            if (text.startsWith(GroupCodecPrefixes.GROUP_META)) {
                // Only Owner or existing Admin may mutate group meta/roles/settings.
                if (meta.isAdminOrOwner(msg.senderId, chat)) {
                    GroupMetaState.fromEncoded(text)?.let { updated ->
                        // Prevent non-owner admins from reassigning ownership.
                        meta = if (msg.senderId == meta.effectiveOwnerUid(chat)) {
                            updated
                        } else {
                            updated.copy(transferredOwnerUid = meta.transferredOwnerUid)
                        }
                    }
                }
                continue
            }

            if (text.startsWith(GroupCodecPrefixes.PIN_MESSAGE)) {
                if (meta.isStaff(msg.senderId, chat) || chat.memberUids.contains(msg.senderId)) {
                    runCatching {
                        val obj = JSONObject(text.removePrefix(GroupCodecPrefixes.PIN_MESSAGE))
                        val mid = obj.optString("mid")
                        val pn = obj.optBoolean("pn", true)
                        if (mid.isNotBlank()) {
                            if (pn) pinnedSet.add(mid) else pinnedSet.remove(mid)
                        }
                    }
                }
                continue
            }

            if (text.startsWith(GroupCodecPrefixes.EDIT_HISTORY)) {
                EditHistoryEntry.decode(text)?.let { entry ->
                    editHistory.getOrPut(entry.targetMessageId) { mutableListOf() }.add(entry)
                }
                continue
            }

            if (text.startsWith(GroupCodecPrefixes.EVENT_RSVP)) {
                GroupEvent.decodeRsvp(text)?.let { (eventId, status) ->
                    eventsMap[eventId]?.let { existing ->
                        eventsMap[eventId] = existing.copy(rsvps = existing.rsvps + (msg.senderId to status))
                    }
                }
                continue
            }

            if (text.startsWith(GroupCodecPrefixes.TASK_STATUS)) {
                GroupTaskItem.decodeStatus(text)?.let { (taskId, done) ->
                    tasksMap[taskId]?.let { existing ->
                        tasksMap[taskId] = existing.copy(completed = done)
                    }
                }
                continue
            }

            if (text.startsWith(GroupCodecPrefixes.AUDIT_LOG)) {
                GroupAuditEntry.decode(text, msg)?.let { auditLogs.add(it) }
                continue
            }

            if (text.startsWith(GroupCodecPrefixes.ANNOUNCEMENT)) {
                GroupAnnouncement.decode(text, msg)?.let { announcements.add(it) }
            } else if (text.startsWith(GroupCodecPrefixes.EVENT)) {
                GroupEvent.decode(text, msg)?.let { eventsMap[it.id] = it }
            } else if (text.startsWith(GroupCodecPrefixes.TASK)) {
                GroupTaskItem.decode(text, msg)?.let { tasksMap[it.id] = it }
            } else if (text.startsWith(GroupCodecPrefixes.NOTE)) {
                GroupNoteItem.decode(text, msg)?.let { notes.add(it) }
            }

            // Track normal visible message stats & thread counts
            totalVisible++
            if (ts > 0L) {
                val age = nowMs - ts
                if (age <= dayMs) today++
                if (age <= 7L * dayMs) week++
                val prev = lastSent[msg.senderId] ?: 0L
                if (ts > prev) lastSent[msg.senderId] = ts
            }
            val senderLabel = msg.senderName.ifBlank { "Member" }
            countsByMember[senderLabel] = (countsByMember[senderLabel] ?: 0) + 1
            when (msg.messageType) {
                "image", "video", "file", "document" -> media++
                "voice" -> voice++
                "poll" -> polls++
            }
            if (msg.replyToMessageId.isNotBlank()) {
                threadCounts[msg.replyToMessageId] = (threadCounts[msg.replyToMessageId] ?: 0) + 1
            }
        }

        val topMembers = countsByMember.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { it.key to it.value }

        return FoldedGroupState(
            meta = meta,
            pinnedMessageIds = pinnedSet.toList().reversed(),
            announcements = announcements.reversed(),
            events = eventsMap.values.sortedBy { it.startAtMs },
            tasks = tasksMap.values.sortedBy { it.completed },
            notes = notes.reversed(),
            auditLogs = auditLogs.reversed().take(50),
            editHistoryByMessageId = editHistory,
            threadCountByParentId = threadCounts,
            lastSentAtByUid = lastSent,
            stats = GroupActivityStats(
                totalMessages = totalVisible,
                messagesToday = today,
                messagesLast7Days = week,
                mediaCount = media,
                voiceCount = voice,
                pollCount = polls,
                deletedCount = deleted,
                topMembers = topMembers
            )
        )
    }
}

object MentionHelper {
    private val MENTION_REGEX = Regex("""@([A-Za-z0-9_.\u0980-\u09FF]+)""")

    fun activeTokenAtEnd(input: String): String? {
        val lastAt = input.lastIndexOf('@')
        if (lastAt < 0) return null
        if (lastAt > 0 && !input[lastAt - 1].isWhitespace()) return null
        val tail = input.substring(lastAt + 1)
        if (tail.any { it.isWhitespace() }) return null
        return tail
    }

    fun replaceActiveToken(input: String, replacement: String): String {
        val lastAt = input.lastIndexOf('@')
        if (lastAt < 0) return input
        return input.substring(0, lastAt) + "@$replacement "
    }

    fun extractMentions(text: String): List<String> =
        MENTION_REGEX.findAll(text).map { it.groupValues[1].lowercase() }.distinct().toList()

    fun mentionsUser(text: String, myDisplayName: String, myHandle: String, isAdmin: Boolean): Boolean {
        val list = extractMentions(text)
        if (list.isEmpty()) return false
        if ("everyone" in list || "all" in list) return true
        if (isAdmin && ("admins" in list || "admin" in list)) return true
        val normName = myDisplayName.lowercase().replace(" ", "")
        val normHandle = myHandle.lowercase().removePrefix("@")
        return list.any { token ->
            (normHandle.isNotBlank() && token == normHandle) ||
                (normName.isNotBlank() && normName.contains(token))
        }
    }
}

fun readableGroupPreview(text: String): String {
    return when {
        text.startsWith(GroupCodecPrefixes.ANNOUNCEMENT) -> {
            val a = GroupAnnouncement.decode(text)
            "📢 Announcement: ${a?.title.orEmpty().ifBlank { "Update" }}"
        }
        text.startsWith(GroupCodecPrefixes.EVENT) -> {
            val e = GroupEvent.decode(text)
            "📅 Event: ${e?.title.orEmpty().ifBlank { "Upcoming" }}"
        }
        text.startsWith(GroupCodecPrefixes.TASK) -> {
            val t = GroupTaskItem.decode(text)
            "✅ Task: ${t?.title.orEmpty().ifBlank { "To-do" }}"
        }
        text.startsWith(GroupCodecPrefixes.NOTE) -> {
            val n = GroupNoteItem.decode(text)
            "📝 Note: ${n?.title.orEmpty().ifBlank { "Group Note" }}"
        }
        text.startsWith(GroupCodecPrefixes.RICH_POLL_META) -> {
            "📊 Poll: ${RichPollConfig.decodeFromQuestion(text).question}"
        }
        GroupCodecPrefixes.isHiddenControlMessage(text) -> "Group updated"
        else -> text
    }
}
