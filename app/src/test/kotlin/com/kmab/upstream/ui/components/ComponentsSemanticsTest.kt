package com.kmab.upstream.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.engine.model.ReminderColor
import com.kmab.upstream.ui.preview.PreviewFixtures
import com.kmab.upstream.ui.theme.UpstreamTheme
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
}
