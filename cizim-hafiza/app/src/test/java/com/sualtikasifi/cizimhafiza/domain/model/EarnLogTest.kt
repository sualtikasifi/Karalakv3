package com.sualtikasifi.cizimhafiza.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EarnLogTest {
    @Test
    fun `amounts add up per source and per kind`() {
        var log: String? = null
        log = EarnLog.add(log, 100, "xp", EarnSource.GAME, 10)
        log = EarnLog.add(log, 100, "xp", EarnSource.GAME, 5)
        log = EarnLog.add(log, 100, "xp", EarnSource.COUPON, 50)
        log = EarnLog.add(log, 100, "gold", EarnSource.CHEST, 300)
        val t = EarnLog.parse(log)
        assertEquals(100L, t.period)
        assertEquals(mapOf("game" to 15L, "coupon" to 50L), t.xp)
        assertEquals(mapOf("chest" to 300L), t.gold)
    }

    @Test
    fun `a new month starts the log again`() {
        var log: String? = EarnLog.add(null, 100, "xp", EarnSource.GAME, 10)
        log = EarnLog.add(log, 101, "xp", EarnSource.ONLINE, 7)
        val t = EarnLog.parse(log)
        assertEquals(101L, t.period)
        assertEquals(mapOf("online" to 7L), t.xp)
    }

    @Test
    fun `nothing or garbage reads as an empty log, and a non-positive amount adds nothing`() {
        assertTrue(EarnLog.parse(null).isEmpty)
        assertTrue(EarnLog.parse("not json").isEmpty)
        assertEquals("x", EarnLog.add("x", 1, "xp", EarnSource.GAME, 0))
    }

    @Test
    fun `spending adds up per sink in the same log and starts again with the month`() {
        var log: String? = EarnLog.add(null, 100, "gold", EarnSource.GAME, 400)
        log = EarnLog.addOut(log, 100, GoldSink.STORE, 250)
        log = EarnLog.addOut(log, 100, GoldSink.STAKE, 100)
        log = EarnLog.addOut(log, 100, GoldSink.STAKE, 100)
        val t = EarnLog.parse(log)
        // both sides of the wallet in one record: the watchdog checks balance change = earned - spent
        assertEquals(mapOf("game" to 400L), t.gold)
        assertEquals(mapOf("store" to 250L, "stake" to 200L), t.out)
        assertEquals(t, EarnLog.parse(EarnLog.encode(t)))

        val next = EarnLog.parse(EarnLog.add(log, 101, "gold", EarnSource.DAILY, 20))
        assertEquals(101L, next.period)
        assertEquals(emptyMap<String, Long>(), next.out)
        assertEquals(mapOf("rune" to 30L), EarnLog.parse(EarnLog.addOut(log, 101, GoldSink.RUNE, 30)).out)
    }

    @Test
    fun `a log written before spending was counted reads as no spending, and nothing spent changes nothing`() {
        val old = """{"p":7,"xp":{"game":12},"gold":{"daily":30}}"""
        val t = EarnLog.parse(old)
        assertEquals(mapOf("game" to 12L), t.xp)
        assertEquals(emptyMap<String, Long>(), t.out)
        assertEquals(old, EarnLog.addOut(old, 7, GoldSink.GIFT, 0))
        assertTrue(EarnLog.Totals(3, emptyMap(), emptyMap(), mapOf("gift" to 1L)).isEmpty.not())
    }

    @Test
    fun `every sink has its own key and a label`() {
        assertEquals(GoldSink.entries.size, GoldSink.entries.map { it.key }.toSet().size)
        assertEquals("Bahisli düello", GoldSink.labelOf("stake"))
        assertEquals("zzz", GoldSink.labelOf("zzz"))
    }

    @Test
    fun `every source has its own key and a label`() {
        assertEquals(EarnSource.entries.size, EarnSource.entries.map { it.key }.toSet().size)
        assertEquals("Kupon", EarnSource.labelOf("coupon"))
        assertEquals("zzz", EarnSource.labelOf("zzz"))
    }
}
