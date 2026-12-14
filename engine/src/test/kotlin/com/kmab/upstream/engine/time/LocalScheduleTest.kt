package com.kmab.upstream.engine.time

import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LocalScheduleTest {
    private val berlin = ZoneId.of("Europe/Berlin")
    private val utc = ZoneOffset.UTC

    private fun d(hour: Int, minute: Int = 0, day: Int = 9, zone: ZoneId = utc): Instant =
        ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, zone).toInstant()

    @Test
    fun `parseHM parses valid times to LocalTime`() {
        assertEquals(LocalTime.of(8, 30), LocalSchedule.parseHM("08:30"))
        assertEquals(LocalTime.of(0, 0), LocalSchedule.parseHM("00:00"))
        assertEquals(LocalTime.of(23, 59), LocalSchedule.parseHM("23:59"))
    }

    @Test
    fun `parseHM rejects invalid times`() {
        assertNull(LocalSchedule.parseHM("24:00"))
        assertNull(LocalSchedule.parseHM("8:3x"))
        assertNull(LocalSchedule.parseHM("8:30"))
        assertNull(LocalSchedule.parseHM(null))
    }

    @Test
    fun `atLocal puts a local time on a local day`() {
        val dayStart = LocalSchedule.startOfDay(d(15), utc)
        assertEquals(d(8, 30), LocalSchedule.atLocal(dayStart, LocalTime.of(8, 30), utc))
    }

    @Test
    fun `addMinutes and minuteOfDay`() {
        assertEquals(d(9, 30), d(8).plus(Duration.ofMinutes(90)))
        assertEquals(14 * 60 + 32, LocalSchedule.minuteOfDay(d(14, 32), utc))
    }

    @Test
    fun `fmt formats a timestamp`() {
        assertEquals("Wed 09 Dec 08:00", LocalSchedule.fmt(d(8), utc))
    }

    @Test
    fun `DST spring-forward gap fires at 03_00 first valid instant`() {
        // 2027-03-28 in Europe/Berlin: clocks jump 02:00 -> 03:00 (CEST +02:00)
        val beforeGap = ZonedDateTime.of(LocalDate.of(2027, 3, 28), LocalTime.of(1, 0), berlin)
        val result = LocalSchedule.nextLocal(LocalTime.of(2, 30), beforeGap)
        assertEquals(LocalDate.of(2027, 3, 28), result.toLocalDate())
        assertEquals(LocalTime.of(3, 0), result.toLocalTime())
        assertEquals(ZoneOffset.ofHours(2), result.offset)
    }

    @Test
    fun `DST fall-back overlap fires once at earlier offset then advances to next day`() {
        // 2027-10-31 in Europe/Berlin: 02:00-03:00 repeats (+02:00 then +01:00)
        val beforeOverlap = ZonedDateTime.of(LocalDate.of(2027, 10, 31), LocalTime.of(1, 30), berlin)
        val first = LocalSchedule.nextLocal(LocalTime.of(2, 30), beforeOverlap)
        assertEquals(LocalDate.of(2027, 10, 31), first.toLocalDate())
        assertEquals(LocalTime.of(2, 30), first.toLocalTime())
        assertEquals(ZoneOffset.ofHours(2), first.offset)

        // Strictly after the first 02:30 must skip the second 02:30 (+01:00) and go to Nov 1
        val afterFirst = first.plusMinutes(1)
        val next = LocalSchedule.nextLocal(LocalTime.of(2, 30), afterFirst)
        assertEquals(LocalDate.of(2027, 11, 1), next.toLocalDate())
        assertEquals(LocalTime.of(2, 30), next.toLocalTime())
        assertEquals(ZoneOffset.ofHours(1), next.offset)
    }
}
