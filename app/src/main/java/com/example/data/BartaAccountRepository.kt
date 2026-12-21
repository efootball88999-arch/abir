package com.example.data

import android.content.Context
import com.example.model.BlockedUserRecord
import com.example.model.Chat
import com.example.model.PrivacyVisibility
import com.example.model.UserProfile
import com.example.model.UserSession
import com.example.settings.DeviceSessionManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Handles Privacy sync, Device Sessions, Blocked/Restricted users, User Reports,
 * Chat Archive/Mute/Clear/Customizations, and Account Deletion backed by Firestore.
 */
class BartaAccountRepository(
    val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Please sign in first.")

    suspend fun syncPrivacySettings(
        profile: UserProfile,
        lastSeen: PrivacyVisibility,
        online: PrivacyVisibility,
        photo: PrivacyVisibility,
        bio: PrivacyVisibility,
        messagePermission: PrivacyVisibility,
        twoStepEnabled: Boolean
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val userPayload = mapOf(
            "lastSeenPrivacy" to lastSeen.raw,
            "onlinePrivacy" to online.raw,
            "photoPrivacy" to photo.raw,
            "bioPrivacy" to bio.raw,
            "messagePermission" to messagePermission.raw,
            "twoStepEnabled" to twoStepEnabled,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        firestore.collection("users").document(uid).update(userPayload).await()
        if (profile.handle.isNotBlank()) {
            val handlePayload = mapOf(
                "lastSeenPrivacy" to lastSeen.raw,
                "onlinePrivacy" to online.raw,
                "photoPrivacy" to photo.raw,
                "bioPrivacy" to bio.raw,
                "messagePermission" to messagePermission.raw,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            firestore.collection("handles").document(profile.handle).update(handlePayload).await()
        }
    }

    suspend fun upsertCurrentDeviceSession(context: Context): Result<Unit> = runCatching {
        val uid = requireUid()
        val deviceId = DeviceSessionManager.getDeviceId(context)
        val docRef = firestore.collection("users").document(uid).collection("sessions").document(deviceId)
        val snap = docRef.get().await()
        val data = mutableMapOf<String, Any>(
            "ownerId" to uid,
            "deviceId" to deviceId,
            "deviceName" to DeviceSessionManager.getDeviceDisplayName(),
            "osVersion" to DeviceSessionManager.getOsVersionLabel(),
            "appVersion" to DeviceSessionManager.getAppVersionLabel(),
            "revoked" to false,
            "lastActiveAt" to FieldValue.serverTimestamp()
        )
        if (!snap.exists()) {
            data["createdAt"] = FieldValue.serverTimestamp()
        }
        docRef.set(data, com.google.firebase.firestore.SetOptions.merge()).await()
    }

    fun observeSessions(userId: String): Flow<List<UserSession>> = flow {
        val uid = requireUid()
        check(uid == userId) { "Cross-user session observation denied." }
        emitAll(
            firestore.collection("users").document(uid).collection("sessions")
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastActiveAt?.toDate()?.time ?: 0L }
                }
                .catch { emit(emptyList()) }
        )
    }

    suspend fun revokeSession(sessionId: String): Result<Unit> = runCatching {
        val uid = requireUid()
        firestore.collection("users").document(uid).collection("sessions").document(sessionId)
            .update(
                mapOf(
                    "revoked" to true,
                    "lastActiveAt" to FieldValue.serverTimestamp()
                )
            ).await()
    }

    suspend fun removeSession(sessionId: String): Result<Unit> = runCatching {
        val uid = requireUid()
        firestore.collection("users").document(uid).collection("sessions").document(sessionId)
            .delete().await()
    }

    fun observeBlockedUsers(userId: String): Flow<List<BlockedUserRecord>> = flow {
        val uid = requireUid()
        check(uid == userId) { "Cross-user blocked list denied." }
        emitAll(
            firestore.collection("users").document(uid).collection("blocked")
                .snapshots()
                .map { snap ->
                    snap.toObjects(BlockedUserRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayName.lowercase() }
                }
                .catch { emit(emptyList()) }
        )
    }

    suspend fun blockOrRestrictUser(
        targetUid: String,
        displayName: String,
        handle: String,
        avatarColorHex: String,
        restrictedOnly: Boolean
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        if (targetUid.isBlank() || targetUid == uid) throw IllegalArgumentException("Invalid user")
        val ref = firestore.collection("users").document(uid).collection("blocked").document(targetUid)
        val payload = mapOf(
            "ownerId" to uid,
            "blockedUid" to targetUid,
            "displayName" to displayName.ifBlank { "User" }.take(60),
            "handle" to handle.take(40),
            "avatarColorHex" to avatarColorHex.ifBlank { "#4F46E5" }.take(16),
            "restricted" to restrictedOnly,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        ref.set(payload).await()
    }

    suspend fun unblockUser(targetUid: String): Result<Unit> = runCatching {
        val uid = requireUid()
        firestore.collection("users").document(uid).collection("blocked").document(targetUid)
            .delete().await()
    }

    suspend fun submitReport(
        targetUid: String,
        chatId: String,
        reason: String,
        details: String
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val payload = mapOf(
            "reporterId" to uid,
            "targetUid" to targetUid.take(128),
            "chatId" to chatId.take(128),
            "reason" to reason.trim().ifBlank { "Inappropriate behavior" }.take(120),
            "details" to details.trim().take(1000),
            "createdAt" to FieldValue.serverTimestamp()
        )
        firestore.collection("reports").document().set(payload).await()
    }

    suspend fun toggleArchiveChat(chat: Chat): Result<Unit> = runCatching {
        val uid = requireUid()
        val next = if (uid in chat.archivedByUids) chat.archivedByUids - uid
        else (chat.archivedByUids + uid).distinct().take(20)
        firestore.collection("chats").document(chat.id).update(
            mapOf(
                "archivedByUids" to next,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun toggleMuteChat(chat: Chat): Result<Unit> = runCatching {
        val uid = requireUid()
        val next = if (uid in chat.mutedByUids) chat.mutedByUids - uid
        else (chat.mutedByUids + uid).distinct().take(20)
        firestore.collection("chats").document(chat.id).update(
            mapOf(
                "mutedByUids" to next,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun clearChatForMe(chat: Chat): Result<Unit> = runCatching {
        val uid = requireUid()
        val nextCleared = chat.clearedAtByUid.toMutableMap()
        nextCleared[uid] = System.currentTimeMillis()
        firestore.collection("chats").document(chat.id).update(
            mapOf(
                "clearedAtByUid" to nextCleared,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun updateChatStylePrefs(
        chatId: String,
        chatTheme: String? = null,
        bubbleStyle: String? = null,
        customNotifSound: String? = null
    ): Result<Unit> = runCatching {
        requireUid()
        val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
        if (chatTheme != null) updates["chatTheme"] = chatTheme.take(32)
        if (bubbleStyle != null) updates["bubbleStyle"] = bubbleStyle.take(32)
        if (customNotifSound != null) updates["customNotifSound"] = customNotifSound.take(48)
        firestore.collection("chats").document(chatId).update(updates).await()
    }

    /**
     * Permanently removes user-owned documents from Firestore and attempts to delete the Auth user.
     * Note: Firebase Auth requires recent sign-in for delete(); if that throws, caller should prompt sign-in again.
     */
    suspend fun deleteMyAccount(handle: String): Result<Unit> {
        return try {
            val uid = requireUid()
            val userDocRef = firestore.collection("users").document(uid)
            // Delete subcollections owned by the user
            for (sub in listOf("contacts", "settings", "sessions", "blocked")) {
                val snap = userDocRef.collection(sub).get().await()
                for (doc in snap.documents) {
                    runCatching { doc.reference.delete().await() }
                }
            }
            if (handle.isNotBlank()) {
                runCatching { firestore.collection("handles").document(handle).delete().await() }
            }
            userDocRef.delete().await()
            val user = auth.currentUser
            if (user != null) {
                user.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
