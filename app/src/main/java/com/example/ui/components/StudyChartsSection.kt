package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PlannerAppData
import com.example.data.PlannerFormatting
import com.example.data.StudyAnalytics
import com.example.data.StudyChartPoint
import com.example.ui.theme.LocalIsDarkTheme
import java.util.Locale

private val SUBJECT_LINE_COLORS = listOf(
    Color(0xFFD97706), // Amber
    Color(0xFF10B981), // Emerald
    Color(0xFF0284C7), // Ocean Blue
    Color(0xFFA855F7), // Violet
    Color(0xFFEF4444), // Crimson
    Color(0xFF14B8A6)  // Teal
)

private val TIME_GRAPH_COLOR_LIGHT = Color(0xFFD97706)
private val TIME_GRAPH_COLOR_DARK = Color(0xFFF59E0B)
private val COMPLETE_GRAPH_COLOR_LIGHT = Color(0xFF059669)
private val COMPLETE_GRAPH_COLOR_DARK = Color(0xFF34D399)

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

private fun cleanAxisMaxCompleted(maxCompleted: Int): Int {
    val safe = maxCompleted.coerceAtLeast(1)
    return ((safe + 3) / 4) * 4 // 4, 8, 12... divides cleanly into 4 integer ticks
}

@Composable
private fun YAxisTicksColumn(
    labelsTopToBottom: List<String>,
    textColor: Color,
    horizontalAlignment: Alignment.Horizontal,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(vertical = 4.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = horizontalAlignment
    ) {
        labelsTopToBottom.forEach { label ->
            Text(
                text = label,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = textColor,
                maxLines = 1
            )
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
                    .padding(start = 28.dp)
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
                        .width(26.dp)
                        .fillMaxHeight()
                )
                Spacer(Modifier.width(2.dp))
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
                    .padding(start = 28.dp)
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
    val completeColor = if (isDark) COMPLETE_GRAPH_COLOR_DARK else COMPLETE_GRAPH_COLOR_LIGHT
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
    val inspectedPoint = remember(points, activeIso) {
        points.find { it.dateIso == activeIso } ?: points.lastOrNull()
    }

    val totalSec = points.sumOf { it.seconds }
    val totalCompleted = points.sumOf { it.completedCount }
    val activeDays = points.count { it.seconds > 0L || it.completedCount > 0 }
    val timeAxis = remember(points) { computeTimeAxisSpec((points.maxOfOrNull { it.seconds } ?: 0L).coerceAtLeast(1800L)) }
    val maxSec = timeAxis.maxSec
    val maxCompleted = cleanAxisMaxCompleted(points.maxOfOrNull { it.completedCount } ?: 0)

    val hourLabels = timeAxis.labelsTopToBottom
    val completedLabels = remember(maxCompleted) {
        val step = maxCompleted / 4
        listOf("$maxCompleted", "${step * 3}", "${step * 2}", "$step", "0")
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "📊 Weekly Dual Graph (7 Days)",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        color = titleColor
                    )
                    Text(
                        text = "Ending $referenceDateIso • Active: $activeDays/7 days • Tap chart to inspect",
                        fontSize = 11.sp,
                        color = mutedColor
                    )
                }
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = PlannerFormatting.formatHMS(totalSec),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = titleColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Dual Color Legend + Totals side-by-side
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GraphLegendTile(
                    dotColor = timeColor,
                    label = "⏱️ Hours (Left)",
                    value = formatCompactDuration(totalSec),
                    modifier = Modifier.weight(1f)
                )
                GraphLegendTile(
                    dotColor = completeColor,
                    label = "✅ Complete (Right)",
                    value = "$totalCompleted done",
                    modifier = Modifier.weight(1f)
                )
            }

            // Per-day dual value header (tappable)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 28.dp, end = 24.dp)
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
                            text = if (pt.seconds > 0L) formatCompactDuration(pt.seconds) else "-",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (pt.seconds > 0L) timeColor else mutedColor,
                            maxLines = 1
                        )
                        Text(
                            text = if (pt.completedCount > 0) "${pt.completedCount}✓" else "·",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (pt.completedCount > 0) completeColor else mutedColor,
                            maxLines = 1
                        )
                    }
                }
            }

            // Dual-Y-Axis Canvas (Left: Hours, Right: Completed Subjects/Units)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .testTag("weekly_graph_dual_axes_row"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                YAxisTicksColumn(
                    labelsTopToBottom = hourLabels,
                    textColor = timeColor,
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier
                        .width(26.dp)
                        .fillMaxHeight()
                )
                Spacer(Modifier.width(2.dp))
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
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

                    // Active inspected column subtle highlight + vertical guide line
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
                            end = Offset(hx, padTop + usableH),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
                        )
                    }

                    // Series 1: Study Time Bars + Line (Amber) aligned directly under each day column
                    val barWidth = (colW * 0.42f).coerceIn(10.dp.toPx(), 18.dp.toPx())
                    val timeCoords = points.mapIndexed { idx, pt ->
                        val x = (idx + 0.5f) * colW
                        val ratio = (pt.seconds.toFloat() / maxSec.toFloat()).coerceIn(0f, 1f)
                        val y = padTop + usableH * (1f - ratio)
                        val isInspected = pt.dateIso == activeIso
                        if (pt.seconds > 0L) {
                            val barH = (usableH * ratio).coerceAtLeast(5.dp.toPx())
                            drawRoundRect(
                                color = timeColor.copy(alpha = if (isInspected) 0.48f else 0.25f),
                                topLeft = Offset(x - barWidth / 2f, padTop + usableH - barH),
                                size = Size(barWidth, barH),
                                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                            )
                        }
                        Offset(x, y)
                    }

                    // Series 2: Completed Units Smooth Line (Emerald)
                    val compCoords = points.mapIndexed { idx, pt ->
                        val x = (idx + 0.5f) * colW
                        val ratio = (pt.completedCount.toFloat() / maxCompleted.toFloat()).coerceIn(0f, 1f)
                        Offset(x, padTop + usableH * (1f - ratio))
                    }

                    if (timeCoords.size >= 2) {
                        val timePath = Path().apply {
                            moveTo(timeCoords.first().x, timeCoords.first().y)
                            for (i in 1 until timeCoords.size) lineTo(timeCoords[i].x, timeCoords[i].y)
                        }
                        drawPath(
                            path = timePath,
                            color = timeColor,
                            style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    if (compCoords.size >= 2) {
                        val fillPath = Path().apply {
                            moveTo(compCoords.first().x, padTop + usableH)
                            compCoords.forEach { lineTo(it.x, it.y) }
                            lineTo(compCoords.last().x, padTop + usableH)
                            close()
                        }
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(completeColor.copy(alpha = 0.22f), completeColor.copy(alpha = 0.02f)),
                                startY = padTop,
                                endY = padTop + usableH
                            )
                        )
                        val compPath = Path().apply {
                            moveTo(compCoords.first().x, compCoords.first().y)
                            for (i in 1 until compCoords.size) lineTo(compCoords[i].x, compCoords[i].y)
                        }
                        drawPath(
                            path = compPath,
                            color = completeColor,
                            style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    timeCoords.forEachIndexed { idx, p ->
                        val isRef = points[idx].dateIso == activeIso
                        if (isRef) {
                            drawCircle(color = timeColor.copy(alpha = 0.24f), radius = 8.dp.toPx(), center = p)
                        }
                        drawCircle(color = cardBg, radius = if (isRef) 5.5.dp.toPx() else 4.dp.toPx(), center = p)
                        drawCircle(color = timeColor, radius = if (isRef) 3.8.dp.toPx() else 2.8.dp.toPx(), center = p)
                    }
                    compCoords.forEachIndexed { idx, p ->
                        val isRef = points[idx].dateIso == activeIso
                        if (isRef) {
                            drawCircle(color = completeColor.copy(alpha = 0.24f), radius = 8.dp.toPx(), center = p)
                        }
                        drawCircle(color = cardBg, radius = if (isRef) 5.5.dp.toPx() else 4.dp.toPx(), center = p)
                        drawCircle(color = completeColor, radius = if (isRef) 3.8.dp.toPx() else 2.8.dp.toPx(), center = p)
                    }
                }
                Spacer(Modifier.width(2.dp))
                YAxisTicksColumn(
                    labelsTopToBottom = completedLabels,
                    textColor = completeColor,
                    horizontalAlignment = Alignment.Start,
                    modifier = Modifier
                        .width(22.dp)
                        .fillMaxHeight()
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 28.dp, end = 24.dp)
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

            if (inspectedPoint != null) {
                GraphInspectedDayStrip(
                    point = inspectedPoint,
                    timeColor = timeColor,
                    completeColor = completeColor,
                    onOpenReport = onOpenDateReport?.let { cb -> { cb(inspectedPoint.dateIso) } },
                    testTag = "weekly_graph_inspected_card"
                )
            }
        }
    }
}

/**
 * Dual-Series Monthly Graph merging Study Time (Left Y-axis Hours) and Completed Items (Right Y-axis Count)
 * across every day of the selected month, with touch/tap day inspection.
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
    val completeColor = if (isDark) COMPLETE_GRAPH_COLOR_DARK else COMPLETE_GRAPH_COLOR_LIGHT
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
    val inspectedPoint = remember(points, activeIso) {
        points.find { it.dateIso == activeIso }
            ?: points.maxByOrNull { it.seconds }
            ?: points.firstOrNull()
    }

    val totalSec = points.sumOf { it.seconds }
    val totalCompleted = points.sumOf { it.completedCount }
    val activeDays = points.count { it.seconds > 0L || it.completedCount > 0 }
    val avgSecPerActiveDay = if (activeDays > 0) totalSec / activeDays else 0L
    val timeAxis = remember(points) { computeTimeAxisSpec((points.maxOfOrNull { it.seconds } ?: 0L).coerceAtLeast(1800L)) }
    val maxSec = timeAxis.maxSec
    val maxCompleted = cleanAxisMaxCompleted(points.maxOfOrNull { it.completedCount } ?: 0)

    val hourLabels = timeAxis.labelsTopToBottom
    val completedLabels = remember(maxCompleted) {
        val step = maxCompleted / 4
        listOf("$maxCompleted", "${step * 3}", "${step * 2}", "$step", "0")
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "📈 Monthly Dual Graph ($monthTitle $year)",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        color = titleColor
                    )
                    Text(
                        text = "Active Days: $activeDays/${points.size} • Avg: ${formatCompactDuration(avgSecPerActiveDay)}/day • Tap chart",
                        fontSize = 11.sp,
                        color = mutedColor
                    )
                }
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = PlannerFormatting.formatHMS(totalSec),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = titleColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GraphLegendTile(
                    dotColor = timeColor,
                    label = "⏱️ Hours (Left)",
                    value = formatCompactDuration(totalSec),
                    modifier = Modifier.weight(1f)
                )
                GraphLegendTile(
                    dotColor = completeColor,
                    label = "✅ Complete (Right)",
                    value = "$totalCompleted done",
                    modifier = Modifier.weight(1f)
                )
            }

            // Dual-Y-Axis Monthly Canvas (Left: Hours, Right: Completed Subjects/Units)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .testTag("monthly_graph_dual_axes_row"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                YAxisTicksColumn(
                    labelsTopToBottom = hourLabels,
                    textColor = timeColor,
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier
                        .width(26.dp)
                        .fillMaxHeight()
                )
                Spacer(Modifier.width(2.dp))
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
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
                            end = Offset(hx, padTop + usableH),
                            strokeWidth = 1.6.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
                        )
                    }

                    val barW = (stepX * 0.52f).coerceIn(3.dp.toPx(), 7.dp.toPx())
                    val timeCoords = points.mapIndexed { idx, pt ->
                        val x = padX + idx * stepX
                        val ratio = (pt.seconds.toFloat() / maxSec.toFloat()).coerceIn(0f, 1f)
                        val isInspected = pt.dateIso == activeIso
                        if (pt.seconds > 0L) {
                            val barH = (usableH * ratio).coerceAtLeast(3.dp.toPx())
                            drawRoundRect(
                                color = timeColor.copy(alpha = if (isInspected) 0.52f else 0.26f),
                                topLeft = Offset(x - barW / 2f, padTop + usableH - barH),
                                size = Size(barW, barH),
                                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                            )
                        }
                        Offset(x, padTop + usableH * (1f - ratio))
                    }

                    val compCoords = points.mapIndexed { idx, pt ->
                        val x = padX + idx * stepX
                        val ratio = (pt.completedCount.toFloat() / maxCompleted.toFloat()).coerceIn(0f, 1f)
                        Offset(x, padTop + usableH * (1f - ratio))
                    }

                    if (timeCoords.size >= 2) {
                        val timePath = Path().apply {
                            moveTo(timeCoords.first().x, timeCoords.first().y)
                            for (i in 1 until timeCoords.size) lineTo(timeCoords[i].x, timeCoords[i].y)
                        }
                        drawPath(
                            path = timePath,
                            color = timeColor,
                            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    if (compCoords.size >= 2) {
                        val fillPath = Path().apply {
                            moveTo(compCoords.first().x, padTop + usableH)
                            compCoords.forEach { lineTo(it.x, it.y) }
                            lineTo(compCoords.last().x, padTop + usableH)
                            close()
                        }
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(completeColor.copy(alpha = 0.22f), completeColor.copy(alpha = 0.02f)),
                                startY = padTop,
                                endY = padTop + usableH
                            )
                        )
                        val compPath = Path().apply {
                            moveTo(compCoords.first().x, compCoords.first().y)
                            for (i in 1 until compCoords.size) lineTo(compCoords[i].x, compCoords[i].y)
                        }
                        drawPath(
                            path = compPath,
                            color = completeColor,
                            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    points.forEachIndexed { idx, pt ->
                        val isRef = pt.dateIso == activeIso
                        if (pt.seconds > 0L || isRef) {
                            val p = timeCoords[idx]
                            if (isRef) {
                                drawCircle(color = timeColor.copy(alpha = 0.24f), radius = 6.5.dp.toPx(), center = p)
                            }
                            drawCircle(color = cardBg, radius = if (isRef) 4.5.dp.toPx() else 3.5.dp.toPx(), center = p)
                            drawCircle(color = timeColor, radius = if (isRef) 3.2.dp.toPx() else 2.4.dp.toPx(), center = p)
                        }
                        if (pt.completedCount > 0 || isRef) {
                            val p = compCoords[idx]
                            if (isRef) {
                                drawCircle(color = completeColor.copy(alpha = 0.24f), radius = 6.5.dp.toPx(), center = p)
                            }
                            drawCircle(color = cardBg, radius = if (isRef) 4.5.dp.toPx() else 3.5.dp.toPx(), center = p)
                            drawCircle(color = completeColor, radius = if (isRef) 3.2.dp.toPx() else 2.4.dp.toPx(), center = p)
                        }
                    }
                }
                Spacer(Modifier.width(2.dp))
                YAxisTicksColumn(
                    labelsTopToBottom = completedLabels,
                    textColor = completeColor,
                    horizontalAlignment = Alignment.Start,
                    modifier = Modifier
                        .width(22.dp)
                        .fillMaxHeight()
                )
            }

            val lastDay = points.size
            val milestones = listOf(1, 5, 10, 15, 20, 25, lastDay).distinct()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 28.dp, end = 24.dp),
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

            if (inspectedPoint != null) {
                GraphInspectedDayStrip(
                    point = inspectedPoint,
                    timeColor = timeColor,
                    completeColor = completeColor,
                    onOpenReport = onOpenDateReport?.let { cb -> { cb(inspectedPoint.dateIso) } },
                    testTag = "monthly_graph_inspected_card"
                )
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
                        Text("Best Completion Day", fontSize = 10.sp, color = mutedColor)
                        Text(
                            "${points.maxOfOrNull { it.completedCount } ?: 0} items",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = completeColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GraphInspectedDayStrip(
    point: StudyChartPoint,
    timeColor: Color,
    completeColor: Color,
    onOpenReport: (() -> Unit)?,
    testTag: String
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "📅 ${point.dateIso}",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "⏱️ ${PlannerFormatting.formatHMS(point.seconds)}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = timeColor
                    )
                    Text(
                        text = "✅ ${point.completedCount} completed",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = completeColor
                    )
                }
            }
            if (onOpenReport != null) {
                OutlinedButton(
                    onClick = onOpenReport,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    shape = RoundedCornerShape(9.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 40.dp)
                        .testTag("${testTag}_view_btn")
                ) {
                    Text("View Report →", fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
