package com.sualtikasifi.cizimhafiza.presentation.reports.studio.real

import com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs.PackCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.console.OpenRouterClient
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.Backoff
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.KaralakVoice
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.LineRules
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StrokeReplay
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioLang
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Prepares "Gerçek Olsaydı" with the assistant: it looks at the chosen drawings and, for each, writes what
 * the picture and video prompts need (the drawing's shapes as drawn, a detailed little scene for the video), and a post text for the whole video.
 */
class RealDirector(private val client: OpenRouterClient, private val model: String, private val lang: StudioLang = StudioLang.Tr) {

    class Written(val reveals: List<RealReveal>, val caption: String, val hashtags: String, val costUsd: Double?, val model: String? = null)

    suspend fun describe(candidates: List<RealDrawing>, curtis: Boolean = false): Result<Written> = runCatching {
        val shown = candidates.take(MAX_CANDIDATES)
        require(shown.isNotEmpty()) { "Önce çizim seç" }
        val images = withContext(Dispatchers.Default) { shown.map { StrokeReplay.png(it.strokes, 1f, 768) } }
        val prompt = describePrompt(shown, curtis)
        // the picture and video prompts stay Turkish (they are pasted into ChatGPT and Gemini and corrected by hand); only the post text follows the language
        val note = if (lang == StudioLang.Tr) "" else "\n\nÖNEMLİ: \"caption\" ve \"hashtags\" alanlarını ${lang.named} yaz; \"describe\" Türkçe kalsın."
        val answer = Backoff.retrying { client.generate(SYSTEM, prompt + note, model, webSearch = false, images = images, json = true, temperature = 0.7, maxTokens = 4000) }.getOrThrow()
        val parsed = RealCopy.parsePicks(answer.text, shown.size) ?: error("Yanıt okunamadı; tekrar dene.")
        Written(
            reveals = parsed.reveals.map { r -> RealReveal(sampleId = shown[r.index].id, describe = r.describe, kind = r.kind, parts = r.parts, material = r.material, scene = r.scene) },
            caption = parsed.caption,
            hashtags = parsed.hashtags,
            costUsd = answer.costUsd,
            model = answer.model
        )
    }

    /** What the "Tarif" step asks about the [shown] drawings (numbered as the pictures go along). */
    internal fun describePrompt(shown: List<RealDrawing>, curtis: Boolean): String {
        val list = shown.mapIndexed { i, d -> "${i + 1}) ${d.word.ifBlank { "?" }}" + if (d.seconds > 0) " (${d.seconds} sn)" else "" }.joinToString("\n")
        val sceneRule = if (curtis) RealRules.CURTIS_SCENE else RealRules.SCENE
        return """
            Sana oyuncuların farklı kelimeler için birkaç saniyede yaptığı ${shown.size} çizimi gösteriyorum, sırayla 1'den ${shown.size}'e kadar numaralı. Çizimlerin kelimeleri:
            $list

            Her çizim için ("reveals"), çizim gerçek bir fotoğrafa ve sonra kısa bir videoya dönüşecek. Her şeyi TÜRKÇE yaz:
            ${RealRules.reveals(sceneRule).replace("\n", "\n            ")}
            Ayrıca üç videoyu birlikte anlatan TikTok/Reels açıklaması (1–2 cümle, soruyla bitsin) ve 5–6 Türkçe ağırlıklı etiket yaz.

            Yalnızca şu JSON'u yaz:
            {"reveals":[{"index":1,"kind":"…","describe":"…","parts":["…","…"],"material":"…","size":"…","scale_hint":"…","fixed":"…","scene":"…"}],"caption":"…","hashtags":"…"}
        """.trimIndent()
    }

    class Pitches(val pitches: List<ScenePitch>, val costUsd: Double?, val model: String?)

    /**
     * Three ideas for the video scene, written with the real picture in front of the assistant ([image], PNG bytes): see
     * [RealCopy.pitchPrompt] for the rules (one shot, one place, one person, the thing never changes shape, its real size).
     */
    suspend fun pitches(word: String, reveal: RealReveal, image: ByteArray, curtis: Boolean = false, idea: String = ""): Result<Pitches> = runCatching {
        val answer = Backoff.retrying {
            client.generate(SYSTEM, RealCopy.pitchPrompt(word, reveal, curtis, idea), model, webSearch = false, images = listOf(image), json = true, temperature = 1.0, maxTokens = 3500)
        }.getOrThrow()
        val ideas = RealCopy.parsePitches(answer.text) ?: error("Yanıt okunamadı; tekrar dene.")
        Pitches(ideas, answer.costUsd, answer.model)
    }

    class Lines(val lines: List<String>, val costUsd: Double?)

    /** Ideas for one of Karalak's lines in the video of [drawing] and its [reveal]: the hook, or the closing reaction. */
    suspend fun lines(kind: RealLine, drawing: RealDrawing, reveal: RealReveal, invite: Boolean = false, curtis: Boolean = false): Result<Lines> = when (kind) {
        RealLine.Hook -> hooks(drawing, reveal, curtis)
        RealLine.Narration -> narrations(drawing, reveal)
        RealLine.Outro -> outros(drawing, reveal, reveal.motion, reveal.hook.text, invite)
        // the end card's lines are ready-made, not written by the assistant
        RealLine.End -> Result.success(Lines(RealCopy.END_LINES, null))
    }

    /**
     * What the three spoken lines of a video are written from: the drawing's word and seconds, and, when the picture and
     * the notes about it exist, what it will turn into and what happens in the clip. The hook may be informed of all of it
     * but never gives the ending away.
     */
    private fun facts(drawing: RealDrawing, reveal: RealReveal, shapes: Boolean = true): String = buildString {
        append("- Kelime: \"").append(drawing.word.ifBlank { "?" }).append("\"\n")
        if (drawing.seconds > 0) append("- Çizim süresi: ").append(drawing.seconds).append(" saniye\n")
        if (reveal.kind.isNotBlank()) append("- Türü: ").append(reveal.kind).append('\n')
        if (shapes && reveal.describe.isNotBlank()) append("- Çizimin tuhaf şekli: ").append(reveal.describe).append('\n')
        if (reveal.size.isNotBlank()) append("- Gerçek boyutu: ").append(reveal.size).append('\n')
        if (reveal.scene.isNotBlank()) append("- Gerçek hâlinin yeri: ").append(reveal.scene).append('\n')
        if (reveal.motion.isNotBlank()) append("- Klipte olan: ").append(reveal.motion).append('\n')
    }

    /** What every spoken line is judged by: a professional's bar, and what makes a line sound written by a machine. */
    private val CRAFT = RealRules.CRAFT

    /**
     * Ten hooks, to pick one from: the line over the opening, in which the drawing is drawn again on the game's screen.
     * Written like a copywriter would: many candidates first, the best ten kept.
     */
    suspend fun hooks(opening: RealDrawing, reveal: RealReveal = RealReveal(opening.id), curtis: Boolean = false): Result<Lines> = runCatching {
        val image = withContext(Dispatchers.Default) { StrokeReplay.png(opening.strokes, 1f, 512) }
        val seconds = opening.seconds
        val prompt = """
            Kısa bir TikTok/Reels videosunun ilk 2–3 saniyesi için KANCA yazıyorsun: ekranda duran ve seslendirilen tek bir cümle.
            ${if (curtis) "Video doğrudan gerçek nesnenin görüntüsüyle açılıyor; bir oyuncunun birkaç saniyede yaptığı karalama (ekteki görsel) köşede küçük bir kartta duruyor ve ekranda süresi yazıyor. Kanca yalnızca SES olarak, ilk iki saniyede, görüntünün üstünde söylenir; ekranda yazı olarak çıkmaz. İzleyici gerçek nesnenin neden bu kadar tuhaf göründüğünü ve çizimle ne ilgisi olduğunu merak etmeli." else "Video şöyle açılıyor: bir oyuncunun çizim oyununda birkaç saniyede yaptığı karalama (ekteki görsel) oyun ekranında baştan çiziliyor; sonra aynı karalama gerçek bir fotoğrafa ve 8 saniyelik bir videoya dönüşüyor. İzleyici çizimin neye dönüştüğünü kancadan sonra görecek."}
            Bilinenler:
            ${facts(opening, reveal)}
            Kancanın tek işi: ilk saniyede durdurmak ve videoyu sonuna kadar izletmek. İzleyici kancayla beraber "bu neye dönüşecek?" diye merak etmeli. Kancada çizimin çizgilerini ya da şeklini sayma; kelimenin gerçek hayattaki huyundan ya da hâlinden yürü.

            $CRAFT

            Önce "candidates" listesine 16 farklı aday yaz (her biri tek kısa cümle), sonra yukarıdaki testi ve kuralları en iyi geçen $HOOK_COUNT tanesini "hooks" listesine yaz; en iyisi başta olsun.
            Kurallar:
            - Türkçe, konuşma dilinde; EN FAZLA ${LineRules.HOOK_WORDS} kelime (yaklaşık 1,5 saniye: video toplam 8 saniye, kanca, anlatıcı ve kapanış hepsi bu sürenin içinde söyleniyor). Emoji, etiket, tırnak yok.
            - ${if (seconds > 0) "Süreden söz edersen tam olarak $seconds saniye de, başka bir sayı yazma. Süre güçlü bir malzeme: kısa süreyi tuhaf sonuçla yan yana koyabilirsin." else "Süre bilinmiyor: saniyeden ya da süreden hiç söz etme."}
            - Sonu söyleme: gerçek hâlinin neye benzediğini anlatma.
            - Çizeni küçümseme, kimseyle alay etme; komiklik çizimin kendi tuhaflığından gelsin.

            Yalnızca şu JSON'u yaz:
            {"candidates":["…","…"],"hooks":["…","…"]}
        """.trimIndent()
        val answer = Backoff.retrying {
            client.generate(WRITER, prompt + KaralakVoice.promptNote(lang, "JSON anahtarları"), model, webSearch = false, images = listOf(image), json = true, temperature = 1.0, maxTokens = 2500)
        }.getOrThrow()
        val hooks = RealCopy.parseHooks(answer.text, seconds)
        if (hooks.isEmpty()) error("Kancalar okunamadı; tekrar dene.")
        Lines(hooks, answer.costUsd)
    }

    /**
     * "Tom Curtis": ideas for the one line over the top of the video, in the series' own rules (a glance's read, no word of
     * the drawing, no ending given away). With the developer's own [idea] (a rough text of theirs) the lines are made
     * from it: cleaner, shorter, the idea kept. [avoid] are lines written before, so a new try is another line.
     */
    suspend fun topLines(drawing: RealDrawing, reveal: RealReveal, idea: String = "", avoid: List<String> = emptyList()): Result<Lines> = runCatching {
        val image = withContext(Dispatchers.Default) { StrokeReplay.png(drawing.strokes, 1f, 512) }
        val seconds = drawing.seconds
        val happens = reveal.motion.trim().take(500)
        val own = idea.trim().replace('\n', ' ')
        val prompt = """
            Dikey bir TikTok/Reels/Shorts videosunun ÜSTÜNDE videonun başından sonuna duran TEK satır KANCA yazıyorsun.
            Video doğrudan çizimin gerçek hâliyle açılıyor: bir oyuncunun birkaç saniyede yaptığı karalama (ekteki görsel) köşede küçük bir kartta duruyor ve altında kelimesi, süresi yazıyor; gerçek hâli ise ilk saniyede ani ve absürt bir hareket yapıyor. Konuşma yok; kanca yalnızca yazı olarak okunur.
            Bilinenler:
            ${facts(drawing, reveal)}
            ${if (happens.isNotEmpty()) "Klipte olan: $happens" else ""}
            Kancanın tek işi: izleyiciyi "bu ne?" diye durdurmak ve videoyu sonuna kadar izletmek. Kelimeyi tekrar etme (kartın altında yazıyor), gerçek hâlinin neye benzediğini ya da sonu söyleme; çizimin çizgilerinden ya da şeklinden söz etme.
            ${if (own.isNotEmpty()) "GELİŞTİRİCİNİN YAZDIĞI METİN (kancayı bundan yürüt): “$own”\nBu metnin fikrini, ayrıntılarını ve tonunu koru; onu daha temiz, daha kısa, daha akılda kalan ve profesyonel bir kanca satırına çevir. Metinde sonu söyleyen ya da kelimeyi tekrar eden bir yer varsa onu kancaya taşıma." else ""}
            ${if (avoid.isNotEmpty()) "Daha önce yazılanlar (bunlara benzeme): ${avoid.joinToString(" | ") { "“$it”" }}" else ""}

            $CRAFT

            Önce "candidates" listesine 10 farklı aday yaz (soru, hüküm, itiraf, şüphe, rakam, karşılaştırma gibi farklı mekanizmalarla), sonra testi ve kuralları en iyi geçen $HOOK_COUNT tanesini "hooks" listesine yaz; en iyisi başta olsun.
            Kurallar:
            - EN FAZLA ${PackCopy.TOP_LINE_WORDS} kelime, bir bakışta okunur. Emoji, etiket, tırnak yok.
            - ${if (seconds > 0) "Süreden söz edersen tam olarak $seconds saniye de, başka bir sayı yazma." else "Süre bilinmiyor: saniyeden ya da süreden söz etme."}
            - Çizeni küçümseme, kimseyle alay etme.

            Yalnızca şu JSON'u yaz:
            {"candidates":["…","…"],"hooks":["…","…"]}
        """.trimIndent().replace(Regex("\n{3,}"), "\n\n")
        val answer = Backoff.retrying {
            client.generate(WRITER, prompt + KaralakVoice.promptNote(lang, "JSON anahtarları"), model, webSearch = false, images = listOf(image), json = true, temperature = 1.0, maxTokens = 2500)
        }.getOrThrow()
        val lines = RealCopy.parseHooks(answer.text, seconds).map { LineRules.fit(it, PackCopy.TOP_LINE_WORDS) }.filter { it.isNotBlank() }
        if (lines.isEmpty()) error("Kanca yazıları okunamadı; tekrar dene.")
        Lines(lines, answer.costUsd)
    }

    /**
     * Five ideas for the narrator over the clip, as a deadpan nature-documentary voice: the funny is in how seriously
     * the odd thing is explained, so the comedy is written here and not left to the video model.
     */
    suspend fun narrations(drawing: RealDrawing, reveal: RealReveal): Result<Lines> = runCatching {
        val prompt = """
            Kısa bir TikTok/Reels videosunda, gerçek görünümlü 8 saniyelik klibin üstünde duyulacak ANLATICI cümlesini yazıyorsun.
            Klip, bir çocuğun çiziminin GERÇEK hâli: izleyici klipte gerçek nesneyi ve olanı görüyor, çizimi değil. Bilinenler:
            ${facts(drawing, reveal, shapes = false)}
            Anlatıcı bir doğa belgeseli spikeri gibi konuşur: sakin, otoriter, kuru, tamamen ciddi. Komiklik, tuhaf şeyi hiç şaşırmadan, uzman bir ciddiyetle anlatmasından gelir; kendisi komik olmaya çalışmaz, espri yapmaz, ünlem kullanmaz.
            Anlatıcının işi tek: klipte olanı (nesnenin gerçek hâlini, davranışını, ona verilen tepkiyi) belgesel diliyle ciddiyetle yorumlamak. Çizimin çizgilerinden ya da şeklinden bahsetme.

            $CRAFT
            Anlatıcıya özel:
            - Tek bir kuru, somut, bu nesneye özgü gözlem en iyisidir; büyük laf etme. Belgesel kalıplarına ("bilim insanları", "kimse bilmiyor", "hâlâ çözülemedi") yaslanma.
            - Klipte olmayan bir şey uydurma.

            Önce "candidates" listesine 12 farklı aday yaz, sonra en iyi $NARRATION_COUNT tanesini "narrations" listesine yaz; en iyisi başta olsun.
            Kurallar:
            - Türkçe, konuşma dilinde; EN FAZLA ${LineRules.NARRATION_WORDS} kelime (yaklaşık 3 saniye; video toplam 8 saniye, kanca ve kapanış da bu sürenin içinde söyleniyor). Tek kısa cümle ya da iki çok kısa cümle. Emoji, etiket, tırnak, ünlem yok.
            - Nesneyi ya da hayvanı gerçekmiş gibi anlat; "çizim", "çocuk" ya da "oyun" deme.
            - Kimseyle alay etme; ciddiyetini hiç bozma.

            Yalnızca şu JSON'u yaz:
            {"candidates":["…","…"],"narrations":["…","…"]}
        """.trimIndent()
        val answer = Backoff.retrying {
            client.generate(WRITER, prompt + KaralakVoice.promptNote(lang, "JSON anahtarları"), model, webSearch = false, images = emptyList(), json = true, temperature = 1.0, maxTokens = 2500)
        }.getOrThrow()
        val lines = RealCopy.parseNarrations(answer.text, 0)
        if (lines.isEmpty()) error("Anlatıcı cümleleri okunamadı; tekrar dene.")
        Lines(lines, answer.costUsd)
    }

    /**
     * Five ideas for the closing, said over the clip's last seconds: a real reaction to what happened, and an invitation
     * to argue in the comments, because a divided audience comments.
     */
    suspend fun outros(drawing: RealDrawing, reveal: RealReveal, scene: String, hook: String, invite: Boolean = false): Result<Lines> = runCatching {
        val seconds = drawing.seconds
        val happens = scene.trim().ifBlank { "Çizimin gerçek hâli sakin, gerçekçi bir mekânda duruyor ve kısa, komik bir an yaşanıyor" }
        val prompt = """
            Kısa bir TikTok/Reels videosunun SON 2 saniyesinde söylenecek KAPANIŞ cümlesini yazıyorsun.
            Video: oyunda birkaç saniyede yapılmış bir karalama çiziliyor${if (hook.isNotBlank()) "; ekranda ve sesli olarak \"${hook.trim()}\" söyleniyor" else ""}; sonra karalamanın gerçek hâli 8 saniyelik bir videoda gösteriliyor. Videoda olan: $happens.
            Video bitince son kare donuyor, bu cümle söyleniyor, sonra video başa dönüyor. Bilinenler:
            ${facts(drawing, reveal, shapes = false)}
            ${if (invite) "Kapanışın işi: izleyiciyi ÇİZMEYE davet etmek, ama emirle değil meydan okumayla: gördüğü tuhaf çizimden sonra \"bundan kötüsünü / daha iyisini sen çiz\" dedirtmek. Gerçek bir insan gibi dur: kısa bir tepki ya da meydan okuma, sonunda oyunun adı Karalak." else "Kapanışın işi: izleyiciyi YORUM yazmaya itmek. Bunun en iyi yolu, izleyiciyi iki tarafa bölen ya da bir şeyi tartışmaya açan bir cümledir (bir tercih, bir puan, bir iddia, \"sen olsan\" sorusu). Gerçek bir insan tepkisi gibi dur: önce kısa bir tepki ya da hüküm, sonra isteğe göre soru."}

            $CRAFT
            Kapanışa özel:
            ${if (invite) "- Oyunun adı \"Karalak\" cümlede TAM BİR KEZ, en sonda geçsin (\"Bundan kötüsünü çizebilir misin? Karalak.\", \"Sen de çiz. Karalak'ta.\"). Bir meydan okuma ya da davet olsun; \"indir\", \"mağaza\", \"link\" deme." else "- \"Yorumlara yaz\" demeden yorum yazdır: iki seçenek ya da bir iddia ver (\"Bunu yer miydin yoksa saklar mıydın?\", \"Bence bu en az 7. Sence?\")."}
            ${if (hook.isNotBlank()) "- En az biri videonun başındaki kancaya bağlansın; video başa dönünce cümle devam ediyormuş gibi olsun." else ""}

            Önce "candidates" listesine 10 farklı aday yaz, sonra en iyi $OUTRO_COUNT tanesini "outros" listesine yaz; en iyisi başta olsun.
            Kurallar:
            - Türkçe, konuşma dilinde; EN FAZLA ${LineRules.CLOSING_WORDS} kelime (yaklaşık 2 saniye). Emoji, etiket, tırnak yok.
            - ${if (seconds > 0) "Süreden söz edersen tam olarak $seconds saniye de." else "Saniyeden ya da süreden söz etme."}
            ${if (invite) "- Mağaza ya da site adı verme; yalnızca oyunun adı Karalak geçebilir." else "- Uygulamayı indirmeye çağırma, site ya da mağaza adı verme."}
            - Çizeni küçümseme, kimseyle alay etme.

            Yalnızca şu JSON'u yaz:
            {"candidates":["…","…"],"outros":["…","…"]}
        """.trimIndent()
        val answer = Backoff.retrying {
            client.generate(WRITER, prompt + KaralakVoice.promptNote(lang, "JSON anahtarları"), model, webSearch = false, images = emptyList(), json = true, temperature = 1.0, maxTokens = 2000)
        }.getOrThrow()
        val outros = RealCopy.parseOutros(answer.text, seconds)
        if (outros.isEmpty()) error("Kapanışlar okunamadı; tekrar dene.")
        Lines(outros, answer.costUsd)
    }

    private companion object {
        /**
         * Who writes the three spoken lines: a professional short-video copywriter, not the mascot. Karalak only says them
         * (in the voice that is set); a cute persona made them sound like a chatbot trying to be fun.
         */
        const val WRITER = "Sen deneyimli bir kısa video metin yazarısın: TikTok ve Reels'te milyonlarca izlenen, doğal konuşma diliyle yazan, klişeden ve yapay zeka kokusundan nefret eden biri. Yazdığın cümleler sesli okunacak; bir insan yazmış gibi durmalı, hiçbir zaman reklam ya da yapay zeka metni gibi değil. Çizen kişiyi asla küçümsemezsin."
        const val NARRATION_COUNT = RealCopy.NARRATION_COUNT

        const val HOOK_COUNT = RealCopy.HOOK_COUNT
        const val OUTRO_COUNT = RealCopy.OUTRO_COUNT
        const val MAX_CANDIDATES = 6

        val SYSTEM = """
            Sen Karalak çizim oyununun sosyal medya editörüsün. Çocuk çizimlerinin "gerçek olsaydı" hâlini gösteren kısa videolar için hazırlık yapıyorsun.
            Çizimleri olduğu gibi, süslemeden ve düzeltmeden anlatırsın. Çizen kişiyi asla küçümsemezsin.
        """.trimIndent()
    }
}

/**
 * What the "Tarif" step and the studio's ready packs (see packs.PackDirector) ask of a drawing before its picture is made,
 * and what every spoken or written line is judged by: written once so both stay the same.
 */
internal object RealRules {
    /** Where the photo is taken: one real, ordinary place that suits the drawing. */
    const val SCENE = "- \"scene\": fotoğrafın çekildiği TEK, gerçek, sıradan mekân ve yüzey, tek kısa cümle (ör. \"bir muayene masasının paslanmaz çelik yüzeyinin üstü\"; hayvansa doğal yaşam alanı). Çizime ya da kelimeye uygun, abartısız olsun;"

    /** "Tom Curtis": the place where the real thing naturally lives or works, since the video shows it doing just that there. */
    const val CURTIS_SCENE = "- \"scene\": fotoğrafın çekildiği TEK, gerçek mekân: bu şeyin gerçek karşılığının doğal olarak bulunduğu ve yaşadığı ya da iş gördüğü yer ve yüzey, tek kısa cümle. Videoda bu şey orada, gerçeği gibi doğal davranışını yapacak; bu yüzden mekân o davranışa yer verecek kadar açık olsun, abartısız ve sıradan;"

    /** The notes each drawing gets before its picture is made, one bullet a line; [sceneRule] is [SCENE] or [CURTIS_SCENE]. */
    fun reveals(sceneRule: String): String = """
        - "kind": çizimin kelimesi hangisi: "nesne" (şırınga, mikrodalga, saz gibi cansız şeyler), "canlı" (hayvan, insan, yaratık), "yiyecek" (nar, pizza, çay gibi yenen ya da içilen) ya da "bitki" (ağaç, çiçek). Yalnızca bu dört sözcükten birini yaz. Nesnenin, yiyeceğin ve bitkinin gözü, yüzü, ağzı, kolu, bacağı OLMAZ; bunlara canlı gibi davranma;
        - "parts": çizimin her ana parçasını kelimenin GERÇEK bir parçasına bağlayan 3–6 kısa satır, "çizilen parça → gerçek parça" biçiminde (ör. şırınga için: "uzun dikey dikdörtgen gövde → şeffaf plastik silindir", "üstten çıkan ince düz çizgi → pistonun ince kolu", "alttaki yatay T → piston başı"). Satırın sağ tarafına türün teknik ya da bilimsel parça adını (karapaks, plastron, ön/arka yüzgeç, tarsus gibi) YAZMA; yalnızca o çizilmiş parçanın malzemesini ve dokusunu yaz (ör. "geniş kubbe → sert, kemikli, pürüzlü kabuk yüzeyi", "uzun oval çıkıntı → esnek, pullu deri kaplı uzun bir uzuv"). Parçayı çizimdeki adıyla (kubbe, çıkıntı, çubuk, halka) an, türün bildiğin hâline çevirme. Çizimde olmayan parçayı yazma;
        - "material": o şeyin gerçekte yapıldığı malzemeler, tek kısa cümle (ör. "şeffaf plastik silindir, siyah kauçuk piston, ince metal uç"; canlıysa tüy, deri, pul ya da kabuk türü);
        - "size": o şeyin GERÇEK boyutu, kısa ve somut (ör. "yaklaşık 15 cm, avuca sığar"; mikrodalga için "tezgâha sığan, yaklaşık 45 cm genişlikte"). "scale_hint": fotoğrafta yanında durup boyutunu belli edecek küçük, tanıdık bir şey (ör. "yanında bir tükenmez kalem");
        - "fixed": bu şeyin ASLA değişmeyen özellikleri, tek cümle (ör. "sert plastik ve metal: bükülmez, esnemez, kendiliğinden hareket etmez"). Canlıysa gerçek bedeni çizimdeki beden olsun;
        $sceneRule
        - "describe": çizimin ENVANTERİ: çizimdeki her parçayı tek tek, çizildiği gibi say; yorum yapma, düzeltme yapma. Sırayla yaz: (1) gövde/kabuk: şekli, en yüksek noktasının neresinde olduğu (sol/orta/sağ), eğimleri, düz mü eğri mi; (2) baş: var mı, nerede (alt/üst, sol/sağ), ne kadar büyük, gövdeye göre, göz ya da ağız çizilmiş mi; (3) her uzuv ayrı ayrı: kaç tane olduğunu SAY (iki kez say), her birinin yeri (sol/orta/sağ, alt/üst), yönü ve biçimi (uzun yaprak, sivri uçlu, yuvarlak uçlu), boyu gövdeye göre; (4) kuyruk ve diğer parçalar; (5) çizimde OLMAYANLAR: göz, ağız, boyun, desen, plaka, benek, kuyruk gibi çizilmemiş şeyleri açıkça yaz ("gözü yok", "kabuğunda desen yok"). "düzgün", "güzel", "simetrik", "normal", "klasik" gibi değerlendirme sözcükleri YASAK; asimetri, eğrilik ve tuhaflıkları olduğu gibi yaz. Örnek biçim (başka bir çizim için): "uzun düz dikdörtgen bir gövde; sol altta iki ince bacak, sağ altta tek bacak, toplam üç; küçük yuvarlak bir baş, sağ üstte, gözü yok; kuyruğu yok". Gerçeğe dönüştürülürken bu envanter korunacak.
    """.trimIndent()

    /** What every spoken line is judged by: a professional's bar, and what makes a line sound written by a machine. */
    val CRAFT = """
        Bir metin yazarı gibi çalış: önce çok aday yaz, sonra yalnızca en iyilerini bırak. Seçerken şu testi uygula: "Bunu kaydırırken durup bir kez daha bakar mıyım?"
        İyi satırın özellikleri:
        - Somut: GERÇEK nesnenin ya da olayın kendisine dair bir ayrıntı taşır (golf sopası, çaresiz top, iki santim kala vazgeçen delik gibi); her videoya uyabilecek genel cümle yazma.
        - Çizimin ÇİZGİLERİNDEN, şeklinden, kaç parça ya da bacak olduğundan, "oval", "hat", "hız çizgisi" gibi geometriden ASLA söz etme: izleyici çizimi değil gerçek nesneyi ve olanı görüyor. Çizim bir karalama; ona bakıp teknik yorum yapmak sıkıcı ve yanlış çıkar.
        - Cevapsız bir soru ya da tamamlanmamış bir tespit bırakır; izleyici cevabı görmek için kalır. Ama cevabı vermez.
        - Bir bakış açısı vardır: etiket koymaz, hüküm verir, şüphelenir, ciddiyetle yanlış bir şey iddia eder ya da bir iddiada bulunur.
        - İnsan konuşması gibi akar: kısa cümleler, doğal ritim, günlük söyleyiş; yazı dili ya da reklam dili değil.
        Yapay zeka gibi durmasının ve amatörce görünmesinin işaretleri; bunlardan KAÇIN:
        - "inanılmaz", "muhteşem", "harika", "şok", "efsane", "bunu görmelisin", "hazır mısın", "şaşıracaksın", "sen de dene", "bakalım", "işte", "gerçekten", "kesinlikle"
        - Ünlem işareti yığmak, her cümleyi soruyla bitirmek, "Gerçek olsaydı nasıl olurdu?" gibi bilinen kalıplar, "bu çizim" diye başlamak
        - Her aday aynı yapıda olmasın: soru, hüküm, itiraf, şüphe, mini hikâye, rakam, karşılaştırma gibi farklı mekanizmaları karıştır.
        ÖZGÜN ve komik ol; kalıp, formül ya da bilinen espri yapısı kullanma (hazır cümle örneği verilmedi, çünkü kopyalanır):
        - Her aday için önce aklına İLK gelen espriyi yaz, sonra onu ve ona benzeyen her şeyi at; ikinci ya da üçüncü akla gelen, daha tuhaf ve daha doğru olanı bırak.
        - Komiklik, bu nesneye ya da bu olaya özgü, daha önce duymadığımız ama "evet, tam öyle" dedirten bir gözlemden gelir; her nesneye uyabilecek bir kalıp (bilinmezlik, "kimse sormaz", "bilim insanları", rakam yığmak) değil.
        - Açıklama yapma, espri yaptığını belli etme, sesini yükseltme; ciddi ve sakin dur, tuhaflığı sadece bırak.
        - Her aday farklı bir açıdan gelsin (nesnenin huyu, olaya şahit olanın hâli, küçük bir saçma kural, yanlış ama kendinden emin bir yorum); aynı yapıyı iki kez kullanma.
        Her aday için sor: "Bunu bir arkadaşıma okusam güler mi, yoksa sadece 'ha, tamam' mı der? Bunu daha önce başka bir videoda duydum mu?" Güldürmeyeni ve tanıdık geleni at; sırf bitsin diye sıradan bir cümle bırakma, sade ve kısa olanı tercih et.
        Kötü (SAKIN böyle yazma): "Tek hat, iki oval. Denge şaşırtıcı." / "Hız çizgileri sadece solda. Neden?" / "Bacaklar biraz fazla iç içe." Bunlar çizimin çizgilerini sayıyor; kimse gülmez, üstelik çoğu zaman gerçek nesneyi yanlış anlamış.
    """.trimIndent()
}
