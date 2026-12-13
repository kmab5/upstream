package com.kmab.upstream.engine

import com.kmab.upstream.engine.model.Effect
import com.kmab.upstream.engine.model.EngineState
import com.kmab.upstream.engine.model.Occurrence
import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.engine.model.SlotEntry
import com.kmab.upstream.engine.registry.coreRegistry
import com.kmab.upstream.engine.time.FakeClock
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EngineAndroidRulesTest {
    @Test
    fun `late wake over 6 hours marks response reminder missed with phone was off note`() {
        val (eng, clock) = EngineTestSupport.engineWith(
            listOf(
                EngineTestSupport.rem(
                    "m",
                    listOf(EngineTestSupport.cal("08:00")),
                    response = EngineTestSupport.yesNo(timeoutMin = 120),
                )
            ),
            now = EngineTestSupport.d(6),
        )
        // Phone was off from 06:00 until 14:05 (> 6 hours after 08:00)
        clock.set(EngineTestSupport.d(14, 5))
        val effects = eng.advanceTo(EngineTestSupport.d(14, 5))
        val occ = EngineTestSupport.occsOf(eng, "m").single()
        assertEquals(OccurrenceStatus.MISSED, occ.status)
        assertEquals("phone was off", occ.note)
        assertEquals(0, effects.filterIsInstance<Effect.Post>().size)
    }

    @Test
    fun `late wake over 6 hours suppresses fire-and-forget reminder with phone was off note`() {
        val (eng, clock) = EngineTestSupport.engineWith(
            listOf(EngineTestSupport.rem("f", listOf(EngineTestSupport.cal("08:00")))),
            now = EngineTestSupport.d(6),
        )
        clock.set(EngineTestSupport.d(14, 5))
        val effects = eng.advanceTo(EngineTestSupport.d(14, 5))
        val occ = EngineTestSupport.occsOf(eng, "f").single()
        assertEquals(OccurrenceStatus.SUPPRESSED, occ.status)
        assertEquals("phone was off", occ.note)
        assertEquals(0, effects.filterIsInstance<Effect.Post>().size)
    }

    @Test
    fun `late wake within 6 hours fires normally`() {
        val (eng, clock) = EngineTestSupport.engineWith(
            listOf(EngineTestSupport.rem("f", listOf(EngineTestSupport.cal("08:00")))),
            now = EngineTestSupport.d(6),
        )
        clock.set(EngineTestSupport.d(12, 0)) // 4 h late
        val effects = eng.advanceTo(EngineTestSupport.d(12, 0))
        assertEquals(OccurrenceStatus.INFO, EngineTestSupport.occsOf(eng, "f").single().status)
        assertEquals(1, effects.filterIsInstance<Effect.Post>().size)
    }

    @Test
    fun `backward clock jump does not duplicate already fired occurrence`() {
        val r = EngineTestSupport.rem("m", listOf(EngineTestSupport.cal("08:00")))
        val trigKey = r.triggers.first().toString()
        val firedAt8 = EngineTestSupport.d(8)
        val clock = FakeClock(EngineTestSupport.d(7, 50), EngineTestSupport.UTC)
        val eng = Engine(coreRegistry(), clock)
        // Suppose 08:00 already fired earlier, then user manually moved the phone clock back to 07:50
        eng.load(
            EngineState(
                reminders = listOf(r),
                occurrences = listOf(
                    Occurrence(
                        id = "existing-8am",
                        reminderId = "m",
                        reminderTitle = "m",
                        triggerKey = com.kmab.upstream.engine.Engine.triggerKey(r.triggers[0]),
                        triggerIndex = 0,
                        scheduledFor = firedAt8,
                        firedAt = firedAt8,
                        deliveredAt = firedAt8,
                        status = OccurrenceStatus.INFO,
                    )
                ),
            )
        )
        eng.advanceTo(EngineTestSupport.d(8, 30))
        assertEquals(1, EngineTestSupport.occsOf(eng, "m").size)
    }

    @Test
    fun `timezone change keeps local wall-clock schedule`() {
        val utc = ZoneId.of("UTC")
        val berlin = ZoneId.of("Europe/Berlin")
        val startUtc = ZonedDateTime.of(2026, 12, 9, 6, 0, 0, 0, utc).toInstant()
        val clock = FakeClock(startUtc, utc)
        val eng = Engine(coreRegistry(), clock)
        eng.load(
            EngineState(
                reminders = listOf(EngineTestSupport.rem("m", listOf(EngineTestSupport.cal("08:00"))))
            )
        )
        assertEquals(ZonedDateTime.of(2026, 12, 9, 8, 0, 0, 0, utc).toInstant(), eng.nextWake())
        // User flies to Berlin (+01:00): 08:00 local is now 07:00Z!
        clock.zone = berlin
        assertEquals(ZonedDateTime.of(2026, 12, 9, 8, 0, 0, 0, berlin).toInstant(), eng.nextWake())
    }

    @Test
    fun `broken config emits MarkBroken without crashing valid reminders`() {
        val broken = EngineTestSupport.rem("bad", listOf(SlotEntry("unknown.kind")))
        val valid = EngineTestSupport.rem("good", listOf(EngineTestSupport.cal("08:00")))
        val (eng, _) = EngineTestSupport.engineWith(listOf(broken, valid))
        val effects = eng.advanceTo(EngineTestSupport.d(9))
        assertTrue(effects.filterIsInstance<Effect.MarkBroken>().any { it.reminderId == "bad" })
        assertEquals(1, EngineTestSupport.occsOf(eng, "good").size)
        assertEquals(0, EngineTestSupport.occsOf(eng, "bad").size)
    }

    @Test
    fun `nextWake equals minimum event across all reminders`() {
        val r1 = EngineTestSupport.rem("r1", listOf(EngineTestSupport.cal("14:00")))
        val r2 = EngineTestSupport.rem("r2", listOf(EngineTestSupport.cal("08:00")))
        val (eng, _) = EngineTestSupport.engineWith(listOf(r1, r2))
        assertEquals(EngineTestSupport.d(8), eng.nextWake())
    }
}
