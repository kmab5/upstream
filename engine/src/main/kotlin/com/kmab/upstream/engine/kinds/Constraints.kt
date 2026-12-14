package com.kmab.upstream.engine.kinds

import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.engine.model.Verdict
import com.kmab.upstream.engine.registry.ConfigField
import com.kmab.upstream.engine.registry.ConfigSchema
import com.kmab.upstream.engine.registry.ConstraintHandler
import com.kmab.upstream.engine.registry.DescribeContext
import com.kmab.upstream.engine.registry.FieldType
import com.kmab.upstream.engine.registry.FiringContext
import com.kmab.upstream.engine.registry.ParseResult
import com.kmab.upstream.engine.time.LocalSchedule
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

enum class TimeWindowMode { BLOCK, ALLOW }

data class TimeWindowConfig(
    val mode: TimeWindowMode,
    val from: LocalTime,
    val to: LocalTime,
)

data class DaysOfWeekConfig(
    val days: List<Int>,
)

sealed interface PeriodSpec {
    data class Minutes(val minutes: Long) : PeriodSpec
    data class SignalWindow(val sourceId: String, val signal: String) : PeriodSpec
}

data class MaxPerPeriodConfig(
    val count: Int,
    val period: PeriodSpec,
)

private fun nextAt(now: Instant, targetTime: LocalTime, zone: ZoneId): Instant {
    val today = LocalSchedule.atLocal(now, targetTime, zone)
    return if (today.isAfter(now)) today else LocalSchedule.atLocal(LocalSchedule.addDays(now, 1L, zone), targetTime, zone)
}

private fun inWindow(minute: Int, fromMinute: Int, toMinute: Int): Boolean =
    if (fromMinute <= toMinute) minute in fromMinute until toMinute
    else minute >= fromMinute || minute < toMinute

private fun LocalTime.totalMinutes(): Int = hour * 60 + minute

private object TimeWindowConstraintHandler : ConstraintHandler<TimeWindowConfig> {
    override val kind = "core.timeWindow"
    override val title = "Time window"
    override val configSchema = ConfigSchema(
        listOf(
            ConfigField("mode", "Mode", FieldType.SELECT, options = listOf("block", "allow"), defaultValue = JsonPrimitive("block")),
            ConfigField("from", "From", FieldType.TIME, defaultValue = JsonPrimitive("23:00")),
            ConfigField("to", "To", FieldType.TIME, defaultValue = JsonPrimitive("09:00")),
        )
    )

    override fun parse(json: JsonObject, version: Int): ParseResult<TimeWindowConfig> {
        val errors = linkedMapOf<String, String>()
        val from = LocalSchedule.parseHM((json["from"] as? JsonPrimitive)?.contentOrNull)
        val to = LocalSchedule.parseHM((json["to"] as? JsonPrimitive)?.contentOrNull)
        if (from == null) errors["from"] = "HH:MM"
        if (to == null) errors["to"] = "HH:MM"
        if (from != null && from == to) errors["to"] = "From and To must differ"
        val modeRaw = (json["mode"] as? JsonPrimitive)?.contentOrNull
        val mode = when (modeRaw) {
            "block" -> TimeWindowMode.BLOCK
            "allow" -> TimeWindowMode.ALLOW
            else -> {
                errors["mode"] = "block or allow"
                null
            }
        }
        return if (errors.isNotEmpty()) {
            ParseResult.Error(errors)
        } else {
            ParseResult.Ok(TimeWindowConfig(mode!!, from!!, to!!))
        }
    }

    override fun describe(config: TimeWindowConfig, ctx: DescribeContext): String {
        val f = LocalSchedule.formatHM(config.from)
        val t = LocalSchedule.formatHM(config.to)
        return if (config.mode == TimeWindowMode.ALLOW) "Only between $f–$t" else "Not between $f–$t"
    }

    override fun check(config: TimeWindowConfig, ctx: FiringContext): Verdict {
        val m = LocalSchedule.minuteOfDay(ctx.now, ctx.zone)
        val inside = inWindow(m, config.from.totalMinutes(), config.to.totalMinutes())
        return when (config.mode) {
            TimeWindowMode.BLOCK -> if (inside) Verdict.DeferUntil(nextAt(ctx.now, config.to, ctx.zone)) else Verdict.Allow
            TimeWindowMode.ALLOW -> if (inside) Verdict.Allow else Verdict.DeferUntil(nextAt(ctx.now, config.from, ctx.zone))
        }
    }
}

private object DaysOfWeekConstraintHandler : ConstraintHandler<DaysOfWeekConfig> {
    override val kind = "core.daysOfWeek"
    override val title = "Days of week"
    override val configSchema = ConfigSchema(
        listOf(
            ConfigField(
                key = "days",
                label = "Days",
                type = FieldType.DAYS,
                defaultValue = buildJsonArray { listOf(1, 2, 3, 4, 5).forEach { add(JsonPrimitive(it)) } },
            )
        )
    )

    override fun parse(json: JsonObject, version: Int): ParseResult<DaysOfWeekConfig> {
        val arr = json["days"] as? JsonArray
        if (arr == null || arr.isEmpty()) return ParseResult.Error(mapOf("days" to "Pick at least one day"))
        val days = arr.mapNotNull { (it as? JsonPrimitive)?.intOrNull }
        if (days.size != arr.size || days.any { it !in 0..6 }) {
            return ParseResult.Error(mapOf("days" to "Days must be 0–6"))
        }
        return ParseResult.Ok(DaysOfWeekConfig(days))
    }

    override fun describe(config: DaysOfWeekConfig, ctx: DescribeContext): String {
        val sorted = config.days.sorted().joinToString(",")
        return when (sorted) {
            "1,2,3,4,5" -> "Mon–Fri only"
            "0,6" -> "Weekends only"
            else -> "${config.days.joinToString(", ") { LocalSchedule.dayName(it) }} only"
        }
    }

    override fun check(config: DaysOfWeekConfig, ctx: FiringContext): Verdict {
        if (LocalSchedule.dayOfWeek(ctx.now, ctx.zone) in config.days) return Verdict.Allow
        for (i in 1L..7L) {
            val day = LocalSchedule.addDays(ctx.now, i, ctx.zone)
            if (LocalSchedule.dayOfWeek(day, ctx.zone) in config.days) {
                return Verdict.DeferUntil(day)
            }
        }
        return Verdict.Suppress("no allowed day")
    }
}

private object MaxPerPeriodConstraintHandler : ConstraintHandler<MaxPerPeriodConfig> {
    override val kind = "core.maxPerPeriod"
    override val title = "At most N per period"
    override val configSchema = ConfigSchema(
        listOf(
            ConfigField("count", "At most", FieldType.NUMBER, defaultValue = JsonPrimitive(1)),
            ConfigField(
                key = "period",
                label = "Per",
                type = FieldType.PERIOD,
                defaultValue = buildJsonObject { put("type", "minutes"); put("minutes", 60) },
            ),
        )
    )

    override fun parse(json: JsonObject, version: Int): ParseResult<MaxPerPeriodConfig> {
        val errors = linkedMapOf<String, String>()
        val countPrim = json["count"] as? JsonPrimitive
        val count = countPrim?.intOrNull
        if (count == null || countPrim.doubleOrNull?.let { it % 1.0 != 0.0 } == true || count < 1) {
            errors["count"] = "At least 1"
        }

        val p = json["period"] as? JsonObject
        val pType = (p?.get("type") as? JsonPrimitive)?.contentOrNull
        val period: PeriodSpec? = when (pType) {
            "minutes" -> {
                val minsPrim = p["minutes"] as? JsonPrimitive
                val mins = minsPrim?.longOrNull
                if (mins == null || minsPrim.doubleOrNull?.let { it % 1.0 != 0.0 } == true || mins < 1L) {
                    errors["period"] = "Period must be at least 1 minute"
                    null
                } else {
                    PeriodSpec.Minutes(mins)
                }
            }
            "signalWindow" -> {
                val sId = (p["sourceId"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                val sig = (p["signal"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                if (sId == null || sig == null) {
                    errors["period"] = "Pick the source and time-signal that defines the window"
                    null
                } else {
                    PeriodSpec.SignalWindow(sId, sig)
                }
            }
            else -> {
                errors["period"] = "Pick a period"
                null
            }
        }

        return if (errors.isNotEmpty()) {
            ParseResult.Error(errors)
        } else {
            ParseResult.Ok(MaxPerPeriodConfig(count!!, period!!))
        }
    }

    override fun describe(config: MaxPerPeriodConfig, ctx: DescribeContext): String {
        val per = when (val p = config.period) {
            is PeriodSpec.SignalWindow -> if (p.signal == "next_reset_at") "reset window" else "${p.signal} window"
            is PeriodSpec.Minutes -> LocalSchedule.fmtDuration(p.minutes)
        }
        return "At most ${config.count} per $per"
    }

    override fun check(config: MaxPerPeriodConfig, ctx: FiringContext): Verdict {
        val start: Instant = when (val p = config.period) {
            is PeriodSpec.Minutes -> ctx.now.minusSeconds(p.minutes * 60L)
            is PeriodSpec.SignalWindow -> ctx.reading(p.sourceId, p.signal)?.changedAt ?: Instant.MIN
        }
        val n = ctx.occurrences.count { occ ->
            occ.status != OccurrenceStatus.SUPPRESSED &&
                occ.deliveredAt != null &&
                !occ.deliveredAt.isBefore(start)
        }
        return if (n >= config.count) {
            Verdict.Suppress("limit of ${config.count} reached")
        } else {
            Verdict.Allow
        }
    }
}

fun coreConstraintHandlers(): List<ConstraintHandler<*>> = listOf(
    TimeWindowConstraintHandler,
    DaysOfWeekConstraintHandler,
    MaxPerPeriodConstraintHandler,
)
