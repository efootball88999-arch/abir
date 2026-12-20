package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.annotation.Keep
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private const val TAG = "AppUpdateSystem"
private const val COLLECTION_APP_RELEASES = "appReleases"
private const val DOC_LATEST_RELEASE = "latest"
private const val PREFS_NAME = "pip_ota_update_prefs"
private const val KEY_DISMISSED_VERSION = "dismissed_version_code"
private const val KEY_NOTIFIED_VERSION = "notified_version_code"
const val APP_OWNER_EMAIL = "efootball88999@gmail.com"

@Keep
@IgnoreExtraProperties
data class AppRelease(
    val versionCode: Int = 0,
    val versionName: String = "",
    val title: String = "",
    val releaseNotes: String = "",
    val downloadUrl: String = "",
    val mandatory: Boolean = false,
    val minSupportedVersionCode: Int = 0,
    val publishedByUid: String = "",
    val updatedAt: Timestamp? = null
)

fun isAppOwner(user: FirebaseUser?): Boolean {
    return user != null &&
        user.isEmailVerified &&
        user.email.equals(APP_OWNER_EMAIL, ignoreCase = true)
}

fun isValidHttpsUpdateUrl(url: String): Boolean {
    val trimmed = url.trim()
    if (trimmed.length < 10 || trimmed.length > 500 || trimmed.any { it.isWhitespace() }) {
        return false
    }
    if (!trimmed.startsWith("https://", ignoreCase = true)) {
        return false
    }
    val parsed = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return false
    return parsed.scheme.equals("https", ignoreCase = true) && !parsed.host.isNullOrBlank()
}

fun isUpdateAvailable(release: AppRelease?, currentVersionCode: Int): Boolean {
    return release != null &&
        release.versionCode > currentVersionCode &&
        isValidHttpsUpdateUrl(release.downloadUrl)
}

fun isUpdateMandatory(release: AppRelease?, currentVersionCode: Int): Boolean {
    if (release == null || release.versionCode <= currentVersionCode) return false
    return release.mandatory ||
        (release.minSupportedVersionCode > 0 && currentVersionCode < release.minSupportedVersionCode)
}

fun openUpdateDownload(context: Context, url: String): Boolean {
    val trimmed = url.trim()
    if (!isValidHttpsUpdateUrl(trimmed)) return false
    return try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    } catch (e: Exception) {
        Log.e(TAG, "Failed to launch update URL", e)
        false
    }
}

object AppUpdatePreferences {
    fun getDismissedVersionCode(context: Context): Int {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_DISMISSED_VERSION, 0)
    }

    fun setDismissedVersionCode(context: Context, versionCode: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_DISMISSED_VERSION, versionCode)
            .apply()
    }

    fun getLastNotifiedVersionCode(context: Context): Int {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_NOTIFIED_VERSION, 0)
    }

    fun setLastNotifiedVersionCode(context: Context, versionCode: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_NOTIFIED_VERSION, versionCode)
            .apply()
    }
}

class AppUpdateRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun docRef() = db.collection(COLLECTION_APP_RELEASES).document(DOC_LATEST_RELEASE)

    private fun parseSnapshot(snapshot: DocumentSnapshot): AppRelease? {
        if (!snapshot.exists()) return null
        val data = snapshot.data ?: return null
        val versionCode = (data["versionCode"] as? Number)?.toInt() ?: return null
        val versionName = (data["versionName"] as? String).orEmpty().trim()
        val downloadUrl = (data["downloadUrl"] as? String).orEmpty().trim()
        if (versionCode < 1 || versionName.isBlank() || downloadUrl.isBlank()) return null
        return AppRelease(
            versionCode = versionCode,
            versionName = versionName,
            title = (data["title"] as? String).orEmpty().ifBlank { "New Update Available" },
            releaseNotes = (data["releaseNotes"] as? String).orEmpty(),
            downloadUrl = downloadUrl,
            mandatory = data["mandatory"] as? Boolean ?: false,
            minSupportedVersionCode = (data["minSupportedVersionCode"] as? Number)?.toInt() ?: 0,
            publishedByUid = (data["publishedByUid"] as? String).orEmpty(),
            updatedAt = snapshot.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }

    fun observeLatestRelease(): Flow<AppRelease?> {
        return docRef()
            .snapshots()
            .map { snapshot -> parseSnapshot(snapshot) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Unable to observe appReleases/latest", firestoreError ?: error)
                emit(null)
            }
    }

    suspend fun fetchLatestRelease(): Result<AppRelease?> {
        return try {
            val uid = auth.currentUser?.uid
            if (uid.isNullOrBlank()) {
                return Result.failure(IllegalStateException("Please sign in first."))
            }
            val snap = docRef().get().await()
            Result.success(parseSnapshot(snap))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed to fetch latest app release", e)
            Result.failure(e)
        }
    }

    suspend fun publishRelease(
        versionCode: Int,
        versionName: String,
        title: String,
        releaseNotes: String,
        downloadUrl: String,
        mandatory: Boolean,
        minSupportedVersionCode: Int
    ): Result<Unit> {
        return try {
            val user = auth.currentUser
                ?: return Result.failure(IllegalStateException("Sign in required."))
            if (!isAppOwner(user)) {
                return Result.failure(SecurityException("Only the app owner can publish updates."))
            }
            val cleanVersionName = versionName.trim().take(32)
            val cleanTitle = title.trim().ifBlank { "New Update Available" }.take(80)
            val cleanNotes = releaseNotes.trim().take(1500)
            val cleanUrl = downloadUrl.trim()

            if (versionCode !in 1..1_000_000) {
                return Result.failure(IllegalArgumentException("Version code must be between 1 and 1,000,000."))
            }
            if (cleanVersionName.isBlank()) {
                return Result.failure(IllegalArgumentException("Version name cannot be empty."))
            }
            if (!isValidHttpsUpdateUrl(cleanUrl)) {
                return Result.failure(IllegalArgumentException("Download URL must start with https://"))
            }
            val safeMinSupported = minSupportedVersionCode.coerceIn(0, versionCode)

            val payload = mapOf(
                "versionCode" to versionCode,
                "versionName" to cleanVersionName,
                "title" to cleanTitle,
                "releaseNotes" to cleanNotes,
                "downloadUrl" to cleanUrl,
                "mandatory" to mandatory,
                "minSupportedVersionCode" to safeMinSupported,
                "publishedByUid" to user.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef().set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to publish app release", e)
            Result.failure(e)
        }
    }
}
