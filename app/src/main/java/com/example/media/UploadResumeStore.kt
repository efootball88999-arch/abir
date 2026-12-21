package com.example.media

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lightweight local persistence for:
 * 1) Chunked upload resume state (messageId + completed chunk indices keyed by chatId+sha256)
 * 2) Video playback resume positions (keyed by messageId)
 */
object UploadResumeStore {
    private const val PREFS_UPLOADS = "pipvoice_upload_resume"
    private const val PREFS_PLAYBACK = "pipvoice_video_positions"

    data class ResumeRecord(
        val messageId: String,
        val completedChunks: Set<Int>
    )

    fun loadResume(context: Context, transferKey: String): ResumeRecord? {
        if (transferKey.isBlank()) return null
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_UPLOADS, Context.MODE_PRIVATE)
            .getString(transferKey, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val msgId = obj.optString("messageId")
            if (msgId.isBlank()) return null
            val arr = obj.optJSONArray("done") ?: JSONArray()
            val set = mutableSetOf<Int>()
            for (i in 0 until arr.length()) {
                set.add(arr.optInt(i))
            }
            ResumeRecord(msgId, set)
        }.getOrNull()
    }

    fun saveResume(context: Context, transferKey: String, messageId: String, completedChunks: Set<Int>) {
        if (transferKey.isBlank() || messageId.isBlank()) return
        val arr = JSONArray()
        completedChunks.sorted().forEach { arr.put(it) }
        val obj = JSONObject().apply {
            put("messageId", messageId)
            put("done", arr)
        }
        context.applicationContext
            .getSharedPreferences(PREFS_UPLOADS, Context.MODE_PRIVATE)
            .edit()
            .putString(transferKey, obj.toString())
            .apply()
    }

    fun clearResume(context: Context, transferKey: String) {
        if (transferKey.isBlank()) return
        context.applicationContext
            .getSharedPreferences(PREFS_UPLOADS, Context.MODE_PRIVATE)
            .edit()
            .remove(transferKey)
            .apply()
    }

    fun getVideoPositionMs(context: Context, messageId: String): Long {
        if (messageId.isBlank()) return 0L
        return context.applicationContext
            .getSharedPreferences(PREFS_PLAYBACK, Context.MODE_PRIVATE)
            .getLong(messageId, 0L)
            .coerceAtLeast(0L)
    }

    fun saveVideoPositionMs(context: Context, messageId: String, positionMs: Long) {
        if (messageId.isBlank()) return
        context.applicationContext
            .getSharedPreferences(PREFS_PLAYBACK, Context.MODE_PRIVATE)
            .edit()
            .putLong(messageId, positionMs.coerceAtLeast(0L))
            .apply()
    }
}
