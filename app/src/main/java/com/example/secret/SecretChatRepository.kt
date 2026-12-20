package com.example.secret

import android.content.Context
import android.webkit.MimeTypeMap
import com.example.model.Chat
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

sealed interface SecretSetupResult {
    data class Created(val session: UnlockedSecretSession) : SecretSetupResult
    data class Joined(val session: UnlockedSecretSession) : SecretSetupResult
    data object AlreadyHasVault : SecretSetupResult
    data object AlreadyExistsNeedPeerCode : SecretSetupResult
    data class Blocked(val remainingMs: Long) : SecretSetupResult
    data class Error(val message: String) : SecretSetupResult
}

sealed interface SecretUnlockResult {
    data class Unlocked(val session: UnlockedSecretSession) : SecretUnlockResult
    data class WrongPassword(val attempts: Long, val blockedUntilMs: Long) : SecretUnlockResult
    data class Blocked(val remainingMs: Long) : SecretUnlockResult
    data object NotFound : SecretUnlockResult
    data class Error(val message: String) : SecretUnlockResult
}

sealed interface SecretPasswordChangeResult {
    data class Changed(val secretChatId: String) : SecretPasswordChangeResult
    data object NotOwner : SecretPasswordChangeResult
    data object NotFound : SecretPasswordChangeResult
    data object SamePassword : SecretPasswordChangeResult
    data class WrongPassword(val attempts: Long, val blockedUntilMs: Long) : SecretPasswordChangeResult
    data class Blocked(val remainingMs: Long) : SecretPasswordChangeResult
    data class Error(val message: String) : SecretPasswordChangeResult
}

sealed interface SecretDeleteVerifyResult {
    data class Verified(val secretChatId: String, val peerTitle: String) : SecretDeleteVerifyResult
    data object NotOwner : SecretDeleteVerifyResult
    data object NotFound : SecretDeleteVerifyResult
    data class WrongPassword(val attempts: Long, val blockedUntilMs: Long) : SecretDeleteVerifyResult
    data class Blocked(val remainingMs: Long) : SecretDeleteVerifyResult
    data class Error(val message: String) : SecretDeleteVerifyResult
}

sealed interface SecretDeleteResult {
    data object Deleted : SecretDeleteResult
    data object NotOwner : SecretDeleteResult
    data object NotFound : SecretDeleteResult
    data class WrongPassword(val attempts: Long, val blockedUntilMs: Long) : SecretDeleteResult
    data class Blocked(val remainingMs: Long) : SecretDeleteResult
    data class Error(val message: String) : SecretDeleteResult
}

/**
 * Firestore-backed repository for Hidden E2EE Secret Chats.
 *
 * Zero-knowledge dual-password envelope design:
 * - Stored in top-level `/secretChats/secret_{parentChatId}` (completely excluded from `/chats` list).
 * - A random 256-bit CEK encrypts all text, images, videos, voice notes, and files.
 * - First creator sets a bootstrap envelope AND their own personal vault (`/vaults/{uid}`).
 * - Second participant unlocks with the initial PIN to unwrap the same CEK and automatically
 *   receives their own personal vault (`/vaults/{peerUid}`).
 * - Either participant can independently change or reset their password so both users can use
 *   either the same PIN or distinct PINs.
 */
class SecretChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    companion object {
        const val MAX_INLINE_MEDIA_BYTES = 380_000
        const val CHUNK_SIZE_BYTES = 340_000
        const val MAX_UPLOAD_BYTES = 4_500_000
        private const val MAX_FREE_ATTEMPTS = 4L

        fun secretChatIdFor(parentChatId: String): String {
            val clean = parentChatId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            return "secret_$clean".take(100)
        }

        private fun computeBlockDurationMs(attemptCount: Long): Long = when {
            attemptCount <= MAX_FREE_ATTEMPTS -> 0L
            attemptCount == 5L -> 30_000L
            attemptCount <= 7L -> 120_000L
            else -> 300_000L
        }
    }

    private fun requireUid(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in to access Secret Chat.")

    private fun secretDocRef(secretChatId: String) =
        db.collection("secretChats").document(secretChatId)

    private fun vaultDocRef(secretChatId: String, uid: String) =
        secretDocRef(secretChatId).collection("vaults").document(uid)

    private fun messagesCol(secretChatId: String) =
        secretDocRef(secretChatId).collection("messages")

    private fun chunksCol(secretChatId: String) =
        secretDocRef(secretChatId).collection("mediaChunks")

    suspend fun exists(secretChatId: String): Boolean {
        return try {
            val snap = secretDocRef(secretChatId).get().await()
            snap.exists()
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun setupPassword(
        context: Context,
        parentChat: Chat,
        peerTitle: String,
        pin: String
    ): SecretSetupResult {
        val uid = runCatching { requireUid() }.getOrElse {
            return SecretSetupResult.Error(it.localizedMessage ?: "Not signed in")
        }
        val secretChatId = secretChatIdFor(parentChat.id)
        val localRemaining = SecretLockoutTracker.getRemainingBlockMs(context, secretChatId, uid)
        if (localRemaining > 0L) {
            return SecretSetupResult.Blocked(localRemaining)
        }

        return try {
            val existingSnap = secretDocRef(secretChatId).get().await()
            if (!existingSnap.exists()) {
                val members = parentChat.memberUids.filter { it.isNotBlank() }.distinct().let {
                    if (uid in it) it else it + uid
                }
                val (cek, bootstrapPayload, vaultPayload) = withContext(Dispatchers.Default) {
                    val contentKey = SecretCrypto.generateContentKey()
                    val bootSalt = SecretCrypto.generateSalt()
                    val bootDerived = SecretCrypto.derivePasswordKey(pin, bootSalt)
                    val bootVerifier = SecretCrypto.computeVerifierHash(bootDerived)
                    val bootWrapped = SecretCrypto.wrapContentKey(contentKey, bootDerived)
                    SecretCrypto.wipeKey(bootDerived)

                    val userSalt = SecretCrypto.generateSalt()
                    val userDerived = SecretCrypto.derivePasswordKey(pin, userSalt)
                    val userVerifier = SecretCrypto.computeVerifierHash(userDerived)
                    val userWrapped = SecretCrypto.wrapContentKey(contentKey, userDerived)
                    SecretCrypto.wipeKey(userDerived)

                    val bootMap = hashMapOf<String, Any>(
                        "parentChatId" to parentChat.id,
                        "memberUids" to members,
                        "createdBy" to uid,
                        "keyVersion" to 1L,
                        "bootstrapSaltBase64" to SecretCrypto.toBase64(bootSalt),
                        "bootstrapVerifierHashBase64" to SecretCrypto.toBase64(bootVerifier),
                        "bootstrapWrappedKeyBase64" to bootWrapped,
                        "bootstrapIterations" to SecretCrypto.PBKDF2_ITERATIONS,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    val vaultMap = hashMapOf<String, Any>(
                        "ownerUid" to uid,
                        "saltBase64" to SecretCrypto.toBase64(userSalt),
                        "verifierHashBase64" to SecretCrypto.toBase64(userVerifier),
                        "wrappedKeyBase64" to userWrapped,
                        "iterations" to SecretCrypto.PBKDF2_ITERATIONS,
                        "sessionEpoch" to 1L,
                        "failedAttempts" to 0L,
                        "blockedUntilMs" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    Triple(contentKey, bootMap, vaultMap)
                }

                // Create secret chat doc first so vault security rule sees membership via get().
                secretDocRef(secretChatId).set(bootstrapPayload).await()
                vaultDocRef(secretChatId, uid).set(vaultPayload).await()
                SecretLockoutTracker.reset(context, secretChatId, uid)

                val session = UnlockedSecretSession(
                    secretChatId = secretChatId,
                    parentChatId = parentChat.id,
                    peerTitle = peerTitle,
                    sessionEpoch = 1L,
                    keyVersion = 1L,
                    keyBytes = cek
                )
                SecretSessionManager.putSession(session)
                SecretSetupResult.Created(session)
            } else {
                val doc = existingSnap.toObject(SecretChatDoc::class.java)
                    ?: return SecretSetupResult.Error("Invalid Secret Chat state")
                val myVaultSnap = vaultDocRef(secretChatId, uid).get().await()
                if (myVaultSnap.exists()) {
                    return SecretSetupResult.AlreadyHasVault
                }
                // Peer trying to join existing Secret Chat with bootstrap PIN
                val joinedKey = withContext(Dispatchers.Default) {
                    val bootDerived = SecretCrypto.verifyPassword(
                        password = pin,
                        saltBase64 = doc.bootstrapSaltBase64,
                        expectedVerifierHashBase64 = doc.bootstrapVerifierHashBase64,
                        iterations = doc.bootstrapIterations
                    ) ?: return@withContext null
                    val cek = SecretCrypto.unwrapContentKey(doc.bootstrapWrappedKeyBase64, bootDerived)
                    SecretCrypto.wipeKey(bootDerived)
                    cek
                }
                if (joinedKey == null) {
                    SecretLockoutTracker.recordFailure(context, secretChatId, uid)
                    return SecretSetupResult.AlreadyExistsNeedPeerCode
                }

                val newVaultMap = withContext(Dispatchers.Default) {
                    val userSalt = SecretCrypto.generateSalt()
                    val userDerived = SecretCrypto.derivePasswordKey(pin, userSalt)
                    val userVerifier = SecretCrypto.computeVerifierHash(userDerived)
                    val userWrapped = SecretCrypto.wrapContentKey(joinedKey, userDerived)
                    SecretCrypto.wipeKey(userDerived)
                    hashMapOf<String, Any>(
                        "ownerUid" to uid,
                        "saltBase64" to SecretCrypto.toBase64(userSalt),
                        "verifierHashBase64" to SecretCrypto.toBase64(userVerifier),
                        "wrappedKeyBase64" to userWrapped,
                        "iterations" to SecretCrypto.PBKDF2_ITERATIONS,
                        "sessionEpoch" to 1L,
                        "failedAttempts" to 0L,
                        "blockedUntilMs" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                }
                vaultDocRef(secretChatId, uid).set(newVaultMap).await()
                SecretLockoutTracker.reset(context, secretChatId, uid)

                val session = UnlockedSecretSession(
                    secretChatId = secretChatId,
                    parentChatId = parentChat.id,
                    peerTitle = peerTitle,
                    sessionEpoch = 1L,
                    keyVersion = doc.keyVersion,
                    keyBytes = joinedKey
                )
                SecretSessionManager.putSession(session)
                SecretSetupResult.Joined(session)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            SecretSetupResult.Error(t.localizedMessage ?: "Failed to configure Secret Chat")
        }
    }

    suspend fun unlock(
        context: Context,
        parentChatId: String,
        peerTitle: String,
        pin: String
    ): SecretUnlockResult {
        val uid = runCatching { requireUid() }.getOrElse {
            return SecretUnlockResult.Error(it.localizedMessage ?: "Not signed in")
        }
        val secretChatId = secretChatIdFor(parentChatId)
        val localRemaining = SecretLockoutTracker.getRemainingBlockMs(context, secretChatId, uid)
        if (localRemaining > 0L) {
            return SecretUnlockResult.Blocked(localRemaining)
        }

        return try {
            val docSnap = secretDocRef(secretChatId).get().await()
            if (!docSnap.exists()) return SecretUnlockResult.NotFound
            val doc = docSnap.toObject(SecretChatDoc::class.java)
                ?: return SecretUnlockResult.NotFound

            val vaultSnap = vaultDocRef(secretChatId, uid).get().await()
            if (vaultSnap.exists()) {
                val vault = vaultSnap.toObject(SecretVaultDoc::class.java)
                    ?: return SecretUnlockResult.Error("Corrupted vault")
                val serverRemaining = (vault.blockedUntilMs - System.currentTimeMillis()).coerceAtLeast(0L)
                if (serverRemaining > 0L) {
                    return SecretUnlockResult.Blocked(serverRemaining)
                }

                val cek = withContext(Dispatchers.Default) {
                    val derived = SecretCrypto.verifyPassword(
                        password = pin,
                        saltBase64 = vault.saltBase64,
                        expectedVerifierHashBase64 = vault.verifierHashBase64,
                        iterations = vault.iterations
                    ) ?: return@withContext null
                    val key = SecretCrypto.unwrapContentKey(vault.wrappedKeyBase64, derived)
                    SecretCrypto.wipeKey(derived)
                    key
                }

                if (cek == null) {
                    val nextAttempts = maxOf(
                        vault.failedAttempts + 1L,
                        SecretLockoutTracker.recordFailure(context, secretChatId, uid).first
                    )
                    val blockDuration = computeBlockDurationMs(nextAttempts)
                    val blockedUntil = if (blockDuration > 0L) System.currentTimeMillis() + blockDuration else 0L
                    runCatching {
                        vaultDocRef(secretChatId, uid).update(
                            mapOf(
                                "failedAttempts" to nextAttempts,
                                "blockedUntilMs" to blockedUntil,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                    return SecretUnlockResult.WrongPassword(nextAttempts, blockedUntil)
                }

                if (vault.failedAttempts > 0L || vault.blockedUntilMs > 0L) {
                    runCatching {
                        vaultDocRef(secretChatId, uid).update(
                            mapOf(
                                "failedAttempts" to 0L,
                                "blockedUntilMs" to 0L,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
                SecretLockoutTracker.reset(context, secretChatId, uid)

                val session = UnlockedSecretSession(
                    secretChatId = secretChatId,
                    parentChatId = parentChatId,
                    peerTitle = peerTitle,
                    sessionEpoch = vault.sessionEpoch,
                    keyVersion = doc.keyVersion,
                    keyBytes = cek
                )
                SecretSessionManager.putSession(session)
                SecretUnlockResult.Unlocked(session)
            } else {
                // First unlock by second user: verify against bootstrap envelope and provision own vault
                val cek = withContext(Dispatchers.Default) {
                    val derived = SecretCrypto.verifyPassword(
                        password = pin,
                        saltBase64 = doc.bootstrapSaltBase64,
                        expectedVerifierHashBase64 = doc.bootstrapVerifierHashBase64,
                        iterations = doc.bootstrapIterations
                    ) ?: return@withContext null
                    val key = SecretCrypto.unwrapContentKey(doc.bootstrapWrappedKeyBase64, derived)
                    SecretCrypto.wipeKey(derived)
                    key
                }

                if (cek == null) {
                    val (attempts, blockedUntil) = SecretLockoutTracker.recordFailure(context, secretChatId, uid)
                    return SecretUnlockResult.WrongPassword(attempts, blockedUntil)
                }

                val newVaultMap = withContext(Dispatchers.Default) {
                    val userSalt = SecretCrypto.generateSalt()
                    val userDerived = SecretCrypto.derivePasswordKey(pin, userSalt)
                    val userVerifier = SecretCrypto.computeVerifierHash(userDerived)
                    val userWrapped = SecretCrypto.wrapContentKey(cek, userDerived)
                    SecretCrypto.wipeKey(userDerived)
                    hashMapOf<String, Any>(
                        "ownerUid" to uid,
                        "saltBase64" to SecretCrypto.toBase64(userSalt),
                        "verifierHashBase64" to SecretCrypto.toBase64(userVerifier),
                        "wrappedKeyBase64" to userWrapped,
                        "iterations" to SecretCrypto.PBKDF2_ITERATIONS,
                        "sessionEpoch" to 1L,
                        "failedAttempts" to 0L,
                        "blockedUntilMs" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                }
                vaultDocRef(secretChatId, uid).set(newVaultMap).await()
                SecretLockoutTracker.reset(context, secretChatId, uid)

                val session = UnlockedSecretSession(
                    secretChatId = secretChatId,
                    parentChatId = parentChatId,
                    peerTitle = peerTitle,
                    sessionEpoch = 1L,
                    keyVersion = doc.keyVersion,
                    keyBytes = cek
                )
                SecretSessionManager.putSession(session)
                SecretUnlockResult.Unlocked(session)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            SecretUnlockResult.Error(t.localizedMessage ?: "Failed to verify password")
        }
    }

    fun observeSecretChat(secretChatId: String): Flow<SecretChatDoc?> =
        secretDocRef(secretChatId)
            .snapshots()
            .map { it.toObject(SecretChatDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { emit(null) }

    fun observeVault(secretChatId: String, uid: String): Flow<SecretVaultDoc?> =
        vaultDocRef(secretChatId, uid)
            .snapshots()
            .map { it.toObject(SecretVaultDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { emit(null) }

    fun observeMessages(secretChatId: String, uid: String): Flow<List<SecretMessageDoc>> =
        messagesCol(secretChatId)
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(SecretMessageDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
            }
            .catch { emit(emptyList()) }

    suspend fun sendEncryptedText(
        session: UnlockedSecretSession,
        senderName: String,
        memberUids: List<String>,
        text: String
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val key = session.copyKey() ?: error("Secret Chat is locked")
        val cipher = try {
            withContext(Dispatchers.Default) {
                val payload = SecretCrypto.encodeEncryptedPayload(text = text)
                SecretCrypto.encryptText(payload, key)
            }
        } finally {
            SecretCrypto.wipeKey(key)
        }
        val members = memberUids.filter { it.isNotBlank() }.distinct().let {
            if (uid in it) it else it + uid
        }
        val docMap = hashMapOf<String, Any>(
            "secretChatId" to session.secretChatId,
            "senderId" to uid,
            "senderName" to senderName.ifBlank { "Me" }.take(60),
            "memberUids" to members,
            "mediaType" to "text",
            "ciphertextBase64" to cipher,
            "keyVersion" to session.keyVersion,
            "readByUids" to listOf(uid),
            "deleted" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        messagesCol(session.secretChatId).document().set(docMap).await()
    }

    suspend fun sendEncryptedMedia(
        session: UnlockedSecretSession,
        senderName: String,
        memberUids: List<String>,
        mediaType: String,
        plainBytes: ByteArray,
        mimeType: String,
        fileName: String,
        caption: String = "",
        durationMs: Long = 0L,
        thumbPlainBytes: ByteArray? = null
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        if (plainBytes.size > MAX_UPLOAD_BYTES) {
            error("File is too large (max 4.5 MB)")
        }
        val key = session.copyKey() ?: error("Secret Chat is locked")
        val msgRef = messagesCol(session.secretChatId).document()
        val members = memberUids.filter { it.isNotBlank() }.distinct().let {
            if (uid in it) it else it + uid
        }

        try {
            val payloadCipher = withContext(Dispatchers.Default) {
                val payload = SecretCrypto.encodeEncryptedPayload(
                    text = caption,
                    fileName = fileName,
                    fileSizeBytes = plainBytes.size.toLong(),
                    mimeType = mimeType,
                    durationMs = durationMs
                )
                SecretCrypto.encryptText(payload, key)
            }
            val thumbCipher = thumbPlainBytes?.takeIf { it.isNotEmpty() && it.size <= 120_000 }?.let { thumb ->
                withContext(Dispatchers.Default) {
                    SecretCrypto.encryptToBase64(thumb, key)
                }
            }.orEmpty()

            if (plainBytes.size <= MAX_INLINE_MEDIA_BYTES) {
                val mediaCipher = withContext(Dispatchers.Default) {
                    SecretCrypto.encryptToBase64(plainBytes, key)
                }
                val docMap = hashMapOf<String, Any>(
                    "secretChatId" to session.secretChatId,
                    "senderId" to uid,
                    "senderName" to senderName.ifBlank { "Me" }.take(60),
                    "memberUids" to members,
                    "mediaType" to mediaType,
                    "ciphertextBase64" to payloadCipher,
                    "mediaCipherBase64" to mediaCipher,
                    "chunkCount" to 0,
                    "keyVersion" to session.keyVersion,
                    "readByUids" to listOf(uid),
                    "deleted" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (thumbCipher.isNotBlank()) docMap["thumbCipherBase64"] = thumbCipher
                msgRef.set(docMap).await()
            } else {
                var offset = 0
                var chunkIndex = 0
                while (offset < plainBytes.size) {
                    val end = (offset + CHUNK_SIZE_BYTES).coerceAtMost(plainBytes.size)
                    val slice = plainBytes.copyOfRange(offset, end)
                    val chunkCipher = withContext(Dispatchers.Default) {
                        SecretCrypto.encryptToBase64(slice, key)
                    }
                    val chunkDocId = "${msgRef.id}_$chunkIndex"
                    val chunkMap = hashMapOf<String, Any>(
                        "senderId" to uid,
                        "memberUids" to members,
                        "chunkIndex" to chunkIndex,
                        "cipherBase64" to chunkCipher,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                    chunksCol(session.secretChatId).document(chunkDocId).set(chunkMap).await()
                    offset = end
                    chunkIndex++
                }
                val docMap = hashMapOf<String, Any>(
                    "secretChatId" to session.secretChatId,
                    "senderId" to uid,
                    "senderName" to senderName.ifBlank { "Me" }.take(60),
                    "memberUids" to members,
                    "mediaType" to mediaType,
                    "ciphertextBase64" to payloadCipher,
                    "chunkCount" to chunkIndex,
                    "keyVersion" to session.keyVersion,
                    "readByUids" to listOf(uid),
                    "deleted" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (thumbCipher.isNotBlank()) docMap["thumbCipherBase64"] = thumbCipher
                msgRef.set(docMap).await()
            }
        } finally {
            SecretCrypto.wipeKey(key)
        }
    }

    suspend fun decryptMediaToTempFile(
        context: Context,
        session: UnlockedSecretSession,
        message: DecryptedSecretMessage
    ): File? = withContext(Dispatchers.IO) {
        val key = session.copyKey() ?: return@withContext null
        try {
            val dir = File(context.cacheDir, "secret_tmp").apply { mkdirs() }
            val ext = guessExtension(message.fileName, message.mimeType, message.mediaType)
            val safeId = message.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val outFile = File(dir, "s_${safeId}.$ext")
            if (outFile.exists() && outFile.length() > 0L) {
                return@withContext outFile
            }

            val plainBytes = if (message.chunkCount > 0) {
                val out = ByteArrayOutputStream()
                for (i in 0 until message.chunkCount) {
                    val snap = chunksCol(session.secretChatId).document("${message.id}_$i").get().await()
                    val chunkCipher = snap.getString("cipherBase64") ?: return@withContext null
                    val decryptedChunk = SecretCrypto.decryptFromBase64(chunkCipher, key) ?: return@withContext null
                    out.write(decryptedChunk)
                }
                out.toByteArray()
            } else {
                if (message.mediaCipherBase64.isBlank()) return@withContext null
                SecretCrypto.decryptFromBase64(message.mediaCipherBase64, key) ?: return@withContext null
            }

            FileOutputStream(outFile).use { it.write(plainBytes) }
            outFile
        } catch (_: Throwable) {
            null
        } finally {
            SecretCrypto.wipeKey(key)
        }
    }

    suspend fun markMessagesRead(secretChatId: String, messages: List<SecretMessageDoc>, uid: String) {
        val unread = messages.filter { it.senderId != uid && uid !in it.readByUids }
        for (msg in unread) {
            runCatching {
                messagesCol(secretChatId).document(msg.id).update(
                    mapOf(
                        "readByUids" to FieldValue.arrayUnion(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    suspend fun deleteMessage(secretChatId: String, message: DecryptedSecretMessage): Result<Unit> = runCatching {
        val uid = requireUid()
        if (message.senderId != uid) error("Only sender can delete")
        // Delete encrypted chunks first if any
        for (i in 0 until message.chunkCount) {
            runCatching { chunksCol(secretChatId).document("${message.id}_$i").delete().await() }
        }
        messagesCol(secretChatId).document(message.id).delete().await()
    }

    /**
     * Owner-only command: "(4826) Change (7391)".
     * Verifies old PIN against the Owner's vault, re-wraps the same CEK under the new PIN for BOTH
     * the bootstrap envelope and Owner's vault, increments keyVersion & sessionEpoch, and deletes the
     * peer's old vault so the old password stops working for BOTH users immediately while existing
     * encrypted messages remain readable with the new password.
     */
    suspend fun changePasswordForBothByCommand(
        context: Context,
        parentChatId: String,
        oldPin: String,
        newPin: String
    ): SecretPasswordChangeResult {
        val uid = runCatching { requireUid() }.getOrElse {
            return SecretPasswordChangeResult.Error(it.localizedMessage ?: "Not signed in")
        }
        val secretChatId = secretChatIdFor(parentChatId)
        val localRemaining = SecretLockoutTracker.getRemainingBlockMs(context, secretChatId, uid)
        if (localRemaining > 0L) {
            return SecretPasswordChangeResult.Blocked(localRemaining)
        }
        if (oldPin == newPin) {
            return SecretPasswordChangeResult.SamePassword
        }

        return try {
            val docSnap = secretDocRef(secretChatId).get().await()
            if (!docSnap.exists()) return SecretPasswordChangeResult.NotFound
            val doc = docSnap.toObject(SecretChatDoc::class.java)
                ?: return SecretPasswordChangeResult.NotFound
            if (doc.createdBy != uid) {
                return SecretPasswordChangeResult.NotOwner
            }

            val vaultSnap = vaultDocRef(secretChatId, uid).get().await()
            val vault = vaultSnap.toObject(SecretVaultDoc::class.java)
                ?: return SecretPasswordChangeResult.Error("Owner vault not found")
            val serverRemaining = (vault.blockedUntilMs - System.currentTimeMillis()).coerceAtLeast(0L)
            if (serverRemaining > 0L) {
                return SecretPasswordChangeResult.Blocked(serverRemaining)
            }

            val cek = withContext(Dispatchers.Default) {
                val derived = SecretCrypto.verifyPassword(
                    password = oldPin,
                    saltBase64 = vault.saltBase64,
                    expectedVerifierHashBase64 = vault.verifierHashBase64,
                    iterations = vault.iterations
                ) ?: return@withContext null
                val unwrapped = SecretCrypto.unwrapContentKey(vault.wrappedKeyBase64, derived)
                SecretCrypto.wipeKey(derived)
                unwrapped
            }

            if (cek == null) {
                val nextAttempts = maxOf(
                    vault.failedAttempts + 1L,
                    SecretLockoutTracker.recordFailure(context, secretChatId, uid).first
                )
                val blockDuration = computeBlockDurationMs(nextAttempts)
                val blockedUntil = if (blockDuration > 0L) System.currentTimeMillis() + blockDuration else 0L
                runCatching {
                    vaultDocRef(secretChatId, uid).update(
                        mapOf(
                            "failedAttempts" to nextAttempts,
                            "blockedUntilMs" to blockedUntil,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                return SecretPasswordChangeResult.WrongPassword(nextAttempts, blockedUntil)
            }

            val nextKeyVersion = doc.keyVersion + 1L
            val nextEpoch = vault.sessionEpoch + 1L
            val (bootUpdate, vaultUpdate) = try {
                withContext(Dispatchers.Default) {
                    val bootSalt = SecretCrypto.generateSalt()
                    val bootDerived = SecretCrypto.derivePasswordKey(newPin, bootSalt)
                    val bootVerifier = SecretCrypto.computeVerifierHash(bootDerived)
                    val bootWrapped = SecretCrypto.wrapContentKey(cek, bootDerived)
                    SecretCrypto.wipeKey(bootDerived)

                    val userSalt = SecretCrypto.generateSalt()
                    val userDerived = SecretCrypto.derivePasswordKey(newPin, userSalt)
                    val userVerifier = SecretCrypto.computeVerifierHash(userDerived)
                    val userWrapped = SecretCrypto.wrapContentKey(cek, userDerived)
                    SecretCrypto.wipeKey(userDerived)

                    val bootMap = mapOf<String, Any>(
                        "keyVersion" to nextKeyVersion,
                        "bootstrapSaltBase64" to SecretCrypto.toBase64(bootSalt),
                        "bootstrapVerifierHashBase64" to SecretCrypto.toBase64(bootVerifier),
                        "bootstrapWrappedKeyBase64" to bootWrapped,
                        "bootstrapIterations" to SecretCrypto.PBKDF2_ITERATIONS,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    val vaultMap = mapOf<String, Any>(
                        "saltBase64" to SecretCrypto.toBase64(userSalt),
                        "verifierHashBase64" to SecretCrypto.toBase64(userVerifier),
                        "wrappedKeyBase64" to userWrapped,
                        "iterations" to SecretCrypto.PBKDF2_ITERATIONS,
                        "sessionEpoch" to nextEpoch,
                        "failedAttempts" to 0L,
                        "blockedUntilMs" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    bootMap to vaultMap
                }
            } finally {
                SecretCrypto.wipeKey(cek)
            }

            secretDocRef(secretChatId).update(bootUpdate).await()
            vaultDocRef(secretChatId, uid).update(vaultUpdate).await()
            // Invalidate peer's old vault so their old PIN stops working immediately.
            doc.memberUids.filter { it.isNotBlank() && it != uid }.forEach { peerUid ->
                runCatching { vaultDocRef(secretChatId, peerUid).delete().await() }
            }
            SecretLockoutTracker.reset(context, secretChatId, uid)
            SecretSessionManager.lockAndWipe(secretChatId, context)
            SecretPasswordChangeResult.Changed(secretChatId)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            SecretPasswordChangeResult.Error(t.localizedMessage ?: "Failed to change password")
        }
    }

    /**
     * Step 1 of "(4826) DELETE": verifies owner identity and password BEFORE asking confirmation.
     */
    suspend fun verifyOwnerForDelete(
        context: Context,
        parentChatId: String,
        peerTitle: String,
        pin: String
    ): SecretDeleteVerifyResult {
        val uid = runCatching { requireUid() }.getOrElse {
            return SecretDeleteVerifyResult.Error(it.localizedMessage ?: "Not signed in")
        }
        val secretChatId = secretChatIdFor(parentChatId)
        val localRemaining = SecretLockoutTracker.getRemainingBlockMs(context, secretChatId, uid)
        if (localRemaining > 0L) {
            return SecretDeleteVerifyResult.Blocked(localRemaining)
        }

        return try {
            val docSnap = secretDocRef(secretChatId).get().await()
            if (!docSnap.exists()) return SecretDeleteVerifyResult.NotFound
            val doc = docSnap.toObject(SecretChatDoc::class.java)
                ?: return SecretDeleteVerifyResult.NotFound
            if (doc.createdBy != uid) {
                return SecretDeleteVerifyResult.NotOwner
            }

            val vaultSnap = vaultDocRef(secretChatId, uid).get().await()
            val vault = vaultSnap.toObject(SecretVaultDoc::class.java)
                ?: return SecretDeleteVerifyResult.Error("Owner vault not found")
            val serverRemaining = (vault.blockedUntilMs - System.currentTimeMillis()).coerceAtLeast(0L)
            if (serverRemaining > 0L) {
                return SecretDeleteVerifyResult.Blocked(serverRemaining)
            }

            val matched = withContext(Dispatchers.Default) {
                val derived = SecretCrypto.verifyPassword(
                    password = pin,
                    saltBase64 = vault.saltBase64,
                    expectedVerifierHashBase64 = vault.verifierHashBase64,
                    iterations = vault.iterations
                )
                if (derived != null) {
                    SecretCrypto.wipeKey(derived)
                    true
                } else {
                    false
                }
            }

            if (!matched) {
                val nextAttempts = maxOf(
                    vault.failedAttempts + 1L,
                    SecretLockoutTracker.recordFailure(context, secretChatId, uid).first
                )
                val blockDuration = computeBlockDurationMs(nextAttempts)
                val blockedUntil = if (blockDuration > 0L) System.currentTimeMillis() + blockDuration else 0L
                runCatching {
                    vaultDocRef(secretChatId, uid).update(
                        mapOf(
                            "failedAttempts" to nextAttempts,
                            "blockedUntilMs" to blockedUntil,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                return SecretDeleteVerifyResult.WrongPassword(nextAttempts, blockedUntil)
            }

            SecretDeleteVerifyResult.Verified(secretChatId, peerTitle)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            SecretDeleteVerifyResult.Error(t.localizedMessage ?: "Failed to verify delete request")
        }
    }

    /**
     * Step 2 of "(4826) DELETE": after user confirms, re-verifies owner + PIN and permanently purges
     * all media chunks, messages, member vaults, and the Secret Chat document itself.
     */
    suspend fun deleteEntireSecretChat(
        context: Context,
        parentChatId: String,
        pin: String
    ): SecretDeleteResult {
        val verify = verifyOwnerForDelete(context, parentChatId, "", pin)
        when (verify) {
            SecretDeleteVerifyResult.NotOwner -> return SecretDeleteResult.NotOwner
            SecretDeleteVerifyResult.NotFound -> return SecretDeleteResult.NotFound
            is SecretDeleteVerifyResult.WrongPassword ->
                return SecretDeleteResult.WrongPassword(verify.attempts, verify.blockedUntilMs)
            is SecretDeleteVerifyResult.Blocked -> return SecretDeleteResult.Blocked(verify.remainingMs)
            is SecretDeleteVerifyResult.Error -> return SecretDeleteResult.Error(verify.message)
            is SecretDeleteVerifyResult.Verified -> Unit
        }

        val uid = runCatching { requireUid() }.getOrElse {
            return SecretDeleteResult.Error(it.localizedMessage ?: "Not signed in")
        }
        val secretChatId = verify.secretChatId

        return try {
            val docSnap = secretDocRef(secretChatId).get().await()
            val doc = docSnap.toObject(SecretChatDoc::class.java)
                ?: return SecretDeleteResult.NotFound
            if (doc.createdBy != uid) {
                return SecretDeleteResult.NotOwner
            }

            // Delete subcollections BEFORE parent doc so isSecretChatOwner() remains valid throughout cleanup.
            val chunkSnap = chunksCol(secretChatId)
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            for (chunkDoc in chunkSnap.documents) {
                runCatching { chunkDoc.reference.delete().await() }
            }

            val msgSnap = messagesCol(secretChatId)
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            for (msgDoc in msgSnap.documents) {
                runCatching { msgDoc.reference.delete().await() }
            }

            val memberIds = (doc.memberUids + uid).filter { it.isNotBlank() }.distinct()
            for (memberUid in memberIds) {
                runCatching { vaultDocRef(secretChatId, memberUid).delete().await() }
            }

            secretDocRef(secretChatId).delete().await()
            SecretSessionManager.lockAndWipe(secretChatId, context)
            SecretLockoutTracker.reset(context, secretChatId, uid)
            SecretDeleteResult.Deleted
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            SecretDeleteResult.Error(t.localizedMessage ?: "Failed to delete Secret Chat")
        }
    }

    /**
     * Owner-only password change inside Secret Chat: updates the shared password for both users,
     * increments keyVersion & sessionEpoch, and removes peer's old vault so the old PIN stops working.
     */
    suspend fun changeOwnPassword(
        context: Context,
        session: UnlockedSecretSession,
        currentPin: String,
        newPin: String
    ): Result<UnlockedSecretSession> = runCatching {
        val uid = requireUid()
        val docSnap = secretDocRef(session.secretChatId).get().await()
        val doc = docSnap.toObject(SecretChatDoc::class.java) ?: error("Secret Chat not found")
        if (doc.createdBy != uid) error("Only the Secret Chat owner can change the password")

        val vaultSnap = vaultDocRef(session.secretChatId, uid).get().await()
        val vault = vaultSnap.toObject(SecretVaultDoc::class.java)
            ?: error("Vault not found")

        val nextKeyVersion = doc.keyVersion + 1L
        val (cek, nextEpoch, bootUpdate, vaultUpdate) = withContext(Dispatchers.Default) {
            val oldDerived = SecretCrypto.verifyPassword(
                password = currentPin,
                saltBase64 = vault.saltBase64,
                expectedVerifierHashBase64 = vault.verifierHashBase64,
                iterations = vault.iterations
            ) ?: error("Current password is incorrect")
            val contentKey = SecretCrypto.unwrapContentKey(vault.wrappedKeyBase64, oldDerived)
                ?: error("Could not unlock vault")
            SecretCrypto.wipeKey(oldDerived)

            val bootSalt = SecretCrypto.generateSalt()
            val bootDerived = SecretCrypto.derivePasswordKey(newPin, bootSalt)
            val bootVerifier = SecretCrypto.computeVerifierHash(bootDerived)
            val bootWrapped = SecretCrypto.wrapContentKey(contentKey, bootDerived)
            SecretCrypto.wipeKey(bootDerived)

            val newSalt = SecretCrypto.generateSalt()
            val newDerived = SecretCrypto.derivePasswordKey(newPin, newSalt)
            val newVerifier = SecretCrypto.computeVerifierHash(newDerived)
            val newWrapped = SecretCrypto.wrapContentKey(contentKey, newDerived)
            SecretCrypto.wipeKey(newDerived)

            val epoch = vault.sessionEpoch + 1L
            val bootMap = mapOf<String, Any>(
                "keyVersion" to nextKeyVersion,
                "bootstrapSaltBase64" to SecretCrypto.toBase64(bootSalt),
                "bootstrapVerifierHashBase64" to SecretCrypto.toBase64(bootVerifier),
                "bootstrapWrappedKeyBase64" to bootWrapped,
                "bootstrapIterations" to SecretCrypto.PBKDF2_ITERATIONS,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val vaultMap = mapOf<String, Any>(
                "saltBase64" to SecretCrypto.toBase64(newSalt),
                "verifierHashBase64" to SecretCrypto.toBase64(newVerifier),
                "wrappedKeyBase64" to newWrapped,
                "iterations" to SecretCrypto.PBKDF2_ITERATIONS,
                "sessionEpoch" to epoch,
                "failedAttempts" to 0L,
                "blockedUntilMs" to 0L,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            Quadruple(contentKey, epoch, bootMap, vaultMap)
        }

        secretDocRef(session.secretChatId).update(bootUpdate).await()
        vaultDocRef(session.secretChatId, uid).update(vaultUpdate).await()
        doc.memberUids.filter { it.isNotBlank() && it != uid }.forEach { peerUid ->
            runCatching { vaultDocRef(session.secretChatId, peerUid).delete().await() }
        }
        SecretLockoutTracker.reset(context, session.secretChatId, uid)

        val updatedSession = UnlockedSecretSession(
            secretChatId = session.secretChatId,
            parentChatId = session.parentChatId,
            peerTitle = session.peerTitle,
            sessionEpoch = nextEpoch,
            keyVersion = nextKeyVersion,
            keyBytes = cek
        )
        SecretSessionManager.putSession(updatedSession)
        updatedSession
    }

    private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    /**
     * Owner-only reset inside Secret Chat: sets a new shared password, invalidates ALL old sessions
     * (for both users), and locks the current screen so the new PIN must be entered.
     */
    suspend fun resetOwnPasswordAndInvalidateSessions(
        context: Context,
        session: UnlockedSecretSession,
        newPin: String
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val key = session.copyKey() ?: error("Secret Chat is locked")
        try {
            val docSnap = secretDocRef(session.secretChatId).get().await()
            val doc = docSnap.toObject(SecretChatDoc::class.java) ?: error("Secret Chat not found")
            if (doc.createdBy != uid) error("Only the Secret Chat owner can reset the password")

            val vaultSnap = vaultDocRef(session.secretChatId, uid).get().await()
            val vault = vaultSnap.toObject(SecretVaultDoc::class.java)
                ?: error("Vault not found")
            val nextKeyVersion = doc.keyVersion + 1L
            val nextEpoch = vault.sessionEpoch + 1L

            val (bootMap, vaultMap) = withContext(Dispatchers.Default) {
                val bootSalt = SecretCrypto.generateSalt()
                val bootDerived = SecretCrypto.derivePasswordKey(newPin, bootSalt)
                val bootVerifier = SecretCrypto.computeVerifierHash(bootDerived)
                val bootWrapped = SecretCrypto.wrapContentKey(key, bootDerived)
                SecretCrypto.wipeKey(bootDerived)

                val newSalt = SecretCrypto.generateSalt()
                val newDerived = SecretCrypto.derivePasswordKey(newPin, newSalt)
                val newVerifier = SecretCrypto.computeVerifierHash(newDerived)
                val newWrapped = SecretCrypto.wrapContentKey(key, newDerived)
                SecretCrypto.wipeKey(newDerived)

                val bMap = mapOf<String, Any>(
                    "keyVersion" to nextKeyVersion,
                    "bootstrapSaltBase64" to SecretCrypto.toBase64(bootSalt),
                    "bootstrapVerifierHashBase64" to SecretCrypto.toBase64(bootVerifier),
                    "bootstrapWrappedKeyBase64" to bootWrapped,
                    "bootstrapIterations" to SecretCrypto.PBKDF2_ITERATIONS,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val vMap = mapOf<String, Any>(
                    "saltBase64" to SecretCrypto.toBase64(newSalt),
                    "verifierHashBase64" to SecretCrypto.toBase64(newVerifier),
                    "wrappedKeyBase64" to newWrapped,
                    "iterations" to SecretCrypto.PBKDF2_ITERATIONS,
                    "sessionEpoch" to nextEpoch,
                    "failedAttempts" to 0L,
                    "blockedUntilMs" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                bMap to vMap
            }
            secretDocRef(session.secretChatId).update(bootMap).await()
            vaultDocRef(session.secretChatId, uid).update(vaultMap).await()
            doc.memberUids.filter { it.isNotBlank() && it != uid }.forEach { peerUid ->
                runCatching { vaultDocRef(session.secretChatId, peerUid).delete().await() }
            }
            SecretLockoutTracker.reset(context, session.secretChatId, uid)
            SecretSessionManager.lockAndWipe(session.secretChatId, context)
        } finally {
            SecretCrypto.wipeKey(key)
        }
    }

    private fun guessExtension(fileName: String, mimeType: String, mediaType: String): String {
        val fromName = fileName.substringAfterLast('.', "").lowercase()
        if (fromName.isNotBlank() && fromName.length <= 6 && fromName.all { it.isLetterOrDigit() }) {
            return fromName
        }
        val fromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
        if (!fromMime.isNullOrBlank()) return fromMime
        return when (mediaType) {
            "image" -> "jpg"
            "video" -> "mp4"
            "voice" -> if (mimeType.contains("3gpp")) "3gp" else "m4a"
            else -> "bin"
        }
    }
}
