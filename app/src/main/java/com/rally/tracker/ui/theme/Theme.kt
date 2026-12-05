package com.rally.tracker.ui.theme

import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val RallyColorScheme = lightColorScheme(
    primary = RallyColors.Sky,
    onPrimary = Color.White,
    primaryContainer = RallyColors.Sky.copy(alpha = RallyColors.TINT_ALPHA),
    onPrimaryContainer = RallyColors.SkyInk,
    secondary = RallyColors.Grape,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE9E9EE),
    onSecondaryContainer = RallyColors.TextPrimary,
    tertiary = RallyColors.Mint,
    onTertiary = RallyColors.TextPrimary,
    background = RallyColors.Background,
    onBackground = RallyColors.TextPrimary,
    surface = RallyColors.Surface,
    onSurface = RallyColors.TextPrimary,
    surfaceVariant = RallyColors.Background,
    onSurfaceVariant = RallyColors.TextSecondaryAccessible,
    surfaceTint = Color.Transparent,
    surfaceBright = RallyColors.Surface,
    surfaceDim = RallyColors.Background,
    surfaceContainerLowest = RallyColors.Surface,
    surfaceContainerLow = RallyColors.Surface,
    surfaceContainer = RallyColors.Surface,
    surfaceContainerHigh = RallyColors.Surface,
    surfaceContainerHighest = Color(0xFFE9E9EE),
    outline = RallyColors.TextSecondary,
    outlineVariant = RallyColors.Divider,
    error = RallyColors.CoralInk,
    onError = Color.White,
    inverseSurface = RallyColors.TextPrimary,
    inverseOnSurface = Color.White,
    inversePrimary = RallyColors.Sky,
    scrim = Color.Black,
)

/** True when the user turned animations off ("Remove animations" / animator scale 0). */
val LocalReduceMotion = staticCompositionLocalOf { false }

@Composable
fun RallyTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val reduceMotion = remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    CompositionLocalProvider(LocalReduceMotion provides reduceMotion) {
        MaterialTheme(
            colorScheme = RallyColorScheme,
            typography = RallyMaterialTypography,
            shapes = RallyMaterialShapes,
            content = content,
        )
    }
}
