package com.kmab.upstream.engine.kinds

import com.kmab.upstream.engine.model.SignalReading
import com.kmab.upstream.engine.model.SignalValue
import com.kmab.upstream.engine.registry.ConfigField
import com.kmab.upstream.engine.registry.ConfigSchema
import com.kmab.upstream.engine.registry.DescribeContext
import com.kmab.upstream.engine.registry.FieldType
import com.kmab.upstream.engine.registry.FiringContext
import com.kmab.upstream.engine.registry.ParseResult
import com.kmab.upstream.engine.registry.TriggerHandler
import com.kmab.upstream.engine.registry.ValidationResult
import com.kmab.upstream.engine.time.LocalSchedule
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.time.Instant
import java.time.LocalTime

data class OnceConfig(
    val at: Instant,
    val durationMinutes: Long? = null,
)

data class CalendarConfig(
    val times: List<LocalTime>,
    val daysOfWeek: List<Int>? = null,
    val durationMinutes: Long? = null,
)

data class IntervalConfig(
    val everyMinutes: Long,
    val from: LocalTime? = null,
    val until: LocalTime? = null,
    val durationMinutes: Long? = null,
)

data class SignalThresholdConfig(
    val sourceId: String,
    val signal: String,
    val op: String,
    val value: Double,
)

data class SignalTimeConfig(
    val sourceId: String,
    val signal: String,
    val offsetMinutes: Long = 0L,
)

private val DURATION_FIELD = ConfigField(
    key = "duration",
    label = "Lasts (min)",
    type = FieldType.MINUTES,
    optional = true,
)

private fun parseDuration(json: JsonObject, errors: MutableMap<String, String>): Long? {
    val elem = json["duration"] ?: return null
    val prim = elem as? JsonPrimitive
    val v = prim?.longOrNull
    if (v == null || prim.doubleOrNull?.let { it % 1.0 != 0.0 } == true || v < 0L) {
        errors["duration"] = "Duration must be 0 or more minutes"
        return null
    }
    return v
}

private fun durationSuffix(minutes: Long?): String =
    if (minutes != null && minutes > 0L) " for ${LocalSchedule.fmtDuration(minutes)}" else ""

private object OnceTriggerHandler : TriggerHandler<OnceConfig> {
    override val kind = "core.once"
    override val title = "Once"
    override val configSchema = ConfigSchema(
        listOf(
            ConfigField("at", "At", FieldType.DATETIME),
            DURATION_FIELD,
        )
    )

    override fun parse(json: JsonObject, version: Int): ParseResult<OnceConfig> {
        val errors = linkedMapOf<String, String>()
        val atMs = (json["at"] as? JsonPrimitive)?.longOrNull
        if (atMs == null) {
            errors["at"] = "Pick a date and time"
        }
        val duration = parseDuration(json, errors)
        return if (errors.isNotEmpty()) {
            ParseResult.Error(errors)
        } else {
            ParseResult.Ok(OnceConfig(Instant.ofEpochMilli(atMs!!), duration))
        }
    }

    override fun validate(config: OnceConfig, now: Instant): ValidationResult =
        if (config.at.isAfter(now)) ValidationResult.Ok
        else ValidationResult.Error("Pick a time in the future")

    override fun describe(config: OnceConfig, ctx: DescribeContext): String =
        "Once, ${LocalSchedule.fmt(config.at, ctx.zone)}${durationSuffix(config.durationMinutes)}"

    override fun nextFireAfter(config: OnceConfig, after: Instant, ctx: FiringContext): Instant? =
        if (config.at.isAfter(after)) config.at else null

    override fun durationMinutes(config: OnceConfig): Long = config.durationMinutes ?: 0L
}

private object CalendarTriggerHandler : TriggerHandler<CalendarConfig> {
    override val kind = "core.calendar"
    override val title = "Calendar times"
    override val configSchema = ConfigSchema(
        listOf(
            ConfigField(
                key = "times",
                label = "Times",
                type = FieldType.TIMES,
                defaultValue = buildJsonArray { add(JsonPrimitive("08:00")) },
            ),
            ConfigField("daysOfWeek", "Days", FieldType.DAYS, optional = true),
            DURATION_FIELD,
        )
    )

    override fun parse(json: JsonObject, version: Int): ParseResult<CalendarConfig> {
        val errors = linkedMapOf<String, String>()
        val timesArray = json["times"] as? JsonArray
        val parsedTimes = mutableListOf<LocalTime>()
        if (timesArray == null || timesArray.isEmpty()) {
            errors["times"] = "Add at least one time"
        } else {
            var bad = false
            for (item in timesArray) {
                val hm = LocalSchedule.parseHM((item as? JsonPrimitive)?.contentOrNull)
                if (hm == null) {
                    bad = true
                    break
                }
                parsedTimes += hm
            }
            if (bad) errors["times"] = "Times must be HH:MM"
        }

        val daysElem = json["daysOfWeek"]
        val parsedDays: List<Int>? = if (daysElem == null || daysElem is kotlinx.serialization.json.JsonNull) {
            null
        } else {
            val arr = daysElem as? JsonArray
            if (arr == null || arr.isEmpty()) {
                errors["daysOfWeek"] = "Pick at least one day, or leave empty for every day"
                null
            } else {
                val list = arr.mapNotNull { (it as? JsonPrimitive)?.intOrNull }
                if (list.size != arr.size || list.any { it !in 0..6 }) {
                    errors["daysOfWeek"] = "Days must be 0–6"
                    null
                } else {
                    list
                }
            }
        }

        val duration = parseDuration(json, errors)
        return if (errors.isNotEmpty()) {
            ParseResult.Error(errors)
        } else {
            ParseResult.Ok(CalendarConfig(parsedTimes, parsedDays, duration))
        }
    }

    override fun describe(config: CalendarConfig, ctx: DescribeContext): String {
        val days = if (config.daysOfWeek.isNullOrEmpty()) {
            "Daily"
        } else {
            config.daysOfWeek.joinToString(", ") { LocalSchedule.dayName(it) }
        }
        val times = config.times.joinToString(", ") { LocalSchedule.formatHM(it) }
        return "$days at $times${durationSuffix(config.durationMinutes)}"
    }

    override fun nextFireAfter(config: CalendarConfig, after: Instant, ctx: FiringContext): Instant? {
        val sortedTimes = config.times.sorted()
        for (offset in 0L..7L) {
            val day = LocalSchedule.addDays(after, offset, ctx.zone)
            val dow = LocalSchedule.dayOfWeek(day, ctx.zone)
            if (!config.daysOfWeek.isNullOrEmpty() && dow !in config.daysOfWeek) continue
            for (time in sortedTimes) {
                val candidate = LocalSchedule.atLocal(day, time, ctx.zone)
                if (candidate.isAfter(after)) return candidate
            }
        }
        return null
    }

    override fun durationMinutes(config: CalendarConfig): Long = config.durationMinutes ?: 0L
}

private object IntervalTriggerHandler : TriggerHandler<IntervalConfig> {
    override val kind = "core.interval"
    override val title = "Every N minutes"
    override val configSchema = ConfigSchema(
        listOf(
            ConfigField("every", "Every (min)", FieldType.MINUTES, defaultValue = JsonPrimitive(60)),
            ConfigField("from", "From", FieldType.TIME, optional = true),
            ConfigField("until", "Until", FieldType.TIME, optional = true),
            DURATION_FIELD,
        )
    )

    override fun parse(json: JsonObject, version: Int): ParseResult<IntervalConfig> {
        val errors = linkedMapOf<String, String>()
        val everyPrim = json["every"] as? JsonPrimitive
        val every = everyPrim?.longOrNull
        if (every == null || everyPrim.doubleOrNull?.let { it % 1.0 != 0.0 } == true || every <= 0L) {
            errors["every"] = "Must be at least 1 minute"
        }

        val fromRaw = (json["from"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }
        val untilRaw = (json["until"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }
        val from = if (fromRaw != null) {
            LocalSchedule.parseHM(fromRaw).also { if (it == null) errors["from"] = "HH:MM" }
        } else null
        val until = if (untilRaw != null) {
            LocalSchedule.parseHM(untilRaw).also { if (it == null) errors["until"] = "HH:MM" }
        } else null

        if (from != null && until != null && from.isAfter(until)) {
            errors["until"] = "Start must be before end"
        }

        val duration = parseDuration(json, errors)
        return if (errors.isNotEmpty()) {
            ParseResult.Error(errors)
        } else {
            ParseResult.Ok(IntervalConfig(every!!, from, until, duration))
        }
    }

    override fun describe(config: IntervalConfig, ctx: DescribeContext): String {
        val win = if (config.from != null || config.until != null) {
            val f = config.from?.let { LocalSchedule.formatHM(it) } ?: "00:00"
            val u = config.until?.let { LocalSchedule.formatHM(it) } ?: "23:59"
            ", $f–$u"
        } else ""
        return "Every ${LocalSchedule.fmtDuration(config.everyMinutes)}$win${durationSuffix(config.durationMinutes)}"
    }

    override fun nextFireAfter(config: IntervalConfig, after: Instant, ctx: FiringContext): Instant? {
        val fromTime = config.from ?: LocalTime.MIDNIGHT
        val untilTime = config.until ?: LocalTime.of(23, 59)
        val stepMs = config.everyMinutes * 60_000L
        for (offset in 0L..7L) {
            val day = LocalSchedule.addDays(after, offset, ctx.zone)
            val start = LocalSchedule.atLocal(day, fromTime, ctx.zone)
            val end = LocalSchedule.atLocal(day, untilTime, ctx.zone)
            val candidate = if (after.isBefore(start)) {
                start
            } else {
                val k = ((after.toEpochMilli() - start.toEpochMilli()) / stepMs) + 1L
                start.plusMillis(k * stepMs)
            }
            if (!candidate.isAfter(end)) return candidate
        }
        return null
    }

    override fun durationMinutes(config: IntervalConfig): Long = config.durationMinutes ?: 0L
}

private val OPS: Map<String, (Double, Double) -> Boolean> = mapOf(
    "<" to { a, b -> a < b },
    "<=" to { a, b -> a <= b },
    "=" to { a, b -> a == b },
    ">=" to { a, b -> a >= b },
    ">" to { a, b -> a > b },
)

private val OP_LABELS = mapOf(
    "<" to "<",
    "<=" to "≤",
    "=" to "=",
    ">=" to "≥",
    ">" to ">",
)

private object SignalThresholdTriggerHandler : TriggerHandler<SignalThresholdConfig> {
    override val kind = "core.signalThreshold"
    override val title = "Signal crosses a value"
    override val configSchema = ConfigSchema(
        listOf(
            ConfigField("sourceId", "Source", FieldType.SOURCE),
            ConfigField("signal", "Signal", FieldType.SIGNAL, signalType = "value"),
            ConfigField("op", "When", FieldType.SELECT, options = OPS.keys.toList(), defaultValue = JsonPrimitive("<=")),
            ConfigField("value", "Value", FieldType.NUMBER, defaultValue = JsonPrimitive(10)),
        )
    )

    override fun parse(json: JsonObject, version: Int): ParseResult<SignalThresholdConfig> {
        val errors = linkedMapOf<String, String>()
        val sourceId = (json["sourceId"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        val signal = (json["signal"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        val op = (json["op"] as? JsonPrimitive)?.contentOrNull
        val value = (json["value"] as? JsonPrimitive)?.doubleOrNull
        if (sourceId == null) errors["sourceId"] = "Pick a source"
        if (signal == null) errors["signal"] = "Pick a signal"
        if (op == null || !OPS.containsKey(op)) errors["op"] = "Pick a comparison"
        if (value == null || !value.isFinite()) errors["value"] = "Enter a number"
        return if (errors.isNotEmpty()) {
            ParseResult.Error(errors)
        } else {
            ParseResult.Ok(SignalThresholdConfig(sourceId!!, signal!!, op!!, value!!))
        }
    }

    override fun describe(config: SignalThresholdConfig, ctx: DescribeContext): String {
        val vText = if (config.value % 1.0 == 0.0) config.value.toLong().toString() else config.value.toString()
        val opText = OP_LABELS[config.op] ?: config.op
        return "When ${ctx.sourceName(config.sourceId)} · ${config.signal} $opText $vText"
    }

    override fun onReading(config: SignalThresholdConfig, reading: SignalReading, previous: SignalReading?): Boolean {
        val op = OPS[config.op] ?: return false
        val currentNum = (reading.value as? SignalValue.Numeric)?.value ?: return false
        val nowHolds = op(currentNum, config.value)
        val prevNum = (previous?.value as? SignalValue.Numeric)?.value
        val before = prevNum != null && op(prevNum, config.value)
        return nowHolds && !before
    }

    override fun holds(config: SignalThresholdConfig, ctx: FiringContext): Boolean {
        val op = OPS[config.op] ?: return false
        val reading = ctx.reading(config.sourceId, config.signal) ?: return false
        val num = (reading.value as? SignalValue.Numeric)?.value ?: return false
        return op(num, config.value)
    }
}

private object SignalTimeTriggerHandler : TriggerHandler<SignalTimeConfig> {
    override val kind = "core.signalTime"
    override val title = "At a time from a signal"
    override val configSchema = ConfigSchema(
        listOf(
            ConfigField("sourceId", "Source", FieldType.SOURCE),
            ConfigField("signal", "Signal", FieldType.SIGNAL, signalType = "time"),
            ConfigField("offset", "Offset (min)", FieldType.NUMBER, optional = true, defaultValue = JsonPrimitive(0)),
        )
    )

    override fun parse(json: JsonObject, version: Int): ParseResult<SignalTimeConfig> {
        val errors = linkedMapOf<String, String>()
        val sourceId = (json["sourceId"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        val signal = (json["signal"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        val offsetElem = json["offset"]
        val offset = if (offsetElem == null || offsetElem is kotlinx.serialization.json.JsonNull) {
            0L
        } else {
            val d = (offsetElem as? JsonPrimitive)?.doubleOrNull
            if (d == null || !d.isFinite()) {
                errors["offset"] = "Enter a number"
                0L
            } else {
                d.toLong()
            }
        }
        if (sourceId == null) errors["sourceId"] = "Pick a source"
        if (signal == null) errors["signal"] = "Pick a signal"
        return if (errors.isNotEmpty()) {
            ParseResult.Error(errors)
        } else {
            ParseResult.Ok(SignalTimeConfig(sourceId!!, signal!!, offset))
        }
    }

    override fun describe(config: SignalTimeConfig, ctx: DescribeContext): String {
        val off = if (config.offsetMinutes != 0L) {
            val sign = if (config.offsetMinutes > 0L) "+" else ""
            " ($sign${config.offsetMinutes} min)"
        } else ""
        return "At ${ctx.sourceName(config.sourceId)} · ${config.signal}$off"
    }

    override fun nextFireAfter(config: SignalTimeConfig, after: Instant, ctx: FiringContext): Instant? {
        val reading = ctx.reading(config.sourceId, config.signal) ?: return null
        val ts = (reading.value as? SignalValue.Timestamp)?.value ?: return null
        val target = ts.plusSeconds(config.offsetMinutes * 60L)
        return if (target.isAfter(after)) target else null
    }
}

fun coreTriggerHandlers(): List<TriggerHandler<*>> = listOf(
    OnceTriggerHandler,
    CalendarTriggerHandler,
    IntervalTriggerHandler,
    SignalThresholdTriggerHandler,
    SignalTimeTriggerHandler,
)
