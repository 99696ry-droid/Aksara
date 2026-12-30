package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PlannerFormatting
import com.example.ui.PlannerUiState
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.DateDetailDialog
import com.example.ui.components.MonthlyStudyGraphCard
import com.example.ui.components.WeeklyStudyGraphCard
import com.example.ui.theme.CalDarkActiveBg
import com.example.ui.theme.CalDarkActiveBorder
import com.example.ui.theme.CalDarkActiveText
import com.example.ui.theme.CalDarkBannerEnd
import com.example.ui.theme.CalDarkBannerStart
import com.example.ui.theme.CalDarkDoneBg
import com.example.ui.theme.CalDarkDoneBorder
import com.example.ui.theme.CalDarkDoneText
import com.example.ui.theme.CalDarkFutureBg
import com.example.ui.theme.CalDarkFutureBorder
import com.example.ui.theme.CalDarkFutureDot
import com.example.ui.theme.CalDarkMissedBg
import com.example.ui.theme.CalDarkMissedBorder
import com.example.ui.theme.CalDarkMissedText
import com.example.ui.theme.CalDarkSelectedBg
import com.example.ui.theme.CalDarkSelectedBorder
import com.example.ui.theme.CalDarkSundayText
import com.example.ui.theme.CalDarkTodayBorder
import com.example.ui.theme.CalDarkWeekdayBg
import com.example.ui.theme.CalDarkWeekdayText
import com.example.ui.theme.CalLightActiveBg
import com.example.ui.theme.CalLightActiveBorder
import com.example.ui.theme.CalLightActiveText
import com.example.ui.theme.CalLightBannerEnd
import com.example.ui.theme.CalLightBannerStart
import com.example.ui.theme.CalLightDoneBg
import com.example.ui.theme.CalLightDoneBorder
import com.example.ui.theme.CalLightDoneText
import com.example.ui.theme.CalLightFutureBg
import com.example.ui.theme.CalLightFutureBorder
import com.example.ui.theme.CalLightFutureDot
import com.example.ui.theme.CalLightMissedBg
import com.example.ui.theme.CalLightMissedBorder
import com.example.ui.theme.CalLightMissedText
import com.example.ui.theme.CalLightSelectedBg
import com.example.ui.theme.CalLightSelectedBorder
import com.example.ui.theme.CalLightSundayText
import com.example.ui.theme.CalLightTodayBorder
import com.example.ui.theme.CalLightWeekdayBg
import com.example.ui.theme.CalLightWeekdayText
import com.example.ui.theme.LocalIsDarkTheme
import java.util.Calendar
import java.util.Locale

private val MONTH_NAMES = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December"
)

private fun formatMicroDuration(seconds: Long): String {
    if (seconds <= 0L) return ""
    val hrs = seconds / 3600L
    val mins = (seconds % 3600L) / 60L
    return when {
        hrs > 0L -> "${hrs}h"
        mins > 0L -> "${mins}m"
        else -> "1m"
    }
}

@Composable
fun StudyDayScreen(
    state: PlannerUiState,
    onChangeMonth: (Int) -> Unit,
    onSelectCalendarDate: (String) -> Unit
) {
    var showDetailPopup by remember { mutableStateOf(false) }
    var pendingCalendarDateConfirm by remember { mutableStateOf<String?>(null) }
    val isDark = LocalIsDarkTheme.current

    val year = state.calendarYear
    val month = state.calendarMonth.coerceIn(0, 11)
    val todayIso = PlannerFormatting.todayIso()
    val data = state.plannerData

    val firstDayOffset = remember(year, month) {
        PlannerFormatting.istCalendar().apply {
            set(year, month, 1)
        }.get(Calendar.DAY_OF_WEEK) - 1
    }
    val daysInMonth = remember(year, month) {
        PlannerFormatting.istCalendar().apply {
            set(year, month, 1)
        }.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    val totalCells = firstDayOffset + daysInMonth
    val rowsCount = (totalCells + 6) / 7

    val bannerBrush = remember(isDark) {
        Brush.horizontalGradient(
            if (isDark) listOf(CalDarkBannerStart, CalDarkBannerEnd)
            else listOf(CalLightBannerStart, CalLightBannerEnd)
        )
    }
    val weekdayBg = if (isDark) CalDarkWeekdayBg else CalLightWeekdayBg
    val weekdayText = if (isDark) CalDarkWeekdayText else CalLightWeekdayText
    val sundayText = if (isDark) CalDarkSundayText else CalLightSundayText

    val doneBg = if (isDark) CalDarkDoneBg else CalLightDoneBg
    val doneBorder = if (isDark) CalDarkDoneBorder else CalLightDoneBorder
    val doneText = if (isDark) CalDarkDoneText else CalLightDoneText

    val activeBg = if (isDark) CalDarkActiveBg else CalLightActiveBg
    val activeBorder = if (isDark) CalDarkActiveBorder else CalLightActiveBorder
    val activeText = if (isDark) CalDarkActiveText else CalLightActiveText

    val missedBg = if (isDark) CalDarkMissedBg else CalLightMissedBg
    val missedBorder = if (isDark) CalDarkMissedBorder else CalLightMissedBorder
    val missedText = if (isDark) CalDarkMissedText else CalLightMissedText

    val futureBg = if (isDark) CalDarkFutureBg else CalLightFutureBg
    val futureBorder = if (isDark) CalDarkFutureBorder else CalLightFutureBorder
    val futureDot = if (isDark) CalDarkFutureDot else CalLightFutureDot

    val selectedBg = if (isDark) CalDarkSelectedBg else CalLightSelectedBg
    val selectedBorder = if (isDark) CalDarkSelectedBorder else CalLightSelectedBorder
    val todayBorder = if (isDark) CalDarkTodayBorder else CalLightTodayBorder

    val dayStates = remember(
        year,
        month,
        daysInMonth,
        todayIso,
        data.dailyStudySec,
        data.dailyHistory,
        data.dailyTasksByDate,
        data.dailyTestRecords
    ) {
        (1..daysInMonth).map { dayNum ->
            val dateStr = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayNum)
            val totalSec = (data.dailyStudySec[dateStr] ?: emptyMap()).values.sum()
            val hist = data.dailyHistory[dateStr]
            val hasCompleted = hist?.completedLog?.any { !it.startsWith("⏰ ") } == true
            val hasTasksDone = data.dailyTasksByDate[dateStr]?.any { it.done } == true
            val hasTests = data.dailyTestRecords[dateStr]?.isNotEmpty() == true
            val isDoneDay = totalSec >= 3600L || hasCompleted
            val isActiveDay = !isDoneDay && (totalSec > 0L || hasTasksDone || hasTests)
            val isMissedDay = !isDoneDay && !isActiveDay && dateStr <= todayIso
            listOf(dateStr, totalSec, isDoneDay, isActiveDay, isMissedDay)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("study_day_calendar_card")
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Clean Compact Indigo Header Banner
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(bannerBrush)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val inspectedDayLabel = remember(state.inspectedCalendarDate, month, year) {
                                    val parts = state.inspectedCalendarDate.split("-")
                                    if (parts.size == 3) {
                                        val d = parts[2].toIntOrNull() ?: 0
                                        val m = (parts[1].toIntOrNull() ?: (month + 1)) - 1
                                        val y = parts[0].toIntOrNull() ?: year
                                        if (d in 1..31 && m in 0..11) "$d ${MONTH_NAMES[m]} $y" else "${MONTH_NAMES[month]} $year"
                                    } else {
                                        "${MONTH_NAMES[month]} $year"
                                    }
                                }
                                Text(
                                    "📅 $inspectedDayLabel",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    "${MONTH_NAMES[month]} $year • Tap a date",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.38f))
                                ) {
                                    IconButton(
                                        onClick = { onChangeMonth(-1) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                            contentDescription = "Previous month",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.38f))
                                ) {
                                    IconButton(
                                        onClick = { onChangeMonth(1) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = "Next month",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Natural Earthy Legend Chips
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LegendPill(
                            "🌿 1hr+ / Done",
                            doneBg,
                            doneText
                        )
                        LegendPill(
                            "🌾 Active",
                            activeBg,
                            activeText
                        )
                        LegendPill(
                            "🌫️ No Study",
                            missedBg,
                            missedText
                        )
                    }

                    // Weekday headers inside calm linen strip
                    Surface(
                        color = weekdayBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                        ) {
                            listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEachIndexed { idx, d ->
                                Text(
                                    text = d,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (idx == 0) sundayText else weekdayText,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Month days grid
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        for (r in 0 until rowsCount) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                for (c in 0 until 7) {
                                    val cellIdx = r * 7 + c
                                    val dayNum = cellIdx - firstDayOffset + 1
                                    if (dayNum < 1 || dayNum > daysInMonth) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    } else {
                                        val entry = dayStates[dayNum - 1]
                                        val dateStr = entry[0] as String
                                        val totalSec = entry[1] as Long
                                        val isDoneDay = entry[2] as Boolean
                                        val isActiveDay = entry[3] as Boolean
                                        val isMissedDay = entry[4] as Boolean

                                        val isToday = dateStr == todayIso
                                        val isSelected = dateStr == state.inspectedCalendarDate
                                        val microTime = formatMicroDuration(totalSec)

                                        val tileBg = when {
                                            isSelected -> selectedBg
                                            isDoneDay -> doneBg
                                            isActiveDay -> activeBg
                                            isMissedDay -> missedBg
                                            else -> futureBg
                                        }
                                        val tileBorder = when {
                                            isSelected -> selectedBorder
                                            isToday -> todayBorder
                                            isDoneDay -> doneBorder
                                            isActiveDay -> activeBorder
                                            isMissedDay -> missedBorder
                                            else -> futureBorder
                                        }
                                        val numColor = when {
                                            isSelected -> Color.White
                                            isDoneDay -> doneText
                                            isActiveDay -> activeText
                                            isMissedDay -> missedText
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }
                                        val dotColor = when {
                                            isSelected -> Color.White
                                            isDoneDay -> doneBorder
                                            isActiveDay -> activeBorder
                                            isMissedDay -> missedBorder
                                            else -> futureDot
                                        }
                                        val microColor = when {
                                            isSelected -> Color.White.copy(alpha = 0.92f)
                                            totalSec >= 3600L -> doneText
                                            else -> activeText
                                        }

                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .clip(RoundedCornerShape(11.dp))
                                                .background(tileBg)
                                                .border(
                                                    width = if (isSelected || isToday) 1.8.dp else 1.dp,
                                                    color = tileBorder,
                                                    shape = RoundedCornerShape(11.dp)
                                                )
                                                .clickable {
                                                    pendingCalendarDateConfirm = dateStr
                                                }
                                                .padding(vertical = 6.dp)
                                                .testTag("calendar_day_$dateStr")
                                        ) {
                                            Text(
                                                text = dayNum.toString(),
                                                fontSize = 12.sp,
                                                fontWeight = if (isSelected || isToday) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                color = numColor
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            if (microTime.isNotEmpty()) {
                                                Text(
                                                    text = microTime,
                                                    fontSize = 8.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = microColor,
                                                    maxLines = 1
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .size(6.dp)
                                                        .clip(CircleShape)
                                                        .background(dotColor)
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
        }

        // Dual Weekly Study Graph (Study Time + Completed Subjects)
        item {
            WeeklyStudyGraphCard(
                data = data,
                referenceDateIso = state.inspectedCalendarDate.ifBlank { todayIso },
                onSelectDateFromGraph = { iso -> onSelectCalendarDate(iso) },
                onOpenDateReport = { iso ->
                    onSelectCalendarDate(iso)
                    showDetailPopup = true
                }
            )
        }

        // Dual Monthly Study Graph (Study Time + Completed Subjects)
        item {
            MonthlyStudyGraphCard(
                data = data,
                year = year,
                monthZeroBased = month,
                monthTitle = MONTH_NAMES[month],
                highlightedDateIso = state.inspectedCalendarDate,
                onSelectDateFromGraph = { iso -> onSelectCalendarDate(iso) },
                onOpenDateReport = { iso ->
                    onSelectCalendarDate(iso)
                    showDetailPopup = true
                }
            )
        }
    }

    pendingCalendarDateConfirm?.let { targetDate ->
        ConfirmActionDialog(
            title = "📊 View Daily Report?",
            message = "View complete Daily Report for $targetDate (Study Time, Tests & Tasks)?",
            confirmLabel = "Yes, View",
            onConfirm = {
                pendingCalendarDateConfirm = null
                onSelectCalendarDate(targetDate)
                showDetailPopup = true
            },
            onDismiss = { pendingCalendarDateConfirm = null }
        )
    }

    if (showDetailPopup) {
        DateDetailDialog(
            dateStr = state.inspectedCalendarDate,
            data = data,
            onDismiss = { showDetailPopup = false }
        )
    }
}

@Composable
private fun LegendPill(text: String, bg: Color, textColor: Color) {
    Surface(color = bg, shape = CircleShape) {
        Text(
            text = text,
            color = textColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
