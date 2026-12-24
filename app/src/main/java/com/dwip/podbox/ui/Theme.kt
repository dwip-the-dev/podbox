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

/** PodBox palette: near-black canvas, lavender accent, soft charcoal cards. */
object Palette {
    val background = Color(0xFF08080D)
    val surface = Color(0xFF12121A)
    val card = Color(0xFF1A1A24)
    val cardHigh = Color(0xFF262631)
    val muted = Color(0xFF2B2B38)
    var primary by androidx.compose.runtime.mutableStateOf(Color(0xFFB9A6F5))
        private set
    var primaryDeep by androidx.compose.runtime.mutableStateOf(Color(0xFF7A5CF0))
        private set
    var primaryDim by androidx.compose.runtime.mutableStateOf(Color(0xFF5B4E8F))
        private set

    /** Swaps the lavender accent for one of the presets. State-backed, so the UI recolours live. */
    fun applyAccent(name: String) {
        when (name) {
            "mint" -> { primary = Color(0xFF8CE0C4); primaryDeep = Color(0xFF2E9C82); primaryDim = Color(0xFF2F6B5C) }
            "amber" -> { primary = Color(0xFFF2C46B); primaryDeep = Color(0xFFD08A24); primaryDim = Color(0xFF7A5A26) }
            "rose" -> { primary = Color(0xFFF29AC0); primaryDeep = Color(0xFFC0437A); primaryDim = Color(0xFF74304F) }
            else -> { primary = Color(0xFFB9A6F5); primaryDeep = Color(0xFF7A5CF0); primaryDim = Color(0xFF5B4E8F) }
        }
    }
    val onPrimary = Color(0xFF15101F)
    val text = Color(0xFFF6F6FA)
    val textDim = Color(0xFF9B9BA7)
    val textFaint = Color(0xFF6B6B78)
    val danger = Color(0xFFE05B7A)
    val mint = Color(0xFF8CE0C4)
    val amber = Color(0xFFF2C46B)
}

private val PodBoxColors = darkColorScheme(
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
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.6).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 27.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 23.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.8.sp,
    ),
)

@Composable
fun PodBoxTheme(content: @Composable () -> Unit) {
    // The design is dark-only; the device setting is read so the code stays explicit.
    @Suppress("UNUSED_VARIABLE") val dark = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = PodBoxColors,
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
