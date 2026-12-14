package com.kmab.upstream.engine.plugin

import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.engine.model.SignalSpec
import com.kmab.upstream.engine.model.SignalValue
import com.kmab.upstream.engine.model.Source
import com.kmab.upstream.engine.registry.ActionHandler
import com.kmab.upstream.engine.registry.ConfigSchema
import com.kmab.upstream.engine.registry.ConstraintHandler
import com.kmab.upstream.engine.registry.KindHandler
import com.kmab.upstream.engine.registry.ResponseHandler
import com.kmab.upstream.engine.registry.TriggerHandler
import java.time.Instant

data class PluginContributions(
    val triggers: List<TriggerHandler<*>> = emptyList(),
    val constraints: List<ConstraintHandler<*>> = emptyList(),
    val actions: List<ActionHandler<*>> = emptyList(),
    val responses: List<ResponseHandler<*>> = emptyList(),
    val templates: List<Reminder> = emptyList(),
)

data class PluginManifest(
    val id: String,
    val name: String,
    val version: String,
    val icon: String = "sensors",
    val signals: List<SignalSpec>,
    val sourceConfig: ConfigSchema,
    val contributes: PluginContributions = PluginContributions(),
)

fun interface ReadingSink {
    fun put(signal: String, value: SignalValue, observedAt: Instant)
}

sealed interface RefreshPolicy {
    data class Periodic(val minutes: Long) : RefreshPolicy {
        init {
            require(minutes >= 15L) { "Periodic refresh interval must be at least 15 minutes" }
        }
    }

    data object OnWake : RefreshPolicy
    data object Broadcast : RefreshPolicy
    data class RelayPoll(val minutes: Long = 15L) : RefreshPolicy
}

sealed interface RefreshResult {
    data object Ok : RefreshResult
    data class Error(val message: String, val retryable: Boolean = true) : RefreshResult
}

data class Secrets(val values: Map<String, String> = emptyMap()) {
    operator fun get(key: String): String? = values[key]
}

interface UpstreamPlugin {
    val manifest: PluginManifest
    fun handlers(): List<KindHandler<*>> = buildList {
        addAll(manifest.contributes.triggers)
        addAll(manifest.contributes.constraints)
        addAll(manifest.contributes.actions)
        addAll(manifest.contributes.responses)
    }

    suspend fun refresh(source: Source, secrets: Secrets, sink: ReadingSink): RefreshResult
    fun refreshPolicy(source: Source): RefreshPolicy
}
