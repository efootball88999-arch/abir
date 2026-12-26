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

    private fun stripInvisibleChars(input: String): String =
        input.replace(Regex("[\\u200B\\u200C\\u200D\\uFEFF]"), "").trim()

    private fun extractAsciiDigits(raw: String): String = buildString(raw.length) {
        for (ch in raw) {
            if (ch in '0'..'9') {
                append(ch)
            } else if (Character.isDigit(ch)) {
                val numeric = Character.getNumericValue(ch)
                if (numeric in 0..9) append(('0' + numeric))
            }
        }
    }

    /**
     * Normalizes a mobile number + country dial code to a consistent E.164-like digits key.
     * Handles Unicode digits (e.g. Bengali), '+' and '00' international prefixes, and trunk '0'.
     * Example: ("+880", "01712-345678") -> "8801712345678"
     */
    fun normalizePhoneDigits(countryCode: String, rawPhone: String): String {
        val cleaned = stripInvisibleChars(rawPhone)
        val ccDigits = extractAsciiDigits(countryCode)
        var localDigits = extractAsciiDigits(cleaned)
        if (cleaned.startsWith("+") || localDigits.startsWith("00")) {
            if (!cleaned.startsWith("+") && localDigits.startsWith("00")) {
                localDigits = localDigits.drop(2)
            }
            // Also remove accidental trunk '0' right after known common dial codes (e.g. +880 017... -> 88017...)
            if (ccDigits.isNotEmpty() && localDigits.startsWith("${ccDigits}0") && localDigits.length >= ccDigits.length + 10) {
                return ccDigits + localDigits.drop(ccDigits.length + 1)
            }
            return localDigits
        }
        // Strip leading trunk '0' when combining with dial codes (e.g. BD +880 017... -> 88017...)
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
        val trimmed = stripInvisibleChars(identifier)
        return if (trimmed.contains("@")) {
            trimmed.replace(Regex("\\s+"), "").lowercase()
        } else {
            val digits = normalizePhoneDigits(countryCode, trimmed)
            "$digits$SYNTHETIC_PHONE_DOMAIN"
        }
    }

    private fun resolveSignInCandidates(countryCode: String, identifier: String): List<String> {
        val trimmed = stripInvisibleChars(identifier)
        if (trimmed.contains("@")) {
            return listOf(trimmed.replace(Regex("\\s+"), "").lowercase())
        }
        val candidates = LinkedHashSet<String>()
        val primaryDigits = normalizePhoneDigits(countryCode, trimmed)
        if (primaryDigits.isNotEmpty()) {
            candidates.add("$primaryDigits$SYNTHETIC_PHONE_DOMAIN")
        }
        val rawDigits = extractAsciiDigits(trimmed)
        if (rawDigits.isNotEmpty() && rawDigits != primaryDigits) {
            // Handle accounts created with raw international format (e.g. +880017... or 88017...)
            if (trimmed.startsWith("+") && rawDigits.length >= 11) {
                candidates.add("$rawDigits$SYNTHETIC_PHONE_DOMAIN")
                // Common trunk-0 variant after 3-digit dial code like +880017... -> 88017...
                if (rawDigits.startsWith("8800") && rawDigits.length >= 13) {
                    candidates.add("880${rawDigits.drop(4)}$SYNTHETIC_PHONE_DOMAIN")
                }
            } else if (rawDigits.startsWith("0") && rawDigits.length >= 10 && countryCode.isNotBlank()) {
                val ccDigits = extractAsciiDigits(countryCode)
                if (ccDigits.isNotEmpty()) {
                    candidates.add("$ccDigits$rawDigits$SYNTHETIC_PHONE_DOMAIN")
                }
            }
        }
        return candidates.toList().take(2)
    }

    suspend fun signInWithIdentifier(
        countryCode: String,
        identifier: String,
        password: String
    ): Result<Unit> {
        val cleanedId = stripInvisibleChars(identifier)
        if (cleanedId.isBlank()) {
            return Result.failure(IllegalArgumentException("Please enter your email or mobile number."))
        }
        val isEmail = cleanedId.contains("@")
        if (isEmail) {
            val emailCandidate = cleanedId.replace(Regex("\\s+"), "").lowercase()
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(emailCandidate).matches()) {
                return Result.failure(IllegalArgumentException("Please enter a valid email address."))
            }
        } else {
            val digits = extractAsciiDigits(cleanedId)
            if (digits.length < 7) {
                return Result.failure(IllegalArgumentException("Please enter a valid mobile number."))
            }
        }
        if (password.isBlank()) {
            return Result.failure(IllegalArgumentException("Please enter your password."))
        }

        val candidates = resolveSignInCandidates(countryCode, cleanedId)
        if (candidates.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please enter a valid email or mobile number."))
        }

        var lastError: Exception? = null
        for (authEmail in candidates) {
            try {
                Firebase.auth.signInWithEmailAndPassword(authEmail, password).await()
                return Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: FirebaseAuthInvalidCredentialsException) {
                lastError = e
                // Continue only if there is a phone-normalization fallback candidate
                if (isEmail) break
            } catch (e: FirebaseAuthInvalidUserException) {
                lastError = e
                if (isEmail) break
            } catch (e: Exception) {
                return Result.failure(IllegalStateException(mapAuthError(e)))
            }
        }
        return Result.failure(
            IllegalStateException(
                mapAuthError(lastError ?: IllegalStateException("Authentication failed. Please try again."))
            )
        )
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
        val trimmedId = stripInvisibleChars(identifier)
        val isEmail = trimmedId.contains("@")
        val cleanEmail = if (isEmail) trimmedId.replace(Regex("\\s+"), "").lowercase() else ""
        if (isEmail && !android.util.Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address."))
        }
        val cleanDigits = if (isEmail) "" else extractAsciiDigits(trimmedId)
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
            emailHint = cleanEmail,
            dateOfBirth = "",
            gender = "",
            about = "",
            photoBase64 = null,
            acceptedTerms = true
        )

        val authEmail = resolveAuthEmail(countryCode, if (isEmail) cleanEmail else trimmedId)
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
        val clean = stripInvisibleChars(email).replace(Regex("\\s+"), "").lowercase()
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
            "Incorrect email/mobile number or password. If you signed up with Google, tap Continue with Google, or reset via Forgot Password."
        is FirebaseNetworkException ->
            "Network error. Please check your internet connection and try again."
        is FirebaseAuthException -> when (e.errorCode) {
            "ERROR_INVALID_CREDENTIAL", "ERROR_WRONG_PASSWORD", "ERROR_INVALID_EMAIL" ->
                "Incorrect email/mobile number or password. If you signed up with Google, tap Continue with Google, or reset via Forgot Password."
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
