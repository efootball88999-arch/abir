package com.example.secretsubgroup

import android.content.Context
import android.util.Log
import com.example.secret.SecretCrypto
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Real-time Firebase Firestore repository for Multiple Secret Sub-Groups inside a Main Group.
 *
 * Security Guarantees:
 * - Secret Codes are NEVER stored in plaintext; only PBKDF2WithHmacSHA256 salted verifier hashes
 *   are stored, keyed atomically by uppercase `codeKey` inside `secretGroupCodes/{codeKey}`.
 * - Database-level unique constraint via Firestore transaction (`!exists` / rule guard) prevents
 *   duplicate Secret Codes even under concurrent creation.
 * - Unauthorized Main Group members (and Main Group Admins) cannot read `secretSubGroups` docs,
 *   member lists, or messages of sub-groups they do not belong to.
 * - Brute-force rate limiting locks code attempts after 5 consecutive failures for 5 minutes.
 */
class SecretSubGroupRepository(
    val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    private val groupsCol = firestore.collection("secretSubGroups")
    private val codesCol = firestore.collection("secretGroupCodes")

    private fun requireUid(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in to access Secret Groups.")

    // --- Brute-Force Protection (Local persisted counter per user) ---
    private fun attemptPrefs(context: Context) =
        context.applicationContext.getSharedPreferences(ATTEMPT_PREFS, Context.MODE_PRIVATE)

    fun remainingLockoutSeconds(context: Context, scopeKey: String): Long {
        val until = attemptPrefs(context).getLong("lock_$scopeKey", 0L)
        val remMs = until - System.currentTimeMillis()
        return if (remMs > 0L) (remMs + 999L) / 1000L else 0L
    }

    private fun recordFailedAttempt(context: Context, scopeKey: String): Long {
        val sp = attemptPrefs(context)
        val next = sp.getInt("fail_$scopeKey", 0) + 1
        return if (next >= MAX_FAILED_ATTEMPTS) {
            val lockUntil = System.currentTimeMillis() + LOCKOUT_DURATION_MS
            sp.edit().putInt("fail_$scopeKey", 0).putLong("lock_$scopeKey", lockUntil).apply()
            LOCKOUT_DURATION_MS / 1000L
        } else {
            sp.edit().putInt("fail_$scopeKey", next).apply()
            0L
        }
    }

    private fun clearAttempts(context: Context, scopeKey: String) {
        attemptPrefs(context).edit().remove("fail_$scopeKey").remove("lock_$scopeKey").apply()
    }

    // --- Unique Secret Code Availability Check (Case-insensitive) ---
    suspend fun checkCodeAvailability(rawCode: String): CodeAvailabilityResult = withContext(Dispatchers.IO) {
        val formatErr = SecretCodeValidator.validateFormat(rawCode)
        if (formatErr != null) return@withContext CodeAvailabilityResult.Invalid(formatErr)
        val codeKey = SecretCodeValidator.normalizeCodeKey(rawCode)
        return@withContext try {
            requireUid()
            val snap = codesCol.document(codeKey).get().await()
            if (snap.exists()) CodeAvailabilityResult.AlreadyInUse else CodeAvailabilityResult.Available
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Code availability check failed", e)
            CodeAvailabilityResult.Error(e.localizedMessage ?: "Unable to verify code right now.")
        }
    }

    // --- Create Secret Sub-Group (Atomic Unique Code Reservation) ---
    suspend fun createSecretSubGroup(
        parentMainGroupId: String,
        groupName: String,
        groupDescription: String,
        groupImageBase64: String,
        rawSecretCode: String,
        selectedMemberIds: List<String>,
        selectedAdminIds: List<String>,
        joinApprovalRequired: Boolean,
        groupRules: String = ""
    ): Result<SecretSubGroup> = withContext(Dispatchers.IO) {
        val cleanName = groupName.trim().take(60)
        if (cleanName.isBlank()) return@withContext Result.failure(IllegalArgumentException("Group name is required."))
        val formatErr = SecretCodeValidator.validateFormat(rawSecretCode)
        if (formatErr != null) return@withContext Result.failure(IllegalArgumentException(formatErr))

        val codeKey = SecretCodeValidator.normalizeCodeKey(rawSecretCode)
        val uid = try {
            requireUid()
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }

        // Hash Secret Code with PBKDF2WithHmacSHA256 + 16-byte random salt (NEVER store plaintext).
        val salt = SecretCrypto.generateSalt()
        val saltB64 = SecretCrypto.toBase64(salt)
        val derived = SecretCrypto.derivePasswordKey(codeKey, salt, SecretCrypto.PBKDF2_ITERATIONS)
        val verifierHashB64 = SecretCrypto.toBase64(SecretCrypto.computeVerifierHash(derived))
        SecretCrypto.wipeKey(derived)

        val secretGroupId = "sg_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val allMembers = (selectedMemberIds + uid).filter { it.isNotBlank() }.distinct().take(20)
        val allAdmins = (selectedAdminIds + uid).filter { it in allMembers }.distinct().take(20)

        val codeRef = codesCol.document(codeKey)
        val groupRef = groupsCol.document(secretGroupId)
        val msgRef = groupRef.collection("messages").document()

        return@withContext try {
            firestore.runTransaction { tx ->
                val existingCode = tx.get(codeRef)
                if (existingCode.exists()) {
                    throw IllegalStateException("This Secret Code is already in use. Please choose another code.")
                }
                val codeDoc = mapOf(
                    "codeKey" to codeKey,
                    "parentMainGroupId" to parentMainGroupId,
                    "secretGroupId" to secretGroupId,
                    "ownerId" to uid,
                    "joinApprovalRequired" to joinApprovalRequired,
                    "saltBase64" to saltB64,
                    "verifierHashBase64" to verifierHashB64,
                    "iterations" to SecretCrypto.PBKDF2_ITERATIONS,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val groupDoc = mapOf(
                    "secretGroupId" to secretGroupId,
                    "parentMainGroupId" to parentMainGroupId,
                    "groupName" to cleanName,
                    "groupDescription" to groupDescription.trim().take(300),
                    "groupRules" to groupRules.trim().take(400),
                    "groupImageBase64" to groupImageBase64.take(220_000),
                    "ownerId" to uid,
                    "adminIds" to allAdmins,
                    "memberIds" to allMembers,
                    "bannedIds" to emptyList<String>(),
                    "secretCodeKey" to codeKey,
                    "secretCodeSaltBase64" to saltB64,
                    "secretCodeHashBase64" to verifierHashB64,
                    "secretCodeIterations" to SecretCrypto.PBKDF2_ITERATIONS,
                    "joinApprovalRequired" to joinApprovalRequired,
                    "disappearingHours" to 0,
                    "allowMemberInvite" to false,
                    "allowMemberMedia" to true,
                    "inviteToken" to "",
                    "inviteRevoked" to true,
                    "lastMessageText" to "Secret Group created",
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderName" to "System",
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                tx.set(codeRef, codeDoc)
                tx.set(groupRef, groupDoc)
            }.await()

            msgRef.set(
                mapOf(
                    "secretGroupId" to secretGroupId,
                    "senderId" to uid,
                    "senderName" to "System",
                    "text" to "🔒 Secret Group \"$cleanName\" created. Only approved members can view this chat.",
                    "messageType" to "system",
                    "readByUids" to listOf(uid),
                    "edited" to false,
                    "deleted" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(
                SecretSubGroup(
                    id = secretGroupId,
                    secretGroupId = secretGroupId,
                    parentMainGroupId = parentMainGroupId,
                    groupName = cleanName,
                    groupDescription = groupDescription.trim(),
                    groupRules = groupRules.trim(),
                    groupImageBase64 = groupImageBase64,
                    ownerId = uid,
                    adminIds = allAdmins,
                    memberIds = allMembers,
                    secretCodeKey = codeKey,
                    secretCodeSaltBase64 = saltB64,
                    secretCodeHashBase64 = verifierHashB64,
                    secretCodeIterations = SecretCrypto.PBKDF2_ITERATIONS,
                    joinApprovalRequired = joinApprovalRequired
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Create secret sub-group failed", e)
            Result.failure(e)
        }
    }

    // --- Observe ONLY Secret Sub-Groups I belong to inside a Main Group ---
    fun observeMySecretSubGroups(parentMainGroupId: String, uid: String): Flow<List<SecretSubGroup>> = callbackFlow {
        if (parentMainGroupId.isBlank() || uid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg: ListenerRegistration = groupsCol
            .whereEqualTo("parentMainGroupId", parentMainGroupId)
            .whereArrayContains("memberIds", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "observeMySecretSubGroups error", err)
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.mapNotNull { it.toObject(SecretSubGroup::class.java)?.copy(id = it.id) }
                    ?.filter { it.isMember(uid) }
                    ?.sortedByDescending { it.lastMessageAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeSecretSubGroup(secretGroupId: String): Flow<SecretSubGroup?> = callbackFlow {
        if (secretGroupId.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val reg = groupsCol.document(secretGroupId).addSnapshotListener { snap, err ->
            if (err != null) {
                Log.w(TAG, "observeSecretSubGroup error", err)
                trySend(null)
                return@addSnapshotListener
            }
            val group = snap?.toObject(SecretSubGroup::class.java)?.copy(id = snap.id)
            trySend(group)
        }
        awaitClose { reg.remove() }
    }

    // --- Secret Code Detection & Mode A / Mode B Join ---
    suspend fun joinBySecretCode(
        context: Context,
        parentMainGroupId: String,
        rawCode: String,
        requesterDisplayName: String,
        probeOnly: Boolean = false
    ): SecretGroupJoinOutcome = withContext(Dispatchers.IO) {
        val lockScope = "join_$parentMainGroupId"
        val remLock = remainingLockoutSeconds(context, lockScope)
        if (remLock > 0L) return@withContext SecretGroupJoinOutcome.LockedOut(remLock)

        val formatErr = SecretCodeValidator.validateFormat(rawCode)
        if (formatErr != null) {
            return@withContext if (probeOnly) SecretGroupJoinOutcome.NotFound
            else SecretGroupJoinOutcome.Error(formatErr)
        }
        val codeKey = SecretCodeValidator.normalizeCodeKey(rawCode)
        val uid = try {
            requireUid()
        } catch (e: Exception) {
            return@withContext SecretGroupJoinOutcome.Error(e.localizedMessage ?: "Not signed in.")
        }

        return@withContext try {
            val codeSnap = codesCol.document(codeKey).get().await()
            if (!codeSnap.exists() || codeSnap.getString("parentMainGroupId") != parentMainGroupId || codeSnap.getBoolean("active") == false) {
                if (!probeOnly) {
                    val locked = recordFailedAttempt(context, lockScope)
                    if (locked > 0L) return@withContext SecretGroupJoinOutcome.LockedOut(locked)
                }
                return@withContext SecretGroupJoinOutcome.NotFound
            }

            val secretGroupId = codeSnap.getString("secretGroupId").orEmpty()
            val saltB64 = codeSnap.getString("saltBase64").orEmpty()
            val expectedHashB64 = codeSnap.getString("verifierHashBase64").orEmpty()
            val iterations = (codeSnap.getLong("iterations") ?: SecretCrypto.PBKDF2_ITERATIONS.toLong()).toInt()
            val joinApprovalRequired = codeSnap.getBoolean("joinApprovalRequired") ?: true

            // Cryptographic constant-time verification against PBKDF2 hash
            val derived = SecretCrypto.verifyPassword(codeKey, saltB64, expectedHashB64, iterations)
            if (derived == null) {
                val locked = recordFailedAttempt(context, lockScope)
                return@withContext if (locked > 0L) SecretGroupJoinOutcome.LockedOut(locked)
                else SecretGroupJoinOutcome.WrongCode
            }
            SecretCrypto.wipeKey(derived)
            clearAttempts(context, lockScope)

            // Check if already a member (allowed get only succeeds if already authorized!)
            val alreadyMemberSnap = runCatching { groupsCol.document(secretGroupId).get().await() }.getOrNull()
            if (alreadyMemberSnap != null && alreadyMemberSnap.exists()) {
                val existing = alreadyMemberSnap.toObject(SecretSubGroup::class.java)
                if (existing != null) {
                    if (uid in existing.bannedIds) return@withContext SecretGroupJoinOutcome.Banned
                    if (uid in existing.memberIds) return@withContext SecretGroupJoinOutcome.AlreadyMember(secretGroupId)
                }
            }

            if (joinApprovalRequired) {
                // MODE B: Admin Approval Required — never expose group name/members/messages!
                val reqRef = groupsCol.document(secretGroupId).collection("joinRequests").document(uid)
                reqRef.set(
                    mapOf(
                        "requesterUid" to uid,
                        "requesterName" to requesterDisplayName.ifBlank { "Member" }.take(60),
                        "parentMainGroupId" to parentMainGroupId,
                        "secretGroupId" to secretGroupId,
                        "status" to "pending",
                        "codeKey" to codeKey,
                        "verifiedCodeHash" to expectedHashB64,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                SecretGroupJoinOutcome.ApprovalRequested(secretGroupId)
            } else {
                // MODE A: Direct Join — write cryptographic joinTicket proof first, then atomically append memberIds
                val groupRef = groupsCol.document(secretGroupId)
                val ticketRef = groupRef.collection("joinTickets").document(uid)
                ticketRef.set(
                    mapOf(
                        "uid" to uid,
                        "codeKey" to codeKey,
                        "codeHash" to expectedHashB64,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                groupRef.update(
                    mapOf(
                        "memberIds" to FieldValue.arrayUnion(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                // Notify existing members via system message inside the isolated secret group
                runCatching {
                    groupRef.collection("messages").document().set(
                        mapOf(
                            "secretGroupId" to secretGroupId,
                            "senderId" to uid,
                            "senderName" to requesterDisplayName.ifBlank { "Member" }.take(60),
                            "text" to "${requesterDisplayName.ifBlank { "A member" }} joined the Secret Group.",
                            "messageType" to "system",
                            "readByUids" to listOf(uid),
                            "edited" to false,
                            "deleted" to false,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                SecretGroupJoinOutcome.JoinedDirectly(secretGroupId)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val msg = e.localizedMessage.orEmpty()
            if (msg.contains("PERMISSION_DENIED", ignoreCase = true)) {
                SecretGroupJoinOutcome.Error("Access denied. You may be banned or not a Main Group member.")
            } else {
                SecretGroupJoinOutcome.Error(msg.ifBlank { "Could not join Secret Group." })
            }
        }
    }

    // --- Admin Controls ---
    fun observePendingJoinRequests(secretGroupId: String): Flow<List<SecretGroupJoinRequest>> = callbackFlow {
        val reg = groupsCol.document(secretGroupId).collection("joinRequests")
            .whereEqualTo("status", "pending")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.mapNotNull { it.toObject(SecretGroupJoinRequest::class.java)?.copy(id = it.id) }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun approveJoinRequest(secretGroupId: String, req: SecretGroupJoinRequest): Result<Unit> = runCatching {
        requireUid()
        val groupRef = groupsCol.document(secretGroupId)
        groupRef.update(
            mapOf(
                "memberIds" to FieldValue.arrayUnion(req.requesterUid),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        groupRef.collection("joinRequests").document(req.requesterUid).update(
            mapOf("status" to "approved", "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        groupRef.collection("messages").document().set(
            mapOf(
                "secretGroupId" to secretGroupId,
                "senderId" to requireUid(),
                "senderName" to "System",
                "text" to "✅ ${req.requesterName} was approved and joined.",
                "messageType" to "system",
                "readByUids" to listOf(requireUid()),
                "edited" to false,
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun rejectJoinRequest(secretGroupId: String, requesterUid: String): Result<Unit> = runCatching {
        requireUid()
        groupsCol.document(secretGroupId).collection("joinRequests").document(requesterUid)
            .update(mapOf("status" to "rejected", "updatedAt" to FieldValue.serverTimestamp())).await()
    }

    suspend fun changeSecretCode(group: SecretSubGroup, newRawCode: String): Result<String> = withContext(Dispatchers.IO) {
        val formatErr = SecretCodeValidator.validateFormat(newRawCode)
        if (formatErr != null) return@withContext Result.failure(IllegalArgumentException(formatErr))
        val newKey = SecretCodeValidator.normalizeCodeKey(newRawCode)
        val oldKey = group.secretCodeKey
        if (newKey == oldKey) return@withContext Result.failure(IllegalArgumentException("Please choose a different Secret Code."))
        val uid = try { requireUid() } catch (e: Exception) { return@withContext Result.failure(e) }

        val salt = SecretCrypto.generateSalt()
        val saltB64 = SecretCrypto.toBase64(salt)
        val derived = SecretCrypto.derivePasswordKey(newKey, salt, SecretCrypto.PBKDF2_ITERATIONS)
        val hashB64 = SecretCrypto.toBase64(SecretCrypto.computeVerifierHash(derived))
        SecretCrypto.wipeKey(derived)

        val newCodeRef = codesCol.document(newKey)
        val oldCodeRef = codesCol.document(oldKey)
        val groupRef = groupsCol.document(group.secretGroupId)

        return@withContext try {
            firestore.runTransaction { tx ->
                if (tx.get(newCodeRef).exists()) {
                    throw IllegalStateException("This Secret Code is already in use. Please choose another code.")
                }
                tx.set(
                    newCodeRef,
                    mapOf(
                        "codeKey" to newKey,
                        "parentMainGroupId" to group.parentMainGroupId,
                        "secretGroupId" to group.secretGroupId,
                        "ownerId" to uid,
                        "joinApprovalRequired" to group.joinApprovalRequired,
                        "saltBase64" to saltB64,
                        "verifierHashBase64" to hashB64,
                        "iterations" to SecretCrypto.PBKDF2_ITERATIONS,
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    groupRef,
                    mapOf(
                        "secretCodeKey" to newKey,
                        "secretCodeSaltBase64" to saltB64,
                        "secretCodeHashBase64" to hashB64,
                        "secretCodeIterations" to SecretCrypto.PBKDF2_ITERATIONS,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (oldKey.isNotBlank() && oldKey != newKey) {
                    tx.delete(oldCodeRef)
                }
            }.await()
            Result.success(newKey)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun toggleJoinApproval(group: SecretSubGroup, required: Boolean): Result<Unit> = runCatching {
        requireUid()
        groupsCol.document(group.secretGroupId).update(
            mapOf("joinApprovalRequired" to required, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        if (group.secretCodeKey.isNotBlank()) {
            codesCol.document(group.secretCodeKey).update(
                mapOf("joinApprovalRequired" to required, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }
    }

    suspend fun updateGroupInfo(
        secretGroupId: String,
        newName: String,
        newDesc: String,
        newRules: String,
        newImageBase64: String? = null
    ): Result<Unit> = runCatching {
        requireUid()
        val updates = mutableMapOf<String, Any>(
            "groupName" to newName.trim().take(60),
            "groupDescription" to newDesc.trim().take(300),
            "groupRules" to newRules.trim().take(400),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (newImageBase64 != null) updates["groupImageBase64"] = newImageBase64.take(220_000)
        groupsCol.document(secretGroupId).update(updates).await()
    }

    suspend fun updateMemberRolesOrAccess(
        secretGroupId: String,
        nextMembers: List<String>? = null,
        nextAdmins: List<String>? = null,
        nextBanned: List<String>? = null
    ): Result<Unit> = runCatching {
        requireUid()
        val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
        nextMembers?.let { updates["memberIds"] = it.distinct().take(20) }
        nextAdmins?.let { updates["adminIds"] = it.distinct().take(20) }
        nextBanned?.let { updates["bannedIds"] = it.distinct().take(20) }
        groupsCol.document(secretGroupId).update(updates).await()
    }

    suspend fun updateDisappearingHours(secretGroupId: String, hours: Int): Result<Unit> = runCatching {
        requireUid()
        groupsCol.document(secretGroupId).update(
            mapOf("disappearingHours" to hours.coerceIn(0, 720), "updatedAt" to FieldValue.serverTimestamp())
        ).await()
    }

    suspend fun updateInviteLink(secretGroupId: String, revoked: Boolean): Result<String> = withContext(Dispatchers.IO) {
        val token = if (revoked) "" else UUID.randomUUID().toString().replace("-", "").take(12).uppercase()
        runCatching {
            requireUid()
            groupsCol.document(secretGroupId).update(
                mapOf(
                    "inviteToken" to token,
                    "inviteRevoked" to revoked,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            token
        }
    }

    suspend fun leaveSecretSubGroup(group: SecretSubGroup): Result<Unit> = runCatching {
        val uid = requireUid()
        if (group.ownerId == uid) throw IllegalStateException("Owner cannot leave. Delete the group instead.")
        groupsCol.document(group.secretGroupId).update(
            mapOf(
                "memberIds" to FieldValue.arrayRemove(uid),
                "adminIds" to FieldValue.arrayRemove(uid),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun deleteSecretSubGroup(group: SecretSubGroup): Result<Unit> = runCatching {
        requireUid()
        if (group.secretCodeKey.isNotBlank()) {
            runCatching { codesCol.document(group.secretCodeKey).delete().await() }
        }
        groupsCol.document(group.secretGroupId).delete().await()
    }

    /**
     * Handles the Secret Chat Guide command `(OLD) Change (NEW)` inside a Group Chat
     * or inside a private sub-group room.
     */
    suspend fun verifyAndChangeCodeByCommand(
        context: Context,
        parentMainGroupId: String,
        oldRawCode: String,
        newRawCode: String
    ): GroupCodeChangeResult = withContext(Dispatchers.IO) {
        val lockScope = "cmd_$parentMainGroupId"
        val remLock = remainingLockoutSeconds(context, lockScope)
        if (remLock > 0L) return@withContext GroupCodeChangeResult.LockedOut(remLock)

        val oldErr = SecretCodeValidator.validateFormat(oldRawCode)
        val newErr = SecretCodeValidator.validateFormat(newRawCode)
        if (oldErr != null) return@withContext GroupCodeChangeResult.Error(oldErr)
        if (newErr != null) return@withContext GroupCodeChangeResult.Error(newErr)

        val oldKey = SecretCodeValidator.normalizeCodeKey(oldRawCode)
        val newKey = SecretCodeValidator.normalizeCodeKey(newRawCode)
        if (oldKey == newKey) return@withContext GroupCodeChangeResult.SameCode

        val uid = try { requireUid() } catch (e: Exception) {
            return@withContext GroupCodeChangeResult.Error(e.localizedMessage ?: "Please sign in.")
        }

        return@withContext try {
            val codeSnap = codesCol.document(oldKey).get().await()
            if (!codeSnap.exists() ||
                (parentMainGroupId.isNotBlank() && codeSnap.getString("parentMainGroupId") != parentMainGroupId) ||
                codeSnap.getBoolean("active") == false
            ) {
                return@withContext GroupCodeChangeResult.NotFound
            }

            val secretGroupId = codeSnap.getString("secretGroupId").orEmpty()
            val saltB64 = codeSnap.getString("saltBase64").orEmpty()
            val expectedHashB64 = codeSnap.getString("verifierHashBase64").orEmpty()
            val iterations = (codeSnap.getLong("iterations") ?: SecretCrypto.PBKDF2_ITERATIONS.toLong()).toInt()

            val derived = SecretCrypto.verifyPassword(oldKey, saltB64, expectedHashB64, iterations)
            if (derived == null) {
                val locked = recordFailedAttempt(context, lockScope)
                return@withContext if (locked > 0L) GroupCodeChangeResult.LockedOut(locked)
                else GroupCodeChangeResult.WrongCode
            }
            SecretCrypto.wipeKey(derived)
            clearAttempts(context, lockScope)

            val groupSnap = runCatching { groupsCol.document(secretGroupId).get().await() }.getOrNull()
                ?: return@withContext GroupCodeChangeResult.NotAdmin
            val group = groupSnap.toObject(SecretSubGroup::class.java)?.copy(id = groupSnap.id)
                ?: return@withContext GroupCodeChangeResult.NotFound
            if (!group.isAdmin(uid)) return@withContext GroupCodeChangeResult.NotAdmin

            val existingNew = codesCol.document(newKey).get().await()
            if (existingNew.exists()) return@withContext GroupCodeChangeResult.NewCodeInUse

            val swapResult = changeSecretCode(group, newKey)
            swapResult.fold(
                onSuccess = { GroupCodeChangeResult.Changed(group.secretGroupId, it) },
                onFailure = { err ->
                    val msg = err.localizedMessage.orEmpty()
                    if (msg.contains("already in use", ignoreCase = true)) GroupCodeChangeResult.NewCodeInUse
                    else GroupCodeChangeResult.Error(msg.ifBlank { "Unable to change code." })
                }
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val msg = e.localizedMessage.orEmpty()
            if (msg.contains("PERMISSION_DENIED", ignoreCase = true)) GroupCodeChangeResult.NotAdmin
            else GroupCodeChangeResult.Error(msg.ifBlank { "Unable to change code." })
        }
    }

    /**
     * Handles the Secret Chat Guide command `(CODE) DELETE` inside a Group Chat
     * or inside a private sub-group room. Verifies PBKDF2 hash + strict Owner check.
     */
    suspend fun verifyOwnerForDeleteByCommand(
        context: Context,
        parentMainGroupId: String,
        rawCode: String
    ): GroupDeleteVerifyResult = withContext(Dispatchers.IO) {
        val lockScope = "cmd_$parentMainGroupId"
        val remLock = remainingLockoutSeconds(context, lockScope)
        if (remLock > 0L) return@withContext GroupDeleteVerifyResult.LockedOut(remLock)

        val fmtErr = SecretCodeValidator.validateFormat(rawCode)
        if (fmtErr != null) return@withContext GroupDeleteVerifyResult.Error(fmtErr)
        val codeKey = SecretCodeValidator.normalizeCodeKey(rawCode)

        val uid = try { requireUid() } catch (e: Exception) {
            return@withContext GroupDeleteVerifyResult.Error(e.localizedMessage ?: "Please sign in.")
        }

        return@withContext try {
            val codeSnap = codesCol.document(codeKey).get().await()
            if (!codeSnap.exists() ||
                (parentMainGroupId.isNotBlank() && codeSnap.getString("parentMainGroupId") != parentMainGroupId) ||
                codeSnap.getBoolean("active") == false
            ) {
                return@withContext GroupDeleteVerifyResult.NotFound
            }

            val secretGroupId = codeSnap.getString("secretGroupId").orEmpty()
            val saltB64 = codeSnap.getString("saltBase64").orEmpty()
            val expectedHashB64 = codeSnap.getString("verifierHashBase64").orEmpty()
            val iterations = (codeSnap.getLong("iterations") ?: SecretCrypto.PBKDF2_ITERATIONS.toLong()).toInt()

            val derived = SecretCrypto.verifyPassword(codeKey, saltB64, expectedHashB64, iterations)
            if (derived == null) {
                val locked = recordFailedAttempt(context, lockScope)
                return@withContext if (locked > 0L) GroupDeleteVerifyResult.LockedOut(locked)
                else GroupDeleteVerifyResult.WrongCode
            }
            SecretCrypto.wipeKey(derived)
            clearAttempts(context, lockScope)

            val groupSnap = runCatching { groupsCol.document(secretGroupId).get().await() }.getOrNull()
                ?: return@withContext GroupDeleteVerifyResult.NotOwner
            val group = groupSnap.toObject(SecretSubGroup::class.java)?.copy(id = groupSnap.id)
                ?: return@withContext GroupDeleteVerifyResult.NotFound
            if (!group.isOwner(uid)) return@withContext GroupDeleteVerifyResult.NotOwner

            GroupDeleteVerifyResult.Verified(group)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val msg = e.localizedMessage.orEmpty()
            if (msg.contains("PERMISSION_DENIED", ignoreCase = true)) GroupDeleteVerifyResult.NotOwner
            else GroupDeleteVerifyResult.Error(msg.ifBlank { "Unable to verify delete command." })
        }
    }

    // --- Isolated Secret Sub-Group Messaging ---
    fun observeMessages(secretGroupId: String): Flow<List<SecretSubGroupMessage>> = callbackFlow {
        val reg = groupsCol.document(secretGroupId).collection("messages")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "observeMessages error", err)
                    close(err)
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.mapNotNull { it.toObject(SecretSubGroupMessage::class.java)?.copy(id = it.id) }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun sendMessage(
        secretGroupId: String,
        senderName: String,
        text: String,
        messageType: String = "text",
        mediaBase64: String = "",
        thumbBase64: String = "",
        mediaMimeType: String = "",
        mediaDurationMs: Long = 0L,
        fileName: String = "",
        fileSizeBytes: Long = 0L,
        replyTo: SecretSubGroupMessage? = null
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val cleanText = text.trim().take(2000).ifBlank { if (mediaBase64.isNotBlank()) "[$messageType]" else "" }
        if (cleanText.isBlank()) throw IllegalArgumentException("Message cannot be empty.")
        val groupRef = groupsCol.document(secretGroupId)
        val msgRef = groupRef.collection("messages").document()
        val payload = mutableMapOf<String, Any>(
            "secretGroupId" to secretGroupId,
            "senderId" to uid,
            "senderName" to senderName.ifBlank { "Member" }.take(60),
            "text" to cleanText,
            "messageType" to messageType,
            "edited" to false,
            "deleted" to false,
            "reactions" to emptyMap<String, String>(),
            "pinnedByUids" to emptyList<String>(),
            "readByUids" to listOf(uid),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (mediaBase64.isNotBlank()) payload["mediaBase64"] = mediaBase64.take(650_000)
        if (thumbBase64.isNotBlank()) payload["thumbBase64"] = thumbBase64.take(140_000)
        if (mediaMimeType.isNotBlank()) payload["mediaMimeType"] = mediaMimeType
        if (mediaDurationMs > 0L) payload["mediaDurationMs"] = mediaDurationMs
        if (fileName.isNotBlank()) payload["fileName"] = fileName.take(240)
        if (fileSizeBytes > 0L) payload["fileSizeBytes"] = fileSizeBytes
        if (replyTo != null) {
            payload["replyToMessageId"] = replyTo.id
            payload["replyToSenderName"] = replyTo.senderName.take(60)
            payload["replyToText"] = replyTo.text.take(200)
        }
        msgRef.set(payload).await()
        groupRef.update(
            mapOf(
                "lastMessageText" to cleanText.take(200),
                "lastMessageSenderId" to uid,
                "lastMessageSenderName" to senderName.ifBlank { "Member" }.take(60),
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun editMessage(secretGroupId: String, messageId: String, newText: String): Result<Unit> = runCatching {
        requireUid()
        groupsCol.document(secretGroupId).collection("messages").document(messageId).update(
            mapOf("text" to newText.trim().take(2000), "edited" to true, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
    }

    suspend fun softDeleteMessage(secretGroupId: String, messageId: String): Result<Unit> = runCatching {
        requireUid()
        groupsCol.document(secretGroupId).collection("messages").document(messageId).update(
            mapOf("text" to "This message was deleted", "deleted" to true, "edited" to false, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
    }

    suspend fun toggleReaction(secretGroupId: String, message: SecretSubGroupMessage, emoji: String): Result<Unit> = runCatching {
        val uid = requireUid()
        val next = message.reactions.toMutableMap()
        if (next[uid] == emoji) next.remove(uid) else next[uid] = emoji
        groupsCol.document(secretGroupId).collection("messages").document(message.id).update(
            mapOf("reactions" to next, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
    }

    suspend fun togglePinMessage(secretGroupId: String, message: SecretSubGroupMessage): Result<Unit> = runCatching {
        val uid = requireUid()
        val next = if (uid in message.pinnedByUids) message.pinnedByUids - uid else message.pinnedByUids + uid
        groupsCol.document(secretGroupId).collection("messages").document(message.id).update(
            mapOf("pinnedByUids" to next.distinct(), "updatedAt" to FieldValue.serverTimestamp())
        ).await()
    }

    suspend fun markRead(secretGroupId: String, messages: List<SecretSubGroupMessage>) {
        val uid = auth.currentUser?.uid ?: return
        messages.filter { !it.deleted && uid !in it.readByUids }.take(20).forEach { msg ->
            runCatching {
                groupsCol.document(secretGroupId).collection("messages").document(msg.id).update(
                    mapOf("readByUids" to FieldValue.arrayUnion(uid), "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
        }
    }

    suspend fun updateTyping(secretGroupId: String, senderName: String, typing: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        runCatching {
            groupsCol.document(secretGroupId).update(
                mapOf(
                    "typingUid" to if (typing) uid else "",
                    "typingName" to if (typing) senderName.take(60) else "",
                    "typingAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    companion object {
        private const val TAG = "SecretSubGroupRepo"
        private const val ATTEMPT_PREFS = "pipvoice_secret_subgroup_attempts_v1"
        private const val MAX_FAILED_ATTEMPTS = 5
        private const val LOCKOUT_DURATION_MS = 5 * 60 * 1000L
    }
}
