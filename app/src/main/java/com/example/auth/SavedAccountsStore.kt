package com.example.auth

import android.content.Context
import android.util.Log
import com.example.model.UserProfile
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

private const val PREFS_NAME = "pipvoice_saved_accounts"
private const val KEY_ACCOUNTS_JSON = "accounts_json"
private const val MAX_SAVED_ACCOUNTS = 10
private const val MAX_CACHED_PHOTO_LEN = 24_000
private const val TAG = "SavedAccountsStore"

/**
 * Non-sensitive metadata for an account previously signed in on this device.
 * Passwords, ID tokens, and session cookies are NEVER stored here.
 */
data class SavedAccountEntry(
    val uid: String,
    val displayName: String,
    val handle: String,
    val identifier: String,
    val authProvider: String,
    val avatarColorHex: String = "#4F46E5",
    val photoBase64: String = "",
    val lastActiveAtMs: Long = 0L
) {
    val isGoogleAccount: Boolean
        get() = authProvider == "google.com"

    fun providerLabel(): String = when {
        isGoogleAccount -> "Google"
        identifier.contains("@") -> "Email"
        else -> "Phone"
    }

    fun subtitle(): String = when {
        handle.isNotBlank() && identifier.isNotBlank() -> "@$handle • $identifier"
        handle.isNotBlank() -> "@$handle"
        identifier.isNotBlank() -> identifier
        else -> providerLabel()
    }
}

/**
 * Persists a lightweight list of non-sensitive account profiles on this device so users can
 * add multiple accounts and quickly switch between them with real Firebase Auth verification.
 */
object SavedAccountsStore {
    private val _accounts = MutableStateFlow<List<SavedAccountEntry>>(emptyList())
    val accounts: StateFlow<List<SavedAccountEntry>> = _accounts.asStateFlow()

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_ACCOUNTS_JSON, null)
            _accounts.value = parseJson(raw)
            initialized = true
        }
    }

    fun upsertAccount(
        context: Context,
        user: FirebaseUser,
        profile: UserProfile?,
        phoneOverride: String = "",
        emailOverride: String = ""
    ) {
        init(context)
        val uid = user.uid.trim()
        if (uid.isBlank()) return

        val isGoogle = user.providerData.any { it.providerId == "google.com" }
        val authProvider = if (isGoogle) "google.com" else "password"

        val identifier = resolveDisplayIdentifier(
            userEmail = user.email,
            profileEmail = profile?.email,
            isGoogle = isGoogle,
            phoneOverride = phoneOverride,
            emailOverride = emailOverride
        )

        val displayName = profile?.displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: user.displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: identifier.takeIf { it.isNotBlank() }
            ?: "PipVoice User"

        val handle = profile?.handle?.trim()?.takeIf { it.isNotBlank() }.orEmpty()
        val colorHex = profile?.avatarColorHex?.trim()?.takeIf { it.isNotBlank() } ?: "#4F46E5"

        val existing = _accounts.value.firstOrNull { it.uid == uid }
        val photoBase64 = profile?.photoBase64?.takeIf { it.length in 1..MAX_CACHED_PHOTO_LEN }
            ?: existing?.photoBase64?.takeIf { it.length <= MAX_CACHED_PHOTO_LEN }
            .orEmpty()

        val entry = SavedAccountEntry(
            uid = uid,
            displayName = displayName.take(60),
            handle = handle.take(40),
            identifier = identifier.ifBlank { existing?.identifier.orEmpty() }.take(120),
            authProvider = authProvider,
            avatarColorHex = colorHex.take(16),
            photoBase64 = photoBase64,
            lastActiveAtMs = System.currentTimeMillis()
        )

        val updated = (_accounts.value.filterNot { it.uid == uid } + entry)
            .sortedByDescending { it.lastActiveAtMs }
            .take(MAX_SAVED_ACCOUNTS)

        _accounts.value = updated
        persist(context, updated)
    }

    fun removeAccount(context: Context, uid: String) {
        init(context)
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return
        val updated = _accounts.value.filterNot { it.uid == cleanUid }
        if (updated.size != _accounts.value.size) {
            _accounts.value = updated
            persist(context, updated)
        }
    }

    private fun resolveDisplayIdentifier(
        userEmail: String?,
        profileEmail: String?,
        isGoogle: Boolean,
        phoneOverride: String,
        emailOverride: String
    ): String {
        val cleanUserEmail = userEmail?.trim().orEmpty()
        val cleanProfileEmail = profileEmail?.trim().orEmpty()
        val isSynthetic = PhonePasswordAuthHelper.isSyntheticPhoneEmail(cleanUserEmail)

        return when {
            isGoogle -> {
                cleanUserEmail.takeIf { it.isNotBlank() && !isSynthetic }
                    ?: cleanProfileEmail.takeIf { it.isNotBlank() && !PhonePasswordAuthHelper.isSyntheticPhoneEmail(it) }
                    ?: emailOverride.trim()
            }
            phoneOverride.isNotBlank() && isSynthetic -> phoneOverride.trim()
            isSynthetic -> {
                val digits = cleanUserEmail.substringBefore('@').filter { it.isDigit() }
                if (digits.isNotBlank()) "+$digits" else ""
            }
            cleanUserEmail.isNotBlank() -> cleanUserEmail
            emailOverride.isNotBlank() -> emailOverride.trim()
            phoneOverride.isNotBlank() -> phoneOverride.trim()
            cleanProfileEmail.isNotBlank() && !PhonePasswordAuthHelper.isSyntheticPhoneEmail(cleanProfileEmail) ->
                cleanProfileEmail
            else -> ""
        }
    }

    private fun persist(context: Context, list: List<SavedAccountEntry>) {
        runCatching {
            val array = JSONArray()
            list.forEach { entry ->
                val obj = JSONObject()
                    .put("uid", entry.uid)
                    .put("displayName", entry.displayName)
                    .put("handle", entry.handle)
                    .put("identifier", entry.identifier)
                    .put("authProvider", entry.authProvider)
                    .put("avatarColorHex", entry.avatarColorHex)
                    .put("photoBase64", entry.photoBase64)
                    .put("lastActiveAtMs", entry.lastActiveAtMs)
                array.put(obj)
            }
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_ACCOUNTS_JSON, array.toString()).apply()
        }.onFailure { err ->
            Log.w(TAG, "Failed to persist saved accounts: ${err.message}")
        }
    }

    private fun parseJson(raw: String?): List<SavedAccountEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val uid = obj.optString("uid").trim()
                    if (uid.isBlank()) continue
                    add(
                        SavedAccountEntry(
                            uid = uid,
                            displayName = obj.optString("displayName").ifBlank { "PipVoice User" },
                            handle = obj.optString("handle"),
                            identifier = obj.optString("identifier"),
                            authProvider = obj.optString("authProvider").ifBlank { "password" },
                            avatarColorHex = obj.optString("avatarColorHex").ifBlank { "#4F46E5" },
                            photoBase64 = obj.optString("photoBase64").take(MAX_CACHED_PHOTO_LEN),
                            lastActiveAtMs = obj.optLong("lastActiveAtMs", 0L)
                        )
                    )
                }
            }.sortedByDescending { it.lastActiveAtMs }.take(MAX_SAVED_ACCOUNTS)
        }.getOrElse { err ->
            Log.w(TAG, "Failed to parse saved accounts: ${err.message}")
            emptyList()
        }
    }
}
