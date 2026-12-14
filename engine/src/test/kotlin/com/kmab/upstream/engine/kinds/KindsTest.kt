package com.kmab.upstream.engine.kinds

import com.kmab.upstream.engine.model.Occurrence
import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.engine.model.SignalReading
import com.kmab.upstream.engine.model.SignalValue
import com.kmab.upstream.engine.model.SlotEntry
import com.kmab.upstream.engine.model.Verdict
import com.kmab.upstream.engine.registry.ActionHandler
import com.kmab.upstream.engine.registry.ConstraintHandler
import com.kmab.upstream.engine.registry.DescribeContext
import com.kmab.upstream.engine.registry.FiringContext
import com.kmab.upstream.engine.registry.ParseResult
import com.kmab.upstream.engine.registry.ResponseHandler
import com.kmab.upstream.engine.registry.TriggerHandler
import com.kmab.upstream.engine.registry.coreRegistry
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KindsTest {
    private val reg = coreRegistry()
    private val utc: ZoneId = ZoneOffset.UTC

    private fun d(hour: Int, minute: Int = 0, day: Int = 9): Instant =
        ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, utc).toInstant()

    private fun ctxAt(
        now: Instant,
        occurrences: List<Occurrence> = emptyList(),
        readings: Map<Pair<String, String>, SignalReading> = emptyMap(),
    ): FiringContext = FiringContext(
        now = now,
        zone = utc,
        reminder = Reminder(id = "r", title = "R", triggers = listOf(SlotEntry("core.once"))),
        occurrences = occurrences,
        reading = { s, g -> readings[s to g] },
        sourceName = { it },
    )

    @Suppress("UNCHECKED_CAST")
    private fun <C : Any> trigger(kind: String): TriggerHandler<C> = reg.get(kind) as TriggerHandler<C>

    @Suppress("UNCHECKED_CAST")
    private fun <C : Any> constraint(kind: String): ConstraintHandler<C> = reg.get(kind) as ConstraintHandler<C>

    @Suppress("UNCHECKED_CAST")
    private fun <C : Any> response(kind: String): ResponseHandler<C> = reg.get(kind) as ResponseHandler<C>

    @Suppress("UNCHECKED_CAST")
    private fun <C : Any> action(kind: String): ActionHandler<C> = reg.get(kind) as ActionHandler<C>

    @Test
    fun `calendar_ next time today, then tomorrow`() {
        val h = trigger<CalendarConfig>("core.calendar")
        val cfg = (h.parse(buildJsonObject {
            put("times", buildJsonArray { add(JsonPrimitive("08:00")); add(JsonPrimitive("14:00")) })
        }, 1) as ParseResult.Ok).value
        assertEquals(d(14), h.nextFireAfter(cfg, d(9), ctxAt(d(9))))
        assertEquals(d(8, 0, 10), h.nextFireAfter(cfg, d(15), ctxAt(d(15))))
    }

    @Test
    fun `calendar_ daysOfWeek skips to Monday`() {
        val h = trigger<CalendarConfig>("core.calendar")
        val cfg = (h.parse(buildJsonObject {
            put("times", buildJsonArray { add(JsonPrimitive("08:00")) })
            put("daysOfWeek", buildJsonArray { add(JsonPrimitive(1)) })
        }, 1) as ParseResult.Ok).value
        assertEquals(d(8, 0, 14), h.nextFireAfter(cfg, d(15), ctxAt(d(15))))
    }

    @Test
    fun `calendar_ empty times is invalid`() {
        val h = trigger<CalendarConfig>("core.calendar")
        val r = h.parse(buildJsonObject { put("times", JsonArray(emptyList())) }, 1)
        assertFalse(r.isOk)
        assertNotNull((r as ParseResult.Error).errors["times"])
    }

    @Test
    fun `interval_ steps within window, wraps to next day`() {
        val h = trigger<IntervalConfig>("core.interval")
        val cfg = (h.parse(buildJsonObject {
            put("every", 120)
            put("from", "08:00")
            put("until", "22:00")
        }, 1) as ParseResult.Ok).value
        assertEquals(d(10), h.nextFireAfter(cfg, d(8), ctxAt(d(8))))
        assertEquals(d(22), h.nextFireAfter(cfg, d(21), ctxAt(d(21))))
        assertEquals(d(8, 0, 10), h.nextFireAfter(cfg, d(22), ctxAt(d(22))))
    }

    @Test
    fun `interval_ every 0 is invalid`() {
        val h = trigger<IntervalConfig>("core.interval")
        assertFalse(h.parse(buildJsonObject { put("every", 0) }, 1).isOk)
    }

    @Test
    fun `interval_ from later than until is invalid`() {
        val h = trigger<IntervalConfig>("core.interval")
        val res = h.parse(buildJsonObject {
            put("every", 60)
            put("from", "22:00")
            put("until", "08:00")
        }, 1)
        assertFalse(res.isOk)
        assertEquals("Start must be before end", (res as ParseResult.Error).errors["until"])
    }

    @Test
    fun `once_ fires once and rejects past when validating`() {
        val h = trigger<OnceConfig>("core.once")
        val cfg = (h.parse(buildJsonObject { put("at", d(18).toEpochMilli()) }, 1) as ParseResult.Ok).value
        assertEquals(d(18), h.nextFireAfter(cfg, d(9), ctxAt(d(9))))
        assertNull(h.nextFireAfter(cfg, d(19), ctxAt(d(19))))
        assertFalse(h.validate(cfg, d(19)).isOk)
        assertTrue(h.validate(cfg, d(9)).isOk)
    }

    @Test
    fun `durationOf reads duration`() {
        val h = trigger<CalendarConfig>("core.calendar")
        val withDur = (h.parse(buildJsonObject {
            put("times", buildJsonArray { add(JsonPrimitive("18:00")) })
            put("duration", 45)
        }, 1) as ParseResult.Ok).value
        val noDur = (h.parse(buildJsonObject {
            put("times", buildJsonArray { add(JsonPrimitive("18:00")) })
        }, 1) as ParseResult.Ok).value
        assertEquals(45, h.durationMinutes(withDur))
        assertEquals(0, h.durationMinutes(noDur))
    }

    @Test
    fun `signalThreshold fires on crossing only`() {
        val h = trigger<SignalThresholdConfig>("core.signalThreshold")
        val cfg = (h.parse(buildJsonObject {
            put("sourceId", "claude")
            put("signal", "remaining_percent")
            put("op", "<=")
            put("value", 10)
        }, 1) as ParseResult.Ok).value

        val r9 = SignalReading("claude", "remaining_percent", SignalValue.Numeric(9.0), d(12), d(12))
        val r8 = SignalReading("claude", "remaining_percent", SignalValue.Numeric(8.0), d(12), d(12))
        val r5 = SignalReading("claude", "remaining_percent", SignalValue.Numeric(5.0), d(12), d(12))
        val r12 = SignalReading("claude", "remaining_percent", SignalValue.Numeric(12.0), d(11), d(11))

        assertTrue(h.onReading(cfg, r9, r12))
        assertFalse(h.onReading(cfg, r8, r9))
        assertTrue(h.onReading(cfg, r5, null))
        assertNull(h.nextFireAfter(cfg, d(9), ctxAt(d(9))))
    }

    @Test
    fun `signalThreshold requires a source`() {
        val h = trigger<SignalThresholdConfig>("core.signalThreshold")
        assertFalse(h.parse(buildJsonObject {
            put("signal", "x")
            put("op", "<=")
            put("value", 1)
        }, 1).isOk)
    }

    @Test
    fun `signalTime uses the signal value as the time`() {
        val h = trigger<SignalTimeConfig>("core.signalTime")
        val cfg = (h.parse(buildJsonObject {
            put("sourceId", "claude")
            put("signal", "next_reset_at")
            put("offset", 0)
        }, 1) as ParseResult.Ok).value
        val readings = mapOf(
            ("claude" to "next_reset_at") to SignalReading(
                sourceId = "claude",
                signal = "next_reset_at",
                value = SignalValue.Timestamp(d(14, 32)),
                observedAt = d(9),
                changedAt = d(9),
            )
        )
        assertEquals(d(14, 32), h.nextFireAfter(cfg, d(9), ctxAt(d(9), readings = readings)))
        assertNull(h.nextFireAfter(cfg, d(15), ctxAt(d(15), readings = readings)))
    }

    @Test
    fun `timeWindow block across midnight defers to window end`() {
        val h = constraint<TimeWindowConfig>("core.timeWindow")
        val cfg = (h.parse(buildJsonObject {
            put("from", "23:00")
            put("to", "09:00")
            put("mode", "block")
        }, 1) as ParseResult.Ok).value
        assertEquals(Verdict.DeferUntil(d(9)), h.check(cfg, ctxAt(d(2))))
        assertEquals(Verdict.DeferUntil(d(9, 0, 10)), h.check(cfg, ctxAt(d(23, 30))))
        assertEquals(Verdict.Allow, h.check(cfg, ctxAt(d(12))))
    }

    @Test
    fun `timeWindow allow mode defers to next window start`() {
        val h = constraint<TimeWindowConfig>("core.timeWindow")
        val cfg = (h.parse(buildJsonObject {
            put("from", "09:00")
            put("to", "17:00")
            put("mode", "allow")
        }, 1) as ParseResult.Ok).value
        assertEquals(Verdict.DeferUntil(d(9, 0, 10)), h.check(cfg, ctxAt(d(18))))
    }

    @Test
    fun `daysOfWeek defers Saturday to Monday 00_00`() {
        val h = constraint<DaysOfWeekConfig>("core.daysOfWeek")
        val cfg = (h.parse(buildJsonObject {
            put("days", buildJsonArray {
                listOf(1, 2, 3, 4, 5).forEach { add(JsonPrimitive(it)) }
            })
        }, 1) as ParseResult.Ok).value
        assertEquals(Verdict.DeferUntil(d(0, 0, 14)), h.check(cfg, ctxAt(d(10, 0, 12))))
    }

    @Test
    fun `maxPerPeriod counts delivered occurrences in a fixed period`() {
        val h = constraint<MaxPerPeriodConfig>("core.maxPerPeriod")
        val cfg = (h.parse(buildJsonObject {
            put("count", 1)
            put("period", buildJsonObject { put("type", "minutes"); put("minutes", 300) })
        }, 1) as ParseResult.Ok).value
        val now = d(12)
        val delivered = Occurrence(
            id = "o1", reminderId = "r", reminderTitle = "R", triggerKey = "k",
            scheduledFor = now.minus(Duration.ofMinutes(60)),
            firedAt = now.minus(Duration.ofMinutes(60)),
            deliveredAt = now.minus(Duration.ofMinutes(60)),
            status = OccurrenceStatus.INFO,
        )
        val suppressed = delivered.copy(id = "o2", status = OccurrenceStatus.SUPPRESSED, deliveredAt = null)
        assertTrue(h.check(cfg, ctxAt(now, occurrences = listOf(delivered))) is Verdict.Suppress)
        assertEquals(Verdict.Allow, h.check(cfg, ctxAt(now, occurrences = listOf(suppressed))))
    }

    @Test
    fun `maxPerPeriod signalWindow starts at changedAt`() {
        val h = constraint<MaxPerPeriodConfig>("core.maxPerPeriod")
        val cfg = (h.parse(buildJsonObject {
            put("count", 1)
            put("period", buildJsonObject {
                put("type", "signalWindow")
                put("sourceId", "claude")
                put("signal", "next_reset_at")
            })
        }, 1) as ParseResult.Ok).value
        val now = d(12)
        val readings = mapOf(
            ("claude" to "next_reset_at") to SignalReading(
                sourceId = "claude",
                signal = "next_reset_at",
                value = SignalValue.Timestamp(d(14)),
                observedAt = now,
                changedAt = now.minus(Duration.ofMinutes(120)),
            )
        )
        val old = Occurrence(
            id = "o1", reminderId = "r", reminderTitle = "R", triggerKey = "k",
            scheduledFor = now.minus(Duration.ofMinutes(180)),
            firedAt = now.minus(Duration.ofMinutes(180)),
            deliveredAt = now.minus(Duration.ofMinutes(180)),
            status = OccurrenceStatus.INFO,
        )
        val recent = old.copy(
            id = "o2",
            scheduledFor = now.minus(Duration.ofMinutes(60)),
            firedAt = now.minus(Duration.ofMinutes(60)),
            deliveredAt = now.minus(Duration.ofMinutes(60)),
        )
        assertEquals(Verdict.Allow, h.check(cfg, ctxAt(now, occurrences = listOf(old), readings = readings)))
        assertTrue(h.check(cfg, ctxAt(now, occurrences = listOf(old, recent), readings = readings)) is Verdict.Suppress)
    }

    @Test
    fun `yesNo validates answers`() {
        val h = response<YesNoConfig>("core.yesNo")
        val cfg = (h.parse(JsonObject(emptyMap()), 1) as ParseResult.Ok).value
        assertTrue(h.validate(cfg, JsonPrimitive("yes")).isOk)
        assertFalse(h.validate(cfg, JsonPrimitive("maybe")).isOk)
    }

    @Test
    fun `measurable validates min and target period`() {
        val h = response<MeasurableConfig>("core.measurable")
        val cfg = (h.parse(buildJsonObject {
            put("unit", "glasses")
            put("min", 0)
        }, 1) as ParseResult.Ok).value
        assertFalse(h.validate(cfg, JsonPrimitive(-1)).isOk)
        assertTrue(h.validate(cfg, JsonPrimitive(3)).isOk)

        assertTrue(h.parse(buildJsonObject {
            put("unit", "glasses")
            put("target", buildJsonObject { put("value", 8); put("per", "day") })
        }, 1).isOk)
        assertFalse(h.parse(buildJsonObject {
            put("unit", "glasses")
            put("target", buildJsonObject { put("value", 8); put("per", "week") })
        }, 1).isOk)
    }

    @Test
    fun `notify performs a notification record`() {
        val h = action<NotifyConfig>("core.notify")
        val cfg = (h.parse(buildJsonObject {
            put("style", "notification")
            put("priority", "normal")
        }, 1) as ParseResult.Ok).value
        val occ = Occurrence(
            id = "o1", reminderId = "r", reminderTitle = "Meds", triggerKey = "k",
            scheduledFor = d(8), firedAt = d(8), status = OccurrenceStatus.INFO,
        )
        val rem = Reminder(id = "r", title = "Meds", triggers = listOf(SlotEntry("core.once")))
        val n = h.perform(cfg, occ, rem)
        assertEquals("notification", n.style)
        assertEquals("Meds", n.title)
    }

    @Test
    fun `describe strings`() {
        val descCtx = DescribeContext(zone = utc, sourceName = { it })
        val cal = trigger<CalendarConfig>("core.calendar")
        val calCfg = (cal.parse(buildJsonObject {
            put("times", buildJsonArray { add(JsonPrimitive("08:00")); add(JsonPrimitive("14:00")) })
        }, 1) as ParseResult.Ok).value
        assertEquals("Daily at 08:00, 14:00", cal.describe(calCfg, descCtx))

        val intv = trigger<IntervalConfig>("core.interval")
        val intvCfg = (intv.parse(buildJsonObject {
            put("every", 120); put("from", "08:00"); put("until", "22:00")
        }, 1) as ParseResult.Ok).value
        assertEquals("Every 2 h, 08:00–22:00", intv.describe(intvCfg, descCtx))

        val tw = constraint<TimeWindowConfig>("core.timeWindow")
        val twCfg = (tw.parse(buildJsonObject {
            put("from", "23:00"); put("to", "09:00"); put("mode", "block")
        }, 1) as ParseResult.Ok).value
        assertEquals("Not between 23:00–09:00", tw.describe(twCfg, descCtx))

        val dow = constraint<DaysOfWeekConfig>("core.daysOfWeek")
        val dowCfg = (dow.parse(buildJsonObject {
            put("days", buildJsonArray { listOf(1, 2, 3, 4, 5).forEach { add(JsonPrimitive(it)) } })
        }, 1) as ParseResult.Ok).value
        assertEquals("Mon–Fri only", dow.describe(dowCfg, descCtx))
    }
}
