package com.rally.tracker.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.LocalReduceMotion
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyType

/** Circular Google avatar, falling back to initials or a person glyph. 48dp touch target. */
@Composable
fun ProfileAvatar(
    photoUrl: String?,
    name: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = "Open profile and settings", onClick = onClick)
            .semantics { contentDescription = "Profile and settings" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(size).clip(CircleShape).background(Accent.Sky.tint),
            contentAlignment = Alignment.Center,
        ) {
            val initial = name?.trim()?.firstOrNull()?.uppercaseChar()
            if (initial != null) {
                Text(initial.toString(), style = RallyType.Headline.copy(color = Accent.Sky.ink, fontWeight = FontWeight.Bold))
            } else {
                Icon(Icons.Rounded.Person, contentDescription = null, tint = Accent.Sky.ink)
            }
            if (photoUrl != null) {
                AsyncImage(
                    model = photoUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(size).clip(CircleShape),
                )
            }
        }
    }
}

/** Progress ring drawn with a soft tint track and an accent arc that springs to its value. */
@Composable
fun ProgressRing(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    strokeWidth: Dp = 7.dp,
    trackColor: Color = color.copy(alpha = 0.18f),
    content: @Composable () -> Unit = {},
) {
    val reduceMotion = LocalReduceMotion.current
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow),
        label = "ring",
    )
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
            val inset = strokeWidth.toPx() / 2
            val arcSize = androidx.compose.ui.geometry.Size(this.size.width - inset * 2, this.size.height - inset * 2)
            val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
            drawArc(trackColor, 0f, 360f, false, topLeft, arcSize, style = stroke)
            if (animated > 0f) drawArc(color, -90f, 360f * animated, false, topLeft, arcSize, style = stroke)
        }
        content()
    }
}

/** Small coloured dot (session colour, pain warning). */
@Composable
fun Dot(color: Color, modifier: Modifier = Modifier, size: Dp = 8.dp) {
    Box(modifier.size(size).clip(CircleShape).background(color))
}

/** State for a modal sheet that opens straight to full height (no half-expanded stop). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberFullSheetState(): SheetState =
    rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))

fun HapticFeedback.tick() = performHapticFeedback(HapticFeedbackType.SegmentTick)

fun HapticFeedback.confirm() = performHapticFeedback(HapticFeedbackType.Confirm)

val WarningTint: androidx.compose.ui.graphics.Color get() = RallyColors.Warning.copy(alpha = RallyColors.TINT_ALPHA)

/**
 * Single-line text that shrinks to fit its container instead of wrapping or clipping.
 * Used where space is fixed (tab labels, ring centres) so large font scales stay readable.
 */
@Composable
fun FitText(text: String, style: TextStyle, modifier: Modifier = Modifier, minSize: TextUnit = 8.sp) {
    BasicText(
        text = text,
        modifier = modifier,
        style = style,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = minSize, maxFontSize = style.fontSize, stepSize = 0.5.sp),
    )
}
