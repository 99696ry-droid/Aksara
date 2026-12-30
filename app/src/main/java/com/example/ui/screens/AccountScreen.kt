package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.credentials.CredentialManager
import com.example.data.AdminSystemBackupSummary
import com.example.data.AuthCredentials
import com.example.data.BackupSummaryCounts
import com.example.data.GoogleAuthHelper
import com.example.data.MediaUriHelper
import com.example.data.PlannerFormatting
import com.example.ui.PlannerUiState
import com.example.ui.components.CompactSecurityCard
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.SimpleTextInputDialog
import com.example.ui.components.UserAvatar
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccessBorder
import com.example.ui.theme.WaTealHeader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class AccountConfirmRequest(
    val title: String,
    val message: String,
    val confirmLabel: String = "Confirm",
    val isDestructive: Boolean = false,
    val action: () -> Unit
)

@Composable
fun AccountScreen(
    state: PlannerUiState,
    onToggleDarkMode: (Boolean) -> Unit,
    onLogout: () -> Unit,
    onUpdateProfile: (name: String, photoDataUrl: String?) -> Unit,
    onEditExamTitle: (String) -> Unit,
    onUpdateSecurityPin: (oldOrMasterPin: String, newPin: String, biometricVerified: Boolean) -> Boolean,
    onToggleAppLock: (enabled: Boolean, oldOrMasterPin: String, biometricVerified: Boolean) -> Boolean,
    onToggleAppBiometric: (Boolean) -> Unit,
    onUpdateNotesPin: (oldOrMasterPin: String, newPin: String, biometricVerified: Boolean) -> Boolean,
    onToggleNotesLock: (enabled: Boolean, oldOrMasterPin: String, biometricVerified: Boolean) -> Boolean,
    onUpdateChatPin: (oldOrMasterPin: String, newPin: String, biometricVerified: Boolean) -> Boolean,
    onToggleChatLock: (enabled: Boolean, oldOrMasterPin: String, biometricVerified: Boolean) -> Boolean,
    onLockNow: () -> Unit,
    onToggleAdminMasterEnabled: (Boolean) -> Unit,
    onUpdateAdminMasterPassword: (targetUser: String, newPassword: String) -> Unit,
    onResetAdminMasterPassword: (targetUser: String) -> Unit = {},
    onUpdateMasterLockPassword: (newPassword: String) -> Unit,
    onResetMasterLockPassword: () -> Unit = {},
    onCloudBackupNow: () -> Unit,
    onCloudRestoreNow: () -> Unit,
    buildWhatsAppReportText: () -> String,
    exportFullBackupJson: () -> String,
    importFullBackupJson: (String) -> Unit,
    previewBackupSummary: (String) -> BackupSummaryCounts?,
    onAdminSystemBackupNow: () -> Unit,
    onAdminSystemRestoreNow: () -> Unit,
    exportAdminSystemBackupJson: suspend () -> String,
    importAdminSystemBackupJson: (String) -> Unit,
    previewAdminSystemBackupSummary: (String) -> AdminSystemBackupSummary?,
    onShowMessage: (String) -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val data = state.plannerData
    val isAdminRahul = state.currentUser == AuthCredentials.USER_RAHUL

    var showEditProfileNameDialog by remember { mutableStateOf(false) }
    var showEditDashboardNameDialog by remember { mutableStateOf(false) }
    var showAdminPassDialog by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var pendingConfirm by remember { mutableStateOf<AccountConfirmRequest?>(null) }

    fun handlePickedProfileUri(uri: Uri?) {
        if (uri == null) return
        scope.launch {
            val dataUrl = withContext(Dispatchers.IO) {
                runCatching {
                    MediaUriHelper.encodeImageUriAsDataUrl(
                        contentResolver = context.contentResolver,
                        uri = uri,
                        maxDim = 512,
                        jpegQuality = 82
                    )
                }.getOrNull()
            }
            if (dataUrl != null) {
                pendingConfirm = AccountConfirmRequest(
                    title = "📷 Save New Profile Photo?",
                    message = "Save the selected photo as your Profile DP?",
                    confirmLabel = "Yes, Save Photo"
                ) {
                    onUpdateProfile(data.profile.name, dataUrl)
                }
            } else {
                onShowMessage("⚠️ Could not load photo")
            }
        }
    }

    val profilePhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        handlePickedProfileUri(uri)
    }
    val profileDocPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        handlePickedProfileUri(uri)
    }
    val profileFallbackPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        handlePickedProfileUri(uri)
    }

    fun launchDirectDpPicker() {
        runCatching {
            profilePhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }.onFailure {
            runCatching { profileDocPhotoPicker.launch(arrayOf("image/*")) }
                .onFailure {
                    runCatching { profileFallbackPhotoPicker.launch("image/*") }
                        .onFailure { onShowMessage("⚠️ Could not open photo picker") }
                }
        }
    }

    val exportFullBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(exportFullBackupJson().toByteArray(Charsets.UTF_8))
                    }
                }.onSuccess { onShowMessage("✅ Full backup file saved") }
                    .onFailure { onShowMessage("⚠️ Export failed") }
            }
        }
    }

    val importFullBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val readResult = readBoundedBackupText(context, uri)
                if (readResult.isTooLarge) {
                    onShowMessage("⚠️ Backup file exceeds 20 MB limit")
                    return@launch
                }
                val raw = readResult.content
                if (raw != null) {
                    val summary = previewBackupSummary(raw)
                    launch(Dispatchers.Main) {
                        val details = if (summary != null) {
                            "\n\nFound in backup:\n• Subjects/Planner: ${summary.subjectsCount}\n• Notes & Personal Work: ${summary.notesCount + summary.personalWorkCount}\n• Daily Tasks: ${summary.notesTasksCount + summary.dailyTaskTemplatesCount}\n• Test Records: ${summary.testRecordsCount}"
                        } else ""
                        pendingConfirm = AccountConfirmRequest(
                            title = "📂 Restore Full Backup?",
                            message = "Restore Notes, Day Planner, Subjects, and Study Time from the selected backup file?$details",
                            confirmLabel = "Yes, Restore"
                        ) { importFullBackupJson(raw) }
                    }
                } else {
                    onShowMessage("❌ Could not read backup file")
                }
            }
        }
    }

    val exportAdminSystemBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    val json = exportAdminSystemBackupJson()
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(json.toByteArray(Charsets.UTF_8))
                    }
                }.onSuccess { onShowMessage("🛡️ System backup file saved") }
                    .onFailure { onShowMessage("⚠️ System export failed") }
            }
        }
    }

    val importAdminSystemBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val readResult = readBoundedBackupText(context, uri)
                if (readResult.isTooLarge) {
                    onShowMessage("⚠️ Backup file exceeds 20 MB limit")
                    return@launch
                }
                val raw = readResult.content
                if (raw != null) {
                    val summary = previewAdminSystemBackupSummary(raw)
                    launch(Dispatchers.Main) {
                        if (summary == null) {
                            onShowMessage("❌ Invalid system backup file")
                        } else {
                            val totalSubjects = summary.adminSubjectsCount + summary.userSubjectsCount
                            val details = "\n\nIncludes:\n• Planner Items: $totalSubjects\n• Chat messages: ${summary.chatMessagesCount}"
                            pendingConfirm = AccountConfirmRequest(
                                title = "🛡️ Restore System Backup?",
                                message = "Restore complete system data, chat, and settings from this backup?$details",
                                confirmLabel = "Restore"
                            ) { importAdminSystemBackupJson(raw) }
                        }
                    }
                } else {
                    onShowMessage("❌ Could not read backup file")
                }
            }
        }
    }



    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Polished Profile Card
            item {
                val profileGrad = if (isDark) {
                    listOf(Color(0xFF1A251E), Color(0xFF131B16))
                } else {
                    listOf(Color(0xFFF6F9F4), Color(0xFFEAF2E7))
                }
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(profileGrad))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clickable {
                                        pendingConfirm = AccountConfirmRequest(
                                            title = "📷 Change Profile Photo?",
                                            message = "Open photo picker to choose a new profile photo?",
                                            confirmLabel = "Choose Photo"
                                        ) { launchDirectDpPicker() }
                                    }
                                    .testTag("account_profile_avatar")
                            ) {
                                UserAvatar(
                                    photoDataUrl = data.profile.photo,
                                    size = 48.dp,
                                    fallbackText = state.currentUser.orEmpty().take(1).uppercase(),
                                    borderColor = MaterialTheme.colorScheme.primary
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .align(Alignment.BottomEnd)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("📷", fontSize = 10.sp)
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .clickable { showEditProfileNameDialog = true }
                                        .testTag("account_profile_name_btn")
                                ) {
                                    Text(
                                        text = data.profile.name.ifBlank { state.currentUser.orEmpty() },
                                        fontWeight = FontWeight.Black,
                                        fontSize = 18.sp,
                                        letterSpacing = 0.2.sp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = "Edit Profile Name",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = if (isAdminRahul) WaTealHeader.copy(alpha = 0.14f) else MaterialTheme.colorScheme.secondaryContainer,
                                        shape = CircleShape
                                    ) {
                                        Text(
                                            text = if (isAdminRahul) "🛡️ Admin" else "✓ Verified",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isAdminRahul) WaTealHeader else MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = CircleShape
                                    ) {
                                        Text(
                                            text = if (state.loginMethod == "admin_master") "Security Key" else "Google",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .clickable { showEditDashboardNameDialog = true }
                                        .testTag("account_dashboard_name_btn")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = "🎯 Target: ${data.examTitle}",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Icon(
                                            imageVector = Icons.Filled.Edit,
                                            contentDescription = "Edit Target Name",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }

                                state.currentUserEmail?.takeIf { it.isNotBlank() }?.let { email ->
                                    Text(
                                        text = "${state.currentUser.orEmpty()} • $email",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = { showLogoutConfirm = true },
                            colors = ButtonDefaults.buttonColors(containerColor = StatusDanger),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(40.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("account_logout_button")
                        ) {
                            Text("Logout", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = Color.White)
                        }
                    }
                }
            }
        }



        // 2. Security Card (Category 1: Security)
        item {
            CompactSecurityCard(
                security = data.security,
                isAdmin = isAdminRahul,
                masterLoginEnabled = state.authConfig.adminMasterLoginEnabled,
                onToggleMasterLogin = { nextEnabled ->
                    pendingConfirm = AccountConfirmRequest(
                        title = if (nextEnabled) "🛡️ Enable Security Key?" else "🔒 Disable Security Key?",
                        message = if (nextEnabled) {
                            "Enable Security Key sign-in?"
                        } else {
                            "Disable Security Key sign-in? Only Google Sign-In will work after this."
                        },
                        confirmLabel = if (nextEnabled) "Turn ON" else "Turn OFF",
                        isDestructive = !nextEnabled
                    ) { onToggleAdminMasterEnabled(nextEnabled) }
                },
                onOpenMasterPassDialog = { showAdminPassDialog = true },
                onUpdateAppPin = onUpdateSecurityPin,
                onToggleAppLock = onToggleAppLock,
                onToggleAppBiometric = onToggleAppBiometric,
                onUpdateNotesPin = onUpdateNotesPin,
                onToggleNotesLock = onToggleNotesLock,
                onUpdateChatPin = onUpdateChatPin,
                onToggleChatLock = onToggleChatLock,
                onLockAppNow = {
                    pendingConfirm = AccountConfirmRequest(
                        title = "🔒 Lock App Now?",
                        message = "Do you want to lock the app right now?"
                    ) { onLockNow() }
                }
            )
        }

        // 3. Admin-Only Backup & Cloud Sync Card (Auto backup runs silently for both accounts)
        if (isAdminRahul) item {
            var showBackupPopup by remember { mutableStateOf(false) }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                onClick = { showBackupPopup = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 52.dp)
                    .testTag("account_full_backup_card")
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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Backup,
                            contentDescription = "Backup & Cloud Sync",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Backup & Cloud Sync",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (state.isBackupBusy) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(15.dp))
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
            }

            if (showBackupPopup) {
                AlertDialog(
                    onDismissRequest = { showBackupPopup = false },
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    textContentColor = MaterialTheme.colorScheme.onSurface,
                    title = {
                        Text(
                            text = "☁️ Backup & Cloud Sync",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, StatusSuccessBorder.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "🟢 Automatic Cloud Sync Active",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = if (isAdminRahul) "All user planners, chat, and settings sync & back up automatically in background."
                                               else "Your study data, tasks, notes, and chats sync & back up automatically in background.",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        showBackupPopup = false
                                        pendingConfirm = AccountConfirmRequest(
                                            title = if (isAdminRahul) "🛡️ Save System Backup?" else "☁️ Save Cloud Backup?",
                                            message = if (isAdminRahul) "Save full system backup (all users & settings) to cloud now?"
                                                      else "Save all your study data to the cloud now?",
                                            confirmLabel = "Backup"
                                        ) {
                                            if (isAdminRahul) onAdminSystemBackupNow() else onCloudBackupNow()
                                        }
                                    },
                                    enabled = !state.isBackupBusy,
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("account_cloud_backup_btn")
                                ) {
                                    Text("☁️ Backup", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        showBackupPopup = false
                                        pendingConfirm = AccountConfirmRequest(
                                            title = if (isAdminRahul) "⬇️ Restore System Backup?" else "⬇️ Restore Cloud Backup?",
                                            message = if (isAdminRahul) "Restore complete system data from the latest cloud backup?"
                                                      else "Restore all your data from the latest cloud backup?",
                                            confirmLabel = "Restore"
                                        ) {
                                            if (isAdminRahul) onAdminSystemRestoreNow() else onCloudRestoreNow()
                                        }
                                    },
                                    enabled = !state.isBackupBusy,
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("account_cloud_restore_btn")
                                ) {
                                    Text("⬇️ Restore", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        showBackupPopup = false
                                        if (isAdminRahul) {
                                            exportAdminSystemBackupLauncher.launch("AKSARA_System_Backup_${PlannerFormatting.todayIso()}.json")
                                        } else {
                                            exportFullBackupLauncher.launch("AKSARA_Full_Backup_${PlannerFormatting.todayIso()}.json")
                                        }
                                    },
                                    enabled = !state.isBackupBusy,
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("account_export_full_btn")
                                ) {
                                    Text("💾 Export", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        showBackupPopup = false
                                        if (isAdminRahul) {
                                            importAdminSystemBackupLauncher.launch(arrayOf("application/json", "*/*"))
                                        } else {
                                            importFullBackupLauncher.launch(arrayOf("application/json", "*/*"))
                                        }
                                    },
                                    enabled = !state.isBackupBusy,
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("account_import_full_btn")
                                ) {
                                    Text("📂 Import", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showBackupPopup = false }) { Text("Close") }
                    }
                )
            }
        }

        // 4. Ultra-Compact Single-Row Quick Controls: Theme + Alerts + Battery + Version
        item {
            val lifecycleOwner = LocalLifecycleOwner.current
            var notifsEnabled by remember {
                mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
            }
            var batteryUnrestricted by remember {
                mutableStateOf(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                        pm?.isIgnoringBatteryOptimizations(context.packageName) == true
                    } else true
                )
            }
            DisposableEffect(lifecycleOwner, context) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        notifsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
                        batteryUnrestricted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                            pm?.isIgnoringBatteryOptimizations(context.packageName) == true
                        } else true
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_alerts_health_card"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { onToggleDarkMode(!state.isDarkMode) },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("theme_mode_switch")
                    ) {
                        Text(
                            text = if (state.isDarkMode) "🌙 Dark" else "☀️ Light",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    }
                                } else {
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        setData(Uri.parse("package:${context.packageName}"))
                                    }
                                }
                                context.startActivity(intent)
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("account_notif_settings_btn")
                    ) {
                        Text(
                            text = if (notifsEnabled) "🔔 Alerts" else "🔔 Allow",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            runCatching {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                    context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                                }
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("account_battery_settings_btn")
                    ) {
                        Text(
                            text = "🔋 Battery",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("account_powered_by_footer")
        ) {
            Text(
                text = "Powered by Rahul Yadav",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Text(
                text = "AKSARA Version ${BuildConfig.VERSION_NAME}",
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }

    if (showEditProfileNameDialog) {
        SimpleTextInputDialog(
            title = "✏️ Change Profile Name",
            label = "Your Name",
            initialValue = data.profile.name,
            confirmLabel = "Next",
            onConfirm = { newName ->
                showEditProfileNameDialog = false
                val clean = newName.trim()
                if (clean.isNotBlank()) {
                    pendingConfirm = AccountConfirmRequest(
                        title = "👤 Save Profile Name?",
                        message = "Update profile name to \"$clean\"?"
                    ) { onUpdateProfile(clean, null) }
                }
            },
            onDismiss = { showEditProfileNameDialog = false }
        )
    }

    if (showEditDashboardNameDialog) {
        SimpleTextInputDialog(
            title = "🎯 Change Dashboard Name",
            label = "Dashboard Heading",
            initialValue = data.examTitle,
            confirmLabel = "Next",
            onConfirm = { newTitle ->
                showEditDashboardNameDialog = false
                val clean = newTitle.trim()
                if (clean.isNotBlank()) {
                    pendingConfirm = AccountConfirmRequest(
                        title = "🎯 Save Dashboard Name?",
                        message = "Update dashboard heading to \"$clean\"?"
                    ) { onEditExamTitle(clean) }
                }
            },
            onDismiss = { showEditDashboardNameDialog = false }
        )
    }

    if (showAdminPassDialog) {
        var passTarget by remember { mutableStateOf("admin_login") }
        var newPassInput by remember { mutableStateOf("") }
        val masterLoginOn = state.authConfig.adminMasterLoginEnabled
        Dialog(onDismissRequest = { showAdminPassDialog = false }) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 350.dp)
                    .testTag("admin_master_pass_dialog")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "🔑 Master Password & Login",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )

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
                                text = "Password Login Access",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Switch(
                                checked = masterLoginOn,
                                onCheckedChange = { nextEnabled ->
                                    pendingConfirm = AccountConfirmRequest(
                                        title = if (nextEnabled) "Enable Password Login?" else "Remove Password Login?",
                                        message = if (nextEnabled) {
                                            "Allow signing in with password?"
                                        } else {
                                            "Turn off password login? Only Google Sign-In will work."
                                        },
                                        confirmLabel = if (nextEnabled) "Turn ON" else "Turn OFF",
                                        isDestructive = !nextEnabled
                                    ) { onToggleAdminMasterEnabled(nextEnabled) }
                                },
                                modifier = Modifier.testTag("admin_master_enable_switch")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val options = listOf(
                            "admin_login" to "Admin Login",
                            "user_login" to "User Login",
                            "master_lock" to "Master Lock"
                        )
                        options.forEach { (key, label) ->
                            val selected = passTarget == key
                            OutlinedButton(
                                onClick = {
                                    passTarget = key
                                    newPassInput = ""
                                },
                                colors = if (selected) {
                                    ButtonDefaults.outlinedButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer
                                    )
                                } else {
                                    ButtonDefaults.outlinedButtonColors()
                                },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_master_target_$key")
                            ) {
                                Text(
                                    text = label,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = newPassInput,
                        onValueChange = { newPassInput = it },
                        label = {
                            Text(
                                text = when (passTarget) {
                                    "admin_login" -> "New Admin Login Password"
                                    "user_login" -> "New User Login Password"
                                    else -> "New Master Lock Password"
                                },
                                fontSize = 12.sp
                            )
                        },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_master_pass_input")
                    )

                    OutlinedButton(
                        onClick = {
                            showAdminPassDialog = false
                            if (passTarget == "master_lock") {
                                pendingConfirm = AccountConfirmRequest(
                                    title = "Reset Master Lock Password?",
                                    message = "Reset universal lock password back to default?"
                                ) { onResetMasterLockPassword() }
                            } else {
                                val targetAcc = if (passTarget == "admin_login") AuthCredentials.USER_RAHUL else AuthCredentials.USER_AKSHANSHI
                                val roleLabel = if (passTarget == "admin_login") "Admin" else "User"
                                pendingConfirm = AccountConfirmRequest(
                                    title = "Reset $roleLabel Login Password?",
                                    message = "Reset $roleLabel login password back to default?"
                                ) { onResetAdminMasterPassword(targetAcc) }
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("admin_master_pass_reset")
                    ) {
                        Text(
                            text = if (passTarget == "master_lock") "Reset Lock Password" else "Reset Login Password",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                    ) {
                        TextButton(
                            onClick = { showAdminPassDialog = false },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text("Cancel", fontSize = 12.sp)
                        }
                        Button(
                            onClick = {
                                val clean = newPassInput.trim()
                                showAdminPassDialog = false
                                if (clean.length < 4) {
                                    onShowMessage("⚠️ Enter a valid password")
                                } else if (passTarget == "master_lock") {
                                    pendingConfirm = AccountConfirmRequest(
                                        title = "🔐 Change Master Lock Password?",
                                        message = "Save the new Master Lock Password for App Lock, Notes Lock, Chat Lock, and Account Access?"
                                    ) { onUpdateMasterLockPassword(clean) }
                                } else {
                                    val targetAcc = if (passTarget == "admin_login") AuthCredentials.USER_RAHUL else AuthCredentials.USER_AKSHANSHI
                                    val roleLabel = if (passTarget == "admin_login") "Admin" else "User"
                                    pendingConfirm = AccountConfirmRequest(
                                        title = "🔑 Update Login Password?",
                                        message = "Save the new login password for $roleLabel?"
                                    ) { onUpdateAdminMasterPassword(targetAcc, clean) }
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("admin_master_pass_save")
                        ) {
                            Text("Save", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showLogoutConfirm) {
        ConfirmActionDialog(
            title = "🚪 Confirm Logout",
            message = "Are you sure you want to log out from this device? Other logged-in devices will not be affected.",
            confirmLabel = "Yes, Log Out",
            isDestructive = true,
            onConfirm = {
                showLogoutConfirm = false
                GoogleAuthHelper.signOut(credentialManager, scope) {
                    onLogout()
                }
            },
            onDismiss = { showLogoutConfirm = false }
        )
    }

    pendingConfirm?.let { req ->
        ConfirmActionDialog(
            title = req.title,
            message = req.message,
            confirmLabel = req.confirmLabel,
            isDestructive = req.isDestructive,
            onConfirm = {
                val act = req.action
                pendingConfirm = null
                act()
            },
            onDismiss = { pendingConfirm = null }
        )
    }
}

private const val MAX_BACKUP_IMPORT_BYTES = 20L * 1024L * 1024L

private data class BoundedBackupReadResult(
    val content: String? = null,
    val isTooLarge: Boolean = false
)

private fun readBoundedBackupText(
    context: Context,
    uri: Uri,
    maxBytes: Long = MAX_BACKUP_IMPORT_BYTES
): BoundedBackupReadResult {
    val declaredSize = runCatching {
        context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
    }.getOrDefault(-1L)
    if (declaredSize > maxBytes) {
        return BoundedBackupReadResult(isTooLarge = true)
    }
    return runCatching {
        val stream = context.contentResolver.openInputStream(uri)
            ?: return@runCatching BoundedBackupReadResult()
        stream.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    return@runCatching BoundedBackupReadResult(isTooLarge = true)
                }
                out.write(buffer, 0, read)
            }
            BoundedBackupReadResult(content = out.toString(Charsets.UTF_8.name()))
        }
    }.getOrDefault(BoundedBackupReadResult())
}

