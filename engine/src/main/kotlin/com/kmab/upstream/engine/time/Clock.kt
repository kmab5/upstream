package com.kmab.upstream.engine.time

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

interface Clock {
    fun now(): Instant
    val zone: ZoneId
}

class SystemClock : Clock {
    override fun now(): Instant = Instant.now()
    override val zone: ZoneId get() = ZoneId.systemDefault()
}

class FakeClock(
    var instant: Instant = Instant.parse("2026-12-09T06:00:00Z"),
    override var zone: ZoneId = ZoneOffset.UTC,
) : Clock {
    override fun now(): Instant = instant

    fun advanceBy(duration: Duration) {
        instant = instant.plus(duration)
    }

    fun set(newInstant: Instant) {
        instant = newInstant
    }
}
