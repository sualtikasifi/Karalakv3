package com.sualtikasifi.cizimhafiza.util

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.QuerySnapshot

/**
 * Counts the Firestore reads the app makes, per source, for the developer panel's "Okuma dağılımı" card.
 *
 * Firestore bills one read per document a listener or a get() returns from the server; Firebase's own console only shows
 * the total. Each place that matters calls [doc] / [query] / [reads] with a short source name, and the numbers go out with
 * the daily counters (`rd__<source>` in AdminStats, see [drain]) — no extra writes of their own, so the write quota is
 * untouched. Snapshots served from the local cache are not billed and are not counted. A listener's first snapshot counts
 * every document, later ones only the changed documents, which is how Firestore bills them.
 *
 * It is an estimate for trends: a process killed before a flush loses its numbers, and reads made by other code (the
 * sources that are not listed in [Source]) show up in the card as "sayılmayan" next to the console's total.
 */
object ReadMeter {
    /** The sources, in the order the card lists them: the key after `rd__`, and what the card calls it. */
    enum class Source(val key: String, val label: String) {
        ROOM("room", "Oda belgesi (canlı oda)"),
        REACTIONS("reactions", "Oda tepkileri"),
        FRIENDS("friends", "Arkadaş listesi"),
        FRIEND_REQUESTS("friend_requests", "Arkadaş istekleri"),
        INVITES("invites", "Davetler"),
        BLOCKED("blocked", "Engellenenler"),
        LEAGUE_FRIENDS("league_friends", "Lig: arkadaş listesi"),
        PROFILE("profile", "Profil okumaları (lig, rozet, isim)"),
        DUELS("duels", "Düellolar"),
        STREAKS("streaks", "Arkadaş serileri"),
        GHOST("ghost", "Hayalet koşu eşleşmesi"),
        GLOBAL_LEAGUE("global_league", "Genel lig tablosu"),
        XP_EVENT("xp_event", "XP etkinliği"),
        MAINTENANCE("maintenance", "Bakım modu"),
        BOT_TRAINING("bot_training", "Bot eğitimi"),
        ADMIN_STATS("admin_stats", "Yönetici paneli istatistikleri")
    }

    const val PREFIX = "rd__"

    private val counts = HashMap<String, Long>()

    private fun add(source: Source, n: Int) {
        if (n <= 0) return
        synchronized(counts) { counts[PREFIX + source.key] = (counts[PREFIX + source.key] ?: 0L) + n }
    }

    /** A document read or listened to: one read, unless it came from the cache. */
    fun doc(source: Source, snapshot: DocumentSnapshot?) {
        if (snapshot == null || snapshot.metadata.isFromCache) return
        add(source, 1)
    }

    /** A query result or listener snapshot: the documents it returned (first snapshot) or changed (later ones), at least one. */
    fun query(source: Source, snapshot: QuerySnapshot?) {
        if (snapshot == null || snapshot.metadata.isFromCache) return
        add(source, maxOf(1, snapshot.documentChanges.size))
    }

    /** A read counted by hand, e.g. the number of rows a one-off get() returned. */
    fun reads(source: Source, n: Int) = add(source, n)

    /** Takes what has piled up (and starts again from zero); AdminStats adds it to the counters it is about to write. */
    fun drain(): Map<String, Long> = synchronized(counts) {
        if (counts.isEmpty()) emptyMap() else HashMap(counts).also { counts.clear() }
    }
}
