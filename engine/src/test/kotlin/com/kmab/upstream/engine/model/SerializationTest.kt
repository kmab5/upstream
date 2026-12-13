package com.kmab.upstream.engine.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import kotlin.test.assertEquals

class SerializationTest {
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    @Test
    fun `Reminder round-trips r-meds-am example through JSON`() {
        val reminder = Reminder(
            id = "r-meds-am",
            title = "Morning meds",
            notes = "2 tablets after breakfast",
            icon = "pill",
            color = ReminderColor.ROSE,
            category = "Health",
            enabled = true,
            isTemplate = false,
            triggers = listOf(
                SlotEntry(
                    kind = "core.calendar",
                    config = buildJsonObject {
                        put("times", buildJsonArray { add(JsonPrimitive("08:00")) })
                    },
                )
            ),
            constraints = emptyList(),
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
                config = buildJsonObject {},
                renotifyEvery = Duration.ofMinutes(10),
                timeout = Duration.ofMinutes(120),
            ),
            createdAt = Instant.parse("2026-12-09T06:00:00Z"),
            updatedAt = Instant.parse("2026-12-09T06:00:00Z"),
        )

        val encoded = json.encodeToString(reminder)
        val decoded = json.decodeFromString<Reminder>(encoded)
        assertEquals(reminder, decoded)
    }
}
