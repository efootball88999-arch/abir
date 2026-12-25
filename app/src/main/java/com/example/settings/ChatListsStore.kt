package com.example.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lightweight persistent store for user-defined chat lists ("Favorites", "Friends", "Family", "Work",
 * plus custom lists created from the Chat Room "More -> Add to list" menu).
 */
data class ChatListEntry(
    val id: String,
    val name: String,
    val chatIds: Set<String> = emptySet()
)

object ChatListsStore {
    private const val PREFS_NAME = "pipvoice_chat_lists"
    private const val KEY_LISTS_JSON = "lists_json"

    private val defaultLists = listOf(
        ChatListEntry(id = "favorites", name = "Favorites"),
        ChatListEntry(id = "friends", name = "Friends"),
        ChatListEntry(id = "family", name = "Family"),
        ChatListEntry(id = "work", name = "Work")
    )

    private val _lists = MutableStateFlow(defaultLists)
    val lists: StateFlow<List<ChatListEntry>> = _lists.asStateFlow()

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_LISTS_JSON, null)
        if (!raw.isNullOrBlank()) {
            val parsed = decode(raw)
            if (parsed.isNotEmpty()) {
                _lists.value = parsed
            }
        }
        loaded = true
    }

    fun toggleChatInList(context: Context, listId: String, chatId: String): Boolean {
        ensureLoaded(context)
        var nowIncluded = false
        val updated = _lists.value.map { entry ->
            if (entry.id == listId) {
                val nextIds = if (chatId in entry.chatIds) {
                    nowIncluded = false
                    entry.chatIds - chatId
                } else {
                    nowIncluded = true
                    entry.chatIds + chatId
                }
                entry.copy(chatIds = nextIds)
            } else {
                entry
            }
        }
        _lists.value = updated
        persist(context, updated)
        return nowIncluded
    }

    fun createListAndAddChat(context: Context, name: String, chatId: String): ChatListEntry? {
        ensureLoaded(context)
        val clean = name.trim().take(32)
        if (clean.isBlank()) return null
        val existing = _lists.value.firstOrNull { it.name.equals(clean, ignoreCase = true) }
        if (existing != null) {
            if (chatId.isNotBlank() && chatId !in existing.chatIds) {
                toggleChatInList(context, existing.id, chatId)
            }
            return existing
        }
        val id = clean.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
            .ifBlank { "list_${System.currentTimeMillis()}" } + "_${System.currentTimeMillis() % 10000}"
        val entry = ChatListEntry(
            id = id,
            name = clean,
            chatIds = if (chatId.isNotBlank()) setOf(chatId) else emptySet()
        )
        val updated = _lists.value + entry
        _lists.value = updated
        persist(context, updated)
        return entry
    }

    private fun persist(context: Context, items: List<ChatListEntry>) {
        val arr = JSONArray()
        items.forEach { entry ->
            val obj = JSONObject()
            obj.put("id", entry.id)
            obj.put("name", entry.name)
            val ids = JSONArray()
            entry.chatIds.forEach { ids.put(it) }
            obj.put("chatIds", ids)
            arr.put(obj)
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LISTS_JSON, arr.toString())
            .apply()
    }

    private fun decode(raw: String): List<ChatListEntry> = runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val name = obj.optString("name").trim()
                if (id.isBlank() || name.isBlank()) continue
                val idsArr = obj.optJSONArray("chatIds") ?: JSONArray()
                val ids = mutableSetOf<String>()
                for (j in 0 until idsArr.length()) {
                    val cid = idsArr.optString(j).trim()
                    if (cid.isNotBlank()) ids.add(cid)
                }
                add(ChatListEntry(id = id, name = name, chatIds = ids))
            }
        }
    }.getOrDefault(emptyList())
}
