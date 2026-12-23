package com.example

import com.example.secret.SecretCrypto
import com.example.secretsubgroup.CodeAvailabilityResult
import com.example.secretsubgroup.SecretCodeValidator
import com.example.secretsubgroup.SecretGroupJoinOutcome
import com.example.secretsubgroup.SecretGroupJoinRequest
import com.example.secretsubgroup.SecretSubGroup
import com.example.secretsubgroup.SecretSubGroupMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Comprehensive verification of the Multiple Secret Sub-Groups system inside a 10-member Main Group:
 * - HOT (HOT786, 4 members, Mode A Direct Join)
 * - VIP (VIP258, 3 members, Mode B Admin Approval Required)
 * - PRIVATE (PRIVATE369, 5 members, Mode A Direct Join)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecretSubGroupSystemTest {

    /**
     * In-memory model of the zero-trust Firestore registry, sub-groups, join requests, and messages
     * mirroring `/firestore.rules` semantics exactly.
     */
    private class InMemorySecretVault(private val mainGroupId: String, val mainGroupMembers: Set<String>) {
        private data class CodeEntry(
            val codeKey: String,
            val secretGroupId: String,
            val saltB64: String,
            val verifierHashB64: String,
            val iterations: Int,
            val joinApprovalRequired: Boolean
        )

        private val codes = mutableMapOf<String, CodeEntry>()
        private val groups = mutableMapOf<String, SecretSubGroup>()
        private val requests = mutableMapOf<String, MutableMap<String, SecretGroupJoinRequest>>()
        private val messages = mutableMapOf<String, MutableList<SecretSubGroupMessage>>()

        fun checkAvailability(rawCode: String): CodeAvailabilityResult {
            val err = SecretCodeValidator.validateFormat(rawCode)
            if (err != null) return CodeAvailabilityResult.Invalid(err)
            val key = SecretCodeValidator.normalizeCodeKey(rawCode)
            return if (key in codes) CodeAvailabilityResult.AlreadyInUse else CodeAvailabilityResult.Available
        }

        fun create(
            actorUid: String,
            id: String,
            name: String,
            rawCode: String,
            selectedMembers: List<String>,
            selectedAdmins: List<String>,
            joinApprovalRequired: Boolean
        ): Result<SecretSubGroup> {
            if (actorUid !in mainGroupMembers) return Result.failure(SecurityException("Not a Main Group member"))
            val key = SecretCodeValidator.normalizeCodeKey(rawCode)
            if (key in codes) return Result.failure(IllegalStateException(CodeAvailabilityResult.AlreadyInUse.statusMessage()))

            val salt = SecretCrypto.generateSalt()
            val saltB64 = SecretCrypto.toBase64(salt)
            val derived = SecretCrypto.derivePasswordKey(key, salt, SecretCrypto.PBKDF2_ITERATIONS)
            val hashB64 = SecretCrypto.toBase64(SecretCrypto.computeVerifierHash(derived))
            SecretCrypto.wipeKey(derived)

            val memberIds = (selectedMembers + actorUid).distinct()
            val adminIds = (selectedAdmins + actorUid).filter { it in memberIds }.distinct()
            val sg = SecretSubGroup(
                id = id,
                secretGroupId = id,
                parentMainGroupId = mainGroupId,
                groupName = name,
                ownerId = actorUid,
                adminIds = adminIds,
                memberIds = memberIds,
                secretCodeKey = key,
                secretCodeSaltBase64 = saltB64,
                secretCodeHashBase64 = hashB64,
                secretCodeIterations = SecretCrypto.PBKDF2_ITERATIONS,
                joinApprovalRequired = joinApprovalRequired
            )
            codes[key] = CodeEntry(key, id, saltB64, hashB64, SecretCrypto.PBKDF2_ITERATIONS, joinApprovalRequired)
            groups[id] = sg
            requests[id] = mutableMapOf()
            messages[id] = mutableListOf()
            return Result.success(sg)
        }

        fun readGroup(actorUid: String, secretGroupId: String): SecretSubGroup? {
            val sg = groups[secretGroupId] ?: return null
            // Mirrors Firestore rule: strictly members/admins/owner only (Main Group Admin has NO access!)
            return if (sg.isMember(actorUid)) sg else null
        }

        fun readMessages(actorUid: String, secretGroupId: String): List<SecretSubGroupMessage>? {
            readGroup(actorUid, secretGroupId) ?: return null
            return messages[secretGroupId]?.toList().orEmpty()
        }

        fun sendMessage(actorUid: String, secretGroupId: String, text: String): Boolean {
            readGroup(actorUid, secretGroupId) ?: return false
            messages[secretGroupId]?.add(
                SecretSubGroupMessage(
                    id = "m_${messages[secretGroupId]!!.size + 1}",
                    secretGroupId = secretGroupId,
                    senderId = actorUid,
                    text = text
                )
            )
            return true
        }

        fun joinByCode(actorUid: String, rawCode: String): SecretGroupJoinOutcome {
            if (actorUid !in mainGroupMembers) return SecretGroupJoinOutcome.Error("Not a Main Group member")
            val key = SecretCodeValidator.normalizeCodeKey(rawCode)
            val entry = codes[key] ?: return SecretGroupJoinOutcome.NotFound
            val derived = SecretCrypto.verifyPassword(key, entry.saltB64, entry.verifierHashB64, entry.iterations)
                ?: return SecretGroupJoinOutcome.WrongCode
            SecretCrypto.wipeKey(derived)

            val sg = groups[entry.secretGroupId] ?: return SecretGroupJoinOutcome.NotFound
            if (actorUid in sg.bannedIds) return SecretGroupJoinOutcome.Banned
            if (actorUid in sg.memberIds) return SecretGroupJoinOutcome.AlreadyMember(sg.secretGroupId)

            return if (entry.joinApprovalRequired) {
                requests[sg.secretGroupId]!![actorUid] = SecretGroupJoinRequest(
                    id = actorUid,
                    requesterUid = actorUid,
                    requesterName = actorUid,
                    parentMainGroupId = mainGroupId,
                    secretGroupId = sg.secretGroupId,
                    status = "pending",
                    codeKey = key,
                    verifiedCodeHash = entry.verifierHashB64
                )
                SecretGroupJoinOutcome.ApprovalRequested(sg.secretGroupId)
            } else {
                groups[sg.secretGroupId] = sg.copy(memberIds = sg.memberIds + actorUid)
                SecretGroupJoinOutcome.JoinedDirectly(sg.secretGroupId)
            }
        }

        fun approveRequest(adminUid: String, secretGroupId: String, requesterUid: String): Boolean {
            val sg = groups[secretGroupId] ?: return false
            if (!sg.isAdmin(adminUid)) return false
            val req = requests[secretGroupId]?.get(requesterUid) ?: return false
            if (req.status != "pending") return false
            groups[secretGroupId] = sg.copy(memberIds = (sg.memberIds + requesterUid).distinct())
            requests[secretGroupId]!![requesterUid] = req.copy(status = "approved")
            return true
        }

        fun changeCode(adminUid: String, secretGroupId: String, newRawCode: String): Result<String> {
            val sg = groups[secretGroupId] ?: return Result.failure(IllegalArgumentException("Missing"))
            if (!sg.isAdmin(adminUid)) return Result.failure(SecurityException("Not admin"))
            val newKey = SecretCodeValidator.normalizeCodeKey(newRawCode)
            if (newKey in codes) return Result.failure(IllegalStateException(CodeAvailabilityResult.AlreadyInUse.statusMessage()))

            val salt = SecretCrypto.generateSalt()
            val saltB64 = SecretCrypto.toBase64(salt)
            val derived = SecretCrypto.derivePasswordKey(newKey, salt, SecretCrypto.PBKDF2_ITERATIONS)
            val hashB64 = SecretCrypto.toBase64(SecretCrypto.computeVerifierHash(derived))
            SecretCrypto.wipeKey(derived)

            codes.remove(sg.secretCodeKey)
            codes[newKey] = CodeEntry(newKey, secretGroupId, saltB64, hashB64, SecretCrypto.PBKDF2_ITERATIONS, sg.joinApprovalRequired)
            groups[secretGroupId] = sg.copy(
                secretCodeKey = newKey,
                secretCodeSaltBase64 = saltB64,
                secretCodeHashBase64 = hashB64
            )
            return Result.success(newKey)
        }

        fun removeMember(adminUid: String, secretGroupId: String, targetUid: String): Boolean {
            val sg = groups[secretGroupId] ?: return false
            if (!sg.isAdmin(adminUid) || sg.isOwner(targetUid)) return false
            groups[secretGroupId] = sg.copy(
                memberIds = sg.memberIds - targetUid,
                adminIds = sg.adminIds - targetUid
            )
            return true
        }

        fun banMember(adminUid: String, secretGroupId: String, targetUid: String): Boolean {
            val sg = groups[secretGroupId] ?: return false
            if (!sg.isAdmin(adminUid) || sg.isOwner(targetUid)) return false
            groups[secretGroupId] = sg.copy(
                memberIds = sg.memberIds - targetUid,
                adminIds = sg.adminIds - targetUid,
                bannedIds = (sg.bannedIds + targetUid).distinct()
            )
            return true
        }

        fun myVisibleGroups(actorUid: String): List<SecretSubGroup> =
            groups.values.filter { it.isMember(actorUid) }
    }

    @Test
    fun tenMemberMainGroup_multipleIndependentSecretGroups_fullSecurityLifecycle() {
        // 10-member Main Group (u1 is Main Group Admin)
        val mainMembers = (1..10).map { "u$it" }.toSet()
        val vault = InMemorySecretVault("main_group_10", mainMembers)

        // 1. Live availability strings match specification exactly
        assertEquals(CodeAvailabilityResult.Available, vault.checkAvailability("HOT786"))
        assertEquals("Secret Code Available.", vault.checkAvailability("HOT786").statusMessage())

        // Create HOT (4 members: u2 owner/admin, u3, u4, u5) — Mode A Direct Join
        val hot = vault.create(
            actorUid = "u2",
            id = "sg_hot",
            name = "HOT",
            rawCode = "HOT786",
            selectedMembers = listOf("u3", "u4", "u5"),
            selectedAdmins = emptyList(),
            joinApprovalRequired = false
        ).getOrThrow()
        assertEquals(4, hot.memberIds.size)
        // Verifier hash must NEVER equal plaintext Secret Code
        assertNotEquals("HOT786", hot.secretCodeHashBase64)
        assertFalse(hot.secretCodeHashBase64.contains("HOT786", ignoreCase = true))

        // Create VIP (3 members: u6 owner/admin, u7, u8) — Mode B Approval Required
        val vip = vault.create(
            actorUid = "u6",
            id = "sg_vip",
            name = "VIP",
            rawCode = "VIP258",
            selectedMembers = listOf("u7", "u8"),
            selectedAdmins = emptyList(),
            joinApprovalRequired = true
        ).getOrThrow()
        assertEquals(3, vip.memberIds.size)

        // Create PRIVATE (5 members: u9 owner/admin, u3, u6, u10, u4) — Mode A Direct Join
        val priv = vault.create(
            actorUid = "u9",
            id = "sg_private",
            name = "PRIVATE",
            rawCode = "PRIVATE369",
            selectedMembers = listOf("u3", "u6", "u10", "u4"),
            selectedAdmins = listOf("u3"),
            joinApprovalRequired = false
        ).getOrThrow()
        assertEquals(5, priv.memberIds.size)

        // 2. Duplicate Secret Code rejection (case-insensitive)
        assertEquals(CodeAvailabilityResult.AlreadyInUse, vault.checkAvailability("hot786"))
        assertEquals(
            "This Secret Code is already in use. Please choose another code.",
            vault.checkAvailability("hot786").statusMessage()
        )
        assertTrue(
            vault.create("u10", "sg_dup", "Dup", "hot786", emptyList(), emptyList(), true).isFailure
        )
        assertTrue(
            vault.create("u10", "sg_dup2", "Dup2", "Vip258", emptyList(), emptyList(), false).isFailure
        )

        // 3. Strict privacy: Main Group Admin (u1) sees ZERO secret sub-groups
        assertTrue(vault.myVisibleGroups("u1").isEmpty())
        assertNull(vault.readGroup("u1", "sg_hot"))
        assertNull(vault.readGroup("u1", "sg_vip"))
        assertNull(vault.readGroup("u1", "sg_private"))
        assertFalse(vault.sendMessage("u1", "sg_hot", "spy attempt"))

        // 4. Multi-group membership & cross-group isolation
        // u3 is in HOT and PRIVATE (NOT VIP)
        assertEquals(setOf("sg_hot", "sg_private"), vault.myVisibleGroups("u3").map { it.secretGroupId }.toSet())
        assertNull(vault.readGroup("u3", "sg_vip"))
        // u6 is in VIP and PRIVATE (NOT HOT)
        assertEquals(setOf("sg_vip", "sg_private"), vault.myVisibleGroups("u6").map { it.secretGroupId }.toSet())
        assertNull(vault.readGroup("u6", "sg_hot"))

        // 5. Independent Admin control: HOT admin (u2) CANNOT remove/change VIP (u6)
        assertFalse(vault.removeMember("u2", "sg_vip", "u7"))
        assertTrue(vault.changeCode("u2", "sg_vip", "HACK999").isFailure)

        // 6. Message isolation
        assertTrue(vault.sendMessage("u2", "sg_hot", "HOT secret msg"))
        assertTrue(vault.sendMessage("u6", "sg_vip", "VIP secret msg"))
        assertTrue(vault.sendMessage("u9", "sg_private", "PRIVATE secret msg"))
        assertEquals(listOf("HOT secret msg"), vault.readMessages("u4", "sg_hot")?.map { it.text })
        assertNull(vault.readMessages("u4", "sg_vip"))
        assertEquals(listOf("PRIVATE secret msg"), vault.readMessages("u4", "sg_private")?.map { it.text })

        // 7. Mode A Direct Join (u10 joins HOT with lowercase code)
        assertEquals(
            SecretGroupJoinOutcome.JoinedDirectly("sg_hot"),
            vault.joinByCode("u10", "hot786")
        )
        assertNotNull(vault.readGroup("u10", "sg_hot"))

        // 8. Mode B Approval Required (u10 requests VIP -> stays blind until u6 approves)
        assertEquals(
            SecretGroupJoinOutcome.ApprovalRequested("sg_vip"),
            vault.joinByCode("u10", "VIP258")
        )
        assertNull("Unapproved user MUST NOT see VIP", vault.readGroup("u10", "sg_vip"))
        assertNull("Unapproved user MUST NOT read VIP messages", vault.readMessages("u10", "sg_vip"))
        // Non-admin (u7) CANNOT approve
        assertFalse(vault.approveRequest("u7", "sg_vip", "u10"))
        // VIP admin (u6) approves -> u10 gains access immediately
        assertTrue(vault.approveRequest("u6", "sg_vip", "u10"))
        assertNotNull(vault.readGroup("u10", "sg_vip"))

        // 9. Secret Code Change invalidates OLD code immediately
        assertTrue(vault.changeCode("u2", "sg_hot", "HOT999").isSuccess)
        assertEquals(SecretGroupJoinOutcome.NotFound, vault.joinByCode("u1", "HOT786"))
        assertEquals(CodeAvailabilityResult.Available, vault.checkAvailability("HOT786"))
        assertEquals(CodeAvailabilityResult.AlreadyInUse, vault.checkAvailability("HOT999"))

        // 10. Remove & Ban instant access revocation
        assertTrue(vault.banMember("u2", "sg_hot", "u5"))
        assertNull("Banned user loses read access immediately", vault.readGroup("u5", "sg_hot"))
        assertFalse("Banned user cannot send messages", vault.sendMessage("u5", "sg_hot", "after ban"))
        assertEquals(SecretGroupJoinOutcome.Banned, vault.joinByCode("u5", "HOT999"))
    }

    @Test
    fun secretCodeValidator_normalizesAndDetectsCandidates() {
        assertEquals("VIP258", SecretCodeValidator.normalizeCodeKey("  vip258 "))
        assertTrue(SecretCodeValidator.looksLikeSecretCodeCandidate("HOT786"))
        assertTrue(SecretCodeValidator.looksLikeSecretCodeCandidate("private369"))
        assertFalse(SecretCodeValidator.looksLikeSecretCodeCandidate("hello everyone how are you"))
        assertFalse(SecretCodeValidator.looksLikeSecretCodeCandidate("hi"))
        assertNotNull(SecretCodeValidator.validateFormat("ab"))
        assertNull(SecretCodeValidator.validateFormat("VIP_258"))

        // All 4 Secret Chat Guide commands (digits & alphanumeric)
        assertEquals(
            com.example.secretsubgroup.GroupSecretCommand.Confirm("4826"),
            SecretCodeValidator.parseCommand("(4826) CONFIRM")
        )
        assertEquals(
            com.example.secretsubgroup.GroupSecretCommand.CodeCandidate("4826"),
            SecretCodeValidator.parseCommand("4826")
        )
        assertEquals(
            com.example.secretsubgroup.GroupSecretCommand.ChangeCode("4826", "7391"),
            SecretCodeValidator.parseCommand("(4826) Change (7391)")
        )
        assertEquals(
            com.example.secretsubgroup.GroupSecretCommand.ChangeCode("HOT786", "HOT999"),
            SecretCodeValidator.parseCommand("(hot786) CHANGE (hot999)")
        )
        assertEquals(
            com.example.secretsubgroup.GroupSecretCommand.Delete("4826"),
            SecretCodeValidator.parseCommand("(4826) DELETE")
        )
        assertEquals(
            com.example.secretsubgroup.GroupSecretCommand.Delete("VIP258"),
            SecretCodeValidator.parseCommand("(vip258) DELETE")
        )
        assertNull("Lowercase delete MUST be rejected", SecretCodeValidator.parseCommand("(4826) delete"))
        assertNull("Lowercase confirm MUST be rejected", SecretCodeValidator.parseCommand("(HOT786) confirm"))
        assertNull("Missing parens MUST be rejected", SecretCodeValidator.parseConfirmCommand("HOT786 CONFIRM"))
        assertNull("Too-short code MUST be rejected", SecretCodeValidator.parseConfirmCommand("(ab) CONFIRM"))
        assertNull("Normal chat MUST NOT trigger", SecretCodeValidator.parseConfirmCommand("See you tomorrow CONFIRM"))
        assertNull("Normal chat MUST NOT trigger", SecretCodeValidator.parseCommand("See you tomorrow"))
    }
}
