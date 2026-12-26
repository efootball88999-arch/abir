package com.example.automation

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import com.example.R
import com.example.data.BartaRepository
import com.example.model.Chat
import com.example.notifications.PipNotificationHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.ConcurrentHashMap

private const val ENGINE_TAG = "AutomationEngine"

/**
 * Coordinates on-device real-time Smart Auto Reply and Scheduled Auto Message execution,
 * status sync on reconnect, and loop-safe deduplication with the Cloud Functions backend.
 */
object AutomationEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var startedUid: String = ""

    @Volatile
    private var appContext: Context? = null

    private var scheduledJob: Job? = null
    private var rulesJob: Job? = null
    private var historyJob: Job? = null
    private var configJob: Job? = null
    private var tickerJob: Job? = null
    private var chatsListener: ListenerRegistration? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var initialChatsLoaded = false

    private val lastSeenChatMsgTs = ConcurrentHashMap<String, Long>()
    private val inFlightIncomingIds = ConcurrentHashMap.newKeySet<String>()
    private val lastReplyAtByChat = ConcurrentHashMap<String, Long>()
    private val lastReplyAtByRuleAndChat = ConcurrentHashMap<String, Long>()

    @Volatile
    private var cachedContactUids: Set<String> = emptySet()

    @Volatile
    private var lastContactsFetchMs: Long = 0L

    @Volatile
    private var syncBusy = false

    private val _scheduledMessages = MutableStateFlow<List<ScheduledMessageRecord>>(emptyList())
    val scheduledMessages: StateFlow<List<ScheduledMessageRecord>> = _scheduledMessages.asStateFlow()

    private val _rules = MutableStateFlow<List<AutoReplyRule>>(emptyList())
    val rules: StateFlow<List<AutoReplyRule>> = _rules.asStateFlow()

    private val _history = MutableStateFlow<List<AutoReplyHistoryItem>>(emptyList())
    val history: StateFlow<List<AutoReplyHistoryItem>> = _history.asStateFlow()

    private val _config = MutableStateFlow(AutoReplyConfig())
    val config: StateFlow<AutoReplyConfig> = _config.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _lastSyncAtMs = MutableStateFlow(0L)
    val lastSyncAtMs: StateFlow<Long> = _lastSyncAtMs.asStateFlow()

    fun start(context: Context, uid: String) {
        if (uid.isBlank()) return
        val appCtx = context.applicationContext
        appContext = appCtx
        if (startedUid == uid && _isRunning.value) {
            // Re-trigger immediate queue check when returning to app
            syncNow(appCtx)
            return
        }
        stop()
        startedUid = uid
        _isRunning.value = true

        val repo = AutomationRepository(appCtx)

        scheduledJob = scope.launch {
            repo.observeScheduledMessages(uid)
                .catch { Log.w(ENGINE_TAG, "scheduled flow error", it) }
                .collect { list ->
                    _scheduledMessages.value = list
                }
        }
        rulesJob = scope.launch {
            repo.observeAutoReplyRules(uid)
                .catch { Log.w(ENGINE_TAG, "rules flow error", it) }
                .collect { list ->
                    _rules.value = list
                }
        }
        historyJob = scope.launch {
            repo.observeAutoReplyHistory(uid)
                .catch { Log.w(ENGINE_TAG, "history flow error", it) }
                .collect { list ->
                    _history.value = list
                }
        }
        configJob = scope.launch {
            repo.observeAutoReplyConfig(uid)
                .catch { Log.w(ENGINE_TAG, "config flow error", it) }
                .collect { cfg ->
                    _config.value = cfg
                }
        }

        // Periodic due-schedule processor (every 30s while app/service runs)
        tickerJob = scope.launch {
            delay(2_000L)
            while (isActive && startedUid == uid) {
                try {
                    processDueSchedules(appCtx, repo)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(ENGINE_TAG, "ticker error", e)
                }
                delay(30_000L)
            }
        }

        attachChatsListener(appCtx, uid)
        registerNetworkCallback(appCtx)
        Log.i(ENGINE_TAG, "AutomationEngine started for uid=$uid")
    }

    fun stop() {
        startedUid = ""
        _isRunning.value = false
        scheduledJob?.cancel()
        rulesJob?.cancel()
        historyJob?.cancel()
        configJob?.cancel()
        tickerJob?.cancel()
        scheduledJob = null
        rulesJob = null
        historyJob = null
        configJob = null
        tickerJob = null
        chatsListener?.remove()
        chatsListener = null
        initialChatsLoaded = false
        unregisterNetworkCallback()
    }

    fun syncNow(context: Context? = appContext) {
        val ctx = context ?: return
        if (startedUid.isBlank()) return
        scope.launch {
            try {
                processDueSchedules(ctx, AutomationRepository(ctx))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(ENGINE_TAG, "syncNow failed", e)
            }
        }
    }

    private suspend fun processDueSchedules(context: Context, repo: AutomationRepository) {
        if (syncBusy) return
        val user = Firebase.auth.currentUser ?: return
        val cfg = _config.value
        if (!cfg.scheduledSendPermissionGranted) return

        syncBusy = true
        try {
            val now = System.currentTimeMillis()
            val due = _scheduledMessages.value.filter { rec ->
                rec.statusEnum() == ScheduledMessageStatus.PENDING &&
                    rec.scheduledAtMs > 0L &&
                    rec.scheduledAtMs <= now &&
                    rec.targetChatIds.isNotEmpty()
            }
            if (due.isNotEmpty()) {
                val senderName = user.displayName?.takeIf { it.isNotBlank() } ?: "You"
                for (rec in due) {
                    val result = repo.executeScheduledMessageNow(rec, senderName)
                    result.onSuccess { sentCount ->
                        if (sentCount > 0) {
                            val targetsLabel = rec.targetChatTitles.joinToString(", ").ifBlank { "Chat" }
                            PipNotificationHelper.showAutomationNotification(
                                context = context,
                                title = "Scheduled message sent",
                                body = "Sent to $targetsLabel: ${rec.text.ifBlank { rec.fileName }.take(80)}"
                            )
                        }
                    }.onFailure { err ->
                        PipNotificationHelper.showAutomationNotification(
                            context = context,
                            title = "Scheduled message failed",
                            body = err.localizedMessage ?: "Will retry automatically when online."
                        )
                    }
                }
            }
            _lastSyncAtMs.value = System.currentTimeMillis()
        } finally {
            syncBusy = false
        }
    }

    private fun attachChatsListener(context: Context, uid: String) {
        val db = try {
            FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
        } catch (t: Throwable) {
            Log.w(ENGINE_TAG, "Firestore init failed", t)
            return
        }
        initialChatsLoaded = false
        chatsListener?.remove()
        chatsListener = db.collection("chats")
            .whereArrayContains("memberUids", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val chats = snapshot.toObjects(
                    Chat::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                if (!initialChatsLoaded) {
                    chats.forEach { chat ->
                        val ts = chat.lastMessageAt?.toDate()?.time ?: chat.updatedAt?.toDate()?.time ?: 0L
                        lastSeenChatMsgTs[chat.id] = ts
                    }
                    initialChatsLoaded = true
                    return@addSnapshotListener
                }
                chats.forEach { chat ->
                    val ts = chat.lastMessageAt?.toDate()?.time ?: 0L
                    val prev = lastSeenChatMsgTs[chat.id] ?: 0L
                    if (ts > prev) {
                        lastSeenChatMsgTs[chat.id] = ts
                        if (chat.lastMessageSenderId.isNotBlank() &&
                            chat.lastMessageSenderId != uid &&
                            chat.lastMessageType != "call"
                        ) {
                            handleIncomingChatUpdate(context, chat)
                        }
                    }
                }
            }
    }

    /**
     * Triggered when an incoming message arrives in a chat (from either foreground listener or PipChatMonitorService).
     * Strictly guards against self-replies, `ar_` loops, secret chats, cooldown violations, and duplicate replies.
     */
    fun handleIncomingChatUpdate(context: Context, chat: Chat) {
        val user = Firebase.auth.currentUser ?: return
        val uid = user.uid
        if (chat.id.isBlank()) return
        if (chat.lastMessageSenderId.isBlank() || chat.lastMessageSenderId == uid) return
        if (chat.lastMessageType == "call") return

        val cfg = _config.value
        if (!cfg.isCurrentlyActive()) return

        val isSecretChat = chat.id.startsWith(BartaRepository.SECRET_CALL_CHAT_PREFIX) ||
            chat.chatType.equals("secret", ignoreCase = true)
        if (isSecretChat && !cfg.allowInSecretChats) return

        scope.launch {
            try {
                val db = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
                val latestSnap = db.collection("chats").document(chat.id)
                    .collection("messages")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(1)
                    .get()
                    .await()
                val doc = latestSnap.documents.firstOrNull() ?: return@launch
                val msgId = doc.id
                val senderId = doc.getString("senderId").orEmpty()
                val senderName = doc.getString("senderName").orEmpty().ifBlank { chat.lastMessageSenderName }
                val text = doc.getString("text").orEmpty()

                if (senderId.isBlank() || senderId == uid) return@launch
                if (msgId.startsWith(AUTO_REPLY_MSG_PREFIX)) return@launch
                if (text.isBlank()) return@launch
                if (!inFlightIncomingIds.add("${chat.id}:$msgId")) return@launch

                try {
                    processIncomingMessage(
                        context = context,
                        uid = uid,
                        displayName = user.displayName.orEmpty().ifBlank { "Auto Reply" },
                        chat = chat,
                        incomingMessageId = msgId,
                        senderId = senderId,
                        senderName = senderName,
                        incomingText = text,
                        config = cfg
                    )
                } finally {
                    // Keep ID cached briefly in memory? Remove after task completes because Firestore ar_ doc ID is authoritative.
                    if (inFlightIncomingIds.size > 200) inFlightIncomingIds.clear()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(ENGINE_TAG, "handleIncomingChatUpdate failed for ${chat.id}", e)
            }
        }
    }

    private suspend fun processIncomingMessage(
        context: Context,
        uid: String,
        displayName: String,
        chat: Chat,
        incomingMessageId: String,
        senderId: String,
        senderName: String,
        incomingText: String,
        config: AutoReplyConfig
    ) {
        val repo = AutomationRepository(context)

        // Check global scope
        when (config.scopeEnum()) {
            AutoReplyScope.EVERYONE -> Unit
            AutoReplyScope.CONTACTS_ONLY -> {
                val now = System.currentTimeMillis()
                if (now - lastContactsFetchMs > 5 * 60_000L || cachedContactUids.isEmpty()) {
                    cachedContactUids = repo.fetchContactUids(uid)
                    lastContactsFetchMs = now
                }
                if (senderId !in cachedContactUids) return
            }
            AutoReplyScope.SELECTED_CHATS -> {
                if (chat.id !in config.allowedContactUids && senderId !in config.allowedContactUids) return
            }
        }

        // Check global per-chat cooldown
        val now = System.currentTimeMillis()
        val lastChatReply = lastReplyAtByChat[chat.id] ?: 0L
        if (config.globalCooldownSeconds > 0 && now - lastChatReply < config.globalCooldownSeconds * 1000L) {
            return
        }

        val match = AutoReplyMatcher.match(
            incomingText = incomingText,
            rules = _rules.value,
            config = config,
            chatId = chat.id,
            senderId = senderId,
            allowAiSemantic = config.aiSemanticEnabled
        ) ?: return

        // Check rule-specific cooldown
        val matchedRule = match.rule
        if (matchedRule != null && matchedRule.cooldownSeconds > 0) {
            val key = "${matchedRule.id}:${chat.id}"
            val lastRuleMs = maxOf(lastReplyAtByRuleAndChat[key] ?: 0L, matchedRule.lastTriggeredAtMs)
            if (now - lastRuleMs < matchedRule.cooldownSeconds * 1000L) {
                repo.recordAutoReplyHistory(
                    AutoReplyHistoryItem(
                        ownerId = uid,
                        chatId = chat.id,
                        chatTitle = chat.displayTitle(uid, senderName.ifBlank { "Chat" }),
                        senderId = senderId,
                        senderName = senderName,
                        incomingText = incomingText,
                        incomingMessageId = incomingMessageId,
                        matchedRuleId = matchedRule.id,
                        matchedRuleTitle = matchedRule.title,
                        matchMethod = match.method,
                        sentReplyText = match.replyText,
                        status = "skipped_cooldown"
                    )
                )
                return
            }
        }

        val sendRes = repo.sendAutoReplyMessage(
            chatId = chat.id,
            incomingMessageId = incomingMessageId,
            replyText = match.replyText,
            senderDisplayName = displayName
        )

        val sent = sendRes.getOrDefault(false)
        if (sent) {
            lastReplyAtByChat[chat.id] = now
            if (matchedRule != null) {
                lastReplyAtByRuleAndChat["${matchedRule.id}:${chat.id}"] = now
                repo.incrementRuleHit(matchedRule.id)
            }
            val chatTitle = chat.displayTitle(uid, senderName.ifBlank { "Chat" })
            repo.recordAutoReplyHistory(
                AutoReplyHistoryItem(
                    ownerId = uid,
                    chatId = chat.id,
                    chatTitle = chatTitle,
                    senderId = senderId,
                    senderName = senderName,
                    incomingText = incomingText,
                    incomingMessageId = incomingMessageId,
                    matchedRuleId = matchedRule?.id.orEmpty(),
                    matchedRuleTitle = match.matchedLabel,
                    matchMethod = match.method,
                    sentReplyText = match.replyText,
                    status = "sent"
                )
            )
            PipNotificationHelper.showAutomationNotification(
                context = context,
                title = "Auto reply sent to $chatTitle",
                body = "${match.matchedLabel}: ${match.replyText.take(80)}"
            )
        } else if (sendRes.isFailure) {
            repo.recordAutoReplyHistory(
                AutoReplyHistoryItem(
                    ownerId = uid,
                    chatId = chat.id,
                    chatTitle = chat.displayTitle(uid, senderName.ifBlank { "Chat" }),
                    senderId = senderId,
                    senderName = senderName,
                    incomingText = incomingText,
                    incomingMessageId = incomingMessageId,
                    matchedRuleId = matchedRule?.id.orEmpty(),
                    matchedRuleTitle = match.matchedLabel,
                    matchMethod = match.method,
                    sentReplyText = match.replyText,
                    status = "failed"
                )
            )
        }
    }

    private fun registerNetworkCallback(context: Context) {
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            unregisterNetworkCallback()
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    syncNow(context)
                }
            }
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(req, cb)
            networkCallback = cb
        } catch (t: Throwable) {
            Log.w(ENGINE_TAG, "registerNetworkCallback skipped", t)
        }
    }

    private fun unregisterNetworkCallback() {
        val cb = networkCallback ?: return
        networkCallback = null
        try {
            val cm = appContext?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.unregisterNetworkCallback(cb)
        } catch (_: Throwable) {
        }
    }
}
