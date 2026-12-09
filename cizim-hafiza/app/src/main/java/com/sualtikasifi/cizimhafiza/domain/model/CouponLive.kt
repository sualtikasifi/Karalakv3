package com.sualtikasifi.cizimhafiza.domain.model

/**
 * How many coupon codes a player can still use, told without telling the codes. Players cannot list the coupons (their
 * names are the secret), so a public summary, config/coupons, holds one entry per code still open: its [Entry.id] (the
 * code's creation time, which says nothing about its name) and when it runs out. The developer panel writes it whenever
 * a code is made, ended or deleted, and the hourly job (functions/src/adminTasks.ts, runRefreshCoupons) drops the codes
 * whose uses ran out in between. A code's expiry is in the entry itself, so it stops counting on the minute it ends.
 *
 * The codes a player has already used are remembered on the phone by the same id and left out of their count.
 */
object CouponLive {
    data class Entry(val id: Long, val expiresAt: Long)

    /** The summary's entries: codes not ended and not used up, that give something. Oldest first, so it does not churn. */
    fun entries(coupons: List<Coupon>, now: Long): List<Entry> = coupons
        .filter { (it.expiresAtMillis == 0L || it.expiresAtMillis > now) && it.usedCount < it.maxUses && it.hasReward && it.createdAtMillis > 0L }
        .sortedBy { it.createdAtMillis }
        .map { Entry(it.createdAtMillis, it.expiresAtMillis) }

    /** How many of [entries] are open right now and were not used by this player ([used] holds their ids). */
    fun count(entries: List<Entry>, used: Set<Long>, now: Long): Int =
        entries.count { (it.expiresAt == 0L || it.expiresAt > now) && it.id !in used }
}
