package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.BuildConfig
import com.example.R
import com.example.data.GoogleAuthHelper
import com.example.data.VerifiedGoogleAccount
import com.example.ui.theme.WaTealHeader

private const val SECRET_KEY_HOLD_MS = 15_000L

@Composable
fun LoginScreen(
    errorMessage: String?,
    adminMasterLoginEnabled: Boolean,
    isAdminLoggingIn: Boolean,
    onGoogleLoginSuccess: (VerifiedGoogleAccount) -> Unit,
    onAdminMasterLogin: (password: String) -> Unit,
    onLoginError: (String?) -> Unit,
    pendingMasterGoogleUser: String? = null,
    onMasterGoogleLoginSuccess: (VerifiedGoogleAccount) -> Unit = onGoogleLoginSuccess,
    onCancelPendingMasterGoogle: (String?) -> Unit = { onLoginError(it) }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isAuthenticating by remember { mutableStateOf(false) }

    var showSecurityKeyDialog by remember { mutableStateOf(false) }
    var securityKeyInput by remember { mutableStateOf("") }
    var showSecurityKeyText by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        isAuthenticating = true
        GoogleAuthHelper.attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthorized = { account ->
                isAuthenticating = false
                onGoogleLoginSuccess(account)
            },
            onRejectedOrUnauthenticated = { rejectedMsg ->
                isAuthenticating = false
                if (!rejectedMsg.isNullOrBlank()) {
                    onLoginError(rejectedMsg)
                }
            },
            scope = scope
        )
    }

    LaunchedEffect(pendingMasterGoogleUser) {
        val targetUser = pendingMasterGoogleUser ?: return@LaunchedEffect
        showSecurityKeyDialog = false
        securityKeyInput = ""
        showSecurityKeyText = false
        isAuthenticating = true
        GoogleAuthHelper.onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthorized = { account ->
                isAuthenticating = false
                onMasterGoogleLoginSuccess(account)
            },
            onAuthError = { msg ->
                isAuthenticating = false
                onCancelPendingMasterGoogle(msg)
            },
            onAuthCancelled = {
                isAuthenticating = false
                onCancelPendingMasterGoogle(null)
            },
            scope = scope,
            expectedUser = targetUser
        )
    }

    val busy = isAuthenticating || isAdminLoggingIn
    val bgColor = MaterialTheme.colorScheme.background
    val footerAuthorColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.88f)
    val footerVersionColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.70f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .systemBarsPadding()
            .imePadding()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .widthIn(max = 360.dp)
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 88.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                shadowElevation = 6.dp,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
                color = Color.White,
                modifier = Modifier.size(124.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.aksara_logo),
                    contentDescription = "AKSARA Logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                )
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = "AKSARA",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 3.sp,
                color = MaterialTheme.colorScheme.onBackground
            )

            if (!errorMessage.isNullOrBlank() && !showSecurityKeyDialog) {
                Spacer(Modifier.height(16.dp))
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("login_error_text")
                    )
                }
            }

            Spacer(Modifier.height(26.dp))

            Button(
                onClick = {
                    onLoginError(null)
                    isAuthenticating = true
                    GoogleAuthHelper.onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManager,
                        onAuthorized = { account ->
                            isAuthenticating = false
                            onGoogleLoginSuccess(account)
                        },
                        onAuthError = { msg ->
                            isAuthenticating = false
                            onLoginError(msg)
                        },
                        onAuthCancelled = {
                            isAuthenticating = false
                        },
                        scope = scope
                    )
                },
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = WaTealHeader),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("google_signin_button")
            ) {
                if (isAuthenticating) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Signing in...",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                } else {
                    Surface(
                        shape = CircleShape,
                        color = Color.White,
                        modifier = Modifier.size(26.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "G",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = WaTealHeader
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Continue with Google",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 14.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 24.dp, vertical = 4.dp)
                    .pointerInput(adminMasterLoginEnabled, busy) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            if (!adminMasterLoginEnabled || busy) return@awaitEachGesture
                            val releasedBeforeTimeout = withTimeoutOrNull(SECRET_KEY_HOLD_MS) {
                                waitForUpOrCancellation()
                                true
                            }
                            if (releasedBeforeTimeout == null) {
                                onLoginError(null)
                                securityKeyInput = ""
                                showSecurityKeyText = false
                                showSecurityKeyDialog = true
                            }
                        }
                    }
                    .testTag("login_powered_by_footer")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "Powered by Rahul Yadav",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp,
                        color = footerAuthorColor,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "AKSARA Version ${BuildConfig.VERSION_NAME}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.4.sp,
                        color = footerVersionColor,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("login_version_footer")
                    )
                }
            }
        }
    }

    if (showSecurityKeyDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!isAdminLoggingIn) {
                    showSecurityKeyDialog = false
                    securityKeyInput = ""
                    onLoginError(null)
                }
            },
            title = {
                Text(
                    text = "Security Key",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("security_key_dialog")
                ) {
                    OutlinedTextField(
                        value = securityKeyInput,
                        onValueChange = {
                            securityKeyInput = it
                            onLoginError(null)
                        },
                        label = { Text("Security Key") },
                        trailingIcon = {
                            IconButton(onClick = { showSecurityKeyText = !showSecurityKeyText }) {
                                Icon(
                                    imageVector = if (showSecurityKeyText) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showSecurityKeyText) "Hide" else "Show"
                                )
                            }
                        },
                        singleLine = true,
                        visualTransformation = if (showSecurityKeyText) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (!busy) {
                                    onAdminMasterLogin(securityKeyInput)
                                }
                            }
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_password_input")
                    )

                    if (!errorMessage.isNullOrBlank()) {
                        Text(
                            text = errorMessage,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("login_error_text")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { onAdminMasterLogin(securityKeyInput) },
                    enabled = !busy && securityKeyInput.isNotBlank(),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("admin_login_submit_button")
                ) {
                    if (isAdminLoggingIn) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text("Continue", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        showSecurityKeyDialog = false
                        securityKeyInput = ""
                        onLoginError(null)
                    },
                    enabled = !isAdminLoggingIn,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}
