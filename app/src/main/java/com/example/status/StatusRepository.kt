package com.example.status

import android.content.Context
import android.util.Base64
import android.util.Log
import com.example.data.BartaRepository
import com.example.media.MediaDownloadHelper
import com.example.media.UploadResumeStore
import com.example.model.Chat
import com.example.model.ChatMessage
import com.example.model.Contact
import com.example.model.UserHandle
import com.example.model.UserProfile
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

private const val TAG = "StatusRepository"
private const val STATUS_CHUNK_BYTES = 420 * 1024
private const val MAX_STATUS_CHUNKS = 60

/**
 * Real-time Firestore repository for the full PipVoice My Status system.
 * Uses chunked Firestore subcollections for large media (Photo/Video/Voice/Music/GIF),
 * SHA-256 deduplication, UploadResumeStore tracking, reactions, viewer receipts,
 * highlights, archive, and privacy-enforced deletions.
 */
class StatusRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    private fun requireUid(): String =
        checkNotNull(auth.currentUser?.uid) { "Please sign in first." }

    fun observeStatuses(userId: String): Flow<List<StatusItem>> = callbackFlow {
        val reg = db.collection("statuses")
            .whereArrayContains("viewerUids", userId)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "observeStatuses error", err)
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.toObjects(StatusItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .orEmpty()
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeViewers(statusId: String): Flow<List<StatusViewerRecord>> = callbackFlow {
        val reg = db.collection("statuses").document(statusId)
            .collection("views")
            .orderBy("viewedAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "observeViewers error", err)
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.toObjects(StatusViewerRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeReactions(statusId: String): Flow<List<StatusReactionRecord>> = callbackFlow {
        val reg = db.collection("statuses").document(statusId)
            .collection("reactions")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "observeReactions error", err)
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.toObjects(StatusReactionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun computeViewerUids(
        authorId: String,
        contacts: List<Contact>,
        privacy: StatusPrivacy,
        selectedUids: Set<String>
    ): List<String> {
        val contactIds = contacts.map { it.contactUid }.filter { it.isNotBlank() }
        val base = when (privacy) {
            StatusPrivacy.PUBLIC -> (contactIds + selectedUids).distinct()
            StatusPrivacy.MY_CONTACTS -> contactIds
            StatusPrivacy.EXCEPT -> contactIds.filterNot { it in selectedUids }
            StatusPrivacy.ONLY_SHARE_WITH -> selectedUids.toList()
        }
        return (listOf(authorId) + base).distinct().take(20)
    }

    suspend fun postTextStatus(
        profile: UserProfile,
        contacts: List<Contact>,
        text: String,
        gradient: StatusGradientPreset,
        fontStyle: StatusFontStyle,
        fontSizeSp: Int,
        textAlign: StatusTextAlign,
        textAnim: StatusTextAnim,
        textBgStyle: StatusTextBgStyle,
        privacy: StatusPrivacy,
        selectedUids: Set<String>,
        expiration: StatusExpiration,
        mentionedUids: List<String>,
        mentionedNames: List<String>,
        allowDownload: Boolean
    ): Result<String> {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return Result.failure(IllegalArgumentException("Write something for your status"))
        val uid = requireUid()
        val statusRef = db.collection("statuses").document()
        val viewerUids = computeViewerUids(uid, contacts, privacy, selectedUids)
        val expiresAtMs = System.currentTimeMillis() + expiration.durationMs
        val payload = hashMapOf<String, Any>(
            "authorId" to uid,
            "authorName" to profile.displayName.ifBlank { "PipVoice User" }.take(60),
            "authorAvatarColor" to profile.avatarColorHex.ifBlank { "#745AF6" }.take(16),
            "authorPhotoBase64" to profile.photoBase64.take(120000),
            "mediaType" to StatusMediaType.TEXT.raw,
            "text" to cleaned.take(300),
            "caption" to cleaned.take(300),
            "backgroundHex" to gradient.startHex,
            "gradientId" to gradient.id,
            "fontStyle" to fontStyle.raw,
            "fontSizeSp" to fontSizeSp.coerceIn(14, 48),
            "textAlign" to textAlign.raw,
            "textAnim" to textAnim.raw,
            "textBgStyle" to textBgStyle.raw,
            "privacy" to privacy.raw,
            "allowedUids" to if (privacy == StatusPrivacy.ONLY_SHARE_WITH) selectedUids.toList().take(20) else emptyList<String>(),
            "excludedUids" to if (privacy == StatusPrivacy.EXCEPT) selectedUids.toList().take(20) else emptyList<String>(),
            "viewerUids" to viewerUids,
            "viewedByUids" to listOf(uid),
            "mentionedUids" to mentionedUids.distinct().take(10),
            "mentionedNames" to mentionedNames.distinct().take(10),
            "allowDownload" to allowDownload,
            "isArchived" to false,
            "isHighlighted" to false,
            "expiresAtMs" to expiresAtMs,
            "uploadComplete" to true,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        return try {
            statusRef.set(payload).await()
            Result.success(statusRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "postTextStatus failed", e)
            Result.failure(e)
        }
    }

    suspend fun postMediaStatus(
        context: Context,
        profile: UserProfile,
        contacts: List<Contact>,
        mediaType: StatusMediaType,
        mediaBytes: ByteArray?,
        thumbBase64: String,
        extraPhotosJson: String,
        mimeType: String,
        fileName: String,
        durationMs: Long,
        width: Int,
        height: Int,
        caption: String,
        musicTitle: String,
        privacy: StatusPrivacy,
        selectedUids: Set<String>,
        expiration: StatusExpiration,
        mentionedUids: List<String>,
        mentionedNames: List<String>,
        allowDownload: Boolean,
        isOriginalQuality: Boolean,
        onProgress: (StatusUploadProgress) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        val uid = requireUid()
        val statusRef = db.collection("statuses").document()
        val viewerUids = computeViewerUids(uid, contacts, privacy, selectedUids)
        val expiresAtMs = System.currentTimeMillis() + expiration.durationMs
        val rawBytes = mediaBytes ?: ByteArray(0)
        val maxBytes = STATUS_CHUNK_BYTES * MAX_STATUS_CHUNKS
        if (rawBytes.size > maxBytes) {
            return@withContext Result.failure(
                IllegalArgumentException("File exceeds ${maxBytes / (1024 * 1024)} MB status limit")
            )
        }

        val sha256 = sha256Hex(rawBytes)
        val inlineBase64: String
        val chunkCount: Int
        if (rawBytes.isNotEmpty() && rawBytes.size <= 380 * 1024) {
            inlineBase64 = Base64.encodeToString(rawBytes, Base64.NO_WRAP)
            chunkCount = 0
        } else if (rawBytes.isNotEmpty()) {
            inlineBase64 = ""
            chunkCount = (rawBytes.size + STATUS_CHUNK_BYTES - 1) / STATUS_CHUNK_BYTES
        } else {
            inlineBase64 = ""
            chunkCount = 0
        }

        val summaryText = caption.trim().ifBlank {
            when (mediaType) {
                StatusMediaType.PHOTO -> "Photo status"
                StatusMediaType.MULTI_PHOTO -> "Photo collection"
                StatusMediaType.VIDEO -> "Video status"
                StatusMediaType.VOICE -> "Voice status"
                StatusMediaType.MUSIC -> musicTitle.ifBlank { "Music status" }
                StatusMediaType.GIF -> "GIF status"
                StatusMediaType.TEXT -> "Status"
            }
        }.take(300)

        val payload = hashMapOf<String, Any>(
            "authorId" to uid,
            "authorName" to profile.displayName.ifBlank { "PipVoice User" }.take(60),
            "authorAvatarColor" to profile.avatarColorHex.ifBlank { "#745AF6" }.take(16),
            "authorPhotoBase64" to profile.photoBase64.take(120000),
            "mediaType" to mediaType.raw,
            "text" to summaryText,
            "caption" to caption.trim().take(300),
            "backgroundHex" to "#745AF6",
            "gradientId" to "violet_aqua",
            "mediaBase64" to inlineBase64,
            "thumbBase64" to thumbBase64.take(140000),
            "extraPhotosJson" to extraPhotosJson.take(400000),
            "mediaMimeType" to mimeType.take(128),
            "fileName" to fileName.take(200),
            "fileSizeBytes" to rawBytes.size.toLong(),
            "mediaDurationMs" to durationMs.coerceAtLeast(0L),
            "mediaWidth" to width.coerceAtLeast(0),
            "mediaHeight" to height.coerceAtLeast(0),
            "mediaChecksumSha256" to sha256,
            "chunkCount" to chunkCount,
            "isOriginalQuality" to isOriginalQuality,
            "uploadComplete" to (chunkCount == 0),
            "musicTitle" to musicTitle.take(120),
            "privacy" to privacy.raw,
            "allowedUids" to if (privacy == StatusPrivacy.ONLY_SHARE_WITH) selectedUids.toList().take(20) else emptyList<String>(),
            "excludedUids" to if (privacy == StatusPrivacy.EXCEPT) selectedUids.toList().take(20) else emptyList<String>(),
            "viewerUids" to viewerUids,
            "viewedByUids" to listOf(uid),
            "mentionedUids" to mentionedUids.distinct().take(10),
            "mentionedNames" to mentionedNames.distinct().take(10),
            "allowDownload" to allowDownload,
            "isArchived" to false,
            "isHighlighted" to false,
            "expiresAtMs" to expiresAtMs,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        try {
            onProgress(StatusUploadProgress(statusRef.id, "Preparing status...", 0.08f))
            statusRef.set(payload).await()

            if (chunkCount > 0) {
                val resumeKey = "status_${statusRef.id}_$sha256"
                val completed = mutableSetOf<Int>()
                for (i in 0 until chunkCount) {
                    val start = i * STATUS_CHUNK_BYTES
                    val end = minOf(start + STATUS_CHUNK_BYTES, rawBytes.size)
                    val slice = rawBytes.copyOfRange(start, end)
                    val b64 = Base64.encodeToString(slice, Base64.NO_WRAP)
                    statusRef.collection("mediaChunks").document("chunk_$i")
                        .set(
                            mapOf(
                                "senderId" to uid,
                                "viewerUids" to viewerUids,
                                "chunkIndex" to i,
                                "dataBase64" to b64,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    completed.add(i)
                    UploadResumeStore.saveResume(context, resumeKey, statusRef.id, completed)
                    val frac = 0.12f + 0.84f * ((i + 1).toFloat() / chunkCount)
                    onProgress(StatusUploadProgress(statusRef.id, "Uploading ${i + 1}/$chunkCount...", frac))
                }
                statusRef.update(
                    mapOf(
                        "uploadComplete" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                UploadResumeStore.clearResume(context, resumeKey)
            }
            onProgress(StatusUploadProgress(statusRef.id, "Status posted!", 1f))
            Result.success(statusRef.id)
        } catch (e: CancellationException) {
            runCatching { statusRef.delete().await() }
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "postMediaStatus failed", e)
            onProgress(StatusUploadProgress(statusRef.id, "Upload failed", 0f, failed = true, errorMessage = e.localizedMessage))
            Result.failure(e)
        }
    }

    suspend fun recordView(
        status: StatusItem,
        viewerProfile: UserProfile,
        sendReadReceipt: Boolean
    ): Result<Unit> {
        val uid = requireUid()
        if (uid == status.authorId) return Result.success(Unit)
        return try {
            if (sendReadReceipt) {
                if (uid !in status.viewedByUids) {
                    val nextViewed = (status.viewedByUids + uid).distinct().take(20)
                    db.collection("statuses").document(status.id).update(
                        mapOf(
                            "viewedByUids" to nextViewed,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                db.collection("statuses").document(status.id)
                    .collection("views").document(uid)
                    .set(
                        mapOf(
                            "viewerUid" to uid,
                            "viewerName" to viewerProfile.displayName.ifBlank { "PipVoice User" }.take(60),
                            "viewerPhotoBase64" to viewerProfile.photoBase64.take(120000),
                            "viewerColorHex" to viewerProfile.avatarColorHex.ifBlank { "#745AF6" }.take(16),
                            "viewCount" to 1,
                            "viewedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(TAG, "recordView failed", e)
            Result.failure(e)
        }
    }

    suspend fun setReaction(
        status: StatusItem,
        reactorProfile: UserProfile,
        emoji: String
    ): Result<Unit> {
        val uid = requireUid()
        return try {
            val ref = db.collection("statuses").document(status.id)
                .collection("reactions").document(uid)
            if (emoji.isBlank()) {
                ref.delete().await()
            } else {
                ref.set(
                    mapOf(
                        "reactorUid" to uid,
                        "reactorName" to reactorProfile.displayName.ifBlank { "PipVoice User" }.take(60),
                        "reactorPhotoBase64" to reactorProfile.photoBase64.take(120000),
                        "emoji" to emoji.take(16),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(TAG, "setReaction failed", e)
            Result.failure(e)
        }
    }

    suspend fun replyToStatus(
        bartaRepo: BartaRepository,
        senderProfile: UserProfile,
        status: StatusItem,
        replyText: String
    ): Result<Unit> {
        val cleaned = replyText.trim()
        if (cleaned.isEmpty()) return Result.failure(IllegalArgumentException("Write a reply"))
        val uid = requireUid()
        if (status.authorId == uid) return Result.failure(IllegalArgumentException("Cannot reply to your own status"))
        return try {
            val targetHandle = UserHandle(
                userId = status.authorId,
                displayName = status.authorName.ifBlank { "PipVoice User" },
                handle = "",
                avatarColorHex = status.authorAvatarColor.ifBlank { "#745AF6" }
            )
            val chatId = bartaRepo.startDirectChatWithUser(
                myProfile = senderProfile,
                target = targetHandle,
                selfTitle = "My Notes"
            ).getOrThrow()
            val chatDoc = db.collection("chats").document(chatId).get().await()
            val chat = chatDoc.toObject(Chat::class.java)
                ?: Chat(id = chatId, memberUids = listOf(uid, status.authorId).distinct())
            val replyRef = ChatMessage(
                id = "status_${status.id}",
                senderId = status.authorId,
                senderName = "${status.authorName}'s Status",
                text = status.effectiveCaption().take(120)
            )
            bartaRepo.sendMessage(
                chat = chat,
                senderProfile = senderProfile,
                rawText = cleaned,
                replyTo = replyRef
            )
        } catch (e: Exception) {
            Log.e(TAG, "replyToStatus failed", e)
            Result.failure(e)
        }
    }

    suspend fun setHighlighted(statusId: String, highlighted: Boolean): Result<Unit> = try {
        db.collection("statuses").document(statusId).update(
            mapOf(
                "isHighlighted" to highlighted,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun setArchived(statusId: String, archived: Boolean): Result<Unit> = try {
        db.collection("statuses").document(statusId).update(
            mapOf(
                "isArchived" to archived,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun reshareStatus(
        original: StatusItem,
        profile: UserProfile,
        contacts: List<Contact>,
        expiration: StatusExpiration = StatusExpiration.H24
    ): Result<String> {
        val uid = requireUid()
        val newRef = db.collection("statuses").document()
        val viewerUids = computeViewerUids(uid, contacts, original.privacyEnum(), original.allowedUids.toSet() + original.excludedUids.toSet())
        val payload = hashMapOf<String, Any>(
            "authorId" to uid,
            "authorName" to profile.displayName.ifBlank { "PipVoice User" }.take(60),
            "authorAvatarColor" to profile.avatarColorHex.ifBlank { "#745AF6" }.take(16),
            "authorPhotoBase64" to profile.photoBase64.take(120000),
            "mediaType" to original.mediaType,
            "text" to original.text.take(300),
            "caption" to original.caption.take(300),
            "backgroundHex" to original.backgroundHex,
            "gradientId" to original.gradientId,
            "fontStyle" to original.fontStyle,
            "fontSizeSp" to original.fontSizeSp,
            "textAlign" to original.textAlign,
            "textAnim" to original.textAnim,
            "textBgStyle" to original.textBgStyle,
            "mediaBase64" to original.mediaBase64,
            "thumbBase64" to original.thumbBase64,
            "extraPhotosJson" to original.extraPhotosJson,
            "mediaMimeType" to original.mediaMimeType,
            "fileName" to original.fileName,
            "fileSizeBytes" to original.fileSizeBytes,
            "mediaDurationMs" to original.mediaDurationMs,
            "musicTitle" to original.musicTitle,
            "privacy" to original.privacy,
            "viewerUids" to viewerUids,
            "viewedByUids" to listOf(uid),
            "allowDownload" to original.allowDownload,
            "isArchived" to false,
            "isHighlighted" to false,
            "expiresAtMs" to (System.currentTimeMillis() + expiration.durationMs),
            "chunkCount" to 0,
            "uploadComplete" to true,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        return try {
            newRef.set(payload).await()
            Result.success(newRef.id)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteStatus(statusId: String): Result<Unit> = try {
        val ref = db.collection("statuses").document(statusId)
        val chunks = runCatching { ref.collection("mediaChunks").get().await().documents }.getOrDefault(emptyList())
        chunks.forEach { runCatching { it.reference.delete().await() } }
        ref.delete().await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun batchDeleteStatuses(statusIds: Collection<String>): Result<Int> {
        var deleted = 0
        for (id in statusIds) {
            if (deleteStatus(id).isSuccess) deleted++
        }
        return Result.success(deleted)
    }

    suspend fun reportStatus(status: StatusItem, reason: String): Result<Unit> = try {
        val uid = requireUid()
        db.collection("reports").document().set(
            mapOf(
                "reporterId" to uid,
                "targetUid" to status.authorId,
                "reason" to "Status: $reason".take(120),
                "details" to "Status ID: ${status.id} | ${status.effectiveCaption().take(200)}",
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun loadMediaToCacheFile(
        context: Context,
        status: StatusItem
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val ext = when {
                status.mediaMimeType.contains("mp4") -> "mp4"
                status.mediaMimeType.contains("gif") -> "gif"
                status.mediaMimeType.contains("png") -> "png"
                status.mediaMimeType.contains("mpeg") -> "mp3"
                status.mediaMimeType.contains("wav") -> "wav"
                status.mediaMimeType.contains("audio") -> "m4a"
                else -> "jpg"
            }
            val dir = File(context.cacheDir, "status_media").apply { mkdirs() }
            val outFile = File(dir, "st_${status.id}.$ext")
            if (outFile.exists() && outFile.length() > 0L) {
                return@withContext Result.success(outFile)
            }
            if (status.mediaBase64.isNotBlank()) {
                val bytes = Base64.decode(status.mediaBase64, Base64.DEFAULT)
                outFile.writeBytes(bytes)
                return@withContext Result.success(outFile)
            }
            if (status.chunkCount > 0) {
                val snap = db.collection("statuses").document(status.id)
                    .collection("mediaChunks")
                    .orderBy("chunkIndex", Query.Direction.ASCENDING)
                    .get()
                    .await()
                FileOutputStream(outFile).use { fos ->
                    for (doc in snap.documents) {
                        val b64 = doc.getString("dataBase64").orEmpty()
                        if (b64.isNotBlank()) {
                            fos.write(Base64.decode(b64, Base64.DEFAULT))
                        }
                    }
                }
                if (outFile.length() > 0L) return@withContext Result.success(outFile)
            }
            Result.failure(IllegalStateException("Status media unavailable"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveStatusToGallery(
        context: Context,
        status: StatusItem
    ): Result<String> {
        if (!status.allowDownload) {
            return Result.failure(IllegalStateException("The author disabled downloads for this status."))
        }
        val file = loadMediaToCacheFile(context, status).getOrElse { return Result.failure(it) }
        val mime = status.mediaMimeType.ifBlank {
            when (status.typeEnum()) {
                StatusMediaType.VIDEO -> "video/mp4"
                StatusMediaType.GIF -> "image/gif"
                StatusMediaType.VOICE, StatusMediaType.MUSIC -> "audio/mp4"
                else -> "image/jpeg"
            }
        }
        val name = status.fileName.ifBlank { "PipVoice_Status_${System.currentTimeMillis()}" }
        return MediaDownloadHelper.saveFileToDevice(context, file, name, mime)
            .map { "Saved to device: $name" }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
