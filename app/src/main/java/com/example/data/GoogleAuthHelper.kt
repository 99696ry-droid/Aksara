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
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class VerifiedGoogleAccount(
    val userName: String,
    val email: String
)

private tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

object GoogleAuthHelper {

    fun verifyAuthorizedFirebaseUser(user: FirebaseUser?): VerifiedGoogleAccount? {
        if (user == null) return null
        val email = user.email?.trim().orEmpty()
        val resolvedUser = AuthCredentials.resolveUserByAuthorizedEmail(
            rawEmail = email,
            isEmailVerified = user.isEmailVerified
        ) ?: return null
        return VerifiedGoogleAccount(userName = resolvedUser, email = email)
    }

    fun attemptAutoSignIn(
        context: Context,
        credentialManager: CredentialManager,
        onAuthorized: (VerifiedGoogleAccount) -> Unit,
        onRejectedOrUnauthenticated: (String?) -> Unit,
        scope: CoroutineScope
    ) {
        val currentFbUser = runCatching { Firebase.auth.currentUser }.getOrNull()
        if (currentFbUser != null) {
            val verified = verifyAuthorizedFirebaseUser(currentFbUser)
            if (verified != null) {
                onAuthorized(verified)
            } else {
                scope.launch {
                    signOutInternal(credentialManager)
                    onRejectedOrUnauthenticated(
                        "❌ Yeh Gmail account authorized nahi hai. Sirf registered Gmail se sign-in karein."
                    )
                }
            }
            return
        }

        val activity = context.findActivity() ?: run {
            onRejectedOrUnauthenticated(null)
            return
        }
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onRejectedOrUnauthenticated(null)
            return
        }
        if (clientId.isBlank()) {
            onRejectedOrUnauthenticated(null)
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
                    val authResult = Firebase.auth
                        .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                        .await()
                    val verified = verifyAuthorizedFirebaseUser(authResult.user)
                    if (verified != null) {
                        onAuthorized(verified)
                    } else {
                        signOutInternal(credentialManager)
                        onRejectedOrUnauthenticated(
                            "❌ Access Denied! Yeh email (${authResult.user?.email ?: "Unknown"}) authorized nahi hai."
                        )
                    }
                } else {
                    onRejectedOrUnauthenticated(null)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onRejectedOrUnauthenticated(null)
            }
        }
    }

    fun onGoogleSignInClicked(
        context: Context,
        credentialManager: CredentialManager,
        onAuthorized: (VerifiedGoogleAccount) -> Unit,
        onAuthError: (String) -> Unit,
        scope: CoroutineScope,
        onAuthCancelled: () -> Unit = {}
    ) {
        val activity = context.findActivity() ?: run {
            onAuthError("Activity context nahi mila. App dubara kholein.")
            return
        }
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onAuthError("Google Sign-In configuration missing (default_web_client_id).")
            return
        }
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        scope.launch {
            try {
                val cred = credentialManager.getCredential(activity, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    val authResult = Firebase.auth
                        .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                        .await()
                    val fbUser = authResult.user
                    val verified = verifyAuthorizedFirebaseUser(fbUser)
                    if (verified != null) {
                        onAuthorized(verified)
                    } else {
                        val attemptedEmail = fbUser?.email ?: "Selected account"
                        val reason = if (fbUser != null && !fbUser.isEmailVerified) {
                            "❌ Email verify nahi hai ($attemptedEmail). Verified Gmail account se sign-in karein."
                        } else {
                            "❌ Access Denied ($attemptedEmail)! Sirf authorized Gmail accounts hi login kar sakte hain."
                        }
                        signOutInternal(credentialManager)
                        onAuthError(reason)
                    }
                } else {
                    onAuthError("⚠️ Google credential valid nahi hai.")
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
                onAuthCancelled()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Auth", "Google Sign-In failed", e)
                onAuthError(e.localizedMessage ?: "Google Sign-In fail ho gaya.")
            }
        }
    }

    fun signOut(
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onSignOutComplete: () -> Unit = {}
    ) {
        scope.launch {
            signOutInternal(credentialManager)
            onSignOutComplete()
        }
    }

    private suspend fun signOutInternal(credentialManager: CredentialManager) {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                runCatching { Firebase.auth.signOut() }
            }
        }
    }
}
