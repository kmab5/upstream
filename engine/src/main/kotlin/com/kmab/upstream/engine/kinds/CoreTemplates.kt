package com.kmab.upstream.engine.kinds

import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.engine.model.ReminderColor
import com.kmab.upstream.engine.model.ResponseSpec
import com.kmab.upstream.engine.model.SlotEntry
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Duration

fun coreTemplates(): List<Reminder> = listOf(
    Reminder(
        id = "tpl-meds",
        title = "Medication",
        icon = "pill",
        color = ReminderColor.ROSE,
        category = "Health",
        isTemplate = true,
        triggers = listOf(
            SlotEntry(
                kind = "core.calendar",
                config = buildJsonObject {
                    put("times", buildJsonArray { add(JsonPrimitive("08:00")) })
                },
            )
        ),
        actions = listOf(
            SlotEntry(
                kind = "core.notify",
                config = buildJsonObject {
                    put("style", "notification")
                    put("priority", "high")
                    put("sound", true)
                    put("vibrate", true)
                },
            )
        ),
        response = ResponseSpec(
            kind = "core.yesNo",
            config = buildJsonObject {
                put("yesLabel", "Taken")
                put("noLabel", "Skip")
            },
            renotifyEvery = Duration.ofMinutes(10),
            timeout = Duration.ofMinutes(120),
        ),
    ),
    Reminder(
        id = "tpl-workout",
        title = "Workout",
        icon = "fitness_center",
        color = ReminderColor.LIME,
        category = "Fitness",
        isTemplate = true,
        triggers = listOf(
            SlotEntry(
                kind = "core.calendar",
                config = buildJsonObject {
                    put("times", buildJsonArray { add(JsonPrimitive("18:00")) })
                    put("duration", 45)
                },
            )
        ),
        actions = listOf(SlotEntry(kind = "core.notify")),
        response = ResponseSpec(
            kind = "core.yesNo",
            config = buildJsonObject {
                put("yesLabel", "Done")
                put("noLabel", "Skip")
            },
            timeout = Duration.ofMinutes(60),
        ),
    ),
    Reminder(
        id = "tpl-water",
        title = "Drink water",
        icon = "water_drop",
        color = ReminderColor.SKY,
        category = "Health",
        isTemplate = true,
        triggers = listOf(
            SlotEntry(
                kind = "core.interval",
                config = buildJsonObject {
                    put("every", 120)
                    put("from", "08:00")
                    put("until", "22:00")
                },
            )
        ),
        actions = listOf(
            SlotEntry(
                kind = "core.notify",
                config = buildJsonObject {
                    put("style", "notification")
                    put("priority", "low")
                    put("sound", true)
                    put("vibrate", true)
                },
            )
        ),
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
    ),
    Reminder(
        id = "tpl-once",
        title = "One-off",
        icon = "event",
        color = ReminderColor.ORCHID,
        isTemplate = true,
        triggers = listOf(
            SlotEntry(
                kind = "core.once",
                config = buildJsonObject {},
            )
        ),
        actions = listOf(SlotEntry(kind = "core.notify")),
        response = null,
    ),
)
