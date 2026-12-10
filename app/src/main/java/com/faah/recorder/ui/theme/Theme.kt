package com.faah.recorder.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.faah.recorder.R

/** The prototype's palette. Use these names instead of raw hex values in screens. */
object Faah {
    val Ink = Color(0xFF0B0B0C)
    val Surface = Color(0xFF151517)
    val SurfaceHigh = Color(0xFF1C1C1F)
    val Line = Color(0xFF232326)
    val Chip = Color(0xFF26262A)
    val ChipActive = Color(0xFF2C2C30)
    val Text = Color(0xFFF5F5F6)
    val Muted = Color(0xFFA1A1A8)
    val Faint = Color(0xFF6E6E76)
    val Record = Color(0xFFFF3B30)
    val Danger = Color(0xFFD92D20)
    val DangerText = Color(0xFFFF6B61)
    val Paused = Color(0xFFFFD60A)
    val Glass = Color(0x24FFFFFF)
    val Scrim = Color(0xCC000000)
}

@OptIn(ExperimentalTextApi::class)
val Inter = FontFamily(
    Font(R.font.inter, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.inter, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.inter, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.inter, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

private val Colors = darkColorScheme(
    primary = Faah.Text,
    onPrimary = Faah.Ink,
    secondary = Faah.Muted,
    background = Faah.Ink,
    onBackground = Faah.Text,
    surface = Faah.Surface,
    onSurface = Faah.Text,
    surfaceVariant = Faah.SurfaceHigh,
    onSurfaceVariant = Faah.Muted,
    surfaceContainer = Faah.Surface,
    surfaceContainerHigh = Faah.SurfaceHigh,
    surfaceContainerLow = Faah.Ink,
    outline = Faah.Line,
    outlineVariant = Faah.Line,
    error = Faah.DangerText,
)

// M3's default tracking (0.1 to 0.5 sp) is wider than the prototype's text.
private fun TextStyle.inter() = copy(fontFamily = Inter, letterSpacing = 0.sp)

private val Type = Typography().run {
    copy(
        displayLarge = displayLarge.inter(), displayMedium = displayMedium.inter(), displaySmall = displaySmall.inter(),
        headlineLarge = headlineLarge.inter(), headlineMedium = headlineMedium.inter(), headlineSmall = headlineSmall.inter(),
        titleLarge = titleLarge.inter(), titleMedium = titleMedium.inter(), titleSmall = titleSmall.inter(),
        bodyLarge = bodyLarge.inter(), bodyMedium = bodyMedium.inter(), bodySmall = bodySmall.inter(),
        labelLarge = labelLarge.inter(), labelMedium = labelMedium.inter(), labelSmall = labelSmall.inter(),
    )
}

@Composable
fun FaahTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = Type, content = content)
}
