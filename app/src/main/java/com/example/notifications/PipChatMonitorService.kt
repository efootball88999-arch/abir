package com.example.notifications

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.example.R
import com.example.automation.AutomationEngine
import com.example.model.CallKind
import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.Chat
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

/**
 * Foreground dataSync service that keeps authenticated Firestore listeners active
 * so incoming call and message alerts arrive even while the user is outside the app.
 */
class PipChatMonitorService : Service() {

    private var chatsListener: ListenerRegistration? = null
    private var callsListener: ListenerRegistration? = null
    private val lastSeenChatMessageTs = mutableMapOf<String, Long>()
    private val notifiedCallIds = mutableSetOf<String>()
    private var initialChatsLoaded = false
    private var initialCallsLoaded = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = PipNotificationHelper.buildBackgroundServiceNotification(this)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    PipNotificationHelper.BG_SERVICE_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(PipNotificationHelper.BG_SERVICE_NOTIFICATION_ID, notification)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to enter foreground", t)
            stopSelf()
            return START_NOT_STICKY
        }

        attachListeners()
        return START_STICKY
    }

    private fun attachListeners() {
        val user = Firebase.auth.currentUser
        if (user == null) {
            stopSelf()
            return
        }
        val uid = user.uid
        AutomationEngine.start(applicationContext, uid)
        val db = try {
            FirebaseFirestore.getInstance(getString(R.string.firestore_database_id))
        } catch (t: Throwable) {
            Log.w(TAG, "Firestore init failed in monitor service", t)
            return
        }

        if (chatsListener == null) {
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
                            lastSeenChatMessageTs[chat.id] = ts
                        }
                        initialChatsLoaded = true
                        return@addSnapshotListener
                    }

                    chats.forEach { chat ->
                        val ts = chat.lastMessageAt?.toDate()?.time ?: 0L
                        val prev = lastSeenChatMessageTs[chat.id] ?: 0L
                        if (ts > prev) {
                            lastSeenChatMessageTs[chat.id] = ts
                            val isFromOther = chat.lastMessageSenderId.isNotBlank() &&
                                chat.lastMessageSenderId != uid
                            val isAppBackgrounded = !AppForegroundTracker.isInForeground
                            val isCallSummary = chat.lastMessageType == "call"
                            if (isFromOther && !isCallSummary) {
                                AutomationEngine.handleIncomingChatUpdate(applicationContext, chat)
                            }
                            if (isFromOther && isAppBackgrounded && !isCallSummary) {
                                val title = if (chat.chatType == "group") {
                                    chat.title
                                } else {
                                    chat.lastMessageSenderName.ifBlank { chat.title }
                                }
                                val preview = when (chat.lastMessageType) {
                                    "image" -> "📷 Photo"
                                    "video" -> "🎬 Video"
                                    "voice" -> "🎤 Voice message"
                                    "poll" -> "📊 Poll: ${chat.lastMessageText}"
                                    else -> chat.lastMessageText
                                }
                                PipNotificationHelper.showMessageNotification(
                                    context = this,
                                    chatId = chat.id,
                                    senderName = title,
                                    messageText = preview
                                )
                            }
                        }
                    }
                }
        }

        if (callsListener == null) {
            callsListener = db.collection("calls")
                .whereArrayContains("memberUids", uid)
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null) return@addSnapshotListener
                    val calls = snapshot.toObjects(
                        CallSession::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    if (!initialCallsLoaded) {
                        calls.forEach { call ->
                            if (call.status != CallStatus.RINGING.raw) {
                                notifiedCallIds.add(call.id)
                            }
                        }
                        initialCallsLoaded = true
                        return@addSnapshotListener
                    }

                    calls.forEach { call ->
                        val isIncomingForMe = call.isIncomingFor(uid)
                        if (!isIncomingForMe) {
                            if (call.status != CallStatus.RINGING.raw && uid !in call.invitedUids) {
                                PipNotificationHelper.cancelCallNotification(this, call.id)
                            }
                            return@forEach
                        }

                        if (!AppForegroundTracker.isInForeground && notifiedCallIds.add(call.id)) {
                            val isSecretCall = call.chatId.startsWith(com.example.data.BartaRepository.SECRET_CALL_CHAT_PREFIX)
                            PipNotificationHelper.showIncomingCallNotification(
                                context = this,
                                callId = call.id,
                                callerName = if (isSecretCall) "Private Contact" else call.callerName,
                                isVideo = call.kind() == CallKind.VIDEO,
                                isPrivateSecretCall = isSecretCall
                            )
                        }
                    }
                }
        }
    }

    override fun onDestroy() {
        isRunning = false
        chatsListener?.remove()
        chatsListener = null
        callsListener?.remove()
        callsListener = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "PipMonitorSvc"
        private const val ACTION_STOP = "com.example.notifications.ACTION_STOP"

        @Volatile
        private var isRunning: Boolean = false

        fun startIfAllowed(context: Context) {
            if (!PipNotificationHelper.hasNotificationPermission(context)) return
            isRunning = true
            val intent = Intent(context, PipChatMonitorService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (t: Throwable) {
                isRunning = false
                Log.w(TAG, "Failed to start monitor service", t)
            }
        }

        fun stop(context: Context) {
            if (!isRunning) return
            isRunning = false
            try {
                context.stopService(Intent(context, PipChatMonitorService::class.java))
            } catch (_: Throwable) {
            }
        }
    }
}

object AppForegroundTracker {
    @Volatile
    var isInForeground: Boolean = true
}
