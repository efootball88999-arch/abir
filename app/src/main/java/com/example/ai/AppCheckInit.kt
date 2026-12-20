package com.example.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import java.io.File

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"
private const val INJECTED_TOKEN_MARKER_FILE = "appcheck_injected_debug_token"

@Volatile
private var isConfigured = false

@Volatile
private var configuredWithDebug = false

@Volatile
var activeAppCheckProvider: String = "NONE"
    private set

@Volatile
var lastAppCheckInitError: String? = null
    private set

fun appCheckDiagnosticSummary(packageName: String = ""): String {
    val pkgPart = if (packageName.isNotBlank()) "pkg=$packageName, " else ""
    val errPart = lastAppCheckInitError?.takeIf { it.isNotBlank() }?.let { ", initErr=$it" }.orEmpty()
    return "${pkgPart}provider=$activeAppCheckProvider$errPart"
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val appContext = context.applicationContext ?: context
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            FirebaseApp.initializeApp(appContext)
        }

        val debugToken = if (BuildConfig.DEBUG) {
            intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim().takeUnless { it.isNullOrEmpty() }
        } else {
            null
        }

        // Avoid redundant provider re-installation on Activity recreate() unless a new debug token arrives.
        if (isConfigured && debugToken == null) {
            return
        }

        val appCheck = FirebaseAppCheck.getInstance()
        val markerFile = File(appContext.noBackupFilesDir, INJECTED_TOKEN_MARKER_FILE)

        if (BuildConfig.DEBUG && debugToken != null) {
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val prefs = appContext.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            val previousSecret = prefs.getString(DEBUG_SECRET_KEY, null)?.trim()
            // Synchronous commit() is required so the secret is stored before the provider initializes.
            val committed = prefs.edit()
                .putString(DEBUG_SECRET_KEY, debugToken)
                .commit()
            if (!committed) {
                Log.w(TAG, "Failed to synchronously commit App Check debug secret.")
            }
            // Stored in noBackupFilesDir so it is never copied to other devices via Auto Backup.
            runCatching { markerFile.writeText(debugToken) }

            val needsInstall = !isConfigured || !configuredWithDebug
            if (needsInstall) {
                appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                isConfigured = true
                configuredWithDebug = true
                activeAppCheckProvider = "DEBUG_INJECTED"
                lastAppCheckInitError = null
                Log.d(TAG, "DebugAppCheckProviderFactory installed with injected token.")
            } else {
                activeAppCheckProvider = "DEBUG_INJECTED"
                lastAppCheckInitError = null
                Log.d(TAG, "App Check debug secret updated.")
            }
            appCheck.setTokenAutoRefreshEnabled(true)
            if (needsInstall || previousSecret != debugToken) {
                appCheck.getAppCheckToken(true).addOnFailureListener { err ->
                    Log.w(TAG, "Initial debug App Check token fetch failed.", err)
                }
            }
            return
        }

        // Re-use a previously injected debug token on this same device (e.g., notification cold start).
        // Never trust DEBUG_SECRET_KEY alone because earlier builds stored random unregistered UUIDs there.
        if (BuildConfig.DEBUG && markerFile.exists()) {
            val persistedMarker = runCatching { markerFile.readText().trim() }.getOrNull()
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val prefs = appContext.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            val savedSecret = prefs.getString(DEBUG_SECRET_KEY, null)?.trim()
            if (!persistedMarker.isNullOrEmpty() && persistedMarker == savedSecret) {
                appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                appCheck.setTokenAutoRefreshEnabled(true)
                isConfigured = true
                configuredWithDebug = true
                activeAppCheckProvider = "DEBUG_SAVED"
                lastAppCheckInitError = null
                Log.d(TAG, "DebugAppCheckProviderFactory installed with previously injected token.")
                return
            }
        }

        // Physical devices installing the APK directly (debug or release) do not receive the
        // harness debug token extra. Installing DebugAppCheckProviderFactory there generates a
        // random unregistered UUID rejected with "Firebase App Check token is invalid."
        if (BuildConfig.DEBUG) {
            Log.i(TAG, "No injected debug token on this device; using reCAPTCHA App Check provider.")
        }
        val resId = appContext.resources.getIdentifier(
            RECAPTCHA_SITE_KEY_RES,
            "string",
            appContext.packageName
        )
        if (resId != 0) {
            val siteKey = appContext.getString(resId)
            if (siteKey.isNotBlank()) {
                appCheck.installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
                appCheck.setTokenAutoRefreshEnabled(true)
                isConfigured = true
                configuredWithDebug = false
                activeAppCheckProvider = "RECAPTCHA"
                lastAppCheckInitError = null
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed for ${appContext.packageName}.")
            } else {
                lastAppCheckInitError = "blank recaptcha_site_key"
                Log.e(TAG, "recaptcha_site_key resource string is blank.")
            }
        } else {
            lastAppCheckInitError = "missing recaptcha_site_key"
            Log.e(TAG, "recaptcha_site_key string resource not found in package.")
        }
    } catch (e: Exception) {
        lastAppCheckInitError = e.localizedMessage ?: e.javaClass.simpleName
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
