package com.example.data

import com.example.media.PreparedMedia
import com.example.model.CallAudioChunk
import com.example.model.CallIceCandidate
import com.example.model.CallKind
import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.CallTranslation
import com.example.model.CallVideoFrame
import com.example.model.Chat
import com.example.model.ChatKind
import com.example.model.ChatMessage
import com.example.model.Contact
import com.example.model.UserHandle
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class BartaRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    internal val firestore: FirebaseFirestore
        get() = db

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return uid
    }

    private fun <T> Flow<T>.logFirestoreErrors(
        uid: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    fun observeMyProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Cross-user profile observation is not allowed." }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    fun observeChats(userId: String): Flow<List<Chat>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Cross-user chat observation is not allowed." }
        val path = "chats"
        emitAll(
            db.collection("chats")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<Chat> { it.isPinnedBy(uid) }
                                .thenByDescending { it.lastMessageAt ?: it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                        )
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeUnreadMessageCount(chatId: String, userId: String): Flow<Int> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Cross-user unread observation is not allowed." }
        emitAll(
            db.collection("chats").document(chatId).collection("messages")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.count { doc ->
                        val deleted = doc.getBoolean("deleted") == true
                        val type = doc.getString("messageType").orEmpty()
                        val senderId = doc.getString("senderId").orEmpty()
                        val readBy = (doc.get("readByUids") as? List<*>) ?: emptyList<Any?>()
                        if (deleted || type == "system" || senderId.isBlank() || senderId == uid) {
                            false
                        } else {
                            !readBy.contains(uid)
                        }
                    }
                }
                .catch { emit(0) }
        )
    }

    fun observeChat(chatId: String, userId: String): Flow<Chat?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Cross-user chat observation is not allowed." }
        val path = "chats/$chatId"
        emitAll(
            db.collection("chats").document(chatId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    fun observeMessages(chatId: String, userId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Cross-user message observation is not allowed." }
        val path = "chats/$chatId/messages"
        emitAll(
            db.collection("chats").document(chatId).collection("messages")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeContacts(userId: String): Flow<List<Contact>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Cross-user contact observation is not allowed." }
        val path = "users/$uid/contacts"
        emitAll(
            db.collection("users").document(uid).collection("contacts")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Contact::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<Contact> { it.favorite }
                                .thenBy { it.displayName.lowercase() }
                        )
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeCalls(userId: String): Flow<List<CallSession>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Cross-user call observation is not allowed." }
        val path = "calls"
        emitAll(
            db.collection("calls")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filterNot { it.chatId.startsWith(SECRET_CALL_CHAT_PREFIX) }
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeCall(callId: String, userId: String): Flow<CallSession?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Cross-user call observation is not allowed." }
        val path = "calls/$callId"
        emitAll(
            db.collection("calls").document(callId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    suspend fun ensureUserInitialized(
        firebaseUser: FirebaseUser,
        selfTitle: String,
        selfWelcomeMessage: String
    ): Result<UserProfile> {
        val uid = firebaseUser.uid
        val userDocRef = db.collection("users").document(uid)
        var currentOp = OperationType.GET
        var currentPath = userDocRef.path
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Signed-in user mismatch during profile initialization." }

            val existingSnapshot = userDocRef.get().await()
            val profile = if (existingSnapshot.exists()) {
                val parsed = existingSnapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Failed to parse existing profile.")
                if (parsed.handle.isNotBlank()) {
                    val handleRef = db.collection("handles").document(parsed.handle)
                    currentOp = OperationType.GET
                    currentPath = handleRef.path
                    val handleSnap = handleRef.get().await()
                    if (!handleSnap.exists()) {
                        currentOp = OperationType.CREATE
                        handleRef.set(
                            mapOf(
                                "userId" to uid,
                                "handle" to parsed.handle,
                                "displayName" to parsed.displayName.ifBlank { "PipChat User" }.take(60),
                                "about" to parsed.about.take(140),
                                "avatarColorHex" to parsed.avatarColorHex.ifBlank { "#4F46E5" }.take(16),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
                parsed
            } else {
                val safeEmail = firebaseUser.email
                    ?.takeUnless { com.example.auth.PhonePasswordAuthHelper.isSyntheticPhoneEmail(it) }
                    ?.take(120)
                val rawName = firebaseUser.displayName?.trim().orEmpty()
                    .ifBlank { safeEmail?.substringBefore("@").orEmpty() }
                    .ifBlank { "PipVoice User" }
                    .take(60)
                val baseHandle = rawName.lowercase()
                    .replace(Regex("[^a-z0-9]"), "_")
                    .replace(Regex("_+"), "_")
                    .trim('_')
                    .ifBlank { "user" }
                    .take(26)
                val suffix = uid.take(6).lowercase().replace(Regex("[^a-z0-9]"), "x")
                val handle = "${baseHandle}_$suffix".take(40).let {
                    if (it.length < 3) "user_$suffix" else it
                }
                val palette = listOf("#4F46E5", "#00B8B0", "#7C3AED", "#D93678", "#2563EB", "#0EA5E9")
                val avatarColor = palette[(uid.hashCode().ushr(1)) % palette.size]
                val defaultAbout = "Hey there! I'm using PipVoice."

                val profilePayload = mapOf(
                    "userId" to uid,
                    "displayName" to rawName,
                    "email" to safeEmail,
                    "handle" to handle,
                    "about" to defaultAbout,
                    "avatarColorHex" to avatarColor,
                    "photoUrl" to firebaseUser.photoUrl?.toString()?.take(500),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }

                currentOp = OperationType.CREATE
                currentPath = userDocRef.path
                userDocRef.set(profilePayload).await()

                val handleRef = db.collection("handles").document(handle)
                currentPath = handleRef.path
                val handlePayload = mapOf(
                    "userId" to uid,
                    "handle" to handle,
                    "displayName" to rawName,
                    "about" to defaultAbout,
                    "avatarColorHex" to avatarColor,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                handleRef.set(handlePayload).await()

                UserProfile(
                    id = uid,
                    userId = uid,
                    displayName = rawName,
                    email = firebaseUser.email.orEmpty(),
                    handle = handle,
                    about = defaultAbout,
                    avatarColorHex = avatarColor,
                    photoUrl = firebaseUser.photoUrl?.toString().orEmpty()
                )
            }

            // Ensure personal Notes-to-Self chat exists
            val selfChatId = "self_$uid"
            val selfChatRef = db.collection("chats").document(selfChatId)
            currentOp = OperationType.GET
            currentPath = selfChatRef.path
            val selfSnapshot = selfChatRef.get().await()
            if (!selfSnapshot.exists()) {
                currentOp = OperationType.CREATE
                val chatPayload = mapOf(
                    "chatType" to ChatKind.SELF.raw,
                    "title" to selfTitle.take(80),
                    "createdBy" to uid,
                    "memberUids" to listOf(uid),
                    "peerAId" to uid,
                    "peerAName" to profile.displayName.take(60),
                    "peerAColor" to profile.avatarColorHex.take(16),
                    "lastMessageText" to selfWelcomeMessage.take(500),
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderName" to profile.displayName.take(60),
                    "lastMessageType" to "system",
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "pinnedByUids" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                selfChatRef.set(chatPayload).await()

                val welcomeMsgRef = selfChatRef.collection("messages").document("welcome_1")
                currentPath = welcomeMsgRef.path
                val welcomeMsgPayload = mapOf(
                    "chatId" to selfChatId,
                    "senderId" to uid,
                    "senderName" to profile.displayName.take(60),
                    "memberUids" to listOf(uid),
                    "text" to selfWelcomeMessage.take(2000),
                    "messageType" to "system",
                    "starredByUids" to emptyList<String>(),
                    "readByUids" to listOf(uid),
                    "edited" to false,
                    "deleted" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                welcomeMsgRef.set(welcomeMsgPayload).await()
            }

            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, currentOp, currentPath)
            Result.failure(e)
        }
    }

    suspend fun findUserByHandle(rawHandle: String): Result<UserHandle?> {
        val normalized = normalizeHandle(rawHandle)
        if (normalized.length < 3 || normalized.length > 40) {
            return Result.success(null)
        }
        val path = "handles/$normalized"
        return try {
            requireUserId()
            val snapshot = db.collection("handles").document(normalized).get().await()
            val handle = if (snapshot.exists()) {
                snapshot.toObject(UserHandle::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }
            Result.success(handle)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    fun observeHandlePresence(rawHandle: String): Flow<UserHandle?> = flow {
        val normalized = normalizeHandle(rawHandle)
        if (normalized.length < 3 || normalized.length > 40) {
            emit(null)
            return@flow
        }
        requireUserId()
        emitAll(
            db.collection("handles").document(normalized)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserHandle::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { emit(null) }
        )
    }

    suspend fun startDirectChatByHandle(
        myProfile: UserProfile,
        rawHandle: String,
        selfTitle: String
    ): Result<String> {
        val normalized = normalizeHandle(rawHandle)
        if (normalized.length < 3 || normalized.length > 40) {
            return Result.failure(IllegalArgumentException("Handle must be at least 3 characters"))
        }
        return try {
            val uid = requireUserId()
            if (normalized == myProfile.handle) {
                return Result.success("self_$uid")
            }
            val handleResult = findUserByHandle(normalized).getOrThrow()
                ?: return Result.failure(NoSuchElementException("No user found with this handle"))

            startDirectChatWithUser(myProfile, handleResult, selfTitle)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun startDirectChatWithUser(
        myProfile: UserProfile,
        target: UserHandle,
        selfTitle: String
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (target.userId == uid) {
            return Result.success("self_$uid")
        }

        val chatId = if (uid < target.userId) "dm_${uid}_${target.userId}" else "dm_${target.userId}_${uid}"
        val chatRef = db.collection("chats").document(chatId)

        return try {
            val existing = chatRef.get().await()
            val contactRef = db.collection("users").document(uid).collection("contacts").document(target.userId)
            val contactSnap = contactRef.get().await()
            if (!existing.exists()) {
                val isContact = contactSnap.exists()
                if (!target.canReceiveMessageFrom(isContact)) {
                    val reason = if (target.messagePermission == com.example.model.PrivacyVisibility.NOBODY.raw) {
                        "This user is not accepting new messages."
                    } else {
                        "This user only accepts messages from their contacts."
                    }
                    return Result.failure(IllegalStateException(reason))
                }
                val payload = mapOf(
                    "chatType" to ChatKind.DIRECT.raw,
                    "title" to target.displayName.ifBlank { selfTitle }.take(80),
                    "createdBy" to uid,
                    "memberUids" to listOf(uid, target.userId).distinct(),
                    "peerAId" to uid,
                    "peerAName" to myProfile.displayName.ifBlank { "Me" }.take(60),
                    "peerAColor" to myProfile.avatarColorHex.ifBlank { "#00A884" }.take(16),
                    "peerBId" to target.userId,
                    "peerBName" to target.displayName.ifBlank { target.handle }.take(60),
                    "peerBColor" to target.avatarColorHex.ifBlank { "#128C7E" }.take(16),
                    "lastMessageText" to "",
                    "lastMessageSenderId" to "",
                    "lastMessageSenderName" to "",
                    "lastMessageType" to "text",
                    "pinnedByUids" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                chatRef.set(payload).await()
            }

            // Ensure target is also saved in user's contacts
            if (!contactSnap.exists()) {
                val contactPayload = mapOf(
                    "ownerId" to uid,
                    "contactUid" to target.userId,
                    "contactHandle" to target.handle.take(40),
                    "displayName" to target.displayName.ifBlank { target.handle }.take(60),
                    "about" to target.about.take(140),
                    "avatarColorHex" to target.avatarColorHex.ifBlank { "#128C7E" }.take(16),
                    "favorite" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                contactRef.set(contactPayload).await()
            }

            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, chatRef.path)
            Result.failure(e)
        }
    }

    suspend fun createGroupChat(
        myProfile: UserProfile,
        title: String,
        selectedContacts: List<Contact>
    ): Result<String> {
        val cleanTitle = title.trim().take(80)
        if (cleanTitle.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter a group name"))
        }
        val chatRef = db.collection("chats").document()
        return try {
            val uid = requireUserId()
            val members = (listOf(uid) + selectedContacts.map { it.contactUid })
                .filter { it.isNotBlank() }
                .distinct()
                .take(20)
            val senderName = myProfile.displayName.ifBlank { "Me" }.take(60)
            val introText = "$senderName created this group"
            val payload = mapOf(
                "chatType" to ChatKind.GROUP.raw,
                "title" to cleanTitle,
                "createdBy" to uid,
                "memberUids" to members,
                "lastMessageText" to introText.take(500),
                "lastMessageSenderId" to uid,
                "lastMessageSenderName" to senderName,
                "lastMessageType" to "system",
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "pinnedByUids" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            chatRef.set(payload).await()

            val msgRef = chatRef.collection("messages").document()
            val msgPayload = mapOf(
                "chatId" to chatRef.id,
                "senderId" to uid,
                "senderName" to senderName,
                "memberUids" to members,
                "text" to introText.take(2000),
                "messageType" to "system",
                "starredByUids" to emptyList<String>(),
                "readByUids" to listOf(uid),
                "edited" to false,
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            msgRef.set(msgPayload).await()
            Result.success(chatRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, chatRef.path)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        chat: Chat,
        senderProfile: UserProfile,
        rawText: String,
        replyTo: ChatMessage? = null
    ): Result<Unit> {
        val cleanText = rawText.trim().take(2000)
        if (cleanText.isBlank()) {
            return Result.failure(IllegalArgumentException("Message cannot be empty"))
        }
        val chatRef = db.collection("chats").document(chat.id)
        val msgRef = chatRef.collection("messages").document()
        return try {
            val uid = requireUserId()
            if (isDirectPeerBlockedByMe(uid, chat)) {
                return Result.failure(IllegalStateException("You blocked this user. Unblock them to send messages."))
            }
            val senderName = senderProfile.displayName.ifBlank { "User" }.take(60)
            val msgPayload = mapOf(
                "chatId" to chat.id,
                "senderId" to uid,
                "senderName" to senderName,
                "memberUids" to chat.memberUids.take(20),
                "text" to cleanText,
                "messageType" to "text",
                "replyToMessageId" to replyTo?.id?.take(128),
                "replyToSenderName" to replyTo?.senderName?.take(60),
                "replyToText" to replyTo?.text?.let { com.example.effects.MessageEffectCodec.stripPrefix(it).take(200) },
                "starredByUids" to emptyList<String>(),
                "readByUids" to listOf(uid),
                "edited" to false,
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            msgRef.set(msgPayload).await()

            val previewClean = com.example.ai.TextTranslationPair.readableText(cleanText)
            chatRef.update(
                mapOf(
                    "lastMessageText" to previewClean.take(500),
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderName" to senderName,
                    "lastMessageType" to "text",
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun sendMediaMessageByChatId(
        chatId: String,
        chatSnapshot: Chat?,
        senderProfile: UserProfile,
        media: PreparedMedia,
        rawCaption: String,
        replyTo: ChatMessage? = null
    ): Result<Unit> {
        val resolvedChat = chatSnapshot ?: run {
            val chatRef = db.collection("chats").document(chatId)
            try {
                requireUserId()
                val snap = chatRef.get().await()
                snap.toObject(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: return Result.failure(NoSuchElementException("Chat not found"))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.GET, chatRef.path)
                return Result.failure(e)
            }
        }
        return sendMediaMessage(resolvedChat, senderProfile, media, rawCaption, replyTo)
    }

    suspend fun sendMediaMessage(
        chat: Chat,
        senderProfile: UserProfile,
        media: PreparedMedia,
        rawCaption: String,
        replyTo: ChatMessage? = null
    ): Result<Unit> {
        val caption = rawCaption.trim().take(2000)
        val messageText = caption.ifBlank { media.previewLabel }
        val chatRef = db.collection("chats").document(chat.id)
        val msgRef = chatRef.collection("messages").document()
        return try {
            val uid = requireUserId()
            val senderName = senderProfile.displayName.ifBlank { "User" }.take(60)
            val members = chat.memberUids.ifEmpty { listOf(uid) }.take(20)
            val msgPayload = mapOf(
                "chatId" to chat.id,
                "senderId" to uid,
                "senderName" to senderName,
                "memberUids" to members,
                "text" to messageText,
                "messageType" to media.messageType,
                "mediaBase64" to media.mediaBase64.takeIf { it.isNotBlank() }?.take(650_000),
                "thumbBase64" to media.thumbBase64.takeIf { it.isNotBlank() }?.take(140_000),
                "mediaMimeType" to media.mimeType.takeIf { it.isNotBlank() }?.take(128),
                "mediaDurationMs" to media.durationMs.coerceIn(0L, 36_000_000L).toInt(),
                "localMediaUri" to media.localUri.takeIf { it.isNotBlank() }?.take(500),
                "fileName" to media.fileName.takeIf { it.isNotBlank() }?.take(240),
                "fileSizeBytes" to media.rawFileSizeBytes.coerceIn(0L, 104_857_600L).toInt(),
                "mediaWidth" to media.mediaWidth.coerceIn(0, 16_000),
                "mediaHeight" to media.mediaHeight.coerceIn(0, 16_000),
                "mediaBitrate" to media.mediaBitrate.coerceIn(0L, 500_000_000L).toInt(),
                "mediaFps" to media.mediaFps.coerceIn(0f, 240f).toDouble(),
                "mediaChecksumSha256" to media.sha256.takeIf { it.isNotBlank() }?.take(64),
                "isOriginalQuality" to media.isOriginalQuality,
                "uploadComplete" to true,
                "replyToMessageId" to replyTo?.id?.take(128),
                "replyToSenderName" to replyTo?.senderName?.take(60),
                "replyToText" to replyTo?.text?.take(200),
                "starredByUids" to emptyList<String>(),
                "readByUids" to listOf(uid),
                "edited" to false,
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            msgRef.set(msgPayload).await()

            val chatPreview = if (caption.isNotBlank()) "${media.previewLabel}: $caption" else media.previewLabel
            chatRef.update(
                mapOf(
                    "lastMessageText" to chatPreview.take(500),
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderName" to senderName,
                    "lastMessageType" to media.messageType,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun editMessage(chatId: String, messageId: String, newText: String): Result<Unit> {
        val cleanText = newText.trim().take(2000)
        if (cleanText.isBlank()) {
            return Result.failure(IllegalArgumentException("Message cannot be empty"))
        }
        val msgRef = db.collection("chats").document(chatId).collection("messages").document(messageId)
        return try {
            requireUserId()
            msgRef.update(
                mapOf(
                    "text" to cleanText,
                    "edited" to true,
                    "deleted" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun softDeleteMessage(chatId: String, messageId: String, deletedPlaceholder: String): Result<Unit> {
        val msgRef = db.collection("chats").document(chatId).collection("messages").document(messageId)
        return try {
            requireUserId()
            msgRef.update(
                mapOf(
                    "text" to deletedPlaceholder.take(2000),
                    "edited" to false,
                    "deleted" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleReaction(chatId: String, message: ChatMessage, emoji: String): Result<Unit> {
        val msgRef = db.collection("chats").document(chatId).collection("messages").document(message.id)
        return try {
            val uid = requireUserId()
            val safeEmoji = emoji.trim().take(16)
            db.runTransaction { tx ->
                val snap = tx.get(msgRef)
                val existingRaw = snap.get("reactions") as? Map<*, *>
                val nextMap = mutableMapOf<String, String>()
                existingRaw?.forEach { (k, v) ->
                    if (k is String && v is String && v.isNotBlank()) {
                        nextMap[k] = v
                    }
                }
                val currentMine = nextMap[uid].orEmpty()
                val nextReactionForLegacy: String
                if (currentMine == safeEmoji || (currentMine.replace("\uFE0F", "") == safeEmoji.replace("\uFE0F", "") && currentMine.isNotEmpty())) {
                    nextMap.remove(uid)
                    nextReactionForLegacy = nextMap.values.firstOrNull().orEmpty()
                } else {
                    nextMap[uid] = safeEmoji
                    nextReactionForLegacy = safeEmoji
                }
                tx.update(
                    msgRef,
                    mapOf(
                        "reaction" to nextReactionForLegacy.take(16),
                        "reactions" to nextMap,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleStarMessage(chatId: String, message: ChatMessage): Result<Unit> {
        val msgRef = db.collection("chats").document(chatId).collection("messages").document(message.id)
        return try {
            val uid = requireUserId()
            val updatedStars = if (uid in message.starredByUids) {
                message.starredByUids - uid
            } else {
                (message.starredByUids + uid).distinct().take(20)
            }
            msgRef.update(
                mapOf(
                    "starredByUids" to updatedStars,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun markMessagesAsRead(chatId: String, messages: List<ChatMessage>): Result<Unit> {
        return try {
            val uid = requireUserId()
            val unread = messages.filter {
                !it.deleted &&
                    it.messageType != "system" &&
                    it.senderId.isNotBlank() &&
                    it.senderId != uid &&
                    uid !in it.readByUids
            }
            if (unread.isEmpty()) return Result.success(Unit)
            val messagesCol = db.collection("chats").document(chatId).collection("messages")
            for (chunk in unread.chunked(200)) {
                val batch = db.batch()
                for (msg in chunk) {
                    val updatedRead = (msg.readByUids + uid).distinct().take(20)
                    batch.update(
                        messagesCol.document(msg.id),
                        mapOf(
                            "readByUids" to updatedRead,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages")
            Result.failure(e)
        }
    }

    suspend fun togglePinChat(chat: Chat): Result<Unit> {
        val chatRef = db.collection("chats").document(chat.id)
        return try {
            val uid = requireUserId()
            val nextPinned = if (uid in chat.pinnedByUids) {
                chat.pinnedByUids - uid
            } else {
                (chat.pinnedByUids + uid).distinct().take(20)
            }
            chatRef.update(
                mapOf(
                    "pinnedByUids" to nextPinned,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, chatRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteChat(chatId: String): Result<Unit> {
        val chatRef = db.collection("chats").document(chatId)
        return try {
            requireUserId()
            chatRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, chatRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        currentProfile: UserProfile,
        newName: String,
        newAbout: String,
        newAvatarColorHex: String? = null,
        newPhotoBase64: String? = null,
        newCoverPhotoBase64: String? = null
    ): Result<Unit> {
        val cleanName = newName.trim().take(60)
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("Name cannot be empty"))
        }
        val cleanAbout = newAbout.trim().take(140)
        val userRef = db.collection("users").document(currentProfile.userId)
        return try {
            val uid = requireUserId()
            check(uid == currentProfile.userId) { "Cross-user profile update denied." }
            val userUpdates = mutableMapOf<String, Any>(
                "displayName" to cleanName,
                "about" to cleanAbout,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val handleUpdates = mutableMapOf<String, Any>(
                "displayName" to cleanName,
                "about" to cleanAbout,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (newAvatarColorHex != null) {
                val safeColor = newAvatarColorHex.take(16)
                userUpdates["avatarColorHex"] = safeColor
                handleUpdates["avatarColorHex"] = safeColor
            }
            if (newPhotoBase64 != null) {
                val safePhoto = newPhotoBase64.take(115_000)
                userUpdates["photoBase64"] = safePhoto
                handleUpdates["photoBase64"] = safePhoto
            }
            if (newCoverPhotoBase64 != null) {
                val safeCover = newCoverPhotoBase64.take(150_000)
                userUpdates["coverPhotoBase64"] = safeCover
                handleUpdates["coverPhotoBase64"] = safeCover
            }

            userRef.update(userUpdates).await()

            if (currentProfile.handle.isNotBlank()) {
                db.collection("handles").document(currentProfile.handle).update(handleUpdates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            Result.failure(e)
        }
    }

    suspend fun updatePresence(handle: String): Result<Unit> {
        val normalized = normalizeHandle(handle)
        if (normalized.length < 3) return Result.success(Unit)
        return try {
            requireUserId()
            db.collection("handles").document(normalized).update(
                mapOf(
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateTypingStatus(chatId: String, profile: UserProfile, isTyping: Boolean): Result<Unit> {
        val chatRef = db.collection("chats").document(chatId)
        return try {
            val uid = requireUserId()
            chatRef.update(
                mapOf(
                    "typingUid" to if (isTyping) uid else "",
                    "typingName" to if (isTyping) profile.displayName.ifBlank { "Friend" }.take(60) else "",
                    "typingAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateDisappearingHours(chatId: String, hours: Int): Result<Unit> {
        val chatRef = db.collection("chats").document(chatId)
        return try {
            requireUserId()
            chatRef.update(
                mapOf(
                    "disappearingHours" to hours.coerceIn(0, 720),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, chatRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateChatWallpaper(
        chatId: String,
        themeId: String,
        wallpaperBase64: String
    ): Result<Unit> {
        val chatRef = db.collection("chats").document(chatId)
        return try {
            val uid = requireUserId()
            chatRef.update(
                mapOf(
                    "wallpaperTheme" to themeId.take(32),
                    "wallpaperBase64" to wallpaperBase64.take(260_000),
                    "wallpaperUpdatedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, chatRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateGroupTitleAndMembers(
        chatId: String,
        newTitle: String? = null,
        newMemberUids: List<String>? = null
    ): Result<Unit> {
        val chatRef = db.collection("chats").document(chatId)
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (newTitle != null) {
                val cleanTitle = newTitle.trim().take(60)
                if (cleanTitle.isBlank()) {
                    return Result.failure(IllegalArgumentException("Group name cannot be empty"))
                }
                updates["title"] = cleanTitle
            }
            if (newMemberUids != null) {
                updates["memberUids"] = newMemberUids.distinct().take(20)
            }
            chatRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, chatRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleMuteChat(chat: Chat): Result<Unit> {
        val chatRef = db.collection("chats").document(chat.id)
        return try {
            val uid = requireUserId()
            val next = if (uid in chat.mutedByUids) chat.mutedByUids - uid else (chat.mutedByUids + uid).distinct().take(20)
            chatRef.update(
                mapOf(
                    "mutedByUids" to next,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, chatRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateChatStyle(
        chatId: String,
        chatTheme: String? = null,
        bubbleStyle: String? = null,
        customNotifSound: String? = null
    ): Result<Unit> {
        val chatRef = db.collection("chats").document(chatId)
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (chatTheme != null) updates["chatTheme"] = chatTheme.take(32)
            if (bubbleStyle != null) updates["bubbleStyle"] = bubbleStyle.take(32)
            if (customNotifSound != null) updates["customNotifSound"] = customNotifSound.take(48)
            chatRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, chatRef.path)
            Result.failure(e)
        }
    }

    suspend fun sendGroupPayloadMessage(
        chat: Chat,
        senderProfile: UserProfile,
        encodedText: String,
        previewText: String? = null
    ): Result<Unit> {
        val cleanText = encodedText.trim().take(2000)
        if (cleanText.isBlank()) {
            return Result.failure(IllegalArgumentException("Payload cannot be empty"))
        }
        val chatRef = db.collection("chats").document(chat.id)
        val msgRef = chatRef.collection("messages").document()
        return try {
            val uid = requireUserId()
            val senderName = senderProfile.displayName.ifBlank { "User" }.take(60)
            val msgPayload = mapOf(
                "chatId" to chat.id,
                "senderId" to uid,
                "senderName" to senderName,
                "memberUids" to chat.memberUids.take(20),
                "text" to cleanText,
                "messageType" to "text",
                "starredByUids" to emptyList<String>(),
                "readByUids" to listOf(uid),
                "edited" to false,
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            msgRef.set(msgPayload).await()
            if (!previewText.isNullOrBlank()) {
                chatRef.update(
                    mapOf(
                        "lastMessageText" to previewText.take(500),
                        "lastMessageSenderId" to uid,
                        "lastMessageSenderName" to senderName,
                        "lastMessageType" to "text",
                        "lastMessageAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun sendChunkedMediaMessage(
        chatId: String,
        chatSnapshot: Chat?,
        senderProfile: UserProfile,
        media: PreparedMedia,
        rawCaption: String,
        replyTo: ChatMessage? = null,
        context: android.content.Context? = null,
        onProgress: (Int) -> Unit = {}
    ): Result<Unit> {
        val file = java.io.File(media.localFilePath)
        val chunks = com.example.media.MediaAttachmentHelper.splitFileToBase64Chunks(file)
        if (chunks.isEmpty() || chunks.size > com.example.media.MediaAttachmentHelper.MAX_CHUNKS) {
            return Result.failure(
                IllegalArgumentException("File exceeds maximum cloud transfer limit (25 MB) or is unreadable")
            )
        }

        val resolvedChat = chatSnapshot ?: run {
            try {
                requireUserId()
                db.collection("chats").document(chatId).get().await()
                    .toObject(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: return Result.failure(NoSuchElementException("Chat not found"))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return Result.failure(e)
            }
        }

        val caption = rawCaption.trim().take(2000)
        val messageText = caption.ifBlank { media.previewLabel }
        val chatRef = db.collection("chats").document(resolvedChat.id)
        val transferKey = if (media.sha256.isNotBlank()) "${resolvedChat.id}_${media.sha256.take(24)}" else ""
        val savedResume = if (context != null && transferKey.isNotBlank()) {
            com.example.media.UploadResumeStore.loadResume(context, transferKey)
        } else null
        val msgRef = if (savedResume != null) {
            chatRef.collection("messages").document(savedResume.messageId)
        } else {
            chatRef.collection("messages").document()
        }
        val completedSet = savedResume?.completedChunks?.toMutableSet() ?: mutableSetOf()

        return try {
            val uid = requireUserId()
            val senderName = senderProfile.displayName.ifBlank { "User" }.take(60)
            val members = resolvedChat.memberUids.ifEmpty { listOf(uid) }.take(20)
            onProgress(5)

            if (savedResume == null) {
                val msgPayload = mapOf(
                    "chatId" to resolvedChat.id,
                    "senderId" to uid,
                    "senderName" to senderName,
                    "memberUids" to members,
                    "text" to messageText,
                    "messageType" to media.messageType,
                    "thumbBase64" to media.thumbBase64.takeIf { it.isNotBlank() }?.take(140_000),
                    "mediaMimeType" to media.mimeType.takeIf { it.isNotBlank() }?.take(128),
                    "mediaDurationMs" to media.durationMs.coerceIn(0L, 36_000_000L).toInt(),
                    "videoChunkCount" to chunks.size,
                    "localMediaUri" to media.localUri.takeIf { it.isNotBlank() }?.take(500),
                    "fileName" to media.fileName.takeIf { it.isNotBlank() }?.take(240),
                    "fileSizeBytes" to media.rawFileSizeBytes.coerceIn(0L, 104_857_600L).toInt(),
                    "mediaWidth" to media.mediaWidth.coerceIn(0, 16_000),
                    "mediaHeight" to media.mediaHeight.coerceIn(0, 16_000),
                    "mediaBitrate" to media.mediaBitrate.coerceIn(0L, 500_000_000L).toInt(),
                    "mediaFps" to media.mediaFps.coerceIn(0f, 240f).toDouble(),
                    "mediaChecksumSha256" to media.sha256.takeIf { it.isNotBlank() }?.take(64),
                    "isOriginalQuality" to media.isOriginalQuality,
                    "uploadComplete" to false,
                    "replyToMessageId" to replyTo?.id?.take(128),
                    "replyToSenderName" to replyTo?.senderName?.take(60),
                    "replyToText" to replyTo?.text?.take(200),
                    "starredByUids" to emptyList<String>(),
                    "readByUids" to listOf(uid),
                    "edited" to false,
                    "deleted" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                msgRef.set(msgPayload).await()
                if (context != null && transferKey.isNotBlank()) {
                    com.example.media.UploadResumeStore.saveResume(context, transferKey, msgRef.id, completedSet)
                }
            }

            chunks.forEachIndexed { idx, base64Chunk ->
                if (idx in completedSet) {
                    val pct = 10 + (((idx + 1) * 85) / chunks.size)
                    onProgress(pct.coerceIn(10, 95))
                    return@forEachIndexed
                }
                val chunkPayload = mapOf(
                    "senderId" to uid,
                    "memberUids" to members,
                    "chunkIndex" to idx,
                    "dataBase64" to base64Chunk.take(600_000),
                    "createdAt" to FieldValue.serverTimestamp()
                )
                var lastErr: Exception? = null
                var uploaded = false
                for (attempt in 1..3) {
                    try {
                        msgRef.collection("mediaChunks").document(idx.toString()).set(chunkPayload).await()
                        uploaded = true
                        break
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        lastErr = e
                        kotlinx.coroutines.delay(attempt * 500L)
                    }
                }
                if (!uploaded) {
                    throw lastErr ?: IllegalStateException("Failed to upload chunk #$idx")
                }
                completedSet.add(idx)
                if (context != null && transferKey.isNotBlank()) {
                    com.example.media.UploadResumeStore.saveResume(context, transferKey, msgRef.id, completedSet)
                }
                val pct = 10 + (((idx + 1) * 85) / chunks.size)
                onProgress(pct.coerceIn(10, 95))
            }

            msgRef.update(
                mapOf(
                    "uploadComplete" to true,
                    "videoChunkCount" to chunks.size,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val chatPreview = if (caption.isNotBlank()) "${media.previewLabel}: $caption" else media.previewLabel
            chatRef.update(
                mapOf(
                    "lastMessageText" to chatPreview.take(500),
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderName" to senderName,
                    "lastMessageType" to media.messageType,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (context != null && transferKey.isNotBlank()) {
                com.example.media.UploadResumeStore.clearResume(context, transferKey)
            }
            onProgress(100)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun fetchVideoChunks(
        chatId: String,
        messageId: String,
        chunkCount: Int,
        onProgress: (Int) -> Unit = {}
    ): Result<List<String>> {
        if (chunkCount <= 0) return Result.success(emptyList())
        return try {
            requireUserId()
            val ordered = mutableListOf<String>()
            val baseRef = db.collection("chats").document(chatId)
                .collection("messages").document(messageId)
                .collection("mediaChunks")
            for (idx in 0 until chunkCount) {
                var data = ""
                var lastErr: Exception? = null
                for (attempt in 1..3) {
                    try {
                        val snap = baseRef.document(idx.toString()).get().await()
                        data = snap.getString("dataBase64").orEmpty()
                        if (data.isNotBlank()) break
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        lastErr = e
                        kotlinx.coroutines.delay(attempt * 400L)
                    }
                }
                if (data.isBlank()) {
                    return Result.failure(lastErr ?: NoSuchElementException("Media chunk #$idx not found"))
                }
                ordered.add(data)
                onProgress((((idx + 1) * 90) / chunkCount).coerceIn(1, 90))
            }
            Result.success(ordered)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "chats/$chatId/messages/$messageId/mediaChunks")
            Result.failure(e)
        }
    }

    suspend fun sendPollMessage(
        chat: Chat,
        senderProfile: UserProfile,
        question: String,
        options: List<String>
    ): Result<Unit> {
        val cleanQuestion = question.trim().take(200)
        val cleanOptions = options.map { it.trim().take(80) }.filter { it.isNotBlank() }.take(6)
        if (cleanQuestion.isBlank() || cleanOptions.size < 2) {
            return Result.failure(IllegalArgumentException("Enter a question and at least 2 options"))
        }
        val chatRef = db.collection("chats").document(chat.id)
        val msgRef = chatRef.collection("messages").document()
        return try {
            val uid = requireUserId()
            val senderName = senderProfile.displayName.ifBlank { "User" }.take(60)
            val members = chat.memberUids.ifEmpty { listOf(uid) }.take(20)
            msgRef.set(
                mapOf(
                    "chatId" to chat.id,
                    "senderId" to uid,
                    "senderName" to senderName,
                    "memberUids" to members,
                    "text" to cleanQuestion,
                    "messageType" to "poll",
                    "pollOptions" to cleanOptions,
                    "pollVotes" to emptyMap<String, Int>(),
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
                    "lastMessageText" to "📊 $cleanQuestion".take(500),
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderName" to senderName,
                    "lastMessageType" to "poll",
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun voteOnPoll(chatId: String, message: ChatMessage, optionIndex: Int): Result<Unit> {
        val msgRef = db.collection("chats").document(chatId).collection("messages").document(message.id)
        return try {
            val uid = requireUserId()
            val nextVotes = message.pollVotes.toMutableMap()
            if (nextVotes[uid] == optionIndex) {
                nextVotes.remove(uid)
            } else {
                nextVotes[uid] = optionIndex
            }
            msgRef.update(
                mapOf(
                    "pollVotes" to nextVotes,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun forwardMessage(
        targetChat: Chat,
        senderProfile: UserProfile,
        sourceMessage: ChatMessage
    ): Result<Unit> {
        val chatRef = db.collection("chats").document(targetChat.id)
        val msgRef = chatRef.collection("messages").document()
        return try {
            val uid = requireUserId()
            val senderName = senderProfile.displayName.ifBlank { "User" }.take(60)
            val members = targetChat.memberUids.ifEmpty { listOf(uid) }.take(20)
            val payload = mutableMapOf<String, Any>(
                "chatId" to targetChat.id,
                "senderId" to uid,
                "senderName" to senderName,
                "memberUids" to members,
                "text" to sourceMessage.text.ifBlank { "Message" }.take(2000),
                "messageType" to sourceMessage.messageType,
                "starredByUids" to emptyList<String>(),
                "readByUids" to listOf(uid),
                "edited" to false,
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (sourceMessage.mediaBase64.isNotBlank()) payload["mediaBase64"] = sourceMessage.mediaBase64.take(650_000)
            if (sourceMessage.thumbBase64.isNotBlank()) payload["thumbBase64"] = sourceMessage.thumbBase64.take(140_000)
            if (sourceMessage.mediaMimeType.isNotBlank()) payload["mediaMimeType"] = sourceMessage.mediaMimeType.take(64)
            if (sourceMessage.mediaDurationMs > 0L) payload["mediaDurationMs"] = sourceMessage.mediaDurationMs.toInt()
            if (sourceMessage.pollOptions.isNotEmpty()) {
                payload["pollOptions"] = sourceMessage.pollOptions.take(6)
                payload["pollVotes"] = emptyMap<String, Int>()
            }
            msgRef.set(payload).await()
            chatRef.update(
                mapOf(
                    "lastMessageText" to com.example.ai.TextTranslationPair.readableText(sourceMessage.text).take(500),
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderName" to senderName,
                    "lastMessageType" to sourceMessage.messageType,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun fetchStarredMessages(chatIds: List<String>): Result<List<ChatMessage>> {
        return try {
            val uid = requireUserId()
            val results = mutableListOf<ChatMessage>()
            for (chatId in chatIds.take(12)) {
                val snap = db.collection("chats").document(chatId).collection("messages")
                    .whereArrayContains("memberUids", uid)
                    .get().await()
                val msgs = snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { uid in it.starredByUids && !it.deleted }
                results.addAll(msgs)
            }
            results.sortByDescending { it.createdAt ?: Timestamp(0, 0) }
            Result.success(results)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addContactByHandle(rawHandle: String): Result<Contact> {
        val normalized = normalizeHandle(rawHandle)
        if (normalized.length < 3 || normalized.length > 40) {
            return Result.failure(IllegalArgumentException("Enter a valid handle (at least 3 characters)"))
        }
        return try {
            val uid = requireUserId()
            val target = findUserByHandle(normalized).getOrThrow()
                ?: return Result.failure(NoSuchElementException("No user found with this handle"))
            if (target.userId == uid) {
                return Result.failure(IllegalArgumentException("You cannot add your own handle to contacts"))
            }
            val contactRef = db.collection("users").document(uid).collection("contacts").document(target.userId)
            val payload = mapOf(
                "ownerId" to uid,
                "contactUid" to target.userId,
                "contactHandle" to target.handle.take(40),
                "displayName" to target.displayName.ifBlank { target.handle }.take(60),
                "about" to target.about.take(140),
                "avatarColorHex" to target.avatarColorHex.ifBlank { "#128C7E" }.take(16),
                "favorite" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            contactRef.set(payload).await()
            Result.success(
                Contact(
                    id = target.userId,
                    ownerId = uid,
                    contactUid = target.userId,
                    contactHandle = target.handle,
                    displayName = target.displayName,
                    about = target.about,
                    avatarColorHex = target.avatarColorHex,
                    favorite = false
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/${auth.currentUser?.uid}/contacts")
            Result.failure(e)
        }
    }

    suspend fun toggleFavoriteContact(contact: Contact): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val ref = db.collection("users").document(uid).collection("contacts").document(contact.id)
        return try {
            ref.update(
                mapOf(
                    "favorite" to !contact.favorite,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun deleteContact(contactId: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val ref = db.collection("users").document(uid).collection("contacts").document(contactId)
        return try {
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun startCall(
        chat: Chat,
        myProfile: UserProfile,
        callKind: CallKind
    ): Result<String> {
        val callRef = db.collection("calls").document()
        return try {
            val uid = requireUserId()
            if (isDirectPeerBlockedByMe(uid, chat)) {
                return Result.failure(IllegalStateException("You blocked this user. Unblock them to place a call."))
            }
            val callerName = myProfile.displayName.ifBlank { "Me" }.take(60)
            val callerColor = myProfile.avatarColorHex.ifBlank { "#00A884" }.take(16)

            val (calleeId, calleeName, calleeColor) = when (chat.kind()) {
                ChatKind.DIRECT -> {
                    if (chat.peerAId == uid && chat.peerBId.isNotBlank()) {
                        Triple(
                            chat.peerBId,
                            chat.peerBName.ifBlank { "Friend" }.take(60),
                            chat.peerBColor.ifBlank { "#128C7E" }.take(16)
                        )
                    } else if (chat.peerBId == uid && chat.peerAId.isNotBlank()) {
                        Triple(
                            chat.peerAId,
                            chat.peerAName.ifBlank { "Friend" }.take(60),
                            chat.peerAColor.ifBlank { "#00A884" }.take(16)
                        )
                    } else {
                        val peer = chat.memberUids.firstOrNull { it != uid } ?: uid
                        Triple(peer, chat.title.ifBlank { "Friend" }.take(60), "#128C7E")
                    }
                }
                ChatKind.GROUP -> {
                    val peer = chat.memberUids.firstOrNull { it != uid } ?: uid
                    Triple(peer, chat.title.ifBlank { "Group Call" }.take(60), "#128C7E")
                }
                ChatKind.SELF -> Triple(uid, callerName, callerColor)
            }

            val members = (chat.memberUids + uid).filter { it.isNotBlank() }.distinct().take(20)
            val isVideo = callKind == CallKind.VIDEO
            val payload = mapOf(
                "chatId" to chat.id,
                "callerId" to uid,
                "callerName" to callerName,
                "callerColorHex" to callerColor,
                "calleeId" to calleeId,
                "calleeName" to calleeName,
                "calleeColorHex" to calleeColor,
                "memberUids" to members,
                "callType" to callKind.raw,
                "status" to CallStatus.RINGING.raw,
                "callerMuted" to false,
                "calleeMuted" to false,
                "callerVideoOn" to isVideo,
                "calleeVideoOn" to isVideo,
                "durationSeconds" to 0,
                "mediaMode" to "webrtc",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            callRef.set(payload).await()
            Result.success(callRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, callRef.path)
            Result.failure(e)
        }
    }

    suspend fun startCallByChatId(
        chatId: String,
        myProfile: UserProfile,
        callKind: CallKind
    ): Result<String> {
        val chatRef = db.collection("chats").document(chatId)
        return try {
            requireUserId()
            val snap = chatRef.get().await()
            val chat = snap.toObject(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(NoSuchElementException("Chat not found"))
            startCall(chat, myProfile, callKind)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, chatRef.path)
            Result.failure(e)
        }
    }

    /**
     * Starts an isolated Secret Chat Audio/Video call.
     * Uses `chatId = "secret_<id>"` and privacy-masked metadata so it NEVER leaks into
     * regular chat messages or normal call history.
     */
    suspend fun startSecretCall(
        secretChatId: String,
        memberUids: List<String>,
        callKind: CallKind
    ): Result<String> {
        val callRef = db.collection("calls").document()
        return try {
            val uid = requireUserId()
            val sanitizedMembers = (memberUids + uid).filter { it.isNotBlank() }.distinct().take(20)
            val peerUid = sanitizedMembers.firstOrNull { it != uid } ?: uid
            val secretChatKey = (SECRET_CALL_CHAT_PREFIX + secretChatId)
                .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                .take(120)
            val isVideo = callKind == CallKind.VIDEO
            val payload = mapOf(
                "chatId" to secretChatKey,
                "callerId" to uid,
                "callerName" to "Private Contact",
                "callerColorHex" to "#0F766E",
                "calleeId" to peerUid,
                "calleeName" to "Private Contact",
                "calleeColorHex" to "#0F766E",
                "memberUids" to sanitizedMembers,
                "callType" to callKind.raw,
                "status" to CallStatus.RINGING.raw,
                "callerMuted" to false,
                "calleeMuted" to false,
                "callerVideoOn" to isVideo,
                "calleeVideoOn" to isVideo,
                "durationSeconds" to 0,
                "mediaMode" to "webrtc",
                "privacyProtectionByUid" to mapOf(uid to true),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            callRef.set(payload).await()
            Result.success(callRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, callRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateCallState(
        callId: String,
        status: String? = null,
        callerMuted: Boolean? = null,
        calleeMuted: Boolean? = null,
        callerVideoOn: Boolean? = null,
        calleeVideoOn: Boolean? = null,
        durationSeconds: Int? = null,
        removeInvitedUid: String? = null
    ): Result<Unit> {
        val callRef = db.collection("calls").document(callId)
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (status != null) updates["status"] = status
            if (callerMuted != null) updates["callerMuted"] = callerMuted
            if (calleeMuted != null) updates["calleeMuted"] = calleeMuted
            if (callerVideoOn != null) updates["callerVideoOn"] = callerVideoOn
            if (calleeVideoOn != null) updates["calleeVideoOn"] = calleeVideoOn
            if (durationSeconds != null) updates["durationSeconds"] = durationSeconds.coerceIn(0, 86400)
            if (!removeInvitedUid.isNullOrBlank()) updates["invitedUids"] = FieldValue.arrayRemove(removeInvitedUid)

            callRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, callRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateCallPrivacyProtection(
        callId: String,
        uid: String,
        enabled: Boolean
    ): Result<Unit> {
        val callRef = db.collection("calls").document(callId)
        return try {
            requireUserId()
            db.runTransaction { tx ->
                val snap = tx.get(callRef)
                val existing = (snap.get("privacyProtectionByUid") as? Map<*, *>)
                    ?.entries
                    ?.mapNotNull { (k, v) -> if (k is String && v is Boolean) k to v else null }
                    ?.toMap()
                    ?.toMutableMap() ?: mutableMapOf()
                existing[uid] = enabled
                tx.update(
                    callRef,
                    mapOf(
                        "privacyProtectionByUid" to existing,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, callRef.path)
            Result.failure(e)
        }
    }

    suspend fun reportCallScreenshotAttempt(
        callId: String,
        uid: String,
        userName: String
    ): Result<Unit> {
        val callRef = db.collection("calls").document(callId)
        return try {
            requireUserId()
            callRef.update(
                mapOf(
                    "lastScreenshotAlertByUid" to uid.take(128),
                    "lastScreenshotAlertByName" to userName.ifBlank { "Participant" }.take(60),
                    "lastScreenshotAlertAtMs" to System.currentTimeMillis(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, callRef.path)
            Result.failure(e)
        }
    }

    suspend fun addParticipantToCall(
        callId: String,
        targetUid: String,
        targetName: String
    ): Result<Unit> {
        val callRef = db.collection("calls").document(callId)
        return try {
            requireUserId()
            if (targetUid.isBlank()) return Result.failure(IllegalArgumentException("Invalid participant"))
            val safeName = targetName.ifBlank { "Member" }.take(60)
            db.runTransaction { tx ->
                val snap = tx.get(callRef)
                val currentMembers = (snap.get("memberUids") as? List<*>)
                    ?.filterIsInstance<String>()
                    ?.toMutableList() ?: mutableListOf()
                if (targetUid in currentMembers) return@runTransaction
                if (currentMembers.size >= 20) {
                    throw IllegalStateException("Call participant limit reached (20)")
                }
                currentMembers.add(targetUid)
                val currentInvited = (snap.get("invitedUids") as? List<*>)
                    ?.filterIsInstance<String>()
                    ?.toMutableList() ?: mutableListOf()
                if (targetUid !in currentInvited) currentInvited.add(targetUid)
                val currentNames = (snap.get("participantNames") as? Map<*, *>)
                    ?.entries
                    ?.mapNotNull { (k, v) -> if (k is String && v is String) k to v else null }
                    ?.toMap()
                    ?.toMutableMap() ?: mutableMapOf()
                currentNames[targetUid] = safeName
                tx.update(
                    callRef,
                    mapOf(
                        "memberUids" to currentMembers.distinct().take(20),
                        "invitedUids" to currentInvited.distinct().take(20),
                        "participantNames" to currentNames,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, callRef.path)
            Result.failure(e)
        }
    }

    suspend fun logCallMessage(
        call: CallSession,
        senderProfile: UserProfile,
        durationSeconds: Int,
        finalStatus: String
    ): Result<Unit> {
        // Privacy rule: Secret Chat calls MUST NEVER be logged in normal chat history.
        if (call.chatId.startsWith(SECRET_CALL_CHAT_PREFIX)) {
            return Result.success(Unit)
        }
        val chatRef = db.collection("chats").document(call.chatId)
        val msgRef = chatRef.collection("messages").document("call_${call.id}")
        return try {
            val uid = requireUserId()
            val existing = msgRef.get().await()
            if (existing.exists()) return Result.success(Unit)

            val isVideo = call.kind() == CallKind.VIDEO
            val icon = if (isVideo) "📹" else "📞"
            val label = if (isVideo) "Video Call" else "Audio Call"
            val statusSummary = when (finalStatus) {
                CallStatus.DECLINED.raw -> "$icon $label • Declined"
                CallStatus.MISSED.raw -> "$icon $label • Missed"
                else -> if (durationSeconds > 0) {
                    val m = durationSeconds / 60
                    val s = durationSeconds % 60
                    "$icon $label • %d:%02d".format(m, s)
                } else {
                    "$icon $label • Cancelled"
                }
            }

            val senderName = senderProfile.displayName.ifBlank { "Me" }.take(60)
            val msgPayload = mapOf(
                "chatId" to call.chatId,
                "senderId" to uid,
                "senderName" to senderName,
                "memberUids" to call.memberUids.take(20),
                "text" to statusSummary.take(2000),
                "messageType" to "call",
                "mediaDurationMs" to (durationSeconds * 1000).coerceIn(0, 36_000_000),
                "starredByUids" to emptyList<String>(),
                "readByUids" to listOf(uid),
                "edited" to false,
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            msgRef.set(msgPayload).await()

            chatRef.update(
                mapOf(
                    "lastMessageText" to statusSummary.take(500),
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderName" to senderName,
                    "lastMessageType" to "call",
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateCallSignaling(
        callId: String,
        offerSdp: String? = null,
        answerSdp: String? = null,
        mediaMode: String? = null
    ): Result<Unit> {
        val callRef = db.collection("calls").document(callId)
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (offerSdp != null) updates["offerSdp"] = offerSdp.take(20_000)
            if (answerSdp != null) updates["answerSdp"] = answerSdp.take(20_000)
            if (mediaMode != null) updates["mediaMode"] = mediaMode
            callRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, callRef.path)
            Result.failure(e)
        }
    }

    suspend fun addIceCandidate(
        callId: String,
        memberUids: List<String>,
        role: String,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidate: String
    ): Result<Unit> {
        val candRef = db.collection("calls").document(callId).collection("candidates").document()
        return try {
            val uid = requireUserId()
            val payload = mapOf(
                "senderId" to uid,
                "memberUids" to memberUids.distinct().take(20),
                "role" to role,
                "sdpMid" to sdpMid.take(128),
                "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 32),
                "candidate" to candidate.take(2000),
                "createdAt" to FieldValue.serverTimestamp()
            )
            candRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeIceCandidates(callId: String, userId: String): Flow<List<CallIceCandidate>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Cross-user ICE observation is not allowed." }
        emitAll(
            db.collection("calls").document(callId).collection("candidates")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CallIceCandidate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, OperationType.LIST, "calls/$callId/candidates")
        )
    }

    suspend fun sendVideoFrame(
        callId: String,
        role: String,
        memberUids: List<String>,
        frameBase64: String,
        seq: Long
    ): Result<Unit> {
        if (frameBase64.isEmpty() || frameBase64.length > 60_000) return Result.success(Unit)
        val frameRef = db.collection("calls").document(callId).collection("frames").document(role)
        return try {
            val uid = requireUserId()
            val payload = mapOf(
                "senderId" to uid,
                "memberUids" to memberUids.distinct().take(20),
                "role" to role,
                "frameBase64" to frameBase64,
                "seq" to seq,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            frameRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeVideoFrame(callId: String, peerRole: String, userId: String): Flow<CallVideoFrame?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Cross-user frame observation is not allowed." }
        emitAll(
            db.collection("calls").document(callId).collection("frames").document(peerRole)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(CallVideoFrame::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, OperationType.GET, "calls/$callId/frames/$peerRole")
        )
    }

    suspend fun sendAudioChunk(
        callId: String,
        role: String,
        memberUids: List<String>,
        slot: Int,
        audioBase64: String,
        sampleRate: Int,
        seq: Long
    ): Result<Unit> {
        if (audioBase64.isEmpty() || audioBase64.length > 16_000) return Result.success(Unit)
        val chunkId = "${role}_$slot"
        val chunkRef = db.collection("calls").document(callId).collection("audioChunks").document(chunkId)
        return try {
            val uid = requireUserId()
            val payload = mapOf(
                "senderId" to uid,
                "memberUids" to memberUids.distinct().take(20),
                "role" to role,
                "audioBase64" to audioBase64,
                "sampleRate" to sampleRate.coerceIn(8000, 16000),
                "seq" to seq,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            chunkRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeAudioChunks(callId: String, userId: String): Flow<List<CallAudioChunk>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Cross-user audio observation is not allowed." }
        emitAll(
            db.collection("calls").document(callId).collection("audioChunks")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CallAudioChunk::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, OperationType.LIST, "calls/$callId/audioChunks")
        )
    }

    suspend fun sendCallTranslation(
        callId: String,
        senderName: String,
        memberUids: List<String>,
        sourceLang: String,
        targetLang: String,
        originalText: String,
        translatedText: String
    ): Result<Unit> {
        val trRef = db.collection("calls").document(callId).collection("translations").document()
        return try {
            val uid = requireUserId()
            val payload = mapOf(
                "senderId" to uid,
                "senderName" to senderName.ifBlank { "PipChat" }.take(60),
                "memberUids" to memberUids.distinct().take(20),
                "sourceLang" to sourceLang.take(12),
                "targetLang" to targetLang.take(12),
                "originalText" to originalText.trim().take(1000),
                "translatedText" to translatedText.trim().take(1000),
                "createdAt" to FieldValue.serverTimestamp()
            )
            trRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, trRef.path)
            Result.failure(e)
        }
    }

    fun observeCallTranslations(callId: String, userId: String): Flow<List<CallTranslation>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Cross-user translation observation is not allowed." }
        emitAll(
            db.collection("calls").document(callId).collection("translations")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CallTranslation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                }
                .logFirestoreErrors(uid, OperationType.LIST, "calls/$callId/translations")
        )
    }

    private suspend fun isDirectPeerBlockedByMe(uid: String, chat: Chat): Boolean {
        val peerUid = chat.peerUidFor(uid) ?: return false
        if (peerUid.isBlank() || peerUid == uid) return false
        return runCatching {
            val snap = db.collection("users").document(uid)
                .collection("blocked").document(peerUid)
                .get()
                .await()
            snap.exists() && snap.getBoolean("restricted") != true
        }.getOrDefault(false)
    }

    suspend fun refreshHomeDataFromServer(userId: String): Result<Unit> = runCatching {
        val uid = requireUserId()
        check(uid == userId) { "Cross-user refresh denied." }
        val server = com.google.firebase.firestore.Source.SERVER
        runCatching { db.collection("users").document(uid).get(server).await() }
        runCatching {
            db.collection("chats").whereArrayContains("memberUids", uid).get(server).await()
        }
        runCatching {
            db.collection("users").document(uid).collection("contacts").get(server).await()
        }
        runCatching {
            db.collection("calls").whereArrayContains("memberUids", uid).get(server).await()
        }
        Unit
    }

    private fun normalizeHandle(raw: String): String =
        raw.trim().lowercase().removePrefix("@").replace(Regex("[^a-z0-9_]"), "").take(40)

    companion object {
        const val SECRET_CALL_CHAT_PREFIX = "secret_"
    }
}
