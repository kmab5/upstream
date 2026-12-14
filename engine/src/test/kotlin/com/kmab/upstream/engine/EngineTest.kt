package com.kmab.upstream.engine

import com.kmab.upstream.engine.model.Effect
import com.kmab.upstream.engine.model.EngineState
import com.kmab.upstream.engine.model.NotificationShape
import com.kmab.upstream.engine.model.Occurrence
import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.engine.model.ResponseSpec
import com.kmab.upstream.engine.model.SignalReading
import com.kmab.upstream.engine.model.SignalValue
import com.kmab.upstream.engine.model.SlotEntry
import com.kmab.upstream.engine.model.Source
import com.kmab.upstream.engine.registry.coreRegistry
import com.kmab.upstream.engine.time.FakeClock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

internal object EngineTestSupport {
    val UTC = ZoneOffset.UTC

    fun d(hour: Int, minute: Int = 0, day: Int = 9): Instant =
        ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, UTC).toInstant()

    val SOURCES = listOf(Source(id = "claude", pluginId = "ai-claude", name = "Claude"))
    val NOTIFY = listOf(SlotEntry("core.notify"))
    val QUIET = SlotEntry(
        "core.timeWindow",
        buildJsonObject { put("from", "23:00"); put("to", "09:00"); put("mode", "block") },
    )
    val THRESHOLD = SlotEntry(
        "core.signalThreshold",
        buildJsonObject {
            put("sourceId", "claude")
            put("signal", "remaining_percent")
            put("op", "<=")
            put("value", 10)
        },
    )

    fun yesNo(renotifyMin: Long? = null, timeoutMin: Long? = null) = ResponseSpec(
        kind = "core.yesNo",
        config = JsonObject(emptyMap()),
        renotifyEvery = renotifyMin?.let { Duration.ofMinutes(it) },
        timeout = timeoutMin?.let { Duration.ofMinutes(it) },
    )

    fun rem(
        id: String,
        triggers: List<SlotEntry>,
        constraints: List<SlotEntry> = emptyList(),
        response: ResponseSpec? = null,
        title: String = id,
        enabled: Boolean = true,
    ) = Reminder(
        id = id,
        title = title,
        enabled = enabled,
        triggers = triggers,
        constraints = constraints,
        actions = NOTIFY,
        response = response,
    )

    fun cal(vararg times: String, duration: Int? = null) = SlotEntry(
        "core.calendar",
        buildJsonObject {
            put("times", buildJsonArray { times.forEach { add(JsonPrimitive(it)) } })
            if (duration != null) put("duration", duration)
        },
    )

    fun engineWith(
        reminders: List<Reminder>,
        now: Instant = d(6),
        readings: List<SignalReading> = emptyList(),
    ): Pair<Engine, FakeClock> {
        val clock = FakeClock(now, UTC)
        val eng = Engine(coreRegistry(), clock)
        eng.load(EngineState(reminders = reminders, sources = SOURCES, readings = readings))
        return eng to clock
    }

    fun occsOf(eng: Engine, id: String): List<Occurrence> =
        eng.state().occurrences.filter { it.reminderId == id }
}

class EngineTest {
    private fun d(h: Int, m: Int = 0, day: Int = 9) = EngineTestSupport.d(h, m, day)

    @Test
    fun `fire-and-forget logs an info occurrence and one notification`() {
        val (eng, _) = EngineTestSupport.engineWith(
            listOf(EngineTestSupport.rem("a", listOf(EngineTestSupport.cal("08:00"))))
        )
        val effects = eng.advanceTo(d(9))
        assertEquals(listOf(OccurrenceStatus.INFO), EngineTestSupport.occsOf(eng, "a").map { it.status })
        assertEquals(1, effects.filterIsInstance<Effect.Post>().size)
    }

    @Test
    fun `pending re-notifies then times out as missed`() {
        val (eng, _) = EngineTestSupport.engineWith(
            listOf(
                EngineTestSupport.rem(
                    "m",
                    listOf(EngineTestSupport.cal("08:00")),
                    response = EngineTestSupport.yesNo(renotifyMin = 10, timeoutMin = 120),
                )
            )
        )
        eng.advanceTo(d(8))
        assertEquals(OccurrenceStatus.PENDING, EngineTestSupport.occsOf(eng, "m")[0].status)
        val eff30 = eng.advanceTo(d(8, 30))
        assertEquals(3, eff30.filterIsInstance<Effect.Update>().count { it.alertAgain })
        eng.advanceTo(d(10, 1))
        assertEquals(OccurrenceStatus.MISSED, EngineTestSupport.occsOf(eng, "m")[0].status)
    }

    @Test
    fun `answering stops re-notifying`() {
        val (eng, _) = EngineTestSupport.engineWith(
            listOf(
                EngineTestSupport.rem(
                    "m",
                    listOf(EngineTestSupport.cal("08:00")),
                    response = EngineTestSupport.yesNo(renotifyMin = 10, timeoutMin = 120),
                )
            )
        )
        eng.advanceTo(d(8, 5))
        val id = EngineTestSupport.occsOf(eng, "m")[0].id
        val ansRes = eng.answer(id, JsonPrimitive("yes"), d(8, 5))
        assertTrue(ansRes.isOk)
        val effLater = eng.advanceTo(d(11))
        val occ = EngineTestSupport.occsOf(eng, "m")[0]
        assertEquals(OccurrenceStatus.ANSWERED, occ.status)
        assertEquals(JsonPrimitive("yes"), occ.answer)
        assertEquals(0, effLater.filterIsInstance<Effect.Update>().count { it.alertAgain })
    }

    @Test
    fun `invalid answer is rejected and stays pending`() {
        val (eng, _) = EngineTestSupport.engineWith(
            listOf(
                EngineTestSupport.rem(
                    "m",
                    listOf(EngineTestSupport.cal("08:00")),
                    response = EngineTestSupport.yesNo(timeoutMin = 120),
                )
            )
        )
        eng.advanceTo(d(8, 5))
        val id = EngineTestSupport.occsOf(eng, "m")[0].id
        assertFalse(eng.answer(id, JsonPrimitive("maybe"), d(8, 5)).isOk)
        assertEquals(OccurrenceStatus.PENDING, EngineTestSupport.occsOf(eng, "m")[0].status)
    }

    @Test
    fun `skip marks skipped`() {
        val (eng, _) = EngineTestSupport.engineWith(
            listOf(
                EngineTestSupport.rem(
                    "m",
                    listOf(EngineTestSupport.cal("08:00")),
                    response = EngineTestSupport.yesNo(timeoutMin = 120),
                )
            )
        )
        eng.advanceTo(d(8, 5))
        assertTrue(eng.skip(EngineTestSupport.occsOf(eng, "m")[0].id, d(8, 5)).isOk)
        assertEquals(OccurrenceStatus.SKIPPED, EngineTestSupport.occsOf(eng, "m")[0].status)
    }

    @Test
    fun `duration_ active, then asked at the end, timeout from the end`() {
        val (eng, _) = EngineTestSupport.engineWith(
            listOf(
                EngineTestSupport.rem(
                    "w",
                    listOf(EngineTestSupport.cal("18:00", duration = 45)),
                    response = EngineTestSupport.yesNo(timeoutMin = 60),
                )
            )
        )
        eng.advanceTo(d(18, 10))
        assertEquals(OccurrenceStatus.ACTIVE, EngineTestSupport.occsOf(eng, "w")[0].status)
        eng.advanceTo(d(18, 45))
        val o = EngineTestSupport.occsOf(eng, "w")[0]
        assertEquals(OccurrenceStatus.PENDING, o.status)
        assertEquals(d(18, 45), o.askedAt)
        eng.advanceTo(d(19, 30))
        assertEquals(OccurrenceStatus.PENDING, EngineTestSupport.occsOf(eng, "w")[0].status)
        eng.advanceTo(d(19, 45))
        assertEquals(OccurrenceStatus.MISSED, EngineTestSupport.occsOf(eng, "w")[0].status)
    }

    @Test
    fun `review 1_ quiet hours across midnight defer to 09_00 same morning`() {
        val (eng, _) = EngineTestSupport.engineWith(
            listOf(
                EngineTestSupport.rem(
                    "q",
                    listOf(SlotEntry("core.once", buildJsonObject { put("at", d(2, 0, 10).toEpochMilli()) })),
                    constraints = listOf(EngineTestSupport.QUIET),
                )
            )
        )
        val e1 = eng.advanceTo(d(2, 0, 10))
        val o = EngineTestSupport.occsOf(eng, "q")[0]
        assertEquals(OccurrenceStatus.DEFERRED, o.status)
        assertEquals(d(9, 0, 10), o.deliverAt)
        assertEquals(0, e1.filterIsInstance<Effect.Post>().size)

        val e2 = eng.advanceTo(d(9, 0, 10))
        assertEquals(OccurrenceStatus.INFO, EngineTestSupport.occsOf(eng, "q")[0].status)
        assertEquals(1, e2.filterIsInstance<Effect.Post>().size)
    }

    @Test
    fun `review 2_ threshold fires once per crossing`() {
        val (eng, _) = EngineTestSupport.engineWith(
            listOf(EngineTestSupport.rem("t", listOf(EngineTestSupport.THRESHOLD)))
        )
        eng.advanceTo(d(12))
        for (v in listOf(12.0, 9.0, 8.0, 7.0)) {
            eng.setReading(SignalReading("claude", "remaining_percent", SignalValue.Numeric(v), d(12), d(12)))
        }
        assertEquals(1, EngineTestSupport.occsOf(eng, "t").size)
        eng.setReading(SignalReading("claude", "remaining_percent", SignalValue.Numeric(50.0), d(12), d(12)))
        eng.setReading(SignalReading("claude", "remaining_percent", SignalValue.Numeric(5.0), d(12), d(12)))
        assertEquals(2, EngineTestSupport.occsOf(eng, "t").size)
    }

    @Test
    fun `review 3_ deferred threshold alert goes stale after recovery`() {
        val (eng, _) = EngineTestSupport.engineWith(
            listOf(EngineTestSupport.rem("t", listOf(EngineTestSupport.THRESHOLD), constraints = listOf(EngineTestSupport.QUIET))),
            readings = listOf(SignalReading("claude", "remaining_percent", SignalValue.Numeric(40.0), d(6), d(6))),
        )
        eng.advanceTo(d(2, 0, 10))
        eng.setReading(SignalReading("claude", "remaining_percent", SignalValue.Numeric(8.0), d(2, 0, 10), d(2, 0, 10)))
        assertEquals(OccurrenceStatus.DEFERRED, EngineTestSupport.occsOf(eng, "t")[0].status)

        eng.advanceTo(d(5, 0, 10))
        eng.setReading(SignalReading("claude", "remaining_percent", SignalValue.Numeric(100.0), d(5, 0, 10), d(5, 0, 10)))
        val eff = eng.advanceTo(d(9, 0, 10))
        val o = EngineTestSupport.occsOf(eng, "t")[0]
        assertEquals(OccurrenceStatus.SUPPRESSED, o.status)
        assertTrue(o.note.orEmpty().contains("stale"))
        assertEquals(0, eff.filterIsInstance<Effect.Post>().size)
    }

    @Test
    fun `maxPerPeriod per signal window`() {
        val max = SlotEntry(
            "core.maxPerPeriod",
            buildJsonObject {
                put("count", 1)
                put("period", buildJsonObject {
                    put("type", "signalWindow")
                    put("sourceId", "claude")
                    put("signal", "next_reset_at")
                })
            },
        )
        val (eng, _) = EngineTestSupport.engineWith(
            listOf(EngineTestSupport.rem("t", listOf(EngineTestSupport.THRESHOLD), constraints = listOf(max))),
            readings = listOf(SignalReading("claude", "next_reset_at", SignalValue.Timestamp(d(14)), d(6), d(6))),
        )
        eng.advanceTo(d(10))
        eng.setReading(SignalReading("claude", "remaining_percent", SignalValue.Numeric(9.0), d(10), d(10)))
        eng.setReading(SignalReading("claude", "remaining_percent", SignalValue.Numeric(50.0), d(10), d(10)))
        eng.setReading(SignalReading("claude", "remaining_percent", SignalValue.Numeric(8.0), d(10), d(10)))
        assertEquals(listOf(OccurrenceStatus.INFO, OccurrenceStatus.SUPPRESSED), EngineTestSupport.occsOf(eng, "t").map { it.status })

        eng.advanceTo(d(11))
        eng.setReading(SignalReading("claude", "next_reset_at", SignalValue.Timestamp(d(16)), d(11), d(11)))
        eng.setReading(SignalReading("claude", "remaining_percent", SignalValue.Numeric(50.0), d(11), d(11)))
        eng.setReading(SignalReading("claude", "remaining_percent", SignalValue.Numeric(7.0), d(11), d(11)))
        assertEquals(
            listOf(OccurrenceStatus.INFO, OccurrenceStatus.SUPPRESSED, OccurrenceStatus.INFO),
            EngineTestSupport.occsOf(eng, "t").map { it.status },
        )
    }

    @Test
    fun `signalTime follows a changed signal`() {
        val (eng, _) = EngineTestSupport.engineWith(
            listOf(
                EngineTestSupport.rem(
                    "r",
                    listOf(SlotEntry("core.signalTime", buildJsonObject { put("sourceId", "claude"); put("signal", "next_reset_at") })),
                )
            ),
            readings = listOf(SignalReading("claude", "next_reset_at", SignalValue.Timestamp(d(14, 32)), d(6), d(6))),
        )
        eng.advanceTo(d(15))
        assertEquals(listOf(d(14, 32)), EngineTestSupport.occsOf(eng, "r").map { it.firedAt })
        eng.setReading(SignalReading("claude", "next_reset_at", SignalValue.Timestamp(d(19, 32)), d(15), d(15)))
        eng.advanceTo(d(20))
        assertEquals(listOf(d(14, 32), d(19, 32)), EngineTestSupport.occsOf(eng, "r").map { it.firedAt })
    }

    @Test
    fun `review 4_ overlapping pending - only newest re-notifies, older still times out`() {
        val (eng, _) = EngineTestSupport.engineWith(
            listOf(
                EngineTestSupport.rem(
                    "i",
                    listOf(SlotEntry("core.interval", buildJsonObject { put("every", 60); put("from", "08:00") })),
                    response = EngineTestSupport.yesNo(renotifyMin = 15, timeoutMin = 90),
                )
            )
        )
        val eff = eng.advanceTo(d(9, 15))
        val occs = EngineTestSupport.occsOf(eng, "i")
        assertEquals(2, occs.size)
        val (first, second) = occs
        assertEquals(OccurrenceStatus.PENDING, first.status)
        assertEquals(OccurrenceStatus.PENDING, second.status)
        val renotifiesAfterSecond = eff.filterIsInstance<Effect.Update>()
            .filter { it.alertAgain && (it.occurrence.lastNotifiedAt ?: Instant.MIN) > d(9) }
        assertTrue(renotifiesAfterSecond.isNotEmpty())
        assertTrue(renotifiesAfterSecond.all { it.occurrence.id == second.id })

        eng.advanceTo(d(9, 30))
        assertEquals(OccurrenceStatus.MISSED, EngineTestSupport.occsOf(eng, "i")[0].status)
    }

    @Test
    fun `upsertReminder rejects invalid configs`() {
        val (eng, _) = EngineTestSupport.engineWith(emptyList())
        val bad = EngineTestSupport.rem("bad", listOf(SlotEntry("core.interval", buildJsonObject { put("every", 0) })))
        val res = eng.upsertReminder(bad, d(6))
        assertFalse(res.isOk)
        assertEquals(0, eng.state().reminders.size)
    }

    @Test
    fun `upsertReminder accepts and schedules a valid reminder`() {
        val (eng, _) = EngineTestSupport.engineWith(emptyList())
        val res = eng.upsertReminder(EngineTestSupport.rem("ok", listOf(EngineTestSupport.cal("08:00"))), d(6))
        assertTrue(res.isOk)
        eng.advanceTo(d(9))
        assertEquals(1, EngineTestSupport.occsOf(eng, "ok").size)
    }

    @Test
    fun `nextWake returns the time of the next pending event`() {
        val (eng, _) = EngineTestSupport.engineWith(
            listOf(EngineTestSupport.rem("a", listOf(EngineTestSupport.cal("08:00", "14:00"))))
        )
        assertEquals(d(8), eng.nextWake())
        eng.advanceTo(d(8))
        assertEquals(d(14), eng.nextWake())
    }

    @Test
    fun `sendNow delivers deferred occurrence immediately and rejects non-deferred`() {
        val (eng, _) = EngineTestSupport.engineWith(
            listOf(
                EngineTestSupport.rem(
                    "q",
                    listOf(SlotEntry("core.once", buildJsonObject { put("at", d(2, 0, 10).toEpochMilli()) })),
                    constraints = listOf(EngineTestSupport.QUIET),
                    response = EngineTestSupport.yesNo(timeoutMin = 120),
                )
            )
        )
        eng.advanceTo(d(2, 0, 10))
        val occ = EngineTestSupport.occsOf(eng, "q")[0]
        assertEquals(OccurrenceStatus.DEFERRED, occ.status)

        val res = eng.sendNow(occ.id, d(2, 5, 10))
        assertTrue(res.isOk)
        val effs = (res as com.kmab.upstream.engine.registry.ParseResult.Ok).value
        assertEquals(1, effs.filterIsInstance<Effect.Post>().size)
        assertEquals(1, effs.filterIsInstance<Effect.Persist>().size)
        val updated = EngineTestSupport.occsOf(eng, "q")[0]
        assertEquals(OccurrenceStatus.PENDING, updated.status)
        assertEquals(d(2, 5, 10), updated.deliveredAt)

        assertFalse(eng.sendNow(occ.id, d(2, 6, 10)).isOk)
    }

    @Test
    fun `endEarly asks active occurrence immediately and emits alertAgain update`() {
        val (eng, _) = EngineTestSupport.engineWith(
            listOf(
                EngineTestSupport.rem(
                    "w",
                    listOf(EngineTestSupport.cal("18:00", duration = 45)),
                    response = EngineTestSupport.yesNo(timeoutMin = 60),
                )
            )
        )
        eng.advanceTo(d(18, 10))
        val occ = EngineTestSupport.occsOf(eng, "w")[0]
        assertEquals(OccurrenceStatus.ACTIVE, occ.status)

        val res = eng.endEarly(occ.id, d(18, 15))
        assertTrue(res.isOk)
        val effs = (res as com.kmab.upstream.engine.registry.ParseResult.Ok).value
        val updates = effs.filterIsInstance<Effect.Update>()
        assertEquals(1, updates.size)
        assertTrue(updates[0].alertAgain)
        assertEquals(1, effs.filterIsInstance<Effect.Persist>().size)

        val updated = EngineTestSupport.occsOf(eng, "w")[0]
        assertEquals(OccurrenceStatus.PENDING, updated.status)
        assertEquals(d(18, 15), updated.askedAt)

        assertFalse(eng.endEarly(occ.id, d(18, 16)).isOk)
    }

    @Test
    fun `load persists initial cursors so reloaded engine fires at next trigger`() {
        val r = EngineTestSupport.rem("c1", listOf(EngineTestSupport.cal("08:00")))
        val (eng1, clock1) = EngineTestSupport.engineWith(listOf(r), now = d(6, 0))
        val initEffects = eng1.advanceTo(clock1.now())
        val persistedCursors = initEffects.filterIsInstance<Effect.Persist>().flatMap { it.cursors }
        assertEquals(1, persistedCursors.size)
        assertEquals(d(6, 0), persistedCursors[0].lastProcessedAt)

        val clock2 = FakeClock(d(8, 0), EngineTestSupport.UTC)
        val eng2 = Engine(coreRegistry(), clock2)
        eng2.load(EngineState(reminders = listOf(r), cursors = persistedCursors))
        val fireEffects = eng2.advanceTo(clock2.now())
        assertEquals(1, fireEffects.filterIsInstance<Effect.Post>().size)
        assertEquals(1, EngineTestSupport.occsOf(eng2, "c1").size)
    }

    @Test
    fun `reloaded engine waking 10 minutes late still fires missed trigger`() {
        val r = EngineTestSupport.rem("w", listOf(EngineTestSupport.cal("18:00", duration = 45)), response = EngineTestSupport.yesNo(timeoutMin = 60))
        val (eng1, clock1) = EngineTestSupport.engineWith(listOf(r), now = d(6, 0))
        val persistedCursors = eng1.advanceTo(clock1.now()).filterIsInstance<Effect.Persist>().flatMap { it.cursors }

        val clock2 = FakeClock(d(18, 10), EngineTestSupport.UTC)
        val eng2 = Engine(coreRegistry(), clock2)
        eng2.load(EngineState(reminders = listOf(r), cursors = persistedCursors))
        val effects = eng2.advanceTo(clock2.now())
        assertEquals(1, effects.filterIsInstance<Effect.Post>().size)
        val occ = EngineTestSupport.occsOf(eng2, "w").single()
        assertEquals(OccurrenceStatus.ACTIVE, occ.status)
        assertEquals(d(18, 0), occ.scheduledFor)
    }
}
