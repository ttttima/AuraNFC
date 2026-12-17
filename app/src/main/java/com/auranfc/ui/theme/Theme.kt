package com.auranfc.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object Aura {
    val Black = Color(0xFF000000)
    val Cyan = Color(0xFF00E5FF)
    val Blue = Color(0xFF2F7BFF)
    val Ice = Color(0xFFB8F6FF)
    val Surface = Color(0xFF0B0B0D)
    val SurfaceHigh = Color(0xFF141417)
    val Hairline = Color(0xFF232328)
    val TextPrimary = Color(0xFFF4F4F6)
    val TextSecondary = Color(0xFF8A8A93)
    val TextTertiary = Color(0xFF55555C)
    val Danger = Color(0xFFFF5A5F)
}

private val scheme = darkColorScheme(
    primary = Aura.Cyan,
    onPrimary = Aura.Black,
    secondary = Aura.Blue,
    background = Aura.Black,
    onBackground = Aura.TextPrimary,
    surface = Aura.Black,
    onSurface = Aura.TextPrimary,
    surfaceVariant = Aura.Surface,
    onSurfaceVariant = Aura.TextSecondary,
    outline = Aura.Hairline,
    error = Aura.Danger,
)

private val typography = Typography(
    displaySmall = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Light, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Normal, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.4.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp),
)

@Composable
fun AuraTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
