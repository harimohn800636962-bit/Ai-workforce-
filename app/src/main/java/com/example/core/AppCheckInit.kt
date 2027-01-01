package com.example.core

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "AppCheckInit"
private const val DIAG_TAG = "AppCheckDiag"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"

private val providerInstalled = AtomicBoolean(false)

enum class AppCheckTokenState {
    UNKNOWN,
    VALID,
    EXPIRED,
    REJECTED,
    ERROR
}

data class AppCheckDiagnosticsSnapshot(
    val buildType: String,
    val isDebugBuild: Boolean,
    val isInitialized: Boolean,
    val providerName: String,
    val projectId: String,
    val packageName: String,
    val firebaseAppId: String,
    val intentDebugTokenPresent: Boolean,
    val storedDebugSecretPresent: Boolean,
    val lastInitError: String?
)

data class AppCheckTokenCheckResult(
    val state: AppCheckTokenState,
    val expiresAtMillis: Long?,
    val expiresInSeconds: Long?,
    val message: String,
    val remediation: String?
)

@Volatile
private var lastProviderName: String = "Not Installed"

@Volatile
private var lastIntentDebugTokenPresent: Boolean = false

@Volatile
private var lastInitErrorMessage: String? = null

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        // 1. Ensure FirebaseApp is initialized before configuring App Check.
        val app = if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context) ?: FirebaseApp.getInstance()
        } else {
            FirebaseApp.getInstance()
        }

        // 2. Debug-only secret handoff (never executed in release builds).
        // Never logs the secret value itself.
        if (BuildConfig.DEBUG) {
            val debugToken = "30314EB9-8E79-4FCA-BF6B-A5D6FE10245A"
(DEBUG_TOKEN_EXTRA)
            if (!debugToken.isNullOrEmpty()) {
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX${app.persistenceKey}",
                    Context.MODE_PRIVATE
                )
                // Must commit synchronously before DebugAppCheckProviderFactory reads it.
                val saved = prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                lastIntentDebugTokenPresent = saved
                Log.d(TAG, "App Check debug secret received via Intent extra (committed=$saved).")
            } else {
                val hasStored = hasStoredDebugSecret(context, app.persistenceKey)
                Log.w(
                    TAG,
                    "No $DEBUG_TOKEN_EXTRA Intent extra supplied (storedDebugSecretPresent=$hasStored). " +
                        "If running on a standalone device, register the device's debug secret from logcat " +
                        "('DebugAppCheckProvider') in Firebase Console -> App Check -> Apps -> Manage debug tokens."
                )
            }
        }

        // 3. Install variant-specific provider factory once per process.
        if (providerInstalled.compareAndSet(false, true)) {
            lastProviderName = installVariantAppCheckProvider(context)
            lastInitErrorMessage = null
            Log.d(
                DIAG_TAG,
                "AppCheck configured: buildType=${if (BuildConfig.DEBUG) "DEBUG" else "RELEASE"}, " +
                    "provider=$lastProviderName, pkg=${context.packageName}, project=${app.options.projectId.orEmpty()}"
            )
        } else {
            Log.d(DIAG_TAG, "AppCheck provider already installed ($lastProviderName); skipping duplicate install.")
        }
    } catch (e: Exception) {
        providerInstalled.set(false)
        lastInitErrorMessage = e.localizedMessage ?: e.javaClass.simpleName
        Log.e(TAG, "Failed to initialize Firebase App Check (${e.javaClass.simpleName}): ${e.message}")
    }
}

private fun hasStoredDebugSecret(context: Context, persistenceKey: String): Boolean =
    try {
        val prefs = context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )
        !prefs.getString(DEBUG_SECRET_KEY, null).isNullOrBlank()
    } catch (_: Exception) {
        false
    }

fun getAppCheckDiagnostics(context: Context): AppCheckDiagnosticsSnapshot {
    val app = try {
        if (FirebaseApp.getApps(context).isEmpty()) null else FirebaseApp.getInstance()
    } catch (_: Exception) {
        null
    }
    val storedSecret = if (BuildConfig.DEBUG && app != null) {
        hasStoredDebugSecret(context, app.persistenceKey)
    } else {
        false
    }
    return AppCheckDiagnosticsSnapshot(
        buildType = if (BuildConfig.DEBUG) "DEBUG" else "RELEASE",
        isDebugBuild = BuildConfig.DEBUG,
        isInitialized = providerInstalled.get(),
        providerName = lastProviderName,
        projectId = app?.options?.projectId.orEmpty().ifBlank { "Unknown" },
        packageName = context.packageName,
        firebaseAppId = app?.options?.applicationId.orEmpty().ifBlank { "Unknown" },
        intentDebugTokenPresent = if (BuildConfig.DEBUG) lastIntentDebugTokenPresent else false,
        storedDebugSecretPresent = storedSecret,
        lastInitError = lastInitErrorMessage
    )
}

/**
 * Debug-only convenience: copies this device's locally generated App Check debug secret
 * directly to the clipboard (never logs or returns the value) so a developer without a PC/ADB
 * can paste it into Firebase Console -> App Check -> Manage debug tokens.
 * Always returns false in release builds.
 */
suspend fun copyLocalDebugSecretToClipboard(
    context: Context,
    copyAction: (label: String, text: String) -> Unit
): Boolean {
    if (!BuildConfig.DEBUG) return false
    var secret = readLocalDebugSecretForCopy(context)
    if (secret.isNullOrBlank()) {
        // Trigger DebugAppCheckProviderFactory once so it generates & persists the device UUID.
        probeAppCheckToken(forceRefresh = false)
        secret = readLocalDebugSecretForCopy(context)
    }
    if (secret.isNullOrBlank()) return false
    copyAction("AI Workforce Debug Token", secret)
    Log.d(DIAG_TAG, "Local debug secret copied to clipboard (value redacted).")
    return true
}

/**
 * Acquires or force-refreshes an App Check token and returns ONLY safe status metadata.
 * Never logs or returns the token string itself.
 */
suspend fun probeAppCheckToken(forceRefresh: Boolean): AppCheckTokenCheckResult {
    return try {
        val tokenResult = FirebaseAppCheck.getInstance()
            .getAppCheckToken(forceRefresh)
            .await()
        val nowMs = System.currentTimeMillis()
        val expiresAt = tokenResult.expireTimeMillis
        val remainingSec = ((expiresAt - nowMs) / 1000L)
        if (remainingSec <= 0L) {
            Log.w(DIAG_TAG, "App Check token probe returned expired token (forceRefresh=$forceRefresh, remainingSec=$remainingSec).")
            AppCheckTokenCheckResult(
                state = AppCheckTokenState.EXPIRED,
                expiresAtMillis = expiresAt,
                expiresInSeconds = remainingSec,
                message = "App Check token is expired. Tap Force Refresh and check device clock sync.",
                remediation = "Ensure Automatic date & time is enabled in Android Settings."
            )
        } else {
            Log.d(DIAG_TAG, "App Check token probe succeeded (forceRefresh=$forceRefresh, expiresInSec=$remainingSec, provider=$lastProviderName).")
            AppCheckTokenCheckResult(
                state = AppCheckTokenState.VALID,
                expiresAtMillis = expiresAt,
                expiresInSeconds = remainingSec,
                message = "App Check token is valid (expires in ${remainingSec / 60L}m ${remainingSec % 60L}s).",
                remediation = null
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val raw = e.message.orEmpty()
        val isRejected = isAppCheckError(e) || raw.contains("403") || raw.contains("attestation", ignoreCase = true)
        Log.e(DIAG_TAG, "App Check token probe failed (forceRefresh=$forceRefresh, provider=$lastProviderName, type=${e.javaClass.simpleName}): $raw")
        AppCheckTokenCheckResult(
            state = if (isRejected) AppCheckTokenState.REJECTED else AppCheckTokenState.ERROR,
            expiresAtMillis = null,
            expiresInSeconds = null,
            message = "Token request failed (${e.javaClass.simpleName}): ${raw.ifBlank { "No detail returned." }}",
            remediation = buildAppCheckRemediation(serviceName = "Firebase App Check", rawMessage = raw)
        )
    }
}

fun isAppCheckError(throwable: Throwable?): Boolean {
    if (throwable == null) return false
    return generateSequence(throwable) { it.cause }.any { err ->
        val msg = err.message.orEmpty().lowercase()
        val name = err.javaClass.simpleName.lowercase()
        "app check" in msg ||
            "appcheck" in msg ||
            "appcheck" in name ||
            "attestation" in msg ||
            "play integrity" in msg ||
            "recaptcha" in msg && "403" in msg
    }
}

fun buildAppCheckRemediation(serviceName: String, rawMessage: String = ""): String {
    val provider = lastProviderName
    val msgLower = rawMessage.lowercase()
    return if (BuildConfig.DEBUG) {
        buildString {
            append("$serviceName rejected the App Check token ($provider). ")
            if ("invalid" in msgLower || "403" in msgLower || "attestation" in msgLower || msgLower.isBlank()) {
                append("On a standalone debug APK, copy the device's UUID from Logcat (`adb logcat -s DebugAppCheckProvider`) and register it in Firebase Console -> App Check -> Apps -> Manage debug tokens. ")
                append("Never add debug tokens to production builds.")
            } else {
                append("Verify internet connectivity, device clock sync, and Firebase App Check settings.")
            }
        }
    } else {
        if (provider.contains("PlayIntegrity", ignoreCase = true)) {
            "$serviceName rejected the Play Integrity App Check token. Confirm Play Integrity API is enabled in Google Cloud Console, the release APK SHA-256 is registered in Firebase Console -> App Check, and the app is installed from a trusted Play track."
        } else {
            "$serviceName rejected the reCAPTCHA Enterprise App Check token. Confirm `recaptcha_site_key` matches your Android package name in Google Cloud Console -> reCAPTCHA Enterprise and Firebase Console -> App Check."
        }
    }
}

fun logServiceAppCheckFailure(serviceName: String, error: Throwable) {
    Log.e(
        DIAG_TAG,
        "Service [$serviceName] rejected App Check (provider=$lastProviderName, build=${if (BuildConfig.DEBUG) "DEBUG" else "RELEASE"}, type=${error.javaClass.simpleName}): ${error.message}"
    )
}
