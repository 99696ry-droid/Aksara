package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val LocalIsDarkTheme = compositionLocalOf { false }

private val PlannerLightColorScheme = lightColorScheme(
    primary = WarmPrimary,
    onPrimary = Color.White,
    primaryContainer = WarmNavPill,
    onPrimaryContainer = WarmPrimaryDark,
    secondary = StatusSuccess,
    onSecondary = Color.White,
    secondaryContainer = StatusSuccessBg,
    onSecondaryContainer = StatusSuccessText,
    tertiary = StatusWarning,
    onTertiary = Color.White,
    tertiaryContainer = StatusWarningBg,
    onTertiaryContainer = StatusWarningText,
    background = WarmBg,
    onBackground = WarmText,
    surface = WarmCard,
    onSurface = WarmText,
    surfaceVariant = WarmNavBg,
    onSurfaceVariant = WarmMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = WarmBg,
    surfaceContainer = WarmNavBg,
    surfaceContainerHigh = Color.White,
    outline = WarmBorder,
    outlineVariant = WarmBorder,
    error = StatusDanger,
    onError = Color.White,
    errorContainer = StatusDangerBg,
    onErrorContainer = StatusDangerText
)

private val PlannerDarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = Color(0xFF0B2418),
    primaryContainer = DarkNavPill,
    onPrimaryContainer = DarkPrimaryDark,
    secondary = Color(0xFF4ADE80),
    onSecondary = Color(0xFF052E16),
    secondaryContainer = Color(0xFF143523),
    onSecondaryContainer = Color(0xFF86EFAC),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF2E1E04),
    tertiaryContainer = Color(0xFF3A2A0E),
    onTertiaryContainer = Color(0xFFFDE68A),
    background = DarkBg,
    onBackground = DarkText,
    surface = DarkCard,
    onSurface = DarkText,
    surfaceVariant = DarkNavBg,
    onSurfaceVariant = DarkMuted,
    surfaceContainerLowest = DarkCard,
    surfaceContainerLow = DarkBg,
    surfaceContainer = DarkNavBg,
    surfaceContainerHigh = Color(0xFF1F2B24),
    outline = DarkBorder,
    outlineVariant = DarkBorder,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF3D1717),
    onErrorContainer = Color(0xFFFECACA)
)

val TimeTrackerShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(11.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun TimeTrackerTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalIsDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = if (darkTheme) PlannerDarkColorScheme else PlannerLightColorScheme,
            typography = TimeTrackerTypography,
            shapes = TimeTrackerShapes,
            content = content
        )
    }
}
