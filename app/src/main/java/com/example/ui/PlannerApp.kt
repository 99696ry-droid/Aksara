package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.BuildConfig
import com.example.R
import com.example.data.AppUpdateChecker
import com.example.data.AppUpdateGateConfig
import com.example.data.AuthCredentials
import com.example.data.CallMode
import com.example.data.CallSignal
import com.example.data.CallSignalStatus
import com.example.data.PlannerFormatting
import com.example.ui.components.BiometricHelper
import com.example.ui.components.IncomingCallDialog
import com.example.ui.components.SecurityLockDialog
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.NotesScreen
import com.example.ui.screens.PlannerScreen
import com.example.ui.screens.StudyDayScreen
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.WaCallStageDark
import com.example.ui.theme.WaTealHeader

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlannerApp(
    openChatTrigger: Int = 0,
    viewModel: PlannerViewModel = viewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val callMicLevel by viewModel.callMicLevel.collectAsStateWithLifecycle()
    val remoteVideoJpeg by viewModel.callRemoteVideoJpeg.collectAsStateWithLifecycle()
    val isCallSpeakerOn by viewModel.isCallSpeakerOn.collectAsStateWithLifecycle()
    val voicePlaybackState by viewModel.voicePlaybackState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val imeVisible = WindowInsets.isImeVisible
    var askedNotifPerm by remember { mutableStateOf(false) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.refreshUnreadChatNotifications()
        }
    }

    val incomingCallPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.restartCallMediaIfPermitted()
    }

    LaunchedEffect(state.currentUser) {
        if (state.currentUser != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !askedNotifPerm) {
                askedNotifPerm = true
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    viewModel.refreshUnreadChatNotifications()
                }
            } else {
                viewModel.refreshUnreadChatNotifications()
            }
        }
    }

    LaunchedEffect(openChatTrigger, state.currentUser) {
        if (openChatTrigger > 0 && state.currentUser != null) {
            viewModel.openChatFromNotification()
        }
    }

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    if (state.currentUser != null && !state.isPinLocked && (state.activeTab != AppTab.DASHBOARD || state.isViewingUserFromAdmin)) {
        BackHandler {
            when {
                state.activeTab == AppTab.CHAT -> viewModel.switchTab(AppTab.LOGIN)
                state.activeTab == AppTab.DASHBOARD && state.isViewingUserFromAdmin -> viewModel.returnToAdminFromSecretSwitch()
                else -> viewModel.switchTab(AppTab.DASHBOARD)
            }
        }
    }

    var showAdminNotesSecretDialog by remember { mutableStateOf(false) }
    var adminNotesSecretPass by remember { mutableStateOf("") }

    val requiredGate = state.requiredUpdateGate
    Box(modifier = Modifier.fillMaxSize()) {
        if (requiredGate != null) {
            ForceUpdateScreen(
                gate = requiredGate,
                isChecking = state.isCheckingUpdate,
                onCheckAgain = { viewModel.refreshUpdateCheck() }
            )
        } else if (state.currentUser == null) {
            LoginScreen(
                errorMessage = state.loginError,
                isAdminLoggingIn = state.isAdminLoggingIn,
                onGoogleLoginSuccess = viewModel::completeGoogleLogin,
                onPasswordLogin = viewModel::loginWithAdminMaster,
                onLoginError = viewModel::setLoginError
            )
        } else if (state.isPinLocked) {
            // Completely opaque full-screen lock: ZERO app UI rendered in background & ZERO hints
            FullScreenAppLockScreen(
                biometricEnabled = state.plannerData.security.biometricAppLock,
                onVerifyPin = viewModel::verifyPin,
                onBiometricUnlocked = viewModel::unlockWithBiometric
            )
            state.activeCallSignal?.let { lockedCall ->
                LockedActiveCallOverlay(
                    callSignal = lockedCall,
                    partnerName = AuthCredentials.partnerOf(state.currentUser.orEmpty()),
                    callSeconds = state.callSeconds,
                    isMuted = state.isCallMuted,
                    isSpeakerOn = isCallSpeakerOn,
                    isNetworkOnline = state.isNetworkOnline,
                    isOutgoingCallDelivered = state.isOutgoingCallDelivered,
                    isPartnerOnline = state.isPartnerOnline,
                    isOutgoing = lockedCall.caller == state.currentUser,
                    onToggleMute = viewModel::toggleCallMute,
                    onToggleSpeaker = viewModel::toggleCallSpeaker,
                    onEndCall = { viewModel.stopCall(recordSummary = true) },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .systemBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .systemBarsPadding()
                    .imePadding()
            ) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (state.activeTab) {
                        AppTab.DASHBOARD -> DashboardScreen(
                            state = state,
                            onManualCloudPull = viewModel::manualCloudPull,
                            onPickDate = viewModel::selectDate,
                            onSelectSubjectTimer = viewModel::selectSubjectForTimer,
                            onSelectBlankTimer = viewModel::selectBlankTimer,
                            onStartTimer = { viewModel.startTimer() },
                            onPauseTimer = viewModel::pauseTimer,
                            onSaveStudyTime = viewModel::saveStudyTime,
                            onResetTimer = viewModel::resetTimer,
                            onUpdateTargetHours = viewModel::updateTimerTargetHours,
                            onEditSubject = viewModel::editSubject,
                            onLogTestRecord = viewModel::logTestRecord,
                            onResetSubject = viewModel::resetSingleSubject,
                            onDeleteSubject = viewModel::deleteSubject,
                            onToggleClassStep = viewModel::toggleCurrentClassStep,
                            onToggleRevision = viewModel::toggleRevisionTag,
                            onToggleWeak = viewModel::toggleWeakTopic,
                            onSelectClassNumber = viewModel::selectClassNumber,
                            onSaveSubjectNote = viewModel::saveSubjectNote,
                            onToggleDailyTask = viewModel::toggleDailyTask,
                            onAddDailyTask = viewModel::addDailyTask,
                            onEditDailyTask = viewModel::editDailyTask,
                            onDeleteDailyTask = viewModel::deleteDailyTask,
                            onLockApp = viewModel::lockNow,
                            onOpenBlackTimer = { viewModel.setBlackTimerVisible(true) },
                            onShowMessage = viewModel::showToast
                        )

                        AppTab.PLANNER -> PlannerScreen(
                            state = state,
                            onSetFilter = viewModel::setPlannerFilter,
                            onAddSubject = viewModel::addSubject,
                            onEditSubject = viewModel::editSubject,
                            onResetSubject = viewModel::resetSingleSubject,
                            onDeleteSubject = viewModel::deleteSubject,
                            onToggleDashboardActive = viewModel::toggleDashboardActive,
                            onTogglePlannerClassComplete = viewModel::togglePlannerClassComplete,
                            onLogTestRecord = viewModel::logTestRecord
                        )

                        AppTab.STUDY_DAY -> StudyDayScreen(
                            state = state,
                            onChangeMonth = viewModel::changeCalendarMonth,
                            onSelectCalendarDate = viewModel::selectCalendarDate
                        )

                        AppTab.NOTES -> NotesScreen(
                            state = state,
                            onToggleRoutineDone = viewModel::toggleRoutineDoneForDate,
                            onAddRoutineReminder = viewModel::addRoutineReminder,
                            onUpdateRoutineReminder = viewModel::updateRoutineReminder,
                            onToggleRoutineReminder = viewModel::toggleRoutineReminder,
                            onDeleteRoutineReminder = viewModel::deleteRoutineReminder,
                            onSendTestRoutineNotification = viewModel::sendTestRoutineNotification,
                            onAddNote = viewModel::addUserNote,
                            onUpdateNote = viewModel::updateUserNote,
                            onDeleteNote = viewModel::deleteUserNote,
                            onTogglePersonalWorkDone = viewModel::togglePersonalWorkDone,
                            onAddNotesTask = viewModel::addNotesTask,
                            onToggleNotesTask = viewModel::toggleNotesTask,
                            onDeleteNotesTask = viewModel::deleteNotesTask,
                            onVerifyNotesPin = viewModel::verifyNotesPin,
                            onUpdateNotesPin = viewModel::updateNotesPin,
                            onToggleNotesLock = viewModel::toggleNotesLock
                        )

                        AppTab.CHAT -> {
                            if (state.plannerData.security.lockChat && !state.isChatUnlocked) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(MaterialTheme.colorScheme.background),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "🔒 Chat Locked",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            } else {
                                ChatScreen(
                                    state = state,
                                    micLevel = callMicLevel,
                                    remoteVideoJpeg = remoteVideoJpeg,
                                    isSpeakerOn = isCallSpeakerOn,
                                    voicePlaybackState = voicePlaybackState,
                                    onStartCall = viewModel::startCall,
                                    onToggleMute = viewModel::toggleCallMute,
                                    onToggleCam = viewModel::toggleCallCam,
                                    onToggleSpeaker = viewModel::toggleCallSpeaker,
                                    onPushLocalVideoFrame = viewModel::pushLocalVideoFrame,
                                    onCallPermissionsGranted = viewModel::restartCallMediaIfPermitted,
                                    onEndCall = { viewModel.stopCall(recordSummary = true) },
                                    onSendMessage = viewModel::sendChatMessage,
                                    onSendVoiceAttachment = viewModel::sendVoiceAttachment,
                                    onToggleVoicePlayback = viewModel::toggleVoicePlayback,
                                    onReplyMessage = viewModel::setReplyTarget,
                                    onClearReply = { viewModel.setReplyTarget(null) },
                                    onToggleMark = viewModel::toggleMarkMessage,
                                    onEditMessage = viewModel::editChatMessage,
                                    onDeleteMessage = viewModel::deleteChatMessage,
                                    onAttachUri = viewModel::attachUri,
                                    onClearAttachment = viewModel::clearPendingAttachment,
                                    onResetChat = viewModel::resetAllChatData,
                                    onUpdateChatPin = viewModel::updateChatPin,
                                    onToggleChatLock = viewModel::toggleChatLock,
                                    onToggleUserChatNotifsDisabled = viewModel::toggleUserChatNotificationsDisabled,
                                    onPushChatCloud = viewModel::pushChatToCloudManual,
                                    exportChatJson = viewModel::exportChatJsonString,
                                    importChatJson = viewModel::importChatJsonString,
                                    onTypingChanged = viewModel::setChatTyping,
                                    onShowMessage = viewModel::showToast
                                )
                            }
                        }

                        AppTab.LOGIN -> AccountScreen(
                            state = state,
                            onToggleDarkMode = viewModel::toggleDarkMode,
                            onLogout = viewModel::logout,
                            onUpdateProfile = viewModel::updateProfile,
                            onEditExamTitle = viewModel::updateExamTitle,
                            onUpdateSecurityPin = viewModel::updateSecurityPin,
                            onToggleAppLock = viewModel::toggleAppLock,
                            onToggleAppBiometric = viewModel::toggleAppBiometric,
                            onUpdateNotesPin = viewModel::updateNotesPin,
                            onToggleNotesLock = viewModel::toggleNotesLock,
                            onUpdateChatPin = viewModel::updateChatPin,
                            onToggleChatLock = viewModel::toggleChatLock,
                            onLockNow = viewModel::lockNow,
                            onToggleAdminMasterEnabled = viewModel::toggleAdminMasterLoginEnabled,
                            onUpdateAdminMasterPassword = viewModel::updateAdminMasterPassword,
                            onResetAdminMasterPassword = viewModel::resetAdminMasterPassword,
                            onUpdateMasterLockPassword = viewModel::updateMasterLockPassword,
                            onResetMasterLockPassword = viewModel::resetMasterLockPassword,
                            onCloudBackupNow = viewModel::saveFullCloudBackup,
                            onCloudRestoreNow = viewModel::restoreFullCloudBackup,
                            buildWhatsAppReportText = viewModel::buildWhatsAppReportText,
                            exportFullBackupJson = viewModel::createFullBackupJsonString,
                            importFullBackupJson = viewModel::importFullBackupJsonString,
                            previewBackupSummary = viewModel::previewFullBackupSummary,
                            onAdminSystemBackupNow = viewModel::saveAdminSystemBackupNow,
                            onAdminSystemRestoreNow = viewModel::restoreAdminSystemBackupNow,
                            exportAdminSystemBackupJson = viewModel::createAdminSystemBackupJsonString,
                            importAdminSystemBackupJson = viewModel::importAdminSystemBackupJsonString,
                            previewAdminSystemBackupSummary = viewModel::previewAdminSystemBackupSummary,
                            onShowMessage = viewModel::showToast
                        )
                    }
                }

                // Hide bottom nav while typing in Chat so keyboard never covers the input bar
                val hideBottomBarForChatIme = state.activeTab == AppTab.CHAT && imeVisible
                if (!hideBottomBarForChatIme) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PlannerBottomNavBar(
                        activeTab = state.activeTab,
                        currentUser = state.currentUser,
                        onSelectTab = viewModel::switchTab,
                        onSecretOpenChat = { viewModel.switchTab(AppTab.CHAT) },
                        onOpenNotesSecret = { showAdminNotesSecretDialog = true }
                    )
                }
            }

            if (showAdminNotesSecretDialog) {
                var passVisible by remember { mutableStateOf(false) }
                var secretError by remember { mutableStateOf<String?>(null) }
                Dialog(
                    onDismissRequest = {
                        showAdminNotesSecretDialog = false
                        adminNotesSecretPass = ""
                        secretError = null
                    },
                    properties = DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    BackHandler {
                        showAdminNotesSecretDialog = false
                        adminNotesSecretPass = ""
                        secretError = null
                    }
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .systemBarsPadding()
                                .imePadding()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                                    .align(Alignment.TopCenter),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "🔑 User Account Access",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 17.sp,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                IconButton(
                                    onClick = {
                                        showAdminNotesSecretDialog = false
                                        adminNotesSecretPass = ""
                                        secretError = null
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Close"
                                    )
                                }
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .fillMaxWidth()
                                    .widthIn(max = 360.dp)
                                    .padding(horizontal = 24.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(72.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("👤", fontSize = 32.sp)
                                    }
                                }

                                Spacer(Modifier.height(16.dp))

                                Text(
                                    text = AuthCredentials.USER_AKSHANSHI,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )

                                Text(
                                    text = AuthCredentials.EMAIL_AKSHANSHI,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Spacer(Modifier.height(8.dp))

                                Text(
                                    text = "Enter Lock Password or PIN to open account",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Spacer(Modifier.height(20.dp))

                                OutlinedTextField(
                                    value = adminNotesSecretPass,
                                    onValueChange = {
                                        adminNotesSecretPass = it
                                        secretError = null
                                    },
                                    label = { Text("Lock Password / PIN") },
                                    singleLine = true,
                                    visualTransformation = if (passVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { passVisible = !passVisible }) {
                                            Icon(
                                                imageVector = if (passVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                                contentDescription = if (passVisible) "Hide" else "Show"
                                            )
                                        }
                                    },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        imeAction = ImeAction.Done
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (!secretError.isNullOrBlank()) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = secretError.orEmpty(),
                                        color = MaterialTheme.colorScheme.error,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Spacer(Modifier.height(24.dp))

                                Button(
                                    onClick = {
                                        val success = viewModel.switchAccountByAdminPassword(adminNotesSecretPass)
                                        if (success) {
                                            showAdminNotesSecretDialog = false
                                            adminNotesSecretPass = ""
                                            secretError = null
                                        } else {
                                            secretError = "❌ Invalid Password / PIN"
                                        }
                                    },
                                    enabled = adminNotesSecretPass.isNotBlank(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("admin_notes_secret_open_btn")
                                ) {
                                    Text("Open User Account", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                }

                                val canUseBiometric = remember(context) { BiometricHelper.canAuthenticate(context) }
                                if (canUseBiometric) {
                                    Spacer(Modifier.height(10.dp))
                                    OutlinedButton(
                                        onClick = {
                                            BiometricHelper.authenticate(
                                                context = context,
                                                title = "Verify Fingerprint",
                                                subtitle = "Unlock user account access",
                                                negativeButtonText = "Cancel",
                                                onSuccess = {
                                                    showAdminNotesSecretDialog = false
                                                    adminNotesSecretPass = ""
                                                    secretError = null
                                                    viewModel.switchAccountByBiometric()
                                                },
                                                onError = { msg -> secretError = msg }
                                            )
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("admin_notes_secret_biometric_btn")
                                    ) {
                                        Text("👆 Use Fingerprint", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // In-app clickable Chat Notification Banner when outside unlocked Chat
            AnimatedVisibility(
                visible = state.chatBannerAlert != null &&
                    state.incomingCallSignal == null &&
                    state.activeCallSignal == null,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .systemBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                state.chatBannerAlert?.let { alert ->
                    Surface(
                        color = WaTealHeader,
                        shape = RoundedCornerShape(16.dp),
                        shadowElevation = 6.dp,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 460.dp)
                            .clickable { viewModel.openChatFromNotification() }
                            .testTag("in_app_chat_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                color = Color.White.copy(alpha = 0.2f),
                                shape = CircleShape,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("🔔", fontSize = 16.sp)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = alert.sender,
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp,
                                        maxLines = 1
                                    )
                                    Surface(
                                        color = Color.White,
                                        shape = CircleShape
                                    ) {
                                        Text(
                                            text = "${alert.unreadCount} new",
                                            color = WaTealHeader,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = alert.preview,
                                    color = Color.White.copy(alpha = 0.92f),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { viewModel.dismissChatBanner() },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Dismiss notification",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (state.activeTab == AppTab.CHAT && state.plannerData.security.lockChat && !state.isChatUnlocked) {
                SecurityLockDialog(
                    title = "💬 Chat Lock",
                    subtitle = "",
                    allowBiometric = state.plannerData.security.biometricAppLock,
                    onBiometricUnlocked = viewModel::unlockChatWithBiometric,
                    onVerify = viewModel::verifyChatPin,
                    onCancel = { viewModel.switchTab(AppTab.LOGIN) }
                )
            }
        }

        if (requiredGate == null && state.currentUser != null) {
            state.incomingCallSignal?.let { incoming ->
                IncomingCallDialog(
                    signal = incoming,
                    callerPhoto = state.partnerPhoto,
                    onAccept = {
                        val missingPerms = buildList {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                                add(Manifest.permission.RECORD_AUDIO)
                            }
                            if (incoming.mode == CallMode.VIDEO &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
                            ) {
                                add(Manifest.permission.CAMERA)
                            }
                        }
                        viewModel.acceptIncomingCall()
                        if (missingPerms.isNotEmpty()) {
                            incomingCallPermLauncher.launch(missingPerms.toTypedArray())
                        }
                    },
                    onDecline = viewModel::declineIncomingCall
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .systemBarsPadding()
                .imePadding()
                .padding(
                    bottom = if (state.activeTab == AppTab.CHAT) 16.dp else 76.dp,
                    start = 12.dp,
                    end = 12.dp
                )
        )

        if (state.isBlackTimerVisible && state.currentUser != null && !state.isPinLocked) {
            val todayIso = state.selectedDate
            val savedToday = state.plannerData.dailyStudySec[todayIso]?.values?.sum() ?: 0L
            val activeElapsed = if (state.plannerData.timerSession.effectiveDate(todayIso) == todayIso) {
                state.timerDisplaySeconds
            } else 0L
            val activeSubName = state.activeTimerSubId?.let { id ->
                state.plannerData.subjects.find { it.id == id }?.name
            }
            com.example.ui.components.BlackScreenTimerOverlay(
                timerSeconds = state.timerDisplaySeconds,
                todayTotalSeconds = savedToday + activeElapsed,
                targetHours = state.plannerData.dailyTargetHours,
                isRunning = state.plannerData.timerSession.running,
                subjectName = activeSubName,
                liveClockMillis = state.liveClockMillis,
                onTogglePauseResume = {
                    if (state.plannerData.timerSession.running) {
                        viewModel.pauseTimer()
                    } else {
                        viewModel.startTimer()
                    }
                },
                onExit = { viewModel.setBlackTimerVisible(false) }
            )
        }
    }
}

@Composable
private fun PlannerBottomNavBar(
    activeTab: AppTab,
    currentUser: String?,
    onSelectTab: (AppTab) -> Unit,
    onSecretOpenChat: () -> Unit,
    onOpenNotesSecret: () -> Unit
) {
    var loginTapTimestamps by remember { mutableStateOf<List<Long>>(emptyList()) }
    var notesTapTimestamps by remember { mutableStateOf<List<Long>>(emptyList()) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val navTabs = listOf(AppTab.DASHBOARD, AppTab.PLANNER, AppTab.STUDY_DAY, AppTab.NOTES, AppTab.LOGIN)
            navTabs.forEach { tab ->
                val selected = tab == activeTab || (tab == AppTab.LOGIN && activeTab == AppTab.CHAT)
                val icon: ImageVector = when (tab) {
                    AppTab.DASHBOARD -> Icons.Filled.Dashboard
                    AppTab.PLANNER -> Icons.AutoMirrored.Filled.MenuBook
                    AppTab.STUDY_DAY -> Icons.Filled.CalendarMonth
                    AppTab.NOTES -> Icons.AutoMirrored.Filled.NoteAdd
                    AppTab.CHAT -> Icons.AutoMirrored.Filled.Chat
                    AppTab.LOGIN -> Icons.Filled.AccountCircle
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .clickable {
                            if (tab == AppTab.NOTES && currentUser == AuthCredentials.USER_RAHUL) {
                                val now = System.currentTimeMillis()
                                val recent = (notesTapTimestamps.filter { now - it <= 3000L } + now)
                                if (recent.size >= 5) {
                                    notesTapTimestamps = emptyList()
                                    onOpenNotesSecret()
                                } else {
                                    notesTapTimestamps = recent
                                    onSelectTab(AppTab.NOTES)
                                }
                            } else if (tab == AppTab.LOGIN) {
                                val now = System.currentTimeMillis()
                                val recent = (loginTapTimestamps.filter { now - it <= 2000L } + now)
                                if (recent.size >= 5) {
                                    loginTapTimestamps = emptyList()
                                    onSecretOpenChat()
                                } else {
                                    loginTapTimestamps = recent
                                    onSelectTab(AppTab.LOGIN)
                                }
                            } else {
                                loginTapTimestamps = emptyList()
                                notesTapTimestamps = emptyList()
                                onSelectTab(tab)
                            }
                        }
                        .padding(vertical = 6.dp, horizontal = 2.dp)
                        .testTag("nav_tab_${tab.name.lowercase()}")
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = tab.label,
                        tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = tab.label,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun LockedActiveCallOverlay(
    callSignal: CallSignal,
    partnerName: String,
    callSeconds: Long,
    isMuted: Boolean,
    isSpeakerOn: Boolean,
    isNetworkOnline: Boolean,
    isOutgoingCallDelivered: Boolean,
    isPartnerOnline: Boolean,
    isOutgoing: Boolean,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onEndCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isRinging = callSignal.status == CallSignalStatus.RINGING
    val stageBadge = if (isRinging) {
        if (isOutgoing) {
            PlannerFormatting.outgoingCallStageLabel(
                isNetworkOnline = isNetworkOnline,
                isDeliveredToCloud = isOutgoingCallDelivered,
                isPartnerReachable = isPartnerOnline || callSignal.deliveredAt > 0L
            )
        } else {
            "● Ringing..."
        }
    } else {
        "● ${PlannerFormatting.formatCallDuration(callSeconds)}"
    }
    Surface(
        color = WaCallStageDark,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 460.dp)
            .testTag("locked_active_call_overlay")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = partnerName,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stageBadge,
                    color = if (isRinging) Color(0xFFFACC15) else StatusSuccess,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
            IconButton(onClick = onToggleMute) {
                Icon(
                    imageVector = if (isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                    contentDescription = if (isMuted) "Unmute" else "Mute",
                    tint = Color.White
                )
            }
            IconButton(onClick = onToggleSpeaker) {
                Icon(
                    imageVector = if (isSpeakerOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.Filled.Hearing,
                    contentDescription = if (isSpeakerOn) "Speaker Off" else "Speaker On",
                    tint = Color.White
                )
            }
            Button(
                onClick = onEndCall,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = StatusDanger),
                shape = CircleShape,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("locked_call_end_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.CallEnd,
                    contentDescription = "End Call",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun FullScreenAppLockScreen(
    biometricEnabled: Boolean,
    onVerifyPin: (String) -> Boolean,
    onBiometricUnlocked: () -> Unit
) {
    val context = LocalContext.current
    val canBiometric = remember(context) { BiometricHelper.canAuthenticate(context) }
    val showFingerprint = biometricEnabled && canBiometric
    var inputValue by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }
    var biometricMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(showFingerprint) {
        if (showFingerprint) {
            BiometricHelper.authenticate(
                context = context,
                title = "AKSARA Fingerprint Lock",
                subtitle = "",
                negativeButtonText = "Password",
                onSuccess = onBiometricUnlocked,
                onError = { msg -> biometricMessage = msg }
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .imePadding()
            .padding(24.dp)
            .testTag("full_screen_app_lock"),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 400.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color.White,
                    shadowElevation = 3.dp,
                    modifier = Modifier.size(84.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.aksara_logo),
                        contentDescription = "AKSARA Locked",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp)
                    )
                }

                Text(
                    text = "AKSARA Locked",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )

                if (showFingerprint) {
                    OutlinedButton(
                        onClick = {
                            biometricMessage = null
                            BiometricHelper.authenticate(
                                context = context,
                                title = "AKSARA Fingerprint Lock",
                                subtitle = "",
                                negativeButtonText = "Password",
                                onSuccess = onBiometricUnlocked,
                                onError = { msg -> biometricMessage = msg }
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("app_lock_biometric_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Fingerprint,
                            contentDescription = "Unlock with Fingerprint",
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "  Fingerprint Unlock",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }

                OutlinedTextField(
                    value = inputValue,
                    onValueChange = { raw ->
                        inputValue = raw
                        showError = false
                    },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("app_lock_input")
                )

                if (showError) {
                    Text(
                        text = "Incorrect password!",
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                } else if (!biometricMessage.isNullOrBlank()) {
                    Text(
                        text = biometricMessage.orEmpty(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.5.sp
                    )
                }

                Button(
                    onClick = {
                        val ok = inputValue.trim().isNotEmpty() && onVerifyPin(inputValue)
                        if (!ok) showError = true
                    },
                    enabled = inputValue.trim().isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("app_lock_unlock_button")
                ) {
                    Text("🔓 Unlock", fontWeight = FontWeight.Bold)
                }
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp)
        ) {
            Text(
                text = "Powered by Rahul Yadav",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
            )
            Text(
                text = "AKSARA Version ${BuildConfig.VERSION_NAME}",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
            )
        }
    }
}

@Composable
private fun ForceUpdateScreen(
    gate: AppUpdateGateConfig,
    isChecking: Boolean,
    onCheckAgain: () -> Unit
) {
    val context = LocalContext.current
    BackHandler(enabled = true) {
        (context as? Activity)?.let { act ->
            runCatching { act.finishAndRemoveTask() }.onFailure { act.finishAffinity() }
        }
    }

    val effectiveDownloadUrl = remember(gate.downloadUrl) {
        AppUpdateChecker.sanitizeHttpsReleaseUrl(gate.downloadUrl)
    }

    val closeOldApp: () -> Unit = {
        (context as? Activity)?.let { act ->
            runCatching { act.finishAndRemoveTask() }.onFailure { act.finishAffinity() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .padding(24.dp)
            .testTag("force_update_screen"),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.White,
                    shadowElevation = 4.dp,
                    modifier = Modifier.size(96.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.aksara_logo),
                        contentDescription = "AKSARA Logo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp)
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = CircleShape
                ) {
                    Text(
                        text = "MANDATORY UPDATE REQUIRED",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }

                Text(
                    text = "🚀 AKSARA Update Required",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )

                val latestTag = gate.latestVersionName.ifBlank {
                    if (gate.latestVersionCode > 0) "v${gate.latestVersionCode}" else "Latest Version"
                }
                Text(
                    text = gate.message.ifBlank {
                        "Your current version (v${BuildConfig.VERSION_NAME}) is no longer supported. Please download $latestTag to continue."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Current", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("v${BuildConfig.VERSION_NAME}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        Text("→", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary)
                        Column(horizontalAlignment = Alignment.End) {
                            Text("New Update", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(latestTag, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                Button(
                    onClick = {
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(effectiveDownloadUrl)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }
                        closeOldApp()
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = WaTealHeader),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("force_update_download_button")
                ) {
                    Text(
                        text = "⬇️ Download New Version",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                }

                OutlinedButton(
                    onClick = closeOldApp,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("force_update_exit_button")
                ) {
                    Text(
                        text = "✕ Close App",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                TextButton(
                    onClick = onCheckAgain,
                    enabled = !isChecking,
                    modifier = Modifier.testTag("force_update_recheck_button")
                ) {
                    Text(
                        text = if (isChecking) "⏳ Checking..." else "🔄 Check Again",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp)
                .testTag("force_update_powered_by_footer")
        ) {
            Text(
                text = "Powered by Rahul Yadav",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
            )
            Text(
                text = "AKSARA Version ${BuildConfig.VERSION_NAME}",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
            )
        }
    }
}
