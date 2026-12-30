package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SecuritySettings

@Composable
fun CompactSecurityCard(
    security: SecuritySettings,
    isAdmin: Boolean,
    masterLoginEnabled: Boolean,
    onToggleMasterLogin: (Boolean) -> Unit,
    onOpenMasterPassDialog: () -> Unit,
    onUpdateAppPin: (oldOrMasterPin: String, newPin: String, biometricVerified: Boolean) -> Boolean,
    onToggleAppLock: (enabled: Boolean, oldOrMasterPin: String, biometricVerified: Boolean) -> Boolean,
    onToggleAppBiometric: (Boolean) -> Unit,
    onUpdateNotesPin: (oldOrMasterPin: String, newPin: String, biometricVerified: Boolean) -> Boolean,
    onToggleNotesLock: (enabled: Boolean, oldOrMasterPin: String, biometricVerified: Boolean) -> Boolean,
    onUpdateChatPin: (oldOrMasterPin: String, newPin: String, biometricVerified: Boolean) -> Boolean = { _, _, _ -> false },
    onToggleChatLock: (enabled: Boolean, oldOrMasterPin: String, biometricVerified: Boolean) -> Boolean = { _, _, _ -> false },
    onLockAppNow: () -> Unit
) {
    val context = LocalContext.current
    val biometricSupported = remember(context) { BiometricHelper.canAuthenticate(context) }
    var showAppPinDialog by remember { mutableStateOf(false) }
    var showNotesPinDialog by remember { mutableStateOf(false) }
    var showChatPinDialog by remember { mutableStateOf(false) }

    var showSecurityMenuDialog by remember { mutableStateOf(false) }

    val appLockActive = security.lockOnStart || security.pin.isNotBlank()
    val notesLockActive = security.lockNotes
    val chatLockActive = security.lockChat
    val activeCount = (if (appLockActive) 1 else 0) + (if (notesLockActive) 1 else 0) +
        (if (chatLockActive) 1 else 0) + (if (isAdmin && masterLoginEnabled) 1 else 0)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        onClick = { showSecurityMenuDialog = true },
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .heightIn(min = 52.dp)
            .testTag("account_compact_password_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Security",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Security",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Surface(
                    shape = CircleShape,
                    color = if (activeCount > 0) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = if (activeCount > 0) "$activeCount ON" else "All OFF",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (activeCount > 0) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = "Open ▾",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }
    }

    if (showSecurityMenuDialog) {
        AlertDialog(
            onDismissRequest = { showSecurityMenuDialog = false },
            title = {
                Text(
                    text = "🔒 Security Options",
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isAdmin) {
                        Text(
                            text = "Admin Controls",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onToggleMasterLogin(!masterLoginEnabled) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_master_enable_switch")
                            ) {
                                Text(
                                    text = if (masterLoginEnabled) "🛡️ Master ON" else "🔒 Master OFF",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    showSecurityMenuDialog = false
                                    onOpenMasterPassDialog()
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_master_password_btn")
                            ) {
                                Text(
                                    text = "🔑 Master Pass",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Text(
                        text = "App, Notes & Chat Locks",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            showSecurityMenuDialog = false
                            showAppPinDialog = true
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("compact_app_lock_btn")
                    ) {
                        Text(
                            text = if (appLockActive) "🔒 App Lock & Fingerprint (ON)" else "🔓 App Lock & Fingerprint (OFF)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            showSecurityMenuDialog = false
                            showNotesPinDialog = true
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("compact_notes_lock_btn")
                    ) {
                        Text(
                            text = if (notesLockActive) "📝 Notes Lock (ON)" else "🔓 Notes Lock (OFF)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            showSecurityMenuDialog = false
                            showChatPinDialog = true
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("compact_chat_lock_btn")
                    ) {
                        Text(
                            text = if (chatLockActive) "💬 Chat Lock (ON)" else "🔓 Chat Lock (OFF)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showSecurityMenuDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Close")
                }
            }
        )
    }

    if (showAppPinDialog) {
        PasswordPinChangeDialog(
            title = "🔒 App Lock & Fingerprint",
            subtitle = "",
            isLockActive = appLockActive,
            showLockNow = true,
            lockNowLabel = "🔒 Lock App Now",
            enableNowLabel = "🔒 Enable App Lock (ON)",
            removeLockLabel = "🔓 Remove App Lock & Password (OFF)",
            showBiometricOption = biometricSupported,
            biometricEnabled = security.biometricAppLock,
            onToggleBiometric = onToggleAppBiometric,
            onLockNow = {
                showAppPinDialog = false
                onLockAppNow()
            },
            onEnableLock = {
                onToggleAppLock(true, "", false)
            },
            onSave = { oldPin, newPin, biometricOk ->
                onUpdateAppPin(oldPin, newPin, biometricOk)
            },
            onToggleOff = if (appLockActive) {
                { oldPin, biometricOk -> onToggleAppLock(false, oldPin, biometricOk) }
            } else null,
            onDismiss = { showAppPinDialog = false }
        )
    }

    if (showNotesPinDialog) {
        NotesPinSetupDialog(
            security = security,
            onSave = onUpdateNotesPin,
            onToggleNotesLock = onToggleNotesLock,
            onDismiss = { showNotesPinDialog = false }
        )
    }

    if (showChatPinDialog) {
        ChatPinSetupDialog(
            security = security,
            onUpdateChatPin = onUpdateChatPin,
            onToggleChatLock = onToggleChatLock,
            onDismiss = { showChatPinDialog = false }
        )
    }
}

@Composable
fun CompactPasswordBar(
    security: SecuritySettings,
    onUpdateAppPin: (oldOrMasterPin: String, newPin: String, biometricVerified: Boolean) -> Boolean,
    onToggleAppLock: (enabled: Boolean, oldOrMasterPin: String, biometricVerified: Boolean) -> Boolean,
    onToggleAppBiometric: (Boolean) -> Unit,
    onUpdateNotesPin: (oldOrMasterPin: String, newPin: String, biometricVerified: Boolean) -> Boolean,
    onToggleNotesLock: (enabled: Boolean, oldOrMasterPin: String, biometricVerified: Boolean) -> Boolean,
    onLockAppNow: () -> Unit
) {
    CompactSecurityCard(
        security = security,
        isAdmin = false,
        masterLoginEnabled = false,
        onToggleMasterLogin = {},
        onOpenMasterPassDialog = {},
        onUpdateAppPin = onUpdateAppPin,
        onToggleAppLock = onToggleAppLock,
        onToggleAppBiometric = onToggleAppBiometric,
        onUpdateNotesPin = onUpdateNotesPin,
        onToggleNotesLock = onToggleNotesLock,
        onLockAppNow = onLockAppNow
    )
}

@Composable
fun ChatPinSetupDialog(
    security: SecuritySettings,
    onUpdateChatPin: (oldOrMasterPin: String, newPin: String, biometricVerified: Boolean) -> Boolean,
    onToggleChatLock: (enabled: Boolean, oldOrMasterPin: String, biometricVerified: Boolean) -> Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val biometricSupported = remember(context) { BiometricHelper.canAuthenticate(context) }

    PasswordPinChangeDialog(
        title = "💬 Chat Lock Settings",
        subtitle = "",
        isLockActive = security.lockChat,
        showLockNow = false,
        enableNowLabel = "🔒 Enable Chat Lock (ON)",
        removeLockLabel = "🔓 Remove Chat Lock & Password (OFF)",
        showBiometricOption = false,
        biometricEnabled = biometricSupported && security.biometricAppLock,
        onToggleBiometric = null,
        onLockNow = {},
        onEnableLock = { onToggleChatLock(true, "", false) },
        onSave = { oldPin, newPin, biometricOk ->
            onUpdateChatPin(oldPin, newPin, biometricOk)
        },
        onToggleOff = if (security.lockChat) {
            { oldPin, biometricOk -> onToggleChatLock(false, oldPin, biometricOk) }
        } else null,
        onDismiss = onDismiss
    )
}

@Composable
fun NotesPinSetupDialog(
    security: SecuritySettings,
    onSave: (oldPin: String, newPin: String, biometricVerified: Boolean) -> Boolean,
    onToggleNotesLock: (enabled: Boolean, oldPin: String, biometricVerified: Boolean) -> Boolean,
    onDismiss: () -> Unit
) {
    PasswordPinChangeDialog(
        title = "📝 Notes Lock Settings",
        subtitle = "",
        isLockActive = security.lockNotes,
        showLockNow = false,
        enableNowLabel = "🔒 Enable Notes Lock (ON)",
        removeLockLabel = "🔓 Remove Notes Lock & Password (OFF)",
        showBiometricOption = false,
        biometricEnabled = security.biometricAppLock,
        onToggleBiometric = null,
        onLockNow = {},
        onEnableLock = { onToggleNotesLock(true, "", false) },
        onSave = onSave,
        onToggleOff = if (security.lockNotes) {
            { oldPin, biometricOk -> onToggleNotesLock(false, oldPin, biometricOk) }
        } else null,
        onDismiss = onDismiss
    )
}

@Composable
private fun PasswordPinChangeDialog(
    title: String,
    subtitle: String,
    isLockActive: Boolean,
    showLockNow: Boolean,
    lockNowLabel: String = "🔒 Lock App Now",
    enableNowLabel: String = "🔒 Enable Lock (ON)",
    removeLockLabel: String = "🔓 Remove Lock & Password (OFF)",
    showBiometricOption: Boolean = false,
    biometricEnabled: Boolean = false,
    onToggleBiometric: ((Boolean) -> Unit)? = null,
    onLockNow: () -> Unit,
    onEnableLock: () -> Boolean,
    onSave: (oldPin: String, newPin: String, biometricVerified: Boolean) -> Boolean,
    onToggleOff: ((oldPin: String, biometricVerified: Boolean) -> Boolean)?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val canBiometric = remember(context) { BiometricHelper.canAuthenticate(context) }
    var oldPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val oldValid = oldPin.trim().isNotEmpty()
    val newClean = newPin.trim()
    val newValid = newClean.isEmpty() || newClean.length >= 4

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = CircleShape,
                    color = if (isLockActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = if (isLockActive) "ON 🔒" else "OFF 🔓",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isLockActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (subtitle.isNotBlank()) {
                    Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                if (showBiometricOption && onToggleBiometric != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "👆 Fingerprint Unlock",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = biometricEnabled,
                                onCheckedChange = onToggleBiometric,
                                modifier = Modifier.testTag("app_lock_biometric_switch")
                            )
                        }
                    }
                }

                if (!isLockActive) {
                    Button(
                        onClick = {
                            if (onEnableLock()) {
                                onDismiss()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lock_enable_btn")
                    ) {
                        Text(enableNowLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                } else if (showLockNow) {
                    Button(
                        onClick = onLockNow,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lock_app_now_btn")
                    ) {
                        Text(lockNowLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                OutlinedTextField(
                    value = oldPin,
                    onValueChange = { raw ->
                        oldPin = raw
                        errorMsg = null
                    },
                    label = { Text("Old Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("old_four_digit_pin_input")
                )

                OutlinedTextField(
                    value = newPin,
                    onValueChange = { raw ->
                        newPin = raw
                        errorMsg = null
                    },
                    label = { Text("New Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_four_digit_pin_input")
                )

                if (onToggleOff != null) {
                    OutlinedButton(
                        onClick = {
                            when {
                                oldValid -> {
                                    if (onToggleOff(oldPin, false)) {
                                        onDismiss()
                                    } else {
                                        errorMsg = "Old password is incorrect."
                                    }
                                }
                                canBiometric -> {
                                    BiometricHelper.authenticate(
                                        context = context,
                                        title = "Remove Lock",
                                        subtitle = "",
                                        negativeButtonText = "Cancel",
                                        onSuccess = {
                                            if (onToggleOff("", true)) {
                                                onDismiss()
                                            }
                                        },
                                        onError = { msg -> errorMsg = msg }
                                    )
                                }
                                else -> {
                                    errorMsg = "Enter old password."
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("lock_remove_btn")
                    ) {
                        Text(removeLockLabel, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                    }
                }

                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg.orEmpty(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        !newValid -> errorMsg = "Enter a valid new password."
                        oldValid -> {
                            if (onSave(oldPin, newClean, false)) {
                                onDismiss()
                            } else {
                                errorMsg = "Old password is incorrect."
                            }
                        }
                        canBiometric -> {
                            BiometricHelper.authenticate(
                                context = context,
                                title = "Update Password",
                                subtitle = "",
                                negativeButtonText = "Cancel",
                                onSuccess = {
                                    if (onSave("", newClean, true)) {
                                        onDismiss()
                                    }
                                },
                                onError = { msg -> errorMsg = msg }
                            )
                        }
                        else -> errorMsg = "Enter old password."
                    }
                },
                enabled = newValid && (oldValid || canBiometric),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("four_digit_pin_setup_save")
            ) {
                Text(if (newClean.isEmpty()) "Reset" else if (canBiometric && !oldValid) "👆 Fingerprint Save" else "Save")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}
