package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DailyTaskItem
import com.example.data.DayHistory
import com.example.data.PlannerFormatting
import com.example.data.StudyTaskPlanner
import com.example.data.SubjectItem
import com.example.data.TestRecordEntry
import com.example.ui.CloudSyncStatus
import com.example.ui.PlannerUiState
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.SimpleTextInputDialog
import com.example.ui.components.SubjectEditorDialog
import com.example.ui.components.TestScoreRecordDialog
import com.example.ui.components.UserAvatar
import com.example.ui.theme.HighBadgeBg
import com.example.ui.theme.HighBadgeText
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusDangerBorder
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessBorder
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningBorder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private data class DashboardConfirmRequest(
    val title: String,
    val message: String,
    val confirmLabel: String = "Confirm",
    val isDestructive: Boolean = false,
    val action: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    state: PlannerUiState,
    onManualCloudPull: () -> Unit,
    onPickDate: (String) -> Unit,
    onSelectSubjectTimer: (String) -> Unit,
    onSelectBlankTimer: () -> Unit,
    onStartTimer: () -> Unit,
    onPauseTimer: () -> Unit,
    onSaveStudyTime: () -> Unit,
    onResetTimer: () -> Unit,
    onUpdateTargetHours: (Double) -> Unit,
    onEditSubject: (String, String, String, Int, String?) -> Unit,
    onLogTestRecord: (String, Int, Int, Int, Int, Double, Double) -> Unit,
    onResetSubject: (String) -> Unit,
    onDeleteSubject: (String) -> Unit,
    onToggleClassStep: (String, Int) -> Unit,
    onToggleRevision: (String, String) -> Unit,
    onToggleWeak: (String) -> Unit,
    onSelectClassNumber: (String, Int) -> Unit,
    onSaveSubjectNote: (String, String) -> Unit,
    onToggleDailyTask: (String) -> Unit,
    onAddDailyTask: (String) -> Unit,
    onEditDailyTask: (String, String) -> Unit,
    onDeleteDailyTask: (String) -> Unit,
    onLockApp: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    var showDateDialog by remember { mutableStateOf(false) }
    var showTargetDialog by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showSaveTimeConfirm by remember { mutableStateOf(false) }
    var editingSubject by remember { mutableStateOf<SubjectItem?>(null) }
    var scoreDialogTarget by remember { mutableStateOf<Pair<SubjectItem, Int>?>(null) }
    var showAddTaskDialog by remember { mutableStateOf(false) }
    var editingDailyTask by remember { mutableStateOf<DailyTaskItem?>(null) }
    var pendingConfirm by remember { mutableStateOf<DashboardConfirmRequest?>(null) }

    val data = state.plannerData
    val activeSubs = remember(data.subjects) {
        data.subjects.filter { it.isActiveOnDashboard && !it.isFullyComplete() }
    }
    val activeTimerSub = remember(data.subjects, state.activeTimerSubId) {
        data.subjects.find { it.id == state.activeTimerSubId && !it.isFullyComplete() }
    }
    val dailyTasks = data.dailyTasksByDate[state.selectedDate] ?: emptyList()
    val allTestRecords = remember(data.dailyTestRecords) {
        data.dailyTestRecords.values.flatten().sortedByDescending { it.timestamp }
    }
    val testRecordsBySubId = remember(allTestRecords) {
        allTestRecords.groupBy { it.itemId }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Top Header Bar (Exam heading is read-only on Dashboard)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_exam_heading"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        UserAvatar(photoDataUrl = data.profile.photo, size = 32.dp)
                        Text(
                            text = data.examTitle,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val (pillBg, pillTextColor, pillBorder, pillLabel) = when (state.cloudSyncStatus) {
                            CloudSyncStatus.SYNCED -> listOf(
                                MaterialTheme.colorScheme.secondaryContainer,
                                MaterialTheme.colorScheme.onSecondaryContainer,
                                StatusSuccessBorder,
                                "☁️ Synced"
                            )
                            CloudSyncStatus.ERROR -> listOf(
                                MaterialTheme.colorScheme.errorContainer,
                                MaterialTheme.colorScheme.onErrorContainer,
                                StatusDangerBorder,
                                "☁️ Offline"
                            )
                            CloudSyncStatus.SYNCING -> listOf(
                                MaterialTheme.colorScheme.tertiaryContainer,
                                MaterialTheme.colorScheme.onTertiaryContainer,
                                StatusWarningBorder,
                                "☁️ Saving..."
                            )
                            CloudSyncStatus.CONNECTING -> listOf(
                                MaterialTheme.colorScheme.tertiaryContainer,
                                MaterialTheme.colorScheme.onTertiaryContainer,
                                StatusWarningBorder,
                                "☁️ Sync..."
                            )
                        }
                        Surface(
                            color = pillBg as Color,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, pillBorder as Color),
                            modifier = Modifier.clickable {
                                pendingConfirm = DashboardConfirmRequest(
                                    title = "☁️ Cloud Data Load?",
                                    message = "Cloud se latest study data load karein?"
                                ) { onManualCloudPull() }
                            }
                        ) {
                            Text(
                                text = pillLabel as String,
                                color = pillTextColor as Color,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .clickable {
                                    pendingConfirm = DashboardConfirmRequest(
                                        title = "🔒 App Lock Karein?",
                                        message = "Kya aap abhi App ko lock karna chahte hain?",
                                        confirmLabel = "Haan, Lock Karein"
                                    ) { onLockApp() }
                                }
                                .testTag("dashboard_lock_button")
                        ) {
                            Text(
                                text = "🔒 Lock",
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)

                val liveDateStr = PlannerFormatting.formatLiveDate(state.liveClockMillis)
                val liveTimeStr = PlannerFormatting.formatLiveTime(state.liveClockMillis)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(liveDateStr, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                        Text(liveTimeStr, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.clickable { showDateDialog = true }
                    ) {
                        Text(
                            text = "📅 ${state.selectedDate}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            // Study Timer + Daily Schedule Tracker Card
            item {
                val dailyTargetHours = data.dailyTargetHours.coerceIn(0.5, 24.0)
                val targetTotalSec = (dailyTargetHours * 3600.0).toLong().coerceAtLeast(1L)
                val todaySavedSubjectSec = (data.dailyStudySec[state.selectedDate]?.values?.sum() ?: 0L).coerceAtLeast(0L)
                val todayLiveTotalSec = todaySavedSubjectSec + state.timerDisplaySeconds
                val remainingScheduleSec = (targetTotalSec - todayLiveTotalSec).coerceAtLeast(0L)
                val scheduleFraction = (todayLiveTotalSec.toDouble() / targetTotalSec.toDouble()).toFloat().coerceIn(0f, 1f)
                val schedulePct = ((todayLiveTotalSec * 100.0) / targetTotalSec.toDouble()).toInt().coerceIn(0, 100)
                val targetAchieved = todayLiveTotalSec >= targetTotalSec
                val targetHrsLabel = if (dailyTargetHours % 1.0 == 0.0) "${dailyTargetHours.toInt()}" else "$dailyTargetHours"
                val activeTimerLabel = activeTimerSub?.name
                val isRunning = data.timerSession.running
                val timerGrad = if (isDark) {
                    listOf(Color(0xFF241D18), Color(0xFF1A1512))
                } else {
                    listOf(Color(0xFFFBF4ED), Color(0xFFF4E5D8))
                }

                Card(
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.linearGradient(timerGrad))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Two-Column Side-by-Side: Stopwatch (Left) + Daily Target & Today Studied (Right)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Left: Equal-Sized Centered Stopwatch Display
                            Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .heightIn(min = 82.dp)
                                    .testTag("stopwatch_card_box")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = activeTimerLabel?.let { "⏱️ $it" } ?: "⏱️ Bina Subject",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (activeTimerLabel != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = PlannerFormatting.formatHMS(state.timerDisplaySeconds),
                                        fontSize = 24.sp,
                                        letterSpacing = (-0.5).sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.testTag("timer_display")
                                    )
                                    Text(
                                        text = if (isRunning) "● Live Running" else "💾 Save -> Aaj Padha",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isRunning) StatusSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }

                            // Right: Today Studied vs Daily Schedule Target (Hours Editable ONLY Here)
                            Surface(
                                color = if (targetAchieved) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (targetAchieved) StatusSuccessBorder else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .heightIn(min = 82.dp)
                                    .clickable { showTargetDialog = true }
                                    .testTag("daily_schedule_progress_box")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "📊 Aaj Padha",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
                                                shape = CircleShape
                                            ) {
                                                Text(
                                                    text = "🎯 ${targetHrsLabel}h ✏️",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                )
                                            }
                                            Text(
                                                text = "$schedulePct%",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (targetAchieved) StatusSuccess else MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${PlannerFormatting.formatHMS(todayLiveTotalSec)} / ${targetHrsLabel}h",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = if (targetAchieved) {
                                            "🏆 Target Achieved!"
                                        } else {
                                            "⏳ Bacha: ${PlannerFormatting.formatHMS(remainingScheduleSec)}"
                                        },
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (targetAchieved) StatusSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // 3) Dynamic Daily Schedule Progress Bar (Yellow → Yellow/Red → Green as it completes)
                        val progressBrush = remember(scheduleFraction, targetAchieved) {
                            when {
                                targetAchieved || scheduleFraction >= 0.99f -> Brush.horizontalGradient(
                                    listOf(Color(0xFF16A34A), Color(0xFF22C55E), Color(0xFF4ADE80))
                                )
                                scheduleFraction < 0.30f -> Brush.horizontalGradient(
                                    listOf(Color(0xFFFDE047), Color(0xFFFACC15))
                                )
                                scheduleFraction < 0.65f -> Brush.horizontalGradient(
                                    listOf(Color(0xFFFACC15), Color(0xFFF97316), Color(0xFFEF4444))
                                )
                                else -> Brush.horizontalGradient(
                                    listOf(Color(0xFFFACC15), Color(0xFFEF4444), Color(0xFF22C55E))
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
                        ) {
                            if (scheduleFraction > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(scheduleFraction.coerceIn(0.02f, 1f))
                                        .clip(CircleShape)
                                        .background(progressBrush)
                                )
                            }
                        }

                        if (isRunning) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, StatusSuccessBorder)
                            ) {
                                Text(
                                    text = activeTimerLabel?.let { "🔆 $it • Screen Off Mein Bhi Chalega" }
                                        ?: "🔆 Bina Subject • General Study Chal Raha Hai",
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }

                        // Timer Target Selector Strip: Bina Subject OR any Active Subject (select-only)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val isBlankMode = activeTimerSub == null
                            Surface(
                                shape = CircleShape,
                                color = if (isBlankMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isBlankMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable {
                                        if (isRunning) {
                                            onShowMessage("⏸️ Timer chal raha hai — badalne ke liye pehle Pause ya Save karein")
                                        } else if (isBlankMode) {
                                            onShowMessage("⏱️ Bina Subject mode selected hai — chalane ke liye ▶ Start dabayein")
                                        } else {
                                            val switchMsg = if (state.timerDisplaySeconds > 0L && activeTimerSub != null) {
                                                "\"${activeTimerSub.name}\" ka ${PlannerFormatting.formatHMS(state.timerDisplaySeconds)} save karke Bina Subject timer select karein? (Ye kisi subject me add nahi hoga)"
                                            } else {
                                                "Bina Subject ke stopwatch chalane ke liye select karein? Ye sirf Aaj Padha me judega, kisi subject me add nahi hoga."
                                            }
                                            pendingConfirm = DashboardConfirmRequest(
                                                title = "⏱️ Bina Subject Select Karein?",
                                                message = switchMsg
                                            ) { onSelectBlankTimer() }
                                        }
                                    }
                                    .testTag("timer_mode_blank_chip")
                            ) {
                                Text(
                                    text = "⏱️ Bina Subject",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isBlankMode) Color.White else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }

                            activeSubs.forEach { sub ->
                                val isSubSelected = activeTimerSub?.id == sub.id
                                Surface(
                                    shape = CircleShape,
                                    color = if (isSubSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSubSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable {
                                            val cNum = sub.currentClassIdx + 1
                                            val uName = SubjectItem.shortUnitSingularFor(sub.kind)
                                            if (isRunning) {
                                                onShowMessage("⏸️ Timer chal raha hai — badalne ke liye pehle Pause ya Save karein")
                                            } else if (isSubSelected) {
                                                onShowMessage("⏱️ \"${sub.name}\" selected hai — chalane ke liye ▶ Start dabayein")
                                            } else {
                                                val switchMsg = if (state.timerDisplaySeconds > 0L) {
                                                    val prevLabel = activeTimerSub?.name ?: "Bina Subject"
                                                    "\"$prevLabel\" ka ${PlannerFormatting.formatHMS(state.timerDisplaySeconds)} save karke \"${sub.name}\" ($uName #$cNum) ko timer par select karein?"
                                                } else {
                                                    "\"${sub.name}\" ($uName #$cNum) ko timer par select karein? (▶ Start dabane par hi chalega)"
                                                }
                                                pendingConfirm = DashboardConfirmRequest(
                                                    title = "⏱️ Subject Select Karein?",
                                                    message = switchMsg
                                                ) { onSelectSubjectTimer(sub.id) }
                                            }
                                        }
                                        .testTag("timer_mode_sub_${sub.id}")
                                ) {
                                    Text(
                                        text = "📘 ${sub.name}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSubSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        // Start / Pause / Save / Reset Controls
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!isRunning) {
                                Button(
                                    onClick = {
                                        val targetSub = activeTimerSub
                                        if (targetSub == null) {
                                            pendingConfirm = DashboardConfirmRequest(
                                                title = "▶ Bina Subject Timer Start?",
                                                message = "Bina kisi subject ke general stopwatch start karein? Time sirf Aaj Padha me judega, kisi subject me add nahi hoga."
                                            ) { onStartTimer() }
                                        } else {
                                            val cNum = targetSub.currentClassIdx + 1
                                            val uName = SubjectItem.shortUnitSingularFor(targetSub.kind)
                                            pendingConfirm = DashboardConfirmRequest(
                                                title = "▶ Subject Timer Confirm Karein?",
                                                message = "\"${targetSub.name}\" ($uName #$cNum) ke liye timer start karein?"
                                            ) { onStartTimer() }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .height(48.dp)
                                        .testTag("timer_start_button")
                                ) {
                                    Text("▶ Start", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White, maxLines = 1)
                                }
                            } else {
                                Button(
                                    onClick = {
                                        pendingConfirm = DashboardConfirmRequest(
                                            title = "⏸ Timer Pause Karein?",
                                            message = "Kya aap chalta hua timer pause karna chahte hain?"
                                        ) { onPauseTimer() }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusWarning),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .height(48.dp)
                                        .testTag("timer_pause_button")
                                ) {
                                    Text("⏸ Pause", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White, maxLines = 1)
                                }
                            }
                            Button(
                                onClick = {
                                    if (state.timerDisplaySeconds <= 0L) {
                                        onShowMessage("⚠️ Pehle timer chalayein")
                                    } else {
                                        showSaveTimeConfirm = true
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .height(48.dp)
                                    .testTag("timer_save_button")
                            ) {
                                Text("💾 Save", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    if (isRunning) {
                                        onShowMessage("⏸️ Timer chal raha hai — reset ke liye pehle Pause karein")
                                    } else {
                                        showResetConfirm = true
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .height(48.dp)
                                    .testTag("timer_reset_button")
                            ) {
                                Text("↺ Reset", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Daily Task Done Checklist Card (directly below Timer, without duplicate heading/date)
            item {
                val doneCount = dailyTasks.count { it.done }
                val allMarked = dailyTasks.isNotEmpty() && doneCount == dailyTasks.size
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_daily_tasks_card")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = if (allMarked) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
                                shape = CircleShape,
                                border = if (allMarked) BorderStroke(1.dp, StatusSuccessBorder) else null
                            ) {
                                Text(
                                    "☑️ $doneCount/${dailyTasks.size} Marked",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 10.5.sp,
                                    color = if (allMarked) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                            Button(
                                onClick = { showAddTaskDialog = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(9.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 34.dp)
                                    .testTag("dashboard_add_task_btn")
                            ) {
                                Text("+ Task", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (dailyTasks.isEmpty()) {
                            Text(
                                "Koi daily task nahi hai. \"+ Task\" par tap karein.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            dailyTasks.forEach { task ->
                                val autoStep = StudyTaskPlanner.parseAutoStepTask(task.id)
                                val isAutoSubjectTask = StudyTaskPlanner.isAutoClassTask(task.id)
                                Surface(
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (task.done) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.48f) else MaterialTheme.colorScheme.background,
                                    border = BorderStroke(
                                        1.dp,
                                        if (task.done) StatusSuccessBorder else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (autoStep != null) {
                                                val sub = data.subjects.find { it.id == autoStep.subjectId }
                                                val cIdx = (autoStep.classNumber - 1).coerceAtLeast(0)
                                                val steps = sub?.classSteps?.getOrNull(cIdx) ?: listOf(false, false, false)
                                                val stepLabels = SubjectItem.stepFullLabelsFor(sub?.kind ?: SubjectItem.KIND_SUBJECT)
                                                val willBeDone = !task.done
                                                if (willBeDone && autoStep.stepIdx > 0 && !steps.getOrElse(autoStep.stepIdx - 1) { false }) {
                                                    onShowMessage("⚠️ Pehle ${stepLabels[autoStep.stepIdx - 1]} complete karein!")
                                                } else {
                                                    val willCompleteTestUnit = willBeDone && autoStep.stepIdx == 2 && sub != null &&
                                                        (sub.kind == SubjectItem.KIND_TESTBOOK || sub.kind == SubjectItem.KIND_PRACTICE)
                                                    val msg = when {
                                                        !willBeDone -> "\"${task.title}\" ko wapas Pending mark karein?"
                                                        autoStep.stepIdx == 2 -> "\"${task.title}\" complete karein? Aaj ✓ mark rahega, teeno steps poore hone par agla unit add hoga aur kal task list update hogi."
                                                        else -> "\"${task.title}\" complete karein? Aaj ✓ mark rahega aur kal list se update hoga."
                                                    }
                                                    pendingConfirm = DashboardConfirmRequest(
                                                        title = if (willBeDone) "✅ Step Complete Karein?" else "⚠️ Step Pending Karein?",
                                                        message = msg
                                                    ) {
                                                        onToggleDailyTask(task.id)
                                                        if (willCompleteTestUnit && sub != null) {
                                                            scoreDialogTarget = sub to autoStep.classNumber
                                                        }
                                                    }
                                                }
                                            } else {
                                                val willBeDone = !task.done
                                                val msg = if (isAutoSubjectTask && willBeDone) {
                                                    "\"${task.title}\" ko Complete mark karein? Active subject sync hokar agla unit auto-add ho jayega."
                                                } else {
                                                    "\"${task.title}\" ko ${if (willBeDone) "Complete" else "Pending"} mark karein?"
                                                }
                                                pendingConfirm = DashboardConfirmRequest(
                                                    title = if (willBeDone) "☑️ Task Complete Karein?" else "⚠️ Task Pending Karein?",
                                                    message = msg
                                                ) { onToggleDailyTask(task.id) }
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(
                                                        if (task.done) MaterialTheme.colorScheme.secondaryContainer
                                                        else MaterialTheme.colorScheme.surface
                                                    )
                                                    .border(
                                                        1.5.dp,
                                                        if (task.done) StatusSuccess else MaterialTheme.colorScheme.primary,
                                                        RoundedCornerShape(5.dp)
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (task.done) {
                                                    Text("✓", color = StatusSuccess, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                                                }
                                            }
                                            Text(
                                                text = task.title,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = if (task.done) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                                                textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None
                                            )
                                        }
                                        if (!isAutoSubjectTask) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                TextButton(
                                                    onClick = { editingDailyTask = task },
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("edit_daily_task_${task.id}")
                                                ) {
                                                    Text("✏️", fontSize = 12.sp)
                                                }
                                                TextButton(
                                                    onClick = {
                                                        pendingConfirm = DashboardConfirmRequest(
                                                            title = "🗑️ Task Hatayein?",
                                                            message = "Kya aap \"${task.title}\" ko delete karna chahte hain?",
                                                            confirmLabel = "Haan, Delete Karein",
                                                            isDestructive = true
                                                        ) { onDeleteDailyTask(task.id) }
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("delete_daily_task_${task.id}")
                                                ) {
                                                    Text("🗑️", fontSize = 12.sp)
                                                }
                                            }
                                        } else {
                                            Surface(
                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                                shape = CircleShape
                                            ) {
                                                Text(
                                                    text = "Auto",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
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

            // Current Active Subjects Header Card
            item(key = "active_subjects_header") {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        val overallPct = if (activeSubs.isNotEmpty()) {
                            activeSubs.sumOf { it.completionPercent() } / activeSubs.size
                        } else 0
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "🔥 Current Active Items",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            if (activeSubs.isNotEmpty()) {
                                Surface(
                                    color = if (overallPct >= 100) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
                                    shape = CircleShape
                                ) {
                                    Text(
                                        text = "Overall $overallPct%",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (overallPct >= 100) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        if (activeSubs.isEmpty()) {
                            Text(
                                "Koi active item nahi hai. Planner tab se Subject, Practice, Book ya Testbook add karein.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            if (activeSubs.isNotEmpty()) {
                items(activeSubs, key = { it.id }) { sub ->
                    val itemTestRecords = testRecordsBySubId[sub.id].orEmpty()
                    ActiveSubjectCard(
                        sub = sub,
                        isSelectedTimer = sub.id == state.activeTimerSubId,
                        isTimerRunning = data.timerSession.running,
                        itemTestRecords = itemTestRecords,
                        onSelectTimer = {
                            val cNum = sub.currentClassIdx + 1
                            val uName = SubjectItem.shortUnitSingularFor(sub.kind)
                            if (data.timerSession.running) {
                                onShowMessage("⏸️ Timer chal raha hai — badalne ke liye pehle Pause ya Save karein")
                            } else if (sub.id == state.activeTimerSubId) {
                                onShowMessage("⏱️ \"${sub.name}\" pehle se selected hai — chalane ke liye ▶ Start dabayein")
                            } else {
                                val switchMsg = if (state.timerDisplaySeconds > 0L) {
                                    val prevLabel = activeTimerSub?.name ?: "Bina Subject"
                                    "\"$prevLabel\" ka ${PlannerFormatting.formatHMS(state.timerDisplaySeconds)} save karke \"${sub.name}\" ($uName #$cNum) ko timer par select karein? (▶ Start dabane par hi chalega)"
                                } else {
                                    "\"${sub.name}\" ($uName #$cNum) ko timer par select karein? (▶ Start dabane par hi chalega)"
                                }
                                pendingConfirm = DashboardConfirmRequest(
                                    title = "⏱️ Subject Select Karein?",
                                    message = switchMsg
                                ) { onSelectSubjectTimer(sub.id) }
                            }
                        },
                        onEditSubject = { editingSubject = sub },
                        onLogScoreClick = {
                            val cIdx = sub.currentClassIdx.coerceIn(0, (sub.totalClasses - 1).coerceAtLeast(0))
                            scoreDialogTarget = sub to (cIdx + 1)
                        },
                        onStepClick = { stepIdx ->
                            val cIdx = sub.currentClassIdx.coerceIn(0, (sub.totalClasses - 1).coerceAtLeast(0))
                            val steps = sub.classSteps.getOrNull(cIdx) ?: listOf(false, false, false)
                            val stepLabels = SubjectItem.stepFullLabelsFor(sub.kind)
                            val unitLabel = SubjectItem.shortUnitSingularFor(sub.kind)
                            if (!steps.getOrElse(stepIdx) { false } && stepIdx > 0 && !steps.getOrElse(stepIdx - 1) { false }) {
                                onShowMessage("⚠️ Pehle ${stepLabels[stepIdx - 1]} complete karein!")
                            } else {
                                val willBeDone = !steps.getOrElse(stepIdx) { false }
                                val willCompleteTestUnit = willBeDone && stepIdx == 2 &&
                                    (sub.kind == SubjectItem.KIND_TESTBOOK || sub.kind == SubjectItem.KIND_PRACTICE)
                                pendingConfirm = DashboardConfirmRequest(
                                    title = if (willBeDone) "✅ Confirm Complete" else "⚠️ Confirm Undo",
                                    message = "${sub.name} ($unitLabel #${cIdx + 1}) ka ${stepLabels[stepIdx]} ${if (willBeDone) "Complete" else "Pending"} mark karein?"
                                ) {
                                    onToggleClassStep(sub.id, stepIdx)
                                    if (willCompleteTestUnit) {
                                        scoreDialogTarget = sub to (cIdx + 1)
                                    }
                                }
                            }
                        },
                        onClassClick = { cIdx ->
                            val unitLabel = SubjectItem.shortUnitSingularFor(sub.kind)
                            if (cIdx != sub.currentClassIdx) {
                                pendingConfirm = DashboardConfirmRequest(
                                    title = "📘 $unitLabel #${cIdx + 1} Active Karein?",
                                    message = "${sub.name} mein $unitLabel #${cIdx + 1} select karein?"
                                ) { onSelectClassNumber(sub.id, cIdx) }
                            }
                        }
                    )
                }
            }
        }
    }



    if (showDateDialog) {
        val utcTz = remember { TimeZone.getTimeZone("UTC") }
        val initialUtcMillis = remember(state.selectedDate) {
            runCatching {
                val parts = state.selectedDate.split("-")
                val cal = Calendar.getInstance(utcTz).apply {
                    set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt(), 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                cal.timeInMillis
            }.getOrNull() ?: System.currentTimeMillis()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showDateDialog = false },
            confirmButton = {
                Button(
                    onClick = {
                        val pickedMs = datePickerState.selectedDateMillis
                        showDateDialog = false
                        if (pickedMs != null) {
                            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                                timeZone = utcTz
                            }
                            val pickedIso = fmt.format(Date(pickedMs))
                            if (pickedIso != state.selectedDate) {
                                pendingConfirm = DashboardConfirmRequest(
                                    title = "📅 Date Select Karein?",
                                    message = "Active date ko $pickedIso par set karein?"
                                ) { onPickDate(pickedIso) }
                            }
                        }
                    },
                    modifier = Modifier.testTag("dashboard_calendar_confirm_btn")
                ) {
                    Text("Select Date")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showDateDialog = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTargetDialog) {
        val currentHrsText = if (data.dailyTargetHours % 1.0 == 0.0) {
            data.dailyTargetHours.toInt().toString()
        } else {
            data.dailyTargetHours.toString()
        }
        SimpleTextInputDialog(
            title = "🎯 Daily Study Schedule Target",
            label = "Roz Kitne Ghante Padhna Hai (0.5 - 24)",
            initialValue = currentHrsText,
            placeholder = "e.g. 8",
            keyboardType = KeyboardType.Decimal,
            onConfirm = { raw ->
                showTargetDialog = false
                val hrs = raw.trim().toDoubleOrNull()
                if (hrs == null || hrs < 0.5 || hrs > 24.0) {
                    onShowMessage("⚠️ 0.5 se 24 ke beech sahi ghante likhein")
                } else {
                    val fmt = if (hrs % 1.0 == 0.0) "${hrs.toInt()}" else "$hrs"
                    pendingConfirm = DashboardConfirmRequest(
                        title = "🎯 Daily Target Save Karein?",
                        message = "Daily study schedule target $fmt Hours set karein?"
                    ) { onUpdateTargetHours(hrs) }
                }
            },
            onDismiss = { showTargetDialog = false }
        )
    }

    if (showResetConfirm) {
        ConfirmActionDialog(
            title = "⚠️ Confirm Timer Reset",
            message = "Kya aap waqai timer ko 00:00:00 par reset karna chahte hain?",
            confirmLabel = "Confirm Reset",
            isDestructive = true,
            onConfirm = {
                onResetTimer()
                showResetConfirm = false
            },
            onDismiss = { showResetConfirm = false }
        )
    }

    if (showSaveTimeConfirm) {
        val formatted = PlannerFormatting.formatHMS(state.timerDisplaySeconds)
        val bucketLabel = activeTimerSub?.name ?: "Bina Subject (General Study)"
        val targetHint = if (activeTimerSub != null) {
            "${state.selectedDate} ke liye $bucketLabel mein $formatted save karein? Yeh Aaj Padha total mein jud jayega aur stopwatch 00:00:00 par reset hoga."
        } else {
            "${state.selectedDate} ke liye $bucketLabel mein $formatted save karein? Yeh sirf Aaj Padha total mein judega (kisi subject mein nahi)."
        }
        ConfirmActionDialog(
            title = "💾 Confirm Save Study Time",
            message = targetHint,
            confirmLabel = "Confirm & Save",
            onConfirm = {
                onSaveStudyTime()
                showSaveTimeConfirm = false
            },
            onDismiss = { showSaveTimeConfirm = false }
        )
    }

    editingSubject?.let { sub ->
        SubjectEditorDialog(
            existing = sub,
            onSave = { name, prio, total, kind ->
                editingSubject = null
                pendingConfirm = DashboardConfirmRequest(
                    title = "✏️ Item Save Karein?",
                    message = "\"$name\" ($prio, $total ${SubjectItem.unitLabelFor(kind)}) update karein?"
                ) { onEditSubject(sub.id, name, prio, total, kind) }
            },
            onReset = {
                onResetSubject(sub.id)
                editingSubject = null
            },
            onDelete = {
                onDeleteSubject(sub.id)
                editingSubject = null
            },
            onDismiss = { editingSubject = null }
        )
    }

    scoreDialogTarget?.let { (sub, unitNum) ->
        TestScoreRecordDialog(
            itemTitle = sub.name,
            unitNumber = unitNum,
            onSave = { correct, wrong, skipped, marksScored, totalMarks ->
                scoreDialogTarget = null
                val mStr = String.format(Locale.US, "%.1f", marksScored).removeSuffix(".0")
                val tStr = String.format(Locale.US, "%.1f", totalMarks).removeSuffix(".0")
                val att = (correct + wrong).coerceAtLeast(1)
                val acc = ((correct * 100.0) / att).toInt().coerceIn(0, 100)
                pendingConfirm = DashboardConfirmRequest(
                    title = "📝 Score Record Save Karein?",
                    message = "${sub.name} (Test #$unitNum):\n🏆 Number: $mStr/$tStr | 🎯 Accuracy: $acc%\n✅ Sahi: $correct | ❌ Galat: $wrong | ⏭️ Chhode: $skipped"
                ) { onLogTestRecord(sub.id, correct, wrong, skipped, unitNum, marksScored, totalMarks) }
            },
            onDismiss = { scoreDialogTarget = null }
        )
    }

    if (showAddTaskDialog) {
        SimpleTextInputDialog(
            title = "➕ Naya Daily Task Add Karein",
            label = "Daily Task Ka Naam",
            initialValue = "",
            placeholder = "e.g. SOM Numerical Practice",
            confirmLabel = "Next",
            onConfirm = { rawTitle ->
                showAddTaskDialog = false
                val trimmed = rawTitle.trim()
                if (trimmed.isNotBlank()) {
                    pendingConfirm = DashboardConfirmRequest(
                        title = "➕ Task Add Karein?",
                        message = "Kya aap \"$trimmed\" ko Daily Task mein add karna chahte hain?"
                    ) { onAddDailyTask(trimmed) }
                }
            },
            onDismiss = { showAddTaskDialog = false }
        )
    }

    editingDailyTask?.let { targetTask ->
        SimpleTextInputDialog(
            title = "✏️ Task Edit Karein",
            label = "Task Ka Naam",
            initialValue = targetTask.title,
            placeholder = "e.g. SOM Numerical Practice",
            confirmLabel = "Save",
            onConfirm = { rawTitle ->
                val trimmed = rawTitle.trim()
                editingDailyTask = null
                if (trimmed.isNotBlank() && trimmed != targetTask.title) {
                    pendingConfirm = DashboardConfirmRequest(
                        title = "✏️ Task Update Karein?",
                        message = "\"${targetTask.title}\" ko \"$trimmed\" mein badlein?"
                    ) { onEditDailyTask(targetTask.id, trimmed) }
                }
            },
            onDismiss = { editingDailyTask = null }
        )
    }

    pendingConfirm?.let { req ->
        ConfirmActionDialog(
            title = req.title,
            message = req.message,
            confirmLabel = req.confirmLabel,
            isDestructive = req.isDestructive,
            onConfirm = {
                req.action()
                pendingConfirm = null
            },
            onDismiss = { pendingConfirm = null }
        )
    }
}

@Composable
private fun ActiveSubjectCard(
    sub: SubjectItem,
    isSelectedTimer: Boolean,
    isTimerRunning: Boolean,
    itemTestRecords: List<TestRecordEntry>,
    onSelectTimer: () -> Unit,
    onEditSubject: () -> Unit,
    onLogScoreClick: () -> Unit,
    onStepClick: (Int) -> Unit,
    onClassClick: (Int) -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val cIdx = sub.currentClassIdx.coerceIn(0, (sub.totalClasses - 1).coerceAtLeast(0))
    val steps = sub.classSteps.getOrNull(cIdx) ?: listOf(false, false, false)
    val completedCount = sub.completedClassesCount()
    val isComplete = sub.isFullyComplete()
    val subjectPct = sub.completionPercent()
    val stepLabels = SubjectItem.stepShortLabelsFor(sub.kind)
    val unitLabel = SubjectItem.unitLabelFor(sub.kind)
    val showScoreBtn = sub.kind == SubjectItem.KIND_TESTBOOK || sub.kind == SubjectItem.KIND_PRACTICE

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isSelectedTimer) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f) else MaterialTheme.colorScheme.background,
        border = BorderStroke(
            if (isSelectedTimer) 1.8.dp else 1.dp,
            if (isSelectedTimer) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        shadowElevation = if (isSelectedTimer) 2.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelectTimer() }
            .testTag("dashboard_subject_card_${sub.id}")
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // 1) Header Row: Name + Kind + Priority + Count + % + (+Score for test/practice) + Edit
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        sub.name,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = CircleShape
                    ) {
                        Text(
                            SubjectItem.badgeFor(sub.kind),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Surface(
                        color = if (isDark) Color(0xFF421C26) else HighBadgeBg,
                        shape = CircleShape
                    ) {
                        Text(
                            sub.priority,
                            color = if (isDark) Color(0xFFFDA4AF) else HighBadgeText,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                    Surface(
                        color = if (isComplete) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, if (isComplete) StatusSuccessBorder else StatusDangerBorder)
                    ) {
                        Text(
                            text = if (isComplete) "DONE" else "$completedCount/${sub.totalClasses}",
                            color = if (isComplete) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Surface(
                        color = if (subjectPct >= 100) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
                        shape = CircleShape,
                        modifier = Modifier.testTag("subject_percent_${sub.id}")
                    ) {
                        Text(
                            text = "$subjectPct%",
                            color = if (subjectPct >= 100) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                    Surface(
                        color = when {
                            isSelectedTimer && isTimerRunning -> StatusSuccess
                            isSelectedTimer -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.surface
                        },
                        shape = CircleShape,
                        border = BorderStroke(
                            1.dp,
                            when {
                                isSelectedTimer && isTimerRunning -> StatusSuccess
                                isSelectedTimer -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.outlineVariant
                            }
                        )
                    ) {
                        Text(
                            text = when {
                                isSelectedTimer && isTimerRunning -> "● Running"
                                isSelectedTimer -> "⏱️ Selected"
                                else -> "▶ Select"
                            },
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isSelectedTimer) Color.White else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (showScoreBtn) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onLogScoreClick() }
                                .testTag("log_test_score_btn_${sub.id}")
                        ) {
                            Text(
                                "📝 +Score",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { onEditSubject() }
                    ) {
                        Text(
                            text = "✏️",
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // 3) Per-item progress bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LinearProgressIndicator(
                    progress = { (subjectPct / 100f).coerceIn(0f, 1f) },
                    color = if (subjectPct >= 100) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .height(5.dp)
                        .clip(CircleShape)
                )
                Text(
                    text = "$subjectPct%",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (subjectPct >= 100) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Testbook / Practice Score, Marks, Wrong, Skipped & Accuracy Analytics
            if (itemTestRecords.isNotEmpty()) {
                val sumCorrect = itemTestRecords.sumOf { it.correctCount }
                val sumWrong = itemTestRecords.sumOf { it.wrongCount }
                val sumSkipped = itemTestRecords.sumOf { it.skippedCount }
                val latest = itemTestRecords.first()
                val att = (sumCorrect + sumWrong).coerceAtLeast(1)
                val accPct = ((sumCorrect * 100.0) / att).toInt().coerceIn(0, 100)
                val mScored = String.format(Locale.US, "%.1f", latest.effectiveMarks()).removeSuffix(".0")
                val mTotal = String.format(Locale.US, "%.1f", latest.effectiveTotalMarks()).removeSuffix(".0")
                val accColor = when {
                    accPct >= 80 -> StatusSuccess
                    accPct >= 55 -> StatusWarning
                    else -> StatusDanger
                }
                val accRating = when {
                    accPct >= 85 -> "🌟 Bahut Badhiya"
                    accPct >= 70 -> "✅ Achhi Accuracy"
                    accPct >= 50 -> "📈 Sudhar Jari"
                    else -> "⚠️ Focus Karein"
                }
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("today_score_summary_${sub.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "🏆 Number: $mScored/$mTotal${if (latest.unitNumber > 0) " (Test #${latest.unitNumber})" else ""}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Surface(
                                color = accColor.copy(alpha = 0.16f),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, accColor.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = "$accPct% • $accRating",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = accColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        LinearProgressIndicator(
                            progress = { (accPct / 100f).coerceIn(0f, 1f) },
                            color = accColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(CircleShape)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    "✅ Sahi: $sumCorrect",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 3.dp)
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    "❌ Galat: $sumWrong",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 3.dp)
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    "⏭️ Chhode: $sumSkipped",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 4) 3 Compact Step Boxes
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                (0..2).forEach { stIdx ->
                    val done = steps.getOrElse(stIdx) { false }
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = if (done) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, if (done) StatusSuccessBorder else StatusDangerBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp)
                            .clickable { onStepClick(stIdx) }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 3.dp)) {
                            Text(
                                text = "${if (done) "✓ " else ""}${stepLabels[stIdx]}",
                                color = if (done) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 5) Compact 8-column Unit Number Grid (narrower height & cleaner width)
            val singularUnit = SubjectItem.shortUnitSingularFor(sub.kind)
            val stepsDoneNow = steps.count { it }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("$unitLabel (1–${sub.totalClasses})", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Surface(
                    color = if (stepsDoneNow == 3) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
                    shape = CircleShape
                ) {
                    Text(
                        "Live: $singularUnit #${cIdx + 1} ($stepsDoneNow/3)",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (stepsDoneNow == 3) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                (0 until sub.totalClasses).chunked(8).forEach { rowIndices ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        rowIndices.forEach { i ->
                            val st = sub.classSteps.getOrNull(i) ?: listOf(false, false, false)
                            val doneCount = st.count { it }
                            val bg = when {
                                doneCount == 3 -> MaterialTheme.colorScheme.secondaryContainer
                                doneCount > 0 -> MaterialTheme.colorScheme.tertiaryContainer
                                else -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                            }
                            val border = when {
                                i == cIdx -> MaterialTheme.colorScheme.primary
                                doneCount == 3 -> StatusSuccessBorder
                                doneCount > 0 -> StatusWarningBorder
                                else -> StatusDangerBorder
                            }
                            val textColor = when {
                                doneCount == 3 -> MaterialTheme.colorScheme.onSecondaryContainer
                                doneCount > 0 -> MaterialTheme.colorScheme.onTertiaryContainer
                                else -> MaterialTheme.colorScheme.onErrorContainer
                            }
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = bg,
                                border = BorderStroke(if (i == cIdx) 1.8.dp else 1.dp, border),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onClassClick(i) }
                            ) {
                                Text(
                                    text = "${i + 1}",
                                    color = textColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 3.dp)
                                )
                            }
                        }
                        repeat(8 - rowIndices.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
