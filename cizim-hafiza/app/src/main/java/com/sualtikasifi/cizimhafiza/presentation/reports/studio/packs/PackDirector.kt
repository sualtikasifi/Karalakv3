package com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs

import com.sualtikasifi.cizimhafiza.presentation.reports.console.OpenRouterClient
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.Backoff
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.LineRules
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StrokeReplay
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioFormat
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioLang
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.WORD_LABEL_CHARS
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.isCurtis
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.isForgot
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.isReal
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryTimeline
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CurtisCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealRules
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RecentDrawing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * What the ready packs are written from and how the answer is read: the drawings shown, the prompt (the developer's
 * earlier videos, the rules of each format, the notes the picture prompt needs, the scene rules, the bar every line is
 * held to), and the answer cleaned and checked before it becomes [ContentPack]s.
 *
 * The rules of the picture notes ([RealRules.reveals]), of a "Tom Curtis" scene ([RealCopy.CURTIS_SCENE_RULES]) and of
 * the lines ([RealRules.CRAFT]) are the studio's own, so a pack opened in the studio is what its steps would have written.
 */
object PackCopy {
    /** The most drawings shown to the assistant at once, and how many of them are ones their drawer did not recognise when a Düello is asked for. */
    const val MAX_CANDIDATES = 8
    const val DUEL_CANDIDATES = 3
    /** Fewest points a drawing needs to be worth a video: a dot or a dash is not. */
    const val MIN_POINTS = 12
    /** How many packs one batch writes. */
    const val BATCH = 3
    /** The line over the top of a "Tom Curtis" video: read at a glance (see the studio's "Kanca ve seri" card). */
    const val TOP_LINE_WORDS = 6
    const val OPTIONS = 3
    const val TITLE_CHARS = 60
    const val WHY_CHARS = 300
    const val CAPTION_CHARS = 600
    const val HASHTAG_CHARS = 300
    /** YouTube allows 100 characters; a Short's title is cut off well before that on the phone. */
    const val YT_TITLE_CHARS = 100
    const val PINNED_CHARS = 150
    /** Each picture shown: large enough to count legs, small enough to keep the call cheap. */
    const val IMAGE_PX = 640

    val SYSTEM = """
        Sen Karalak çizim oyununun sosyal medya editörü ve kısa video metin yazarısın: TikTok, Reels ve Shorts'ta milyonlarca izlenen, doğal konuşma diliyle yazan, klişeden ve yapay zeka kokusundan nefret eden biri.
        Geliştiricinin kendi serileri için hazır video paketleri hazırlarsın: hangi çizim, ekranda ne yazacak, ne söylenecek, görselin ve klibin tarifi, gönderi metni. Görseli ve klibi geliştirici kendisi üretir, sesi kendisi verir; sen her şeyi yazarsın.
        Çizimleri olduğu gibi, süslemeden anlatırsın. Çizen kişiyi asla küçümsemezsin. Yalnızca istenen JSON'u yazarsın.
    """.trimIndent()

    /**
     * Drawings of the pool worth a pack: a word no video and no pack was about yet ([used], as [StudioCopy.normalize]
     * gives them), one drawing a word, enough lines to be a drawing, not in [skip]; with [unrecognizedOnly] only the
     * ones their own drawer did not recognise. In the pool's order (newest first), at most [max].
     */
    fun candidates(pool: List<RecentDrawing>, used: Set<String>, unrecognizedOnly: Boolean, max: Int, skip: Set<String> = emptySet()): List<RecentDrawing> {
        val seen = mutableSetOf<String>()
        return pool.filter { d ->
            val w = StudioCopy.normalize(d.word)
            w.isNotEmpty() && w !in used && d.id !in skip && d.strokes.sumOf { it.size } >= MIN_POINTS &&
                (!unrecognizedOnly || !d.correct) && seen.add(w)
        }.take(max)
    }

    /** The drawings for [slots]: [MAX_CANDIDATES] in all, of them up to [DUEL_CANDIDATES] unrecognised ones when a Düello is among them. */
    fun pick(pool: List<RecentDrawing>, used: Set<String>, slots: List<StudioFormat>): List<RecentDrawing> {
        val duels = if (slots.any { it.isForgot }) candidates(pool, used, unrecognizedOnly = true, max = DUEL_CANDIDATES) else emptyList()
        if (slots.all { it.isForgot }) return candidates(pool, used, unrecognizedOnly = true, max = MAX_CANDIDATES)
        val rest = candidates(pool, used + duels.map { StudioCopy.normalize(it.word) }, unrecognizedOnly = false, max = MAX_CANDIDATES - duels.size, skip = duels.map { it.id }.toSet())
        return rest + duels
    }

    /**
     * [slots] as the [shown] drawings allow: no more packs than drawings, and a Düello needs one its drawer did not
     * recognise; with none shown it becomes a "Tom Curtis" (a batch of Düellos only has nothing to write: empty).
     */
    fun fit(slots: List<StudioFormat>, shown: List<RecentDrawing>): List<StudioFormat> {
        val usable = when {
            slots.none { it.isForgot } || shown.any { !it.correct } -> slots
            slots.all { it.isForgot } -> emptyList()
            else -> slots.map { if (it.isForgot) StudioFormat.TomCurtis else it }
        }
        return usable.take(shown.size)
    }

    private fun label(f: StudioFormat): String = when {
        f.isCurtis -> "Tom Curtis"
        f == StudioFormat.RealOrganic -> "Gerçek Olsaydı (reklamsız)"
        f == StudioFormat.RealLife -> "Gerçek Olsaydı (reklam)"
        f == StudioFormat.ForgotOrganic -> "Düello (reklamsız)"
        f == StudioFormat.Forgot -> "Düello (reklam)"
        else -> f.title
    }

    private fun curtisRules(series: String, episode: Int): String = """
        [Tom Curtis] Dikey, döngüye giren, seslendirmesiz kısa video. Doğrudan çizimin GERÇEK hâliyle açılır: ilk 1,5 saniyede o şey ani ve absürt bir hareket yapar ve sesi duyulur, sonra gerçeği gibi doğal davranışını sürdürür; çizimdeki tuhaf şekli hiç bozulmaz. Üstte, videonun başından sonuna duran TEK satır kanca ("top_line") ve onun üstünde seri etiketi ${if (series.isNotBlank()) "(“$series • Bölüm $episode”)" else "(bölüm numarası)"} durur; köşede oyuncunun karalaması bir kartta, altında kelimesi ve kaç saniyede çizildiği yazar. Konuşma yok: yalnızca klibin kendi sesi ve müzik.
        Bu seride en iyi işleyen çizim: gerçek bir canlıya (hayvan, yaratık) ya da kendi kendine hareket eden, iş gören bir şeye dönüşebilecek, tuhaf ama kelimesi tanınan bir karalama; ilk 1,5 saniyedeki ani hareket onunla doğal olmalı.
        Tom Curtis paketinin alanları:
        - "top_line_candidates": önce 8 farklı kanca adayı yaz (soru, hüküm, itiraf, şüphe, rakam, karşılaştırma gibi farklı mekanizmalarla).
        - "top_line": adaylardan en iyisi. EN FAZLA ${TOP_LINE_WORDS} kelime, bir bakışta okunur. Kelimeyi tekrar etme (kartın altında yazıyor). Sonu söyleme, gerçek hâlinin neye benzediğini anlatma: izleyici "bu ne?" diye durup sonuna kadar izlemeli. Emoji, etiket, tırnak yok. "top_line_options": aynı kurallarla, top_line'dan farklı mekanizmalı en iyi 2 aday daha.
        - "word_label": video Türkçe değilse kelimenin videonun dilindeki karşılığı (tek ya da iki kelime); Türkçeyse boş bırak.
        - "joke" ve "motion": klibin sahnesi, aşağıdaki SAHNE KURALLARI'na göre. "joke": bu anın neden komik olduğunu anlatan TEK cümle; "motion": üç zaman aralığıyla yazılmış sahne (şeyin her aralıkta ne yaptığı, varsa ellerin ne yaptığı, ses). Görsel henüz yok: ChatGPT görseli çizimdeki duruşu ve yönü koruyacak, sen de çizimdeki yönü esas al.
        - Yorum kartı yazma: videoda okunan yorumlar gerçek izleyici yorumlarından seçilir.
        - "caption": stüdyonun bu seri için yazdığı açıklamanın tonunda: oyuncunun ağzından kaç saniyede çizdiğini söyler, "gerçek olsaydı" fikrini verir ve bir meydan okumayla biter (örnek: “${CurtisCopy.caption("kedi", 5, 0, StudioLang.Tr)}”); örneği kopyalama, bu tonda yeni bir tane yaz.
        - "Tom Curtis" serinin iç adıdır: videoda, açıklamada, etiketlerde, başlıkta ve sabit yorumda GEÇMEZ.
    """.trimIndent()

    private fun realRules(ad: Boolean): String = """
        [Gerçek Olsaydı] Dikey kısa video: oyuncunun karalaması oyun ekranında baştan çizilir, sonra aynı karalama gerçek bir fotoğrafa ve 8 saniyelik bir klibe dönüşür. Karalak üç cümle söyler (ElevenLabs ile seslendirilecek): açılışta kanca, klibin üstünde belgesel spikeri gibi ciddi bir anlatıcı cümlesi, sonda kapanış. Üç cümle de 8 saniyenin içinde söylenir.
        Gerçek Olsaydı paketinin alanları:
        - "hooks": EN FAZLA ${LineRules.HOOK_WORDS} kelimelik $OPTIONS kanca, en iyisi başta; sonu söylemez, "bu neye dönüşecek?" merakı bırakır; kelimenin gerçek hayattaki huyundan ya da hâlinden yürür.
        - "narrations": EN FAZLA ${LineRules.NARRATION_WORDS} kelimelik $OPTIONS anlatıcı cümlesi: sakin, kuru, tamamen ciddi bir doğa belgeseli sesi; tuhaf şeyi hiç şaşırmadan, uzman ciddiyetiyle anlatır; ünlem yok; "çizim", "çocuk", "oyun" demez.
        - "outros": EN FAZLA ${LineRules.CLOSING_WORDS} kelimelik $OPTIONS kapanış: ${if (ad) "izleyiciyi emirle değil meydan okumayla çizmeye davet eder; oyunun adı \"Karalak\" cümlede tam bir kez, en sonda geçer; \"indir\", \"link\", \"mağaza\" demez." else "izleyiciyi yorum yazmaya iten, ikiye bölen bir tepki ya da iddia; \"yorumlara yaz\" demez; uygulamayı indirmeye çağırmaz, site ya da mağaza adı vermez."}
        - Süreden söz eden satır, çizimin süresini tam olarak söyler.
        - Sahneyi yazma ("joke" ve "motion" boş kalsın): Gerçek Olsaydı'da sahne, görsel üretildikten sonra stüdyoda görsele bakılarak yazılır.
    """.trimIndent()

    private val DUEL = """
        [Düello] Karalak, çizen oyuncunun bile tanıyamadığı bir karalamayı tahmin etmeye çalışır; izleyici de birlikte tahmin eder, sonunda doğru kelime ve bir ödül kodu gelir. Karalak'ın cümleleri stüdyoda, kod ve ödül seçildikten sonra yazılır: sen yalnızca çizimi seç ve gönderi metnini yaz.
        Yalnızca "çizen bile bilemedi" işaretli çizimlerden seç. En iyisi, ilk bakışta bambaşka bir şeye benzeyen ama kelimesi öğrenilince "haa!" dedirten karalamadır. Düello paketinin açıklaması kelimeyi SÖYLEMEZ: izleyici tahmin edecek.
    """.trimIndent()

    private val POST = """
        Her paketin ortak alanları:
        - "slot": paketin numarası (yukarıdaki listeden); "index": seçtiğin çizimin numarası.
        - "title": fikrin 3–6 kelimelik Türkçe adı (geliştirici için).
        - "why": bu çizimi ve fikri neden seçtiğin, geçmiş videolarına göre TEK Türkçe cümle (hangi tutan videoya ya da kancaya benzediği, neden ondan farklı olduğu).
        - "caption": gönderi açıklaması, 1–2 cümle; merak ya da tartışma doğuran bir soruyla ya da meydan okumayla bitsin; videonun sonunu söylemesin. Link ya da "profilde" yazma: stüdyo ekler.
        - "hashtags": 5–6 etiket, #karalak dahil, boşlukla ayrılmış.
        - "yt_title": YouTube Shorts başlığı, en fazla 70 karakter, merak uyandıran; etiket yok.
        - "pinned_comment": hesabın videonun altına sabitleyeceği ilk yorum: izleyiciyi yorum yazmaya iten bir soru ya da iki seçenek; reklam ve link yok; en fazla 120 karakter.
    """.trimIndent()

    /** The "scene" bullet of the picture notes: the format's own, or both when the batch has both kinds of video. */
    private fun sceneRule(slots: List<StudioFormat>): String {
        val curtis = slots.any { it.isCurtis }
        val real = slots.any { it.isReal && !it.isCurtis }
        val head = "- \"scene\": "
        return when {
            curtis && real -> head + "Tom Curtis paketinde: " + RealRules.CURTIS_SCENE.removePrefix(head) + " Gerçek Olsaydı paketinde: " + RealRules.SCENE.removePrefix(head)
            curtis -> RealRules.CURTIS_SCENE
            else -> RealRules.SCENE
        }
    }

    /** The prompt for [slots] (one pack each) from the [shown] drawings, numbered as their pictures go along. */
    fun prompt(slots: List<StudioFormat>, shown: List<RecentDrawing>, profile: StyleProfile, lang: StudioLang): String = buildString {
        val pictures = slots.any { it.isReal }
        append("Geliştiricinin kısa video serileri için ").append(slots.size).append(" HAZIR PAKET hazırlıyorsun. Her paket ayrı bir video; geliştirici paketi stüdyoda açıp görseli ChatGPT'de, klibi Gemini'de üretecek, sesi ElevenLabs'te verecek ve birleştirecek.\n\n")
        append(PackStyle.prompt(profile)).append('\n')
        append("ÇİZİMLER: oyunun havuzundan ").append(shown.size).append(" karalama gösteriyorum; ekteki görseller sırayla 1'den ").append(shown.size).append("'e kadar:\n")
        shown.forEachIndexed { i, d ->
            append(i + 1).append(") “").append(d.word.trim().ifBlank { "?" }).append('”')
            if (d.seconds > 0) append(" · ").append(d.seconds).append(" sn")
            if (!d.correct) append(" · çizen bile bilemedi")
            append('\n')
        }
        append("\nPAKETLER (her pakette FARKLI bir çizim):\n")
        slots.forEachIndexed { i, f ->
            append(i + 1).append(". paket: ").append(label(f))
            if (f.isForgot) append(" (yalnızca “çizen bile bilemedi” işaretli bir çizim)")
            append('\n')
        }
        append("\nBİÇİMLER:\n")
        if (slots.any { it.isCurtis }) append(curtisRules(profile.series, profile.nextCurtisEpisode)).append("\n\n")
        if (slots.any { it == StudioFormat.RealOrganic }) append(realRules(ad = false)).append("\n\n")
        if (slots.any { it == StudioFormat.RealLife }) append(realRules(ad = true)).append("\n\n")
        if (slots.any { it.isForgot }) append(DUEL).append("\n\n")
        if (pictures) {
            append("GÖRSELİN TARİFİ (Tom Curtis ve Gerçek Olsaydı paketlerinde; ChatGPT'ye gidecek gerçekçi fotoğraf istemi bunlardan yazılır). Her şeyi TÜRKÇE yaz:\n")
            append(RealRules.reveals(sceneRule(slots))).append("\n\n")
        }
        if (slots.any { it.isCurtis }) append("SAHNE KURALLARI (Tom Curtis paketlerinin \"motion\" alanı için; 8 saniyelik tek çekimlik klip):\n").append(RealCopy.CURTIS_SCENE_RULES).append('\n')
        append(POST).append("\n\n")
        append("YAZILAN HER SATIR İÇİN (kanca, anlatıcı, kapanış, açıklama, sabit yorum):\n").append(RealRules.CRAFT).append("\n\n")
        append("Her paket yalnızca kendi biçiminin alanlarını içersin. Yalnızca şu JSON'u yaz:\n")
        append("{\"packs\":[{\"slot\":1,\"index\":1,\"title\":\"…\",\"why\":\"…\"")
        if (pictures) append(",\"kind\":\"…\",\"describe\":\"…\",\"parts\":[\"…\",\"…\"],\"material\":\"…\",\"size\":\"…\",\"scale_hint\":\"…\",\"fixed\":\"…\",\"scene\":\"…\"")
        if (slots.any { it.isCurtis }) append(",\"joke\":\"…\",\"motion\":\"…\",\"top_line_candidates\":[\"…\"],\"top_line\":\"…\",\"top_line_options\":[\"…\",\"…\"],\"word_label\":\"\"")
        if (slots.any { it.isReal && !it.isCurtis }) append(",\"hooks\":[\"…\"],\"narrations\":[\"…\"],\"outros\":[\"…\"]")
        append(",\"caption\":\"…\",\"hashtags\":\"…\",\"yt_title\":\"…\",\"pinned_comment\":\"…\"}]}")
        if (lang != StudioLang.Tr) {
            append("\n\nÖNEMLİ: \"top_line\", \"top_line_options\", \"word_label\", \"hooks\", \"narrations\", \"outros\", \"caption\", \"hashtags\", \"yt_title\" ve \"pinned_comment\" alanlarını ")
            append(lang.named).append(" yaz, o dili konuşan birinin doğal söyleyişiyle; kelime sınırları aynı. Diğer alanlar (title, why, görselin tarifi ve sahne) Türkçe kalsın. Türkçe verilen çizim kelimelerini ")
            append(lang.named).append(" karşılığıyla an.")
        }
    }

    private fun str(o: JsonObject, key: String): String = (o[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

    /** A list of lines, or one text with the lines in it. */
    private fun lines(o: JsonObject, key: String): List<String> = when (val e = o[key]) {
        is JsonArray -> e.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
        is JsonPrimitive -> e.contentOrNull.orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() }
        else -> emptyList()
    }

    private fun cut(s: String, max: Int): String = if (s.length <= max) s else s.take(max).substringBeforeLast(' ', s.take(max)).trim()

    /** Whether a text names the series by its inside name, which no viewer is ever shown. */
    fun namesSeries(s: String): Boolean = StudioCopy.normalize(s).replace(" ", "").contains("tomcurtis")

    /** Spoken or shown lines: cleaned as the studio cleans them, the time set to the drawing's, cut to [maxWords], no repeats. */
    private fun spoken(raw: List<String>, seconds: Int, maxWords: Int, maxChars: Int, count: Int): List<String> =
        raw.map { LineRules.fit(RealCopy.cleanHook(it, seconds, maxChars), maxWords) }
            .filter { it.isNotEmpty() && !namesSeries(it) }
            .distinctBy { StudioCopy.normalize(it) }
            .take(count)

    /** "#karalak #çizim": every tag with its #, no repeats, none naming the series, #karalak always among them. */
    fun tags(raw: String): String {
        val list = raw.split(Regex("[\\s,]+")).map { it.trim().trimStart('#') }.filter { it.isNotEmpty() && !namesSeries(it) }.map { "#$it" }
            .distinctBy { it.lowercase() }
        val all = if (list.none { it.equals("#karalak", ignoreCase = true) }) listOf("#karalak") + list else list
        return cut(all.joinToString(" "), HASHTAG_CHARS)
    }

    /**
     * An answer cut off in the middle (the assistant ran out of room) still holds whole packs before the cut: they are
     * read one by one, and the pack the cut went through is dropped. Null when not one pack is whole.
     */
    fun salvage(text: String): JsonObject? {
        val start = text.indexOf('[', text.indexOf("\"packs\"").takeIf { it >= 0 } ?: return null)
        if (start < 0) return null
        val whole = mutableListOf<JsonElement>()
        var depth = 0
        var inString = false
        var escaped = false
        var from = -1
        for (i in start + 1 until text.length) {
            val c = text[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{' -> { if (depth == 0) from = i; depth++ }
                '}' -> if (depth > 0) {
                    depth--
                    if (depth == 0 && from >= 0) {
                        runCatching { Json.parseToJsonElement(text.substring(from, i + 1)) }.getOrNull()?.let { whole += it }
                        from = -1
                    }
                }
            }
        }
        return if (whole.isEmpty()) null else JsonObject(mapOf("packs" to JsonArray(whole)))
    }

    /**
     * The answer read into packs, or null when it is not the JSON asked for. A pack is left out when its slot or its
     * drawing is not one asked for, when the drawing is already another pack's, or when a Düello got a drawing its
     * drawer did recognise. Every line is cleaned and cut to its limit.
     */
    fun parse(
        text: String,
        slots: List<StudioFormat>,
        shown: List<RecentDrawing>,
        lang: StudioLang,
        now: Long,
        costUsd: Double? = null,
        model: String? = null
    ): List<ContentPack>? {
        val o = StudioCopy.objectIn(text) ?: salvage(text) ?: return null
        val list = o["packs"] as? JsonArray ?: return null
        val takenDrawings = mutableSetOf<Int>()
        val takenSlots = mutableSetOf<Int>()
        val out = mutableListOf<ContentPack>()
        list.forEachIndexed { k, e ->
            val p = e as? JsonObject ?: return@forEachIndexed
            val slot = (p["slot"] as? JsonPrimitive)?.intOrNull ?: (k + 1)
            if (slot !in 1..slots.size || slot in takenSlots) return@forEachIndexed
            val format = slots[slot - 1]
            val index = ((p["index"] as? JsonPrimitive)?.intOrNull ?: return@forEachIndexed) - 1
            val d = shown.getOrNull(index) ?: return@forEachIndexed
            if (index in takenDrawings || (format.isForgot && d.correct)) return@forEachIndexed
            takenSlots += slot
            takenDrawings += index
            val seconds = d.seconds
            val reveal = if (format.isReal) PackReveal(
                kind = str(p, "kind").take(40), describe = str(p, "describe").take(800), parts = lines(p, "parts").joinToString("\n").take(1000),
                material = str(p, "material").take(400), place = str(p, "scene").take(400), size = str(p, "size").take(200),
                scaleHint = str(p, "scale_hint").take(200), fixed = str(p, "fixed").take(400)
            ).takeIf { it.filled || it.kind.isNotBlank() } else null
            var top = ""
            var topOptions = emptyList<String>()
            if (format.isCurtis) {
                val ideas = spoken(listOf(str(p, "top_line")) + lines(p, "top_line_options"), seconds, TOP_LINE_WORDS, RealCopy.HOOK_CHARS, OPTIONS)
                top = ideas.firstOrNull().orEmpty()
                topOptions = ideas.drop(1)
            }
            val plain = format.isReal && !format.isCurtis
            // what the viewer reads never names the series; a "Tom Curtis" pack falls back on the studio's own post text
            fun shown(s: String) = if (namesSeries(s)) "" else s
            val caption = shown(cut(str(p, "caption"), CAPTION_CHARS)).ifBlank { if (format.isCurtis) CurtisCopy.caption(d.word, seconds, 0, lang) else "" }
            val hashtags = str(p, "hashtags").takeIf { it.isNotBlank() }?.let(::tags).orEmpty()
                .let { if (format.isCurtis && it.split(' ').size < 2) CurtisCopy.hashtags(lang) else it }
            out += ContentPack(
                id = "pk$now-$slot",
                createdAt = now,
                format = format.name,
                lang = lang.name,
                title = cut(RealCopy.cleanHook(str(p, "title"), 0, TITLE_CHARS), TITLE_CHARS).ifBlank { d.word.trim() },
                why = cut(str(p, "why"), WHY_CHARS),
                drawing = PackDrawing.of(d),
                topLine = top,
                topLineOptions = topOptions,
                wordLabel = if (format.isCurtis && lang != StudioLang.Tr) cut(RealCopy.cleanHook(str(p, "word_label"), 0, WORD_LABEL_CHARS), WORD_LABEL_CHARS) else "",
                hooks = if (plain) spoken(lines(p, "hooks"), seconds, LineRules.HOOK_WORDS, RealCopy.HOOK_CHARS, OPTIONS) else emptyList(),
                narrations = if (plain) spoken(lines(p, "narrations"), seconds, LineRules.NARRATION_WORDS, RealCopy.NARRATION_CHARS, OPTIONS) else emptyList(),
                outros = if (plain) spoken(lines(p, "outros"), seconds, LineRules.CLOSING_WORDS, RealCopy.HOOK_CHARS, OPTIONS) else emptyList(),
                reveal = reveal,
                joke = if (format.isCurtis) cut(str(p, "joke"), 300) else "",
                scene = if (format.isCurtis) str(p, "motion").take(ContentPack.MOTION_CHARS) else "",
                caption = caption,
                hashtags = hashtags,
                ytTitle = shown(cut(RealCopy.cleanHook(str(p, "yt_title"), seconds, YT_TITLE_CHARS), YT_TITLE_CHARS)),
                pinned = shown(cut(str(p, "pinned_comment").trim('"', '“', '”'), PINNED_CHARS)),
                costUsd = costUsd,
                model = model
            )
        }
        return out
    }

    /**
     * "Hafıza Testi" is made in the studio from the pool without the assistant: its pack is the next episode, with the
     * post texts the format writes for it. The episode is given when the pack is opened (the one after the last made).
     */
    fun memoryPack(lang: StudioLang, nextEpisode: Int, now: Long): ContentPack {
        val count = MemoryTimeline.DEFAULT_COUNT
        return ContentPack(
            id = "pk$now-memory",
            createdAt = now,
            format = StudioFormat.Memory.name,
            lang = lang.name,
            title = "Hafıza Testi · sıradaki bölüm",
            why = "Tamamen stüdyoda üretilir: çizimler havuzdan dağıtılır, kanca bölüme göre sırayla değişir. Aç, önizle, üret.",
            caption = MemoryCopy.caption(lang, nextEpisode, count),
            hashtags = MemoryCopy.hashtags(lang),
            ytTitle = memoryTitle(lang, count),
            pinned = memoryPinned(lang)
        )
    }

    fun memoryTitle(lang: StudioLang, count: Int): String = when (lang) {
        StudioLang.Tr -> "$count çizimi ezberle: kaçını hatırlayacaksın?"
        StudioLang.En -> "Memorize $count drawings: how many will you remember?"
        StudioLang.Pt -> "Memorize $count desenhos: quantos você vai lembrar?"
        StudioLang.Es -> "Memoriza $count dibujos: ¿cuántos recordarás?"
    }

    fun memoryPinned(lang: StudioLang): String = when (lang) {
        StudioLang.Tr -> "Dürüst ol: kaç tanesini bildin? Sonuncusunu bilen var mı?"
        StudioLang.En -> "Be honest: how many did you get? Did anyone get the last one?"
        StudioLang.Pt -> "Sem mentir: quantos você acertou? Alguém acertou o último?"
        StudioLang.Es -> "Sé sincero: ¿cuántos acertaste? ¿Alguien acertó el último?"
    }
}

/** Writes a batch of packs with the assistant: one call, the drawings shown as pictures. */
class PackDirector(private val client: OpenRouterClient, private val model: String, private val lang: StudioLang = StudioLang.Tr) {

    class Written(val packs: List<ContentPack>, val costUsd: Double?, val model: String?)

    suspend fun write(slots: List<StudioFormat>, shown: List<RecentDrawing>, profile: StyleProfile, now: Long): Result<Written> = runCatching {
        require(slots.isNotEmpty()) { "Paket seçilmedi" }
        require(shown.isNotEmpty()) { "Havuzda yeni kelimeli çizim kalmadı; havuz yenilenince tekrar dene." }
        val images = withContext(Dispatchers.Default) { shown.map { StrokeReplay.png(it.strokes, 1f, PackCopy.IMAGE_PX) } }
        val prompt = PackCopy.prompt(slots, shown, profile, lang)
        val answer = Backoff.retrying {
            client.generate(PackCopy.SYSTEM, prompt, model, webSearch = false, images = images, json = true, temperature = 0.9, maxTokens = 16000)
        }.getOrThrow()
        val packs = PackCopy.parse(answer.text, slots, shown, lang, now, answer.costUsd, answer.model) ?: error("Yanıt okunamadı; tekrar dene.")
        if (packs.isEmpty()) error("Asistan kullanılabilir paket yazmadı; tekrar dene.")
        Written(packs, answer.costUsd, answer.model)
    }
}
