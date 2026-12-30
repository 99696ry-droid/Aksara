package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PlannerFormatting
import java.util.Calendar

@Composable
fun BlackScreenTimerOverlay(
    timerSeconds: Long,
    todayTotalSeconds: Long,
    targetHours: Double,
    isRunning: Boolean,
    subjectName: String?,
    liveClockMillis: Long,
    onTogglePauseResume: () -> Unit,
    onExit: () -> Unit
) {
    BackHandler(onBack = onExit)

    val glowColor = if (isRunning) Color(0xFF4ADE80) else Color(0xFFFBBF24)
    val glowAlphaAnim by rememberInfiniteTransition(label = "aod_glow").animateFloat(
        initialValue = 0.22f,
        targetValue = 0.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aod_alpha"
    )

    // Subtle anti-burn-in offset changing once per minute
    val minuteSlot = remember(liveClockMillis / 60_000L) {
        PlannerFormatting.istCalendar(liveClockMillis).get(Calendar.MINUTE)
    }
    val driftX = ((minuteSlot % 5) - 2) * 3
    val driftY = (((minuteSlot / 5) % 5) - 2) * 4

    val clockLabel = remember(liveClockMillis / 60_000L) {
        val cal = PlannerFormatting.istCalendar(liveClockMillis)
        val hh24 = cal.get(Calendar.HOUR_OF_DAY)
        val mm = cal.get(Calendar.MINUTE)
        val ampm = if (hh24 >= 12) "PM" else "AM"
        val hh12 = when {
            hh24 == 0 -> 12
            hh24 > 12 -> hh24 - 12
            else -> hh24
        }
        String.format("%02d:%02d %s", hh12, mm, ampm)
    }

    val targetSec = (targetHours * 3600.0).toLong().coerceAtLeast(1800L)
    val progress = (todayTotalSeconds.toFloat() / targetSec.toFloat()).coerceIn(0f, 1f)
    val pct = (progress * 100f).toInt()
    val targetLabel = if (targetHours % 1.0 == 0.0) "${targetHours.toInt()}" else "$targetHours"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .systemBarsPadding()
            .testTag("black_screen_glow_timer")
    ) {
        // Pulsing ambient OLED glow behind the timer digits
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f + driftX * 2f, size.height * 0.46f + driftY * 2f)
            val radius = size.minDimension * 0.56f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        glowColor.copy(alpha = glowAlphaAnim * 0.42f),
                        glowColor.copy(alpha = glowAlphaAnim * 0.10f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 28.dp)
                .offset { IntOffset(driftX, driftY) },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top subtle clock & status badge
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = clockLabel,
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF9CA3AF)
                )
                Surface(
                    shape = CircleShape,
                    color = glowColor.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, glowColor.copy(alpha = 0.38f))
                ) {
                    Text(
                        text = if (isRunning) "● FOCUS ACTIVE" else "⏸ PAUSED",
                        fontSize = 11.sp,
                        letterSpacing = 1.4.sp,
                        fontWeight = FontWeight.Bold,
                        color = glowColor,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                    )
                }
            }

            // Center Glowing Timer Digits
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = subjectName?.takeIf { it.isNotBlank() } ?: "Free Study Session",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFE5E7EB).copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = PlannerFormatting.formatHMS(timerSeconds),
                    style = TextStyle(
                        color = glowColor,
                        fontSize = 62.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.sp,
                        shadow = Shadow(
                            color = glowColor.copy(alpha = 0.85f),
                            offset = Offset.Zero,
                            blurRadius = 38f
                        )
                    ),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.testTag("black_timer_digits")
                )

                Spacer(Modifier.height(6.dp))

                // Dim glowing progress toward daily target
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.widthIn(max = 280.dp).fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1F2937))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(glowColor)
                        )
                    }
                    Text(
                        text = "Today: ${PlannerFormatting.formatHMS(todayTotalSeconds)} / ${targetLabel}h ($pct%)",
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = Color(0xFF9CA3AF)
                    )
                }
            }

            // Bottom Minimal OLED Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onTogglePauseResume,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, glowColor.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = glowColor.copy(alpha = 0.12f),
                        contentColor = glowColor
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .testTag("black_timer_toggle_btn")
                ) {
                    Text(
                        text = if (isRunning) "⏸ Pause" else "▶ Resume",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = onExit,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFF374151)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color(0xFF111827),
                        contentColor = Color(0xFFD1D5DB)
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .testTag("black_timer_exit_btn")
                ) {
                    Text(
                        text = "Exit Glow",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
