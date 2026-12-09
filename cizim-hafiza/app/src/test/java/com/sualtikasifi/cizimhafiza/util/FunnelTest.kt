package com.sualtikasifi.cizimhafiza.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FunnelTest {
    private fun counts(vararg p: Pair<String, Long>) = p.toMap()

    @Test
    fun `rows give each step's share of the first and of the step before`() {
        val rows = Funnel.rows(counts("fn__first_open" to 100, "fn__tutorial_started" to 80, "fn__tutorial_done" to 60))
        assertEquals(1.0, rows[0].ofFirst!!, 1e-9)
        assertNull(rows[0].ofPrevious)
        assertEquals(0.8, rows[1].ofPrevious!!, 1e-9)
        assertEquals(0.6, rows[2].ofFirst!!, 1e-9)
        assertEquals(0.75, rows[2].ofPrevious!!, 1e-9)
    }

    @Test
    fun `no first opens means no percentages`() {
        val rows = Funnel.rows(emptyMap())
        assertTrue(rows.all { it.ofFirst == null && it.ofPrevious == null })
        assertNull(Funnel.biggestDrop(rows))
    }

    @Test
    fun `the biggest drop is the worst share lost, and tiny samples are ignored`() {
        val big = Funnel.rows(counts("fn__first_open" to 100, "fn__tutorial_started" to 90, "fn__tutorial_done" to 85, "fn__terms_accepted" to 40,
            "fn__match_started" to 39, "fn__match_finished" to 38, "fn__third_match" to 37))
        assertEquals("terms_accepted", Funnel.biggestDrop(big)!!.step.key)
        // 5 players reached the step before: too few to call a loss the biggest
        val tiny = Funnel.rows(counts("fn__first_open" to 5, "fn__tutorial_started" to 1))
        assertNull(Funnel.biggestDrop(tiny))
    }

    @Test
    fun `no loss means no biggest drop`() {
        val flat = Funnel.rows(Funnel.MAIN.associate { "fn__${it.key}" to 50L })
        assertNull(Funnel.biggestDrop(flat))
    }

    @Test
    fun `session lengths fall into the four buckets`() {
        assertEquals("0_1", Funnel.sessionBucket(59_000))
        assertEquals("1_3", Funnel.sessionBucket(60_000))
        assertEquals("3_10", Funnel.sessionBucket(3 * 60_000L))
        assertEquals("10p", Funnel.sessionBucket(10 * 60_000L))
    }

    @Test
    fun `screen names are safe map keys`() {
        assertEquals("start", Funnel.cleanScreen(""))
        assertEquals("online_game", Funnel.cleanScreen("Online Game"))
        assertEquals("a_b_c", Funnel.cleanScreen("a.b/c"))
        assertEquals(40, Funnel.cleanScreen("x".repeat(100)).length)
    }

    @Test
    fun `exits and quits are listed most common first with readable names`() {
        val c = counts("fn__exit__main_menu" to 3, "fn__exit__game_result" to 9, "fn__quit__draw__w3" to 4, "fn__quit__guess__w1" to 1)
        assertEquals(listOf("Oyun sonuç ekranı" to 9L, "Ana menü" to 3L), Funnel.exits(c))
        assertEquals("3. kelimede çizerken", Funnel.quits(c).first().first)
    }

    @Test
    fun `days add up counter by counter`() {
        val sum = Funnel.sum(listOf(counts("a" to 1, "b" to 2), counts("a" to 4)))
        assertEquals(5L, sum["a"])
        assertEquals(2L, sum["b"])
    }

    @Test
    fun `the report text carries the table, the biggest loss and the return rates`() {
        val c = counts("fn__first_open" to 100, "fn__tutorial_started" to 90, "fn__tutorial_done" to 30, "fn__exit__tutorial" to 12)
        val text = Funnel.toText(c, days = 7, d1 = 0.3, d3 = null, d7 = 0.1, newPlayers = 100)
        assertTrue(text.contains("Eğitimi geçti"))
        assertTrue(text.contains("En büyük kayıp"))
        assertTrue(text.contains("ertesi gün %30"))
        assertTrue(text.contains("3. gün —"))
        assertNotNull(Regex("Eğitim 12").find(text))
    }

    @Test
    fun `the report says so when there is no data yet`() {
        assertTrue(Funnel.toText(emptyMap(), 7, null, null, null, null).contains("huni verisi yok"))
    }
}
