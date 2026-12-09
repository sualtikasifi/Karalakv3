package com.sualtikasifi.cizimhafiza.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class CouponLiveTest {
    private val now = 1_000_000L

    @Test
    fun `only open codes that give something are listed, oldest first, by when they were made`() {
        val coupons = listOf(
            Coupon("B", gold = 100, maxUses = 10, usedCount = 3, createdAtMillis = 30),
            Coupon("USEDUP", gold = 100, maxUses = 10, usedCount = 10, createdAtMillis = 40),
            Coupon("ENDED", xp = 50, maxUses = 5, expiresAtMillis = now - 1, createdAtMillis = 50),
            Coupon("A", chests = mapOf(ChestTier.GOLD to 1), maxUses = 5, expiresAtMillis = now + 60_000, createdAtMillis = 20),
            Coupon("EMPTY", maxUses = 5, createdAtMillis = 60),
            Coupon("OLD", gold = 5, maxUses = 5, createdAtMillis = 0)
        )
        assertEquals(listOf(CouponLive.Entry(20, now + 60_000), CouponLive.Entry(30, 0)), CouponLive.entries(coupons, now))
    }

    @Test
    fun `a player's count leaves out the codes they used and the ones that ended since`() {
        val entries = listOf(CouponLive.Entry(20, now + 60_000), CouponLive.Entry(30, 0), CouponLive.Entry(40, now - 5))
        assertEquals(2, CouponLive.count(entries, emptySet(), now))
        assertEquals(1, CouponLive.count(entries, setOf(30L), now))
        // a minute later the first one has run out on its own, with no job needed
        assertEquals(0, CouponLive.count(entries, setOf(30L), now + 60_000))
    }
}
