package com.rally.tracker.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** Design tokens from the spec (Section 5). Light theme only. */
object RallyColors {
    val Background = Color(0xFFF2F2F7)
    val Surface = Color(0xFFFFFFFF)
    val TextPrimary = Color(0xFF1C1C1E)

    /** Spec token. Only 3.3:1 on white, so use it for icons and hairline-weight decoration. */
    val TextSecondary = Color(0xFF8E8E93)

    /** Secondary text colour that meets 4.5:1 on both white and the grouped grey background. */
    val TextSecondaryAccessible = Color(0xFF6C6C70)
    val Divider = Color(0xFFE5E5EA)

    val Coral = Color(0xFFFF6B6B)
    val Mint = Color(0xFF30D158)
    val Sky = Color(0xFF0A84FF)
    val Sunshine = Color(0xFFFFB800)
    val Grape = Color(0xFFBF5AF2)
    val Success = Color(0xFF34C759)
    val Warning = Color(0xFFFF9F0A)

    // Darker "ink" shades for text drawn in an accent colour (>= 4.8:1 on white and on 14% tints).
    val CoralInk = Color(0xFFC62828)
    val MintInk = Color(0xFF1B7A33)
    val SkyInk = Color(0xFF0062CC)
    val SunshineInk = Color(0xFF8A5A00)
    val GrapeInk = Color(0xFF8A2BB8)
    val SuccessInk = Color(0xFF1B7A33)
    val WarningInk = Color(0xFFA35200)

    const val TINT_ALPHA = 0.14f
}

/**
 * A session's accent: the raw colour for fills and rings, an [ink] shade for text, the label colour
 * to put on a solid [color] fill, and a soft [tint] for backgrounds behind accent elements.
 */
@Immutable
enum class Accent(val token: String, val color: Color, val ink: Color, val onColor: Color) {
    Coral("coral", RallyColors.Coral, RallyColors.CoralInk, RallyColors.TextPrimary),
    Mint("mint", RallyColors.Mint, RallyColors.MintInk, RallyColors.TextPrimary),
    Sky("sky", RallyColors.Sky, RallyColors.SkyInk, Color.White),
    Sunshine("sunshine", RallyColors.Sunshine, RallyColors.SunshineInk, RallyColors.TextPrimary),
    Grape("grape", RallyColors.Grape, RallyColors.GrapeInk, Color.White),
    ;

    val tint: Color get() = color.copy(alpha = RallyColors.TINT_ALPHA)

    companion object {
        fun fromToken(token: String?): Accent = entries.firstOrNull { it.token == token } ?: Sky
    }
}
