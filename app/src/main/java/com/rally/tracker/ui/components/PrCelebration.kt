package com.rally.tracker.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rally.tracker.ui.theme.LocalReduceMotion
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyShapes
import com.rally.tracker.ui.theme.RallyType
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** What to celebrate: the exercise that just set a personal record. */
data class PrCelebration(val exerciseName: String, val id: Long = System.nanoTime())

private const val CELEBRATION_MS = 2_600L

/**
 * "New PR!" pill with a small grape confetti burst. With reduce motion on, only the pill shows.
 * [onDone] fires when the celebration has finished.
 */
@Composable
fun PrCelebrationOverlay(celebration: PrCelebration?, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val reduceMotion = LocalReduceMotion.current
    LaunchedEffect(celebration?.id) {
        if (celebration != null) {
            delay(CELEBRATION_MS)
            onDone()
        }
    }
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        if (celebration != null && !reduceMotion) {
            ConfettiBurst(key = celebration.id, modifier = Modifier.fillMaxSize())
        }
        AnimatedVisibility(
            visible = celebration != null,
            enter = if (reduceMotion) fadeIn() else scaleIn(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)) + fadeIn(),
            exit = if (reduceMotion) fadeOut() else scaleOut() + fadeOut(),
            modifier = Modifier.statusBarsPadding().padding(top = 72.dp),
        ) {
            Column(
                Modifier
                    .shadow(12.dp, RallyShapes.Pill, ambientColor = RallyColors.Grape, spotColor = RallyColors.Grape)
                    .clip(RallyShapes.Pill)
                    .background(RallyColors.Surface)
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = RallyColors.GrapeInk, modifier = Modifier.size(22.dp))
                    Text("New PR!", style = RallyType.Headline.copy(color = RallyColors.GrapeInk))
                }
                celebration?.let { Text(it.exerciseName, style = RallyType.Caption, textAlign = TextAlign.Center) }
            }
        }
    }
}

private class Particle(
    val angle: Float,
    val speed: Float,
    val size: Float,
    val spin: Float,
    val color: Color,
    val isCircle: Boolean,
)

@Composable
private fun ConfettiBurst(key: Long, modifier: Modifier = Modifier) {
    val particles = remember(key) {
        val random = Random(key)
        val palette = listOf(RallyColors.Grape, RallyColors.Grape.copy(alpha = 0.7f), Color(0xFFD9A3F7), RallyColors.GrapeInk)
        List(70) {
            Particle(
                angle = (random.nextFloat() * 360f),
                speed = 0.55f + random.nextFloat() * 0.7f,
                size = 5f + random.nextFloat() * 7f,
                spin = random.nextFloat() * 720f - 360f,
                color = palette[random.nextInt(palette.size)],
                isCircle = random.nextBoolean(),
            )
        }
    }
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        progress.animateTo(1f, tween(durationMillis = 1_600, easing = LinearEasing))
    }
    Canvas(modifier) {
        val t = progress.value
        if (t >= 1f) return@Canvas
        // Burst from just below the pill.
        val origin = Offset(size.width / 2f, 150.dp.toPx())
        val reach = size.minDimension * 0.55f
        val gravity = size.height * 0.5f
        particles.forEach { p ->
            val radians = Math.toRadians(p.angle.toDouble())
            val ease = 1f - (1f - t) * (1f - t)
            val x = origin.x + cos(radians).toFloat() * reach * p.speed * ease
            val y = origin.y + sin(radians).toFloat() * reach * p.speed * ease + gravity * t * t
            val alpha = (1f - t).coerceIn(0f, 1f)
            val color = p.color.copy(alpha = p.color.alpha * alpha)
            if (p.isCircle) {
                drawCircle(color, radius = p.size / 2f, center = Offset(x, y))
            } else {
                rotate(p.spin * t, pivot = Offset(x, y)) {
                    drawRect(color, topLeft = Offset(x - p.size / 2f, y - p.size / 4f), size = Size(p.size, p.size / 2f))
                }
            }
        }
    }
}
