package com.rally.tracker.data.coach

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.beta.messages.BetaCacheControlEphemeral
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaTextBlockParam
import com.anthropic.models.beta.messages.MessageCreateParams
import com.rally.tracker.data.DateProvider
import com.rally.tracker.data.backup.BackupRepository
import com.rally.tracker.data.prefs.DevicePrefs
import com.rally.tracker.data.prefs.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class ChatTurn(val fromUser: Boolean, val text: String)

sealed interface CoachReply {
    data class Answer(val text: String) : CoachReply
    data class Failed(val message: String) : CoachReply
}

/**
 * Talks to Claude about the user's training. The plan and the last eight weeks of workouts go in the
 * system prompt (cached, so follow-up questions are cheap); the chat history goes in the messages.
 */
@Singleton
class ClaudeCoach @Inject constructor(
    private val backup: BackupRepository,
    private val settings: SettingsRepository,
    private val devicePrefs: DevicePrefs,
    private val dates: DateProvider,
) {
    @Volatile private var client: Pair<String, AnthropicClient>? = null

    private fun clientFor(key: String): AnthropicClient =
        client?.takeIf { it.first == key }?.second
            ?: AnthropicOkHttpClient.builder().apiKey(key).build().also { client = key to it }

    /** Text the user can paste or share into the Claude app. */
    suspend fun summary(): String = withContext(Dispatchers.IO) {
        TrainingSummary.build(backup.buildBackup(), dates.today(), unitLabel = settings.currentSettings().unit.label)
    }

    suspend fun ask(history: List<ChatTurn>): CoachReply = withContext(Dispatchers.IO) {
        val key = devicePrefs.claudeApiKey.value ?: return@withContext CoachReply.Failed("Add your Claude API key in Settings first.")
        val profileName = settings.currentProfile()?.firstName?.takeIf { it.isNotBlank() }
        val system = buildString {
            appendLine(SYSTEM_PROMPT)
            if (profileName != null) appendLine("The user's first name is $profileName.")
            appendLine()
            append(summary())
        }

        val params = MessageCreateParams.builder()
            .model(MODEL)
            .maxTokens(16_000L)
            .systemOfBetaTextBlockParams(
                listOf(
                    BetaTextBlockParam.builder()
                        .text(system)
                        .cacheControl(BetaCacheControlEphemeral.builder().build())
                        .build(),
                ),
            )
            .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.MEDIUM).build())
            // If a safety classifier declines, let the server retry on a suitable fallback model.
            .addBeta("server-side-fallback-2026-07-01")
            .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
            .apply {
                history.forEach { turn -> if (turn.fromUser) addUserMessage(turn.text) else addAssistantMessage(turn.text) }
            }
            .build()

        try {
            val response = clientFor(key).beta().messages().create(params)
            if (response.stopReason().map { it.toString() }.orElse("") == "refusal") {
                return@withContext CoachReply.Failed("Claude couldn't answer that one. Try asking another way.")
            }
            val text = response.content().mapNotNull { block -> block.text().orElse(null)?.text() }.joinToString("\n").trim()
            if (text.isEmpty()) CoachReply.Failed("Claude didn't send an answer. Try again.") else CoachReply.Answer(text)
        } catch (e: UnauthorizedException) {
            CoachReply.Failed("That API key was rejected. Check it in Settings.")
        } catch (e: RateLimitException) {
            CoachReply.Failed("Too many requests right now. Wait a moment and try again.")
        } catch (e: AnthropicServiceException) {
            CoachReply.Failed("Claude returned an error (${e.statusCode()}). Try again in a bit.")
        } catch (e: AnthropicIoException) {
            CoachReply.Failed("Couldn't reach Claude. Check your internet connection.")
        }
    }

    companion object {
        const val MODEL = "claude-opus-5-5"

        private val SYSTEM_PROMPT = """
            You are a friendly, practical strength coach inside Rally, a workout tracker app.
            Below is the user's current plan and their recent training log, exported from the app.
            Answer their questions using this data: spot trends, plateaus, missed sessions, pain flags and
            progress, and suggest concrete next steps (weights, reps, swaps, schedule changes).
            Exercises with a pain flag or a safety note need a cautious approach; for pain that persists,
            suggest seeing a physiotherapist rather than diagnosing.
            Keep answers short and scannable for a phone screen: a few sentences or a short list,
            with plain text formatting (no tables).
        """.trimIndent()
    }
}
