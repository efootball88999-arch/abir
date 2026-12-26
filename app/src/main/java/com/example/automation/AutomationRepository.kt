package com.example.automation

import android.content.Context
import android.util.Log
import com.example.R
import com.example.model.Chat
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

private const val REPO_TAG = "AutomationRepo"
const val AUTO_REPLY_MSG_PREFIX = "ar_"
const val SCHEDULED_MSG_PREFIX = "sch_"

class AutomationRepository(private val context: Context) {

    private val db: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
    }

    private fun requireUid(): String =
        Firebase.auth.currentUser?.uid ?: throw IllegalStateException("Please sign in first.")

    private fun scheduledCol(uid: String) =
        db.collection("users").document(uid).collection("scheduledMessages")

    private fun rulesCol(uid: String) =
        db.collection("users").document(uid).collection("autoReplyRules")

    private fun historyCol(uid: String) =
        db.collection("users").document(uid).collection("autoReplyHistory")

    private fun configDoc(uid: String) =
        db.collection("users").document(uid).collection("settings").document("autoReplyConfig")

    fun observeScheduledMessages(uid: String): Flow<List<ScheduledMessageRecord>> = callbackFlow {
        if (uid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = scheduledCol(uid)
            .orderBy("scheduledAtMs", Query.Direction.ASCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(REPO_TAG, "observeScheduledMessages error", err)
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.toObjects(
                    ScheduledMessageRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeAutoReplyRules(uid: String): Flow<List<AutoReplyRule>> = callbackFlow {
        if (uid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = rulesCol(uid)
            .orderBy("priority", Query.Direction.DESCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(REPO_TAG, "observeAutoReplyRules error", err)
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.toObjects(
                    AutoReplyRule::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeAutoReplyHistory(uid: String): Flow<List<AutoReplyHistoryItem>> = callbackFlow {
        if (uid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = historyCol(uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(100)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(REPO_TAG, "observeAutoReplyHistory error", err)
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.toObjects(
                    AutoReplyHistoryItem::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeAutoReplyConfig(uid: String): Flow<AutoReplyConfig> = callbackFlow {
        if (uid.isBlank()) {
            trySend(AutoReplyConfig())
            close()
            return@callbackFlow
        }
        val reg = configDoc(uid).addSnapshotListener { snap, err ->
            if (err != null || snap == null || !snap.exists()) {
                trySend(AutoReplyConfig(ownerId = uid))
                return@addSnapshotListener
            }
            val cfg = snap.toObject(
                AutoReplyConfig::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: AutoReplyConfig(ownerId = uid)
            trySend(cfg)
        }
        awaitClose { reg.remove() }
    }

    suspend fun saveScheduledMessage(record: ScheduledMessageRecord, isNew: Boolean): Result<String> = try {
        val uid = requireUid()
        if (record.targetChatIds.isEmpty()) {
            return Result.failure(IllegalArgumentException("Select at least one person or group."))
        }
        if (record.text.isBlank() && record.mediaBase64.isBlank() && record.localMediaUri.isBlank() && record.fileName.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter a message or attach a file."))
        }
        val docRef = if (isNew || record.id.isBlank()) scheduledCol(uid).document() else scheduledCol(uid).document(record.id)
        val payload = hashMapOf<String, Any>(
            "ownerId" to uid,
            "uniqueMessageId" to record.uniqueMessageId.ifBlank { UUID.randomUUID().toString().replace("-", "").take(24) }.take(80),
            "targetChatIds" to record.targetChatIds.take(20),
            "targetChatTitles" to record.targetChatTitles.take(20).ifEmpty { listOf("Chat") },
            "text" to record.text.take(2000),
            "messageType" to record.messageType.takeIf { it in listOf("text", "image", "video", "file", "document") }.orEmpty().ifBlank { "text" },
            "scheduledAtMs" to record.scheduledAtMs.coerceAtLeast(0L),
            "timeZoneId" to record.timeZoneId.ifBlank { "UTC" }.take(64),
            "recurrence" to RecurrenceRule.fromRaw(record.recurrence).raw,
            "customIntervalHours" to record.customIntervalHours.coerceIn(0, 8760),
            "status" to ScheduledMessageStatus.fromRaw(record.status).raw,
            "retryCount" to record.retryCount.coerceIn(0, 20),
            "maxRetries" to record.maxRetries.coerceIn(1, 10),
            "sentCount" to record.sentCount.coerceIn(0, 1000000),
            "lastSentAtMs" to record.lastSentAtMs.coerceAtLeast(0L),
            "lastError" to record.lastError.take(500),
            "createdByName" to record.createdByName.ifBlank { "User" }.take(60),
            "secretChatAllowed" to record.secretChatAllowed,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (record.mediaBase64.isNotBlank()) payload["mediaBase64"] = record.mediaBase64.take(650_000)
        if (record.thumbBase64.isNotBlank()) payload["thumbBase64"] = record.thumbBase64.take(140_000)
        if (record.mediaMimeType.isNotBlank()) payload["mediaMimeType"] = record.mediaMimeType.take(128)
        if (record.fileName.isNotBlank()) payload["fileName"] = record.fileName.take(240)
        if (record.fileSizeBytes > 0L) payload["fileSizeBytes"] = record.fileSizeBytes.coerceAtMost(104_857_600L)
        if (record.localMediaUri.isNotBlank()) payload["localMediaUri"] = record.localMediaUri.take(500)

        if (isNew || record.id.isBlank()) {
            payload["createdAt"] = FieldValue.serverTimestamp()
            docRef.set(payload).await()
        } else {
            val existing = docRef.get().await()
            if (existing.exists()) {
                val origCreated = existing.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()
                payload["createdAt"] = origCreated
            } else {
                payload["createdAt"] = FieldValue.serverTimestamp()
            }
            docRef.set(payload).await()
        }
        Result.success(docRef.id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(REPO_TAG, "saveScheduledMessage failed", e)
        Result.failure(e)
    }

    suspend fun duplicateScheduledMessage(record: ScheduledMessageRecord): Result<String> {
        val copy = record.copy(
            id = "",
            uniqueMessageId = UUID.randomUUID().toString().replace("-", "").take(24),
            status = ScheduledMessageStatus.PENDING.raw,
            scheduledAtMs = maxOf(record.scheduledAtMs, System.currentTimeMillis() + 10 * 60 * 1000L),
            retryCount = 0,
            sentCount = 0,
            lastSentAtMs = 0L,
            lastError = ""
        )
        return saveScheduledMessage(copy, isNew = true)
    }

    suspend fun deleteScheduledMessage(scheduleId: String): Result<Unit> = try {
        scheduledCol(requireUid()).document(scheduleId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun saveAutoReplyRule(rule: AutoReplyRule, isNew: Boolean): Result<String> = try {
        val uid = requireUid()
        val cleanTriggers = rule.triggers.map { it.trim() }.filter { it.isNotBlank() }.take(40)
        if (rule.title.isBlank()) return Result.failure(IllegalArgumentException("Enter a rule title."))
        if (cleanTriggers.isEmpty()) return Result.failure(IllegalArgumentException("Add at least one trigger message."))
        if (rule.replyText.isBlank()) return Result.failure(IllegalArgumentException("Enter an auto reply message."))

        val docRef = if (isNew || rule.id.isBlank()) rulesCol(uid).document() else rulesCol(uid).document(rule.id)
        val payload = hashMapOf<String, Any>(
            "ownerId" to uid,
            "title" to rule.title.trim().take(80),
            "triggers" to cleanTriggers,
            "replyText" to rule.replyText.trim().take(1500),
            "matchMode" to AutoReplyMatchMode.fromRaw(rule.matchMode).raw,
            "priority" to rule.priority.coerceIn(1, 100),
            "enabled" to rule.enabled,
            "cooldownSeconds" to rule.cooldownSeconds.coerceIn(0, 86400),
            "targetChatIds" to rule.targetChatIds.take(40),
            "scope" to AutoReplyScope.fromRaw(rule.scope).raw,
            "hitCount" to rule.hitCount.coerceIn(0, 10_000_000),
            "lastTriggeredAtMs" to rule.lastTriggeredAtMs.coerceAtLeast(0L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (isNew || rule.id.isBlank()) {
            payload["createdAt"] = FieldValue.serverTimestamp()
        } else {
            val existing = docRef.get().await()
            payload["createdAt"] = existing.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()
        }
        docRef.set(payload).await()
        Result.success(docRef.id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(REPO_TAG, "saveAutoReplyRule failed", e)
        Result.failure(e)
    }

    suspend fun deleteAutoReplyRule(ruleId: String): Result<Unit> = try {
        rulesCol(requireUid()).document(ruleId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun seedExampleRules(): Result<Int> = try {
        val uid = requireUid()
        val examples = AutomationDefaults.exampleRules(uid)
        var added = 0
        examples.forEach { rule ->
            val res = saveAutoReplyRule(rule, isNew = true)
            if (res.isSuccess) added++
        }
        Result.success(added)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun saveAutoReplyConfig(config: AutoReplyConfig): Result<Unit> = try {
        val uid = requireUid()
        val payload = hashMapOf<String, Any>(
            "ownerId" to uid,
            "enabled" to config.enabled,
            "activeUntilMs" to config.activeUntilMs.coerceAtLeast(0L),
            "presetMode" to AutoReplyPresetMode.fromRaw(config.presetMode).raw,
            "busyReplyText" to config.busyReplyText.take(1500),
            "sleepingReplyText" to config.sleepingReplyText.take(1500),
            "meetingReplyText" to config.meetingReplyText.take(1500),
            "defaultReplyEnabled" to config.defaultReplyEnabled,
            "defaultReplyText" to config.defaultReplyText.take(1500),
            "scope" to AutoReplyScope.fromRaw(config.scope).raw,
            "allowedContactUids" to config.allowedContactUids.take(40),
            "globalCooldownSeconds" to config.globalCooldownSeconds.coerceIn(0, 86400),
            "aiSemanticEnabled" to config.aiSemanticEnabled,
            "scheduledSendPermissionGranted" to config.scheduledSendPermissionGranted,
            "autoReplyPermissionGranted" to config.autoReplyPermissionGranted,
            "allowInSecretChats" to config.allowInSecretChats,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        configDoc(uid).set(payload).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(REPO_TAG, "saveAutoReplyConfig failed", e)
        Result.failure(e)
    }

    suspend fun recordAutoReplyHistory(item: AutoReplyHistoryItem) {
        try {
            val uid = Firebase.auth.currentUser?.uid ?: return
            val payload = hashMapOf<String, Any>(
                "ownerId" to uid,
                "chatId" to item.chatId.take(128),
                "chatTitle" to item.chatTitle.take(80),
                "senderId" to item.senderId.take(128),
                "senderName" to item.senderName.take(60),
                "incomingText" to item.incomingText.take(2000),
                "incomingMessageId" to item.incomingMessageId.take(128),
                "matchedRuleId" to item.matchedRuleId.take(128),
                "matchedRuleTitle" to item.matchedRuleTitle.take(80),
                "matchMethod" to item.matchMethod.take(40),
                "sentReplyText" to item.sentReplyText.take(1500),
                "status" to item.status.takeIf { it in listOf("sent", "skipped_cooldown", "failed") }.orEmpty().ifBlank { "sent" },
                "createdAt" to FieldValue.serverTimestamp()
            )
            historyCol(uid).add(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(REPO_TAG, "recordAutoReplyHistory failed", e)
        }
    }

    suspend fun clearHistory(): Result<Unit> = try {
        val uid = requireUid()
        val snap = historyCol(uid).limit(100).get().await()
        snap.documents.forEach { it.reference.delete().await() }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun fetchUserChats(uid: String): List<Chat> = try {
        db.collection("chats")
            .whereArrayContains("memberUids", uid)
            .get()
            .await()
            .toObjects(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.lastMessageAt?.toDate()?.time ?: 0L }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }

    suspend fun fetchContactUids(uid: String): Set<String> = try {
        db.collection("users").document(uid).collection("contacts")
            .get()
            .await()
            .documents
            .mapNotNull { it.getString("contactUid") }
            .toSet()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptySet()
    }

    /**
     * Atomic idempotent delivery of a scheduled message to all its authorized target chats.
     * Uses the exact same deterministic doc ID format as Cloud Functions (`sch_<uniqueId>_<chatId>_<cycle>`),
     * so simultaneous execution by server AND phone can NEVER send duplicates.
     */
    suspend fun executeScheduledMessageNow(
        record: ScheduledMessageRecord,
        senderDisplayName: String
    ): Result<Int> {
        val uid = Firebase.auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not signed in"))
        if (record.id.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid schedule ID"))
        }
        val docRef = scheduledCol(uid).document(record.id)
        val claimed = try {
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) return@runTransaction null
                val st = snap.getString("status") ?: "pending"
                if (st == ScheduledMessageStatus.SENDING.raw || st == ScheduledMessageStatus.PAUSED.raw) {
                    return@runTransaction null
                }
                tx.update(docRef, mapOf("status" to ScheduledMessageStatus.SENDING.raw, "updatedAt" to FieldValue.serverTimestamp()))
                snap
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Result.failure(e)
        } ?: return Result.success(0)

        val uniqueId = (claimed.getString("uniqueMessageId") ?: record.uniqueMessageId).replace(Regex("[^a-zA-Z0-9_-]"), "")
        val cycle = (claimed.getLong("sentCount") ?: record.sentCount.toLong()).toInt()
        val effectiveName = senderDisplayName.ifBlank { record.createdByName }.ifBlank { "User" }.take(60)
        val msgType = record.messageType.takeIf { it in listOf("text", "image", "video", "file", "document") } ?: "text"
        val bodyText = record.text.trim().ifBlank {
            if (record.fileName.isNotBlank()) "📎 ${record.fileName}" else "Scheduled message"
        }.take(2000)

        var deliveredCount = 0
        val errors = mutableListOf<String>()

        for (chatId in record.targetChatIds) {
            try {
                val chatRef = db.collection("chats").document(chatId)
                val chatSnap = chatRef.get().await()
                if (!chatSnap.exists()) {
                    errors.add("Chat not found")
                    continue
                }
                val members = (chatSnap.get("memberUids") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                if (uid !in members) {
                    errors.add("Unauthorized chat")
                    continue
                }
                val msgId = "${SCHEDULED_MSG_PREFIX}${uniqueId.take(32)}_${chatId.take(48)}_$cycle"
                    .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                    .take(120)
                val msgRef = chatRef.collection("messages").document(msgId)
                val existingMsg = msgRef.get().await()
                if (!existingMsg.exists()) {
                    val payload = hashMapOf<String, Any>(
                        "chatId" to chatId,
                        "senderId" to uid,
                        "senderName" to effectiveName,
                        "memberUids" to members.take(20),
                        "text" to bodyText,
                        "messageType" to msgType,
                        "starredByUids" to emptyList<String>(),
                        "readByUids" to listOf(uid),
                        "edited" to false,
                        "deleted" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (record.mediaBase64.isNotBlank()) payload["mediaBase64"] = record.mediaBase64.take(650_000)
                    if (record.thumbBase64.isNotBlank()) payload["thumbBase64"] = record.thumbBase64.take(140_000)
                    if (record.mediaMimeType.isNotBlank()) payload["mediaMimeType"] = record.mediaMimeType.take(128)
                    if (record.fileName.isNotBlank()) payload["fileName"] = record.fileName.take(240)
                    if (record.fileSizeBytes > 0L) payload["fileSizeBytes"] = record.fileSizeBytes
                    if (record.localMediaUri.isNotBlank()) payload["localMediaUri"] = record.localMediaUri.take(500)

                    msgRef.set(payload).await()
                    chatRef.update(
                        mapOf(
                            "lastMessageText" to bodyText.take(500),
                            "lastMessageSenderId" to uid,
                            "lastMessageSenderName" to effectiveName,
                            "lastMessageType" to msgType,
                            "lastMessageAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                deliveredCount++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errors.add(e.localizedMessage ?: "Send failed")
            }
        }

        val now = System.currentTimeMillis()
        if (deliveredCount > 0) {
            val nextMs = record.computeNextOccurrenceMs(now)
            val isRecurring = nextMs > 0L
            docRef.update(
                mapOf(
                    "status" to if (isRecurring) ScheduledMessageStatus.PENDING.raw else ScheduledMessageStatus.SENT.raw,
                    "scheduledAtMs" to if (isRecurring) nextMs else record.scheduledAtMs,
                    "sentCount" to cycle + 1,
                    "lastSentAtMs" to now,
                    "retryCount" to 0,
                    "lastError" to errors.joinToString("; ").take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            return Result.success(deliveredCount)
        } else {
            val nextRetry = record.retryCount + 1
            val exhausted = nextRetry >= record.maxRetries.coerceAtLeast(1)
            val backoffMs = minOf(15 * 60_000L, (1L shl (nextRetry - 1).coerceAtMost(4)) * 60_000L)
            docRef.update(
                mapOf(
                    "status" to if (exhausted) ScheduledMessageStatus.FAILED.raw else ScheduledMessageStatus.PENDING.raw,
                    "retryCount" to nextRetry,
                    "scheduledAtMs" to if (exhausted) record.scheduledAtMs else now + backoffMs,
                    "lastError" to (errors.joinToString("; ").ifBlank { "Delivery failed" }).take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            return Result.failure(IllegalStateException(errors.firstOrNull() ?: "Delivery failed"))
        }
    }

    /**
     * Atomic idempotent Auto Reply sender matching Cloud Function's `ar_<msgId>_<uid>` ID format.
     */
    suspend fun sendAutoReplyMessage(
        chatId: String,
        incomingMessageId: String,
        replyText: String,
        senderDisplayName: String
    ): Result<Boolean> = try {
        val uid = requireUid()
        if (incomingMessageId.startsWith(AUTO_REPLY_MSG_PREFIX)) return Result.success(false)
        val chatRef = db.collection("chats").document(chatId)
        val chatSnap = chatRef.get().await()
        if (!chatSnap.exists()) return Result.success(false)
        val members = (chatSnap.get("memberUids") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
        if (uid !in members) return Result.success(false)

        val msgId = "${AUTO_REPLY_MSG_PREFIX}${incomingMessageId.take(48)}_${uid.take(24)}"
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .take(120)
        val msgRef = chatRef.collection("messages").document(msgId)
        if (msgRef.get().await().exists()) return Result.success(false)

        val safeName = senderDisplayName.ifBlank { "Auto Reply" }.take(60)
        val safeText = replyText.trim().take(2000)
        msgRef.set(
            hashMapOf<String, Any>(
                "chatId" to chatId,
                "senderId" to uid,
                "senderName" to safeName,
                "memberUids" to members.take(20),
                "text" to safeText,
                "messageType" to "text",
                "starredByUids" to emptyList<String>(),
                "readByUids" to listOf(uid),
                "edited" to false,
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        chatRef.update(
            mapOf(
                "lastMessageText" to safeText.take(500),
                "lastMessageSenderId" to uid,
                "lastMessageSenderName" to safeName,
                "lastMessageType" to "text",
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(true)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(REPO_TAG, "sendAutoReplyMessage failed", e)
        Result.failure(e)
    }

    suspend fun incrementRuleHit(ruleId: String) {
        if (ruleId.isBlank()) return
        try {
            val uid = Firebase.auth.currentUser?.uid ?: return
            rulesCol(uid).document(ruleId).update(
                mapOf(
                    "hitCount" to FieldValue.increment(1),
                    "lastTriggeredAtMs" to System.currentTimeMillis(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (_: Exception) {
        }
    }
}
