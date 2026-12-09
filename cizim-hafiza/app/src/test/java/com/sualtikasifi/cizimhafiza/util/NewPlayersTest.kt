package com.sualtikasifi.cizimhafiza.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Test

class NewPlayersTest {
    private val istanbul = ZoneId.of("Europe/Istanbul")
    private fun at(h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, 9, h, m, 0, 0, istanbul)

    @Test
    fun `today starts at the phone's midnight and yesterday is measured over the same stretch`() {
        val w = NewPlayers.windows(at(13, 30))
        assertEquals(at(0).toInstant().toEpochMilli(), w.todayStart)
        assertEquals(at(13, 30).toInstant().toEpochMilli(), w.now)
        assertEquals(at(0).minusDays(1).toInstant().toEpochMilli(), w.yesterdayStart)
        assertEquals(at(13, 30).minusDays(1).toInstant().toEpochMilli(), w.yesterdaySameTime)
    }

    @Test
    fun `the next slots are 13 and 22, rolling to tomorrow once passed`() {
        assertEquals(listOf(at(13), at(22)), NewPlayers.upcomingSlots(at(9)))
        assertEquals(listOf(at(22), at(13).plusDays(1)), NewPlayers.upcomingSlots(at(15)))
        assertEquals(listOf(at(13).plusDays(1), at(22).plusDays(1)), NewPlayers.upcomingSlots(at(23)))
        // exactly on a slot: that one is done, the next occurrence is tomorrow's
        assertEquals(listOf(at(22), at(13).plusDays(1)), NewPlayers.upcomingSlots(at(13)))
    }

    @Test
    fun `milestones name the last one passed and the next`() {
        assertEquals(null to 10, NewPlayers.milestones(0))
        assertEquals(10 to 25, NewPlayers.milestones(10))
        assertEquals(100 to 250, NewPlayers.milestones(180))
        assertEquals(100_000 to null, NewPlayers.milestones(250_000).let { it.first to it.second })
        assertNull(NewPlayers.milestones(100_000).second)
    }

    @Test
    fun `the digest says what has come since midnight and compares with yesterday`() {
        val (noonTitle, noon) = NewPlayers.digest(13, today = 7, yesterday = 4)
        assertTrue(noonTitle.startsWith("Öğle"))
        assertEquals("00:00'dan beri 7 yeni oyuncu geldi (dün aynı saate kadar: 4)", noon)
        val (eveTitle, evening) = NewPlayers.digest(22, today = 23, yesterday = 30)
        assertTrue(eveTitle.startsWith("Akşam"))
        assertEquals("bugün 00:00 - 22:00 arası 23 yeni oyuncu geldi (dün aynı saate kadar: 30)", evening)
    }

    @Test
    fun `none and one read naturally`() {
        assertEquals("00:00'dan beri henüz yeni oyuncu yok (dün aynı saate kadar: 2)", NewPlayers.digest(13, 0, 2).second)
        assertEquals("00:00'dan beri 1 yeni oyuncu geldi (dün aynı saate kadar: 0)", NewPlayers.digest(13, 1, 0).second)
    }
}
