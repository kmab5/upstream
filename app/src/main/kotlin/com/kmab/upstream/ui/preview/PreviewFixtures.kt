package com.kmab.upstream.ui.preview

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kmab.upstream.engine.model.Occurrence
import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.engine.model.ReminderColor
import com.kmab.upstream.engine.model.SlotEntry
import com.kmab.upstream.ui.components.DayCellData
import com.kmab.upstream.ui.components.DayStrip
import com.kmab.upstream.ui.components.GaugeStaff
import com.kmab.upstream.ui.components.NeedsYouCard
import com.kmab.upstream.ui.components.NeedsYouVariant
import com.kmab.upstream.ui.components.ReminderIcon
import com.kmab.upstream.ui.components.StatusChip
import com.kmab.upstream.ui.components.StreamRow
import com.kmab.upstream.ui.components.Waterline
import com.kmab.upstream.ui.theme.UpstreamTheme
import java.time.Instant

object PreviewFixtures {
    private val t0 = Instant.parse("2026-12-09T06:00:00Z")

    val medsAm = Reminder(
        id = "r-meds-am",
        title = "Morning meds",
        notes = "After breakfast",
        icon = "pill",
        color = ReminderColor.ROSE,
        category = "Health",
        triggers = listOf(SlotEntry("core.calendar")),
        createdAt = t0,
    )

    val focus = Reminder(
        id = "r-focus",
        title = "Focus block",
        icon = "self_improvement",
        color = ReminderColor.IRIS,
        category = "Work",
        triggers = listOf(SlotEntry("core.calendar")),
        createdAt = t0,
    )

    val water = Reminder(
        id = "r-water",
        title = "Drink water",
        icon = "water_drop",
        color = ReminderColor.SKY,
        category = "Health",
        triggers = listOf(SlotEntry("core.interval")),
        createdAt = t0,
    )

    val aiReset = Reminder(
        id = "r-ai-reset",
        title = "Claude limit reset",
        icon = "smart_toy",
        color = ReminderColor.INDIGO,
        category = "AI",
        triggers = listOf(SlotEntry("core.signalTime")),
        createdAt = t0,
    )

    val pendingMeds = Occurrence(
        id = "o-meds",
        reminderId = medsAm.id,
        reminderTitle = medsAm.title,
        triggerKey = "k0",
        scheduledFor = t0.plusSeconds(7200),
        firedAt = t0.plusSeconds(7200),
        askedAt = t0.plusSeconds(7200),
        status = OccurrenceStatus.PENDING,
    )

    val activeFocus = Occurrence(
        id = "o-focus",
        reminderId = focus.id,
        reminderTitle = focus.title,
        triggerKey = "k0",
        scheduledFor = t0.plusSeconds(14400),
        firedAt = t0.plusSeconds(14400),
        endsAt = t0.plusSeconds(17400),
        status = OccurrenceStatus.ACTIVE,
    )

    val dayCells = (13 downTo 1).map { ago ->
        val st = when {
            ago == 4 -> OccurrenceStatus.MISSED
            ago == 9 -> OccurrenceStatus.SKIPPED
            else -> OccurrenceStatus.ANSWERED
        }
        DayCellData("$ago days ago", status = st)
    } + DayCellData("Today", status = OccurrenceStatus.ANSWERED, isToday = true)
}

@Preview(name = "Deep", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Shallow", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Deep 1.3x", fontScale = 1.3f, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ComponentsPreview() {
    UpstreamTheme {
        Column(
            modifier = Modifier
                .background(UpstreamTheme.tokens.bg)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Waterline(nowText = "10:24", tally = "1 done · 1 waiting")
            NeedsYouCard(
                occurrence = PreviewFixtures.activeFocus,
                reminder = PreviewFixtures.focus,
                variant = NeedsYouVariant.Active(26, "10:50", 0.48f) {},
            )
            NeedsYouCard(
                occurrence = PreviewFixtures.pendingMeds,
                reminder = PreviewFixtures.medsAm,
                variant = NeedsYouVariant.YesNo("08:00 · nudged 4 min ago", "Taken", "Skip", {}, {}),
            )
            StreamRow(
                timeText = "13:24",
                title = "Claude limit reset",
                summary = "From Claude · resets in 3 h",
                reminderColor = ReminderColor.INDIGO,
                fromSource = true,
            )
            GaugeStaff(
                value = 64.0,
                thresholds = listOf(10.0),
                label = "Claude · 5-hour",
                caption = "Updated 2 min ago",
            )
            StatusChip(OccurrenceStatus.PENDING)
            ReminderIcon("pill", ReminderColor.ROSE)
            DayStrip(PreviewFixtures.dayCells)
        }
    }
}
