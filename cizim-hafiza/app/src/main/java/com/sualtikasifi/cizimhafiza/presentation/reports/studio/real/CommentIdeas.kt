package com.sualtikasifi.cizimhafiza.presentation.reports.studio.real

import com.sualtikasifi.cizimhafiza.presentation.reports.console.OpenRouterClient
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.Backoff
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.KaralakVoice
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StrokeReplay
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioLang
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs.PackCopy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** A comment the assistant suggested for a "Tom Curtis" video: not in the video until it is picked. [type] is the kind of commenter it was written as; [voice] is "erkek", "kadin" or empty. */
data class CommentIdea(
    val id: String,
    val user: String,
    val text: String,
    val likes: String,
    val age: String,
    val type: String = "",
    val voice: String = ""
) {
    val key: String get() = StudioCopy.normalize(text)

    fun toComment(voiceId: String = ""): RealComment = RealComment(user = user, text = text, likes = likes, age = age, voiceId = voiceId)
}

/**
 * Writes 20 viewer comments for one "Tom Curtis" video: what the prompt asks (the video, the kinds of commenter, the
 * examples that set the taste, what not to repeat) and how the answer is cleaned, checked and told apart from the
 * comments already seen.
 */
object CommentIdeaRules {
    const val COUNT = 20
    const val CANDIDATES = 30
    const val MAX_WORDS = 22
    const val MAX_CHARS = 160
    const val USER_CHARS = 24
    /** The most earlier comments the prompt is told not to repeat, the most examples it is shown, the most disliked ones it is warned about. */
    const val AVOID_MAX = 60
    const val EXAMPLES_MAX = 8
    const val DISLIKED_MAX = 12

    /** The kinds of commenter: each of the 20 comments is written as a different one, so they do not all sound alike. */
    val TYPES = listOf(
        "şüpheci: gördüğüne inanmaz, mantıklı bir itiraz eder",
        "anlatıcı: bu nesneyle yaşadığı kısa, somut bir anıyı anlatır",
        "meslek sahibi: o işten biri gibi konuşur (biyolog, veteriner, tesisatçı…), bilgisini ciddiyetle yanlış ya da tuhaf kullanır",
        "aile ve çevre: annem, kardeşim, komşum ya da arkadaşım üzerinden bir cümle",
        "tek kelime ya da yarım cümle tepki",
        "ciddi yanlış bilgi: kendinden emin, tamamen yanlış bir iddia",
        "soru soran: cevabı olmayan ya da videonun kendisine dair garip bir soru",
        "izleyici itirafı: kaçıncı izleyişi, bunu neden izlediği, gece vakti hâli",
        "ters köşe: cümle bir yere gidiyormuş gibi başlar, başka yere biter",
        "gözlem: videodaki küçük bir ayrıntıyı yakalar, kimsenin fark etmediği şeyi söyler",
        "çizimi savunan: çizeni haklı bulur, çizimi ciddiye alır",
        "kıskanan ya da dalga geçen: hafif iğneleyici ama kırıcı değil"
    )

    const val SYSTEM = "Sen TikTok, Reels ve Shorts videolarının altına yazılan gerçek yorumları birebir taklit edebilen bir metin yazarısın: farklı yaşlarda, farklı mizahlarda, farklı yazım alışkanlıklarında onlarca ayrı insanı yazarsın. Klişeden ve yapay zeka kokusundan nefret edersin; yazdığın her yorum bir insan yazmış gibi durur. Çizen kişiyi asla küçümsemezsin."

    /** The prompt for one batch of [COUNT] comments for the video described by [facts]. */
    fun prompt(
        facts: String,
        topLine: String,
        examples: List<String>,
        avoid: List<String>,
        disliked: List<String>,
        lang: StudioLang,
        round: Int
    ): String = buildString {
        append("Dikey bir TikTok/Reels/Shorts videosunun altına gelmiş izleyici yorumları yazıyorsun. Bu yorumlar videoda ekranda kart olarak gösterilip seslendirilecek.\n")
        append("Video: oyuncunun birkaç saniyede yaptığı bir karalama (ekteki görsel) önce gerçek hâliyle ekrana geliyor; gerçek hâli ilk saniyede ani ve absürt bir hareket yapıyor. Köşede çizim bir kartta duruyor.\n")
        append("Bilinenler:\n").append(facts)
        if (topLine.isNotBlank()) append("- Videonun üstündeki yazı: “").append(topLine.trim()).append("”\n")
        append('\n')
        append("GÖREV: Önce \"candidates\" listesine $CANDIDATES farklı yorum adayı yaz (yalnızca metin, kısa). Sonra bunların arasından en iyi $COUNT tanesini, tam alanlarıyla \"comments\" listesine yaz.\n\n")
        append("YORUMCU TİPLERİ: $COUNT yorumun her biri aşağıdaki tiplerden BİRİYLE yazılsın; en az 8 farklı tip kullan, aynı tipten en çok 3 yorum olsun. Sırayı karıştır, en iyi yorumlar başa gelsin:\n")
        // each round starts the list somewhere else so a refresh leans on other kinds of commenter first
        val start = if (TYPES.isEmpty()) 0 else (round.coerceAtLeast(0) * 5) % TYPES.size
        TYPES.indices.forEach { i -> append("- ").append(TYPES[(start + i) % TYPES.size]).append('\n') }
        append('\n')
        append("İYİ YORUMUN ÖZELLİKLERİ:\n")
        append("- Bu videoya ve bu nesneye özgü: gerçek hâlinin huyundan, hareketinden, yerinden ya da insanın onunla bir anısından yürür. Başka videonun altına da yazılabilecek genel yorum (\"çok komik\", \"efsane\", \"bunu izledim\") yazma.\n")
        append("- Gerçek bir insan gibi: yazım ve ritim kişiden kişiye değişir. Yaklaşık üçte biri 1-3 kelime, çoğu 4-12 kelime, en fazla $MAX_WORDS kelime. Küçük harfle başlayan, noktasız, biraz dağınık yorumlar da olsun; ama yazım hatasını abartma, yorumların en çok beşte biri hatalı yazsın ve sesli okunabilsin.\n")
        append("- Yorumlar birbirine benzemez: aynı kelimeyle ya da aynı kalıpla başlayan iki yorum olmasın, hepsi aynı mizah yapısında olmasın.\n")
        append("- Sesli okunacak: emoji, hashtag, \"xD\", \"lol\", tekrar eden harf (\"çooook\") ve okunamayan kısaltma yok. Her yorum en çok 5 saniyede okunur.\n")
        append("- Çizeni küçümseme, kimseye hakaret etme; siyaset, din, ırk, cinsellik ve küfür yok. Gerçek kişi, ünlü ya da marka adı geçmesin.\n")
        append("- \"Tom Curtis\" adı hiçbir yorumda geçmez.\n")
        append("- Yorumun içinde çift tırnak (\") kullanma; gerekirse tek tırnak ya da tırnaksız yaz. Çıktı geçerli JSON olmalı.\n\n")
        append(RealRules.CRAFT).append("\n\n")
        if (examples.isNotEmpty()) {
            append("ZEVK ÖRNEKLERİ (geliştiricinin beğendiği gerçek yorumlar; tonu, uzunluğu ve doğallığı buradan al, cümlelerini ya da yapılarını KOPYALAMA):\n")
            examples.forEach { append("- ").append(it).append('\n') }
            append('\n')
        }
        if (disliked.isNotEmpty()) {
            append("BEĞENİLMEYEN YORUMLAR (bunlar gibi yazma):\n")
            disliked.forEach { append("- ").append(it).append('\n') }
            append('\n')
        }
        if (avoid.isNotEmpty()) {
            append("DAHA ÖNCE YAZILANLAR (bunları ve bunlara benzer olanları bir daha yazma):\n")
            avoid.forEach { append("- ").append(it).append('\n') }
            append('\n')
        }
        append("ALANLAR:\n")
        append("- \"user\": uydurma ama gerçekçi sosyal medya kullanıcı adı (3-24 karakter, boşluksuz, @ yok); küçük harf, nokta, alt çizgi ve rakamla; çeşitli olsun (ad.soyad, takma ad, rakamlı, alt çizgili). Gerçek kişi ya da marka adı olmasın.\n")
        append("- \"text\": yorum.\n")
        append("- \"likes\": beğeni sayısı; çoğu 3-400, birkaçı 1.000 üstü, nokta ile yazılmış (örn. \"5.605\"); en çok beğenilen yorum başta olsun. Aynı sayıyı tekrarlama.\n")
        append("- \"age\": yorumun yaşı: \"dk\", \"sa\", \"g\", \"h\" ya da \"ay\" ile (örn. \"3g\", \"5sa\"); beğenisi çok olan yorum daha eski olsun.\n")
        append("- \"voice\": yorumu yazanın sesi: \"erkek\" ya da \"kadin\".\n")
        append("- \"type\": yukarıdaki tiplerden hangisiyle yazdığın, 1-2 kelime (örn. \"anlatıcı\", \"ters köşe\").\n\n")
        append("Yalnızca şu JSON'u yaz:\n")
        append("{\"candidates\":[\"…\",\"…\"],\"comments\":[{\"user\":\"…\",\"text\":\"…\",\"likes\":\"…\",\"age\":\"…\",\"voice\":\"…\",\"type\":\"…\"}]}")
        append(KaralakVoice.promptNote(lang, "JSON anahtarları, \"voice\" ve \"age\" değerleri"))
    }

    private val EMOJI = Regex("[\\p{So}\\p{Cs}\\uFE0F\\u200D]")
    private val AGE = Regex("^\\d{1,2}(dk|sa|g|h|ay|y)$")

    /** "5605", "5,605" and "5.605" all become "5.605"; "2,1B" and the like stay as they are, cut to fit. */
    fun likes(raw: String): String {
        val s = raw.trim().replace(" ", "")
        val digits = s.replace(".", "").replace(",", "")
        if (digits.isNotEmpty() && digits.all { it.isDigit() } && digits.length <= 7) {
            return digits.toLong().toString().reversed().chunked(3).joinToString(".").reversed()
        }
        return s.take(8)
    }

    fun age(raw: String): String = raw.trim().lowercase().replace(" ", "").let { if (AGE.matches(it)) it else "" }

    private fun cleanUser(raw: String): String =
        raw.trim().trimStart('@').replace(Regex("\\s+"), "_").replace(Regex("[^\\p{L}\\p{N}._]"), "").take(USER_CHARS)

    private fun cleanText(raw: String): String {
        var t = raw.replace(EMOJI, "").replace(Regex("#\\S+"), "").replace(Regex("\\s+"), " ").trim().trim('"', '“', '”')
        val words = t.split(' ')
        if (words.size > MAX_WORDS) t = words.take(MAX_WORDS).joinToString(" ")
        return if (t.length <= MAX_CHARS) t else t.take(MAX_CHARS).substringBeforeLast(' ', t.take(MAX_CHARS)).trim()
    }

    private fun words(s: String): Set<String> = StudioCopy.normalize(s).split(' ').filter { it.length > 2 }.toSet()

    /** Whether two comments are the same one or say it in nearly the same words. */
    fun similar(a: String, b: String): Boolean {
        val na = StudioCopy.normalize(a)
        val nb = StudioCopy.normalize(b)
        if (na.isEmpty() || nb.isEmpty()) return false
        if (na == nb) return true
        val wa = words(a)
        val wb = words(b)
        if (wa.size < 3 || wb.size < 3) return false
        val common = wa.intersect(wb).size.toFloat()
        return common / wa.union(wb).size >= 0.6f
    }

    /**
     * The comment objects of the answer. A whole JSON answer is read as it is; an answer cut off in the middle (the
     * assistant ran out of room) or with a broken part still holds whole comments before the break: they are read one
     * by one. Null when not one comment object can be read.
     */
    fun commentObjects(text: String): List<JsonObject>? {
        val whole = StudioCopy.objectIn(text)?.let { o -> (o["comments"] as? JsonArray)?.mapNotNull { it as? JsonObject } }
        if (!whole.isNullOrEmpty()) return whole
        val from = text.indexOf('[', text.indexOf("\"comments\"").takeIf { it >= 0 } ?: return null)
        if (from < 0) return null
        val found = mutableListOf<JsonObject>()
        var depth = 0
        var inString = false
        var escaped = false
        var start = -1
        for (i in from + 1 until text.length) {
            val ch = text[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    ch == '\\' -> escaped = true
                    ch == '"' -> inString = false
                }
                continue
            }
            when (ch) {
                '"' -> inString = true
                '{' -> { if (depth == 0) start = i; depth++ }
                '}' -> if (depth > 0) {
                    depth--
                    if (depth == 0 && start >= 0) {
                        runCatching { kotlinx.serialization.json.Json.parseToJsonElement(text.substring(start, i + 1)) as? JsonObject }.getOrNull()?.let { found += it }
                        start = -1
                    }
                }
            }
        }
        return found.takeIf { it.isNotEmpty() }
    }

    /**
     * The answer read into comments, cleaned: no emoji or tags, within the length limits, not naming the series, no two
     * alike, and none like a comment of [seen] (the ones already suggested or in the video). [now] makes the ids.
     * Null when the answer is not the JSON asked for.
     */
    fun parse(text: String, seen: List<String>, now: Long): List<CommentIdea>? {
        val list: List<JsonObject> = commentObjects(text) ?: return null
        val out = mutableListOf<CommentIdea>()
        list.forEach { c ->
            fun str(k: String) = (c[k] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val body = cleanText(str("text"))
            val user = cleanUser(str("user"))
            if (body.isBlank() || user.length < 3) return@forEach
            if (PackCopy.namesSeries(body) || PackCopy.namesSeries(user)) return@forEach
            if (seen.any { similar(it, body) } || out.any { similar(it.text, body) } || out.any { it.user.equals(user, ignoreCase = true) }) return@forEach
            val voice = StudioCopy.normalize(str("voice")).let { if (it.startsWith("erkek")) "erkek" else if (it.startsWith("kad")) "kadin" else "" }
            out += CommentIdea("ci$now-${out.size}", user, body, likes(str("likes")).ifBlank { "12" }, age(str("age")).ifBlank { "1g" }, str("type").take(24), voice)
        }
        return out.take(COUNT)
    }
}

/** Writes a batch of comment suggestions with the assistant: one call, the drawing shown as a picture. */
class CommentDirector(private val client: OpenRouterClient, private val model: String, private val lang: StudioLang = StudioLang.Tr) {

    private companion object {
        const val ATTEMPTS = 2
        const val MAX_TOKENS = 9000
    }

    class Written(val ideas: List<CommentIdea>, val costUsd: Double?, val model: String?)

    suspend fun write(
        drawing: RealDrawing,
        facts: String,
        topLine: String,
        examples: List<String>,
        avoid: List<String>,
        disliked: List<String>,
        round: Int,
        now: Long
    ): Result<Written> = runCatching {
        val image = withContext(Dispatchers.Default) { StrokeReplay.png(drawing.strokes, 1f, 512) }
        val prompt = CommentIdeaRules.prompt(facts, topLine, examples, avoid, disliked, lang, round)
        // an answer that cannot be read (cut off, broken JSON) is asked for once more before the developer is told
        var cost: Double? = null
        var used: String? = null
        var ideas: List<CommentIdea> = emptyList()
        for (attempt in 1..ATTEMPTS) {
            val answer = Backoff.retrying {
                client.generate(CommentIdeaRules.SYSTEM, prompt, model, webSearch = false, images = listOf(image), json = true, temperature = 1.0, maxTokens = MAX_TOKENS)
            }.getOrThrow()
            cost = (cost ?: 0.0) + (answer.costUsd ?: 0.0)
            used = answer.model
            ideas = CommentIdeaRules.parse(answer.text, avoid, now) ?: emptyList()
            if (ideas.isNotEmpty()) break
        }
        if (ideas.isEmpty()) error("Asistan okunabilir yorum yazamadı (iki deneme); biraz sonra tekrar dene ya da Ayarlar'dan modeli değiştir.")
        Written(ideas, cost, used)
    }
}
