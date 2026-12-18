package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.example.data.NoteItem
import com.example.data.PlannerFormatting
import com.example.data.RoutineReminder
import com.example.ui.PlannerUiState
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.NotesPinSetupDialog
import com.example.ui.components.SecurityLockDialog
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.NoteAmberBg
import com.example.ui.theme.NoteAmberBorder
import com.example.ui.theme.NoteCreamBg
import com.example.ui.theme.NoteCreamBorder
import com.example.ui.theme.NoteLavenderBg
import com.example.ui.theme.NoteLavenderBorder
import com.example.ui.theme.NoteMintBg
import com.example.ui.theme.NoteMintBorder
import com.example.ui.theme.NoteRoseBg
import com.example.ui.theme.NoteRoseBorder
import com.example.ui.theme.NoteSkyBg
import com.example.ui.theme.NoteSkyBorder
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessBorder
import com.example.ui.theme.StatusWarningBorder
import java.util.Locale

private data class NotePaletteOption(
    val key: String,
    val label: String,
    val lightBg: Color,
    val darkBg: Color,
    val border: Color
)

private val NOTES_PALETTE = listOf(
    NotePaletteOption("cream", "Cream", NoteCreamBg, Color(0xFF282419), NoteCreamBorder),
    NotePaletteOption("rose", "Rose", NoteRoseBg, Color(0xFF2C1B1E), NoteRoseBorder),
    NotePaletteOption("mint", "Mint", NoteMintBg, Color(0xFF162A22), NoteMintBorder),
    NotePaletteOption("sky", "Sky", NoteSkyBg, Color(0xFF172531), NoteSkyBorder),
    NotePaletteOption("amber", "Amber", NoteAmberBg, Color(0xFF2B2017), NoteAmberBorder),
    NotePaletteOption("lavender", "Lavender", NoteLavenderBg, Color(0xFF231F30), NoteLavenderBorder)
)

private fun resolvePalette(colorKey: String): NotePaletteOption {
    return NOTES_PALETTE.firstOrNull { it.key == colorKey } ?: NOTES_PALETTE.first()
}

private enum class PendingNoteAuthAction {
    EDIT,
    DELETE
}

private data class NotesConfirmRequest(
    val title: String,
    val message: String,
    val confirmLabel: String = "Confirm",
    val isDestructive: Boolean = false,
    val onConfirm: () -> Unit
)

@Composable
fun NotesScreen(
    state: PlannerUiState,
    onToggleRoutineDone: (String) -> Unit,
    onAddRoutineReminder: (title: String, hour: Int, minute: Int) -> Unit,
    onUpdateRoutineReminder: (id: String, title: String, hour: Int, minute: Int) -> Unit,
    onToggleRoutineReminder: (id: String, enabled: Boolean) -> Unit,
    onDeleteRoutineReminder: (id: String) -> Unit,
    onSendTestRoutineNotification: () -> Unit,
    onAddNote: (title: String, content: String, colorKey: String, category: String) -> Unit,
    onUpdateNote: (id: String, title: String, content: String, colorKey: String, category: String?) -> Unit,
    onDeleteNote: (id: String) -> Unit,
    onVerifyNotesPin: (String) -> Boolean,
    onUpdateNotesPin: (oldPin: String, newPin: String, biometricVerified: Boolean) -> Boolean,
    onToggleNotesLock: (enabled: Boolean, oldPin: String, biometricVerified: Boolean) -> Boolean
) {
    val isDark = LocalIsDarkTheme.current
    val context = LocalContext.current
    var showComposer by remember { mutableStateOf(false) }
    var draftTitle by remember { mutableStateOf("") }
    var draftContent by remember { mutableStateOf("") }
    var draftColorKey by remember { mutableStateOf("cream") }

    var showNotesPinSetupDialog by remember { mutableStateOf(false) }
    var showAddRoutineDialog by remember { mutableStateOf(false) }
    var editingRoutineReminder by remember { mutableStateOf<RoutineReminder?>(null) }

    // Note edit/delete require: (1) Confirmation -> (2) Notes Lock Password -> (3) Action
    var pendingConfirm by remember { mutableStateOf<NotesConfirmRequest?>(null) }
    var authTargetNote by remember { mutableStateOf<Pair<NoteItem, PendingNoteAuthAction>?>(null) }
    var editingNote by remember { mutableStateOf<NoteItem?>(null) }

    var pendingAfterNotifPerm by remember { mutableStateOf<(() -> Unit)?>(null) }
    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingAfterNotifPerm
        pendingAfterNotifPerm = null
        if (granted && action != null) {
            action()
        }
    }

    fun runWithNotifPermission(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                pendingAfterNotifPerm = action
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        action()
    }

    val routines = state.plannerData.routineReminders
    val (routineDoneCount, routineTotalCount) = remember(
        state.plannerData.routineReminders,
        state.plannerData.dailyRoutineDoneByDate,
        state.selectedDate
    ) {
        state.plannerData.routineCompletionCountsFor(state.selectedDate)
    }

    // Notes section holds only pure Vichar / Notes
    val pureNotes = remember(state.plannerData.notes) {
        state.plannerData.notes
            .filter { it.category != NoteItem.CATEGORY_PERSONAL_WORK }
            .sortedByDescending { it.updatedAt }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("notes_screen"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1) Compact Header Banner with Auto-Backup chip, Lock & Naya Vichar button
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val headerGrad = if (isDark) {
                    listOf(Color(0xFF282019), Color(0xFF1B1714))
                } else {
                    listOf(Color(0xFFFDF5EC), Color(0xFFF5E5D5))
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(headerGrad))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.NoteAdd,
                                        contentDescription = "Daily Routine aur Mere Vichar",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "Routine & Mere Vichar",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Routine: $routineDoneCount/$routineTotalCount • Vichar: ${pureNotes.size}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f),
                            border = BorderStroke(1.dp, StatusSuccessBorder)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CloudDone,
                                    contentDescription = "Auto Backup Active",
                                    tint = StatusSuccess,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Auto-Backup",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                pendingConfirm = NotesConfirmRequest(
                                    title = "🔒 Notes Lock Password",
                                    message = "Kya aap Notes edit/delete lock password set ya change karna chahte hain?",
                                    confirmLabel = "Aage Badhein"
                                ) {
                                    showNotesPinSetupDialog = true
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("notes_lock_settings_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = "Notes Lock",
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.size(4.dp))
                            Text(
                                text = if (state.plannerData.security.lockNotes) "Lock (ON)" else "Lock (OFF)",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Button(
                            onClick = { showComposer = !showComposer },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("notes_tab_add_button")
                        ) {
                            Icon(
                                imageVector = if (showComposer) Icons.Filled.Close else Icons.Filled.Add,
                                contentDescription = if (showComposer) "Band Karein" else "Naya Vichar",
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.size(4.dp))
                            Text(if (showComposer) "Band Karein" else "+ Naya Vichar", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Composer for writing a new Vichar / Note
        if (showComposer) {
            item {
                val theme = resolvePalette(draftColorKey)
                val cardBg = if (isDark) theme.darkBg else theme.lightBg
                Surface(
                    color = cardBg,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, theme.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notes_tab_composer")
                ) {
                    NotesScreenComposer(
                        title = draftTitle,
                        onTitleChange = { draftTitle = it },
                        content = draftContent,
                        onContentChange = { draftContent = it },
                        colorKey = draftColorKey,
                        onColorChange = { draftColorKey = it },
                        actionLabel = "💭 Vichar Save Karein",
                        onSave = {
                            val titleSnap = draftTitle
                            val contentSnap = draftContent
                            val colorSnap = draftColorKey
                            pendingConfirm = NotesConfirmRequest(
                                title = "💭 Vichar Save Karein?",
                                message = "Kya aap ye naya Vichar / Note save karna chahte hain?",
                                confirmLabel = "Haan, Save Karein"
                            ) {
                                onAddNote(titleSnap, contentSnap, colorSnap, NoteItem.CATEGORY_NOTE)
                                draftTitle = ""
                                draftContent = ""
                                draftColorKey = "cream"
                                showComposer = false
                            }
                        }
                    )
                }
            }
        }

        // 2) TOP CARD: Daily Routine (Confirmation to complete, turns green today, resets tomorrow & logged in Daily Report)
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("routine_reminders_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Alarm,
                                        contentDescription = "Daily Routine",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "⏰ Daily Routine ($routineDoneCount/$routineTotalCount)",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.5.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Complete karne par aaj Green • Notes me safe & Auto-Backup ON",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    runWithNotifPermission { onSendTestRoutineNotification() }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                                    .testTag("routine_test_notif_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.NotificationsActive,
                                    contentDescription = "Test Reminder",
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.size(3.dp))
                                Text("Test", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = { showAddRoutineDialog = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                                    .testTag("routine_add_btn")
                            ) {
                                Text("+ Add", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (routines.isEmpty()) {
                        Text(
                            text = "Abhi koi daily routine nahi hai. \"+ Add\" dabakar time set karein.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            routines.forEach { reminder ->
                                val isDoneToday = state.plannerData.isRoutineDoneOn(state.selectedDate, reminder.id)
                                val rowBg = when {
                                    isDoneToday -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                                    reminder.enabled -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                                    else -> MaterialTheme.colorScheme.background
                                }
                                val rowBorder = when {
                                    isDoneToday -> StatusSuccessBorder
                                    reminder.enabled -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = rowBg,
                                    border = BorderStroke(1.dp, rowBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { editingRoutineReminder = reminder }
                                        .testTag("routine_item_${reminder.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 4.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        // Completion checkbox with 48dp touch target + confirmation dialog
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    val willDone = !isDoneToday
                                                    pendingConfirm = NotesConfirmRequest(
                                                        title = if (willDone) "✅ Routine Complete Karein?" else "⏳ Pending Mark Karein?",
                                                        message = "\"${reminder.title}\" (${reminder.formattedTime12h()}) ko aaj ke liye ${if (willDone) "Complete (Done)" else "Pending"} mark karein?",
                                                        confirmLabel = if (willDone) "Haan, Done" else "Pending Karein"
                                                    ) {
                                                        onToggleRoutineDone(reminder.id)
                                                    }
                                                }
                                                .padding(10.dp)
                                                .testTag("routine_done_toggle_${reminder.id}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(
                                                        if (isDoneToday) StatusSuccess
                                                        else MaterialTheme.colorScheme.surface
                                                    )
                                                    .border(
                                                        width = 1.6.dp,
                                                        color = if (isDoneToday) StatusSuccess else MaterialTheme.colorScheme.primary,
                                                        shape = RoundedCornerShape(6.dp)
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (isDoneToday) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Check,
                                                        contentDescription = "Routine Complete",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            }
                                        }

                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = reminder.title,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = if (isDoneToday) MaterialTheme.colorScheme.onSecondaryContainer
                                                    else MaterialTheme.colorScheme.onPrimaryContainer,
                                                    textDecoration = if (isDoneToday) TextDecoration.LineThrough else TextDecoration.None,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (isDoneToday) {
                                                    Surface(
                                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                                        shape = CircleShape,
                                                        border = BorderStroke(1.dp, StatusSuccessBorder)
                                                    ) {
                                                        Text(
                                                            text = "✓ Done",
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = "🔔 ${reminder.formattedTime12h()} • ${if (reminder.enabled) "Alarm ON" else "Alarm OFF"} (Tap to edit)",
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (reminder.enabled) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        IconButton(
                                            onClick = {
                                                pendingConfirm = NotesConfirmRequest(
                                                    title = "🗑️ Reminder Delete Karein?",
                                                    message = "\"${reminder.title}\" (${reminder.formattedTime12h()}) ko delete karein?",
                                                    confirmLabel = "Haan, Delete",
                                                    isDestructive = true
                                                ) { onDeleteRoutineReminder(reminder.id) }
                                            },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("routine_delete_${reminder.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = "Delete reminder",
                                                tint = StatusDanger,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }

                                        Switch(
                                            checked = reminder.enabled,
                                            onCheckedChange = { next ->
                                                if (next) {
                                                    runWithNotifPermission {
                                                        onToggleRoutineReminder(reminder.id, true)
                                                    }
                                                } else {
                                                    onToggleRoutineReminder(reminder.id, false)
                                                }
                                            },
                                            modifier = Modifier.testTag("routine_switch_${reminder.id}")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3) MERE VICHAR / NOTES SECTION
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("notes_thoughts_section")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "💭 Mere Vichar & Notes",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.5.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Add/Edit par auto-backup chalu • Edit/Delete par lock suraksha",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape
                        ) {
                            Text(
                                text = "${pureNotes.size} Notes",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }

                    if (pureNotes.isEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.background,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp, horizontal = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Description,
                                    contentDescription = "No Notes",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = "Abhi koi Vichar / Note save nahi hai",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Button(
                                    onClick = { showComposer = true },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text("➕ Naya Vichar Likhein", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (pureNotes.isNotEmpty()) {
            items(pureNotes, key = { it.id }) { note ->
                val theme = resolvePalette(note.colorKey)
                val cardBg = if (isDark) theme.darkBg else theme.lightBg
                Surface(
                    color = cardBg,
                    shape = RoundedCornerShape(15.dp),
                    border = BorderStroke(1.3.dp, theme.border),
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            pendingConfirm = NotesConfirmRequest(
                                title = "✏️ Note Edit Karein?",
                                message = "\"${note.title}\" ko edit karne ke liye aage badhein?",
                                confirmLabel = "Haan, Edit"
                            ) {
                                if (state.plannerData.security.lockNotes) {
                                    authTargetNote = note to PendingNoteAuthAction.EDIT
                                } else {
                                    editingNote = note
                                }
                            }
                        }
                        .testTag("note_item_${note.id}")
                ) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .widthIn(min = 5.dp)
                                .background(theme.border)
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = theme.border.copy(alpha = 0.25f)
                                    ) {
                                        Text(
                                            text = theme.label,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = note.title,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            pendingConfirm = NotesConfirmRequest(
                                                title = "✏️ Note Edit Karein?",
                                                message = if (state.plannerData.security.lockNotes) {
                                                    "\"${note.title}\" ko edit karne ke liye Notes Lock verify karein."
                                                } else {
                                                    "\"${note.title}\" ko edit karein?"
                                                },
                                                confirmLabel = "Haan, Edit"
                                            ) {
                                                if (state.plannerData.security.lockNotes) {
                                                    authTargetNote = note to PendingNoteAuthAction.EDIT
                                                } else {
                                                    editingNote = note
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("edit_note_${note.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Edit,
                                            contentDescription = "Edit Note",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            pendingConfirm = NotesConfirmRequest(
                                                title = "🗑️ Note Delete Karein?",
                                                message = "Kya aap waqai \"${note.title}\" ko delete karna chahte hain?",
                                                confirmLabel = "Haan, Delete",
                                                isDestructive = true
                                            ) {
                                                if (state.plannerData.security.lockNotes) {
                                                    authTargetNote = note to PendingNoteAuthAction.DELETE
                                                } else {
                                                    onDeleteNote(note.id)
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("delete_note_${note.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = "Delete Note",
                                            tint = StatusDanger,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            if (note.content.isNotBlank()) {
                                Text(
                                    text = note.content,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            val stamp = PlannerFormatting.formatNoteTimestamp(note.updatedAt)
                            if (stamp.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "🕒 $stamp IST",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Tap card to edit",
                                        fontSize = 9.5.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddRoutineDialog || editingRoutineReminder != null) {
        val target = editingRoutineReminder
        RoutineReminderEditorDialog(
            existing = target,
            onSave = { title, hour24, minute ->
                showAddRoutineDialog = false
                editingRoutineReminder = null
                val preview = RoutineReminder("tmp", title, hour24, minute, true).formattedTime12h()
                pendingConfirm = NotesConfirmRequest(
                    title = if (target == null) "⏰ Routine Reminder Add Karein?" else "✏️ Routine Save Karein?",
                    message = "\"$title\" ko roz $preview par bajne ke liye save karein?",
                    confirmLabel = "Haan, Save"
                ) {
                    runWithNotifPermission {
                        if (target == null) {
                            onAddRoutineReminder(title, hour24, minute)
                        } else {
                            onUpdateRoutineReminder(target.id, title, hour24, minute)
                        }
                    }
                }
            },
            onDismiss = {
                showAddRoutineDialog = false
                editingRoutineReminder = null
            }
        )
    }

    if (showNotesPinSetupDialog) {
        NotesPinSetupDialog(
            security = state.plannerData.security,
            onSave = onUpdateNotesPin,
            onToggleNotesLock = onToggleNotesLock,
            onDismiss = { showNotesPinSetupDialog = false }
        )
    }

    authTargetNote?.let { (targetNote, action) ->
        SecurityLockDialog(
            title = if (action == PendingNoteAuthAction.EDIT) "🔒 Edit Lock" else "🔒 Delete Lock",
            subtitle = "Notes ${if (action == PendingNoteAuthAction.EDIT) "edit" else "delete"} karne ke liye fingerprint lagayein ya Notes Lock password dalein.",
            allowBiometric = true,
            onBiometricUnlocked = {
                authTargetNote = null
                when (action) {
                    PendingNoteAuthAction.EDIT -> editingNote = targetNote
                    PendingNoteAuthAction.DELETE -> onDeleteNote(targetNote.id)
                }
            },
            onVerify = { entered ->
                val ok = onVerifyNotesPin(entered)
                if (ok) {
                    authTargetNote = null
                    when (action) {
                        PendingNoteAuthAction.EDIT -> editingNote = targetNote
                        PendingNoteAuthAction.DELETE -> onDeleteNote(targetNote.id)
                    }
                }
                ok
            },
            onCancel = { authTargetNote = null }
        )
    }

    editingNote?.let { note ->
        NotesTabEditorDialog(
            initialTitle = note.title,
            initialContent = note.content,
            initialColorKey = note.colorKey,
            onConfirm = { t, c, colorKey ->
                editingNote = null
                pendingConfirm = NotesConfirmRequest(
                    title = "💾 Changes Save Karein?",
                    message = "\"$t\" ke changes save karein?",
                    confirmLabel = "Save Karein"
                ) {
                    onUpdateNote(note.id, t, c, colorKey, NoteItem.CATEGORY_NOTE)
                }
            },
            onDismiss = { editingNote = null }
        )
    }

    pendingConfirm?.let { req ->
        ConfirmActionDialog(
            title = req.title,
            message = req.message,
            confirmLabel = req.confirmLabel,
            isDestructive = req.isDestructive,
            onConfirm = {
                val act = req.onConfirm
                pendingConfirm = null
                act()
            },
            onDismiss = { pendingConfirm = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoutineReminderEditorDialog(
    existing: RoutineReminder?,
    onSave: (title: String, hour24: Int, minute: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val initH24 = existing?.hour ?: 6
    val initM = existing?.minute ?: 0
    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
    var isPm by remember(existing) { mutableStateOf(initH24 >= 12) }
    var hour12 by remember(existing) {
        mutableIntStateOf(
            when {
                initH24 == 0 -> 12
                initH24 > 12 -> initH24 - 12
                else -> initH24
            }
        )
    }
    var minute by remember(existing) { mutableIntStateOf(initM.coerceIn(0, 59)) }

    val quickPresets = remember {
        listOf(
            Triple("🌅 Subah Uthna", 5, 30),
            Triple("📚 Library Jana", 8, 0),
            Triple("💧 Break / Pani", 14, 0),
            Triple("📖 Evening Revision", 18, 0),
            Triple("🌙 Sone Ka Time", 22, 30)
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 330.dp)
                .testTag("routine_editor_dialog")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (existing == null) "⏰ Naya Routine Reminder" else "✏️ Reminder Edit Karein",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickPresets.forEach { (presetLabel, pHour24, pMin) ->
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    title = presetLabel
                                    isPm = pHour24 >= 12
                                    hour12 = when {
                                        pHour24 == 0 -> 12
                                        pHour24 > 12 -> pHour24 - 12
                                        else -> pHour24
                                    }
                                    minute = pMin
                                }
                        ) {
                            Text(
                                text = presetLabel,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Kaam / Routine Naam") },
                    placeholder = { Text("e.g. Subah Uthna, Library Jana") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("routine_title_input")
                )

                Surface(
                    color = MaterialTheme.colorScheme.background,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Hour", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(
                                    onClick = { hour12 = if (hour12 <= 1) 12 else hour12 - 1 },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.minimumInteractiveComponentSize().size(48.dp)
                                ) { Text("−", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                                Text(
                                    text = String.format(Locale.US, "%02d", hour12),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 18.sp,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                )
                                OutlinedButton(
                                    onClick = { hour12 = if (hour12 >= 12) 1 else hour12 + 1 },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.minimumInteractiveComponentSize().size(48.dp)
                                ) { Text("+", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                            }
                        }

                        Text(":", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Min", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(
                                    onClick = { minute = if (minute < 5) 55 else (minute - 5) },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.minimumInteractiveComponentSize().size(48.dp)
                                ) { Text("−", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                                Text(
                                    text = String.format(Locale.US, "%02d", minute),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 18.sp,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                )
                                OutlinedButton(
                                    onClick = { minute = (minute + 5) % 60 },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.minimumInteractiveComponentSize().size(48.dp)
                                ) { Text("+", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(false to "AM", true to "PM").forEach { (pmFlag, label) ->
                        val picked = isPm == pmFlag
                        OutlinedButton(
                            onClick = { isPm = pmFlag },
                            colors = if (picked) {
                                ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer
                                )
                            } else {
                                ButtonDefaults.outlinedButtonColors()
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                        ) {
                            Text(label, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) { Text("Cancel") }
                    Button(
                        onClick = {
                            val cleanTitle = title.trim()
                            if (cleanTitle.isNotBlank()) {
                                val h24 = when {
                                    !isPm && hour12 == 12 -> 0
                                    !isPm -> hour12
                                    isPm && hour12 == 12 -> 12
                                    else -> hour12 + 12
                                }
                                onSave(cleanTitle, h24, minute)
                            }
                        },
                        enabled = title.trim().isNotBlank(),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("routine_save_btn")
                    ) {
                        Text("Save")
                    }
                }
            }
        }
    }
}

@Composable
private fun NotesScreenComposer(
    title: String,
    onTitleChange: (String) -> Unit,
    content: String,
    onContentChange: (String) -> Unit,
    colorKey: String,
    onColorChange: (String) -> Unit,
    actionLabel: String?,
    onSave: (() -> Unit)?
) {
    Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = title,
            onValueChange = onTitleChange,
            label = { Text("Title (Jaise: Aaj ka Vichar)") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("note_title_input")
        )

        OutlinedTextField(
            value = content,
            onValueChange = onContentChange,
            label = { Text("Apna Vichar / Note likhein...") },
            minLines = 3,
            maxLines = 6,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 90.dp)
                .testTag("note_content_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NOTES_PALETTE.forEach { option ->
                val selected = option.key == colorKey
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(option.lightBg)
                        .border(
                            width = if (selected) 2.5.dp else 1.5.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else option.border,
                            shape = CircleShape
                        )
                        .clickable { onColorChange(option.key) },
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "${option.label} selected",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        if (actionLabel != null && onSave != null) {
            Button(
                onClick = onSave,
                enabled = title.isNotBlank() || content.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("save_note_button")
            ) {
                Text(actionLabel, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun NotesTabEditorDialog(
    initialTitle: String,
    initialContent: String,
    initialColorKey: String,
    onConfirm: (title: String, content: String, colorKey: String) -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var content by remember(initialContent) { mutableStateOf(initialContent) }
    var colorKey by remember(initialColorKey) { mutableStateOf(initialColorKey) }
    val theme = resolvePalette(colorKey)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (isDark) theme.darkBg else theme.lightBg,
        title = { Text("✏️ Edit Vichar", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer) },
        text = {
            NotesScreenComposer(
                title = title,
                onTitleChange = { title = it },
                content = content,
                onContentChange = { content = it },
                colorKey = colorKey,
                onColorChange = { colorKey = it },
                actionLabel = null,
                onSave = null
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, content, colorKey) },
                enabled = title.isNotBlank() || content.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("Update")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("Cancel")
            }
        }
    )
}
