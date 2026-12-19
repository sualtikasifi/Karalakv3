package com.sualtikasifi.cizimhafiza.presentation.reports

import com.sualtikasifi.cizimhafiza.domain.model.BugReportCategory
import com.sualtikasifi.cizimhafiza.domain.model.BugReportEntry
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What a piece of feedback is, read from its words; the player's own pick ("Öneri" or "Şikayet") decides only when the words do not. */
enum class FeedbackKind(val label: String) { Bug("Hata"), Complaint("Şikayet"), Suggestion("Öneri") }

/** What a piece of feedback is about. One report can be about several; [Other] is only for one that matches none. */
enum class FeedbackTopic(val label: String) {
    Crash("Çökme ve donma"), Login("Giriş ve hesap"), Progress("İlerleme kaybı"), Online("Bağlantı ve oda"),
    Ads("Reklam"), Money("Altın ve satın alma"), Words("Kelimeler"), Drawing("Çizim"), Duel("Düello"),
    League("Lig ve sıralama"), Chest("Kasa ve ödül"), Sound("Ses"), Pace("Süre ve zorluk"), Other("Diğer")
}

/** One report as the triage reads it. */
data class TriagedFeedback(val entry: BugReportEntry, val kind: FeedbackKind, val topics: List<FeedbackTopic>) {
    val id: String get() = entry.report.id
}

/**
 * Reports that say the same thing, newest first: the same words in other players' messages, or one player sending the
 * same thing again. Shown as one card, decided as one.
 */
data class FeedbackCluster(val items: List<TriagedFeedback>) {
    val lead: TriagedFeedback get() = items.first()
    val ids: Set<String> get() = items.mapTo(LinkedHashSet()) { it.id }
    val size: Int get() = items.size
    /** A report from a device that had no account yet counts as a player of its own. */
    val players: Int get() = items.map { it.entry.uid.ifBlank { "#" + it.id } }.distinct().size
    val unseen: Boolean get() = items.any { !it.entry.report.isSeen }
    /** The most pressing kind among them: one report that says something is broken makes the card a bug. */
    val kind: FeedbackKind
        get() = when {
            items.any { it.kind == FeedbackKind.Bug } -> FeedbackKind.Bug
            items.count { it.kind == FeedbackKind.Suggestion } > items.count { it.kind == FeedbackKind.Complaint } -> FeedbackKind.Suggestion
            else -> FeedbackKind.Complaint
        }
    /** Its subjects, the most mentioned first; [FeedbackTopic.Other] only when nothing else is. */
    val topics: List<FeedbackTopic>
        get() {
            val counted = items.flatMap { it.topics }.filter { it != FeedbackTopic.Other }.groupingBy { it }.eachCount()
            return if (counted.isEmpty()) listOf(FeedbackTopic.Other)
            else counted.entries.sortedWith(compareByDescending<Map.Entry<FeedbackTopic, Int>> { it.value }.thenBy { it.key.ordinal }).map { it.key }
        }
}

/** One subject in the week's ranking: how many players wrote about it, in how many reports, how many of them bugs. */
data class TopicCount(val topic: FeedbackTopic, val players: Int, val reports: Int, val bugs: Int)

/** The last seven days of feedback in a few numbers. [complete] is false when only the newest part of the week was loaded. */
data class FeedbackWeek(
    val reports: Int,
    val players: Int,
    val kinds: Map<FeedbackKind, Int>,
    /** The five subjects the most players wrote about, [FeedbackTopic.Other] left out. */
    val top: List<TopicCount>,
    /** Reports about none of the known subjects. */
    val unsorted: Int,
    val complete: Boolean
)

/** The whole inbox sorted: the cards to show (newest first) and the week's summary. */
data class FeedbackTriageResult(val clusters: List<FeedbackCluster>, val week: FeedbackWeek)

/**
 * Sorts the "Sorun Bildir" inbox on the phone, with no AI and no server: what kind each report is (a bug, a complaint or
 * an idea), what it is about, which reports say the same thing, and what most players wrote about this week. A card can
 * then be opened as a GitHub issue, filled in and waiting for the developer to look it over and press the button.
 *
 * The words are matched in four languages (the game's own: Turkish, English, Portuguese, Spanish) on a folded copy of
 * the text, lower case and without accents, so "çöküyor", "cokuyor" and "ÇÖKÜYOR" read the same.
 */
object FeedbackTriage {
    const val REPO = "https://github.com/sualtikasifi/Karalakv3"
    const val WEEK_MS = 7 * 86_400_000L
    /** A player sending the same thing again within this long is one card, even in other words. */
    private const val SAME_PLAYER_MS = 3 * 86_400_000L
    /** Beyond this the address bar of some browsers gives up; quotes are dropped from the end until the link fits. */
    private const val MAX_URL = 7000

    private val TR = Locale("tr")
    private val ISTANBUL: ZoneId = ZoneId.of("Europe/Istanbul")

    /** Lower case the Turkish way (I to ı, İ to i), then without accents, apostrophes or extra spaces. */
    fun fold(text: String): String {
        val lower = text.lowercase(TR)
        val sb = StringBuilder(lower.length)
        for (c in lower) {
            sb.append(
                when (c) {
                    'ı', 'í', 'ì', 'î', 'ï' -> 'i'
                    'ş' -> 's'; 'ğ' -> 'g'; 'ç' -> 'c'; 'ñ' -> 'n'
                    'ö', 'ó', 'ò', 'ô', 'õ' -> 'o'
                    'ü', 'ú', 'ù', 'û' -> 'u'
                    'á', 'à', 'â', 'ã', 'ä' -> 'a'
                    'é', 'è', 'ê', 'ë' -> 'e'
                    '\'', '’', '`', '´' -> '\u0000'
                    '\n', '\t', '\r' -> ' '
                    else -> c
                }
            )
        }
        return sb.toString().replace("\u0000", "").replace(Regex(" {2,}"), " ").trim()
    }

    // ------------------------------------------------------------------ words

    /** Word beginnings: each fragment matches at the start of a word, and anything may follow it. */
    private fun starts(vararg fragments: String) = "(?<![a-z0-9])(?:" + fragments.joinToString("|") + ")"
    /** Whole words: each fragment must also end where the word ends. */
    private fun whole(vararg fragments: String) = "(?<![a-z0-9])(?:" + fragments.joinToString("|") + ")(?![a-z0-9])"
    private fun rx(vararg parts: String) = Regex(parts.joinToString("|"))

    private val TOPICS: List<Pair<FeedbackTopic, Regex>> = listOf(
        FeedbackTopic.Crash to rx(
            // çöktü, çöküyor, çökme; kapanıyor; donuyor, donma; takılıyor; kasıyor (not "kasa", the chest)
            whole("cok(?:tu|tuk|uyor|uyo|uyordu|me|mesi|up|er|mus)"), starts("kapan(?:iyor|iyo|di|ip|masi)", "donuyor", "donma", "takil(?:iyor|iyo|di|ip|ma)"),
            whole("kas(?:iyor|iyo|ti|ma|masi|iyordu)"), whole("lag\\w*"),
            starts("siyah ekran", "beyaz ekran", "black screen", "white screen", "tela preta", "pantalla negra"),
            starts("crash", "freez", "froze", "stuck", "keeps closing", "shuts down", "not responding"),
            starts("trava", "fecha sozinho", "congel", "se cierra", "se traba", "se tilda", "se queda pegad")
        ),
        FeedbackTopic.Login to rx(
            starts("giris", "giremi", "oturum", "hesab", "hesap", "sifre", "google ile", "uye ol", "kayit ol"),
            starts("login", "log in", "sign in", "signin", "account", "password"),
            starts("conta", "senha", "logar", "cuenta", "iniciar sesion", "contrasena")
        ),
        FeedbackTopic.Progress to rx(
            starts("silindi", "silinmis", "sifirlan", "kaybold", "ilerleme", "seviyem dus", "levelim dus", "seviye dus", "kayit gitti"),
            starts("progress", "lost my", "deleted my", "reset my", "my level"),
            starts("perdi (?:meu|minha|tudo|o progresso)", "sumiu", "resetou", "se borro", "se reinicio", "perdi mi")
        ),
        FeedbackTopic.Online to rx(
            starts("baglanti", "baglan", "internet", "eslesm", "eslesem", "eslesti", "rakip bulun", "rakip gelm", "rakip yok", "sunucu", "cevrimici"),
            whole("oda(?:ya|da|dan|yi|lar\\w*|m|n|ni|si|sina|ki|kod\\w*)?"),
            starts("online", "server", "connect", "matchmak", "lobby"), whole("rooms?"),
            starts("conexao", "conectar", "servidor", "conexion"), whole("salas?")
        ),
        FeedbackTopic.Ads to rx(
            starts("reklam(?!siz)"), whole("ads"), starts("advert", "commercial", "anuncio", "propaganda", "publicidad")
        ),
        FeedbackTopic.Money to rx(
            whole("altin(?:lar\\w*|im\\w*|i|imi|imiz)?"), starts("satin al", "odeme", "ucret", "para (?:verdim|odedim|cekti|gitti)"),
            whole("gold", "coins?"), starts("purchase", "refund", "money", "paid"),
            whole("ouro", "moedas?", "oro", "monedas?"), starts("comprei", "reembolso", "dinheiro", "dinero")
        ),
        FeedbackTopic.Words to rx(
            starts("kelime", "sozcuk", "harf"), whole("words?", "letters?"), starts("spelling", "palavra", "letra", "palabra")
        ),
        FeedbackTopic.Drawing to rx(
            starts("ciz", "kalem", "silgi", "renk", "firca", "tuval"), starts("draw", "eraser", "brush", "canvas"), whole("pens?", "colou?rs?"),
            starts("desenh", "caneta", "borracha", "pincel", "dibuj", "lapiz", "borrador"), whole("cor(?:es)?")
        ),
        FeedbackTopic.Duel to rx(starts("duel")),
        FeedbackTopic.League to rx(
            whole("lig(?:de|e|i|in|ler\\w*|im\\w*|den)?", "ligas?"), starts("siralama", "league", "leaderboard", "rank", "clasificacion", "placar")
        ),
        FeedbackTopic.Chest to rx(
            whole("kasa(?:m|n|si|sini|lar\\w*|yi|dan|ya|da|mi|lari)?"), starts("sandik", "odul"), whole("chests?", "rewards?"),
            whole("baus?", "cofres?", "premios?"), starts("recompensa")
        ),
        FeedbackTopic.Sound to rx(
            whole("ses(?:i|ler\\w*|li|siz)?"), starts("muzik", "music", "audio", "musica", "sonido"), whole("sounds?", "som")
        ),
        FeedbackTopic.Pace to rx(
            starts("sure (?:yetmiyor|az|kisa|yetersiz|bitiyor|cok kisa)", "zaman (?:yetmiyor|az|kisa)"),
            whole("zor(?:luk\\w*|las\\w*|lu|du|dur)?", "kolay(?:las\\w*|di|dir)?"),
            starts("timer", "more time", "not enough time", "too (?:hard|difficult|easy|short|fast)"),
            starts("pouco tempo", "mais tempo", "muito (?:dificil|facil|rapido)", "poco tiempo", "mas tiempo", "muy (?:dificil|facil|rapido)"),
            whole("dificil")
        )
    )

    /** Words that say something does not work: "hata" (not "hatasız", not "hata yok"), "açılmıyor", "-amıyorum", "doesn't work"… */
    private val BROKEN = rx(
        starts("hata(?!siz)(?! ?yok)"), whole("bug(?:s|lar\\w*|li|ged|gy|lu)?"),
        starts("calismiyor", "calismadi", "calismaz", "acilmiyor", "acilmadi", "acilmaz", "olmuyor", "yuklenmiyor", "yuklenmedi",
            "gorunmuyor", "gozukmuyor", "cikmiyor", "gelmiyor", "gelmedi", "gitmiyor", "basmiyor", "tiklanmiyor", "kaydedilmedi",
            "kaydetmiyor", "sayilmadi", "sayilmiyor", "saymiyor", "verilmedi", "eklenmedi"),
        // Turkish "can't": yapamıyorum, giremiyorum, alamıyoruz; not the plain "don't" of anlamıyorum, istemiyorum, izlemiyorum
        "(?<![a-z])(?!anlam|istem|izlem|beklem|dinlem|soylem)[a-z]{2,}(?:amiyor|emiyor)(?:um|uz|sun|lar|du)?(?![a-z])",
        starts("error", "glitch", "doesnt work", "does not work", "not working", "doesnt load", "not loading", "broken", "cannot"), whole("wont", "cant"),
        whole("erro", "bugou", "bugado", "bugueado"), starts("nao (?:funciona|abre|carrega|consigo|entra|aparece)", "travando"),
        starts("no (?:funciona|abre|carga|puedo|entra|aparece)")
    )

    /** Words that ask for something new: "eklensin", "olsa güzel olur", "please add", "seria legal", "podrían"… */
    private val WISH = rx(
        starts("eklen(?:meli|sin|ebilir|se|ir mi)", "ekleyin", "ekler misiniz", "eklesen", "ekleyebilir", "keske", "oneri", "getirin", "gelsin",
            "yapar misiniz", "yapabilir misiniz", "olsa (?:iyi|guzel|harika|super|cok iyi|daha iyi)", "olmali", "olabilir mi", "isterdim", "istiyoruz"),
        starts("please add", "pls add", "plz add", "add (?:a|an|more|some|new|the|option|feature|mode)", "would be (?:nice|great|cool|good|awesome|fun)",
            "could you", "can you (?:add|make|put)", "suggest", "feature", "i wish", "should (?:add|have|be)"),
        starts("adicion", "coloquem", "seria (?:legal|bom|otimo|massa|incrivel|bem)", "poderiam", "sugest", "queria que", "deveriam"),
        starts("agreg", "anadan", "anadir", "seria (?:bueno|genial|bien)", "podrian", "sugerencia", "sugiero", "ojala", "deberian")
    )

    fun topicsOf(text: String): List<FeedbackTopic> {
        val f = fold(text)
        val found = TOPICS.filter { (_, re) -> re.containsMatchIn(f) }.map { it.first }
        return found.ifEmpty { listOf(FeedbackTopic.Other) }
    }

    fun kindOf(text: String, category: BugReportCategory, topics: List<FeedbackTopic> = topicsOf(text)): FeedbackKind {
        val f = fold(text)
        return when {
            BROKEN.containsMatchIn(f) || FeedbackTopic.Crash in topics || FeedbackTopic.Progress in topics -> FeedbackKind.Bug
            category == BugReportCategory.SUGGESTION || WISH.containsMatchIn(f) -> FeedbackKind.Suggestion
            else -> FeedbackKind.Complaint
        }
    }

    fun read(entry: BugReportEntry): TriagedFeedback {
        val text = entry.report.description
        val topics = topicsOf(text)
        return TriagedFeedback(entry, kindOf(text, entry.report.category, topics), topics)
    }

    // ------------------------------------------------------------------ alike

    private val STOP = setOf(
        // Turkish
        "bir", "biri", "bu", "bunu", "buna", "ve", "ile", "cok", "ama", "fakat", "icin", "gibi", "daha", "ben", "beni", "bana", "benim", "sen",
        "siz", "sizin", "biz", "bizim", "neden", "niye", "nasil", "her", "hep", "hic", "sey", "seyi", "kadar", "sonra", "once", "artik", "bile",
        "falan", "tane", "olan", "oldu", "olur", "olarak", "var", "yok", "lutfen", "acaba", "zaten", "simdi", "diye", "yani", "ise", "ki",
        "mi", "mu", "da", "de", "ne", "hem", "veya", "ya", "su", "sunu", "tum", "butun", "baya", "gercekten", "mesela",
        // English
        "the", "and", "for", "you", "your", "this", "that", "with", "are", "was", "but", "not", "have", "has", "when", "please", "very", "its",
        "can", "just", "they", "there", "what", "why", "how", "all", "any", "out", "get", "from", "too", "also", "really",
        // Portuguese and Spanish
        "que", "nao", "para", "com", "uma", "por", "mais", "muito", "esse", "essa", "isso", "meu", "minha", "voce", "voces", "ele", "ela",
        "los", "las", "del", "con", "una", "muy", "este", "esta", "eso", "porque", "pero", "como", "cuando", "quando", "tambem", "tambien",
        // the pieces of an address someone typed in
        "com", "net", "org", "www", "http", "https", "gmail", "hotmail", "outlook"
    )
    /** Words about the game itself, in every report and so in no one report's subject. */
    private val STOP_START = listOf("oyun", "uygulama", "karalak", "game", "app", "jogo", "juego", "aplicat", "aplicac")

    /** The words that carry a report's meaning, cut to their first five letters (Turkish adds its endings to the word). */
    fun stems(text: String): Set<String> = Regex("[a-z0-9]+").findAll(fold(text)).map { it.value }
        .filter { w -> w.length >= 3 && w !in STOP && STOP_START.none { w.startsWith(it) } && !w.all(Char::isDigit) }
        .map { it.take(5) }.toSet()

    fun similarity(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val shared = a.count { it in b }
        return shared.toDouble() / (a.size + b.size - shared)
    }

    private class Read(val t: TriagedFeedback) {
        val folded = fold(t.entry.report.description)
        val stems = stems(t.entry.report.description)
        val subjects = t.topics.filter { it != FeedbackTopic.Other }.toSet()
        val at = t.entry.report.submittedAtMillis
        val uid = t.entry.uid
    }

    /** Whether two reports say the same thing: the same text, mostly the same words, or the same player again soon after. */
    private fun alike(a: Read, b: Read): Boolean {
        if (a.folded.isNotEmpty() && a.folded == b.folded) return true
        if (a.stems.isNotEmpty() && a.stems == b.stems) return true
        val s = similarity(a.stems, b.stems)
        val shared = a.stems.count { it in b.stems }
        val sameSubject = a.subjects.any { it in b.subjects }
        // how much of the shorter one the longer one says too: a report with a few more words is still the same report
        val overlap = shared.toDouble() / minOf(a.stems.size, b.stems.size).coerceAtLeast(1)
        if (s >= 0.5 && shared >= 2) return true
        if (shared >= 2 && sameSubject && (s >= 0.3 || overlap >= 0.5)) return true
        val samePlayer = a.uid.isNotBlank() && a.uid == b.uid && kotlin.math.abs(a.at - b.at) <= SAME_PLAYER_MS
        return samePlayer && (s >= 0.2 || sameSubject)
    }

    /** The reports grouped with their look-alikes, newest first (a card is placed by its newest report). */
    fun clusters(entries: List<BugReportEntry>): List<FeedbackCluster> {
        val reads = entries.sortedByDescending { it.report.submittedAtMillis }.map { Read(read(it)) }
        val groups = mutableListOf<MutableList<Read>>()
        for (r in reads) {
            val home = groups.firstOrNull { g -> g.any { alike(r, it) } }
            if (home != null) home.add(r) else groups.add(mutableListOf(r))
        }
        return groups.map { g -> FeedbackCluster(g.map { it.t }) }
    }

    /**
     * The week up to [now]. [complete] says whether every report of the week was loaded: when the panel's page of reports
     * ends inside the week, the counts are only of its newest part and the screen says so.
     */
    fun week(clusters: List<FeedbackCluster>, now: Long, complete: Boolean): FeedbackWeek {
        val since = now - WEEK_MS
        val items = clusters.flatMap { it.items }.filter { it.entry.report.submittedAtMillis >= since }
        fun playersOf(list: List<TriagedFeedback>) = list.map { it.entry.uid.ifBlank { "#" + it.id } }.distinct().size
        val byTopic = FeedbackTopic.entries.filter { it != FeedbackTopic.Other }.mapNotNull { topic ->
            val about = items.filter { topic in it.topics }
            if (about.isEmpty()) null else TopicCount(topic, playersOf(about), about.size, about.count { it.kind == FeedbackKind.Bug })
        }
        return FeedbackWeek(
            reports = items.size,
            players = playersOf(items),
            kinds = FeedbackKind.entries.associateWith { k -> items.count { it.kind == k } },
            top = byTopic.sortedWith(
                compareByDescending<TopicCount> { it.players }.thenByDescending { it.reports }.thenByDescending { it.bugs }.thenBy { it.topic.ordinal }
            ).take(5),
            unsorted = items.count { it.topics == listOf(FeedbackTopic.Other) },
            complete = complete
        )
    }

    /** Everything the inbox shows, from the reports the panel loaded ([limit] is how many it asked for). */
    fun triage(entries: List<BugReportEntry>, now: Long, limit: Int): FeedbackTriageResult {
        val clusters = clusters(entries)
        val oldest = entries.minOfOrNull { it.report.submittedAtMillis } ?: now
        val complete = entries.size < limit || oldest < now - WEEK_MS
        return FeedbackTriageResult(clusters, week(clusters, now, complete))
    }

    // ------------------------------------------------------------------ GitHub

    /**
     * A report's words for a public page: e-mail addresses, phone numbers, links and @names hidden (an @name on GitHub
     * would ping whoever has it).
     */
    fun redact(text: String): String = text
        .replace(Regex("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+"), "[e-posta]")
        .replace(Regex("(?i)\\b(?:https?://|www\\.)\\S+"), "[bağlantı]")
        .replace(Regex("\\+?\\d[\\d\\s().-]{7,}\\d")) { m -> if (m.value.count(Char::isDigit) >= 9) "[telefon]" else m.value }
        .replace(Regex("(?<![\\w])@[\\w.]{2,}"), "[kullanıcı]")
        .trim()

    private fun day(millis: Long): String =
        DateTimeFormatter.ofPattern("d MMM yyyy", TR).format(Instant.ofEpochMilli(millis).atZone(ISTANBUL))

    private fun oneLine(text: String, max: Int): String {
        val t = redact(text).replace(Regex("\\s+"), " ").trim()
        if (t.length <= max) return t
        val cut = t.take(max).substringBeforeLast(' ', t.take(max))
        return cut.trimEnd(',', '.', ';', ':', '-', ' ') + "…"
    }

    fun issueTitle(c: FeedbackCluster): String =
        "Geri bildirim · ${c.kind.label}: ${c.topics.first().label} · ${oneLine(c.lead.entry.report.description, 60)}"

    /** Counts of a field, most common first: "2.4.0 ×2, 2.3.9". */
    private fun tally(values: List<String?>): String = values.filterNotNull().filter { it.isNotBlank() }.groupingBy { it }.eachCount()
        .entries.sortedByDescending { it.value }.take(6)
        .joinToString(", ") { (v, n) -> if (n > 1) "$v ×$n" else v }

    private fun cell(s: String) = s.replace("|", "\\|").ifBlank { "–" }

    fun issueBody(c: FeedbackCluster, quoted: Int = c.size): String {
        val first = c.items.minOf { it.entry.report.submittedAtMillis }
        val last = c.items.maxOf { it.entry.report.submittedAtMillis }
        val dates = if (day(first) == day(last)) day(last) else "${day(first)} – ${day(last)}"
        val sb = StringBuilder()
        sb.append("Oyunun içinden gelen geri bildirim (Ayarlar'daki Sorun Bildir), geliştirici panelinden açıldı.\n\n")
        sb.append("| | |\n|---|---|\n")
        sb.append("| Tür | ${c.kind.label} |\n")
        sb.append("| Konu | ${cell(c.topics.joinToString(", ") { it.label })} |\n")
        sb.append("| Kayıt | ${c.size} (${c.players} oyuncu) |\n")
        sb.append("| Tarih | $dates |\n")
        sb.append("| Sürüm | ${cell(tally(c.items.map { it.entry.appVersionName }))} |\n")
        sb.append("| Cihaz | ${cell(tally(c.items.map { it.entry.deviceModel }))} |\n\n")
        sb.append("### Oyuncuların yazdıkları\n\n")
        c.items.take(quoted).forEach { t ->
            val words = redact(t.entry.report.description).take(600)
            sb.append(words.lines().joinToString("\n") { "> $it" }).append('\n')
            sb.append("> — ").append(listOfNotNull(t.entry.appVersionName, t.entry.deviceModel, day(t.entry.report.submittedAtMillis)).joinToString(" · ")).append("\n\n")
        }
        if (quoted < c.size) sb.append("_Ve ${c.size - quoted} benzer kayıt daha (panelde)._\n\n")
        sb.append("### Yapılacaklar\n\n- [ ] Yeniden üret\n- [ ] Düzelt, test ekle\n- [ ] Yayınlanınca panelde \"Görüldü\" işaretle\n\n")
        sb.append("_Oyuncu kimlikleri eklenmedi; e-posta, telefon, bağlantı ve @adlar gizlendi._\n")
        return sb.toString()
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    /** GitHub's new-issue page with the title and the text filled in: nothing is sent until the developer presses the button there. */
    fun issueUrl(c: FeedbackCluster): String {
        val head = "$REPO/issues/new?title=${enc(issueTitle(c))}&body="
        var quoted = c.size
        var url = head + enc(issueBody(c, quoted))
        while (url.length > MAX_URL && quoted > 1) {
            quoted--
            url = head + enc(issueBody(c, quoted))
        }
        return url
    }
}
