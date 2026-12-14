package com.kmab.upstream.runtime

import com.kmab.upstream.engine.time.Clock
import java.time.Instant
import java.time.ZoneId

class AndroidSystemClock : Clock {
    override fun now(): Instant = Instant.now()
    override val zone: ZoneId get() = ZoneId.systemDefault()
}
