package com.kmab.upstream.engine

import com.kmab.upstream.engine.model.Effect
import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.engine.model.SlotEntry
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class EngineFinalTest {
    private fun d(h: Int, m: Int = 0, day: Int = 9) = EngineTestSupport.d(h, m, day)

    @Test
    fun `final C1a_ editing a trigger time after it fired keeps the reminder firing`() {
        val (eng, _) = EngineTestSupport.engineWith(
            listOf(EngineTestSupport.rem("m", listOf(EngineTestSupport.cal("08:00"))))
        )
        eng.advanceTo(d(12))
        assertTrue(eng.upsertReminder(EngineTestSupport.rem("m", listOf(EngineTestSupport.cal("10:00"))), d(12)).isOk)
        eng.advanceTo(d(11, 0, 11))
        assertEquals(
            listOf(d(8), d(10, 0, 10), d(10, 0, 11)),
            EngineTestSupport.occsOf(eng, "m").map { it.firedAt },
        )
        val next = eng.nextFire("m")
        assertNotNull(next)
        assertTrue(next.isAfter(d(11, 0, 11)))
    }

    @Test
    fun `final C1b_ disabling then re-enabling resumes and open occurrence still times out`() {
        val r = EngineTestSupport.rem("m", listOf(EngineTestSupport.cal("08:00")), response = EngineTestSupport.yesNo(timeoutMin = 120))
        val (eng, _) = EngineTestSupport.engineWith(listOf(r))
        eng.advanceTo(d(9))
        eng.upsertReminder(r.copy(enabled = false), d(9))
        eng.advanceTo(d(9, 0, 11))
        assertEquals(OccurrenceStatus.MISSED, EngineTestSupport.occsOf(eng, "m")[0].status)
        eng.upsertReminder(r.copy(enabled = true), d(9, 0, 11))
        eng.advanceTo(d(8, 30, 12))
        assertEquals(2, EngineTestSupport.occsOf(eng, "m").size)
        assertEquals(d(8, 0, 12), EngineTestSupport.occsOf(eng, "m")[1].firedAt)
    }

    @Test
    fun `final I1_ older pending is re-notified again after the newer one is answered`() {
        val (eng, _) = EngineTestSupport.engineWith(
            listOf(
                EngineTestSupport.rem(
                    "i",
                    listOf(SlotEntry("core.interval", buildJsonObject { put("every", 20); put("from", "07:00"); put("until", "07:20") })),
                    response = EngineTestSupport.yesNo(renotifyMin = 10, timeoutMin = 60),
                )
            )
        )
        eng.advanceTo(d(7, 25))
        val pend = EngineTestSupport.occsOf(eng, "i").filter { it.status == OccurrenceStatus.PENDING }
        assertEquals(2, pend.size)
        eng.answer(pend.last().id, JsonPrimitive("yes"), d(7, 25))
        val eff = eng.advanceTo(d(7, 40))
        val older = pend[pend.size - 2]
        assertTrue(eff.filterIsInstance<Effect.Update>().any { it.alertAgain && it.occurrence.id == older.id })
    }

    @Test
    fun `final I2_ removing a trigger with a deferred occurrence does not crash`() {
        val r = EngineTestSupport.rem(
            "q",
            listOf(EngineTestSupport.cal("12:00"), EngineTestSupport.cal("23:30")),
            constraints = listOf(EngineTestSupport.QUIET),
        )
        val (eng, _) = EngineTestSupport.engineWith(listOf(r))
        eng.advanceTo(d(23, 45))
        eng.upsertReminder(r.copy(triggers = listOf(r.triggers[0])), d(23, 45))
        eng.advanceTo(d(10, 0, 10))
        val o = EngineTestSupport.occsOf(eng, "q").find { it.firedAt == d(23, 30) }
        assertNotNull(o)
        assertEquals(OccurrenceStatus.SUPPRESSED, o.status)
        assertTrue(o.note.orEmpty().contains("trigger removed"))
    }

    @Test
    fun `final I3_ deleting a reminder closes its open occurrences`() {
        val (eng, _) = EngineTestSupport.engineWith(
            listOf(EngineTestSupport.rem("m", listOf(EngineTestSupport.cal("08:00")), response = EngineTestSupport.yesNo(timeoutMin = 120)))
        )
        eng.advanceTo(d(8, 5))
        eng.removeReminder("m")
        val occ = eng.state().occurrences[0]
        assertEquals(OccurrenceStatus.SUPPRESSED, occ.status)
        assertTrue(occ.note.orEmpty().contains("deleted"))
    }

    @Test
    fun `final I3b_ removing the response closes pending occurrences`() {
        val r = EngineTestSupport.rem("m", listOf(EngineTestSupport.cal("08:00")), response = EngineTestSupport.yesNo(timeoutMin = 120))
        val (eng, _) = EngineTestSupport.engineWith(listOf(r))
        eng.advanceTo(d(8, 5))
        eng.upsertReminder(r.copy(response = null), d(8, 5))
        val occ = EngineTestSupport.occsOf(eng, "m")[0]
        assertEquals(OccurrenceStatus.SUPPRESSED, occ.status)
        assertTrue(occ.note.orEmpty().contains("response removed"))
    }
}
