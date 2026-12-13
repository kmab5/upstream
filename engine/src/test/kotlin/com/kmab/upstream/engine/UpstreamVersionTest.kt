package com.kmab.upstream.engine

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class UpstreamVersionTest {
    @Test
    fun `parses 0_1_0-1 to code 10001 and name 0_1_0`() {
        val parsed = UpstreamVersion.parse("0.1.0-1")
        assertEquals("0.1.0", parsed.name)
        assertEquals(10_001, parsed.code)
    }

    @Test
    fun `parses 1_2_3-4 to code 1020304 and name 1_2_3`() {
        val parsed = UpstreamVersion.parse("1.2.3-4")
        assertEquals("1.2.3", parsed.name)
        assertEquals(1_020_304, parsed.code)
    }

    @Test
    fun `rejects malformed version strings`() {
        assertFailsWith<IllegalArgumentException> {
            UpstreamVersion.parse("1.2.3")
        }
    }
}
