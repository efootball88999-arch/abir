package com.example.auth

import com.example.data.BartaRepository
import com.example.model.UserProfile
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Validated new-account registration details held temporarily in memory while the user
 * completes Firebase Authentication (Mobile/Password or Google Sign-In).
 * Never holds or persists passwords.
 */
data class PendingAccountRegistration(
    val firstName: String = "",
    val lastName: String = "",
    val fullName: String,
    val requestedHandle: String,
    val countryCode: String,
    val phoneNumber: String,
    val emailHint: String,
    val dateOfBirth: String,
    val gender: String,
    val about: String,
    val photoBase64: String? = null,
    val acceptedTerms: Boolean = true
)

/**
 * Extended account details stored in owner-isolated `users/{uid}/settings/account_registration`
 * and displayed/editable in ProfileScreen.
 */
data class AccountRegistrationDetails(
    val firstName: String = "",
    val lastName: String = "",
    val fullName: String = "",
    val requestedHandle: String = "",
    val countryCode: String = "+880",
    val phoneNumber: String = "",
    val emailHint: String = "",
    val dateOfBirth: String = "",
    val gender: String = "",
    val about: String = ""
)

object PendingRegistrationStore {
    private const val SETTINGS_DOC_ID = "account_registration"

    @Volatile
    private var pending: PendingAccountRegistration? = null

    fun save(draft: PendingAccountRegistration) {
        pending = draft
    }

    fun clear() {
        pending = null
    }

    /**
     * Applies any pending Create Account details to the authenticated user's Firestore profile,
     * public handle (if requested handle is available), and owner-isolated account_registration
     * settings doc, then clears the in-memory draft.
     */
    suspend fun applyIfPresent(
        firestore: FirebaseFirestore,
        uid: String,
        repository: BartaRepository
    ) {
        val draft = pending ?: return
        pending = null
        try {
            val userRef = firestore.collection("users").document(uid)
            val snap = userRef.get().await()
            val profile = snap.toObject(UserProfile::class.java)
            var effectiveHandle = profile?.handle.orEmpty()

            if (profile != null && profile.userId.isNotBlank()) {
                val safeName = draft.fullName.trim()
                    .ifBlank { "${draft.firstName} ${draft.lastName}".trim() }
                    .ifBlank { profile.displayName }
                    .take(60)
                val safeAbout = draft.about.trim().ifBlank { profile.about }.take(140)
                val safeEmail = draft.emailHint.trim().take(120)
                val safePhoto = draft.photoBase64?.takeIf { it.isNotBlank() }?.take(115_000)

                // Try claiming the requested handle if it's valid and unoccupied
                val desiredHandle = draft.requestedHandle.trim().lowercase()
                if (desiredHandle.length in 3..40 &&
                    desiredHandle.matches(Regex("^[a-z0-9_]+$")) &&
                    desiredHandle != profile.handle
                ) {
                    runCatching {
                        val desiredRef = firestore.collection("handles").document(desiredHandle)
                        val desiredSnap = desiredRef.get().await()
                        if (!desiredSnap.exists()) {
                            val handlePayload = mutableMapOf<String, Any>(
                                "userId" to uid,
                                "handle" to desiredHandle,
                                "displayName" to safeName,
                                "about" to safeAbout,
                                "avatarColorHex" to profile.avatarColorHex.ifBlank { "#4F46E5" }.take(16),
                                "lastSeenAt" to FieldValue.serverTimestamp(),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                            if (safePhoto != null) {
                                handlePayload["photoBase64"] = safePhoto
                            }
                            desiredRef.set(handlePayload).await()
                            userRef.update(
                                mapOf(
                                    "handle" to desiredHandle,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                            if (profile.handle.isNotBlank()) {
                                runCatching {
                                    firestore.collection("handles").document(profile.handle).delete().await()
                                }
                            }
                            effectiveHandle = desiredHandle
                        }
                    }
                }

                repository.updateProfile(
                    currentProfile = profile.copy(handle = effectiveHandle),
                    newName = safeName,
                    newAbout = safeAbout,
                    newPhotoBase64 = safePhoto
                )

                if (safeEmail.isNotBlank() && profile.email.isBlank()) {
                    runCatching {
                        userRef.update(
                            mapOf(
                                "email" to safeEmail,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }

            val fullPhone = buildFormattedPhone(draft.countryCode, draft.phoneNumber)
            val registrationPayload = mapOf(
                "ownerId" to uid,
                "firstName" to draft.firstName.trim().take(30),
                "lastName" to draft.lastName.trim().take(30),
                "fullName" to draft.fullName.trim().take(60),
                "requestedHandle" to effectiveHandle.ifBlank { draft.requestedHandle.trim().lowercase() }.take(40),
                "countryCode" to draft.countryCode.trim().take(8),
                "phoneNumber" to fullPhone.take(24),
                "emailHint" to draft.emailHint.trim().take(120),
                "dateOfBirth" to draft.dateOfBirth.trim().take(20),
                "gender" to draft.gender.trim().take(32),
                "about" to draft.about.trim().take(140),
                "acceptedTerms" to draft.acceptedTerms,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            firestore.collection("users").document(uid)
                .collection("settings").document(SETTINGS_DOC_ID)
                .set(registrationPayload, SetOptions.merge())
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Keep sign-in usable even if optional registration sync fails transiently
        }
    }

    suspend fun loadAccountDetails(
        firestore: FirebaseFirestore,
        uid: String
    ): AccountRegistrationDetails? {
        if (uid.isBlank()) return null
        return try {
            val snap = firestore.collection("users").document(uid)
                .collection("settings").document(SETTINGS_DOC_ID)
                .get()
                .await()
            if (!snap.exists()) return null
            AccountRegistrationDetails(
                firstName = snap.getString("firstName").orEmpty(),
                lastName = snap.getString("lastName").orEmpty(),
                fullName = snap.getString("fullName").orEmpty(),
                requestedHandle = snap.getString("requestedHandle").orEmpty(),
                countryCode = snap.getString("countryCode").orEmpty().ifBlank { "+880" },
                phoneNumber = snap.getString("phoneNumber").orEmpty(),
                emailHint = snap.getString("emailHint").orEmpty(),
                dateOfBirth = snap.getString("dateOfBirth").orEmpty(),
                gender = snap.getString("gender").orEmpty(),
                about = snap.getString("about").orEmpty()
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveAccountDetails(
        firestore: FirebaseFirestore,
        uid: String,
        details: AccountRegistrationDetails
    ): Result<Unit> = try {
        val payload = mapOf(
            "ownerId" to uid,
            "firstName" to details.firstName.trim().take(30),
            "lastName" to details.lastName.trim().take(30),
            "fullName" to details.fullName.trim()
                .ifBlank { "${details.firstName} ${details.lastName}".trim() }
                .take(60),
            "countryCode" to details.countryCode.trim().take(8),
            "phoneNumber" to details.phoneNumber.trim().take(24),
            "emailHint" to details.emailHint.trim().take(120),
            "dateOfBirth" to details.dateOfBirth.trim().take(20),
            "gender" to details.gender.trim().take(32),
            "about" to details.about.trim().take(140),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        firestore.collection("users").document(uid)
            .collection("settings").document(SETTINGS_DOC_ID)
            .set(payload, SetOptions.merge())
            .await()
        if (details.emailHint.isNotBlank()) {
            runCatching {
                firestore.collection("users").document(uid).update(
                    mapOf(
                        "email" to details.emailHint.trim().take(120),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun buildFormattedPhone(countryCode: String, rawPhone: String): String {
        val digits = rawPhone.filter { it.isDigit() }
        if (digits.isBlank()) return ""
        val cc = countryCode.trim().ifBlank { "+880" }
        val normalized = PhonePasswordAuthHelper.normalizePhoneDigits(cc, digits)
        return "+$normalized"
    }
}
