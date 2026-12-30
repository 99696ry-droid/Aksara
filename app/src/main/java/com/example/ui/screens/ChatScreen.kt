package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.AuthCredentials
import com.example.data.CallMode
import com.example.data.CallSignalStatus
import com.example.data.ChatAttachment
import com.example.data.ChatMessage
import com.example.data.PlannerFormatting
import com.example.data.VoicePlaybackState
import com.example.data.VoiceRecorderController
import com.example.ui.PlannerUiState
import com.example.ui.components.ChatPinSetupDialog
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.PhotoPreviewDialog
import com.example.ui.components.SimpleTextInputDialog
import com.example.ui.components.UserAvatar
import com.example.ui.components.rememberDataUrlBitmap
import com.example.ui.theme.DarkWaIncoming
import com.example.ui.theme.DarkWaMarked
import com.example.ui.theme.DarkWaOutgoing
import com.example.ui.theme.DarkWaWallpaper
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.WaBlueTick
import com.example.ui.theme.WaCallStageCard
import com.example.ui.theme.WaCallStageDark
import com.example.ui.theme.WaIncomingBubble
import com.example.ui.theme.WaMarkedBorder
import com.example.ui.theme.WaMarkedBubble
import com.example.ui.theme.WaOutgoingBubble
import com.example.ui.theme.WaSubtleText
import com.example.ui.theme.WaTealDark
import com.example.ui.theme.WaTealHeader
import com.example.ui.theme.WaWallpaper
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val EMOJI_CHOICES = listOf(
    "😊", "😂", "❤️", "👍", "🙏", "🔥", "🎉", "📚",
    "✍️", "💪", "🤔", "😍", "😢", "✨", "💯", "🌹"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
    state: PlannerUiState,
    micLevel: Float = 0f,
    remoteVideoJpeg: ByteArray? = null,
    isSpeakerOn: Boolean = false,
    voicePlaybackState: VoicePlaybackState = VoicePlaybackState(),
    onStartCall: (CallMode) -> Unit,
    onToggleMute: () -> Unit,
    onToggleCam: () -> Unit,
    onToggleSpeaker: () -> Unit = {},
    onPushLocalVideoFrame: (ByteArray) -> Unit = {},
    onCallPermissionsGranted: () -> Unit = {},
    onEndCall: () -> Unit,
    onSendMessage: (String) -> Unit,
    onSendVoiceAttachment: (ChatAttachment) -> Unit = {},
    onToggleVoicePlayback: (msgId: String, dataUrl: String) -> Unit = { _, _ -> },
    onReplyMessage: (ChatMessage) -> Unit,
    onClearReply: () -> Unit,
    onToggleMark: (String) -> Unit,
    onEditMessage: (String, String) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onAttachUri: (android.content.ContentResolver, android.net.Uri, String) -> Unit,
    onClearAttachment: () -> Unit,
    onResetChat: () -> Unit,
    onUpdateChatPin: (String, String, Boolean) -> Boolean,
    onToggleChatLock: (Boolean, String, Boolean) -> Boolean,
    onToggleUserChatNotifsDisabled: (Boolean) -> Unit = {},
    onPushChatCloud: () -> Unit = {},
    exportChatJson: () -> String = { "{}" },
    importChatJson: (String) -> Unit = {},
    onTypingChanged: (Boolean) -> Unit = {},
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentUser = state.currentUser.orEmpty()
    val isAdminRahul = currentUser == AuthCredentials.USER_RAHUL
    val partnerName = AuthCredentials.partnerOf(currentUser)
    val messages = state.chatState.messages
    val listState = rememberLazyListState()

    val isDark = LocalIsDarkTheme.current
    var inputText by remember { mutableStateOf("") }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var onlyMarkedFilter by remember { mutableStateOf(false) }
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var deletingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var previewPhotoUrl by remember { mutableStateOf<String?>(null) }
    var showPartnerProfileDialog by remember { mutableStateOf(false) }
    var showChatLockDialog by remember { mutableStateOf(false) }
    var showResetChatConfirm by remember { mutableStateOf(false) }
    var pendingChatBackupAction by remember { mutableStateOf<Triple<String, String, () -> Unit>?>(null) }
    var pendingSaveAttachment by remember { mutableStateOf<ChatAttachment?>(null) }
    var pendingCallMode by remember { mutableStateOf<CallMode?>(null) }
    var useFrontCamera by remember { mutableStateOf(true) }

    val displayedMessages = remember(messages, searchQuery, onlyMarkedFilter) {
        val q = searchQuery.trim()
        messages.filter { msg ->
            (!onlyMarkedFilter || msg.marked) &&
                (q.isBlank() ||
                    msg.text.contains(q, ignoreCase = true) ||
                    msg.attachment?.name?.contains(q, ignoreCase = true) == true)
        }
    }
    val reversedMessages = remember(displayedMessages) {
        displayedMessages.asReversed()
    }

    val exportChatLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(exportChatJson().toByteArray(Charsets.UTF_8))
                    }
                }.onSuccess { onShowMessage("✅ Chat JSON backup downloaded") }
                    .onFailure { onShowMessage("⚠️ Chat export failed") }
            }
        }
    }

    val importChatLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val raw = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                if (raw != null) {
                    launch(Dispatchers.Main) {
                        pendingChatBackupAction = Triple(
                            "📂 Import Chat?",
                            "Import chat backup from the selected JSON file?"
                        ) { importChatJson(raw) }
                    }
                } else {
                    onShowMessage("❌ Failed to read chat backup file")
                }
            }
        }
    }

    var showPhotoSourceMenu by remember { mutableStateOf(false) }
    val voiceRecorder = remember { VoiceRecorderController() }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var voiceRecordSeconds by remember { mutableLongStateOf(0L) }
    var voiceRecordLevel by remember { mutableFloatStateOf(0.1f) }

    DisposableEffect(Unit) {
        onDispose {
            voiceRecorder.cancel()
        }
    }

    LaunchedEffect(isRecordingVoice) {
        if (isRecordingVoice) {
            while (isRecordingVoice) {
                voiceRecordSeconds = voiceRecorder.currentDurationSeconds()
                voiceRecordLevel = voiceRecorder.currentAmplitudeNormalized()
                delay(120L)
            }
        } else {
            voiceRecordSeconds = 0L
            voiceRecordLevel = 0.1f
        }
    }

    fun startVoiceRecordingNow() {
        if (state.activeCallSignal != null) {
            onShowMessage("⚠️ Cannot record voice message during an active call")
            return
        }
        voiceRecorder.start(context).onSuccess {
            isRecordingVoice = true
            showEmojiPicker = false
        }.onFailure { err ->
            isRecordingVoice = false
            onShowMessage("⚠️ Could not start voice recorder: ${err.localizedMessage ?: "error"}")
        }
    }

    val voicePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startVoiceRecordingNow()
        } else {
            onShowMessage("⚠️ Microphone permission is required to record voice messages")
        }
    }

    val callPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val requestedMode = pendingCallMode
        pendingCallMode = null
        if (requestedMode != null) {
            if (micGranted) {
                onStartCall(requestedMode)
            } else {
                onShowMessage("⚠️ Microphone permission is required to place a call")
            }
        } else if (micGranted) {
            onCallPermissionsGranted()
        }
    }

    fun requestAndStartCall(mode: CallMode) {
        val needMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        val needCam = mode == CallMode.VIDEO &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
        val perms = buildList {
            if (needMic) add(Manifest.permission.RECORD_AUDIO)
            if (needCam) add(Manifest.permission.CAMERA)
        }
        if (perms.isEmpty()) {
            onStartCall(mode)
        } else {
            pendingCallMode = mode
            callPermissionLauncher.launch(perms.toTypedArray())
        }
    }

    // Ensure connected incoming calls also trigger mic/cam permission if missing
    val activeCall = state.activeCallSignal
    LaunchedEffect(activeCall?.callId, activeCall?.status) {
        if (activeCall != null && activeCall.status == CallSignalStatus.ACCEPTED) {
            val needMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
            val needCam = activeCall.mode == CallMode.VIDEO &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
            val perms = buildList {
                if (needMic) add(Manifest.permission.RECORD_AUDIO)
                if (needCam) add(Manifest.permission.CAMERA)
            }
            if (perms.isNotEmpty()) {
                pendingCallMode = null
                callPermissionLauncher.launch(perms.toTypedArray())
            } else {
                onCallPermissionsGranted()
            }
        }
    }

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    val takePictureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (captured && uri != null) {
            onAttachUri(context.contentResolver, uri, "photo")
        }
    }

    fun launchSystemCameraNow() {
        runCatching {
            val dir = File(context.cacheDir, "camera_photos").apply { mkdirs() }
            val photoFile = File(dir, "aksara_cam_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        }.onFailure { err ->
            pendingCameraUri = null
            onShowMessage("⚠️ Could not open camera: ${err.localizedMessage ?: "error"}")
        }
    }

    val cameraCapturePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchSystemCameraNow()
        } else {
            onShowMessage("⚠️ Camera permission is required to take a photo")
        }
    }

    fun requestAndLaunchCamera() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchSystemCameraNow()
        } else {
            cameraCapturePermLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onAttachUri(context.contentResolver, uri, "photo")
    }
    val storagePhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onAttachUri(context.contentResolver, uri, "photo")
    }
    val fallbackPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) onAttachUri(context.contentResolver, uri, "photo")
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onAttachUri(context.contentResolver, uri, "video")
    }
    val storageVideoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onAttachUri(context.contentResolver, uri, "video")
    }
    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onAttachUri(context.contentResolver, uri, "doc")
    }
    val fallbackDocPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) onAttachUri(context.contentResolver, uri, "doc")
    }
    val saveAttachmentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { destUri ->
        val att = pendingSaveAttachment
        pendingSaveAttachment = null
        if (destUri != null && att != null) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    val b64 = if (att.dataUrl.contains(",")) att.dataUrl.substringAfter(",") else att.dataUrl
                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                    context.contentResolver.openOutputStream(destUri)?.use { it.write(bytes) }
                }.onSuccess {
                    onShowMessage("✅ File saved")
                }.onFailure {
                    onShowMessage("⚠️ Could not save file")
                }
            }
        }
    }

    val lastMessageId = displayedMessages.lastOrNull()?.id
    val lastMessageSender = displayedMessages.lastOrNull()?.sender
    LaunchedEffect(lastMessageId) {
        if (lastMessageId != null && searchQuery.isBlank() && !onlyMarkedFilter) {
            if (lastMessageSender == currentUser || listState.firstVisibleItemIndex <= 2) {
                listState.animateScrollToItem(0)
            }
        }
    }

    LaunchedEffect(inputText) {
        if (inputText.isNotBlank()) {
            onTypingChanged(true)
            kotlinx.coroutines.delay(3_200L)
            onTypingChanged(false)
        } else {
            onTypingChanged(false)
        }
    }

    DisposableEffect(Unit) {
        onDispose { onTypingChanged(false) }
    }

    val wallpaperBrush = remember(isDark) {
        if (isDark) {
            Brush.verticalGradient(listOf(Color(0xFF0E1511), DarkWaWallpaper, Color(0xFF141E18)))
        } else {
            Brush.verticalGradient(listOf(Color(0xFFF6F2EA), WaWallpaper, Color(0xFFECE5D8)))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(wallpaperBrush)
    ) {
        // Neat & Clean Gradient Chat Header
        Surface(
            color = Color.Transparent,
            shadowElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("whatsapp_chat_header")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(WaTealDark, WaTealHeader)))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 2.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    if (state.partnerPhoto.isNotBlank()) {
                                        previewPhotoUrl = state.partnerPhoto
                                    } else {
                                        showPartnerProfileDialog = true
                                    }
                                }
                                .testTag("chat_partner_dp")
                        ) {
                            UserAvatar(
                                photoDataUrl = state.partnerPhoto,
                                size = 42.dp,
                                fallbackText = partnerName.take(1).uppercase(),
                                backgroundColor = Color.White.copy(alpha = 0.22f),
                                textColor = Color.White,
                                borderColor = if (state.isPartnerOnline || state.isPartnerTyping) Color(0xFF4ADE80) else Color.White.copy(alpha = 0.72f)
                            )
                        }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showPartnerProfileDialog = true }
                                .testTag("chat_partner_profile_trigger")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = partnerName,
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("chat_partner_name")
                                )
                                if (state.plannerData.security.lockChat) {
                                    Text(
                                        text = "🔒",
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (state.isPartnerTyping || state.isPartnerOnline) Color(0xFF4ADE80)
                                            else Color.White.copy(alpha = 0.45f)
                                        )
                                )
                                Text(
                                    text = when {
                                        state.isPartnerTyping -> "typing..."
                                        state.isPartnerOnline -> "online"
                                        else -> "offline"
                                    },
                                    color = if (state.isPartnerTyping) Color(0xFF86EFAC) else Color.White.copy(alpha = 0.9f),
                                    fontWeight = if (state.isPartnerTyping) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 11.5.sp,
                                    modifier = Modifier.testTag("chat_partner_status")
                                )
                                if (isAdminRahul && state.authConfig.userChatNotificationsDisabled) {
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.25f),
                                        shape = CircleShape
                                    ) {
                                        Text(
                                            text = "🔕",
                                            color = Color(0xFFFDE68A),
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(0.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                if (showSearchBar) {
                                    showSearchBar = false
                                    searchQuery = ""
                                } else {
                                    showSearchBar = true
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_header_search_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = "Search messages",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { requestAndStartCall(CallMode.VIDEO) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_video_call_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Videocam,
                                contentDescription = "Video Call",
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        IconButton(
                            onClick = { requestAndStartCall(CallMode.VOICE) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_voice_call_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Call,
                                contentDescription = "Voice Call",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { showPartnerProfileDialog = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_settings_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "Chat Options",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }

        // Collapsible Search & Starred Filter Strip
        if (showSearchBar || onlyMarkedFilter) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("chat_filter_strip")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (showSearchBar) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search messages...", fontSize = 12.sp) },
                            leadingIcon = {
                                Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            trailingIcon = if (searchQuery.isNotEmpty()) {
                                {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "Clear search",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            } else null,
                            singleLine = true,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_search_input")
                        )
                    } else {
                        Text(
                            text = "⭐ Marked Messages Only (${displayedMessages.size})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedButton(
                        onClick = { onlyMarkedFilter = !onlyMarkedFilter },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = "Marked Filter",
                            tint = if (onlyMarkedFilter) WaMarkedBorder else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (onlyMarkedFilter) "All" else "⭐", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(
                        onClick = {
                            showSearchBar = false
                            searchQuery = ""
                            onlyMarkedFilter = false
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close Search Filter")
                    }
                }
            }
        }

        // Active Call Stage (Live Audio + CameraX Video when calling, ringing, or connected)
        state.activeCallSignal?.let { callSig ->
            val mode = callSig.mode
            val isRinging = callSig.status == CallSignalStatus.RINGING
            val isOutgoing = callSig.caller == currentUser
            val outgoingStageLabel = PlannerFormatting.outgoingCallStageLabel(
                isNetworkOnline = state.isNetworkOnline,
                isDeliveredToCloud = state.isOutgoingCallDelivered,
                isPartnerReachable = state.isPartnerOnline || callSig.deliveredAt > 0L
            )
            val isCalleeReachable = state.isOutgoingCallDelivered && (state.isPartnerOnline || callSig.deliveredAt > 0L)
            val stageBadgeText = if (isRinging) {
                if (isOutgoing) outgoingStageLabel else "● Ringing..."
            } else {
                "● ${PlannerFormatting.formatCallDuration(state.callSeconds)}"
            }
            val hasCameraPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            val hasMicPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

            Surface(
                color = WaCallStageDark,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("call_stage_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                color = Color.White.copy(alpha = 0.14f),
                                shape = CircleShape
                            ) {
                                Text(
                                    text = if (mode == CallMode.VIDEO) "📹 VIDEO" else "📞 VOICE",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Text(
                                text = partnerName,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            color = if (isRinging) Color(0xFFFACC15).copy(alpha = 0.18f) else StatusSuccess.copy(alpha = 0.22f),
                            shape = CircleShape
                        ) {
                            Text(
                                text = stageBadgeText,
                                color = if (isRinging) Color(0xFFFACC15) else Color(0xFF4ADE80),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                    .testTag("call_status_or_timer")
                            )
                        }
                    }

                    if (mode == CallMode.VIDEO) {
                        val remoteBmp = remember(remoteVideoJpeg) {
                            remoteVideoJpeg?.let { bytes ->
                                runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (isRinging) 190.dp else 255.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(WaCallStageCard)
                        ) {
                            if (!isRinging && remoteBmp != null) {
                                Image(
                                    bitmap = remoteBmp,
                                    contentDescription = "Partner Live Video",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Column(
                                    modifier = Modifier.align(Alignment.Center),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    UserAvatar(
                                        photoDataUrl = state.partnerPhoto,
                                        size = 64.dp,
                                        fallbackText = partnerName.take(1).uppercase(),
                                        backgroundColor = Color.White.copy(alpha = 0.16f),
                                        textColor = Color.White,
                                        borderColor = if (isRinging) Color(0xFFFACC15) else StatusSuccess
                                    )
                                    val videoStageSubtitle = when {
                                        !isRinging -> "Waiting for partner's video..."
                                        !isOutgoing -> "🔔 Incoming video call..."
                                        !state.isNetworkOnline -> "📡 Network off — Calling..."
                                        !isCalleeReachable -> "📞 Calling $partnerName..."
                                        else -> "🔔 Ringing $partnerName..."
                                    }
                                    Text(
                                        text = videoStageSubtitle,
                                        color = Color.White.copy(alpha = 0.86f),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            // Local CameraX PiP View (shows during connected & ringing preview)
                            if (!state.isCallCamOff && hasCameraPerm) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp)
                                        .size(width = 84.dp, height = 114.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.Black)
                                ) {
                                    CameraCallPreview(
                                        useFrontCamera = useFrontCamera,
                                        onFrameJpeg = onPushLocalVideoFrame,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }

                            if (hasCameraPerm) {
                                IconButton(
                                    onClick = { useFrontCamera = !useFrontCamera },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(48.dp)
                                ) {
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.5f),
                                        shape = CircleShape,
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Filled.Cameraswitch,
                                                contentDescription = "Switch Camera",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Surface(
                            color = WaCallStageCard,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                UserAvatar(
                                    photoDataUrl = state.partnerPhoto,
                                    size = 60.dp,
                                    fallbackText = partnerName.take(1).uppercase(),
                                    backgroundColor = Color.White.copy(alpha = 0.16f),
                                    textColor = Color.White,
                                    borderColor = if (isRinging) Color(0xFFFACC15) else StatusSuccess
                                )
                                Text(
                                    text = when {
                                        isRinging && !isOutgoing -> "🔔 Incoming voice call..."
                                        isRinging && !state.isNetworkOnline -> "📡 Network off — Calling..."
                                        isRinging && !isCalleeReachable -> "📞 Calling $partnerName..."
                                        isRinging -> "🔔 Ringing $partnerName..."
                                        !hasMicPerm -> "⚠️ Allow microphone permission"
                                        state.isCallMuted -> "🔇 Mic Muted"
                                        else -> "🎙️ Live Voice Connected"
                                    },
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                )
                                if (!isRinging) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.7f)
                                            .height(6.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.16f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .fillMaxWidth(if (state.isCallMuted) 0f else micLevel.coerceIn(0.08f, 1f))
                                                .clip(CircleShape)
                                                .background(Color(0xFF4ADE80))
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isRinging) {
                            OutlinedButton(
                                onClick = onToggleMute,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (state.isCallMuted) Color.White.copy(alpha = 0.22f) else Color.Transparent,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(
                                    imageVector = if (state.isCallMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                                    contentDescription = "Toggle Mute",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (state.isCallMuted) "Unmute" else "Mute", fontSize = 11.sp)
                            }
                            OutlinedButton(
                                onClick = onToggleSpeaker,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (isSpeakerOn) Color.White.copy(alpha = 0.22f) else Color.Transparent,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSpeakerOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.Filled.Hearing,
                                    contentDescription = "Toggle Speaker",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (isSpeakerOn) "Speaker" else "Ear", fontSize = 11.sp)
                            }
                            if (mode == CallMode.VIDEO) {
                                OutlinedButton(
                                    onClick = onToggleCam,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (state.isCallCamOff) Color.White.copy(alpha = 0.22f) else Color.Transparent,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .heightIn(min = 48.dp)
                                ) {
                                    Icon(
                                        imageVector = if (state.isCallCamOff) Icons.Filled.VideocamOff else Icons.Filled.Videocam,
                                        contentDescription = "Toggle Camera",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (state.isCallCamOff) "Cam On" else "Cam", fontSize = 11.sp)
                                }
                            }
                        }
                        Button(
                            onClick = onEndCall,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = StatusDanger),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("call_end_button")
                        ) {
                            Icon(Icons.Filled.CallEnd, contentDescription = "End Call", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isRinging) "Cancel" else "End", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Chat Stream (anchored to bottom right above the typing box even while keyboard opens)
        val showScrollToBottom by remember {
            derivedStateOf { listState.firstVisibleItemIndex > 2 }
        }
        val todayIso = remember(state.selectedDate) { state.selectedDate }
        val dateHeadersByIndex = remember(reversedMessages, todayIso) {
            val isoById = HashMap<String, String>(reversedMessages.size)
            reversedMessages.forEach { m ->
                isoById[m.id] = PlannerFormatting.todayIso(m.sentAt)
            }
            reversedMessages.mapIndexed { idx, msg ->
                val msgDateIso = isoById[msg.id].orEmpty()
                val olderMsg = reversedMessages.getOrNull(idx + 1)
                val showHeader = olderMsg == null || isoById[olderMsg.id] != msgDateIso
                if (showHeader) PlannerFormatting.formatChatDateSeparator(msg.sentAt, todayIso) else null
            }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (reversedMessages.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillParentMaxWidth()
                                .padding(vertical = 44.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                shape = RoundedCornerShape(18.dp),
                                shadowElevation = 2.dp
                            ) {
                                Text(
                                    text = if (messages.isEmpty()) {
                                        "💬 No messages yet.\nSay hi below to start chatting!"
                                    } else {
                                        "🔍 No matching messages found."
                                    },
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(reversedMessages, key = { _, msg -> msg.id }) { idx, msg ->
                        val headerLabel = dateHeadersByIndex.getOrNull(idx)

                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (headerLabel != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp, bottom = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        color = if (isDark) Color(0xFF1D2922) else Color(0xFFE8E2D5),
                                        shape = RoundedCornerShape(10.dp),
                                        shadowElevation = 0.5.dp,
                                        modifier = Modifier.testTag("chat_date_pill_$idx")
                                    ) {
                                        Text(
                                            text = headerLabel,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isDark) Color(0xFFDCE5DD) else Color(0xFF445047),
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                            RoundedChatBubble(
                                msg = msg,
                                isMine = msg.sender == currentUser,
                                isDark = isDark,
                                voicePlaybackState = voicePlaybackState,
                                onToggleVoicePlay = {
                                    val url = msg.attachment?.dataUrl.orEmpty()
                                    if (url.isNotBlank()) {
                                        onToggleVoicePlayback(msg.id, url)
                                    }
                                },
                                onReply = { onReplyMessage(msg) },
                                onToggleMark = { onToggleMark(msg.id) },
                                onEdit = { editingMessage = msg },
                                onDelete = { deletingMessage = msg },
                                onOpenPhoto = { url -> previewPhotoUrl = url },
                                onSaveAttachment = { att ->
                                    pendingSaveAttachment = att
                                    saveAttachmentLauncher.launch(att.name.ifBlank { "attachment" })
                                }
                            )
                        }
                    }
                }
            }

            if (showScrollToBottom) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 12.dp, bottom = 10.dp)
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .clickable {
                            scope.launch { listState.animateScrollToItem(0) }
                        }
                        .testTag("chat_scroll_to_bottom_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = "Scroll to latest message",
                            tint = WaTealHeader,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }

        // Reply Preview Strip
        state.replyTarget?.let { reply ->
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(28.dp)
                                .clip(CircleShape)
                                .background(WaTealHeader)
                        )
                        Column {
                            Text(
                                text = "Replying to ${reply.sender}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = WaTealHeader
                            )
                            Text(
                                text = reply.text,
                                fontSize = 12.sp,
                                color = WaSubtleText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(onClick = onClearReply, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Cancel reply", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Pending Attachment Strip
        state.pendingAttachment?.let { att ->
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, WaTealHeader.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "📎 ${att.name} (${PlannerFormatting.formatFileSize(att.size)})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onClearAttachment, modifier = Modifier.size(48.dp)) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Remove attachment",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Emoji Tray
        if (showEmojiPicker) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EMOJI_CHOICES.forEach { emoji ->
                        Text(
                            text = emoji,
                            fontSize = 22.sp,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { inputText += emoji }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Slim Modern Bottom Composer Pill / Voice Recording Bar
        Surface(
            color = Color.Transparent,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .testTag("chat_composer_bar")
        ) {
            if (isRecordingVoice) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.2.dp, StatusDanger.copy(alpha = 0.55f)),
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chat_voice_recording_bar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = {
                                voiceRecorder.cancel()
                                isRecordingVoice = false
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_voice_cancel_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "Cancel Voice Recording",
                                tint = StatusDanger
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(StatusDanger)
                                )
                                Text(
                                    text = "Recording ${PlannerFormatting.formatCallDuration(voiceRecordSeconds)}",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = StatusDanger
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            LinearProgressIndicator(
                                progress = { voiceRecordLevel.coerceIn(0.08f, 1f) },
                                color = StatusDanger,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(CircleShape)
                            )
                        }

                        IconButton(
                            onClick = {
                                val res = voiceRecorder.stopAndBuildAttachment()
                                isRecordingVoice = false
                                res.onSuccess { attachment ->
                                    onSendVoiceAttachment(attachment)
                                }.onFailure { err ->
                                    onShowMessage("⚠️ ${err.message ?: "Could not send voice message"}")
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(WaTealHeader, WaTealDark)))
                                .testTag("chat_voice_send_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send Voice Message",
                                tint = Color.White
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp)
                        ) {
                            IconButton(
                                onClick = { showEmojiPicker = !showEmojiPicker },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.EmojiEmotions,
                                    contentDescription = "Emoji",
                                    tint = WaTealHeader,
                                    modifier = Modifier.size(21.dp)
                                )
                            }

                            BasicTextField(
                                value = inputText,
                                onValueChange = { inputText = it },
                                textStyle = TextStyle(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.5.sp,
                                    lineHeight = 19.sp
                                ),
                                cursorBrush = SolidColor(WaTealHeader),
                                maxLines = 4,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(
                                    onSend = {
                                        if (inputText.isNotBlank() || state.pendingAttachment != null) {
                                            onSendMessage(inputText)
                                            inputText = ""
                                            showEmojiPicker = false
                                            scope.launch { listState.animateScrollToItem(0) }
                                        }
                                    }
                                ),
                                decorationBox = { innerTextField ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 36.dp, max = 92.dp)
                                            .padding(vertical = 7.dp, horizontal = 2.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (inputText.isEmpty()) {
                                            Text(
                                                text = "Message",
                                                color = WaSubtleText,
                                                fontSize = 14.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        innerTextField()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("chat_message_input")
                            )

                            Box {
                                IconButton(
                                    onClick = { showPhotoSourceMenu = true },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("chat_attach_doc_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AttachFile,
                                        contentDescription = "Attach file, photo, or video",
                                        tint = WaSubtleText,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = showPhotoSourceMenu,
                                    onDismissRequest = { showPhotoSourceMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("📷 Camera Photo") },
                                        onClick = {
                                            showPhotoSourceMenu = false
                                            requestAndLaunchCamera()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("📄 Document / File") },
                                        onClick = {
                                            showPhotoSourceMenu = false
                                            runCatching { docPicker.launch(arrayOf("*/*")) }
                                                .onFailure {
                                                    runCatching { fallbackDocPicker.launch("*/*") }
                                                        .onFailure { onShowMessage("⚠️ Could not open file picker") }
                                                }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("🖼️ Gallery (Photo Picker)") },
                                        onClick = {
                                            showPhotoSourceMenu = false
                                            runCatching {
                                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                            }.onFailure {
                                                runCatching { storagePhotoPicker.launch(arrayOf("image/*")) }
                                                    .onFailure { fallbackPhotoPicker.launch("image/*") }
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("📁 Browse Storage Photos") },
                                        onClick = {
                                            showPhotoSourceMenu = false
                                            runCatching {
                                                storagePhotoPicker.launch(arrayOf("image/*"))
                                            }.onFailure {
                                                runCatching { fallbackPhotoPicker.launch("image/*") }
                                                    .onFailure { onShowMessage("⚠️ Could not open photo picker") }
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("🎬 Send Video") },
                                        onClick = {
                                            showPhotoSourceMenu = false
                                            runCatching {
                                                videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                            }.onFailure {
                                                runCatching { storageVideoPicker.launch(arrayOf("video/*")) }
                                                    .onFailure { onShowMessage("⚠️ Could not open video picker") }
                                            }
                                        }
                                    )
                                }
                            }

                            if (inputText.isEmpty()) {
                                IconButton(
                                    onClick = { requestAndLaunchCamera() },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("chat_attach_photo_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PhotoCamera,
                                        contentDescription = "Take Photo with Camera",
                                        tint = WaTealHeader,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                        }
                    }

                    val hasTextOrAttachment = inputText.isNotBlank() || state.pendingAttachment != null
                    if (hasTextOrAttachment) {
                        IconButton(
                            onClick = {
                                onSendMessage(inputText)
                                inputText = ""
                                showEmojiPicker = false
                                scope.launch { listState.animateScrollToItem(0) }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(WaTealHeader, WaTealDark)))
                                .testTag("chat_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else {
                        IconButton(
                            onClick = {
                                val hasMic = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMic) {
                                    startVoiceRecordingNow()
                                } else {
                                    voicePermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(WaTealHeader, WaTealDark)))
                                .testTag("chat_voice_record_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Mic,
                                contentDescription = "Record Voice Message",
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    editingMessage?.let { target ->
        SimpleTextInputDialog(
            title = "✏️ Edit Message",
            label = "Message",
            initialValue = target.text,
            confirmLabel = "Save",
            onConfirm = { newText ->
                onEditMessage(target.id, newText)
                editingMessage = null
            },
            onDismiss = { editingMessage = null }
        )
    }

    deletingMessage?.let { target ->
        ConfirmActionDialog(
            title = "🗑️ Delete Message?",
            message = "Are you sure you want to delete this message?",
            confirmLabel = "Yes, Delete",
            isDestructive = true,
            onConfirm = {
                onDeleteMessage(target.id)
                deletingMessage = null
            },
            onDismiss = { deletingMessage = null }
        )
    }

    previewPhotoUrl?.let { url ->
        PhotoPreviewDialog(dataUrl = url, onDismiss = { previewPhotoUrl = null })
    }

    if (showPartnerProfileDialog) {
        AlertDialog(
            onDismissRequest = { showPartnerProfileDialog = false },
            title = {
                Text(
                    text = "💬 $partnerName",
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(enabled = state.partnerPhoto.isNotBlank()) {
                                        showPartnerProfileDialog = false
                                        previewPhotoUrl = state.partnerPhoto
                                    }
                            ) {
                                UserAvatar(
                                    photoDataUrl = state.partnerPhoto,
                                    size = 66.dp,
                                    fallbackText = partnerName.take(1).uppercase(),
                                    borderColor = if (state.isPartnerOnline) Color(0xFF22C55E) else MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = partnerName,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (state.isPartnerOnline) "🟢 Online" else "⚪ Offline",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(enabled = state.plannerData.profile.photo.isNotBlank()) {
                                        showPartnerProfileDialog = false
                                        previewPhotoUrl = state.plannerData.profile.photo
                                    }
                            ) {
                                UserAvatar(
                                    photoDataUrl = state.plannerData.profile.photo,
                                    size = 66.dp,
                                    fallbackText = currentUser.take(1).uppercase(),
                                    borderColor = WaTealHeader
                                )
                            }
                            Text(
                                text = "You",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "🟢 Active",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (state.partnerPhoto.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                showPartnerProfileDialog = false
                                previewPhotoUrl = state.partnerPhoto
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text("🖼️ View Full DP", fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                showPartnerProfileDialog = false
                                showSearchBar = true
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("chat_open_search_btn")
                        ) {
                            Text("🔍 Search", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                showPartnerProfileDialog = false
                                onlyMarkedFilter = !onlyMarkedFilter
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("chat_open_marked_btn")
                        ) {
                            val markedCnt = messages.count { it.marked }
                            Text("⭐ Marked ($markedCnt)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            showPartnerProfileDialog = false
                            showChatLockDialog = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("chat_lock_settings_button")
                    ) {
                        val isLocked = state.plannerData.security.lockChat
                        Text(
                            text = if (isLocked) "💬 Chat Lock (ON 🔒)" else "💬 Chat Lock (OFF 🔓)",
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (isAdminRahul) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (state.authConfig.userChatNotificationsDisabled) {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.background
                            },
                            border = BorderStroke(
                                1.dp,
                                if (state.authConfig.userChatNotificationsDisabled) {
                                    StatusDanger.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_chat_user_notif_box")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "🔕 User Notification Disable",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "When ON, User won't receive chat notifications, but can still send messages",
                                        fontSize = 10.sp,
                                        lineHeight = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = state.authConfig.userChatNotificationsDisabled,
                                    onCheckedChange = onToggleUserChatNotifsDisabled,
                                    modifier = Modifier.testTag("admin_chat_user_notif_disable_switch")
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_backup_settings_box")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "💬 Chat Backup (Local & Cloud)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        showPartnerProfileDialog = false
                                        pendingChatBackupAction = Triple(
                                            "☁️ Sync Chat to Cloud?",
                                            "Upload your chat backup to the cloud now?"
                                        ) { onPushChatCloud() }
                                    },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("chat_cloud_backup_btn")
                                ) {
                                    Text("☁️ Sync", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        showPartnerProfileDialog = false
                                        exportChatLauncher.launch("AKSARA_Chat_Backup_${PlannerFormatting.todayIso()}.json")
                                    },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("chat_export_json_btn")
                                ) {
                                    Text("💾 Export", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        showPartnerProfileDialog = false
                                        importChatLauncher.launch(arrayOf("application/json", "*/*"))
                                    },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("chat_import_json_btn")
                                ) {
                                    Text("📂 Import", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    }

                    if (isAdminRahul) {
                        Button(
                            onClick = {
                                showPartnerProfileDialog = false
                                showResetChatConfirm = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = StatusDanger),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("chat_reset_history_button")
                        ) {
                            Text("🗑️ Reset Chat History", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                OutlinedButton(
                    onClick = { showPartnerProfileDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Close")
                }
            }
        )
    }

    if (showChatLockDialog) {
        ChatPinSetupDialog(
            security = state.plannerData.security,
            onUpdateChatPin = onUpdateChatPin,
            onToggleChatLock = onToggleChatLock,
            onDismiss = { showChatLockDialog = false }
        )
    }

    pendingChatBackupAction?.let { (title, message, action) ->
        ConfirmActionDialog(
            title = title,
            message = message,
            confirmLabel = "Confirm",
            onConfirm = {
                pendingChatBackupAction = null
                action()
            },
            onDismiss = { pendingChatBackupAction = null }
        )
    }

    if (showResetChatConfirm) {
        ConfirmActionDialog(
            title = "⚠️ Reset Chat History?",
            message = "Are you sure you want to delete all chat history and messages? This will clear chat on both sides.",
            confirmLabel = "Yes, Reset Chat",
            isDestructive = true,
            onConfirm = {
                showResetChatConfirm = false
                onResetChat()
            },
            onDismiss = { showResetChatConfirm = false }
        )
    }
}

@Composable
private fun CameraCallPreview(
    useFrontCamera: Boolean,
    onFrameJpeg: (ByteArray) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { analysisExecutor.shutdownNow() }
        }
    }

    LaunchedEffect(useFrontCamera) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            runCatching {
                val cameraProvider = providerFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val selector = if (useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setResolutionSelector(
                        ResolutionSelector.Builder()
                            .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                            .build()
                    )
                    .build()
                var lastAnalyzedAt = 0L
                analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                    try {
                        val now = System.currentTimeMillis()
                        if (now - lastAnalyzedAt >= 260L) {
                            lastAnalyzedAt = now
                            val rawBmp = imageProxy.toBitmap()
                            val rot = imageProxy.imageInfo.rotationDegrees.toFloat()
                            val rotated = if (rot != 0f) {
                                val mat = Matrix().apply { postRotate(rot) }
                                Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, mat, true)
                            } else rawBmp
                            val maxEdge = maxOf(rotated.width, rotated.height).coerceAtLeast(1)
                            val scale = 220f / maxEdge.toFloat()
                            val scaled = if (scale < 1f) {
                                Bitmap.createScaledBitmap(
                                    rotated,
                                    (rotated.width * scale).toInt().coerceAtLeast(1),
                                    (rotated.height * scale).toInt().coerceAtLeast(1),
                                    true
                                )
                            } else rotated
                            val baos = ByteArrayOutputStream()
                            scaled.compress(Bitmap.CompressFormat.JPEG, 46, baos)
                            onFrameJpeg(baos.toByteArray())
                            if (scaled !== rotated) scaled.recycle()
                            if (rotated !== rawBmp) rotated.recycle()
                            rawBmp.recycle()
                        }
                    } catch (_: Throwable) {
                    } finally {
                        imageProxy.close()
                    }
                }
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun RoundedChatBubble(
    msg: ChatMessage,
    isMine: Boolean,
    isDark: Boolean,
    voicePlaybackState: VoicePlaybackState,
    onToggleVoicePlay: () -> Unit,
    onReply: () -> Unit,
    onToggleMark: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenPhoto: (String) -> Unit,
    onSaveAttachment: (ChatAttachment) -> Unit
) {
    var showActions by remember { mutableStateOf(false) }
    val bgColor = when {
        msg.marked -> if (isDark) DarkWaMarked else WaMarkedBubble
        isMine -> if (isDark) DarkWaOutgoing else WaOutgoingBubble
        else -> if (isDark) DarkWaIncoming else WaIncomingBubble
    }
    val bubbleTextColor = if (isDark) Color(0xFFE9EDEF) else Color(0xFF111B21)
    val subtleTextColor = if (isDark) Color(0xFF9FB0B8) else WaSubtleText
    val bubbleShape = RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomStart = if (isMine) 20.dp else 6.dp,
        bottomEnd = if (isMine) 6.dp else 20.dp
    )
    val photoDataUrl = when {
        msg.attachment?.kind == "photo" -> msg.attachment.dataUrl
        msg.photo.isNotBlank() -> msg.photo
        else -> null
    }
    val canEdit = isMine && msg.editRemainingMs() > 0L

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        Surface(
            color = bgColor,
            shape = bubbleShape,
            border = if (msg.marked) BorderStroke(1.2.dp, WaMarkedBorder) else null,
            shadowElevation = 1.5.dp,
            modifier = Modifier
                .widthIn(min = 110.dp, max = 304.dp)
                .combinedClickable(
                    onClick = { showActions = !showActions },
                    onLongClick = { showActions = !showActions }
                )
        ) {
            Column(modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp)) {
                if (!isMine) {
                    Text(
                        text = msg.sender,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isDark) Color(0xFF4ADE80) else WaTealHeader
                    )
                    Spacer(Modifier.height(2.dp))
                }

                msg.replyTo?.let { rep ->
                    Surface(
                        color = Color.Black.copy(alpha = if (isDark) 0.25f else 0.05f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 5.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(24.dp)
                                    .clip(CircleShape)
                                    .background(WaTealHeader)
                            )
                            Column {
                                Text(rep.sender, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = WaTealHeader)
                                Text(rep.text, fontSize = 11.sp, color = subtleTextColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                if (photoDataUrl != null) {
                    val bmp = rememberDataUrlBitmap(photoDataUrl)
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = "Shared photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 210.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onOpenPhoto(photoDataUrl) }
                        )
                        Spacer(Modifier.height(5.dp))
                    }
                }

                if (msg.attachment?.kind == "voice") {
                    val isThisMsg = voicePlaybackState.playingMsgId == msg.id
                    val isPlayingThis = isThisMsg && voicePlaybackState.isPlaying
                    val progress = if (isThisMsg && voicePlaybackState.durationMs > 0L) {
                        (voicePlaybackState.positionMs.toFloat() / voicePlaybackState.durationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val timeSub = if (isThisMsg && voicePlaybackState.durationMs > 0L) {
                        "${PlannerFormatting.formatCallDuration(voicePlaybackState.positionMs / 1000L)} / ${PlannerFormatting.formatCallDuration(voicePlaybackState.durationMs / 1000L)}"
                    } else {
                        "${msg.attachment.name.ifBlank { "Voice Message" }} • ${PlannerFormatting.formatFileSize(msg.attachment.size)}"
                    }
                    Surface(
                        color = Color.Black.copy(alpha = if (isDark) 0.25f else 0.06f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = onToggleVoicePlay,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(WaTealHeader)
                                    .testTag("voice_play_btn_${msg.id}")
                            ) {
                                Icon(
                                    imageVector = if (isPlayingThis) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (isPlayingThis) "Pause Voice Message" else "Play Voice Message",
                                    tint = Color.White
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "🎙️ Voice Message",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = bubbleTextColor
                                )
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { progress },
                                    color = WaTealHeader,
                                    trackColor = bubbleTextColor.copy(alpha = 0.16f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape)
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = timeSub,
                                    fontSize = 10.sp,
                                    color = subtleTextColor
                                )
                            }
                        }
                    }
                } else if (msg.attachment != null && msg.attachment.kind != "photo") {
                    Surface(
                        color = Color.Black.copy(alpha = if (isDark) 0.25f else 0.05f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSaveAttachment(msg.attachment) }
                            .padding(bottom = 5.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(if (msg.attachment.kind == "video") "🎥" else "📄", fontSize = 18.sp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(msg.attachment.name, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = bubbleTextColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${PlannerFormatting.formatFileSize(msg.attachment.size)} • Tap to save", fontSize = 10.sp, color = subtleTextColor)
                            }
                        }
                    }
                }

                if (msg.text.isNotBlank()) {
                    Text(
                        text = msg.text,
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                        color = bubbleTextColor
                    )
                }

                Spacer(Modifier.height(3.dp))
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (msg.marked) {
                        Text("⭐", fontSize = 10.sp)
                    }
                    if (msg.edited) {
                        Text("edited", fontSize = 10.sp, color = subtleTextColor)
                    }
                    Text(msg.time, fontSize = 10.sp, color = subtleTextColor)
                    if (isMine) {
                        val readTickColor = if (isDark) Color(0xFF74C69D) else WaBlueTick
                        when {
                            msg.seen -> Icon(
                                imageVector = Icons.Filled.DoneAll,
                                contentDescription = "Read",
                                tint = readTickColor,
                                modifier = Modifier.size(15.dp)
                            )
                            msg.delivered -> Icon(
                                imageVector = Icons.Filled.DoneAll,
                                contentDescription = "Delivered",
                                tint = subtleTextColor,
                                modifier = Modifier.size(15.dp)
                            )
                            msg.sentToServer -> Icon(
                                imageVector = Icons.Filled.Done,
                                contentDescription = "Sent",
                                tint = subtleTextColor,
                                modifier = Modifier.size(14.dp)
                            )
                            else -> Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = "Sending",
                                tint = subtleTextColor,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
        }

        if (showActions) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                ActionChip("↩ Reply") {
                    onReply()
                    showActions = false
                }
                ActionChip(if (msg.marked) "☆ Unmark" else "⭐ Mark") {
                    onToggleMark()
                    showActions = false
                }
                if (canEdit) {
                    ActionChip("✏️ Edit") {
                        onEdit()
                        showActions = false
                    }
                }
                ActionChip("🗑️ Delete") {
                    onDelete()
                    showActions = false
                }
            }
        }
    }
}

@Composable
private fun ActionChip(label: String, onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = CircleShape,
        shadowElevation = 1.dp,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable { onClick() }
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}
