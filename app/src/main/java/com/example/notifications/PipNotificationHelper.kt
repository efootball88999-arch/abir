package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.settings.AppSettingsStore

object PipNotificationHelper {
    const val CHANNEL_MESSAGES = "pipchat_messages"
    const val CHANNEL_CALLS = "pipchat_calls"
    const val CHANNEL_BACKGROUND = "pipchat_background"

    const val EXTRA_OPEN_CHAT_ID = "extra_open_chat_id"
    const val EXTRA_OPEN_CALL_ID = "extra_open_call_id"
    const val EXTRA_CALL_ACTION = "extra_call_action"
    const val ACTION_ANSWER_CALL = "answer"
    const val ACTION_DECLINE_CALL = "decline"
    const val ACTION_END_CALL = "end"

    const val BG_SERVICE_NOTIFICATION_ID = 9001
    private const val TEST_NOTIFICATION_ID = 9002

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val localized = AppSettingsStore.createLocalizedContext(
            context,
            AppSettingsStore.peekLanguageSync(context)
        )
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val msgChannel = NotificationChannel(
            CHANNEL_MESSAGES,
            localized.getString(R.string.notif_channel_messages),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            enableVibration(true)
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }

        val callChannel = NotificationChannel(
            CHANNEL_CALLS,
            localized.getString(R.string.notif_channel_calls),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 350, 600, 350, 600)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }

        val bgChannel = NotificationChannel(
            CHANNEL_BACKGROUND,
            localized.getString(R.string.notif_channel_bg),
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }

        manager.createNotificationChannel(msgChannel)
        manager.createNotificationChannel(callChannel)
        manager.createNotificationChannel(bgChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun buildBackgroundServiceNotification(context: Context): Notification {
        ensureChannels(context)
        val localized = AppSettingsStore.createLocalizedContext(
            context,
            AppSettingsStore.peekLanguageSync(context)
        )
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            context,
            100,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, CHANNEL_BACKGROUND)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(localized.getString(R.string.notif_bg_title))
            .setContentText(localized.getString(R.string.notif_bg_body))
            .setSilent(true)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(contentPending)
            .build()
    }

    fun cancelBackgroundNotification(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(BG_SERVICE_NOTIFICATION_ID)
        } catch (_: Throwable) {
        }
    }

    fun showMessageNotification(
        context: Context,
        chatId: String,
        senderName: String,
        messageText: String
    ) {
        val settings = AppSettingsStore.settings.value
        if (!settings.notificationsEnabled || !hasNotificationPermission(context)) return
        ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_CHAT_ID, chatId)
        }
        val requestCode = (chatId.hashCode() and 0x7FFFFFFF) % 100000
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(senderName.ifBlank { "PipVoice" })
            .setContentText(messageText.ifBlank { "New message" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(messageText))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)

        if (!settings.vibrationEnabled) {
            builder.setVibrate(longArrayOf(0))
        }

        try {
            NotificationManagerCompat.from(context).notify(2000 + requestCode, builder.build())
        } catch (_: SecurityException) {
        }
    }

    fun showIncomingCallNotification(
        context: Context,
        callId: String,
        callerName: String,
        isVideo: Boolean,
        isPrivateSecretCall: Boolean = false
    ) {
        val settings = AppSettingsStore.settings.value
        if (!settings.callAlertsEnabled || !hasNotificationPermission(context)) return
        ensureChannels(context)

        val localized = AppSettingsStore.createLocalizedContext(
            context,
            AppSettingsStore.peekLanguageSync(context)
        )
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_CALL_ID, callId)
        }
        val answerIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_CALL_ID, callId)
            putExtra(EXTRA_CALL_ACTION, ACTION_ANSWER_CALL)
        }
        val declineIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_CALL_ID, callId)
            putExtra(EXTRA_CALL_ACTION, ACTION_DECLINE_CALL)
        }

        val notifId = 5000 + ((callId.hashCode() and 0x7FFFFFFF) % 10000)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val openPending = PendingIntent.getActivity(context, notifId, openIntent, flags)
        val answerPending = PendingIntent.getActivity(context, notifId + 1, answerIntent, flags)
        val declinePending = PendingIntent.getActivity(context, notifId + 2, declineIntent, flags)

        val displayTitle = if (isPrivateSecretCall) {
            "Private Call"
        } else {
            callerName.ifBlank { "PipVoice" }
        }
        val bodyText = when {
            isPrivateSecretCall && isVideo -> "Encrypted private video call"
            isPrivateSecretCall -> "Encrypted private voice call"
            isVideo -> localized.getString(R.string.notif_incoming_video_call)
            else -> localized.getString(R.string.notif_incoming_audio_call)
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(displayTitle)
            .setContentText(bodyText)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(
                if (isPrivateSecretCall) NotificationCompat.VISIBILITY_PRIVATE
                else NotificationCompat.VISIBILITY_PUBLIC
            )
            .setOngoing(true)
            .setAutoCancel(true)
            .setFullScreenIntent(openPending, true)
            .setContentIntent(openPending)
            .addAction(0, localized.getString(R.string.notif_action_decline), declinePending)
            .addAction(0, localized.getString(R.string.notif_action_answer), answerPending)

        if (!settings.vibrationEnabled) {
            builder.setVibrate(longArrayOf(0))
        }

        // Briefly wake screen if the device display is off so the incoming call shows right away.
        try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
            if (pm != null && !pm.isInteractive) {
                @Suppress("DEPRECATION")
                val wakeLock = pm.newWakeLock(
                    android.os.PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                        android.os.PowerManager.ACQUIRE_CAUSES_WAKEUP or
                        android.os.PowerManager.ON_AFTER_RELEASE,
                    "pipchat:incoming_call_wake"
                )
                wakeLock.acquire(10_000L)
            }
        } catch (_: Throwable) {
        }

        try {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        } catch (_: SecurityException) {
        }
    }

    fun cancelCallNotification(context: Context, callId: String) {
        val notifId = 5000 + ((callId.hashCode() and 0x7FFFFFFF) % 10000)
        NotificationManagerCompat.from(context).cancel(notifId)
    }

    fun showTestNotification(context: Context) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val localized = AppSettingsStore.createLocalizedContext(
            context,
            AppSettingsStore.peekLanguageSync(context)
        )
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            TEST_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(localized.getString(R.string.notif_test_title))
            .setContentText(localized.getString(R.string.notif_test_body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(TEST_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    private const val UPDATE_NOTIFICATION_ID = 9050

    fun showUpdateAvailableNotification(
        context: Context,
        title: String,
        versionName: String
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val localized = AppSettingsStore.createLocalizedContext(
            context,
            AppSettingsStore.peekLanguageSync(context)
        )
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            UPDATE_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val body = localized.getString(R.string.update_notif_body, versionName)
        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title.ifBlank { localized.getString(R.string.update_available_title) })
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(UPDATE_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    private const val AUTOMATION_NOTIFICATION_BASE_ID = 9100

    fun showAutomationNotification(
        context: Context,
        title: String,
        body: String
    ) {
        val settings = AppSettingsStore.settings.value
        if (!settings.notificationsEnabled || !hasNotificationPermission(context)) return
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val notifId = AUTOMATION_NOTIFICATION_BASE_ID + ((title.hashCode() and 0x7FFFFFFF) % 40)
        val pending = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title.ifBlank { "PipVoice Automation" })
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        } catch (_: SecurityException) {
        }
    }
}
