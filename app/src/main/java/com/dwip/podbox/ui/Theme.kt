package com.dwip.podbox.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** BitChord palette: true black canvas, #1C1C1E frosted surfaces, white chrome. */
object Palette {
    val background = Color(0xFF000000)
    val backgroundTop = Color(0xFF0D0D0F)
    val surface = Color(0xFF0D0D0F)
    val card = Color(0xFF1C1C1E)
    val cardHigh = Color(0xFF2C2C2E)
    val muted = Color(0xFF3A3A3C)
    val glassTop = Color(0xCC1C1C1E)
    val glassBottom = Color(0xE60D0D0F)
    val glassBorder = Color(0x6BFFFFFF)
    val separator = Color(0x33FFFFFF)
    var primary by androidx.compose.runtime.mutableStateOf(Color(0xFFFAFAFA))
        private set
    var primaryDeep by androidx.compose.runtime.mutableStateOf(Color(0xFFD1D1D6))
        private set
    var primaryDim by androidx.compose.runtime.mutableStateOf(Color(0xFF3A3A3C))
        private set

    /** Swaps the accent for one of the presets. Default is BitChord's monochrome white. */
    fun applyAccent(name: String) {
        when (name) {
            "mint" -> { primary = Color(0xFF8CE0C4); primaryDeep = Color(0xFF2E9C82); primaryDim = Color(0xFF2F6B5C) }
            "amber" -> { primary = Color(0xFFF2C46B); primaryDeep = Color(0xFFD08A24); primaryDim = Color(0xFF7A5A26) }
            "rose" -> { primary = Color(0xFFF29AC0); primaryDeep = Color(0xFFC0437A); primaryDim = Color(0xFF74304F) }
            else -> { primary = Color(0xFFFAFAFA); primaryDeep = Color(0xFFD1D1D6); primaryDim = Color(0xFF3A3A3C) }
        }
    }
    val onPrimary = Color(0xFF000000)
    val text = Color(0xFFFFFFFF)
    val textDim = Color(0xFF8E8E93)
    val textFaint = Color(0xFF6E6E73)
    val danger = Color(0xFFFF453A)
    val mint = Color(0xFF8CE0C4)
    val amber = Color(0xFFF2C46B)
}

private fun podBoxColors() = darkColorScheme(
    primary = Palette.primary,
    onPrimary = Palette.onPrimary,
    primaryContainer = Palette.primaryDim,
    onPrimaryContainer = Palette.text,
    secondary = Palette.mint,
    onSecondary = Palette.onPrimary,
    background = Palette.background,
    onBackground = Palette.text,
    surface = Palette.surface,
    onSurface = Palette.text,
    surfaceVariant = Palette.card,
    onSurfaceVariant = Palette.textDim,
    outline = Palette.muted,
    error = Palette.danger,
    onError = Color.White,
)

private val PodBoxType = Typography(
    displayLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 34.sp, letterSpacing = (-0.5).sp),
    displaySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 26.sp, letterSpacing = (-0.25).sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 25.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 21.sp, letterSpacing = 0.05.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.2.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.3.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp, letterSpacing = 0.3.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 19.sp, letterSpacing = 0.25.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.25.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 15.sp, letterSpacing = 0.3.sp),
)

@Composable
fun PodBoxTheme(content: @Composable () -> Unit) {
    // The design is dark-only; the device setting is read so the code stays explicit.
    @Suppress("UNUSED_VARIABLE") val dark = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = podBoxColors(),
        typography = PodBoxType,
        content = content,
    )
}

object Dimens {
    val screenPad = 20.dp
    val cardRadius = 20.dp
    val tileRadius = 14.dp
    val miniPlayerHeight = 64.dp
}
