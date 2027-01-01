package com.example.core

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.MessageDigest

private const val AUTH_TAG = "Auth"

data class AppSigningInfo(
    val packageName: String,
    val sha1: String,
    val sha256: String
)

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun getAppSigningInfo(context: Context): AppSigningInfo {
    val pkg = context.packageName
    return try {
        val pm = context.packageManager
        val certBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo
            val sigs = if (signingInfo?.hasMultipleSigners() == true) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo?.signingCertificateHistory
            }
            sigs?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES)
            @Suppress("DEPRECATION")
            info.signatures?.firstOrNull()?.toByteArray()
        }

        if (certBytes == null) {
            AppSigningInfo(pkg, "Unavailable", "Unavailable")
        } else {
            AppSigningInfo(
                packageName = pkg,
                sha1 = hashBytes(certBytes, "SHA-1"),
                sha256 = hashBytes(certBytes, "SHA-256")
            )
        }
    } catch (e: Exception) {
        Log.w(AUTH_TAG, "Unable to read signing certificate fingerprint: ${e.message}")
        AppSigningInfo(pkg, "Unavailable", "Unavailable")
    }
}

private fun hashBytes(bytes: ByteArray, algorithm: String): String {
    val digest = MessageDigest.getInstance(algorithm).digest(bytes)
    return digest.joinToString(":") { "%02X".format(it) }
}

private fun resolveWebClientId(context: Context): String? =
    try {
        context.getString(R.string.default_web_client_id).takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        Log.e(AUTH_TAG, "default_web_client_id missing from generated resources", e)
        null
    }

// 1. Silent Auto-Sign-In on Startup (single credential option per request)
fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onAuthSuccess: (email: String?) -> Unit,
    onUnauthenticated: () -> Unit
) {
    val existing = Firebase.auth.currentUser
    if (existing != null) {
        onAuthSuccess(existing.email)
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = resolveWebClientId(context) ?: run {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val result = Firebase.auth
                    .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                    .await()
                if (result.user != null) {
                    onAuthSuccess(result.user?.email)
                } else {
                    onUnauthenticated()
                }
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(AUTH_TAG, "Silent auto sign-in did not match an authorized session: ${e.message}")
            onUnauthenticated()
        }
    }
}

// 2. Interactive Google Sign-In (single credential option per request)
fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onStatusUpdate: (String) -> Unit = {},
    onAuthSuccess: (email: String?) -> Unit,
    onAuthError: (message: String, showShaDiagnostics: Boolean) -> Unit,
    onAuthCancelled: (message: String, showShaDiagnostics: Boolean) -> Unit
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In without an Activity context.", false)
        return
    }
    val clientId = resolveWebClientId(context) ?: run {
        onAuthError(
            "Google Sign-In configuration is missing (default_web_client_id not found). Verify app/google-services.json is included in the build.",
            true
        )
        return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    onStatusUpdate("Opening Google account chooser...")
    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                onStatusUpdate("Verifying account with Firebase...")
                val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                val token = googleCred.idToken
                if (token.isBlank()) {
                    onAuthError("Google returned an empty ID token. Verify Web OAuth Client ID and SHA-1 configuration.", true)
                    return@launch
                }
                val result = Firebase.auth
                    .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                    .await()
                val signedInUser = result.user
                if (signedInUser != null) {
                    Log.d(AUTH_TAG, "Firebase Google Sign-In succeeded for uid=${signedInUser.uid}")
                    onAuthSuccess(signedInUser.email)
                } else {
                    onAuthError("Firebase authentication returned no user session. Please try again.", false)
                }
            } else {
                Log.e(AUTH_TAG, "Unexpected credential type: ${cred.type}")
                onAuthError("Unexpected credential type (${cred.type}). Please try signing in again.", false)
            }
        } catch (e: GetCredentialCancellationException) {
            // Note: Google Play services ALSO emits GetCredentialCancellationException when the APK's
            // SHA-1 signing certificate does not match the registered Android OAuth client.
            val signing = getAppSigningInfo(context)
            Log.w(
                AUTH_TAG,
                "Google Sign-In cancelled/rejected (pkg=${signing.packageName}, sha1=${signing.sha1}): ${e.message}",
                e
            )
            onAuthCancelled(
                "Sign-in did not complete. If you picked an account and returned here immediately, this APK's SHA-1 certificate is likely not registered in Firebase Console.",
                true
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: NoCredentialException) {
            Log.w(AUTH_TAG, "No Google credentials found on device: ${e.message}", e)
            onAuthError(
                "No Google account is available on this device. Add a Google account in Android Settings and try again.",
                false
            )
        } catch (e: FirebaseAuthException) {
            Log.e(AUTH_TAG, "Firebase Auth error (${e.errorCode}): ${e.message}", e)
            if (isAppCheckError(e)) {
                logServiceAppCheckFailure("Firebase Authentication", e)
                onAuthError(buildAppCheckRemediation("Firebase Authentication", e.message.orEmpty()), true)
            } else {
                onAuthError(
                    "Firebase sign-in failed (${e.errorCode}): ${e.localizedMessage ?: "Check Firebase Authentication settings."}",
                    e.errorCode.contains("UNAUTHORIZED", ignoreCase = true) ||
                        e.errorCode.contains("INVALID", ignoreCase = true)
                )
            }
        } catch (e: GetCredentialException) {
            Log.e(AUTH_TAG, "Credential Manager error (${e.type}): ${e.message}", e)
            onAuthError(
                "Google Sign-In error (${e.type}): ${e.localizedMessage ?: "Please check Play Services and SHA-1 configuration."}",
                true
            )
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Sign in failed. Please try again.", false)
        }
    }
}

// 3. Sign-Out Flow (clear Credential Manager state BEFORE signing out inside NonCancellable)
fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}
