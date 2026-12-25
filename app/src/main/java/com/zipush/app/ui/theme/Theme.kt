package com.zipush.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.zipush.app.data.prefs.Appearance
import com.zipush.app.data.prefs.ThemeMode

object StatusColors {
    val ok: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurface
    val bad: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurface
    val warn: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurface
    val info: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurface
    val neutral: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant
}

class CodeColors(
    val keyword: Color, val type: Color, val string: Color, val number: Color, val comment: Color,
    val heading: Color, val bold: Color, val code: Color, val key: Color, val punct: Color, val link: Color, val meta: Color,
    val lineHighlight: Color, val match: Color, val matchCurrent: Color
)

val DarkCode = CodeColors(
    keyword = Color(0xFFC792EA), type = Color(0xFF7FD8E8), string = Color(0xFFA8DB8F), number = Color(0xFFF2C46D),
    comment = Color(0xFF8B93A1), heading = Color(0xFF8AB4F8), bold = Color(0xFF7FDBCA), code = Color(0xFF9CDCFE),
    key = Color(0xFF82AAFF), punct = Color(0xFF9AA0A6), link = Color(0xFF5CC8FF), meta = Color(0xFFF78C6C),
    lineHighlight = Color(0x33FFFFFF), match = Color(0x55F2C46D), matchCurrent = Color(0xAAF2C46D)
)

val LightCode = CodeColors(
    keyword = Color(0xFF7B3FC4), type = Color(0xFF0A6C7A), string = Color(0xFF26702A), number = Color(0xFF8F5300),
    comment = Color(0xFF5B6270), heading = Color(0xFF1A56C4), bold = Color(0xFF00796B), code = Color(0xFF0B5E8C),
    key = Color(0xFF1A56C4), punct = Color(0xFF5F6368), link = Color(0xFF0B6BCB), meta = Color(0xFFC2410C),
    lineHighlight = Color(0x1F000000), match = Color(0x55FFC107), matchCurrent = Color(0xAAFF9800)
)

val LocalCodeColors = androidx.compose.runtime.staticCompositionLocalOf { DarkCode }

private fun darkScheme(): ColorScheme = darkColorScheme(
    primary = Color.White, onPrimary = Color.Black,
    primaryContainer = Color(0xFF262626), onPrimaryContainer = Color.White,
    secondary = Color(0xFFD9D9D9), onSecondary = Color.Black,
    secondaryContainer = Color(0xFF262626), onSecondaryContainer = Color.White,
    background = Color.Black, onBackground = Color.White,
    surface = Color.Black, onSurface = Color.White,
    surfaceVariant = Color(0xFF1F1F1F), onSurfaceVariant = Color(0xFFBDBDBD),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0A0A),
    surfaceContainer = Color(0xFF141414),
    surfaceContainerHigh = Color(0xFF1C1C1C),
    surfaceContainerHighest = Color(0xFF262626),
    outline = Color(0xFF8A8A8A), outlineVariant = Color(0xFF333333),
    error = Color.White, onError = Color.Black
)

private fun lightScheme(): ColorScheme = lightColorScheme(
    primary = Color.Black, onPrimary = Color.White,
    primaryContainer = Color(0xFFE6E6E6), onPrimaryContainer = Color.Black,
    secondary = Color(0xFF262626), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6E6E6), onSecondaryContainer = Color.Black,
    background = Color.White, onBackground = Color.Black,
    surface = Color.White, onSurface = Color.Black,
    surfaceVariant = Color(0xFFF0F0F0), onSurfaceVariant = Color(0xFF454545),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAFAFA),
    surfaceContainer = Color(0xFFF5F5F5),
    surfaceContainerHigh = Color(0xFFEDEDED),
    surfaceContainerHighest = Color(0xFFE3E3E3),
    outline = Color(0xFF707070), outlineVariant = Color(0xFFD0D0D0),
    error = Color.Black, onError = Color.White
)

private val ZipushTypography = Typography(
    displaySmall = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp, fontFamily = FontFamily.Monospace),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp),
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium)
)

private val ZipushShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp)
)

@Composable
fun ZipushTheme(appearance: Appearance, applySystemBars: Boolean = true, content: @Composable () -> Unit) {
    val dark = when (appearance.mode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val scheme = if (dark) darkScheme() else lightScheme()

    if (applySystemBars) {
        val view = LocalView.current
        if (!view.isInEditMode) {
            SideEffect {
                val window = (view.context as? Activity)?.window
                if (window != null) {
                    WindowCompat.getInsetsController(window, view).apply {
                        isAppearanceLightStatusBars = !dark
                        isAppearanceLightNavigationBars = !dark
                    }
                }
            }
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalCodeColors provides if (dark) DarkCode else LightCode) {
        MaterialTheme(colorScheme = scheme, typography = ZipushTypography, shapes = ZipushShapes, content = content)
    }
}
