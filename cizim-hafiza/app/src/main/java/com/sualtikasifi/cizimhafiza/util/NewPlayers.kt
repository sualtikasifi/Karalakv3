package com.sualtikasifi.cizimhafiza.util

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * New players for the developer: the `newPlayers/{uid}` marker a fresh install writes once (see AdminStats.markNewPlayer), the
 * windows and numbers the Pano card and the developer's own noon / evening notification both use. Days here are the phone's
 * own (Istanbul for the developer), unlike the statistics' UTC days, because "since midnight" is what the developer means.
 */
object NewPlayers {
    const val COLLECTION = "newPlayers"
    /** Notes the developer pins to a day ("Reels yayınlandı"), shown next to that day's new players. */
    const val NOTES = "adminVideoNotes"

    /** A marker is written only for an install this young: an older install updating to this version is not a new player. */
    const val FRESH_INSTALL_MILLIS = 24 * 3_600_000L

    val MILESTONES = listOf(10, 25, 50, 100, 250, 500, 1_000, 2_500, 5_000, 10_000, 25_000, 50_000, 100_000)

    /** The notification slots, in hours of the day. */
    val SLOT_HOURS = listOf(13, 22)

    class Windows(val todayStart: Long, val now: Long, val yesterdayStart: Long, val yesterdaySameTime: Long)

    /** Today since midnight, and yesterday over the same stretch of the day: what "so far" is measured against. */
    fun windows(now: ZonedDateTime): Windows {
        val todayStart = now.toLocalDate().atStartOfDay(now.zone)
        val yesterdayStart = todayStart.minusDays(1)
        return Windows(
            todayStart.toInstant().toEpochMilli(), now.toInstant().toEpochMilli(),
            yesterdayStart.toInstant().toEpochMilli(), now.minusDays(1).toInstant().toEpochMilli()
        )
    }

    fun dayStart(date: LocalDate, zone: ZoneId): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()

    /** The last milestone [total] has passed (null before the first) and the next one (null after the last). */
    fun milestones(total: Long): Pair<Int?, Int?> = MILESTONES.lastOrNull { total >= it } to MILESTONES.firstOrNull { total < it }

    /** The next time each notification slot is due after [now] (today, or tomorrow once it has passed), soonest first. */
    fun upcomingSlots(now: ZonedDateTime): List<ZonedDateTime> =
        SLOT_HOURS.map { now.toLocalDate().atTime(it, 0).atZone(now.zone) }
            .map { if (it.isAfter(now)) it else it.plusDays(1) }
            .sorted()

    /** Title and text of the digest at [slot]: [today] new players since midnight, [yesterday] over the same stretch of yesterday. */
    fun digest(slotHour: Int, today: Long, yesterday: Long): Pair<String, String> {
        val title = if (slotHour < 17) "Öğle özeti: yeni oyuncular" else "Akşam özeti: yeni oyuncular"
        val span = if (slotHour < 17) "00:00'dan beri" else "bugün 00:00 - %02d:00 arası".format(slotHour)
        val body = when {
            today == 0L -> "$span henüz yeni oyuncu yok" + compare(yesterday)
            today == 1L -> "$span 1 yeni oyuncu geldi" + compare(yesterday)
            else -> "$span $today yeni oyuncu geldi" + compare(yesterday)
        }
        return title to body
    }

    private fun compare(yesterday: Long) = " (dün aynı saate kadar: $yesterday)"
}
