package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class ProcreatePalette(
    val isLight: Boolean,
    val stageBg: Color,
    val barBg: Color,
    val surface: Color,
    val elevated: Color,
    val highest: Color,
    val hairline: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accentBlue: Color = ProcreateBlue
)

val DarkProcreatePalette = ProcreatePalette(
    isLight = false,
    stageBg = ProcreateStageDark,
    barBg = ProcreateBarDark,
    surface = ProcreateSurfaceDark,
    elevated = ProcreateElevatedDark,
    highest = ProcreateHighestDark,
    hairline = ProcreateHairlineDark,
    textPrimary = ProcreateTextPrimaryDark,
    textSecondary = ProcreateTextSecondaryDark,
    textMuted = ProcreateTextMutedDark
)

val LightProcreatePalette = ProcreatePalette(
    isLight = true,
    stageBg = ProcreateStageLight,
    barBg = ProcreateBarLight,
    surface = ProcreateSurfaceLight,
    elevated = ProcreateElevatedLight,
    highest = ProcreateHighestLight,
    hairline = ProcreateHairlineLight,
    textPrimary = ProcreateTextPrimaryLight,
    textSecondary = ProcreateTextSecondaryLight,
    textMuted = ProcreateTextMutedLight
)

val LocalProcreatePalette = staticCompositionLocalOf { DarkProcreatePalette }

private val DarkM3Scheme = darkColorScheme(
    primary = ProcreateBlue,
    onPrimary = Color.White,
    secondary = ProcreateKeyframeGold,
    onSecondary = Color.Black,
    tertiary = ProcreatePerformRed,
    onTertiary = Color.White,
    background = ProcreateStageDark,
    onBackground = ProcreateTextPrimaryDark,
    surface = ProcreateSurfaceDark,
    onSurface = ProcreateTextPrimaryDark,
    surfaceVariant = ProcreateElevatedDark,
    onSurfaceVariant = ProcreateTextSecondaryDark,
    outline = ProcreateHairlineDark
)

private val LightM3Scheme = lightColorScheme(
    primary = ProcreateBlue,
    onPrimary = Color.White,
    secondary = ProcreateKeyframeGold,
    onSecondary = Color.Black,
    tertiary = ProcreatePerformRed,
    onTertiary = Color.White,
    background = ProcreateStageLight,
    onBackground = ProcreateTextPrimaryLight,
    surface = ProcreateSurfaceLight,
    onSurface = ProcreateTextPrimaryLight,
    surfaceVariant = ProcreateElevatedLight,
    onSurfaceVariant = ProcreateTextSecondaryLight,
    outline = ProcreateHairlineLight
)

val ProcreateShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun DreamMotionTheme(
    lightInterface: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = if (lightInterface) LightProcreatePalette else DarkProcreatePalette
    CompositionLocalProvider(LocalProcreatePalette provides palette) {
        MaterialTheme(
            colorScheme = if (lightInterface) LightM3Scheme else DarkM3Scheme,
            typography = Typography,
            shapes = ProcreateShapes,
            content = content
        )
    }
}
