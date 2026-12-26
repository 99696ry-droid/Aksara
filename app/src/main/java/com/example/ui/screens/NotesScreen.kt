package com.example.ui.screens

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.ui.window.DialogProperties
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
import java.util.Calendar
import java.util.Locale

private fun remainingMillisUntilAlarm(hour24: Int, minute: Int, nowMillis: Long): Long {
    val nowCal = PlannerFormatting.istCalendar(nowMillis)
    val targetCal = PlannerFormatting.istCalendar(nowMillis).apply {
        set(Calendar.HOUR_OF_DAY, hour24.coerceIn(0, 23))
        set(Calendar.MINUTE, minute.coerceIn(0, 59))
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        if (timeInMillis <= nowCal.timeInMillis) {
            add(Calendar.DAY_OF_MONTH, 1)
        }
    }
    return (targetCal.timeInMillis - nowMillis).coerceAtLeast(0L)
}

private fun formatCountdownLabel(remainingMillis: Long): String {
    val totalSec = (remainingMillis / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hrs > 0L) {
        String.format(Locale.US, "%02dh %02dm %02ds", hrs, mins, secs)
    } else {
        String.format(Locale.US, "%02dm %02ds", mins, secs)
    }
}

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
    NotePaletteOption("sky", "Mist", NoteSkyBg, Color(0xFF192821), NoteSkyBorder),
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
    onTogglePersonalWorkDone: (String) -> Unit = {},
    onAddNotesTask: (String) -> Unit = {},
    onToggleNotesTask: (String) -> Unit = {},
    onDeleteNotesTask: (String) -> Unit = {},
    onVerifyNotesPin: (String) -> Boolean,
    onUpdateNotesPin: (oldPin: String, newPin: String, biometricVerified: Boolean) -> Boolean,
    onToggleNotesLock: (enabled: Boolean, oldPin: String, biometricVerified: Boolean) -> Boolean
) {
    val isDark = LocalIsDarkTheme.current
    val context = LocalContext.current
    var showComposer by remember { mutableStateOf(false) }
    var draftCategory by remember { mutableStateOf(NoteItem.CATEGORY_NOTE) }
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

    val pureNotes = remember(state.plannerData.notes) {
        state.plannerData.notes
            .filter { it.category.lowercase() != NoteItem.CATEGORY_PERSONAL_WORK }
            .sortedByDescending { it.updatedAt }
    }
    val personalWorkNotes = remember(state.plannerData.notes) {
        state.plannerData.notes
            .filter { it.category.lowercase() == NoteItem.CATEGORY_PERSONAL_WORK }
            .sortedByDescending { it.updatedAt }
    }
    val visibleNotesTasks = remember(state.plannerData.notesTasks, state.selectedDate) {
        state.plannerData.notesTasks.filter { t ->
            !t.done || t.completedDateIso.isBlank() || t.completedDateIso == state.selectedDate
        }
    }
    val todayIso = PlannerFormatting.todayIso(state.liveClockMillis)
    val groupedNotes = remember(pureNotes, todayIso) {
        pureNotes.groupBy { note ->
            PlannerFormatting.formatNoteDateGroupHeader(note.updatedAt, todayIso)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("notes_screen"),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1) TOP: Daily Routine Alarms (clean, slim, confirmation on done, resets daily)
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
                            val nextUpcoming = remember(routines, state.liveClockMillis) {
                                routines
                                    .filter { it.enabled }
                                    .map { r -> r to remainingMillisUntilAlarm(r.hour, r.minute, state.liveClockMillis) }
                                    .minByOrNull { it.second }
                            }
                            Column {
                                Text(
                                    text = "⏰ Daily Routine ($routineDoneCount/$routineTotalCount)",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                if (nextUpcoming != null) {
                                    Text(
                                        text = "⏳ Next: ${nextUpcoming.first.title} (${formatCountdownLabel(nextUpcoming.second)})",
                                        fontSize = 10.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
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

                    val canExactAlarm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        remember(context) {
                            (context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)
                                ?.canScheduleExactAlarms() ?: true
                        }
                    } else {
                        true
                    }
                    if (!canExactAlarm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                            Uri.parse("package:${context.packageName}")
                                        )
                                    )
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("routine_exact_alarm_perm_btn")
                        ) {
                            Text(
                                text = "⏰ Allow Exact Alarm Permission",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    if (routines.isEmpty()) {
                        Text(
                            text = "No daily routines yet. Tap \"+ Add\" to set a reminder.",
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
                                        // Completion checkbox with 48dp touch target — stops ringing alarm immediately on tap
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { onToggleRoutineDone(reminder.id) }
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
                                            val countdownText = if (reminder.enabled) {
                                                val remMs = remainingMillisUntilAlarm(reminder.hour, reminder.minute, state.liveClockMillis)
                                                "🔔 ${reminder.formattedTime12h()} • ⏳ ${formatCountdownLabel(remMs)}"
                                            } else {
                                                "🔔 ${reminder.formattedTime12h()} • Alarm OFF (Tap to edit)"
                                            }
                                            Text(
                                                text = countdownText,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (reminder.enabled) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        IconButton(
                                            onClick = {
                                                pendingConfirm = NotesConfirmRequest(
                                                    title = "🗑️ Delete Reminder?",
                                                    message = "Delete \"${reminder.title}\" (${reminder.formattedTime12h()})?",
                                                    confirmLabel = "Yes, Delete",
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

        // 2) BOTTOM: My Thoughts & Notes (slim header + popup composer trigger + date-wise slim cards)
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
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
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "💭 My Thoughts & Notes",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.5.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = CircleShape
                                ) {
                                    Text(
                                        text = "${pureNotes.size}",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${pureNotes.size} notes · ${personalWorkNotes.size} personal work · ${visibleNotesTasks.size} tasks",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { showComposer = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(9.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("notes_tab_add_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Add Thought or Note",
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.size(4.dp))
                            Text("Add", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (pureNotes.isEmpty() && personalWorkNotes.isEmpty() && visibleNotesTasks.isEmpty()) {
                        Text(
                            text = "No thoughts, personal work, or tasks yet. Tap \"+ Add\" to write one.",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                }
            }
        }

        if (pureNotes.isNotEmpty()) {
            groupedNotes.forEach { (dateHeader, dayNotes) ->
                item(key = "note_date_group_$dateHeader") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp, start = 2.dp, end = 2.dp)
                            .testTag("note_date_header_$dateHeader"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                            shape = CircleShape
                        ) {
                            Text(
                                text = "📅 $dateHeader",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = "${dayNotes.size} ${if (dayNotes.size == 1) "note" else "notes"}",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                items(dayNotes, key = { it.id }) { note ->
                    val theme = resolvePalette(note.colorKey)
                    val cardBg = if (isDark) theme.darkBg else theme.lightBg
                    Surface(
                        color = cardBg,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, theme.border),
                        tonalElevation = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                pendingConfirm = NotesConfirmRequest(
                                    title = "✏️ Edit Note?",
                                    message = "Open \"${note.title}\" for editing?",
                                    confirmLabel = "Yes, Edit"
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
                                    .widthIn(min = 4.dp)
                                    .background(theme.border)
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = theme.border.copy(alpha = 0.25f)
                                        ) {
                                            Text(
                                                text = theme.label,
                                                fontSize = 8.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                            )
                                        }
                                        Text(
                                            text = note.title,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp,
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
                                                    title = "✏️ Edit Note?",
                                                    message = if (state.plannerData.security.lockNotes) {
                                                        "Verify Notes Lock to edit \"${note.title}\"."
                                                    } else {
                                                        "Open \"${note.title}\" for editing?"
                                                    },
                                                    confirmLabel = "Yes, Edit"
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
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                pendingConfirm = NotesConfirmRequest(
                                                    title = "🗑️ Delete Note?",
                                                    message = "Are you sure you want to delete \"${note.title}\"?",
                                                    confirmLabel = "Yes, Delete",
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
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }

                                if (note.content.isNotBlank()) {
                                    Text(
                                        text = note.content,
                                        fontSize = 12.5.sp,
                                        lineHeight = 17.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                val stamp = PlannerFormatting.formatNoteTimestamp(note.updatedAt)
                                if (stamp.isNotBlank()) {
                                    Text(
                                        text = "🕒 $stamp IST",
                                        fontSize = 9.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (personalWorkNotes.isNotEmpty()) {
            item(key = "notes_personal_work_section") {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notes_personal_work_section")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "🗂️ Personal Work (${personalWorkNotes.size})",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        personalWorkNotes.forEach { pw ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (pw.isDone) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                                else MaterialTheme.colorScheme.background,
                                border = BorderStroke(
                                    1.dp,
                                    if (pw.isDone) StatusSuccessBorder else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .clickable { onTogglePersonalWorkDone(pw.id) }
                                            .padding(horizontal = 4.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = if (pw.isDone) "☑️" else "☐",
                                            fontSize = 14.sp
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = pw.title,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                textDecoration = if (pw.isDone) TextDecoration.LineThrough else TextDecoration.None,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            if (pw.content.isNotBlank()) {
                                                Text(
                                                    text = pw.content,
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            pendingConfirm = NotesConfirmRequest(
                                                title = "🗑️ Delete Item?",
                                                message = "Delete \"${pw.title}\"?",
                                                confirmLabel = "Yes, Delete",
                                                isDestructive = true
                                            ) { onDeleteNote(pw.id) }
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Delete Personal Work",
                                            tint = StatusDanger,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (visibleNotesTasks.isNotEmpty()) {
            item(key = "notes_tasks_section") {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notes_tasks_section")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "✅ Notes Tasks (${visibleNotesTasks.size})",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        visibleNotesTasks.forEach { nt ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (nt.done) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                                else MaterialTheme.colorScheme.background,
                                border = BorderStroke(
                                    1.dp,
                                    if (nt.done) StatusSuccessBorder else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .clickable { onToggleNotesTask(nt.id) }
                                            .padding(horizontal = 4.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = if (nt.done) "☑️" else "☐",
                                            fontSize = 14.sp
                                        )
                                        Text(
                                            text = nt.title,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            textDecoration = if (nt.done) TextDecoration.LineThrough else TextDecoration.None,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteNotesTask(nt.id) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Delete Notes Task",
                                            tint = StatusDanger,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showComposer) {
        val theme = resolvePalette(draftColorKey)
        val cardBg = if (isDark) theme.darkBg else theme.lightBg
        Dialog(
            onDismissRequest = { showComposer = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                color = cardBg,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.2.dp, theme.border),
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 14.dp)
                    .imePadding()
                    .testTag("notes_composer_dialog")
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when (draftCategory) {
                                NoteItem.CATEGORY_PERSONAL_WORK -> "🗂️ New Personal Work"
                                "TASK" -> "✅ New Notes Task"
                                else -> "💭 New Thought / Note"
                            },
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        IconButton(
                            onClick = { showComposer = false },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close Note Composer",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            NoteItem.CATEGORY_NOTE to "My Notes",
                            NoteItem.CATEGORY_PERSONAL_WORK to "Personal Work",
                            "TASK" to "Daily Task"
                        ).forEach { (catKey, catLbl) ->
                            val picked = draftCategory == catKey
                            OutlinedButton(
                                onClick = { draftCategory = catKey },
                                shape = CircleShape,
                                colors = if (picked) {
                                    ButtonDefaults.outlinedButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer
                                    )
                                } else ButtonDefaults.outlinedButtonColors(),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = catLbl,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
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
                            showDetailsAndPalette = draftCategory != "TASK",
                            actionLabel = when (draftCategory) {
                                NoteItem.CATEGORY_PERSONAL_WORK -> "🗂️ Save Work"
                                "TASK" -> "✅ Save Task"
                                else -> "💭 Save Thought"
                            },
                            onSave = {
                                val titleSnap = draftTitle
                                val contentSnap = draftContent
                                val colorSnap = draftColorKey
                                val catSnap = draftCategory
                                if (catSnap == "TASK") {
                                    if (titleSnap.isNotBlank()) {
                                        onAddNotesTask(titleSnap)
                                        draftTitle = ""
                                        draftContent = ""
                                        draftCategory = NoteItem.CATEGORY_NOTE
                                        showComposer = false
                                    }
                                } else {
                                    pendingConfirm = NotesConfirmRequest(
                                        title = if (catSnap == NoteItem.CATEGORY_PERSONAL_WORK) "🗂️ Save Personal Work?" else "💭 Save Thought?",
                                        message = "Do you want to save this entry to your notes?",
                                        confirmLabel = "Yes, Save"
                                    ) {
                                        onAddNote(titleSnap, contentSnap, colorSnap, catSnap)
                                        draftTitle = ""
                                        draftContent = ""
                                        draftColorKey = "cream"
                                        draftCategory = NoteItem.CATEGORY_NOTE
                                        showComposer = false
                                    }
                                }
                            },
                            expandContent = draftCategory != "TASK"
                        )
                    }
                }
            }
        }
    }

    if (showAddRoutineDialog || editingRoutineReminder != null) {
        val target = editingRoutineReminder
        val targetIsDoneToday = target != null && state.plannerData.isRoutineDoneOn(state.selectedDate, target.id)
        RoutineReminderEditorDialog(
            existing = target,
            isDoneToday = targetIsDoneToday,
            onToggleDone = if (target != null) {
                {
                    onToggleRoutineDone(target.id)
                    editingRoutineReminder = null
                }
            } else null,
            onToggleEnabled = if (target != null) {
                { nextEnabled ->
                    if (nextEnabled) {
                        runWithNotifPermission { onToggleRoutineReminder(target.id, true) }
                    } else {
                        onToggleRoutineReminder(target.id, false)
                    }
                    editingRoutineReminder = target.copy(enabled = nextEnabled)
                }
            } else null,
            onDelete = if (target != null) {
                {
                    editingRoutineReminder = null
                    pendingConfirm = NotesConfirmRequest(
                        title = "🗑️ Delete Reminder?",
                        message = "Delete \"${target.title}\" (${target.formattedTime12h()})?",
                        confirmLabel = "Yes, Delete",
                        isDestructive = true
                    ) { onDeleteRoutineReminder(target.id) }
                }
            } else null,
            onSave = { title, hour24, minute ->
                showAddRoutineDialog = false
                editingRoutineReminder = null
                runWithNotifPermission {
                    if (target == null) {
                        onAddRoutineReminder(title, hour24, minute)
                    } else {
                        onUpdateRoutineReminder(target.id, title, hour24, minute)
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
            subtitle = "",
            allowBiometric = state.plannerData.security.biometricAppLock,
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
                    title = "💾 Save Changes?",
                    message = "Save changes to \"$t\"?",
                    confirmLabel = "Save"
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
    isDoneToday: Boolean = false,
    onToggleDone: (() -> Unit)? = null,
    onToggleEnabled: ((Boolean) -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onSave: (title: String, hour24: Int, minute: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val initH24 = existing?.hour ?: 6
    val initM = existing?.minute ?: 0
    var title by remember(existing?.id) { mutableStateOf(existing?.title.orEmpty()) }
    var isPm by remember(existing?.id) { mutableStateOf(initH24 >= 12) }
    var hour12 by remember(existing?.id) {
        mutableIntStateOf(
            when {
                initH24 == 0 -> 12
                initH24 > 12 -> initH24 - 12
                else -> initH24
            }
        )
    }
    var minute by remember(existing?.id) { mutableIntStateOf(initM.coerceIn(0, 59)) }

    val quickPresets = remember {
        listOf(
            Triple("🌅 Wake Up", 5, 30),
            Triple("📚 Library Time", 8, 0),
            Triple("💧 Water / Break", 14, 0),
            Triple("📖 Evening Revision", 18, 0),
            Triple("🌙 Sleep Time", 22, 30)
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
                .widthIn(max = 340.dp)
                .testTag("routine_editor_dialog")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (existing == null) "⏰ New Routine Reminder" else "✏️ Edit Routine & Alarm",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    if (existing != null && onDelete != null) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("routine_popup_delete_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Delete reminder",
                                tint = StatusDanger,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                if (existing != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (onToggleDone != null) {
                            Button(
                                onClick = onToggleDone,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isDoneToday) MaterialTheme.colorScheme.surfaceVariant else StatusSuccess,
                                    contentColor = if (isDoneToday) MaterialTheme.colorScheme.onSurfaceVariant else Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                                    .testTag("routine_popup_done_btn")
                            ) {
                                Text(
                                    text = if (isDoneToday) "⏳ Mark Pending" else "✅ Done & Stop Alarm",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                        if (onToggleEnabled != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (existing.enabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background,
                                border = BorderStroke(
                                    1.dp,
                                    if (existing.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                                    .clickable { onToggleEnabled(!existing.enabled) }
                                    .testTag("routine_popup_alarm_toggle")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = if (existing.enabled) "🔔 ON" else "🔕 OFF",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (existing.enabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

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
                    label = { Text("Routine Title") },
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
                            Text("Min (−1/+1)", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(
                                    onClick = { minute = if (minute == 0) 59 else minute - 1 },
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
                                    onClick = { minute = (minute + 1) % 60 },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.minimumInteractiveComponentSize().size(48.dp)
                                ) { Text("+", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                            }
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable {
                                val nextMinCal = PlannerFormatting.istCalendar(System.currentTimeMillis()).apply {
                                    add(Calendar.MINUTE, 1)
                                }
                                val h24 = nextMinCal.get(Calendar.HOUR_OF_DAY)
                                isPm = h24 >= 12
                                hour12 = when {
                                    h24 == 0 -> 12
                                    h24 > 12 -> h24 - 12
                                    else -> h24
                                }
                                minute = nextMinCal.get(Calendar.MINUTE)
                                if (title.isBlank()) title = "⏰ Routine Alarm"
                            }
                            .testTag("routine_quick_plus_1m")
                    ) {
                        Text(
                            text = "⚡ +1 Min Now",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                    listOf(0, 15, 30, 45).forEach { quickMin ->
                        val pickedMin = minute == quickMin
                        Surface(
                            shape = CircleShape,
                            color = if (pickedMin) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.background,
                            border = BorderStroke(
                                1.dp,
                                if (pickedMin) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { minute = quickMin }
                        ) {
                            Text(
                                text = String.format(Locale.US, ":%02d", quickMin),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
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
    onSave: (() -> Unit)?,
    showDetailsAndPalette: Boolean = true,
    expandContent: Boolean = false,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .then(if (expandContent) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = title,
            onValueChange = onTitleChange,
            label = { Text("Title") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("note_title_input")
        )

        if (showDetailsAndPalette) {
            OutlinedTextField(
                value = content,
                onValueChange = onContentChange,
                label = { Text("Write your thought or note...") },
                minLines = if (expandContent) 10 else 5,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (expandContent) Modifier.weight(1f)
                        else Modifier.heightIn(min = 180.dp)
                    )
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
        }

        if (actionLabel != null && onSave != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (secondaryActionLabel != null && onSecondaryAction != null) {
                    OutlinedButton(
                        onClick = onSecondaryAction,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(secondaryActionLabel, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                Button(
                    onClick = onSave,
                    enabled = title.isNotBlank() || content.isNotBlank(),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(if (secondaryActionLabel != null && onSecondaryAction != null) 1.4f else 1f)
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("save_note_button")
                ) {
                    Text(actionLabel, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = if (isDark) theme.darkBg else theme.lightBg,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.2.dp, theme.border),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 14.dp)
                .imePadding()
                .testTag("notes_editor_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "✏️ Edit Note",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close Note Editor",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                NotesScreenComposer(
                    title = title,
                    onTitleChange = { title = it },
                    content = content,
                    onContentChange = { content = it },
                    colorKey = colorKey,
                    onColorChange = { colorKey = it },
                    actionLabel = "Update Note",
                    onSave = { onConfirm(title, content, colorKey) },
                    expandContent = true,
                    secondaryActionLabel = "Cancel",
                    onSecondaryAction = onDismiss
                )
            }
        }
    }
}
