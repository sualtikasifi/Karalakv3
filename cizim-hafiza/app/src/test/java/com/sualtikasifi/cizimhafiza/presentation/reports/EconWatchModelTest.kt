package com.sualtikasifi.cizimhafiza.presentation.reports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The economy watchdog's documents as the panel reads them (functions/src/watchdog.ts writes them), and what the panel
 * writes back: a closing must carry exactly the keys firestore.rules lets the reviewer change, or every decision is refused.
 */
class EconWatchModelTest {
    private val wallet = mapOf<String, Any?>(
        "kind" to "wallet", "severity" to "high", "title" to "Ali: kazanılmadan gelen altın",
        "lines" to listOf("Son kontrolden bu yana (5 saat): bakiye +30.000", "", "Daha önce 1 ceza almış."),
        "uids" to listOf("u_a"), "names" to listOf("Ali"), "amount" to 29_500L, "total" to 41_000L,
        "metric" to mapOf("unexplained" to 29_500L, "hours" to 5.0), "status" to "open",
        "firstSeenAt" to 1_000L, "lastSeenAt" to 2_000L, "seenCount" to 2L, "lastIntervalEnd" to 1_900L
    )

    @Test
    fun `a stored finding reads back whole, numbers from Long or Double`() {
        val f = EconWatch.finding("wallet_u_a", wallet)
        assertEquals("wallet", f.kind)
        assertEquals(3, f.rank)
        assertEquals(listOf("Son kontrolden bu yana (5 saat): bakiye +30.000", "Daha önce 1 ceza almış."), f.lines)
        assertEquals(41_000L, f.total)
        assertEquals(5L, f.metric["hours"])
        assertEquals("u_a", f.subject)
        assertEquals("Ali", f.nameOf(0))
        assertEquals("", f.nameOf(3))
        assertTrue(f.isOpen)
        assertNull(f.closedAmount)
        // a wallet finding is closed at its running total, a window finding at its latest amount
        assertEquals(41_000L, f.size)
        assertEquals(500L, EconWatch.finding("pair_c_d", mapOf("kind" to "pair", "amount" to 500L, "total" to 900L)).size)
    }

    @Test
    fun `a finding with missing fields still reads, open and named by its id`() {
        val f = EconWatch.finding("x", mapOf("uids" to listOf("abcdefghijk", null), "names" to listOf("")))
        assertEquals("x", f.title)
        assertTrue(f.isOpen)
        assertEquals(listOf("abcdefghijk"), f.uids)
        assertEquals("abcdefgh", f.nameOf(0))
        assertEquals(0L, f.total)
    }

    @Test
    fun `open findings come first, the most serious and most recent on top`() {
        fun f(id: String, severity: String, seen: Long, status: String = "open") =
            EconWatch.finding(id, mapOf("severity" to severity, "lastSeenAt" to seen, "status" to status))
        val sorted = EconWatch.sorted(listOf(f("a", "low", 9), f("b", "high", 1), f("c", "high", 5), f("d", "high", 99, "resolved"), f("e", "medium", 3)))
        assertEquals(listOf("c", "b", "e", "a", "d"), sorted.map { it.id })
    }

    @Test
    fun `the suggested take-back fits each kind`() {
        fun f(kind: String, amount: Long, total: Long = amount, metric: Map<String, Long> = emptyMap()) =
            EconWatch.finding("i", mapOf("kind" to kind, "amount" to amount, "total" to total, "metric" to metric))
        assertEquals(0L to 41_000L, EconWatch.suggestedRevoke(f("wallet", 29_500, 41_000)))
        assertEquals(7_000L to 0L, EconWatch.suggestedRevoke(f("xp", 3_000, 7_000)))
        assertEquals(0L to 12_000L, EconWatch.suggestedRevoke(f("pair", 12_000)))
        assertEquals(0L to 13_200L, EconWatch.suggestedRevoke(f("hub", 13_200)))
        // 10 invites, 80% never came back: 8 rewards
        assertEquals(0L to 4_000L, EconWatch.suggestedRevoke(f("referral", 10, metric = mapOf("inactivePercent" to 80L))))
        assertEquals(0L to 0L, EconWatch.suggestedRevoke(f("ads", 7)))
        assertEquals(0L to 0L, EconWatch.suggestedRevoke(f("league", 90_000)))
        assertEquals(0L to EconWatch.MAX_REVOKE, EconWatch.suggestedRevoke(f("wallet", 1, Long.MAX_VALUE / 2)))
    }

    @Test
    fun `a closing writes exactly the keys the rules allow`() {
        val c = EconWatch.closing(EconWatch.DISMISSED, "  test hesabı  ", "dismissed", 6_000, "dev@example.com", 123L)
        // firestore.rules, econFindings: status, note, action, closedAmount, resolvedAt, resolvedBy
        assertEquals(setOf("status", "note", "action", "closedAmount", "resolvedAt", "resolvedBy"), c.keys)
        assertEquals("test hesabı", c["note"])
        assertEquals(6_000L, c["closedAmount"])
        assertEquals(EconWatch.MAX_NOTE, (EconWatch.closing(EconWatch.RESOLVED, "x".repeat(1000), "a", 1, "", 1)["note"] as String).length)
        assertTrue(runCatching { EconWatch.closing(EconWatch.OPEN, "", "", 0, "", 0) }.isFailure)
    }

    @Test
    fun `the allow list changes only when it should and never grows past the rules' limit`() {
        assertEquals(listOf("a", "b"), EconWatch.allowAfter(listOf("a"), " b ", add = true))
        assertNull(EconWatch.allowAfter(listOf("a"), "a", add = true))
        assertNull(EconWatch.allowAfter(List(EconWatch.MAX_ALLOW) { "u$it" }, "new", add = true))
        assertEquals(emptyList<String>(), EconWatch.allowAfter(listOf("a"), "a", add = false))
        assertNull(EconWatch.allowAfter(listOf("a"), "b", add = false))
        assertNull(EconWatch.allowAfter(emptyList(), "  ", add = true))
    }

    @Test
    fun `the summary reads its numbers, its richest wallets and its nights in order`() {
        val s = EconWatch.summary(
            mapOf(
                "lastRunAt" to 5L,
                "scanned" to mapOf("backups" to 12L, "wagers" to 3.0),
                "open" to mapOf("high" to 2L, "medium" to 1L, "low" to 0L),
                "newAlerts" to 2L,
                "supply" to mapOf("gold" to 32_500L, "accounts" to 2L, "median" to 2_000L, "top" to listOf(mapOf("uid" to "u_a", "gold" to 30_500L, "name" to "Ali"), mapOf("gold" to 1L))),
                "minted" to mapOf("game" to 500L, "ad" to 0L),
                "burned" to mapOf("store" to 250L),
                "staked" to 1_000L, "gifted" to 3_300L,
                "series" to listOf(
                    mapOf("day" to "2026-12-18", "supply" to 32_500L, "accounts" to 2L, "minted" to 500L, "burned" to 250L, "staked" to 1_000L, "gifted" to 3_300L),
                    mapOf("day" to "2026-12-17", "supply" to 2_000L)
                )
            )
        )
        assertEquals(3, s.openTotal)
        assertEquals(3L, s.scanned["wagers"])
        assertEquals(listOf(EconWallet("u_a", 30_500L, "Ali")), s.top)
        assertEquals(mapOf("game" to 500L), s.minted)
        assertEquals(listOf("2026-12-17", "2026-12-18"), s.series.map { it.day })
        assertEquals(0, EconWatch.summary(emptyMap()).openTotal)
    }

    @Test
    fun `every kind the watchdog writes has a label and guidance`() {
        // functions/src/watchdog.ts FindingKind
        for (kind in listOf("wallet", "xp", "pair", "gifts", "hub", "referral", "league", "ads", "devices")) {
            assertTrue(kind, EconWatch.kindLabel(kind) != kind)
            assertTrue(kind, EconWatch.kindAdvice(kind).isNotEmpty())
        }
    }
}
