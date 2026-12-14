package com.kmab.upstream.engine.time

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object LocalSchedule {
    private val HM_REGEX = Regex("""^(\d{2}):(\d{2})$""")
    private val FMT = DateTimeFormatter.ofPattern("EEE dd MMM HH:mm", Locale.ENGLISH)
    private val DAY_NAMES = arrayOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

    fun parseHM(s: String?): LocalTime? {
        if (s == null) return null
        val m = HM_REGEX.matchEntire(s) ?: return null
        val h = m.groupValues[1].toInt()
        val min = m.groupValues[2].toInt()
        if (h !in 0..23 || min !in 0..59) return null
        return LocalTime.of(h, min)
    }

    fun formatHM(time: LocalTime): String =
        "%02d:%02d".format(Locale.ENGLISH, time.hour, time.minute)

    /**
     * Resolves (date, time) in [zone] using spec §4.2 DST rules:
     * - Spring-forward gap: first valid instant after the gap (e.g. 02:30 -> 03:00).
     * - Fall-back overlap: earlier offset (fires once on the first occurrence).
     */
    fun resolveLocal(date: LocalDate, time: LocalTime, zone: ZoneId): ZonedDateTime {
        val ldt = LocalDateTime.of(date, time)
        val transition = zone.rules.getTransition(ldt)
        if (transition != null && transition.isGap) {
            return transition.dateTimeAfter.atZone(zone)
        }
        return ldt.atZone(zone).withEarlierOffsetAtOverlap()
    }

    fun nextLocal(at: LocalTime, onOrAfter: ZonedDateTime): ZonedDateTime {
        val todayCandidate = resolveLocal(onOrAfter.toLocalDate(), at, onOrAfter.zone)
        if (!todayCandidate.toInstant().isBefore(onOrAfter.toInstant())) {
            return todayCandidate
        }
        return resolveLocal(onOrAfter.toLocalDate().plusDays(1), at, onOrAfter.zone)
    }

    fun startOfDay(instant: Instant, zone: ZoneId): Instant =
        instant.atZone(zone).toLocalDate().atStartOfDay(zone).toInstant()

    fun addDays(instant: Instant, days: Long, zone: ZoneId): Instant =
        instant.atZone(zone).toLocalDate().plusDays(days).atStartOfDay(zone).toInstant()

    fun atLocal(dayInstant: Instant, time: LocalTime, zone: ZoneId): Instant =
        resolveLocal(dayInstant.atZone(zone).toLocalDate(), time, zone).toInstant()

    fun minuteOfDay(instant: Instant, zone: ZoneId): Int {
        val lt = instant.atZone(zone).toLocalTime()
        return lt.hour * 60 + lt.minute
    }

    /** 0 = Sunday .. 6 = Saturday (matches explorer/src/time.js). */
    fun dayOfWeek(instant: Instant, zone: ZoneId): Int =
        when (instant.atZone(zone).dayOfWeek) {
            DayOfWeek.SUNDAY -> 0
            DayOfWeek.MONDAY -> 1
            DayOfWeek.TUESDAY -> 2
            DayOfWeek.WEDNESDAY -> 3
            DayOfWeek.THURSDAY -> 4
            DayOfWeek.FRIDAY -> 5
            DayOfWeek.SATURDAY -> 6
        }

    fun dayName(dayZeroSun: Int): String = DAY_NAMES[dayZeroSun]

    fun fmt(instant: Instant, zone: ZoneId): String =
        FMT.format(instant.atZone(zone))

    fun fmtDuration(minutes: Long): String = when {
        minutes > 0 && minutes % 60L == 0L -> "${minutes / 60L} h"
        minutes > 60L -> "${minutes / 60L} h ${minutes % 60L} min"
        else -> "$minutes min"
    }
}
