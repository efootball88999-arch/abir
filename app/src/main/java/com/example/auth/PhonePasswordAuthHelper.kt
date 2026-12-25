package com.example.auth

import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

private const val SYNTHETIC_PHONE_DOMAIN = "@phone.pipvoice.app"

/**
 * Maps either a Mobile Number (with country code) or an Email address to a canonical
 * Firebase Auth identifier so Mobile Number + Password accounts work securely through
 * Firebase Authentication's server-side Email/Password provider.
 *
 * Passwords are sent directly to Firebase Auth over TLS and are never stored in the app or Firestore.
 */
object PhonePasswordAuthHelper {

    fun isSyntheticPhoneEmail(email: String?): Boolean =
        email?.endsWith(SYNTHETIC_PHONE_DOMAIN, ignoreCase = true) == true

    /**
     * Normalizes a mobile number + country dial code to a consistent E.164-like digits key.
     * Example: ("+880", "01712-345678") -> "8801712345678"
     */
    fun normalizePhoneDigits(countryCode: String, rawPhone: String): String {
        val ccDigits = countryCode.filter { it.isDigit() }
        var localDigits = rawPhone.trim().filter { it.isDigit() }
        if (rawPhone.trim().startsWith("+")) {
            return localDigits
        }
        // Strip leading trunk '0' when combining with common dial codes (e.g. BD +880 017... -> 88017...)
        if (localDigits.startsWith("0") && ccDigits.isNotEmpty() && localDigits.length >= 10) {
            localDigits = localDigits.drop(1)
        }
        return if (ccDigits.isNotEmpty() && localDigits.startsWith(ccDigits) && localDigits.length >= ccDigits.length + 7) {
            localDigits
        } else {
            ccDigits + localDigits
        }
    }

    fun resolveAuthEmail(countryCode: String, identifier: String): String {
        val trimmed = identifier.trim()
        return if (trimmed.contains("@")) {
            trimmed.lowercase()
        } else {
            val digits = normalizePhoneDigits(countryCode, trimmed)
            "$digits$SYNTHETIC_PHONE_DOMAIN"
        }
    }

    suspend fun signInWithIdentifier(
        countryCode: String,
        identifier: String,
        password: String
    ): Result<Unit> {
        val authEmail = resolveAuthEmail(countryCode, identifier)
        return try {
            Firebase.auth.signInWithEmailAndPassword(authEmail, password).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(mapAuthError(e)))
        }
    }

    suspend fun createAccountWithPhone(
        draft: PendingAccountRegistration,
        password: String
    ): Result<Unit> {
        val authEmail = resolveAuthEmail(draft.countryCode, draft.phoneNumber)
        return try {
            PendingRegistrationStore.save(draft)
            val result = Firebase.auth.createUserWithEmailAndPassword(authEmail, password).await()
            val createdUser = result.user
            if (createdUser != null && draft.fullName.isNotBlank()) {
                runCatching {
                    val req = UserProfileChangeRequest.Builder()
                        .setDisplayName(draft.fullName.trim().take(60))
                        .build()
                    createdUser.updateProfile(req).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            PendingRegistrationStore.clear()
            throw e
        } catch (e: Exception) {
            PendingRegistrationStore.clear()
            Result.failure(IllegalStateException(mapAuthError(e)))
        }
    }

    suspend fun createAccountWithIdentifier(
        countryCode: String,
        fullName: String,
        identifier: String,
        password: String
    ): Result<Unit> {
        val trimmedName = fullName.trim().take(60)
        val trimmedId = identifier.trim()
        val isEmail = trimmedId.contains("@")
        if (isEmail && !android.util.Patterns.EMAIL_ADDRESS.matcher(trimmedId).matches()) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address."))
        }
        val cleanDigits = if (isEmail) "" else trimmedId.filter { it.isDigit() }
        if (!isEmail && cleanDigits.length < 7) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address or mobile number."))
        }
        val parts = trimmedName.split(Regex("\\s+")).filter { it.isNotBlank() }
        val handleBase = trimmedName
            .lowercase()
            .replace(Regex("[^a-z0-9]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .take(18)
            .let { if (it.length >= 3) it else "user_${(100..999).random()}" }

        val draft = PendingAccountRegistration(
            firstName = parts.firstOrNull().orEmpty(),
            lastName = parts.drop(1).joinToString(" "),
            fullName = trimmedName,
            requestedHandle = handleBase,
            countryCode = countryCode,
            phoneNumber = cleanDigits,
            emailHint = if (isEmail) trimmedId.lowercase() else "",
            dateOfBirth = "",
            gender = "",
            about = "",
            photoBase64 = null,
            acceptedTerms = true
        )

        val authEmail = resolveAuthEmail(countryCode, trimmedId)
        return try {
            PendingRegistrationStore.save(draft)
            val result = Firebase.auth.createUserWithEmailAndPassword(authEmail, password).await()
            val createdUser = result.user
            if (createdUser != null && trimmedName.isNotBlank()) {
                runCatching {
                    val req = UserProfileChangeRequest.Builder()
                        .setDisplayName(trimmedName)
                        .build()
                    createdUser.updateProfile(req).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            PendingRegistrationStore.clear()
            throw e
        } catch (e: Exception) {
            PendingRegistrationStore.clear()
            Result.failure(IllegalStateException(mapAuthError(e)))
        }
    }

    suspend fun sendPasswordReset(email: String): Result<Unit> {
        val clean = email.trim().lowercase()
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(clean).matches()) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address."))
        }
        return try {
            Firebase.auth.sendPasswordResetEmail(clean).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(mapAuthError(e)))
        }
    }

    private fun mapAuthError(e: Exception): String = when (e) {
        is FirebaseAuthUserCollisionException ->
            "An account with this email or mobile number already exists. Please sign in instead."
        is FirebaseAuthWeakPasswordException ->
            "Password is too weak. Please use at least 6 characters."
        is FirebaseAuthInvalidUserException ->
            "No account found with that mobile number or email."
        is FirebaseAuthInvalidCredentialsException ->
            "Incorrect mobile number/email or password. Please try again."
        is FirebaseNetworkException ->
            "Network error. Please check your internet connection and try again."
        is FirebaseAuthException -> when (e.errorCode) {
            "ERROR_OPERATION_NOT_ALLOWED" ->
                "Email/Password sign-in is not enabled yet in Firebase Console."
            "ERROR_TOO_MANY_REQUESTS" ->
                "Too many attempts. Please wait a moment and try again."
            "ERROR_USER_DISABLED" ->
                "This account has been disabled."
            else -> e.localizedMessage ?: "Authentication failed. Please try again."
        }
        else -> e.localizedMessage ?: "Authentication failed. Please try again."
    }
}
