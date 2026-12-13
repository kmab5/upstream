package com.kmab.upstream.engine.kinds

import com.kmab.upstream.engine.model.NotificationActionData
import com.kmab.upstream.engine.model.Occurrence
import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.engine.registry.ActionHandler
import com.kmab.upstream.engine.registry.ConfigField
import com.kmab.upstream.engine.registry.ConfigSchema
import com.kmab.upstream.engine.registry.DescribeContext
import com.kmab.upstream.engine.registry.FieldType
import com.kmab.upstream.engine.registry.ParseResult
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

data class NotifyConfig(
    val style: String = "notification",
    val priority: String = "normal",
    val sound: Boolean = true,
    val vibrate: Boolean = true,
)

private val STYLES = listOf("notification", "alarm", "silent")
private val PRIORITIES = listOf("low", "normal", "high")

private object NotifyActionHandler : ActionHandler<NotifyConfig> {
    override val kind = "core.notify"
    override val title = "Notify"
    override val configSchema = ConfigSchema(
        listOf(
            ConfigField("style", "Style", FieldType.SELECT, options = STYLES, defaultValue = JsonPrimitive("notification")),
            ConfigField("priority", "Priority", FieldType.SELECT, options = PRIORITIES, defaultValue = JsonPrimitive("normal")),
            ConfigField("sound", "Sound", FieldType.BOOL, defaultValue = JsonPrimitive(true)),
            ConfigField("vibrate", "Vibrate", FieldType.BOOL, defaultValue = JsonPrimitive(true)),
        )
    )

    override fun parse(json: JsonObject, version: Int): ParseResult<NotifyConfig> {
        val errors = linkedMapOf<String, String>()
        val style = (json["style"] as? JsonPrimitive)?.contentOrNull ?: "notification"
        val priority = (json["priority"] as? JsonPrimitive)?.contentOrNull ?: "normal"
        val sound = (json["sound"] as? JsonPrimitive)?.booleanOrNull ?: true
        val vibrate = (json["vibrate"] as? JsonPrimitive)?.booleanOrNull ?: true
        if (style !in STYLES) errors["style"] = "Unknown style"
        if (priority !in PRIORITIES) errors["priority"] = "Unknown priority"
        return if (errors.isNotEmpty()) {
            ParseResult.Error(errors)
        } else {
            ParseResult.Ok(NotifyConfig(style, priority, sound, vibrate))
        }
    }

    override fun describe(config: NotifyConfig, ctx: DescribeContext): String {
        val capStyle = config.style.replaceFirstChar { it.uppercaseChar() }
        return "$capStyle · ${config.priority} priority"
    }

    override fun perform(config: NotifyConfig, occurrence: Occurrence, reminder: Reminder): NotificationActionData =
        NotificationActionData(
            style = config.style,
            priority = config.priority,
            sound = config.sound,
            vibrate = config.vibrate,
            title = reminder.title,
            body = reminder.notes.orEmpty(),
        )
}

fun coreActionHandlers(): List<ActionHandler<*>> = listOf(NotifyActionHandler)
