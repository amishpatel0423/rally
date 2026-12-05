package com.rally.tracker.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.printToString
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rally.tracker.MainActivity
import com.rally.tracker.data.prefs.SettingsRepository
import com.rally.tracker.data.repo.PlanRepository
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import javax.inject.Inject

/** Today → tap an exercise → change the weight → Save → the card shows a checkmark and today's sets. */
@OptIn(ExperimentalTestApi::class)
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = "w411dp-h914dp-xxhdpi")
class LogFlowTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createEmptyComposeRule()

    @Inject lateinit var plan: PlanRepository
    @Inject lateinit var settings: SettingsRepository

    @Before fun setUp() {
        hilt.inject()
        runBlocking {
            plan.ensureSeeded()
            settings.setWelcomeDone()
            settings.setRestTimerEnabled(false)
        }
    }

    private fun waitFor(matcher: SemanticsMatcher) {
        runCatching { compose.waitUntilAtLeastOneExists(matcher, timeoutMillis = 10_000) }.onFailure {
            throw AssertionError("Timed out waiting for $matcher. Screen:\n" + compose.onAllNodes(isRoot()).printToString(maxDepth = 40), it)
        }
    }

    @Test fun loggingAnExerciseMarksItDone() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor(hasText("Chest press (machine)"))
            // The exercise card (the "Up next" card shows the same name).
            compose.onNode(hasText("Chest press (machine)") and hasStateDescription("Not logged")).performClick()

            waitFor(hasContentDescription("Set 1 weight"))
            // Set 1 copies into sets 2 and 3.
            compose.onNodeWithContentDescription("Set 1 weight").performTextReplacement("50")
            compose.onNodeWithText("Save").performClick()

            waitFor(hasText("50 · 50 · 50 lb × 10"))
            compose.onNodeWithText("50 · 50 · 50 lb × 10").assertIsDisplayed()
            compose.onNodeWithContentDescription("Done", useUnmergedTree = true).assertIsDisplayed()
        }
    }
}
