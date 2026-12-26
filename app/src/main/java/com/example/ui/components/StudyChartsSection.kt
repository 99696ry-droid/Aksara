package com.example.ui.components

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PlannerAppData
import com.example.data.PlannerFormatting
import com.example.data.StudyAnalytics
import com.example.data.StudyChartPoint
import com.example.ui.theme.LocalIsDarkTheme
import java.util.Locale
import kotlin.math.roundToInt

private val SUBJECT_LINE_COLORS = listOf(
    Color(0xFFD97706), // Amber
    Color(0xFF10B981), // Emerald
    Color(0xFF65A30D), // Olive Sage
    Color(0xFFA855F7), // Violet
    Color(0xFFEF4444), // Crimson
    Color(0xFF14B8A6)  // Teal
)

private val TIME_GRAPH_COLOR_LIGHT = Color(0xFF2D6A4F) // Forest Sage
private val TIME_GRAPH_COLOR_DARK = Color(0xFF74C69D)  // Soft Sage (Dark)

internal fun sharePlainTextReport(context: Context, title: String, reportText: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, reportText)
    }
    runCatching {
        context.startActivity(Intent.createChooser(sendIntent, title))
    }
}

private fun formatCompactDuration(seconds: Long): String {
    if (seconds <= 0L) return "0m"
    val hrs = seconds / 3600L
    val mins = (seconds % 3600L) / 60L
    return when {
        hrs > 0L && mins > 0L -> "${hrs}h ${mins}m"
        hrs > 0L -> "${hrs}h"
        mins > 0L -> "${mins}m"
        else -> "${seconds}s"
    }
}

private fun formatTargetHoursCompact(hours: Double): String {
    val rounded = kotlin.math.round(hours * 10.0) / 10.0
    return if (rounded % 1.0 == 0.0) "${rounded.toInt()}h" else "${rounded}h"
}

private data class TimeAxisSpec(
    val maxSec: Long,
    val labelsTopToBottom: List<String>
)

private fun computeTimeAxisSpec(maxSec: Long): TimeAxisSpec {
    if (maxSec <= 3600L) {
        return TimeAxisSpec(
            maxSec = 3600L,
            labelsTopToBottom = listOf("60m", "45m", "30m", "15m", "0m")
        )
    }
    if (maxSec <= 7200L) {
        return TimeAxisSpec(
            maxSec = 7200L,
            labelsTopToBottom = listOf("2h", "1.5h", "1h", "30m", "0m")
        )
    }
    val rawHrs = ((maxSec + 3599L) / 3600L).toInt().coerceAtLeast(1)
    val axisMaxHours = ((rawHrs + 3) / 4) * 4
    val step = axisMaxHours / 4
    return TimeAxisSpec(
        maxSec = axisMaxHours * 3600L,
        labelsTopToBottom = listOf("${axisMaxHours}h", "${step * 3}h", "${step * 2}h", "${step}h", "0h")
    )
}

@Composable
private fun YAxisTicksColumn(
    labelsTopToBottom: List<String>,
    textColor: Color,
    horizontalAlignment: Alignment.Horizontal,
    modifier: Modifier = Modifier,
    padTop: Dp = 10.dp,
    padBottom: Dp = 10.dp
) {
    Layout(
        modifier = modifier,
        content = {
            labelsTopToBottom.forEach { label ->
                Text(
                    text = label,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = textColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val topPx = padTop.toPx()
        val bottomPx = padBottom.toPx()
        val usableH = (height - topPx - bottomPx).coerceAtLeast(1f)
        val steps = (placeables.size - 1).coerceAtLeast(1)

        layout(width, height) {
            placeables.forEachIndexed { idx, placeable ->
                val centerY = topPx + usableH * (idx.toFloat() / steps.toFloat())
                val y = (centerY - placeable.height / 2f).roundToInt().coerceIn(0, (height - placeable.height).coerceAtLeast(0))
                val x = when (horizontalAlignment) {
                    Alignment.End -> (width - placeable.width).coerceAtLeast(0)
                    Alignment.CenterHorizontally -> ((width - placeable.width) / 2).coerceAtLeast(0)
                    else -> 0
                }
                placeable.placeRelative(x, y)
            }
        }
    }
}

@Composable
fun DashboardSubjectLineGraphCard(
    data: PlannerAppData,
    referenceDateIso: String
) {
    val graphData = remember(data.subjects, data.dailyStudySec, referenceDateIso) {
        StudyAnalytics.dashboardLineGraphData(data, referenceDateIso)
    }
    var selectedSubjectId by remember(graphData.subjectSeries.size) { mutableStateOf<String?>(null) }

    val selectedSeries = graphData.subjectSeries.find { it.subjectId == selectedSubjectId }
    val activeDayValues = selectedSeries?.dailySeconds ?: graphData.totalDailySeconds
    val rawMaxSec = when {
        selectedSeries != null -> (selectedSeries.dailySeconds.maxOrNull() ?: 0L).coerceAtLeast(1800L)
        else -> maxOf(
            graphData.totalDailySeconds.maxOrNull() ?: 0L,
            graphData.subjectSeries.flatMap { it.dailySeconds }.maxOrNull() ?: 0L,
            1800L
        )
    }
    val timeAxis = remember(rawMaxSec) { computeTimeAxisSpec(rawMaxSec) }
    val maxSec = timeAxis.maxSec
    val hourLabels = timeAxis.labelsTopToBottom

    val totalPeriodSec = activeDayValues.sum()
    val cardBg = MaterialTheme.colorScheme.surface
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val titleColor = MaterialTheme.colorScheme.onPrimaryContainer
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
    val totalLineColor = MaterialTheme.colorScheme.primary

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dashboard_subject_line_graph_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "📈 Dashboard Subjects & Study Line Graph",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = titleColor
                    )
                    Text(
                        text = "${graphData.subjectSeries.size} Dashboard Items • Ending $referenceDateIso",
                        fontSize = 11.sp,
                        color = mutedColor
                    )
                }
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = formatCompactDuration(totalPeriodSec),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = titleColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val allSelected = selectedSubjectId == null
                Surface(
                    color = if (allSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, if (allSelected) MaterialTheme.colorScheme.primary else borderColor),
                    modifier = Modifier
                        .clickable { selectedSubjectId = null }
                        .testTag("line_graph_filter_all")
                ) {
                    Text(
                        text = "All Study",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (allSelected) MaterialTheme.colorScheme.onPrimary else titleColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                graphData.subjectSeries.forEachIndexed { idx, series ->
                    val lineColor = SUBJECT_LINE_COLORS[idx % SUBJECT_LINE_COLORS.size]
                    val isSelected = selectedSubjectId == series.subjectId
                    Surface(
                        color = if (isSelected) lineColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.background,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, if (isSelected) lineColor else borderColor),
                        modifier = Modifier
                            .clickable {
                                selectedSubjectId = if (isSelected) null else series.subjectId
                            }
                            .testTag("line_graph_filter_${series.subjectId}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(lineColor)
                            )
                            Text(
                                text = series.subjectName,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (isSelected) lineColor else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 38.dp)
            ) {
                activeDayValues.forEach { sec ->
                    Text(
                        text = if (sec > 0L) formatCompactDuration(sec) else "-",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (sec > 0L) titleColor else mutedColor,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                YAxisTicksColumn(
                    labelsTopToBottom = hourLabels,
                    textColor = mutedColor,
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier
                        .width(34.dp)
                        .fillMaxHeight()
                )
                Spacer(Modifier.width(4.dp))
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    val count = graphData.dateLabels.size.coerceAtLeast(1)
                    val padTop = 10.dp.toPx()
                    val padBottom = 10.dp.toPx()
                    val colW = size.width / count.toFloat()
                    val usableH = (size.height - padTop - padBottom).coerceAtLeast(1f)
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                    listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                        val y = padTop + usableH * (1f - frac)
                        drawLine(
                            color = borderColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = if (frac > 0f) dashEffect else null
                        )
                    }

                    fun pointsFor(values: List<Long>): List<Offset> {
                        return values.mapIndexed { idx, sec ->
                            val x = (idx + 0.5f) * colW
                            val ratio = (sec.toFloat() / maxSec.toFloat()).coerceIn(0f, 1f)
                            val y = padTop + usableH * (1f - ratio)
                            Offset(x, y)
                        }
                    }

                    fun drawLineSeries(pts: List<Offset>, lineColor: Color, strokeDp: Float, fillUnder: Boolean) {
                        if (pts.isEmpty()) return
                        val strokePath = Path().apply {
                            moveTo(pts.first().x, pts.first().y)
                            for (i in 1 until pts.size) {
                                lineTo(pts[i].x, pts[i].y)
                            }
                        }
                        if (fillUnder && pts.size >= 2) {
                            val fillPath = Path().apply {
                                moveTo(pts.first().x, padTop + usableH)
                                pts.forEach { lineTo(it.x, it.y) }
                                lineTo(pts.last().x, padTop + usableH)
                                close()
                            }
                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(lineColor.copy(alpha = 0.24f), lineColor.copy(alpha = 0.02f)),
                                    startY = padTop,
                                    endY = padTop + usableH
                                )
                            )
                        }
                        drawPath(
                            path = strokePath,
                            color = lineColor,
                            style = Stroke(width = strokeDp.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                        pts.forEach { p ->
                            drawCircle(color = cardBg, radius = (strokeDp + 1.5f).dp.toPx(), center = p)
                            drawCircle(color = lineColor, radius = strokeDp.dp.toPx(), center = p)
                        }
                    }

                    if (selectedSeries != null) {
                        val idx = graphData.subjectSeries.indexOfFirst { it.subjectId == selectedSeries.subjectId }.coerceAtLeast(0)
                        val color = SUBJECT_LINE_COLORS[idx % SUBJECT_LINE_COLORS.size]
                        drawLineSeries(pointsFor(selectedSeries.dailySeconds), color, strokeDp = 3f, fillUnder = true)
                    } else {
                        graphData.subjectSeries.forEachIndexed { idx, s ->
                            val color = SUBJECT_LINE_COLORS[idx % SUBJECT_LINE_COLORS.size]
                            drawLineSeries(pointsFor(s.dailySeconds), color, strokeDp = 2.2f, fillUnder = false)
                        }
                        drawLineSeries(pointsFor(graphData.totalDailySeconds), totalLineColor, strokeDp = 3f, fillUnder = true)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 38.dp)
            ) {
                graphData.dateLabels.forEachIndexed { idx, day ->
                    val isRef = graphData.dateIsos.getOrNull(idx) == referenceDateIso
                    Text(
                        text = day,
                        fontSize = 11.sp,
                        fontWeight = if (isRef) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = if (isRef) titleColor else mutedColor,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (graphData.subjectSeries.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Dashboard Items Record",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = mutedColor
                    )
                    graphData.subjectSeries.forEachIndexed { idx, s ->
                        val dotColor = SUBJECT_LINE_COLORS[idx % SUBJECT_LINE_COLORS.size]
                        val isPicked = selectedSubjectId == s.subjectId
                        Surface(
                            color = if (isPicked) dotColor.copy(alpha = 0.10f) else MaterialTheme.colorScheme.background,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (isPicked) dotColor else borderColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedSubjectId = if (isPicked) null else s.subjectId }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                    Text(
                                        text = s.subjectName,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = titleColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Text(
                                        text = "(${s.completedClasses}/${s.totalClasses})",
                                        fontSize = 10.sp,
                                        color = mutedColor
                                    )
                                }
                                Text(
                                    text = "${formatCompactDuration(s.selectedDaySec)} | 7d: ${formatCompactDuration(s.weeklyTotalSec)}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (s.selectedDaySec > 0L) MaterialTheme.colorScheme.secondary else titleColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WeeklyStudyGraphCard(
    data: PlannerAppData,
    referenceDateIso: String,
    onSelectDateFromGraph: ((String) -> Unit)? = null,
    onOpenDateReport: ((String) -> Unit)? = null
) {
    val isDark = LocalIsDarkTheme.current
    val timeColor = if (isDark) TIME_GRAPH_COLOR_DARK else TIME_GRAPH_COLOR_LIGHT
    val cardBg = MaterialTheme.colorScheme.surface
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val titleColor = MaterialTheme.colorScheme.onPrimaryContainer
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
    val highlightLineColor = MaterialTheme.colorScheme.primary

    val points = remember(data.dailyStudySec, data.dailyHistory, data.dailyTestRecords, referenceDateIso) {
        StudyAnalytics.weeklyPoints(data, referenceDateIso)
    }
    var tappedDateIso by remember(referenceDateIso) { mutableStateOf<String?>(null) }
    val activeIso = tappedDateIso ?: referenceDateIso

    val totalSec = points.sumOf { it.seconds }
    val dailyTargetHours = data.dailyTargetHours.coerceIn(0.5, 24.0)
    val weeklyTargetLabel = formatTargetHoursCompact(dailyTargetHours * 7.0)
    val weekAchievedDisplay = formatCompactDuration(totalSec)
    val weekSummaryDisplay = "$weekAchievedDisplay / $weeklyTargetLabel"
    val activeDays = points.count { it.seconds > 0L }
    val activePoint = points.firstOrNull { it.dateIso == activeIso } ?: points.lastOrNull()
    val timeAxis = remember(points) { computeTimeAxisSpec((points.maxOfOrNull { it.seconds } ?: 0L).coerceAtLeast(1800L)) }
    val maxSec = timeAxis.maxSec
    val hourLabels = timeAxis.labelsTopToBottom

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("weekly_study_graph_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val context = LocalContext.current
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "📈 Weekly Study Graph (7 Days)",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        color = titleColor
                    )
                    Text(
                        text = "Ending $referenceDateIso • Active: $activeDays/7 • Tap day",
                        fontSize = 11.sp,
                        color = mutedColor
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = weekSummaryDisplay,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = titleColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            val reportText = StudyAnalytics.buildWeekReportText(
                                data = data,
                                endDateIso = referenceDateIso,
                                ownerName = data.profile.name.ifBlank { data.owner }
                            )
                            sharePlainTextReport(context, "Share Weekly Study Report", reportText)
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("weekly_report_share_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = "Share weekly report",
                            tint = titleColor,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GraphLegendTile(
                    dotColor = timeColor,
                    label = "⏱️ Week Study",
                    value = weekSummaryDisplay,
                    modifier = Modifier.weight(1f)
                )
                if (activePoint != null) {
                    GraphLegendTile(
                        dotColor = highlightLineColor,
                        label = "📅 ${activePoint.dateIso.takeLast(5)}",
                        value = formatCompactDuration(activePoint.seconds),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Per-day time header (tappable)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 38.dp, end = 4.dp)
            ) {
                points.forEach { pt ->
                    val isInspected = pt.dateIso == activeIso
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isInspected) highlightLineColor.copy(alpha = 0.12f) else Color.Transparent)
                            .clickable {
                                tappedDateIso = pt.dateIso
                                onSelectDateFromGraph?.invoke(pt.dateIso)
                            }
                            .padding(vertical = 2.dp)
                    ) {
                        Text(
                            text = if (pt.seconds > 0L) formatCompactDuration(pt.seconds) else "0m",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (pt.seconds > 0L) timeColor else mutedColor,
                            maxLines = 1
                        )
                    }
                }
            }

            // Time-Only Straight-Line Canvas (Left: Aligned Hours Y-Axis, bottom 0-line dots)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .testTag("weekly_graph_time_row"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                YAxisTicksColumn(
                    labelsTopToBottom = hourLabels,
                    textColor = timeColor,
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier
                        .width(34.dp)
                        .fillMaxHeight()
                )
                Spacer(Modifier.width(4.dp))
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(end = 4.dp)
                        .pointerInput(points) {
                            detectTapGestures { offset ->
                                if (points.isEmpty()) return@detectTapGestures
                                val colW = (size.width.toFloat() / points.size.toFloat()).coerceAtLeast(1f)
                                val idx = (offset.x / colW).toInt().coerceIn(0, points.lastIndex)
                                val picked = points[idx]
                                tappedDateIso = picked.dateIso
                                onSelectDateFromGraph?.invoke(picked.dateIso)
                            }
                        }
                ) {
                    val count = points.size.coerceAtLeast(1)
                    val padTop = 10.dp.toPx()
                    val padBottom = 10.dp.toPx()
                    val colW = size.width / count.toFloat()
                    val usableH = (size.height - padTop - padBottom).coerceAtLeast(1f)
                    val baselineY = padTop + usableH
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                    listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                        val y = padTop + usableH * (1f - frac)
                        drawLine(
                            color = borderColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = if (frac > 0f) dashEffect else null
                        )
                    }

                    val inspectedIdx = points.indexOfFirst { it.dateIso == activeIso }
                    if (inspectedIdx >= 0) {
                        val hx = (inspectedIdx + 0.5f) * colW
                        drawRoundRect(
                            color = highlightLineColor.copy(alpha = 0.08f),
                            topLeft = Offset(inspectedIdx * colW + 2.dp.toPx(), padTop),
                            size = Size((colW - 4.dp.toPx()).coerceAtLeast(1f), usableH),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                        drawLine(
                            color = highlightLineColor.copy(alpha = 0.48f),
                            start = Offset(hx, padTop),
                            end = Offset(hx, baselineY),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
                        )
                    }

                    val timeOffsets = points.mapIndexed { idx, pt ->
                        val centerX = (idx + 0.5f) * colW
                        val timeRatio = (pt.seconds.toFloat() / maxSec.toFloat()).coerceIn(0f, 1f)
                        Offset(centerX, baselineY - usableH * timeRatio)
                    }

                    if (timeOffsets.isNotEmpty()) {
                        val linePath = Path().apply {
                            moveTo(timeOffsets.first().x, timeOffsets.first().y)
                            for (i in 1 until timeOffsets.size) {
                                lineTo(timeOffsets[i].x, timeOffsets[i].y)
                            }
                        }
                        if (timeOffsets.size >= 2) {
                            val fillPath = Path().apply {
                                addPath(linePath)
                                lineTo(timeOffsets.last().x, baselineY)
                                lineTo(timeOffsets.first().x, baselineY)
                                close()
                            }
                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(timeColor.copy(alpha = 0.16f), timeColor.copy(alpha = 0f)),
                                    startY = padTop,
                                    endY = baselineY
                                )
                            )
                        }
                        drawPath(
                            path = linePath,
                            color = timeColor,
                            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                        // Draw dots at every day point including baseline zero points so lines connect cleanly to bottom dots
                        timeOffsets.forEachIndexed { idx, p ->
                            val isSel = points[idx].dateIso == activeIso
                            val outerR = if (isSel) 5.4.dp.toPx() else 3.8.dp.toPx()
                            val innerR = if (isSel) 2.8.dp.toPx() else 1.8.dp.toPx()
                            drawCircle(color = timeColor, radius = outerR, center = p)
                            drawCircle(color = cardBg, radius = innerR, center = p)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 38.dp, end = 4.dp)
            ) {
                points.forEach { pt ->
                    val isSelected = pt.dateIso == activeIso
                    Text(
                        text = pt.label,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = if (isSelected) titleColor else mutedColor,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(4.dp))
                            .clickable {
                                tappedDateIso = pt.dateIso
                                onSelectDateFromGraph?.invoke(pt.dateIso)
                            }
                    )
                }
            }
        }
    }
}

/**
 * Study-Time-Only Straight-Line Monthly Graph with aligned Left Hours Y-axis
 * and dots on all points (including bottom 0-hour dots).
 */
@Composable
fun MonthlyStudyGraphCard(
    data: PlannerAppData,
    year: Int,
    monthZeroBased: Int,
    monthTitle: String,
    highlightedDateIso: String,
    onSelectDateFromGraph: ((String) -> Unit)? = null,
    onOpenDateReport: ((String) -> Unit)? = null
) {
    val isDark = LocalIsDarkTheme.current
    val timeColor = if (isDark) TIME_GRAPH_COLOR_DARK else TIME_GRAPH_COLOR_LIGHT
    val cardBg = MaterialTheme.colorScheme.surface
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val titleColor = MaterialTheme.colorScheme.onPrimaryContainer
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
    val highlightLineColor = MaterialTheme.colorScheme.primary

    val points: List<StudyChartPoint> = remember(data.dailyStudySec, data.dailyHistory, data.dailyTestRecords, year, monthZeroBased) {
        StudyAnalytics.monthlyPoints(data, year, monthZeroBased)
    }
    var tappedDateIso by remember(year, monthZeroBased) { mutableStateOf<String?>(null) }
    val activeIso = tappedDateIso ?: highlightedDateIso

    val totalSec = points.sumOf { it.seconds }
    val dailyTargetHours = data.dailyTargetHours.coerceIn(0.5, 24.0)
    val monthlyTargetLabel = formatTargetHoursCompact(dailyTargetHours * points.size.toDouble().coerceAtLeast(1.0))
    val monthAchievedDisplay = formatCompactDuration(totalSec)
    val monthSummaryDisplay = "$monthAchievedDisplay / $monthlyTargetLabel"
    val activeDays = points.count { it.seconds > 0L }
    val avgSecPerActiveDay = if (activeDays > 0) totalSec / activeDays else 0L
    val activePoint = points.firstOrNull { it.dateIso == activeIso } ?: points.lastOrNull()
    val timeAxis = remember(points) { computeTimeAxisSpec((points.maxOfOrNull { it.seconds } ?: 0L).coerceAtLeast(1800L)) }
    val maxSec = timeAxis.maxSec
    val hourLabels = timeAxis.labelsTopToBottom

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("monthly_study_graph_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val monthContext = LocalContext.current
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "📈 Monthly Study Graph ($monthTitle $year)",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        color = titleColor
                    )
                    Text(
                        text = "Active Days: $activeDays/${points.size} • Avg: ${formatCompactDuration(avgSecPerActiveDay)}/day",
                        fontSize = 11.sp,
                        color = mutedColor
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = monthSummaryDisplay,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = titleColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            val reportText = StudyAnalytics.buildMonthReportText(
                                data = data,
                                year = year,
                                monthZeroBased = monthZeroBased,
                                monthTitle = monthTitle,
                                ownerName = data.profile.name.ifBlank { data.owner }
                            )
                            sharePlainTextReport(monthContext, "Share Monthly Study Report", reportText)
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("monthly_report_share_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = "Share monthly report",
                            tint = titleColor,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GraphLegendTile(
                    dotColor = timeColor,
                    label = "⏱️ Month Study",
                    value = monthSummaryDisplay,
                    modifier = Modifier.weight(1f)
                )
                if (activePoint != null) {
                    GraphLegendTile(
                        dotColor = highlightLineColor,
                        label = "📅 ${activePoint.dateIso.takeLast(5)}",
                        value = formatCompactDuration(activePoint.seconds),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Time-Only Straight-Line Monthly Canvas
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .testTag("monthly_graph_time_row"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                YAxisTicksColumn(
                    labelsTopToBottom = hourLabels,
                    textColor = timeColor,
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier
                        .width(34.dp)
                        .fillMaxHeight()
                )
                Spacer(Modifier.width(4.dp))
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(end = 4.dp)
                        .pointerInput(points) {
                            detectTapGestures { offset ->
                                if (points.isEmpty()) return@detectTapGestures
                                val padX = 6.dp.toPx()
                                val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                                val count = points.size.coerceAtLeast(2)
                                val stepX = usableW / (count - 1).toFloat()
                                val rawIdx = ((offset.x - padX) / stepX).let { kotlin.math.round(it).toInt() }
                                val idx = rawIdx.coerceIn(0, points.lastIndex)
                                val picked = points[idx]
                                tappedDateIso = picked.dateIso
                                onSelectDateFromGraph?.invoke(picked.dateIso)
                            }
                        }
                ) {
                    val count = points.size.coerceAtLeast(2)
                    val padTop = 10.dp.toPx()
                    val padBottom = 10.dp.toPx()
                    val padX = 6.dp.toPx()
                    val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                    val usableH = (size.height - padTop - padBottom).coerceAtLeast(1f)
                    val baselineY = padTop + usableH
                    val stepX = usableW / (count - 1).toFloat()
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                    listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                        val y = padTop + usableH * (1f - frac)
                        drawLine(
                            color = borderColor,
                            start = Offset(padX, y),
                            end = Offset(size.width - padX, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = if (frac > 0f) dashEffect else null
                        )
                    }

                    val inspectedIdx = points.indexOfFirst { it.dateIso == activeIso }
                    if (inspectedIdx >= 0) {
                        val hx = padX + inspectedIdx * stepX
                        drawLine(
                            color = highlightLineColor.copy(alpha = 0.48f),
                            start = Offset(hx, padTop),
                            end = Offset(hx, baselineY),
                            strokeWidth = 1.6.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
                        )
                    }

                    val timeOffsets = points.mapIndexed { idx, pt ->
                        val x = padX + idx * stepX
                        val timeRatio = (pt.seconds.toFloat() / maxSec.toFloat()).coerceIn(0f, 1f)
                        Offset(x, baselineY - usableH * timeRatio)
                    }

                    if (timeOffsets.isNotEmpty()) {
                        val linePath = Path().apply {
                            moveTo(timeOffsets.first().x, timeOffsets.first().y)
                            for (i in 1 until timeOffsets.size) {
                                lineTo(timeOffsets[i].x, timeOffsets[i].y)
                            }
                        }
                        if (timeOffsets.size >= 2) {
                            val fillPath = Path().apply {
                                addPath(linePath)
                                lineTo(timeOffsets.last().x, baselineY)
                                lineTo(timeOffsets.first().x, baselineY)
                                close()
                            }
                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(timeColor.copy(alpha = 0.14f), timeColor.copy(alpha = 0f)),
                                    startY = padTop,
                                    endY = baselineY
                                )
                            )
                        }
                        drawPath(
                            path = linePath,
                            color = timeColor,
                            style = Stroke(width = 2.1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                        // Draw dots on EVERY point including baseline 0-hour points
                        timeOffsets.forEachIndexed { idx, p ->
                            val isSel = points[idx].dateIso == activeIso
                            val outerR = if (isSel) 4.8.dp.toPx() else 2.6.dp.toPx()
                            val innerR = if (isSel) 2.5.dp.toPx() else 1.3.dp.toPx()
                            drawCircle(color = timeColor, radius = outerR, center = p)
                            drawCircle(color = cardBg, radius = innerR, center = p)
                        }
                    }
                }
            }

            val lastDay = points.size
            val milestones = listOf(1, 5, 10, 15, 20, 25, lastDay).distinct()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 38.dp, end = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                milestones.forEach { day ->
                    Text(
                        text = String.format(Locale.US, "%d", day),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = mutedColor
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Best Study Day", fontSize = 10.sp, color = mutedColor)
                        Text(
                            formatCompactDuration(points.maxOfOrNull { it.seconds } ?: 0L),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = timeColor
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Avg Study / Active Day", fontSize = 10.sp, color = mutedColor)
                        Text(
                            formatCompactDuration(avgSecPerActiveDay),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = highlightLineColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GraphLegendTile(
    dotColor: Color,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = dotColor.copy(alpha = 0.10f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Text(
                    text = label,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                color = dotColor
            )
        }
    }
}
