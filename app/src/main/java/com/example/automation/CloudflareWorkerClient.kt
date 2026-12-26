package com.example.automation

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private const val CF_TAG = "CloudflareWorkerClient"
private const val PREFS_NAME = "pipchat_cloudflare_worker"
private const val KEY_WORKER_URL = "worker_url"

data class CloudflareDashboard(
    val serverStatus: String = "not_configured", // not_configured, online, idle, degraded, error
    val scheduledMessages: Int = 0,
    val pendingMessages: Int = 0,
    val sentMessages: Int = 0,
    val failedMessages: Int = 0,
    val activeAutoReplyRules: Int = 0,
    val autoRepliesSent: Int = 0,
    val nextScheduledText: String = "",
    val nextScheduledFormatted: String = "",
    val lastSuccessfulExecutionMs: Long = 0L,
    val lastCronAtMs: Long = 0L,
    val errorMessage: String = ""
) {
    fun formattedLastExecution(tzId: String = "Asia/Dhaka"): String {
        if (lastSuccessfulExecutionMs <= 0L) return "Not run yet"
        return try {
            val fmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
            fmt.timeZone = TimeZone.getTimeZone(tzId)
            "${fmt.format(Date(lastSuccessfulExecutionMs))} ($tzId)"
        } catch (_: Exception) {
            SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(lastSuccessfulExecutionMs))
        }
    }
}

/**
 * Real REST client connecting PipVoice to the user's self-hosted Cloudflare Worker + D1 backend.
 * Zero private keys or Firebase secrets exist on Android — every request is authenticated
 * with the signed-in user's real Firebase Auth ID Token (RS256 verified by the Worker).
 */
object CloudflareWorkerClient {

    private val _workerUrl = MutableStateFlow("")
    val workerUrl: StateFlow<String> = _workerUrl.asStateFlow()

    private val _dashboard = MutableStateFlow(CloudflareDashboard())
    val dashboard: StateFlow<CloudflareDashboard> = _dashboard.asStateFlow()

    @Volatile
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_WORKER_URL, "").orEmpty().trim().trimEnd('/')
        _workerUrl.value = saved
        if (saved.isBlank()) {
            _dashboard.value = CloudflareDashboard(serverStatus = "not_configured")
        }
    }

    fun isConfigured(): Boolean = _workerUrl.value.startsWith("https://")

    fun saveWorkerUrl(context: Context, rawUrl: String): Result<String> {
        val cleaned = rawUrl.trim().trimEnd('/')
        if (cleaned.isEmpty()) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().remove(KEY_WORKER_URL).apply()
            _workerUrl.value = ""
            _dashboard.value = CloudflareDashboard(serverStatus = "not_configured")
            return Result.success("")
        }
        val parsed = runCatching { URL(cleaned) }.getOrNull()
        if (parsed == null || parsed.protocol != "https" || parsed.host.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Enter a valid https:// Cloudflare Worker URL."))
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_WORKER_URL, cleaned).apply()
        _workerUrl.value = cleaned
        return Result.success(cleaned)
    }

    private suspend fun getFirebaseIdToken(): String {
        val user = Firebase.auth.currentUser
            ?: throw IllegalStateException("Please sign in first.")
        return user.getIdToken(false).await().token
            ?: throw IllegalStateException("Unable to fetch Firebase ID token.")
    }

    private suspend fun requestJson(
        method: String,
        path: String,
        body: JSONObject? = null,
        idempotencyKey: String? = null,
        authenticated: Boolean = true
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        val base = _workerUrl.value.trim().trimEnd('/')
        if (base.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Cloudflare Worker URL is not configured."))
        }
        var conn: HttpURLConnection? = null
        try {
            val url = URL("$base$path")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 8_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/json")
                if (authenticated) {
                    setRequestProperty("Authorization", "Bearer ${getFirebaseIdToken()}")
                }
                if (!idempotencyKey.isNullOrBlank()) {
                    setRequestProperty("Idempotency-Key", idempotencyKey)
                }
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    OutputStreamWriter(outputStream, Charsets.UTF_8).use { writer ->
                        writer.write(body.toString())
                    }
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = runCatching { if (text.isNotBlank()) JSONObject(text) else JSONObject() }
                .getOrDefault(JSONObject())
            if (code !in 200..299) {
                val errMsg = json.optString("error").ifBlank { "HTTP $code" }
                return@withContext Result.failure(IllegalStateException(errMsg))
            }
            Result.success(json)
        } catch (e: Exception) {
            Log.w(CF_TAG, "$method $path failed", e)
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun refreshDashboard(): Result<CloudflareDashboard> {
        if (!isConfigured()) {
            val off = CloudflareDashboard(serverStatus = "not_configured")
            _dashboard.value = off
            return Result.success(off)
        }
        val res = requestJson("GET", "/api/dashboard")
        return res.map { obj ->
            val next = obj.optJSONObject("nextScheduledMessage")
            val dash = CloudflareDashboard(
                serverStatus = obj.optString("serverStatus", "online"),
                scheduledMessages = obj.optInt("scheduledMessages", 0),
                pendingMessages = obj.optInt("pendingMessages", 0),
                sentMessages = obj.optInt("sentMessages", 0),
                failedMessages = obj.optInt("failedMessages", 0),
                activeAutoReplyRules = obj.optInt("activeAutoReplyRules", 0),
                autoRepliesSent = obj.optInt("autoRepliesSent", 0),
                nextScheduledText = next?.optString("preview").orEmpty(),
                nextScheduledFormatted = next?.optString("scheduledAtFormatted").orEmpty(),
                lastSuccessfulExecutionMs = obj.optLong("lastSuccessfulExecutionMs", 0L),
                lastCronAtMs = obj.optLong("lastCronAtMs", 0L),
                errorMessage = obj.optString("lastCronError").orEmpty()
            )
            _dashboard.value = dash
            dash
        }.onFailure { err ->
            _dashboard.value = _dashboard.value.copy(
                serverStatus = "error",
                errorMessage = err.localizedMessage ?: "Connection failed"
            )
        }
    }

    suspend fun syncScheduledCreate(record: ScheduledMessageRecord): Result<JSONObject> {
        if (!isConfigured()) return Result.failure(IllegalStateException("Worker not configured"))
        if (record.targetChatIds.any { it.startsWith("secret_") || it.startsWith("sc_") }) {
            return Result.failure(IllegalStateException("Secret Chats stay E2E encrypted on device."))
        }
        val payload = JSONObject().apply {
            if (record.id.isNotBlank()) put("id", record.id)
            put("idempotencyKey", record.uniqueMessageId)
            put("targetChatIds", JSONArray(record.targetChatIds))
            put("targetChatTitles", JSONArray(record.targetChatTitles))
            put("text", record.text)
            put("messageType", record.messageType)
            if (record.mediaBase64.isNotBlank()) put("mediaBase64", record.mediaBase64)
            if (record.thumbBase64.isNotBlank()) put("thumbBase64", record.thumbBase64)
            if (record.mediaMimeType.isNotBlank()) put("mediaMimeType", record.mediaMimeType)
            if (record.fileName.isNotBlank()) put("fileName", record.fileName)
            if (record.fileSizeBytes > 0L) put("fileSizeBytes", record.fileSizeBytes)
            put("scheduledAtMs", record.scheduledAtMs)
            put("timeZoneId", record.timeZoneId.ifBlank { "Asia/Dhaka" })
            put("recurrence", record.recurrence)
            put("customIntervalHours", record.customIntervalHours)
            put("maxRetries", record.maxRetries)
            put("senderName", record.createdByName)
        }
        return requestJson("POST", "/api/scheduled", payload, idempotencyKey = record.uniqueMessageId)
    }

    suspend fun syncScheduledUpdate(record: ScheduledMessageRecord): Result<JSONObject> {
        if (!isConfigured() || record.id.isBlank()) return Result.success(JSONObject())
        val payload = JSONObject().apply {
            put("targetChatIds", JSONArray(record.targetChatIds))
            put("targetChatTitles", JSONArray(record.targetChatTitles))
            put("text", record.text)
            put("scheduledAtMs", record.scheduledAtMs)
            put("timeZoneId", record.timeZoneId.ifBlank { "Asia/Dhaka" })
            put("recurrence", record.recurrence)
            put("customIntervalHours", record.customIntervalHours)
            put("status", record.status)
        }
        val res = requestJson("PATCH", "/api/scheduled/${record.id}", payload)
        if (res.isFailure && res.exceptionOrNull()?.message?.contains("not found", ignoreCase = true) == true) {
            return syncScheduledCreate(record)
        }
        return res
    }

    suspend fun syncScheduledDelete(scheduleId: String): Result<JSONObject> {
        if (!isConfigured() || scheduleId.isBlank()) return Result.success(JSONObject())
        return requestJson("DELETE", "/api/scheduled/$scheduleId")
    }

    suspend fun syncScheduledSendNow(scheduleId: String): Result<JSONObject> {
        if (!isConfigured() || scheduleId.isBlank()) return Result.success(JSONObject())
        return requestJson("POST", "/api/scheduled/$scheduleId/send-now", JSONObject())
    }

    suspend fun syncAutoReplySettings(config: AutoReplyConfig): Result<JSONObject> {
        if (!isConfigured()) return Result.success(JSONObject())
        val payload = JSONObject().apply {
            put("enabled", config.enabled)
            put("activeUntilMs", config.activeUntilMs)
            put("timeZoneId", TimeZone.getDefault().id.ifBlank { "Asia/Dhaka" })
            put("presetMode", config.presetMode)
            put("busyReplyText", config.busyReplyText)
            put("sleepingReplyText", config.sleepingReplyText)
            put("meetingReplyText", config.meetingReplyText)
            put("defaultReplyEnabled", config.defaultReplyEnabled)
            put("defaultReplyText", config.defaultReplyText)
            put("scope", config.scope)
            put("allowedChatIds", JSONArray(config.allowedContactUids))
            put("globalCooldownSeconds", config.globalCooldownSeconds)
            put("allowInSecretChats", false)
        }
        return requestJson("PUT", "/api/auto-reply/settings", payload)
    }

    suspend fun syncAutoReplyRule(rule: AutoReplyRule, isNew: Boolean): Result<JSONObject> {
        if (!isConfigured()) return Result.success(JSONObject())
        val payload = JSONObject().apply {
            if (rule.id.isNotBlank()) put("id", rule.id)
            put("title", rule.title)
            put("triggers", JSONArray(rule.triggers))
            put("replyText", rule.replyText)
            put("matchMode", rule.matchMode)
            put("priority", rule.priority)
            put("enabled", rule.enabled)
            put("cooldownSeconds", rule.cooldownSeconds)
            put("targetChatIds", JSONArray(rule.targetChatIds))
        }
        return if (isNew || rule.id.isBlank()) {
            requestJson("POST", "/api/auto-reply/rules", payload)
        } else {
            val res = requestJson("PATCH", "/api/auto-reply/rules/${rule.id}", payload)
            if (res.isFailure && res.exceptionOrNull()?.message?.contains("not found", ignoreCase = true) == true) {
                requestJson("POST", "/api/auto-reply/rules", payload)
            } else {
                res
            }
        }
    }

    suspend fun syncAutoReplyRuleDelete(ruleId: String): Result<JSONObject> {
        if (!isConfigured() || ruleId.isBlank()) return Result.success(JSONObject())
        return requestJson("DELETE", "/api/auto-reply/rules/$ruleId")
    }
}
