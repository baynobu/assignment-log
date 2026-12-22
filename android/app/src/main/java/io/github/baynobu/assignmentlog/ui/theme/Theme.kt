package io.github.baynobu.assignmentlog.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF4FD1C5),
    onPrimary = Color(0xFF003734),
    primaryContainer = Color(0xFF0B4F4A),
    onPrimaryContainer = Color(0xFFB2F5EA),
    secondary = Color(0xFF93C5FD),
    onSecondary = Color(0xFF0B2E59),
    secondaryContainer = Color(0xFF1E3A5F),
    onSecondaryContainer = Color(0xFFDBEAFE),
    tertiary = Color(0xFFF6AD55),
    onTertiary = Color(0xFF432300),
    tertiaryContainer = Color(0xFF5F370E),
    onTertiaryContainer = Color(0xFFFEEBC8),
    background = Color(0xFF0F1419),
    onBackground = Color(0xFFE6ECF2),
    surface = Color(0xFF141B22),
    onSurface = Color(0xFFE6ECF2),
    surfaceVariant = Color(0xFF1E2832),
    onSurfaceVariant = Color(0xFFA8B7C7),
    outline = Color(0xFF394857),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2),
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0F6E6E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC8F3EE),
    onPrimaryContainer = Color(0xFF002020),
    secondary = Color(0xFF2B5B84),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD6E8FA),
    onSecondaryContainer = Color(0xFF0B2540),
    tertiary = Color(0xFFB45309),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF3B1A00),
    background = Color(0xFFF7F9FB),
    onBackground = Color(0xFF111827),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFEDF2F7),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
)

val PresetCourseColors: List<String> = listOf(
    "#0F766E",
    "#2563EB",
    "#7C3AED",
    "#D97706",
    "#DC2626",
    "#059669",
    "#DB2777",
    "#475569",
)

fun parseCourseColor(colorHex: String, fallback: Color = Color(0xFF0F766E)): Color {
    val clean = colorHex.trim().removePrefix("#")
    return runCatching {
        when (clean.length) {
            6 -> Color(("FF$clean").toLong(16))
            8 -> Color(clean.toLong(16))
            else -> fallback
        }
    }.getOrDefault(fallback)
}

@Composable
fun AssignmentLogTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}
