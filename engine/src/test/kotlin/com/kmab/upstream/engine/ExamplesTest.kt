package com.kmab.upstream.engine

import com.kmab.upstream.engine.model.EngineState
import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.engine.model.ReminderColor
import com.kmab.upstream.engine.model.ResponseSpec
import com.kmab.upstream.engine.model.SignalReading
import com.kmab.upstream.engine.model.SignalSpec
import com.kmab.upstream.engine.model.SignalType
import com.kmab.upstream.engine.model.SignalValue
import com.kmab.upstream.engine.model.SlotEntry
import com.kmab.upstream.engine.model.Source
import com.kmab.upstream.engine.model.Verdict
import com.kmab.upstream.engine.plugin.PluginContributions
import com.kmab.upstream.engine.plugin.PluginManifest
import com.kmab.upstream.engine.registry.ConfigField
import com.kmab.upstream.engine.registry.ConfigSchema
import com.kmab.upstream.engine.registry.ConstraintHandler
import com.kmab.upstream.engine.registry.DescribeContext
import com.kmab.upstream.engine.registry.FieldType
import com.kmab.upstream.engine.registry.FiringContext
import com.kmab.upstream.engine.registry.ParseResult
import com.kmab.upstream.engine.registry.Registry
import com.kmab.upstream.engine.registry.coreRegistry
import com.kmab.upstream.engine.time.FakeClock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private data class OnlyWhenBelowConfig(val sourceId: String, val percent: Double)

private object MockOnlyWhenBelowHandler : ConstraintHandler<OnlyWhenBelowConfig> {
    override val kind = "ai-claude.onlyWhenRemainingBelow"
    override val title = "Only when AI credit is below"
    override val configSchema = ConfigSchema(
        listOf(
            ConfigField("sourceId", "Source", FieldType.SOURCE),
            ConfigField("percent", "Below (%)", FieldType.NUMBER, defaultValue = JsonPrimitive(50)),
        )
    )

    override fun parse(json: JsonObject, version: Int): ParseResult<OnlyWhenBelowConfig> {
        val errors = linkedMapOf<String, String>()
        val sourceId = (json["sourceId"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        val percent = (json["percent"] as? JsonPrimitive)?.doubleOrNull
        if (sourceId == null) errors["sourceId"] = "Pick a source"
        if (percent == null || !percent.isFinite() || percent <= 0.0 || percent > 100.0) errors["percent"] = "1–100"
        return if (errors.isNotEmpty()) ParseResult.Error(errors) else ParseResult.Ok(OnlyWhenBelowConfig(sourceId!!, percent!!))
    }

    override fun describe(config: OnlyWhenBelowConfig, ctx: DescribeContext): String =
        "Only when ${ctx.sourceName(config.sourceId)} credit < ${config.percent.toInt()}%"

    override fun check(config: OnlyWhenBelowConfig, ctx: FiringContext): Verdict {
        val reading = ctx.reading(config.sourceId, "remaining_percent")
        val value = (reading?.value as? SignalValue.Numeric)?.value
        return if (value != null && value < config.percent) Verdict.Allow
        else Verdict.Suppress("credit is not low")
    }
}

class ExamplesTest {
    private val utc = ZoneOffset.UTC

    private fun d(h: Int, m: Int = 0, day: Int = 9): Instant =
        ZonedDateTime.of(2026, 12, day, h, m, 0, 0, utc).toInstant()

    private fun buildWorld(now: Instant = d(6)): Pair<Registry, Engine> {
        val reg = coreRegistry()
        val aiResetTemplate = Reminder(
            id = "tpl-ai-reset",
            title = "AI limit reset",
            notes = "Your usage window has reset.",
            icon = "smart_toy",
            color = ReminderColor.INDIGO,
            category = "AI",
            isTemplate = true,
            triggers = listOf(
                SlotEntry("core.signalTime", buildJsonObject { put("sourceId", "claude"); put("signal", "next_reset_at"); put("offset", 0) })
            ),
            actions = listOf(SlotEntry("core.notify")),
            response = null,
        )
        val manifest = PluginManifest(
            id = "ai-claude",
            name = "Claude usage (mock)",
            version = "0.1.0",
            signals = listOf(
                SignalSpec("remaining_percent", SignalType.VALUE, "%", "Share available"),
                SignalSpec("next_reset_at", SignalType.TIME, description = "Reset time"),
            ),
            sourceConfig = ConfigSchema(listOf(ConfigField("account", "Account", FieldType.TEXT))),
            contributes = PluginContributions(
                constraints = listOf(MockOnlyWhenBelowHandler),
                templates = listOf(aiResetTemplate),
            ),
        )
        reg.registerPlugin(manifest)

        val notifyHigh = listOf(SlotEntry("core.notify", buildJsonObject { put("priority", "high") }))
        val notifyNormal = listOf(SlotEntry("core.notify"))
        val notifyLow = listOf(SlotEntry("core.notify", buildJsonObject { put("priority", "low") }))
        val quiet = SlotEntry("core.timeWindow", buildJsonObject { put("mode", "block"); put("from", "23:00"); put("to", "09:00") })

        val reminders = listOf(
            Reminder(
                id = "r-meds-am", title = "Morning meds", notes = "2 tablets after breakfast",
                icon = "pill", color = ReminderColor.ROSE, category = "Health",
                triggers = listOf(SlotEntry("core.calendar", buildJsonObject { put("times", buildJsonArray { add(JsonPrimitive("08:00")) }) })),
                actions = notifyHigh,
                response = ResponseSpec("core.yesNo", JsonObject(emptyMap()), 1, Duration.ofMinutes(10), Duration.ofMinutes(120)),
            ),
            Reminder(
                id = "r-meds-pm", title = "Afternoon meds", notes = "1 tablet before lunch",
                icon = "pill", color = ReminderColor.ROSE, category = "Health",
                triggers = listOf(SlotEntry("core.calendar", buildJsonObject { put("times", buildJsonArray { add(JsonPrimitive("14:00")) }) })),
                actions = notifyHigh,
                response = ResponseSpec("core.yesNo", JsonObject(emptyMap()), 1, Duration.ofMinutes(10), Duration.ofMinutes(120)),
            ),
            Reminder(
                id = "r-workout", title = "Workout",
                icon = "fitness_center", color = ReminderColor.LIME, category = "Fitness",
                triggers = listOf(SlotEntry("core.calendar", buildJsonObject { put("times", buildJsonArray { add(JsonPrimitive("18:00")) }); put("duration", 45) })),
                actions = notifyNormal,
                response = ResponseSpec("core.yesNo", JsonObject(emptyMap()), 1, null, Duration.ofMinutes(60)),
            ),
            Reminder(
                id = "r-water", title = "Drink water",
                icon = "water_drop", color = ReminderColor.SKY, category = "Health",
                triggers = listOf(SlotEntry("core.interval", buildJsonObject { put("every", 120); put("from", "08:00"); put("until", "22:00") })),
                actions = notifyLow,
                response = ResponseSpec(
                    "core.measurable",
                    buildJsonObject {
                        put("unit", "glasses")
                        put("target", buildJsonObject { put("value", 8); put("per", "day") })
                        put("min", 0)
                    },
                    1,
                    null,
                    Duration.ofMinutes(60),
                ),
            ),
            Reminder(
                id = "r-ai-low", title = "AI 10% left",
                icon = "bolt", color = ReminderColor.INDIGO, category = "AI",
                triggers = listOf(SlotEntry("core.signalThreshold", buildJsonObject {
                    put("sourceId", "claude"); put("signal", "remaining_percent"); put("op", "<="); put("value", 10)
                })),
                constraints = listOf(
                    quiet,
                    SlotEntry("core.maxPerPeriod", buildJsonObject {
                        put("count", 1)
                        put("period", buildJsonObject { put("type", "signalWindow"); put("sourceId", "claude"); put("signal", "next_reset_at") })
                    }),
                ),
                actions = notifyNormal,
                response = null,
            ),
            Reminder(
                id = "r-ai-reset", title = "AI limit reset", notes = "Your usage window has reset.",
                icon = "smart_toy", color = ReminderColor.INDIGO, category = "AI",
                triggers = listOf(SlotEntry("core.signalTime", buildJsonObject { put("sourceId", "claude"); put("signal", "next_reset_at"); put("offset", 0) })),
                actions = notifyNormal,
                response = null,
            ),
        )
        val sources = listOf(Source("claude", "ai-claude", "Claude — my account", buildJsonObject { put("account", "me") }))
        val readings = listOf(
            SignalReading("claude", "remaining_percent", SignalValue.Numeric(64.0), now, now),
            SignalReading("claude", "next_reset_at", SignalValue.Timestamp(now.plus(Duration.ofMinutes(180))), now, now),
        )
        val clock = FakeClock(now, utc)
        val engine = Engine(reg, clock)
        engine.load(EngineState(reminders = reminders, sources = sources, readings = readings))
        return reg to engine
    }

    @Test
    fun `world registers the ai-claude plugin and templates`() {
        val (reg, _) = buildWorld()
        assertEquals(listOf("ai-claude"), reg.plugins.map { it.id })
        assertEquals(5, reg.templates.size) // 4 core templates + 1 ai-claude template
        assertTrue(reg.templates.any { it.origin == "ai-claude" })
    }

    @Test
    fun `all six example reminders are valid and loaded`() {
        val (_, eng) = buildWorld()
        assertEquals(6, eng.state().reminders.size)
    }

    @Test
    fun `a simulated day produces the expected firings`() {
        val (_, eng) = buildWorld()
        eng.advanceTo(d(23, 59))
        val byId = eng.state().reminders.associateBy { it.id }
        fun count(title: String) = eng.state().occurrences.count { byId[it.reminderId]?.title == title }
        assertEquals(1, count("Morning meds"))
        assertEquals(1, count("Afternoon meds"))
        assertEquals(1, count("Workout"))
        assertEquals(8, count("Drink water"))
        assertEquals(1, count("AI limit reset"))
    }

    @Test
    fun `AI 10 percent left at night is deferred to 09_00`() {
        val (_, eng) = buildWorld()
        eng.advanceTo(d(23, 59))
        eng.setReading(SignalReading("claude", "remaining_percent", SignalValue.Numeric(9.0), d(23, 59), d(23, 59)))
        val byId = eng.state().reminders.associateBy { it.id }
        val occ = eng.state().occurrences.find { byId[it.reminderId]?.title == "AI 10% left" }
        assertNotNull(occ)
        assertEquals(OccurrenceStatus.DEFERRED, occ.status)
        assertEquals(d(9, 0, 10), occ.deliverAt)
    }

    @Test
    fun `plugin-contributed constraint goes through the same registry`() {
        val (reg, _) = buildWorld()
        val entry = reg.entry("ai-claude.onlyWhenRemainingBelow")
        assertNotNull(entry)
        assertEquals("ai-claude", entry.origin)
    }
}
