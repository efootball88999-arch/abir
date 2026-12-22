package com.example.data

import android.content.Context
import android.util.Log
import com.example.model.BlockedUserRecord
import com.example.model.Chat
import com.example.model.PrivacyVisibility
import com.example.model.UserProfile
import com.example.model.UserSession
import com.example.settings.DeviceSessionManager
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private const val ACCOUNT_REPO_TAG = "BartaAccountRepo"
private val VALID_FIRESTORE_ID = Regex("^[a-zA-Z0-9_\\-]{1,128}$")
private const val RECENT_SIGN_IN_WINDOW_MS = 4 * 60 * 1000L

enum class AccountAuthProviderKind {
    PASSWORD,
    GOOGLE,
    OTHER
}

sealed interface DeleteAccountOutcome {
    data object Deleted : DeleteAccountOutcome
    data class ReauthRequired(val providerKind: AccountAuthProviderKind, val message: String) : DeleteAccountOutcome
    data class Failed(val message: String) : DeleteAccountOutcome
}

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

    fun currentProviderKind(): AccountAuthProviderKind {
        val user = auth.currentUser ?: return AccountAuthProviderKind.OTHER
        val providers = user.providerData.map { it.providerId }
        return when {
            "password" in providers -> AccountAuthProviderKind.PASSWORD
            "google.com" in providers -> AccountAuthProviderKind.GOOGLE
            else -> AccountAuthProviderKind.OTHER
        }
    }

    fun isRecentSignInLikelyValid(): Boolean {
        val user = auth.currentUser ?: return false
        val lastSignIn = user.metadata?.lastSignInTimestamp ?: return false
        return (System.currentTimeMillis() - lastSignIn) in 0L..RECENT_SIGN_IN_WINDOW_MS
    }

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
            val handleRef = firestore.collection("handles").document(profile.handle)
            val handleSnap = runCatching { handleRef.get().await() }.getOrNull()
            if (handleSnap?.exists() == true) {
                val handlePayload = mapOf(
                    "lastSeenPrivacy" to lastSeen.raw,
                    "onlinePrivacy" to online.raw,
                    "photoPrivacy" to photo.raw,
                    "bioPrivacy" to bio.raw,
                    "messagePermission" to messagePermission.raw,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                handleRef.update(handlePayload).await()
            }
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
                .catch { e ->
                    Log.w(ACCOUNT_REPO_TAG, "Failed to observe sessions", e)
                    emit(emptyList())
                }
        )
    }

    suspend fun refreshSessionsOnce(userId: String): Result<Unit> = runCatching {
        val uid = requireUid()
        check(uid == userId) { "Cross-user session refresh denied." }
        firestore.collection("users").document(uid).collection("sessions").get(Source.SERVER).await()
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
                .catch { e ->
                    Log.w(ACCOUNT_REPO_TAG, "Failed to observe blocked users", e)
                    emit(emptyList())
                }
        )
    }

    suspend fun refreshBlockedUsersOnce(userId: String): Result<Unit> = runCatching {
        val uid = requireUid()
        check(uid == userId) { "Cross-user blocked list refresh denied." }
        firestore.collection("users").document(uid).collection("blocked").get(Source.SERVER).await()
    }

    suspend fun blockOrRestrictUser(
        targetUid: String,
        displayName: String,
        handle: String,
        avatarColorHex: String,
        restrictedOnly: Boolean
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val cleanTarget = targetUid.trim()
        if (!VALID_FIRESTORE_ID.matches(cleanTarget) || cleanTarget == uid) {
            throw IllegalArgumentException("Invalid user selected for blocking.")
        }
        val ref = firestore.collection("users").document(uid).collection("blocked").document(cleanTarget)
        val existingSnap = runCatching { ref.get().await() }.getOrNull()
        val payload = mutableMapOf<String, Any>(
            "ownerId" to uid,
            "blockedUid" to cleanTarget,
            "displayName" to displayName.trim().ifBlank { "User" }.take(60),
            "handle" to handle.trim().removePrefix("@").take(40),
            "avatarColorHex" to avatarColorHex.trim().ifBlank { "#4F46E5" }.take(16),
            "restricted" to restrictedOnly,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (existingSnap?.exists() != true) {
            payload["createdAt"] = FieldValue.serverTimestamp()
        }
        ref.set(payload, com.google.firebase.firestore.SetOptions.merge()).await()
        Unit
    }.onFailure { e ->
        Log.e(ACCOUNT_REPO_TAG, "blockOrRestrictUser failed for $targetUid", e)
    }

    suspend fun unblockUser(targetUid: String): Result<Unit> = runCatching {
        val uid = requireUid()
        val cleanTarget = targetUid.trim()
        if (!VALID_FIRESTORE_ID.matches(cleanTarget)) {
            throw IllegalArgumentException("Invalid user ID.")
        }
        firestore.collection("users").document(uid).collection("blocked").document(cleanTarget)
            .delete().await()
        Unit
    }.onFailure { e ->
        Log.e(ACCOUNT_REPO_TAG, "unblockUser failed for $targetUid", e)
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
     * Re-authenticates if credentials are provided or required, then deletes all user-owned
     * Firestore documents and permanently deletes the Firebase Auth account.
     * Prevents wiping Firestore data before verifying recent authentication.
     */
    suspend fun deleteMyAccount(
        handle: String,
        passwordForReauth: String? = null,
        googleIdTokenForReauth: String? = null,
        skipRecentCheck: Boolean = false
    ): DeleteAccountOutcome {
        val user = auth.currentUser
            ?: return DeleteAccountOutcome.Failed("Please sign in first.")
        val uid = user.uid
        val providerKind = currentProviderKind()

        try {
            var didReauthNow = false
            if (!passwordForReauth.isNullOrBlank()) {
                val authEmail = user.email
                    ?: return DeleteAccountOutcome.Failed("Account email is unavailable for verification.")
                val credential = EmailAuthProvider.getCredential(authEmail, passwordForReauth)
                user.reauthenticate(credential).await()
                didReauthNow = true
            } else if (!googleIdTokenForReauth.isNullOrBlank()) {
                val credential = GoogleAuthProvider.getCredential(googleIdTokenForReauth, null)
                user.reauthenticate(credential).await()
                didReauthNow = true
            } else if (!skipRecentCheck && !isRecentSignInLikelyValid()) {
                return DeleteAccountOutcome.ReauthRequired(
                    providerKind = providerKind,
                    message = when (providerKind) {
                        AccountAuthProviderKind.PASSWORD -> "For your security, please enter your password to delete your account."
                        AccountAuthProviderKind.GOOGLE -> "For your security, please verify with Google before deleting your account."
                        AccountAuthProviderKind.OTHER -> "Please sign out and sign back in, then try deleting your account again."
                    }
                )
            }

            // Delete user-owned Firestore documents first while auth token is still valid.
            val userDocRef = firestore.collection("users").document(uid)
            for (sub in listOf("contacts", "settings", "sessions", "blocked")) {
                runCatching {
                    val snap = userDocRef.collection(sub).get().await()
                    for (doc in snap.documents) {
                        runCatching { doc.reference.delete().await() }
                    }
                }
            }

            // Remove all handle docs owned by this user (safe even if passed handle is blank/stale).
            runCatching {
                val ownedHandles = firestore.collection("handles")
                    .whereEqualTo("userId", uid)
                    .get()
                    .await()
                for (doc in ownedHandles.documents) {
                    runCatching { doc.reference.delete().await() }
                }
            }
            if (handle.isNotBlank()) {
                runCatching { firestore.collection("handles").document(handle.trim().lowercase()).delete().await() }
            }

            // Clean up personal self-chat and its messages.
            val selfChatRef = firestore.collection("chats").document("self_$uid")
            runCatching {
                val selfMsgs = selfChatRef.collection("messages")
                    .whereArrayContains("memberUids", uid)
                    .get()
                    .await()
                for (msg in selfMsgs.documents) {
                    runCatching { msg.reference.delete().await() }
                }
                selfChatRef.delete().await()
            }

            // Delete root profile doc.
            runCatching { userDocRef.delete().await() }

            // Finally delete the Firebase Auth account.
            return try {
                user.delete().await()
                DeleteAccountOutcome.Deleted
            } catch (e: FirebaseAuthRecentLoginRequiredException) {
                DeleteAccountOutcome.ReauthRequired(
                    providerKind = providerKind,
                    message = if (didReauthNow) {
                        "Verification expired. Please verify again to delete your account."
                    } else {
                        when (providerKind) {
                            AccountAuthProviderKind.PASSWORD -> "For your security, please enter your password to delete your account."
                            AccountAuthProviderKind.GOOGLE -> "For your security, please verify with Google before deleting your account."
                            AccountAuthProviderKind.OTHER -> "Please sign in again and retry deleting your account."
                        }
                    }
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: FirebaseAuthInvalidCredentialsException) {
            return DeleteAccountOutcome.ReauthRequired(
                providerKind = providerKind,
                message = "Incorrect password. Please try again."
            )
        } catch (e: FirebaseAuthRecentLoginRequiredException) {
            return DeleteAccountOutcome.ReauthRequired(
                providerKind = providerKind,
                message = "For your security, please verify your identity before deleting your account."
            )
        } catch (e: Exception) {
            Log.e(ACCOUNT_REPO_TAG, "deleteMyAccount failed", e)
            return DeleteAccountOutcome.Failed(e.localizedMessage ?: "Failed to delete account.")
        }
    }
}
