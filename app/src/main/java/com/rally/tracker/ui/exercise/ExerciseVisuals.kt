package com.rally.tracker.ui.exercise

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.rally.tracker.domain.Muscle
import com.rally.tracker.ui.components.Pill
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.LocalReduceMotion
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing
import kotlinx.coroutines.delay

// ---- Body map ----

/** One region of the schematic body, in a 100 × 215 unit box. */
private sealed interface Region {
    val muscle: Muscle?

    data class Oval(val cx: Float, val cy: Float, val rx: Float, val ry: Float, override val muscle: Muscle? = null) : Region
    data class Box(val l: Float, val t: Float, val r: Float, val b: Float, val radius: Float, override val muscle: Muscle? = null) : Region
    data class Poly(val points: List<Pair<Float, Float>>, override val muscle: Muscle? = null) : Region
}

/** Adds the right-hand mirror image of each region (x → 100 − x). */
private fun List<Region>.mirrored(): List<Region> = this + map { region ->
    when (region) {
        is Region.Oval -> region.copy(cx = 100 - region.cx)
        is Region.Box -> region.copy(l = 100 - region.r, r = 100 - region.l)
        is Region.Poly -> region.copy(points = region.points.map { (x, y) -> (100 - x) to y })
    }
}

private val sharedFront = listOf(
    Region.Oval(50f, 15f, 10f, 12f),
    Region.Box(45f, 26f, 55f, 33f, 2f),
)

private val frontRegions: List<Region> = sharedFront + listOf(
    Region.Box(42f, 57f, 58f, 92f, 5f, Muscle.ABS),
) + listOf<Region>(
    Region.Poly(listOf(37f to 35f, 45f to 29f, 45f to 34.5f), Muscle.TRAPS),
    Region.Oval(30f, 42f, 8f, 8.5f, Muscle.SHOULDERS),
    Region.Box(36f, 35f, 49.3f, 55f, 6f, Muscle.CHEST),
    Region.Box(20f, 52f, 29f, 76f, 5f, Muscle.BICEPS),
    Region.Box(15f, 79f, 25f, 106f, 5f, Muscle.FOREARMS),
    Region.Oval(19.5f, 113f, 5f, 6f),
    Region.Box(35f, 58f, 40.5f, 88f, 4f, Muscle.ABS),
    Region.Box(29f, 96f, 33.5f, 124f, 3f, Muscle.ABDUCTORS),
    Region.Box(34.5f, 96f, 44.5f, 148f, 7f, Muscle.QUADS),
    Region.Box(45.5f, 98f, 49.2f, 130f, 3f, Muscle.ADDUCTORS),
    Region.Box(35f, 155f, 45f, 196f, 5f, Muscle.CALVES),
    Region.Oval(40f, 203f, 6f, 4f),
).mirrored()

private val backRegions: List<Region> = sharedFront + listOf(
    Region.Poly(listOf(40f to 29f, 60f to 29f, 68f to 38f, 56f to 45f, 50f to 62f, 44f to 45f, 32f to 38f), Muscle.TRAPS),
    Region.Box(44.5f, 64f, 55.5f, 76f, 3f, Muscle.MIDDLE_BACK),
    Region.Box(43f, 78.5f, 57f, 92f, 4f, Muscle.LOWER_BACK),
) + listOf<Region>(
    Region.Oval(30f, 42f, 8f, 8.5f, Muscle.SHOULDERS),
    Region.Poly(listOf(34f to 47f, 42.5f to 47f, 43.5f to 64f, 42.5f to 84f, 37f to 78f, 33.5f to 60f), Muscle.LATS),
    Region.Box(20f, 52f, 29f, 76f, 5f, Muscle.TRICEPS),
    Region.Box(15f, 79f, 25f, 106f, 5f, Muscle.FOREARMS),
    Region.Oval(19.5f, 113f, 5f, 6f),
    Region.Box(29f, 94f, 33.5f, 116f, 3f, Muscle.ABDUCTORS),
    Region.Oval(42f, 104f, 8f, 10f, Muscle.GLUTES),
    Region.Box(34.5f, 117f, 48f, 150f, 7f, Muscle.HAMSTRINGS),
    Region.Box(35f, 155f, 45f, 196f, 6f, Muscle.CALVES),
    Region.Oval(40f, 203f, 6f, 4f),
).mirrored()

private fun DrawScope.drawRegions(regions: List<Region>, colorFor: (Muscle?) -> Color) {
    val s = size.width / 100f
    regions.forEach { region ->
        val color = colorFor(region.muscle)
        when (region) {
            is Region.Oval -> drawOval(
                color,
                topLeft = Offset((region.cx - region.rx) * s, (region.cy - region.ry) * s),
                size = Size(region.rx * 2 * s, region.ry * 2 * s),
            )
            is Region.Box -> drawRoundRect(
                color,
                topLeft = Offset(region.l * s, region.t * s),
                size = Size((region.r - region.l) * s, (region.b - region.t) * s),
                cornerRadius = CornerRadius(region.radius * s),
            )
            is Region.Poly -> drawPath(
                Path().apply {
                    region.points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x * s, y * s) else lineTo(x * s, y * s) }
                    close()
                },
                color,
            )
        }
    }
}

/** Front and back body outlines with the worked muscles filled in: primary solid, secondary lighter. */
@Composable
fun MuscleMap(
    primary: List<Muscle>,
    secondary: List<Muscle>,
    accent: Accent,
    modifier: Modifier = Modifier,
    showLabels: Boolean = true,
) {
    val colorFor: (Muscle?) -> Color = { muscle ->
        when (muscle) {
            null -> Color(0xFFD9D9DE)
            in primary -> accent.color
            in secondary -> accent.color.copy(alpha = 0.4f).compositeOverWhite()
            else -> RallyColors.Divider
        }
    }
    val description = buildString {
        append("Works ").append(primary.joinToString { it.label.lowercase() })
        if (secondary.isNotEmpty()) append("; also ").append(secondary.joinToString { it.label.lowercase() })
    }
    Row(
        modifier.semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        listOf("Front" to frontRegions, "Back" to backRegions).forEach { (label, regions) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.fillMaxWidth().aspectRatio(100f / 210f)) { drawRegions(regions, colorFor) }
                if (showLabels) Text(label, style = RallyType.Caption, textAlign = TextAlign.Center)
            }
        }
    }
}

private fun Color.compositeOverWhite(): Color =
    Color(red * alpha + (1 - alpha), green * alpha + (1 - alpha), blue * alpha + (1 - alpha))

// ---- Photos ----

/** Start and end positions, gently alternating (static with reduce motion on). */
@Composable
fun ExercisePhoto(photos: List<Any>, name: String, modifier: Modifier = Modifier) {
    if (photos.isEmpty()) return
    val reduceMotion = LocalReduceMotion.current
    var frame by remember(photos) { mutableIntStateOf(0) }
    if (photos.size > 1 && !reduceMotion) {
        LaunchedEffect(photos) {
            while (true) {
                delay(1_400)
                frame = (frame + 1) % photos.size
            }
        }
    }
    Crossfade(targetState = frame, animationSpec = tween(450), label = "photo", modifier = modifier) { index ->
        AsyncImage(
            model = photos[index],
            contentDescription = "$name demonstration, ${if (index == 0) "start" else "end"} position",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(RallyColors.Background),
        )
    }
}

/** Small square preview: the start photo, or a dumbbell badge for exercises without one. */
@Composable
fun ExerciseThumbnail(exerciseId: String, accent: Accent, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val visual = ExerciseCatalog.forId(exerciseId)
    val photo = visual?.photos?.firstOrNull()
    Box(
        modifier.size(size).clip(RoundedCornerShape(12.dp)).background(accent.tint),
        contentAlignment = Alignment.Center,
    ) {
        if (photo != null) {
            AsyncImage(model = photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else if (visual != null) {
            MuscleMap(visual.primary, visual.secondary, accent, Modifier.padding(4.dp), showLabels = false)
        } else {
            Icon(Icons.Rounded.FitnessCenter, contentDescription = null, tint = accent.ink, modifier = Modifier.size(size * 0.45f))
        }
    }
}

/** Primary muscles as accent pills, secondary ones as grey pills. */
@Composable
fun MuscleChips(visual: ExerciseVisual, accent: Accent, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        visual.primary.forEach { Pill(it.label, background = accent.tint, contentColor = accent.ink) }
        visual.secondary.forEach { Pill(it.label, background = RallyColors.Divider) }
    }
}

/** "Chest, shoulders, triceps" for captions. */
fun ExerciseVisual.muscleSummary(): String =
    (primary + secondary).joinToString(", ") { it.label.lowercase() }.replaceFirstChar { it.uppercase() }

/** Photo beside the body map, with the muscle pills underneath. */
@Composable
fun ExerciseVisualPanel(exerciseName: String, visual: ExerciseVisual, accent: Accent, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        if (visual.photos.isNotEmpty()) {
            // Photos are 3:2; show them whole so the full movement is visible.
            ExercisePhoto(visual.photos, exerciseName, Modifier.fillMaxWidth().aspectRatio(1.5f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.l), verticalAlignment = Alignment.CenterVertically) {
            MuscleMap(visual.primary, visual.secondary, accent, Modifier.width(132.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Text("Muscles worked", style = RallyType.Caption)
                MuscleChips(visual, accent)
            }
        }
    }
}
