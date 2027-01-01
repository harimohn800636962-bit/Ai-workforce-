package com.example.core

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

private const val TAG = "AppCheckInit"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"

/**
 * Debug-only App Check provider installer.
 * Physically excluded from release APKs via `debugImplementation(libs.firebase.appcheck.debug)`.
 */
internal fun installVariantAppCheckProvider(context: Context): String {
    val appCheck = FirebaseAppCheck.getInstance()
    appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
    appCheck.setTokenAutoRefreshEnabled(true)
    Log.d(TAG, "Installed DebugAppCheckProviderFactory (tokenAutoRefresh=true).")
    return "DebugAppCheckProviderFactory (DEBUG)"
}

/**
 * Debug-only helper allowing a developer testing on a phone without PC/ADB
 * to copy this device's locally generated App Check debug secret to the clipboard
 * for registration in Firebase Console. Never logs or displays the secret.
 */
internal fun readLocalDebugSecretForCopy(context: Context): String? {
    return try {
        val app = if (FirebaseApp.getApps(context).isEmpty()) return null else FirebaseApp.getInstance()
        val prefs = context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX${app.persistenceKey}",
            Context.MODE_PRIVATE
        )
        prefs.getString(DEBUG_SECRET_KEY, null)?.takeIf { it.isNotBlank() }
    } catch (_: Exception) {
        null
    }
}
