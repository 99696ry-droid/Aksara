package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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

private fun cleanAxisMaxHours(maxSec: Long): Int {
    val rawHrs = ((maxSec + 3599L) / 3600L).toInt().coerceAtLeast(1)
    return ((rawHrs + 3) / 4) * 4 // 4h, 8h, 12h, 16h... divides cleanly into 4 quarters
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
        modifier = modifier.padding(vertical = 2.dp),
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
    val axisMaxHours = cleanAxisMaxHours(rawMaxSec)
    val maxSec = axisMaxHours * 3600L
    val hourLabels = remember(axisMaxHours) {
        val step = axisMaxHours / 4
        listOf("${axisMaxHours}h", "${step * 3}h", "${step * 2}h", "${step}h", "0h")
    }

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
                    val count = graphData.dateLabels.size.coerceAtLeast(2)
                    val padTop = 8.dp.toPx()
                    val padBottom = 8.dp.toPx()
                    val padX = 12.dp.toPx()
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

                    fun pointsFor(values: List<Long>): List<Offset> {
                        return values.mapIndexed { idx, sec ->
                            val x = padX + idx * stepX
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

/**
 * Dual-Series Weekly Graph merging Study Time (Left Y-axis Hours) and Completed Items (Right Y-axis Count)
 * side-by-side in one cohesive visualization.
 */
@Composable
fun WeeklyStudyGraphCard(
    data: PlannerAppData,
    referenceDateIso: String
) {
    val isDark = LocalIsDarkTheme.current
    val timeColor = if (isDark) TIME_GRAPH_COLOR_DARK else TIME_GRAPH_COLOR_LIGHT
    val completeColor = if (isDark) COMPLETE_GRAPH_COLOR_DARK else COMPLETE_GRAPH_COLOR_LIGHT
    val cardBg = MaterialTheme.colorScheme.surface
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val titleColor = MaterialTheme.colorScheme.onPrimaryContainer
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant

    val points = remember(data.dailyStudySec, data.dailyHistory, data.dailyTestRecords, referenceDateIso) {
        StudyAnalytics.weeklyPoints(data, referenceDateIso)
    }
    val totalSec = points.sumOf { it.seconds }
    val totalCompleted = points.sumOf { it.completedCount }
    val activeDays = points.count { it.seconds > 0L || it.completedCount > 0 }
    val axisMaxHours = cleanAxisMaxHours((points.maxOfOrNull { it.seconds } ?: 0L).coerceAtLeast(3600L))
    val maxSec = axisMaxHours * 3600L
    val maxCompleted = cleanAxisMaxCompleted(points.maxOfOrNull { it.completedCount } ?: 0)

    val hourLabels = remember(axisMaxHours) {
        val step = axisMaxHours / 4
        listOf("${axisMaxHours}h", "${step * 3}h", "${step * 2}h", "${step}h", "0h")
    }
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
                        text = "📊 Hafte Ka Dual Graph (7 Days)",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        color = titleColor
                    )
                    Text(
                        text = "Ending $referenceDateIso • Active: $activeDays/7 days",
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

            // Per-day dual value header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 28.dp, end = 24.dp)
            ) {
                points.forEach { pt ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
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
                    .height(124.dp)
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
                ) {
                    val count = points.size.coerceAtLeast(2)
                    val padTop = 8.dp.toPx()
                    val padBottom = 8.dp.toPx()
                    val padX = 12.dp.toPx()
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

                    // Series 1: Study Time Bars + Line (Amber)
                    val barWidth = 10.dp.toPx()
                    val timeCoords = points.mapIndexed { idx, pt ->
                        val x = padX + idx * stepX
                        val ratio = (pt.seconds.toFloat() / maxSec.toFloat()).coerceIn(0f, 1f)
                        val y = padTop + usableH * (1f - ratio)
                        if (pt.seconds > 0L) {
                            val barH = (usableH * ratio).coerceAtLeast(4.dp.toPx())
                            drawRoundRect(
                                color = timeColor.copy(alpha = 0.24f),
                                topLeft = Offset(x - barWidth / 2f, padTop + usableH - barH),
                                size = Size(barWidth, barH),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                            )
                        }
                        Offset(x, y)
                    }

                    // Series 2: Completed Units Smooth Line (Emerald)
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
                            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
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
                                colors = listOf(completeColor.copy(alpha = 0.20f), completeColor.copy(alpha = 0.02f)),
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
                            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    timeCoords.forEachIndexed { idx, p ->
                        val isRef = points[idx].dateIso == referenceDateIso
                        drawCircle(color = cardBg, radius = if (isRef) 5.dp.toPx() else 4.dp.toPx(), center = p)
                        drawCircle(color = timeColor, radius = if (isRef) 3.5.dp.toPx() else 2.8.dp.toPx(), center = p)
                    }
                    compCoords.forEachIndexed { idx, p ->
                        val isRef = points[idx].dateIso == referenceDateIso
                        drawCircle(color = cardBg, radius = if (isRef) 5.dp.toPx() else 4.dp.toPx(), center = p)
                        drawCircle(color = completeColor, radius = if (isRef) 3.5.dp.toPx() else 2.8.dp.toPx(), center = p)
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
                    val isSelected = pt.dateIso == referenceDateIso
                    Text(
                        text = pt.label,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = if (isSelected) titleColor else mutedColor,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/**
 * Dual-Series Monthly Graph merging Study Time (Left Y-axis Hours) and Completed Items (Right Y-axis Count)
 * across every day of the selected month.
 */
@Composable
fun MonthlyStudyGraphCard(
    data: PlannerAppData,
    year: Int,
    monthZeroBased: Int,
    monthTitle: String,
    highlightedDateIso: String
) {
    val isDark = LocalIsDarkTheme.current
    val timeColor = if (isDark) TIME_GRAPH_COLOR_DARK else TIME_GRAPH_COLOR_LIGHT
    val completeColor = if (isDark) COMPLETE_GRAPH_COLOR_DARK else COMPLETE_GRAPH_COLOR_LIGHT
    val cardBg = MaterialTheme.colorScheme.surface
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val titleColor = MaterialTheme.colorScheme.onPrimaryContainer
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant

    val points: List<StudyChartPoint> = remember(data.dailyStudySec, data.dailyHistory, data.dailyTestRecords, year, monthZeroBased) {
        StudyAnalytics.monthlyPoints(data, year, monthZeroBased)
    }
    val totalSec = points.sumOf { it.seconds }
    val totalCompleted = points.sumOf { it.completedCount }
    val activeDays = points.count { it.seconds > 0L || it.completedCount > 0 }
    val avgSecPerActiveDay = if (activeDays > 0) totalSec / activeDays else 0L
    val axisMaxHours = cleanAxisMaxHours((points.maxOfOrNull { it.seconds } ?: 0L).coerceAtLeast(3600L))
    val maxSec = axisMaxHours * 3600L
    val maxCompleted = cleanAxisMaxCompleted(points.maxOfOrNull { it.completedCount } ?: 0)

    val hourLabels = remember(axisMaxHours) {
        val step = axisMaxHours / 4
        listOf("${axisMaxHours}h", "${step * 3}h", "${step * 2}h", "${step}h", "0h")
    }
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
                        text = "📈 Mahine Ka Dual Graph ($monthTitle $year)",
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
                    .height(124.dp)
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
                ) {
                    val count = points.size.coerceAtLeast(2)
                    val padTop = 8.dp.toPx()
                    val padBottom = 8.dp.toPx()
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

                    val barW = (stepX * 0.45f).coerceIn(2.5.dp.toPx(), 6.dp.toPx())
                    val timeCoords = points.mapIndexed { idx, pt ->
                        val x = padX + idx * stepX
                        val ratio = (pt.seconds.toFloat() / maxSec.toFloat()).coerceIn(0f, 1f)
                        if (pt.seconds > 0L) {
                            val barH = (usableH * ratio).coerceAtLeast(3.dp.toPx())
                            drawRoundRect(
                                color = timeColor.copy(alpha = 0.24f),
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
                            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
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
                                colors = listOf(completeColor.copy(alpha = 0.20f), completeColor.copy(alpha = 0.02f)),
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
                        if (pt.seconds > 0L || pt.dateIso == highlightedDateIso) {
                            val p = timeCoords[idx]
                            drawCircle(color = cardBg, radius = 3.5.dp.toPx(), center = p)
                            drawCircle(color = timeColor, radius = 2.4.dp.toPx(), center = p)
                        }
                        if (pt.completedCount > 0 || pt.dateIso == highlightedDateIso) {
                            val p = compCoords[idx]
                            drawCircle(color = cardBg, radius = 3.5.dp.toPx(), center = p)
                            drawCircle(color = completeColor, radius = 2.4.dp.toPx(), center = p)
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
