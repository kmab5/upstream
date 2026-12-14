package com.kmab.upstream.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.engine.model.ReminderColor
import com.kmab.upstream.ui.preview.PreviewFixtures
import com.kmab.upstream.ui.theme.UpstreamTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ComponentsSemanticsTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun waterline_exposes_expected_talkback_description() {
        rule.setContent {
            UpstreamTheme(dark = true, reduceMotionPref = true) {
                Waterline(nowText = "10:24", tally = "3 done · 1 waiting")
            }
        }
        rule.onNodeWithContentDescription("Now, 10:24. 3 done · 1 waiting.").assertIsDisplayed()
    }

    @Test
    fun gauge_exposes_expected_talkback_description() {
        rule.setContent {
            UpstreamTheme(dark = true, reduceMotionPref = true) {
                GaugeStaff(
                    value = 64.0,
                    thresholds = listOf(10.0),
                    label = "Claude remaining",
                    unit = "%",
                )
            }
        }
        rule.onNodeWithContentDescription("Claude remaining, 64 percent. Alert below 10 percent.").assertIsDisplayed()
    }

    @Test
    fun status_chip_exposes_glossary_label() {
        rule.setContent {
            UpstreamTheme(dark = false, reduceMotionPref = true) {
                StatusChip(status = OccurrenceStatus.PENDING)
            }
        }
        rule.onNodeWithContentDescription("Waiting for you").assertIsDisplayed()
    }

    @Test
    fun needs_you_card_and_stream_row_render_labels() {
        rule.setContent {
            UpstreamTheme(dark = true, reduceMotionPref = true) {
                NeedsYouCard(
                    occurrence = PreviewFixtures.pendingMeds,
                    reminder = PreviewFixtures.medsAm,
                    variant = NeedsYouVariant.YesNo("08:00 · asked 2 h ago", "Taken", "Skip", {}, {}),
                )
                StreamRow(
                    timeText = "13:24",
                    title = "Claude limit reset",
                    summary = "At Claude · next_reset_at",
                    reminderColor = ReminderColor.INDIGO,
                    fromSource = true,
                )
            }
        }
        rule.onNodeWithText("Morning meds").assertIsDisplayed()
        rule.onNodeWithText("Taken").assertIsDisplayed()
        rule.onNodeWithText("~13:24").assertIsDisplayed()
        rule.onNodeWithText("Claude limit reset").assertIsDisplayed()
    }

    @Test
    fun measurable_card_stepper_adjusts_custom_amount_and_logs() {
        var logged: Double? = null
        rule.setContent {
            UpstreamTheme(dark = true, reduceMotionPref = true) {
                NeedsYouCard(
                    occurrence = PreviewFixtures.pendingMeds.copy(id = "o-water"),
                    reminder = PreviewFixtures.water,
                    variant = NeedsYouVariant.Measurable(
                        metaText = "10:00 · 2 of 8 glasses today",
                        todayTotal = 2.0,
                        target = 8.0,
                        unit = "glasses",
                        step = 1.0,
                        quickAnswers = listOf(1.0, 2.0),
                        onAnswer = { logged = it },
                    ),
                )
            }
        }
        rule.onNodeWithText("+1").assertIsDisplayed()
        rule.onNodeWithText("+2").assertIsDisplayed()
        rule.onNodeWithText("3").assertIsDisplayed()
        rule.onNodeWithText("glasses").assertIsDisplayed()
        rule.onNodeWithText("Log").assertIsDisplayed()

        rule.onNodeWithContentDescription("Increase custom amount").performClick()
        rule.onNodeWithText("4").assertIsDisplayed()
        rule.onNodeWithText("Log").performClick()
        assertEquals(4.0, logged!!, 0.001)
    }

    @Test
    fun measurable_card_supports_fractional_generic_units_without_hardcoding() {
        var logged: Double? = null
        rule.setContent {
            UpstreamTheme(dark = false, reduceMotionPref = true) {
                NeedsYouCard(
                    occurrence = PreviewFixtures.pendingMeds.copy(id = "o-run"),
                    reminder = PreviewFixtures.water.copy(id = "r-run", title = "Daily run"),
                    variant = NeedsYouVariant.Measurable(
                        metaText = "07:00 · 1 of 5 km today",
                        todayTotal = 1.0,
                        target = 5.0,
                        unit = "km",
                        step = 0.5,
                        quickAnswers = listOf(1.0, 2.5),
                        onAnswer = { logged = it },
                    ),
                )
            }
        }
        rule.onNodeWithText("+1 km").assertIsDisplayed()
        rule.onNodeWithText("+2.5 km").assertIsDisplayed()
        rule.onNodeWithText("3").assertIsDisplayed()
        rule.onNodeWithText("km").assertIsDisplayed()

        rule.onNodeWithContentDescription("Increase custom amount").performClick()
        rule.onNodeWithText("3.5").assertIsDisplayed()
        rule.onNodeWithText("Log").performClick()
        assertEquals(3.5, logged!!, 0.001)
    }

    @Test
    fun stream_row_with_fixed_time_width_and_stirred_waterline_render_cleanly() {
        rule.setContent {
            UpstreamTheme(dark = false, reduceMotionPref = true) {
                Column {
                    Waterline(nowText = "10:24", tally = "1 done", stir = 0.8f)
                    StreamRow(
                        timeText = "13:24",
                        title = "AI limit reset",
                        summary = "At Claude · next_reset_at",
                        reminderColor = ReminderColor.INDIGO,
                        fromSource = true,
                        timeColWidth = 68.dp,
                        stir = 0.8f,
                    )
                }
            }
        }
        rule.onNodeWithContentDescription("Now, 10:24. 1 done.").assertIsDisplayed()
        rule.onNodeWithText("~13:24").assertIsDisplayed()
        rule.onNodeWithText("AI limit reset").assertIsDisplayed()
    }

    @Test
    fun upstream_snackbar_dismisses_on_tap() {
        rule.setContent {
            UpstreamTheme(dark = true, reduceMotionPref = true) {
                val hostState = remember { SnackbarHostState() }
                LaunchedEffect(Unit) {
                    hostState.showSnackbar("Taken · 10:24", actionLabel = "Undo")
                }
                UpstreamSnackbarHost(hostState = hostState)
            }
        }
        rule.onNodeWithText("Taken · 10:24").assertIsDisplayed()
        rule.onNodeWithText("Taken · 10:24").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Taken · 10:24").assertDoesNotExist()
    }
}
