package com.example.core

import android.content.Context
import android.util.Log
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"
private const val RELEASE_PROVIDER_RES = "app_check_release_provider"

/**
 * Release-only App Check provider installer.
 * Contains zero references to DebugAppCheckProviderFactory or debug tokens.
 *
 * Reads optional string resource `app_check_release_provider`:
 * - `"play_integrity"` -> uses PlayIntegrityAppCheckProviderFactory (recommended for Google Play production builds
 *   once Play Integrity API + release APK SHA-256 are registered in Firebase Console).
 * - `"recaptcha"` (default) -> uses RecaptchaAppCheckProviderFactory with the provisioned `recaptcha_site_key`
 *   in `firebase_applet_config.xml`.
 */
internal fun installVariantAppCheckProvider(context: Context): String {
    val appCheck = FirebaseAppCheck.getInstance()
    val providerResId = context.resources.getIdentifier(RELEASE_PROVIDER_RES, "string", context.packageName)
    val requestedProvider = if (providerResId != 0) {
        context.getString(providerResId).trim().lowercase()
    } else {
        "recaptcha"
    }

    return if (requestedProvider == "play_integrity") {
        appCheck.installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance())
        appCheck.setTokenAutoRefreshEnabled(true)
        Log.d(TAG, "Installed PlayIntegrityAppCheckProviderFactory (tokenAutoRefresh=true).")
        "PlayIntegrityAppCheckProviderFactory (RELEASE)"
    } else {
        val siteKeyResId = context.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", context.packageName)
        if (siteKeyResId != 0) {
            val siteKey = context.getString(siteKeyResId)
            if (siteKey.isNotBlank() && siteKey != "recaptcha-site-key-pending-publish") {
                appCheck.installAppCheckProviderFactory(RecaptchaAppCheckProviderFactory.getInstance(siteKey))
                appCheck.setTokenAutoRefreshEnabled(true)
                Log.d(TAG, "Installed RecaptchaAppCheckProviderFactory (tokenAutoRefresh=true).")
                "RecaptchaAppCheckProviderFactory (RELEASE)"
            } else {
                Log.e(TAG, "recaptcha_site_key is missing or pending publish; App Check provider not installed.")
                "Not Configured (recaptcha_site_key pending)"
            }
        } else {
            Log.e(TAG, "recaptcha_site_key string resource not found; App Check provider not installed.")
            "Not Configured (missing recaptcha_site_key)"
        }
    }
}

/** Release stub: always returns null. */
internal fun readLocalDebugSecretForCopy(context: Context): String? = null

