package com.sualtikasifi.cizimhafiza.util

import java.util.Locale

/**
 * The "where do players drop out" funnel: the names of its counters (written by AdminStats, one `fn__…` family inside the
 * same per-device daily rows as everything else) and the arithmetic the developer panel and its AI report share.
 *
 * Counter families, all device counts for the days read:
 *  - `fn__<step>`           the device reached this step for the first time that day (once per device, ever)
 *  - `fn__<step>__<dim>`    the same, split by a dimension (first_open by language and by app version)
 *  - `fn__sess__<bucket>`   a visit of that length ended (0_1, 1_3, 3_10, 10p minutes)
 *  - `fn__exit__<screen>`   a visit ended on that screen
 *  - `fn__quit__<where>`    a match was left unfinished, and at which word
 *
 * Because every step is counted once per device, the days' sums are distinct devices: no cohort bookkeeping needed. For
 * the first days after a release this is exactly the new players' funnel; later it also holds the older players' first
 * time with a newly added step, so read it over a window that starts at a release.
 */
object Funnel {
    const val KEY_STEP = "fn__"
    const val KEY_SESSION = "fn__sess__"
    const val KEY_EXIT = "fn__exit__"
    const val KEY_QUIT = "fn__quit__"

    class Step(val key: String, val label: String)

    /** The path every new player walks, in order. */
    val MAIN = listOf(
        Step("first_open", "İlk açılış"),
        Step("tutorial_started", "Eğitime başladı"),
        Step("tutorial_done", "Eğitimi geçti (bitirdi ya da atladı)"),
        Step("terms_accepted", "Yaş ve şartları onayladı"),
        Step("match_started", "İlk maça başladı"),
        Step("match_finished", "İlk maçı bitirdi"),
        Step("third_match", "3. maça ulaştı")
    )

    /** Things some players do on the side; counted, but not a step the next one depends on. */
    val BRANCHES = listOf(
        Step("tutorial_finished", "Eğitimi sonuna kadar oynadı"),
        Step("tutorial_skipped", "Eğitimi atladı"),
        Step("first_win", "İlk hızlı maç galibiyeti"),
        Step("signed_in", "Google ile giriş yaptı"),
        Step("first_friend", "İlk arkadaşını ekledi"),
        Step("first_store", "Mağazayı açtı")
    )

    class Row(val step: Step, val count: Long, val ofPrevious: Double?, val ofFirst: Double?)

    /** Fewest players the step before must have for its loss to be called the biggest: smaller numbers are noise. */
    const val MIN_SAMPLE = 10L

    fun rows(c: Map<String, Long>): List<Row> {
        val first = c[KEY_STEP + MAIN.first().key] ?: 0L
        var prev: Long? = null
        return MAIN.map { s ->
            val n = c[KEY_STEP + s.key] ?: 0L
            val row = Row(s, n, prev?.takeIf { it > 0 }?.let { n.toDouble() / it }, first.takeIf { it > 0 }?.let { n.toDouble() / it })
            prev = n
            row
        }
    }

    /** The step that loses the largest share of the players who reached the one before it; null with too little data. */
    fun biggestDrop(rows: List<Row>): Row? =
        rows.indices.drop(1)
            .filter { (rows[it - 1].count) >= MIN_SAMPLE }
            .minByOrNull { rows[it].ofPrevious ?: 1.0 }
            ?.let { rows[it] }
            ?.takeIf { (it.ofPrevious ?: 1.0) < 1.0 }

    fun branch(c: Map<String, Long>, key: String): Long = c[KEY_STEP + key] ?: 0L

    /** "Time on screen" buckets, shortest first. */
    val SESSION_BUCKETS = listOf("0_1" to "1 dk'dan kısa", "1_3" to "1-3 dk", "3_10" to "3-10 dk", "10p" to "10 dk üstü")

    fun sessionBucket(millis: Long): String {
        val min = millis / 60_000.0
        return when {
            min < 1 -> "0_1"
            min < 3 -> "1_3"
            min < 10 -> "3_10"
            else -> "10p"
        }
    }

    fun sessions(c: Map<String, Long>): List<Pair<String, Long>> = SESSION_BUCKETS.map { (k, label) -> label to (c[KEY_SESSION + k] ?: 0L) }

    /** Letters, digits and underscores only, short: safe as a Firestore map key. */
    fun cleanScreen(raw: String): String = raw.ifBlank { "start" }.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9_]"), "_").take(40)

    private val SCREEN_LABELS = mapOf(
        "start" to "Açılış", "main_menu" to "Ana menü", "word_count_select" to "Kelime sayısı seçimi", "game" to "Oyun (çizim/tahmin)",
        "game_result" to "Oyun sonuç ekranı", "tutorial" to "Eğitim", "tutorial_replay" to "Eğitim (tekrar)", "quick_match" to "Hızlı eşleş",
        "online_lobby" to "Online lobi", "online_create_room" to "Oda kur", "online_join_room" to "Odaya katıl", "online_waiting_room" to "Bekleme odası",
        "online_game" to "Online oyun", "online_result" to "Online sonuç", "friends" to "Arkadaşlar", "league" to "Lig", "store" to "Mağaza",
        "chests" to "Kasalar", "settings" to "Ayarlar", "account" to "Hesap", "achievements" to "Başarımlar", "world_map" to "Dünya haritası",
        "level_map" to "Bölüm haritası", "duel_list" to "Düellolar", "runes" to "Rünler", "guess" to "Tahmin bağlantısı"
    )

    fun screenLabel(key: String) = SCREEN_LABELS[key] ?: key

    /** Where visits ended, most common first. */
    fun exits(c: Map<String, Long>): List<Pair<String, Long>> =
        c.filterKeys { it.startsWith(KEY_EXIT) }.map { (k, v) -> screenLabel(k.removePrefix(KEY_EXIT)) to v }.filter { it.second > 0 }.sortedByDescending { it.second }

    /** Matches left before the end, by where: "draw__w3" is the third word's drawing. */
    fun quits(c: Map<String, Long>): List<Pair<String, Long>> =
        c.filterKeys { it.startsWith(KEY_QUIT) }.map { (k, v) -> quitLabel(k.removePrefix(KEY_QUIT)) to v }.filter { it.second > 0 }.sortedByDescending { it.second }

    private fun quitLabel(key: String): String {
        val phase = key.substringBefore("__")
        val word = key.substringAfter("__w", "").toIntOrNull()
        val p = when (phase) { "draw" -> "çizerken"; "guess" -> "tahmin ederken"; "break" -> "molada"; "tutorial" -> "eğitimi atlarken"; else -> phase }
        return if (word != null) "$word. kelimede $p" else p
    }

    /** One split of first_open: its dimension values and counts, most common first (`lang_tr`, `v142`). */
    fun split(c: Map<String, Long>, step: String, prefix: String): List<Pair<String, Long>> {
        val p = KEY_STEP + step + "__" + prefix
        return c.filterKeys { it.startsWith(p) }.map { (k, v) -> k.removePrefix(KEY_STEP + step + "__") to v }.filter { it.second > 0 }.sortedByDescending { it.second }
    }

    /** The window's counters added up (the days of a DaySeries, or any list of daily maps). */
    fun sum(days: List<Map<String, Long>>): Map<String, Long> {
        val out = HashMap<String, Long>()
        days.forEach { d -> d.forEach { (k, v) -> out[k] = (out[k] ?: 0L) + v } }
        return out
    }

    private fun pct(x: Double?) = x?.let { String.format(Locale("tr"), "%%%.0f", it * 100) } ?: "—"

    /**
     * The whole funnel as plain text for the AI report (and the assistant's context): numbers only, no personal data.
     * [d1] and [d7] are the average next-day and seventh-day return rates the roll-up measured, null when unknown.
     */
    fun toText(c: Map<String, Long>, days: Int, d1: Double?, d3: Double?, d7: Double?, newPlayers: Long?): String {
        val sb = StringBuilder()
        val rows = rows(c)
        sb.append("## Huni (son $days gün; her adım cihaz başına bir kez sayılır)\n")
        if (rows.first().count == 0L) {
            sb.append("Bu aralıkta huni verisi yok (sayaçlar yeni sürümle birlikte başlar).\n")
        } else {
            sb.append("adım | cihaz | önceki adımdan | ilk açılıştan\n")
            rows.forEach { r -> sb.append("${r.step.label} | ${r.count} | ${pct(r.ofPrevious)} | ${pct(r.ofFirst)}\n") }
            biggestDrop(rows)?.let { sb.append("En büyük kayıp: \"${it.step.label}\" adımında (önceki adıma ulaşanların ${pct(1 - (it.ofPrevious ?: 1.0))}'i buraya gelmeden ayrılıyor).\n") }
        }
        val side = BRANCHES.map { it to branch(c, it.key) }.filter { it.second > 0 }
        if (side.isNotEmpty()) sb.append("Yan adımlar: ").append(side.joinToString("; ") { "${it.first.label} ${it.second}" }).append('\n')
        sb.append("Geri dönüş: ertesi gün ${pct(d1)}, 3. gün ${pct(d3)}, 7. gün ${pct(d7)}")
        newPlayers?.let { sb.append(" (yeni oyuncu: $it)") }
        sb.append('\n')
        val ex = exits(c)
        if (ex.isNotEmpty()) sb.append("Uygulamanın en son bırakıldığı ekranlar: ").append(ex.take(8).joinToString("; ") { "${it.first} ${it.second}" }).append('\n')
        val q = quits(c)
        if (q.isNotEmpty()) sb.append("Yarım bırakılan maçlar: ").append(q.take(8).joinToString("; ") { "${it.first} ${it.second}" }).append('\n')
        val s = sessions(c)
        if (s.sumOf { it.second } > 0) sb.append("Ziyaret süresi dağılımı: ").append(s.joinToString("; ") { "${it.first} ${it.second}" }).append('\n')
        val lang = split(c, "first_open", "lang_")
        if (lang.isNotEmpty()) sb.append("İlk açılış dile göre: ").append(lang.joinToString("; ") { "${it.first.removePrefix("lang_")} ${it.second}" }).append('\n')
        val ver = split(c, "first_open", "v").filter { it.first.removePrefix("v").all(Char::isDigit) }
        if (ver.isNotEmpty()) sb.append("İlk açılış sürüm koduna göre: ").append(ver.take(6).joinToString("; ") { "${it.first.removePrefix("v")} ${it.second}" }).append('\n')
        return sb.toString()
    }
}
