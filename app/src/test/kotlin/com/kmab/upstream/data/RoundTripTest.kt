package com.kmab.upstream.data

import androidx.room.Room
import com.kmab.upstream.data.db.UpstreamDatabase
import com.kmab.upstream.data.repo.OccurrenceRepository
import com.kmab.upstream.data.repo.ReminderRepository
import com.kmab.upstream.data.repo.SourceRepository
import com.kmab.upstream.engine.model.Occurrence
import com.kmab.upstream.engine.model.OccurrenceEdit
import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.engine.model.ReminderColor
import com.kmab.upstream.engine.model.ResponseSpec
import com.kmab.upstream.engine.model.SignalReading
import com.kmab.upstream.engine.model.SignalValue
import com.kmab.upstream.engine.model.SlotEntry
import com.kmab.upstream.engine.model.Source
import com.kmab.upstream.engine.model.TriggerCursor
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.time.Duration
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class RoundTripTest {
    private lateinit var db: UpstreamDatabase
    private lateinit var reminderRepo: ReminderRepository
    private lateinit var occurrenceRepo: OccurrenceRepository
    private lateinit var sourceRepo: SourceRepository

    @Before
    fun setup() {
        val ctx = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(ctx, UpstreamDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        reminderRepo = ReminderRepository(db.reminderDao())
        occurrenceRepo = OccurrenceRepository(db.occurrenceDao(), db.triggerCursorDao())
        sourceRepo = SourceRepository(db.sourceDao(), db.signalReadingDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun reminder_and_every_occurrence_status_round_trips_equal() = runTest {
        val t0 = Instant.parse("2026-12-09T06:00:00Z")
        val reminder = Reminder(
            id = "r-water",
            title = "Drink water",
            notes = "Keep hydrated",
            icon = "water_drop",
            color = ReminderColor.SKY,
            category = "Health",
            enabled = true,
            isTemplate = false,
            triggers = listOf(
                SlotEntry("core.interval", buildJsonObject { put("every", 120); put("from", "08:00"); put("until", "22:00") })
            ),
            constraints = emptyList(),
            actions = listOf(SlotEntry("core.notify", buildJsonObject { put("priority", "low") })),
            response = ResponseSpec(
                kind = "core.measurable",
                config = buildJsonObject {
                    put("unit", "glasses")
                    put("quickAnswers", buildJsonArray { add(JsonPrimitive(1)); add(JsonPrimitive(2)) })
                },
                renotifyEvery = Duration.ofMinutes(10),
                timeout = Duration.ofMinutes(60),
            ),
            brokenReason = null,
            createdAt = t0,
            updatedAt = t0.plusSeconds(30),
        )
        reminderRepo.upsert(reminder)
        assertEquals(reminder, reminderRepo.get("r-water"))

        val statuses = OccurrenceStatus.entries
        val occs = statuses.mapIndexed { idx, status ->
            val ts = t0.plusSeconds((idx + 1) * 600L)
            Occurrence(
                id = "occ-$idx",
                reminderId = "r-water",
                reminderTitle = "Drink water",
                triggerKey = "key-0",
                triggerIndex = 0,
                scheduledFor = ts,
                firedAt = ts,
                deliveredAt = if (status == OccurrenceStatus.DEFERRED) null else ts,
                endsAt = if (status == OccurrenceStatus.ACTIVE) ts.plusSeconds(2700) else null,
                askedAt = if (status == OccurrenceStatus.PENDING) ts else null,
                deliverAt = if (status == OccurrenceStatus.DEFERRED) ts.plusSeconds(3600) else null,
                status = status,
                answer = if (status == OccurrenceStatus.ANSWERED) JsonPrimitive(2) else null,
                answeredAt = if (status == OccurrenceStatus.ANSWERED) ts.plusSeconds(120) else null,
                note = if (status == OccurrenceStatus.SUPPRESSED) "quiet hours" else null,
                lastNotifiedAt = if (status == OccurrenceStatus.PENDING) ts else null,
                edits = if (status == OccurrenceStatus.ANSWERED) {
                    listOf(OccurrenceEdit(ts.plusSeconds(300), OccurrenceStatus.MISSED, null, null))
                } else emptyList(),
            )
        }
        val cursor = TriggerCursor("r-water", "key-0", t0.plusSeconds(4800))
        occurrenceRepo.upsertAll(occs, listOf(cursor))

        val loadedOccs = occurrenceRepo.allOccurrences().sortedBy { it.id }
        assertEquals(occs.sortedBy { it.id }, loadedOccs)
        assertEquals(listOf(cursor), occurrenceRepo.allCursors())
    }

    @Test
    fun source_and_signal_readings_round_trip_equal() = runTest {
        val t0 = Instant.parse("2026-12-09T06:00:00Z")
        val source = Source(
            id = "claude",
            pluginId = "ai-limits",
            name = "Claude · personal",
            config = buildJsonObject { put("account", "me") },
            enabled = true,
            lastRefreshAt = t0,
            lastError = null,
        )
        val numReading = SignalReading(
            sourceId = "claude",
            signal = "remaining_percent",
            value = SignalValue.Numeric(64.0),
            observedAt = t0,
            changedAt = t0,
        )
        val timeReading = SignalReading(
            sourceId = "claude",
            signal = "next_reset_at",
            value = SignalValue.Timestamp(t0.plusSeconds(10800)),
            observedAt = t0,
            changedAt = t0,
        )
        sourceRepo.upsertSource(source)
        sourceRepo.upsertReadings(listOf(numReading, timeReading))

        assertEquals(listOf(source), sourceRepo.allSources())
        assertEquals(
            setOf(numReading, timeReading),
            sourceRepo.allReadings().toSet(),
        )
    }
}
