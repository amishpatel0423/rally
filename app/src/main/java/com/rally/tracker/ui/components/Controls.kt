package com.rally.tracker.ui.components

import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyType

/** iOS-style switch (green when on). The surrounding row handles the click. */
@Composable
fun RallySwitch(checked: Boolean) {
    Switch(
        checked = checked,
        onCheckedChange = null,
        colors = SwitchDefaults.colors(checkedTrackColor = RallyColors.Success, checkedThumbColor = Color.White, checkedBorderColor = Color.Transparent),
    )
}

@Composable
fun <T> Segmented(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(modifier) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = Accent.Sky.tint,
                    activeContentColor = RallyColors.SkyInk,
                    inactiveContainerColor = RallyColors.Surface,
                    inactiveContentColor = RallyColors.TextPrimary,
                    activeBorderColor = RallyColors.Divider,
                    inactiveBorderColor = RallyColors.Divider,
                ),
                icon = {},
            ) {
                Text(label(option), style = RallyType.Caption.copy(fontWeight = FontWeight.SemiBold, color = if (option == selected) RallyColors.SkyInk else RallyColors.TextPrimary))
            }
        }
    }
}

