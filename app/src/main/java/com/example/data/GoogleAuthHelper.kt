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
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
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

    fun canAccountAccessTargetUser(account: VerifiedGoogleAccount?, targetUser: String): Boolean {
        if (account == null) return false
        return when (targetUser) {
            AuthCredentials.USER_RAHUL -> account.userName == AuthCredentials.USER_RAHUL
            AuthCredentials.USER_AKSHANSHI ->
                account.userName == AuthCredentials.USER_AKSHANSHI ||
                    account.userName == AuthCredentials.USER_RAHUL
            else -> false
        }
    }

    fun verifyAuthorizedFirebaseUserForExpected(
        user: FirebaseUser?,
        expectedUser: String?
    ): VerifiedGoogleAccount? {
        val verified = verifyAuthorizedFirebaseUser(user) ?: return null
        if (expectedUser != null && !canAccountAccessTargetUser(verified, expectedUser)) return null
        return verified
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
                        "❌ Only authorized Gmail accounts can sign in."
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
                            "❌ Only authorized Gmail accounts can sign in."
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
        onAuthCancelled: () -> Unit = {},
        expectedUser: String? = null
    ) {
        val activity = context.findActivity() ?: run {
            onAuthError("⚠️ Unable to open sign-in. Please reopen the app.")
            return
        }
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onAuthError("⚠️ Google Sign-In is temporarily unavailable.")
            return
        }

        scope.launch {
            try {
                // For Security Key pairing, first attempt fast auto-select with already-authorized accounts
                if (expectedUser != null && clientId.isNotBlank()) {
                    val autoOption = GetGoogleIdOption.Builder()
                        .setFilterByAuthorizedAccounts(true)
                        .setServerClientId(clientId)
                        .setAutoSelectEnabled(true)
                        .build()
                    val autoRequest = GetCredentialRequest.Builder()
                        .addCredentialOption(autoOption)
                        .build()
                    val autoMatched = try {
                        val autoCred = credentialManager.getCredential(activity, autoRequest).credential
                        if (autoCred is CustomCredential && autoCred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                            val token = GoogleIdTokenCredential.createFrom(autoCred.data).idToken
                            val authResult = Firebase.auth
                                .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                                .await()
                            verifyAuthorizedFirebaseUserForExpected(authResult.user, expectedUser)
                        } else null
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    if (autoMatched != null) {
                        onAuthorized(autoMatched)
                        return@launch
                    }
                }

                val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(signInOption)
                    .build()
                val cred = credentialManager.getCredential(activity, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    val authResult = Firebase.auth
                        .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                        .await()
                    val fbUser = authResult.user
                    val verified = verifyAuthorizedFirebaseUser(fbUser)
                    if (verified == null) {
                        val reason = if (fbUser != null && !fbUser.isEmailVerified) {
                            "❌ Email is not verified. Please sign in with a verified Gmail account."
                        } else {
                            "❌ Access Denied! Only authorized Gmail accounts can sign in."
                        }
                        signOutInternal(credentialManager)
                        onAuthError(reason)
                    } else if (expectedUser != null && !canAccountAccessTargetUser(verified, expectedUser)) {
                        val expectedEmail = AuthCredentials.authorizedEmailOf(expectedUser)
                        signOutInternal(credentialManager)
                        onAuthError("❌ Please sign in with $expectedEmail to sync this account.")
                    } else {
                        onAuthorized(verified)
                    }
                } else {
                    onAuthError("⚠️ Google credential is invalid. Please try again.")
                }
            } catch (_: GetCredentialCancellationException) {
                onAuthCancelled()
            } catch (_: GetCredentialInterruptedException) {
                onAuthCancelled()
            } catch (e: CancellationException) {
                throw e
            } catch (_: NoCredentialException) {
                onAuthError("⚠️ No Google account found on this device. Add a Gmail account and try again.")
            } catch (_: GetCredentialUnsupportedException) {
                onAuthError("⚠️ Google Sign-In is unavailable on this device.")
            } catch (_: GetCredentialProviderConfigurationException) {
                onAuthError("⚠️ Google Sign-In services unavailable. Please update Google Play Services.")
            } catch (e: Exception) {
                Log.e("Auth", "Google Sign-In failed", e)
                onAuthError("⚠️ Sign-In failed. Check internet connection and try again.")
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
