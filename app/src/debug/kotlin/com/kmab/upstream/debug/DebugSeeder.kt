package com.kmab.upstream.debug

import com.kmab.upstream.data.db.UpstreamDatabase
import com.kmab.upstream.data.db.toEntity
import com.kmab.upstream.data.repo.EngineStateStore
import com.kmab.upstream.engine.Engine
import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.engine.model.ReminderColor
import com.kmab.upstream.engine.model.ResponseSpec
import com.kmab.upstream.engine.model.SignalReading
import com.kmab.upstream.engine.model.SignalValue
import com.kmab.upstream.engine.model.SlotEntry
import com.kmab.upstream.engine.model.Source
import com.kmab.upstream.engine.registry.Registry
import com.kmab.upstream.engine.time.FakeClock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

object DebugSeeder {
    fun seedStart(zone: ZoneId): Instant =
        ZonedDateTime.of(2026, 12, 9, 6, 0, 0, 0, zone).toInstant()

    fun defaultNow(zone: ZoneId): Instant =
        ZonedDateTime.of(2026, 12, 9, 10, 24, 0, 0, zone).toInstant()

    fun exampleSources(): List<Source> = listOf(
        Source(
            id = "claude",
            pluginId = "ai-claude",
            name = "Claude — my account",
            config = buildJsonObject { put("account", "me") },
            enabled = true,
        )
    )

    fun exampleReadings(start: Instant): List<SignalReading> = listOf(
        SignalReading(
            sourceId = "claude",
            signal = "remaining_percent",
            value = SignalValue.Numeric(64.0),
            observedAt = start,
            changedAt = start,
        ),
        SignalReading(
            sourceId = "claude",
            signal = "next_reset_at",
            value = SignalValue.Timestamp(start.plus(Duration.ofMinutes(444))), // 13:24 from 06:00
            observedAt = start,
            changedAt = start,
        ),
    )

    fun exampleReminders(start: Instant): List<Reminder> {
        val notifyHigh = listOf(SlotEntry("core.notify", buildJsonObject { put("priority", "high") }))
        val notifyNormal = listOf(SlotEntry("core.notify"))
        val notifyLow = listOf(SlotEntry("core.notify", buildJsonObject { put("priority", "low") }))
        val quiet = SlotEntry(
            "core.timeWindow",
            buildJsonObject { put("mode", "block"); put("from", "23:00"); put("to", "09:00") },
        )

        return listOf(
            Reminder(
                id = "r-meds-am",
                title = "Morning meds",
                notes = "2 tablets after breakfast",
                icon = "pill",
                color = ReminderColor.ROSE,
                category = "Health",
                triggers = listOf(
                    SlotEntry("core.calendar", buildJsonObject { put("times", buildJsonArray { add(JsonPrimitive("08:00")) }) })
                ),
                actions = notifyHigh,
                response = ResponseSpec(
                    kind = "core.yesNo",
                    config = buildJsonObject { put("yesLabel", "Taken"); put("noLabel", "Skip") },
                    renotifyEvery = Duration.ofMinutes(10),
                    timeout = Duration.ofMinutes(180),
                ),
                createdAt = start,
                updatedAt = start,
            ),
            Reminder(
                id = "r-meds-pm",
                title = "Afternoon meds",
                notes = "1 tablet before lunch",
                icon = "pill",
                color = ReminderColor.ROSE,
                category = "Health",
                triggers = listOf(
                    SlotEntry("core.calendar", buildJsonObject { put("times", buildJsonArray { add(JsonPrimitive("14:00")) }) })
                ),
                actions = notifyHigh,
                response = ResponseSpec(
                    kind = "core.yesNo",
                    config = buildJsonObject { put("yesLabel", "Taken"); put("noLabel", "Skip") },
                    renotifyEvery = Duration.ofMinutes(10),
                    timeout = Duration.ofMinutes(180),
                ),
                createdAt = start,
                updatedAt = start,
            ),
            Reminder(
                id = "r-workout",
                title = "Workout",
                icon = "fitness_center",
                color = ReminderColor.LIME,
                category = "Fitness",
                triggers = listOf(
                    SlotEntry(
                        "core.calendar",
                        buildJsonObject {
                            put("times", buildJsonArray { add(JsonPrimitive("18:00")) })
                            put("duration", 45)
                        },
                    )
                ),
                actions = notifyNormal,
                response = ResponseSpec(
                    kind = "core.yesNo",
                    config = buildJsonObject { put("yesLabel", "Done"); put("noLabel", "Skip") },
                    timeout = Duration.ofMinutes(60),
                ),
                createdAt = start,
                updatedAt = start,
            ),
            Reminder(
                id = "r-water",
                title = "Drink water",
                icon = "water_drop",
                color = ReminderColor.SKY,
                category = "Health",
                triggers = listOf(
                    SlotEntry(
                        "core.interval",
                        buildJsonObject { put("every", 120); put("from", "08:00"); put("until", "22:00") },
                    )
                ),
                actions = notifyLow,
                response = ResponseSpec(
                    kind = "core.measurable",
                    config = buildJsonObject {
                        put("unit", "glasses")
                        put("step", 1)
                        put("quickAnswers", buildJsonArray { add(JsonPrimitive(1)); add(JsonPrimitive(2)) })
                        put("target", buildJsonObject { put("value", 8); put("per", "day") })
                        put("min", 0)
                    },
                    timeout = Duration.ofMinutes(60),
                ),
                createdAt = start,
                updatedAt = start,
            ),
            Reminder(
                id = "r-ai-low",
                title = "AI 10% left",
                icon = "bolt",
                color = ReminderColor.INDIGO,
                category = "AI",
                triggers = listOf(
                    SlotEntry(
                        "core.signalThreshold",
                        buildJsonObject {
                            put("sourceId", "claude")
                            put("signal", "remaining_percent")
                            put("op", "<=")
                            put("value", 10)
                        },
                    )
                ),
                constraints = listOf(
                    quiet,
                    SlotEntry(
                        "core.maxPerPeriod",
                        buildJsonObject {
                            put("count", 1)
                            put(
                                "period",
                                buildJsonObject {
                                    put("type", "signalWindow")
                                    put("sourceId", "claude")
                                    put("signal", "next_reset_at")
                                },
                            )
                        },
                    ),
                ),
                actions = notifyNormal,
                response = null,
                createdAt = start,
                updatedAt = start,
            ),
            Reminder(
                id = "r-ai-reset",
                title = "AI limit reset",
                notes = "Your usage window has reset.",
                icon = "smart_toy",
                color = ReminderColor.INDIGO,
                category = "AI",
                triggers = listOf(
                    SlotEntry(
                        "core.signalTime",
                        buildJsonObject {
                            put("sourceId", "claude")
                            put("signal", "next_reset_at")
                            put("offset", 0)
                        },
                    )
                ),
                actions = notifyNormal,
                response = null,
                createdAt = start,
                updatedAt = start,
            ),
        )
    }

    suspend fun seed(db: UpstreamDatabase, stateStore: EngineStateStore, registry: Registry, clock: FakeClock) {
        val zone = clock.zone
        val start = seedStart(zone)
        val target = defaultNow(zone)
        clock.set(start)

        db.reminderDao().deleteAll()
        db.occurrenceDao().deleteAll()
        db.triggerCursorDao().deleteAll()
        db.sourceDao().deleteAll()
        db.signalReadingDao().deleteAll()

        val reminders = exampleReminders(start)
        val sources = exampleSources()
        val readings = exampleReadings(start)

        db.reminderDao().upsertAll(reminders.map { it.toEntity() })
        db.sourceDao().upsertAll(sources.map { it.toEntity() })
        db.signalReadingDao().upsertAll(readings.map { it.toEntity() })

        val engine = Engine(registry, clock)
        engine.load(stateStore.loadEngineState())
        val ansAt = start.plus(Duration.ofMinutes(132)) // 08:12
        val eff1 = engine.advanceTo(ansAt)
        stateStore.applyEffects(eff1, ansAt)

        // Answer the 08:00 Drink water occurrence with 2 glasses so Downstream has a settled row on launch
        val water8 = engine.state().occurrences.firstOrNull { it.reminderId == "r-water" }
        if (water8 != null) {
            val res = engine.answer(water8.id, JsonPrimitive(2), ansAt)
            if (res is com.kmab.upstream.engine.registry.ParseResult.Ok) {
                stateStore.applyEffects(res.value, ansAt)
            }
        }
        val eff2 = engine.advanceTo(target)
        stateStore.applyEffects(eff2, target)
        clock.set(target)
    }
}
