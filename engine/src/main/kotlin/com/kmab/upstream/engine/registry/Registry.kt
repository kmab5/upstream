package com.kmab.upstream.engine.registry

import com.kmab.upstream.engine.kinds.coreActionHandlers
import com.kmab.upstream.engine.kinds.coreConstraintHandlers
import com.kmab.upstream.engine.kinds.coreResponseHandlers
import com.kmab.upstream.engine.kinds.coreTemplates
import com.kmab.upstream.engine.kinds.coreTriggerHandlers
import com.kmab.upstream.engine.model.NotificationActionData
import com.kmab.upstream.engine.model.Occurrence
import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.engine.model.SignalReading
import com.kmab.upstream.engine.model.Slot
import com.kmab.upstream.engine.model.SlotEntry
import com.kmab.upstream.engine.model.Verdict
import com.kmab.upstream.engine.plugin.PluginManifest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.time.Instant
import java.time.ZoneId

enum class FieldType {
    TIME,
    TIMES,
    MINUTES,
    NUMBER,
    TEXT,
    SELECT,
    DAYS,
    BOOL,
    SOURCE,
    SIGNAL,
    DATETIME,
    PERIOD,
    TARGET,
}

data class ConfigField(
    val key: String,
    val label: String,
    val type: FieldType,
    val options: List<String> = emptyList(),
    val signalType: String? = null,
    val optional: Boolean = false,
    val defaultValue: JsonElement? = null,
)

data class ConfigSchema(val fields: List<ConfigField>)

data class DescribeContext(
    val zone: ZoneId,
    val sourceName: (String) -> String = { it },
)

data class FiringContext(
    val now: Instant,
    val zone: ZoneId,
    val reminder: Reminder,
    val occurrences: List<Occurrence>,
    val reading: (sourceId: String, signal: String) -> SignalReading?,
    val sourceName: (String) -> String = { it },
)

sealed interface ParseResult<out T> {
    val isOk: Boolean

    data class Ok<T>(val value: T) : ParseResult<T> {
        override val isOk: Boolean = true
    }

    data class Error(val errors: Map<String, String>) : ParseResult<Nothing> {
        override val isOk: Boolean = false
        val message: String get() = errors.values.joinToString("; ")
    }
}

sealed interface ValidationResult {
    val isOk: Boolean

    data object Ok : ValidationResult {
        override val isOk: Boolean = true
    }

    data class Error(val message: String) : ValidationResult {
        override val isOk: Boolean = false
    }
}

interface KindHandler<C : Any> {
    val kind: String
    val slot: Slot
    val title: String
    val configSchema: ConfigSchema
    fun parse(json: JsonObject, version: Int = 1): ParseResult<C>
    fun describe(config: C, ctx: DescribeContext): String
}

interface TriggerHandler<C : Any> : KindHandler<C> {
    override val slot: Slot get() = Slot.TRIGGER
    fun nextFireAfter(config: C, after: Instant, ctx: FiringContext): Instant? = null
    fun onReading(config: C, reading: SignalReading, previous: SignalReading?): Boolean = false
    fun holds(config: C, ctx: FiringContext): Boolean? = null
    fun durationMinutes(config: C): Long = 0L
    fun validate(config: C, now: Instant): ValidationResult = ValidationResult.Ok
}

interface ConstraintHandler<C : Any> : KindHandler<C> {
    override val slot: Slot get() = Slot.CONSTRAINT
    fun check(config: C, ctx: FiringContext): Verdict
}

interface ActionHandler<C : Any> : KindHandler<C> {
    override val slot: Slot get() = Slot.ACTION
    fun perform(config: C, occurrence: Occurrence, reminder: Reminder): NotificationActionData
}

interface ResponseHandler<C : Any> : KindHandler<C> {
    override val slot: Slot get() = Slot.RESPONSE
    fun validate(config: C, answer: JsonElement): ValidationResult
    fun quickAnswers(config: C): List<Pair<String, JsonElement>>
}

data class RegisteredKind(
    val handler: KindHandler<*>,
    val origin: String,
)

data class RegisteredTemplate(
    val reminder: Reminder,
    val origin: String,
)

class Registry {
    private val kinds = linkedMapOf<String, RegisteredKind>()
    private val registeredPlugins = mutableListOf<PluginManifest>()
    private val registeredTemplates = mutableListOf<RegisteredTemplate>()

    fun register(handler: KindHandler<*>, origin: String = "core") {
        require(handler.kind.isNotBlank()) { "Kind must not be blank" }
        require(!kinds.containsKey(handler.kind)) { "Kind already registered: ${handler.kind}" }
        kinds[handler.kind] = RegisteredKind(handler, origin)
    }

    fun registerPlugin(manifest: PluginManifest) {
        registeredPlugins += manifest
        manifest.contributes.triggers.forEach { register(it, manifest.id) }
        manifest.contributes.constraints.forEach { register(it, manifest.id) }
        manifest.contributes.actions.forEach { register(it, manifest.id) }
        manifest.contributes.responses.forEach { register(it, manifest.id) }
        manifest.contributes.templates.forEach { registeredTemplates += RegisteredTemplate(it, manifest.id) }
    }

    fun registerTemplate(reminder: Reminder, origin: String = "core") {
        registeredTemplates += RegisteredTemplate(reminder.copy(isTemplate = true), origin)
    }

    fun get(kind: String): KindHandler<*>? = kinds[kind]?.handler
    fun entry(kind: String): RegisteredKind? = kinds[kind]
    fun list(slot: Slot): List<KindHandler<*>> = kinds.values.map { it.handler }.filter { it.slot == slot }
    fun listEntries(slot: Slot): List<RegisteredKind> = kinds.values.filter { it.handler.slot == slot }
    fun all(): List<KindHandler<*>> = kinds.values.map { it.handler }

    fun parseEntry(entry: SlotEntry): ParseResult<Any> {
        val h = kinds[entry.kind]?.handler
            ?: return ParseResult.Error(mapOf("kind" to "Unknown kind \"${entry.kind}\""))
        return h.parse(entry.config, entry.configVersion)
    }

    val plugins: List<PluginManifest> get() = registeredPlugins.toList()
    fun plugin(id: String): PluginManifest? = registeredPlugins.find { it.id == id }
    val templates: List<RegisteredTemplate> get() = registeredTemplates.toList()
}

fun coreRegistry(): Registry = Registry().apply {
    coreTriggerHandlers().forEach { register(it, "core") }
    coreConstraintHandlers().forEach { register(it, "core") }
    coreActionHandlers().forEach { register(it, "core") }
    coreResponseHandlers().forEach { register(it, "core") }
    coreTemplates().forEach { registerTemplate(it, "core") }
}
