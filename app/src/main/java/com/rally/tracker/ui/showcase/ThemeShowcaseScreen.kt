package com.rally.tracker.ui.showcase

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rally.tracker.BuildConfig
import com.rally.tracker.ui.components.AccentPill
import com.rally.tracker.ui.components.LargeTitleScaffold
import com.rally.tracker.ui.components.LinkButton
import com.rally.tracker.ui.components.Pill
import com.rally.tracker.ui.components.PrimaryButton
import com.rally.tracker.ui.components.RallyCard
import com.rally.tracker.ui.components.SectionHeader
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing

private val swatches = listOf(
    "background" to RallyColors.Background,
    "surface" to RallyColors.Surface,
    "textPrimary" to RallyColors.TextPrimary,
    "textSecondary" to RallyColors.TextSecondary,
    "divider" to RallyColors.Divider,
    "accentCoral" to RallyColors.Coral,
    "accentMint" to RallyColors.Mint,
    "accentSky" to RallyColors.Sky,
    "accentSunshine" to RallyColors.Sunshine,
    "accentGrape" to RallyColors.Grape,
    "success" to RallyColors.Success,
    "warning" to RallyColors.Warning,
)

/** Design-system reference: every colour token, type style, pill and button. */
@Composable
fun ThemeShowcaseScreen(onBack: (() -> Unit)? = null, viewModel: ShowcaseViewModel = hiltViewModel()) {
    val sampleStatus by viewModel.sampleStatus.collectAsStateWithLifecycle()
    LargeTitleScaffold(title = "Design system", onBack = onBack) { padding ->
        LazyColumn(
            contentPadding = padding,
            modifier = Modifier.padding(horizontal = Spacing.screen),
            verticalArrangement = Arrangement.spacedBy(Spacing.cardGap),
        ) {
            if (BuildConfig.DEBUG) {
                item { SectionHeader("Debug") }
                item {
                    RallyCard {
                        Text("Sample data", style = RallyType.Headline)
                        Text("Adds six weeks of example workouts and body weights. Debug builds only.", style = RallyType.Caption)
                        LinkButton(sampleStatus ?: "Load sample workouts", onClick = viewModel::loadSampleData, inline = true)
                    }
                }
            }
            item { SectionHeader("Colours") }
            item {
                RallyCard {
                    swatches.forEach { (name, color) ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(36.dp)
                                    .background(color, RoundedCornerShape(10.dp))
                                    .border(0.5.dp, RallyColors.Divider, RoundedCornerShape(10.dp)),
                            )
                            Spacer(Modifier.size(Spacing.m))
                            Text(name, style = RallyType.Body, modifier = Modifier.weight(1f))
                            Text(color.hex(), style = RallyType.Caption)
                        }
                    }
                }
            }
            item { SectionHeader("Type") }
            item {
                RallyCard {
                    Text("Large title", style = RallyType.LargeTitle)
                    Text("Title", style = RallyType.Title)
                    Text("Headline", style = RallyType.Headline)
                    Text("Body — Lift. Log. Level up.", style = RallyType.Body)
                    Text("Caption — last time 80 · 90 · 100 lb × 10", style = RallyType.Caption)
                }
            }
            item { SectionHeader("Session accents") }
            items(Accent.entries.size) { i ->
                val accent = Accent.entries[i]
                RallyCard(color = accent.tint) {
                    Text(accent.name, style = RallyType.Title.copy(color = accent.ink))
                    Spacer(Modifier.height(Spacing.s))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        Pill("3 × 10", background = RallyColors.Surface)
                        AccentPill("Suggested 85 lb", accent)
                    }
                    Spacer(Modifier.height(Spacing.m))
                    PrimaryButton("Save", onClick = {}, accent = accent)
                }
            }
            item {
                Column(Modifier.padding(vertical = Spacing.l)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        AccentPill("New PR!", Accent.Grape, icon = Icons.Rounded.EmojiEvents)
                        Pill("Skipped")
                        Pill("Pain", background = RallyColors.Warning.copy(alpha = 0.14f), contentColor = RallyColors.WarningInk)
                    }
                }
            }
        }
    }
}

private fun Color.hex(): String {
    val argb = (alpha * 255).toInt() shl 24 or ((red * 255).toInt() shl 16) or ((green * 255).toInt() shl 8) or (blue * 255).toInt()
    return "#%06X".format(argb and 0xFFFFFF)
}
