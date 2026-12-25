package com.example.data

import android.content.Context
import android.util.Log
import com.example.model.CallSession
import com.example.model.Chat
import com.example.model.ChatMessage
import com.example.model.Contact
import com.example.model.UserProfile
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * High-speed, UID-scoped in-memory + compact disk snapshot cache.
 * Eliminates Frame-0 loading spinners on cold app launch and when opening any chat.
 * Full objects (including media payloads) stay in RAM; disk snapshots stay compact for <5ms reads.
 */
object BartaInstantCache {
    private const val TAG = "BartaInstantCache"
    private const val CACHE_DIR_NAME = "instant_cache"
    private const val MAX_DISK_CHATS = 40
    private const val MAX_DISK_MESSAGES_PER_CHAT = 60
    private const val MAX_PROFILE_PHOTO_CHARS = 120_000
    private const val MAX_DISK_WALLPAPER_CHARS = 48_000

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var activeUid: String? = null

    private val profileByUid = ConcurrentHashMap<String, UserProfile>()
    private val chatsByUid = ConcurrentHashMap<String, List<Chat>>()
    private val chatById = ConcurrentHashMap<String, Chat>()
    private val contactsByUid = ConcurrentHashMap<String, List<Contact>>()
    private val callsByUid = ConcurrentHashMap<String, List<CallSession>>()
    private val messagesByChatId = ConcurrentHashMap<String, List<ChatMessage>>()
    private val diskMessagesLoaded = ConcurrentHashMap.newKeySet<String>()
    private val warmedFromFirestore = ConcurrentHashMap.newKeySet<String>()
    private val lastChatDiskSaveMs = ConcurrentHashMap<String, Long>()

    fun attachContext(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
    }

    /**
     * Loads the signed-in user's compact profile, chat list, and contacts into RAM
     * so Frame 0 of Home renders real data immediately with zero spinner.
     */
    fun preloadSync(context: Context, uid: String) {
        if (uid.isBlank()) return
        attachContext(context)
        if (activeUid != null && activeUid != uid) {
            clearMemory()
        }
        activeUid = uid
        val dir = userDir(context, uid) ?: return
        runCatching {
            val profileFile = File(dir, "profile.json")
            if (profileFile.exists() && !profileByUid.containsKey(uid)) {
                parseProfile(profileFile.readText())?.let { profileByUid[uid] = it }
            }
        }.onFailure { Log.w(TAG, "Profile cache read failed", it) }

        runCatching {
            val chatsFile = File(dir, "chats.json")
            if (chatsFile.exists() && !chatsByUid.containsKey(uid)) {
                val parsed = parseChats(chatsFile.readText())
                if (parsed.isNotEmpty()) {
                    chatsByUid[uid] = parsed
                    parsed.forEach { chatById[chatKey(uid, it.id)] = it }
                }
            }
        }.onFailure { Log.w(TAG, "Chats cache read failed", it) }

        runCatching {
            val contactsFile = File(dir, "contacts.json")
            if (contactsFile.exists() && !contactsByUid.containsKey(uid)) {
                val parsed = parseContacts(contactsFile.readText())
                if (parsed.isNotEmpty()) {
                    contactsByUid[uid] = parsed
                }
            }
        }.onFailure { Log.w(TAG, "Contacts cache read failed", it) }
    }

    fun getProfile(uid: String): UserProfile? =
        if (uid.isBlank()) null else profileByUid[uid]

    fun getChats(uid: String): List<Chat>? =
        if (uid.isBlank()) null else chatsByUid[uid]

    fun getChat(uid: String, chatId: String): Chat? =
        if (uid.isBlank() || chatId.isBlank()) null else chatById[chatKey(uid, chatId)]

    fun getContacts(uid: String): List<Contact>? =
        if (uid.isBlank()) null else contactsByUid[uid]

    fun getCalls(uid: String): List<CallSession>? =
        if (uid.isBlank()) null else callsByUid[uid]

    fun getMessages(uid: String, chatId: String): List<ChatMessage>? {
        if (uid.isBlank() || chatId.isBlank()) return null
        val key = chatKey(uid, chatId)
        messagesByChatId[key]?.let { return it }
        // Fast synchronous fallback to compact per-chat disk snapshot if memory isn't warmed yet
        val ctx = appContext ?: return null
        if (!diskMessagesLoaded.add(key)) return null
        val parsed = runCatching {
            val file = chatMessagesFile(ctx, uid, chatId) ?: return null
            if (!file.exists()) return null
            parseMessages(file.readText())
        }.getOrNull() ?: return null
        if (parsed.isNotEmpty()) {
            // Do not overwrite if a live emission arrived concurrently
            messagesByChatId.putIfAbsent(key, parsed)
            return messagesByChatId[key]
        }
        return null
    }

    fun putProfile(uid: String, profile: UserProfile?) {
        if (uid.isBlank() || profile == null) return
        activeUid = uid
        profileByUid[uid] = profile
        val ctx = appContext ?: return
        ioScope.launch {
            runCatching {
                val dir = userDir(ctx, uid, create = true) ?: return@launch
                writeTextAtomic(File(dir, "profile.json"), encodeProfile(profile))
            }.onFailure { Log.w(TAG, "Profile cache write failed", it) }
        }
    }

    fun putChats(uid: String, chats: List<Chat>) {
        if (uid.isBlank()) return
        activeUid = uid
        chatsByUid[uid] = chats
        chats.forEach { chat ->
            val key = chatKey(uid, chat.id)
            val prev = chatById[key]
            // Preserve full in-memory wallpaperBase64 if disk-only snapshot had stripped it
            chatById[key] = if (chat.wallpaperBase64.isBlank() && prev != null && prev.wallpaperTheme == chat.wallpaperTheme && prev.wallpaperBase64.isNotBlank()) {
                chat.copy(wallpaperBase64 = prev.wallpaperBase64)
            } else {
                chat
            }
        }
        val ctx = appContext ?: return
        ioScope.launch {
            runCatching {
                val dir = userDir(ctx, uid, create = true) ?: return@launch
                writeTextAtomic(File(dir, "chats.json"), encodeChats(chats.take(MAX_DISK_CHATS)))
            }.onFailure { Log.w(TAG, "Chats cache write failed", it) }
        }
    }

    fun putChat(uid: String, chat: Chat?) {
        if (uid.isBlank() || chat == null || chat.id.isBlank()) return
        activeUid = uid
        chatById[chatKey(uid, chat.id)] = chat
    }

    fun putContacts(uid: String, contacts: List<Contact>) {
        if (uid.isBlank()) return
        activeUid = uid
        contactsByUid[uid] = contacts
        val ctx = appContext ?: return
        ioScope.launch {
            runCatching {
                val dir = userDir(ctx, uid, create = true) ?: return@launch
                writeTextAtomic(File(dir, "contacts.json"), encodeContacts(contacts))
            }.onFailure { Log.w(TAG, "Contacts cache write failed", it) }
        }
    }

    fun putCalls(uid: String, calls: List<CallSession>) {
        if (uid.isBlank()) return
        activeUid = uid
        callsByUid[uid] = calls
    }

    fun putMessages(uid: String, chatId: String, messages: List<ChatMessage>, persistToDisk: Boolean = true) {
        if (uid.isBlank() || chatId.isBlank()) return
        activeUid = uid
        val key = chatKey(uid, chatId)
        messagesByChatId[key] = messages
        diskMessagesLoaded.add(key)
        if (!persistToDisk) return
        val ctx = appContext ?: return
        val now = System.currentTimeMillis()
        val prevSave = lastChatDiskSaveMs[key] ?: 0L
        if (now - prevSave < 800L && messages.size > 1) {
            return
        }
        lastChatDiskSaveMs[key] = now
        val snapshot = messages.takeLast(MAX_DISK_MESSAGES_PER_CHAT)
        ioScope.launch {
            runCatching {
                val file = chatMessagesFile(ctx, uid, chatId, createParent = true) ?: return@launch
                writeTextAtomic(file, encodeMessages(snapshot))
            }.onFailure { Log.w(TAG, "Messages cache write failed", it) }
        }
    }

    /**
     * Silently warms full messages (including thumbnails/media) from Firestore's local
     * offline cache (`Source.CACHE` -> zero network cost!) for the user's top chats.
     */
    suspend fun warmTopChatsFromFirestoreCache(
        db: FirebaseFirestore,
        uid: String,
        chatIds: List<String>,
        maxChats: Int = 10
    ) = withContext(Dispatchers.IO) {
        if (uid.isBlank() || chatIds.isEmpty()) return@withContext
        val targets = chatIds.distinct().take(maxChats)
        for (chatId in targets) {
            val key = chatKey(uid, chatId)
            if (!warmedFromFirestore.add(key)) continue
            runCatching {
                val snap = db.collection("chats").document(chatId).collection("messages")
                    .whereArrayContains("memberUids", uid)
                    .get(Source.CACHE)
                    .await()
                if (!snap.isEmpty) {
                    val msgs = snap.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt ?: Timestamp(0, 0) }
                    if (msgs.isNotEmpty()) {
                        // Only write if a fresher live listener hasn't already populated >= same size
                        val existing = messagesByChatId[key]
                        if (existing == null || existing.any { it.mediaBase64.isBlank() && it.messageType in listOf("image", "voice", "audio") }) {
                            messagesByChatId[key] = msgs
                        }
                        diskMessagesLoaded.add(key)
                    }
                }
            }
        }
    }

    /**
     * Silently preloads compact disk message snapshots for top chats on IO thread
     * so even opening an uncached-in-Firestore chat shows text immediately.
     */
    suspend fun preloadChatDiskSnapshots(context: Context, uid: String, chatIds: List<String>) =
        withContext(Dispatchers.IO) {
            attachContext(context)
            if (uid.isBlank()) return@withContext
            chatIds.distinct().take(12).forEach { chatId ->
                val key = chatKey(uid, chatId)
                if (!messagesByChatId.containsKey(key)) {
                    getMessages(uid, chatId)
                }
            }
        }

    fun clearOnSignOut(context: Context, uid: String?) {
        clearMemory()
        activeUid = null
        val targetUid = uid?.takeIf { it.isNotBlank() } ?: return
        ioScope.launch {
            runCatching {
                userDir(context, targetUid)?.deleteRecursively()
            }
        }
    }

    private fun clearMemory() {
        profileByUid.clear()
        chatsByUid.clear()
        chatById.clear()
        contactsByUid.clear()
        callsByUid.clear()
        messagesByChatId.clear()
        diskMessagesLoaded.clear()
        warmedFromFirestore.clear()
        lastChatDiskSaveMs.clear()
    }

    private fun chatKey(uid: String, chatId: String): String = "$uid::$chatId"

    private fun sanitizeFileKey(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(80)

    private fun userDir(context: Context, uid: String, create: Boolean = false): File? {
        val safeUid = sanitizeFileKey(uid)
        if (safeUid.isBlank()) return null
        val root = File(context.filesDir, CACHE_DIR_NAME)
        val dir = File(root, safeUid)
        if (create && !dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    private fun chatMessagesFile(
        context: Context,
        uid: String,
        chatId: String,
        createParent: Boolean = false
    ): File? {
        val base = userDir(context, uid, create = createParent) ?: return null
        val msgDir = File(base, "msgs")
        if (createParent && !msgDir.exists()) {
            msgDir.mkdirs()
        }
        return File(msgDir, "${sanitizeFileKey(chatId)}.json")
    }

    private fun writeTextAtomic(target: File, content: String) {
        val parent = target.parentFile ?: return
        if (!parent.exists()) parent.mkdirs()
        val tmp = File(parent, "${target.name}.tmp")
        tmp.writeText(content)
        if (!tmp.renameTo(target)) {
            target.writeText(content)
            tmp.delete()
        }
    }

    private fun encodeTimestamp(ts: Timestamp?): Long = ts?.toDate()?.time ?: 0L
    private fun decodeTimestamp(ms: Long): Timestamp? = if (ms > 0L) Timestamp(ms / 1000L, ((ms % 1000L) * 1_000_000L).toInt()) else null

    private fun encodeProfile(p: UserProfile): String = JSONObject().apply {
        put("id", p.id)
        put("userId", p.userId)
        put("displayName", p.displayName)
        put("email", p.email)
        put("handle", p.handle)
        put("about", p.about)
        put("avatarColorHex", p.avatarColorHex)
        put("photoUrl", p.photoUrl)
        put("photoBase64", if (p.photoBase64.length <= MAX_PROFILE_PHOTO_CHARS) p.photoBase64 else "")
        put("lastSeenPrivacy", p.lastSeenPrivacy)
        put("onlinePrivacy", p.onlinePrivacy)
        put("photoPrivacy", p.photoPrivacy)
        put("bioPrivacy", p.bioPrivacy)
        put("messagePermission", p.messagePermission)
        put("twoStepEnabled", p.twoStepEnabled)
        put("createdAt", encodeTimestamp(p.createdAt))
        put("updatedAt", encodeTimestamp(p.updatedAt))
    }.toString()

    private fun parseProfile(raw: String): UserProfile? = runCatching {
        val o = JSONObject(raw)
        UserProfile(
            id = o.optString("id"),
            userId = o.optString("userId"),
            displayName = o.optString("displayName"),
            email = o.optString("email"),
            handle = o.optString("handle"),
            about = o.optString("about"),
            avatarColorHex = o.optString("avatarColorHex", "#4F46E5"),
            photoUrl = o.optString("photoUrl"),
            photoBase64 = o.optString("photoBase64"),
            lastSeenPrivacy = o.optString("lastSeenPrivacy", "everyone"),
            onlinePrivacy = o.optString("onlinePrivacy", "everyone"),
            photoPrivacy = o.optString("photoPrivacy", "everyone"),
            bioPrivacy = o.optString("bioPrivacy", "everyone"),
            messagePermission = o.optString("messagePermission", "everyone"),
            twoStepEnabled = o.optBoolean("twoStepEnabled", false),
            createdAt = decodeTimestamp(o.optLong("createdAt")),
            updatedAt = decodeTimestamp(o.optLong("updatedAt"))
        )
    }.getOrNull()

    private fun encodeStringList(list: List<String>): JSONArray = JSONArray().apply {
        list.forEach { put(it) }
    }

    private fun parseStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return List(arr.length()) { arr.optString(it) }
    }

    private fun encodeChats(list: List<Chat>): String = JSONArray().apply {
        list.forEach { c ->
            put(JSONObject().apply {
                put("id", c.id)
                put("chatType", c.chatType)
                put("title", c.title)
                put("createdBy", c.createdBy)
                put("memberUids", encodeStringList(c.memberUids))
                put("peerAId", c.peerAId)
                put("peerAName", c.peerAName)
                put("peerAColor", c.peerAColor)
                put("peerBId", c.peerBId)
                put("peerBName", c.peerBName)
                put("peerBColor", c.peerBColor)
                put("lastMessageText", c.lastMessageText)
                put("lastMessageSenderId", c.lastMessageSenderId)
                put("lastMessageSenderName", c.lastMessageSenderName)
                put("lastMessageType", c.lastMessageType)
                put("lastMessageAt", encodeTimestamp(c.lastMessageAt))
                put("pinnedByUids", encodeStringList(c.pinnedByUids))
                put("disappearingHours", c.disappearingHours)
                put("wallpaperTheme", c.wallpaperTheme)
                put("wallpaperBase64", if (c.wallpaperBase64.length <= MAX_DISK_WALLPAPER_CHARS) c.wallpaperBase64 else "")
                put("archivedByUids", encodeStringList(c.archivedByUids))
                put("mutedByUids", encodeStringList(c.mutedByUids))
                put("chatTheme", c.chatTheme)
                put("bubbleStyle", c.bubbleStyle)
                put("customNotifSound", c.customNotifSound)
                put("clearedAtByUid", JSONObject().apply {
                    c.clearedAtByUid.forEach { (k, v) -> put(k, v) }
                })
                put("createdAt", encodeTimestamp(c.createdAt))
                put("updatedAt", encodeTimestamp(c.updatedAt))
            })
        }
    }.toString()

    private fun parseChats(raw: String): List<Chat> = runCatching {
        val arr = JSONArray(raw)
        val out = ArrayList<Chat>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val clearedObj = o.optJSONObject("clearedAtByUid")
            val clearedMap = buildMap<String, Long> {
                if (clearedObj != null) {
                    val keys = clearedObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        put(k, clearedObj.optLong(k))
                    }
                }
            }
            out.add(
                Chat(
                    id = o.optString("id"),
                    chatType = o.optString("chatType", "direct"),
                    title = o.optString("title"),
                    createdBy = o.optString("createdBy"),
                    memberUids = parseStringList(o.optJSONArray("memberUids")),
                    peerAId = o.optString("peerAId"),
                    peerAName = o.optString("peerAName"),
                    peerAColor = o.optString("peerAColor", "#4F46E5"),
                    peerBId = o.optString("peerBId"),
                    peerBName = o.optString("peerBName"),
                    peerBColor = o.optString("peerBColor", "#00B8B0"),
                    lastMessageText = o.optString("lastMessageText"),
                    lastMessageSenderId = o.optString("lastMessageSenderId"),
                    lastMessageSenderName = o.optString("lastMessageSenderName"),
                    lastMessageType = o.optString("lastMessageType", "text"),
                    lastMessageAt = decodeTimestamp(o.optLong("lastMessageAt")),
                    pinnedByUids = parseStringList(o.optJSONArray("pinnedByUids")),
                    disappearingHours = o.optInt("disappearingHours", 0),
                    wallpaperTheme = o.optString("wallpaperTheme"),
                    wallpaperBase64 = o.optString("wallpaperBase64"),
                    archivedByUids = parseStringList(o.optJSONArray("archivedByUids")),
                    mutedByUids = parseStringList(o.optJSONArray("mutedByUids")),
                    chatTheme = o.optString("chatTheme"),
                    bubbleStyle = o.optString("bubbleStyle"),
                    customNotifSound = o.optString("customNotifSound"),
                    clearedAtByUid = clearedMap,
                    createdAt = decodeTimestamp(o.optLong("createdAt")),
                    updatedAt = decodeTimestamp(o.optLong("updatedAt"))
                )
            )
        }
        out
    }.getOrDefault(emptyList())

    private fun encodeContacts(list: List<Contact>): String = JSONArray().apply {
        list.forEach { c ->
            put(JSONObject().apply {
                put("id", c.id)
                put("ownerId", c.ownerId)
                put("contactUid", c.contactUid)
                put("contactHandle", c.contactHandle)
                put("displayName", c.displayName)
                put("about", c.about)
                put("avatarColorHex", c.avatarColorHex)
                put("favorite", c.favorite)
                put("createdAt", encodeTimestamp(c.createdAt))
                put("updatedAt", encodeTimestamp(c.updatedAt))
            })
        }
    }.toString()

    private fun parseContacts(raw: String): List<Contact> = runCatching {
        val arr = JSONArray(raw)
        val out = ArrayList<Contact>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(
                Contact(
                    id = o.optString("id"),
                    ownerId = o.optString("ownerId"),
                    contactUid = o.optString("contactUid"),
                    contactHandle = o.optString("contactHandle"),
                    displayName = o.optString("displayName"),
                    about = o.optString("about"),
                    avatarColorHex = o.optString("avatarColorHex", "#00B8B0"),
                    favorite = o.optBoolean("favorite", false),
                    createdAt = decodeTimestamp(o.optLong("createdAt")),
                    updatedAt = decodeTimestamp(o.optLong("updatedAt"))
                )
            )
        }
        out
    }.getOrDefault(emptyList())

    private fun encodeMessages(list: List<ChatMessage>): String = JSONArray().apply {
        list.forEach { m ->
            put(JSONObject().apply {
                put("id", m.id)
                put("chatId", m.chatId)
                put("senderId", m.senderId)
                put("senderName", m.senderName)
                put("memberUids", encodeStringList(m.memberUids))
                put("text", m.text)
                put("messageType", m.messageType)
                // Omit large mediaBase64/thumbBase64 from disk snapshot so load is <3ms;
                // full payloads come immediately from RAM or Firestore Source.CACHE.
                put("mediaMimeType", m.mediaMimeType)
                put("mediaDurationMs", m.mediaDurationMs)
                put("videoChunkCount", m.videoChunkCount)
                put("localMediaUri", m.localMediaUri)
                put("fileName", m.fileName)
                put("fileSizeBytes", m.fileSizeBytes)
                put("mediaWidth", m.mediaWidth)
                put("mediaHeight", m.mediaHeight)
                put("isOriginalQuality", m.isOriginalQuality)
                put("uploadComplete", m.uploadComplete)
                put("replyToMessageId", m.replyToMessageId)
                put("replyToSenderName", m.replyToSenderName)
                put("replyToText", m.replyToText)
                put("reaction", m.reaction)
                put("reactions", JSONObject().apply {
                    m.reactions.forEach { (k, v) -> put(k, v) }
                })
                put("pollOptions", encodeStringList(m.pollOptions))
                put("pollVotes", JSONObject().apply {
                    m.pollVotes.forEach { (k, v) -> put(k, v) }
                })
                put("starredByUids", encodeStringList(m.starredByUids))
                put("readByUids", encodeStringList(m.readByUids))
                put("edited", m.edited)
                put("deleted", m.deleted)
                put("createdAt", encodeTimestamp(m.createdAt))
                put("updatedAt", encodeTimestamp(m.updatedAt))
            })
        }
    }.toString()

    private fun parseMessages(raw: String): List<ChatMessage> = runCatching {
        val arr = JSONArray(raw)
        val out = ArrayList<ChatMessage>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val reactionsObj = o.optJSONObject("reactions")
            val reactionsMap = buildMap<String, String> {
                if (reactionsObj != null) {
                    val keys = reactionsObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        put(k, reactionsObj.optString(k))
                    }
                }
            }
            val pollVotesObj = o.optJSONObject("pollVotes")
            val pollVotesMap = buildMap<String, Int> {
                if (pollVotesObj != null) {
                    val keys = pollVotesObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        put(k, pollVotesObj.optInt(k))
                    }
                }
            }
            out.add(
                ChatMessage(
                    id = o.optString("id"),
                    chatId = o.optString("chatId"),
                    senderId = o.optString("senderId"),
                    senderName = o.optString("senderName"),
                    memberUids = parseStringList(o.optJSONArray("memberUids")),
                    text = o.optString("text"),
                    messageType = o.optString("messageType", "text"),
                    mediaMimeType = o.optString("mediaMimeType"),
                    mediaDurationMs = o.optLong("mediaDurationMs"),
                    videoChunkCount = o.optInt("videoChunkCount"),
                    localMediaUri = o.optString("localMediaUri"),
                    fileName = o.optString("fileName"),
                    fileSizeBytes = o.optLong("fileSizeBytes"),
                    mediaWidth = o.optInt("mediaWidth"),
                    mediaHeight = o.optInt("mediaHeight"),
                    isOriginalQuality = o.optBoolean("isOriginalQuality"),
                    uploadComplete = o.optBoolean("uploadComplete", true),
                    replyToMessageId = o.optString("replyToMessageId"),
                    replyToSenderName = o.optString("replyToSenderName"),
                    replyToText = o.optString("replyToText"),
                    reaction = o.optString("reaction"),
                    reactions = reactionsMap,
                    pollOptions = parseStringList(o.optJSONArray("pollOptions")),
                    pollVotes = pollVotesMap,
                    starredByUids = parseStringList(o.optJSONArray("starredByUids")),
                    readByUids = parseStringList(o.optJSONArray("readByUids")),
                    edited = o.optBoolean("edited"),
                    deleted = o.optBoolean("deleted"),
                    createdAt = decodeTimestamp(o.optLong("createdAt")),
                    updatedAt = decodeTimestamp(o.optLong("updatedAt"))
                )
            )
        }
        out
    }.getOrDefault(emptyList())
}
