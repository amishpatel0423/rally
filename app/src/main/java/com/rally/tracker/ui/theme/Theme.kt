package com.rally.tracker.ui.theme

import android.provider.Settings
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private fun rallyColorScheme(p: RallyPalette): ColorScheme {
    val base = if (p.isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = RallyColors.Sky,
        onPrimary = Color.White,
        primaryContainer = RallyColors.Sky.copy(alpha = p.tintAlpha),
        onPrimaryContainer = p.skyInk,
        secondary = RallyColors.Grape,
        onSecondary = Color.White,
        secondaryContainer = p.surfaceHigh,
        onSecondaryContainer = p.textPrimary,
        tertiary = RallyColors.Mint,
        onTertiary = RallyColors.OnBright,
        background = p.background,
        onBackground = p.textPrimary,
        surface = p.surface,
        onSurface = p.textPrimary,
        surfaceVariant = p.background,
        onSurfaceVariant = p.textSecondaryAccessible,
        surfaceTint = Color.Transparent,
        surfaceBright = p.surface,
        surfaceDim = p.background,
        surfaceContainerLowest = p.surface,
        surfaceContainerLow = p.surface,
        surfaceContainer = p.surface,
        surfaceContainerHigh = p.surface,
        surfaceContainerHighest = p.surfaceHigh,
        outline = p.textSecondary,
        outlineVariant = p.divider,
        error = p.coralInk,
        onError = if (p.isDark) RallyColors.OnBright else Color.White,
        inverseSurface = p.textPrimary,
        inverseOnSurface = p.surface,
        inversePrimary = RallyColors.Sky,
        scrim = Color.Black,
    )
}

/** True when the user turned animations off ("Remove animations" / animator scale 0). */
val LocalReduceMotion = staticCompositionLocalOf { false }

@Composable
fun RallyTheme(darkTheme: Boolean = false, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val reduceMotion = remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val palette = if (darkTheme) RallyPalette.Dark else RallyPalette.Light
    // RallyColors reads this global, so set it before anything below draws.
    if (RallyColors.palette != palette) RallyColors.palette = palette
    val scheme = remember(palette) { rallyColorScheme(palette) }
    val typography = remember(palette) { rallyMaterialTypography() }
    CompositionLocalProvider(LocalReduceMotion provides reduceMotion) {
        MaterialTheme(
            colorScheme = scheme,
            typography = typography,
            shapes = RallyMaterialShapes,
            content = content,
        )
    }
}
