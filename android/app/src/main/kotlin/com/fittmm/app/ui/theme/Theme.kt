package com.fittmm.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import android.graphics.Typeface
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** The same palette as res/values/colors.xml and the website, as Compose colours. */
class FittmmColors(
    val background: Color,
    val surface: Color,
    val surfaceSelected: Color,
    val text: Color,
    val textSecondary: Color,
    val good: Color,
    val bar: Color,
    val rule: Color,
    val primaryDark: Color,
)

private val LightColors = FittmmColors(
    background = Color(0xFFE8EBED),
    surface = Color(0xFFF8F9FA),
    surfaceSelected = Color(0xFFDCE4F7),
    text = Color(0xFF18212B),
    textSecondary = Color(0xFF4A5562),
    good = Color(0xFF1F7A46),
    bar = Color(0xFFA9B2BA),
    rule = Color(0xFFC9D0D6),
    primaryDark = Color(0xFF18212B),
)

private val DarkColors = FittmmColors(
    background = Color(0xFF161C22),
    surface = Color(0xFF212A33),
    surfaceSelected = Color(0xFF2A3A5C),
    text = Color(0xFFE9EDF1),
    textSecondary = Color(0xFFB4BEC8),
    good = Color(0xFF5CCB8A),
    bar = Color(0xFF6E7782),
    rule = Color(0xFF34404B),
    primaryDark = Color(0xFF0E1620),
)

val LocalFittmmColors = staticCompositionLocalOf { LightColors }

/** Extra colours that Material's scheme has no slot for. */
val MaterialTheme.fittmm: FittmmColors
    @Composable get() = LocalFittmmColors.current

private val Condensed = FontFamily(Typeface.create("sans-serif-condensed", Typeface.BOLD))

/** Condensed bold headings stand in for the website's Big Shoulders Display. */
private val FittmmTypography = Typography(
    displayMedium = TextStyle(fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = 36.sp),
    headlineMedium = TextStyle(fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = 24.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodySmall = TextStyle(fontSize = 13.sp),
)

@Composable
fun FittmmTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val palette = if (dark) DarkColors else LightColors
    val scheme = if (dark) {
        darkColorScheme(
            primary = Color(0xFF6F95FF), onPrimary = Color(0xFF0E1620),
            secondary = Color(0xFFF2B705), background = palette.background,
            secondaryContainer = palette.surfaceSelected, onSecondaryContainer = palette.text,
            surface = palette.surface, onSurface = palette.text, onBackground = palette.text,
            onSurfaceVariant = palette.textSecondary, outline = palette.textSecondary,
            error = Color(0xFFFF8A80),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF1F4FBF), onPrimary = Color(0xFFFFFFFF),
            secondary = Color(0xFFF2B705), background = palette.background,
            secondaryContainer = palette.surfaceSelected, onSecondaryContainer = palette.text,
            surface = palette.surface, onSurface = palette.text, onBackground = palette.text,
            onSurfaceVariant = palette.textSecondary, outline = palette.textSecondary,
            error = Color(0xFFB3261E),
        )
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalFittmmColors provides palette) {
        MaterialTheme(colorScheme = scheme, typography = FittmmTypography) {
            // Text outside a Surface would otherwise default to black, unreadable on the dark page
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides scheme.onBackground,
                content = content,
            )
        }
    }
}
