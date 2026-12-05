package com.rally.tracker.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rally.tracker.notifications.RestTimerState
import com.rally.tracker.ui.theme.LocalReduceMotion
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyShapes
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing
import kotlinx.coroutines.delay

/** Pill-shaped rest countdown that floats above the tab bar. Tap the time to add 15 seconds. */
@Composable
fun RestTimerPill(timer: RestTimerState?, onAddTime: () -> Unit, onStop: () -> Unit, modifier: Modifier = Modifier) {
    val reduceMotion = LocalReduceMotion.current
    AnimatedVisibility(
        visible = timer != null,
        enter = if (reduceMotion) fadeIn() else slideInVertically(spring(Spring.DampingRatioMediumBouncy)) { it } + fadeIn(),
        exit = if (reduceMotion) fadeOut() else slideOutVertically { it } + fadeOut(),
        modifier = modifier,
    ) {
        var remaining by remember { mutableLongStateOf(timer?.remainingMillis() ?: 0) }
        LaunchedEffect(timer) {
            while (timer != null) {
                remaining = timer.remainingMillis()
                if (remaining <= 0) break
                delay(250)
            }
        }
        val seconds = ((remaining + 999) / 1000).toInt()
        val label = "%d:%02d".format(seconds / 60, seconds % 60)
        Row(
            Modifier
                .padding(bottom = Spacing.m)
                .shadow(10.dp, RallyShapes.Pill)
                .clip(RallyShapes.Pill)
                .background(if (RallyColors.palette.isDark) RallyColors.SurfaceHigh else RallyColors.TextPrimary)
                .heightIn(min = 52.dp)
                .padding(start = Spacing.l, end = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            Icon(Icons.Rounded.Timer, contentDescription = null, tint = RallyColors.Mint, modifier = Modifier.size(20.dp))
            Text(
                "Rest  $label",
                style = RallyType.Headline.copy(color = if (RallyColors.palette.isDark) RallyColors.TextPrimary else RallyColors.Surface, fontFeatureSettings = "tnum"),
                modifier = Modifier.semantics { contentDescription = "Rest timer, $seconds seconds left" },
            )
            Text(
                "+15",
                style = RallyType.Caption.copy(color = RallyColors.Mint),
                modifier = Modifier
                    .clip(RallyShapes.Pill)
                    .clickable(role = Role.Button, onClickLabel = "Add 15 seconds", onClick = onAddTime)
                    .heightIn(min = 48.dp)
                    .padding(horizontal = Spacing.m, vertical = 14.dp),
            )
            IconButton(onClick = onStop) {
                Icon(Icons.Rounded.Close, contentDescription = "Stop rest timer", tint = RallyColors.Surface)
            }
        }
    }
}

