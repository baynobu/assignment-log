package io.github.baynobu.assignmentlog.ui.theme

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import io.github.baynobu.assignmentlog.data.prefs.ThemeMode

@Immutable
data class GradientPalette(
    val start: Color,
    val end: Color,
    val onGradient: Color,
    val pillBg: Color,
)

@Immutable
data class ExtendedColors(
    val isDark: Boolean,
    val heroGradient: GradientPalette,
    val bentoMint: GradientPalette,
    val bentoAmber: GradientPalette,
    val bentoCoral: GradientPalette,
    val bentoSky: GradientPalette,
    val cardBorder: Color,
)

private val LightExtendedColors = ExtendedColors(
    isDark = false,
    heroGradient = GradientPalette(
        start = Color(0xFF6C5CE7),
        end = Color(0xFF4E3FD8),
        onGradient = Color(0xFFFFFFFF),
        pillBg = Color(0x33FFFFFF),
    ),
    bentoMint = GradientPalette(
        start = Color(0xFF2ED3A7),
        end = Color(0xFF0EA57A),
        onGradient = Color(0xFFFFFFFF),
        pillBg = Color(0x2EFFFFFF),
    ),
    bentoAmber = GradientPalette(
        start = Color(0xFFFFAE42),
        end = Color(0xFFF2741F),
        onGradient = Color(0xFFFFFFFF),
        pillBg = Color(0x2EFFFFFF),
    ),
    bentoCoral = GradientPalette(
        start = Color(0xFFFF6699),
        end = Color(0xFFE93B68),
        onGradient = Color(0xFFFFFFFF),
        pillBg = Color(0x2EFFFFFF),
    ),
    bentoSky = GradientPalette(
        start = Color(0xFF49C6F5),
        end = Color(0xFF0E96D8),
        onGradient = Color(0xFFFFFFFF),
        pillBg = Color(0x2EFFFFFF),
    ),
    cardBorder = Color(0xFFE4E8F5),
)

private val DarkExtendedColors = ExtendedColors(
    isDark = true,
    heroGradient = GradientPalette(
        start = Color(0xFF5747CC),
        end = Color(0xFF392B9E),
        onGradient = Color(0xFFF5F3FF),
        pillBg = Color(0x33FFFFFF),
    ),
    bentoMint = GradientPalette(
        start = Color(0xFF176B56),
        end = Color(0xFF0E4B3C),
        onGradient = Color(0xFFD1FAE5),
        pillBg = Color(0x26FFFFFF),
    ),
    bentoAmber = GradientPalette(
        start = Color(0xFF8A4915),
        end = Color(0xFF63310B),
        onGradient = Color(0xFFFFEDD5),
        pillBg = Color(0x26FFFFFF),
    ),
    bentoCoral = GradientPalette(
        start = Color(0xFF852242),
        end = Color(0xFF5E162D),
        onGradient = Color(0xFFFFE4E6),
        pillBg = Color(0x26FFFFFF),
    ),
    bentoSky = GradientPalette(
        start = Color(0xFF155C7D),
        end = Color(0xFF0D4059),
        onGradient = Color(0xFFE0F2FE),
        pillBg = Color(0x26FFFFFF),
    ),
    cardBorder = Color(0xFF252E42),
)

val LocalExtendedColors = staticCompositionLocalOf { LightExtendedColors }

@Composable
fun extendedColors(): ExtendedColors = LocalExtendedColors.current

@Composable
fun resolveIsDarkTheme(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF9186FF),
    onPrimary = Color(0xFF170F58),
    primaryContainer = Color(0xFF2B2466),
    onPrimaryContainer = Color(0xFFE8E4FF),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF062C43),
    secondaryContainer = Color(0xFF113852),
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF422006),
    tertiaryContainer = Color(0xFF5A320C),
    onTertiaryContainer = Color(0xFFFEF3C7),
    background = Color(0xFF0D1017),
    onBackground = Color(0xFFE8ECF8),
    surface = Color(0xFF161B26),
    onSurface = Color(0xFFE8ECF8),
    surfaceVariant = Color(0xFF1F2636),
    onSurfaceVariant = Color(0xFF9BA5BE),
    outline = Color(0xFF2E384E),
    error = Color(0xFFFB7185),
    onError = Color(0xFF4C0519),
    errorContainer = Color(0xFF691529),
    onErrorContainer = Color(0xFFFFE4E6),
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF5B4DF0),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFEAE7FF),
    onPrimaryContainer = Color(0xFF1F1668),
    secondary = Color(0xFF0EA5E9),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF08334A),
    tertiary = Color(0xFFF59E0B),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF451A03),
    background = Color(0xFFF6F7FC),
    onBackground = Color(0xFF121629),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF121629),
    surfaceVariant = Color(0xFFECEFFC),
    onSurfaceVariant = Color(0xFF525B76),
    outline = Color(0xFFD5DCF0),
    error = Color(0xFFE11D48),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFE4E6),
    onErrorContainer = Color(0xFF881337),
)

val PresetCourseColors: List<String> = listOf(
    "#5B4DF0",
    "#0EA5E9",
    "#10B981",
    "#F59E0B",
    "#F43F5E",
    "#8B5CF6",
    "#EC4899",
    "#0F766E",
)

fun parseCourseColor(colorHex: String, fallback: Color = Color(0xFF5B4DF0)): Color {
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
    val extended = if (darkTheme) DarkExtendedColors else LightExtendedColors
    val context = LocalContext.current

    SideEffect {
        val activity = context as? ComponentActivity ?: return@SideEffect
        val barStyle = if (darkTheme) {
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            )
        }
        activity.enableEdgeToEdge(
            statusBarStyle = barStyle,
            navigationBarStyle = barStyle,
        )
    }

    CompositionLocalProvider(LocalExtendedColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content,
        )
    }
}
