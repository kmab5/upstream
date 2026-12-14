package com.kmab.upstream.engine.kinds

import com.kmab.upstream.engine.registry.ConfigField
import com.kmab.upstream.engine.registry.ConfigSchema
import com.kmab.upstream.engine.registry.DescribeContext
import com.kmab.upstream.engine.registry.FieldType
import com.kmab.upstream.engine.registry.ParseResult
import com.kmab.upstream.engine.registry.ResponseHandler
import com.kmab.upstream.engine.registry.ValidationResult
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

data class YesNoConfig(
    val yesLabel: String = "Done",
    val noLabel: String = "Skip",
)

enum class TargetPer { OCCURRENCE, DAY }

data class MeasurableTarget(
    val value: Double,
    val per: TargetPer,
)

data class MeasurableConfig(
    val unit: String = "times",
    val step: Double = 1.0,
    val quickAnswers: List<Double> = emptyList(),
    val target: MeasurableTarget? = null,
    val min: Double? = null,
    val max: Double? = null,
)

private object YesNoResponseHandler : ResponseHandler<YesNoConfig> {
    override val kind = "core.yesNo"
    override val title = "Yes / No"
    override val configSchema = ConfigSchema(
        listOf(
            ConfigField("yesLabel", "Yes button", FieldType.TEXT, optional = true, defaultValue = JsonPrimitive("Done")),
            ConfigField("noLabel", "No button", FieldType.TEXT, optional = true, defaultValue = JsonPrimitive("Skip")),
        )
    )

    override fun parse(json: JsonObject, version: Int): ParseResult<YesNoConfig> {
        val yes = (json["yesLabel"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: "Done"
        val no = (json["noLabel"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: "Skip"
        return ParseResult.Ok(YesNoConfig(yes, no))
    }

    override fun describe(config: YesNoConfig, ctx: DescribeContext): String = "Yes / No"

    override fun validate(config: YesNoConfig, answer: JsonElement): ValidationResult {
        val str = (answer as? JsonPrimitive)?.takeIf { it.isString }?.content
        return if (str == "yes" || str == "no") ValidationResult.Ok
        else ValidationResult.Error("Answer yes or no")
    }

    override fun quickAnswers(config: YesNoConfig): List<Pair<String, JsonElement>> = listOf(
        config.yesLabel to JsonPrimitive("yes"),
        config.noLabel to JsonPrimitive("no"),
    )
}

private fun formatNum(v: Double): String =
    if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

private object MeasurableResponseHandler : ResponseHandler<MeasurableConfig> {
    override val kind = "core.measurable"
    override val title = "Measurable"
    override val configSchema = ConfigSchema(
        listOf(
            ConfigField("unit", "Unit", FieldType.TEXT, defaultValue = JsonPrimitive("times")),
            ConfigField("step", "Step", FieldType.NUMBER, optional = true, defaultValue = JsonPrimitive(1)),
            ConfigField("quickAnswers", "Quick answers", FieldType.TEXT, optional = true, defaultValue = buildJsonArray { add(JsonPrimitive(1)) }),
            ConfigField("target", "Target", FieldType.TARGET, optional = true),
            ConfigField("min", "Min", FieldType.NUMBER, optional = true),
            ConfigField("max", "Max", FieldType.NUMBER, optional = true),
        )
    )

    override fun parse(json: JsonObject, version: Int): ParseResult<MeasurableConfig> {
        val errors = linkedMapOf<String, String>()
        val unit = (json["unit"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        if (unit.isEmpty()) errors["unit"] = "Enter a unit"

        val stepElem = json["step"]
        val step = if (stepElem == null || stepElem is kotlinx.serialization.json.JsonNull) {
            1.0
        } else {
            val s = (stepElem as? JsonPrimitive)?.doubleOrNull
            if (s == null || !s.isFinite() || s <= 0.0) {
                errors["step"] = "Step must be above 0"
                1.0
            } else s
        }

        val quick = (json["quickAnswers"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.doubleOrNull?.takeIf { d -> d.isFinite() && d > 0.0 } }
            ?: emptyList()

        val targetObj = json["target"] as? JsonObject
        val target = if (targetObj != null) {
            val tv = (targetObj["value"] as? JsonPrimitive)?.doubleOrNull
            val perStr = (targetObj["per"] as? JsonPrimitive)?.contentOrNull
            if (tv == null || !tv.isFinite() || tv <= 0.0) {
                errors["target"] = "Target must be above 0"
                null
            } else when (perStr) {
                "occurrence" -> MeasurableTarget(tv, TargetPer.OCCURRENCE)
                "day" -> MeasurableTarget(tv, TargetPer.DAY)
                else -> {
                    errors["target"] = "Target is per occurrence or per day"
                    null
                }
            }
        } else null

        val min = (json["min"] as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() }
        val max = (json["max"] as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() }
        if (min != null && max != null && min > max) {
            errors["max"] = "Max must be ≥ min"
        }

        return if (errors.isNotEmpty()) {
            ParseResult.Error(errors)
        } else {
            ParseResult.Ok(MeasurableConfig(unit, step, quick, target, min, max))
        }
    }

    override fun describe(config: MeasurableConfig, ctx: DescribeContext): String {
        val t = config.target?.let { ", target ${formatNum(it.value)} per ${it.per.name.lowercase()}" }.orEmpty()
        return "Measurable (${config.unit}$t)"
    }

    override fun validate(config: MeasurableConfig, answer: JsonElement): ValidationResult {
        val prim = answer as? JsonPrimitive
        val num = if (prim != null && !prim.isString) prim.doubleOrNull else null
        if (num == null || !num.isFinite()) return ValidationResult.Error("Enter a number")
        if (config.min != null && num < config.min) return ValidationResult.Error("At least ${formatNum(config.min)}")
        if (config.max != null && num > config.max) return ValidationResult.Error("At most ${formatNum(config.max)}")
        return ValidationResult.Ok
    }

    override fun quickAnswers(config: MeasurableConfig): List<Pair<String, JsonElement>> {
        if (config.quickAnswers.isNotEmpty()) {
            return config.quickAnswers.map { v -> "+${formatNum(v)}" to JsonPrimitive(v) }
        }
        val v = if (config.target?.per == TargetPer.OCCURRENCE) config.target.value else 1.0
        return listOf("${formatNum(v)} ${config.unit}" to JsonPrimitive(v))
    }
}

fun coreResponseHandlers(): List<ResponseHandler<*>> = listOf(
    YesNoResponseHandler,
    MeasurableResponseHandler,
)
