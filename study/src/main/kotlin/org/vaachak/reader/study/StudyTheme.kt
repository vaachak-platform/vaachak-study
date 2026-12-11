package org.vaachak.reader.study

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import org.vaachak.study.core.DisplayMode

private const val SOFT_WHITE_ARGB = 0xFFFAFAF7L
private const val LIGHT_GRAY_ARGB = 0xFFECEEE8L
private const val DARK_SURFACE_ARGB = 0xFF1F221FL
private const val DARK_BACKGROUND_ARGB = 0xFF151715L
private const val DARK_GRAY_ARGB = 0xFF30352FL
private const val MID_GRAY_ARGB = 0xFF51564EL
private const val PALE_GRAY_ARGB = 0xFFBBC3B8L
private const val DARK_OUTLINE_ARGB = 0xFF727B70L

private val SoftWhite = Color(SOFT_WHITE_ARGB)
private val LightGray = Color(LIGHT_GRAY_ARGB)
private val DarkSurface = Color(DARK_SURFACE_ARGB)
private val DarkGray = Color(DARK_GRAY_ARGB)
private val MidGray = Color(MID_GRAY_ARGB)
private val PaleGray = Color(PALE_GRAY_ARGB)
private val DarkOutline = Color(DARK_OUTLINE_ARGB)

private val StudyTypography = Typography(
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold,
        fontSize = 20.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold,
        fontSize = 28.sp, lineHeight = 36.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium,
        fontSize = 12.sp, lineHeight = 16.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 24.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 20.sp),
)

private fun paperColors(eink: Boolean) = lightColorScheme(
    primary = Color.Black, onPrimary = Color.White,
    primaryContainer = if (eink) Color.White else LightGray, onPrimaryContainer = Color.Black,
    secondary = if (eink) Color.Black else MidGray, onSecondary = Color.White,
    secondaryContainer = if (eink) Color.White else LightGray, onSecondaryContainer = Color.Black,
    tertiary = Color.Black, onTertiary = Color.White,
    tertiaryContainer = Color.White, onTertiaryContainer = Color.Black,
    background = if (eink) Color.White else SoftWhite, onBackground = Color.Black,
    surface = Color.White, onSurface = Color.Black,
    surfaceVariant = if (eink) Color.White else LightGray,
    onSurfaceVariant = if (eink) Color.Black else MidGray,
    outline = if (eink) Color.Black else DarkOutline, outlineVariant = if (eink) Color.Black else PaleGray,
    error = Color.Black, onError = Color.White, errorContainer = Color.White, onErrorContainer = Color.Black,
    inverseSurface = DarkSurface, inverseOnSurface = Color.White, inversePrimary = Color.White,
    surfaceTint = Color.Black, scrim = Color.Black,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color.White, surfaceContainerHigh = Color.White, surfaceContainerHighest = Color.White,
    surfaceBright = Color.White, surfaceDim = if (eink) Color.White else LightGray,
)

private val LightColors = paperColors(false)
private val EInkColors = paperColors(true)

private val NightColors = darkColorScheme(
    primary = Color.White, onPrimary = Color.Black, primaryContainer = DarkGray, onPrimaryContainer = Color.White,
    secondary = PaleGray, onSecondary = Color.Black, secondaryContainer = DarkGray, onSecondaryContainer = Color.White,
    tertiary = Color.White, onTertiary = Color.Black, tertiaryContainer = DarkGray, onTertiaryContainer = Color.White,
    background = Color(DARK_BACKGROUND_ARGB), onBackground = Color.White,
    surface = DarkSurface, onSurface = Color.White,
    surfaceVariant = DarkGray, onSurfaceVariant = PaleGray, outline = DarkOutline, outlineVariant = DarkOutline,
    error = Color.White, onError = Color.Black, errorContainer = DarkGray, onErrorContainer = Color.White,
    inverseSurface = Color.White, inverseOnSurface = Color.Black, inversePrimary = Color.Black,
    surfaceTint = Color.White, scrim = Color.Black,
    surfaceContainerLowest = Color.Black, surfaceContainerLow = DarkSurface, surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkGray, surfaceContainerHighest = DarkGray, surfaceBright = DarkGray,
    surfaceDim = Color.Black,
)

@Composable
fun StudyTheme(mode: DisplayMode, content: @Composable () -> Unit) {
    val dark = mode == DisplayMode.DARK || (mode == DisplayMode.SYSTEM && isSystemInDarkTheme())
    val colors = when {
        dark -> NightColors
        mode == DisplayMode.E_INK -> EInkColors
        else -> LightColors
    }
    val view = LocalView.current
    val activity = LocalActivity.current
    SideEffect {
        activity?.window?.let { window ->
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    MaterialTheme(colorScheme = colors, typography = StudyTypography, content = content)
}
