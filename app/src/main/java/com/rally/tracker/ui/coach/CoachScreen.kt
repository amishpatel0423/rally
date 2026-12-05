package com.rally.tracker.ui.coach

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.rally.tracker.data.coach.ChatTurn
import com.rally.tracker.data.coach.ClaudeCoach
import com.rally.tracker.data.coach.CoachReply
import com.rally.tracker.data.prefs.DevicePrefs
import com.rally.tracker.ui.components.EmptyState
import com.rally.tracker.ui.components.IconBadge
import com.rally.tracker.ui.components.LargeTitleScaffold
import com.rally.tracker.ui.components.LinkButton
import com.rally.tracker.ui.components.Pill
import com.rally.tracker.ui.components.RallyCard
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyShapes
import com.rally.tracker.ui.theme.RallyType
import com.rally.tracker.ui.theme.Spacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CoachUiState(
    val turns: List<ChatTurn> = emptyList(),
    val busy: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class CoachViewModel @Inject constructor(
    private val coach: ClaudeCoach,
    devicePrefs: DevicePrefs,
) : ViewModel() {
    private val _state = MutableStateFlow(CoachUiState())
    val state: StateFlow<CoachUiState> = _state.asStateFlow()

    val hasKey: StateFlow<String?> = devicePrefs.claudeApiKey

    fun send(question: String) {
        val text = question.trim()
        if (text.isEmpty() || _state.value.busy) return
        _state.update { it.copy(turns = it.turns + ChatTurn(true, text), busy = true, error = null) }
        viewModelScope.launch {
            when (val reply = coach.ask(_state.value.turns)) {
                is CoachReply.Answer -> _state.update { it.copy(turns = it.turns + ChatTurn(false, reply.text), busy = false) }
                // Drop the unanswered question so the conversation stays user/assistant alternating.
                is CoachReply.Failed -> _state.update { it.copy(turns = it.turns.dropLast(1), busy = false, error = reply.message) }
            }
        }
    }

    suspend fun summary(): String = coach.summary()
}

private val suggestions = listOf(
    "How is my training going?",
    "Which lifts are stalling, and what should I change?",
    "Am I ready to add weight next session?",
    "Suggest a better weekly schedule for me",
)

/** Shares the training summary to any app; the Claude app shows up as a target when installed. */
fun shareTrainingSummary(context: Context, summary: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "My Rally training summary")
        putExtra(Intent.EXTRA_TEXT, "Here is my workout log from Rally. Please review my progress and suggest what to change.\n\n$summary")
    }
    context.startActivity(Intent.createChooser(send, "Send to Claude").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
fun CoachScreen(onBack: () -> Unit, onOpenSettings: () -> Unit, viewModel: CoachViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val key by viewModel.hasKey.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    LaunchedEffect(state.turns.size, state.busy) {
        val count = listState.layoutInfo.totalItemsCount
        if (count > 0) listState.animateScrollToItem(count - 1)
    }

    LargeTitleScaffold(title = "Ask Claude", onBack = onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).imePadding()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = Spacing.screen, vertical = Spacing.s),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                item(key = "intro") {
                    RallyCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                            IconBadge(Icons.Rounded.AutoAwesome, Accent.Grape)
                            Column(Modifier.weight(1f)) {
                                Text("Your training, reviewed by Claude", style = RallyType.Headline)
                                Text(
                                    "Questions are sent with your plan and the last 8 weeks of workouts. Nothing is sent until you ask.",
                                    style = RallyType.Caption,
                                )
                            }
                        }
                        LinkButton(
                            "Send summary to the Claude app instead",
                            onClick = { scope.launch { shareTrainingSummary(context, viewModel.summary()) } },
                            inline = true,
                        )
                    }
                }
                if (key == null) {
                    item(key = "nokey") {
                        EmptyState(
                            "Add an API key to chat here",
                            "Paste a Claude API key from console.anthropic.com in Settings › Claude. Or use the share button above, which needs no key.",
                            action = { LinkButton("Open Settings", onClick = onOpenSettings) },
                        )
                    }
                } else if (state.turns.isEmpty()) {
                    item(key = "suggestions") {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                            Text("Try asking", style = RallyType.Caption, modifier = Modifier.padding(start = Spacing.xs, top = Spacing.s))
                            suggestions.forEach { q ->
                                Pill(
                                    q,
                                    modifier = Modifier.clickable(role = Role.Button) { viewModel.send(q) }.padding(vertical = 2.dp),
                                    background = Accent.Grape.tint,
                                    contentColor = RallyColors.GrapeInk,
                                )
                            }
                        }
                    }
                }
                itemsIndexed(state.turns) { _, turn -> Bubble(turn) }
                if (state.busy) {
                    item(key = "busy") {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = RallyColors.Grape)
                            Text("Claude is looking at your workouts…", style = RallyType.Caption)
                        }
                    }
                }
                state.error?.let { error ->
                    item(key = "error") { Text(error, style = RallyType.Caption.copy(color = RallyColors.WarningInk)) }
                }
            }
            if (key != null) {
                Row(
                    Modifier.fillMaxWidth().background(RallyColors.Surface).navigationBarsPadding().padding(Spacing.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Ask about your training", style = RallyType.Body.copy(color = RallyColors.TextSecondaryAccessible)) },
                        textStyle = RallyType.Body,
                        shape = RallyShapes.Button,
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedBorderColor = RallyColors.Background,
                            focusedBorderColor = RallyColors.Grape,
                            unfocusedContainerColor = RallyColors.Background,
                            focusedContainerColor = RallyColors.Surface,
                        ),
                    )
                    IconButton(
                        enabled = input.isNotBlank() && !state.busy,
                        onClick = {
                            viewModel.send(input)
                            input = ""
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", tint = if (input.isNotBlank()) RallyColors.GrapeInk else RallyColors.TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun Bubble(turn: ChatTurn) {
    Box(Modifier.fillMaxWidth(), contentAlignment = if (turn.fromUser) Alignment.CenterEnd else Alignment.CenterStart) {
        Text(
            turn.text,
            style = RallyType.Body.copy(color = if (turn.fromUser) RallyColors.Surface else RallyColors.TextPrimary),
            modifier = Modifier
                .widthIn(max = 320.dp)
                .background(
                    if (turn.fromUser) RallyColors.GrapeInk else RallyColors.Surface,
                    RoundedCornerShape(18.dp),
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}
