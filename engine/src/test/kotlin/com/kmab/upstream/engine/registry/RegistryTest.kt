package com.kmab.upstream.engine.registry

import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.engine.model.Slot
import com.kmab.upstream.engine.model.SlotEntry
import com.kmab.upstream.engine.plugin.PluginContributions
import com.kmab.upstream.engine.plugin.PluginManifest
import kotlinx.serialization.json.JsonObject
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class RegistryTest {
    private fun dummyHandler(kind: String, slot: Slot): KindHandler<JsonObject> =
        object : KindHandler<JsonObject> {
            override val kind: String = kind
            override val slot: Slot = slot
            override val title: String = kind
            override val configSchema: ConfigSchema = ConfigSchema(emptyList())
            override fun parse(json: JsonObject, version: Int): ParseResult<JsonObject> = ParseResult.Ok(json)
            override fun describe(config: JsonObject, ctx: DescribeContext): String = kind
        }

    @Test
    fun `register rejects duplicate kinds`() {
        val r = Registry()
        r.register(dummyHandler("core.a", Slot.TRIGGER))
        assertFailsWith<IllegalArgumentException> {
            r.register(dummyHandler("core.a", Slot.TRIGGER))
        }
    }

    @Test
    fun `list returns only the requested slot`() {
        val r = Registry()
        r.register(dummyHandler("core.a", Slot.TRIGGER))
        r.register(dummyHandler("core.b", Slot.CONSTRAINT))
        assertEquals(listOf("core.a"), r.list(Slot.TRIGGER).map { it.kind })
    }

    @Test
    fun `parseEntry reports unknown kinds`() {
        val r = Registry()
        val res = r.parseEntry(SlotEntry(kind = "nope"))
        assertFalse(res.isOk)
        val err = (res as ParseResult.Error).errors["kind"]
        assertNotNull(err)
        assertTrue(err.contains("Unknown kind"))
    }

    private fun dummyTrigger(kind: String): TriggerHandler<JsonObject> =
        object : TriggerHandler<JsonObject> {
            override val kind: String = kind
            override val title: String = kind
            override val configSchema: ConfigSchema = ConfigSchema(emptyList())
            override fun parse(json: JsonObject, version: Int): ParseResult<JsonObject> = ParseResult.Ok(json)
            override fun describe(config: JsonObject, ctx: DescribeContext): String = kind
        }

    @Test
    fun `registerPlugin registers contributed kinds and templates`() {
        val r = Registry()
        r.registerPlugin(
            PluginManifest(
                id = "p",
                name = "P",
                version = "1",
                signals = emptyList(),
                sourceConfig = ConfigSchema(emptyList()),
                contributes = PluginContributions(
                    triggers = listOf(dummyTrigger("p.t")),
                    templates = listOf(
                        Reminder(
                            id = "tp",
                            title = "T",
                            isTemplate = true,
                            triggers = listOf(SlotEntry("p.t")),
                        )
                    ),
                ),
            )
        )
        assertEquals("p", r.entry("p.t")?.origin)
        assertEquals(1, r.templates.size)
        assertEquals("p", r.templates[0].origin)
        assertEquals("p", r.plugins[0].id)
    }
}
