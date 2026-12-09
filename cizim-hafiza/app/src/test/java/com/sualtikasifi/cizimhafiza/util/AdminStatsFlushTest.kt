package com.sualtikasifi.cizimhafiza.util

import org.junit.Assert.assertEquals
import org.junit.Test

class AdminStatsFlushTest {
    private val min = 60_000L

    @Test
    fun `the first flushes of the day always go out`() {
        repeat(AdminStats.STOP_FLUSHES_FREE) { n ->
            assertEquals(true, AdminStats.stopFlushDue(now = 1_000L, lastFlushAt = 999L, flushesToday = n))
        }
    }

    @Test
    fun `after that a flush waits for the gap`() {
        val n = AdminStats.STOP_FLUSHES_FREE
        assertEquals(false, AdminStats.stopFlushDue(now = 10 * min, lastFlushAt = 0L, flushesToday = n))
        assertEquals(true, AdminStats.stopFlushDue(now = 15 * min, lastFlushAt = 0L, flushesToday = n))
    }
}
