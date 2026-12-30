package com.example.data

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

private const val AUTH_TAG = "JkJobAuth"

data class FirebaseConfigStatus(
    val isConfigured: Boolean,
    val databaseId: String,
    val hasWebClientId: Boolean,
    val packageName: String,
)

fun inspectFirebaseConfig(context: Context): FirebaseConfigStatus {
    val dbId = try {
        context.getString(R.string.firestore_database_id).trim()
    } catch (_: Exception) {
        ""
    }
    val webClientId = try {
        context.getString(R.string.default_web_client_id).trim()
    } catch (_: Exception) {
        ""
    }
    val validDb = dbId.isNotBlank() && !dbId.contains("placeholder", ignoreCase = true)
    val validClient = webClientId.isNotBlank() && !webClientId.contains("placeholder", ignoreCase = true)
    return FirebaseConfigStatus(
        isConfigured = validDb && validClient,
        databaseId = dbId,
        hasWebClientId = validClient,
        packageName = context.packageName,
    )
}

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope,
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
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
            val credential = credentialManager.getCredential(activity, request).credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: (String) -> Unit,
    scope: CoroutineScope,
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In because no active screen context was found.")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id).trim()
    } catch (_: Exception) {
        ""
    }
    if (clientId.isBlank()) {
        onAuthError("Google Sign-In is missing default_web_client_id. Check Firebase setup and google-services.json.")
        return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val credential = credentialManager.getCredential(activity, request).credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type returned by Google Play services.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(AUTH_TAG, "Google Sign-In cancelled or dismissed: ${e.message}", e)
            onAuthCancelled(
                "Sign-in was cancelled. If you did not close the prompt, check that this app's SHA-1 certificate is registered in Firebase Authentication."
            )
        } catch (e: NoCredentialException) {
            Log.w(AUTH_TAG, "No Google credential available: ${e.message}", e)
            onAuthError(
                "No Google account was found on this device. Add a Google account in device Settings and tap Sign in with Google again."
            )
        } catch (e: GetCredentialProviderConfigurationException) {
            Log.e(AUTH_TAG, "Credential provider misconfigured", e)
            onAuthError(
                "Google Play services Credential Provider is unavailable or misconfigured on this device."
            )
        } catch (e: GetCredentialException) {
            Log.e(AUTH_TAG, "Credential request failed", e)
            onAuthError("Google Sign-In failed: ${e.errorMessage ?: e.localizedMessage ?: e.type}")
        } catch (e: FirebaseAuthException) {
            Log.e(AUTH_TAG, "FirebaseAuth rejected Google token: ${e.errorCode}", e)
            onAuthError("Firebase Authentication error (${e.errorCode}): ${e.localizedMessage ?: "Sign-in denied."}")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Sign in failed. Check internet connection and Firebase setup.")
        }
    }
}

fun sendPhoneVerificationOtp(
    context: Context,
    phoneRaw: String,
    onCodeSent: (verificationId: String, token: PhoneAuthProvider.ForceResendingToken) -> Unit,
    onAutoVerified: (PhoneAuthCredential) -> Unit,
    onError: (String) -> Unit,
) {
    val activity = context.findActivity() ?: run {
        onError("Cannot start SMS verification without an active screen.")
        return
    }
    val normalized = PhoneUtils.normalizePhone(phoneRaw)
    if (normalized.isEmpty()) {
        onError("Enter a valid 10-digit Indian mobile number (normalized to +91).")
        return
    }
    val e164Phone = "+$normalized"

    val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
        override fun onVerificationCompleted(credential: PhoneAuthCredential) {
            onAutoVerified(credential)
        }

        override fun onVerificationFailed(e: FirebaseException) {
            val message = when (e) {
                is FirebaseAuthException -> when (e.errorCode) {
                    "ERROR_OPERATION_NOT_ALLOWED" ->
                        "Phone OTP (+91 SMS) is not enabled yet. Enable Phone provider in Firebase Console → Authentication → Sign-in method."
                    "ERROR_MISSING_CLIENT_IDENTIFIER", "ERROR_INVALID_APP_CREDENTIAL" ->
                        "App verification / reCAPTCHA failed. Ensure SHA-1 & SHA-256 fingerprints are registered in Firebase Console and Play Integrity / reCAPTCHA is enabled."
                    "ERROR_QUOTA_EXCEEDED" ->
                        "SMS quota exceeded for this Firebase project. Try again later or use a Firebase Console test phone number."
                    else -> "Phone OTP failed (${e.errorCode}): ${e.localizedMessage ?: "Verification error."}"
                }
                else -> e.localizedMessage ?: "Phone OTP verification failed. Enable Phone Auth in Firebase Console."
            }
            Log.w(AUTH_TAG, "Phone OTP failed: ${e.message}", e)
            onError(message)
        }

        override fun onCodeSent(
            verificationId: String,
            token: PhoneAuthProvider.ForceResendingToken,
        ) {
            onCodeSent(verificationId, token)
        }
    }

    try {
        val options = PhoneAuthOptions.newBuilder(Firebase.auth)
            .setPhoneNumber(e164Phone)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
            .build()
        PhoneAuthProvider.verifyPhoneNumber(options)
    } catch (e: Exception) {
        Log.e(AUTH_TAG, "Unable to initiate PhoneAuthProvider", e)
        onError(e.localizedMessage ?: "Could not start Phone OTP verification.")
    }
}

suspend fun linkOrSignInWithPhoneOtp(
    verificationId: String,
    smsCode: String,
): Result<Unit> = try {
    val cleanCode = smsCode.filter { it.isDigit() }
    require(cleanCode.length == 6) { "Enter the 6-digit SMS OTP code." }
    val credential = PhoneAuthProvider.getCredential(verificationId, cleanCode)
    val user = Firebase.auth.currentUser
    if (user != null) {
        user.linkWithCredential(credential).await()
    } else {
        Firebase.auth.signInWithCredential(credential).await()
    }
    Result.success(Unit)
} catch (e: CancellationException) {
    throw e
} catch (e: FirebaseAuthException) {
    val friendly = when (e.errorCode) {
        "ERROR_INVALID_VERIFICATION_CODE" -> "Incorrect 6-digit OTP code. Please check and try again."
        "ERROR_SESSION_EXPIRED" -> "OTP expired. Request a new SMS code."
        "ERROR_CREDENTIAL_ALREADY_IN_USE", "ERROR_PROVIDER_ALREADY_LINKED" ->
            "This mobile number is already verified or linked to another account."
        else -> "OTP verification failed (${e.errorCode}): ${e.localizedMessage ?: "Try again."}"
    }
    Result.failure(IllegalStateException(friendly, e))
} catch (e: Exception) {
    Result.failure(e)
}

fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {},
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
