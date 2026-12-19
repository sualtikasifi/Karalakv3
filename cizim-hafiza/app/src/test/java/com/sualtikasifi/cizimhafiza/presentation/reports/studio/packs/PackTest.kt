package com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs

import com.sualtikasifi.cizimhafiza.domain.model.DrawingPoint
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.MEMORY_LOG
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.PublishEntry
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioFormat
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioLang
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.TOM_CURTIS_LOG
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory.MemoryTimeline
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CurtisCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.LibraryItem
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealDrawing
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealReveal
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealRules
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RecentDrawing
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.VideoPost
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.VoicedLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The ready packs: what they learn from the earlier videos, which drawings they take, and how the answer is read and kept. */
class PackTest {

    private fun strokes(points: Int) = listOf(List(points) { i -> DrawingPoint(i.toFloat(), (i * 2).toFloat()) })

    private fun drawing(id: String, word: String, seconds: Int = 5, points: Int = 20, correct: Boolean = true) =
        RecentDrawing(id, word, seconds, "oyuncu$id", 3, "", strokes(points), correct)

    private fun logLine(id: Long, format: String, label: String, draft: Boolean = false, published: Boolean = false) =
        PublishEntry(id = id, format = format, label = label, madeAt = id, published = published, draft = draft)

    private fun piece(id: String, word: String, reveal: RealReveal, posts: List<VideoPost> = emptyList(), savedAt: Long = 0L) =
        LibraryItem(id, savedAt, RealDrawing(id, strokes(20), word, 5), reveal, posts)

    private fun post(id: String, views: Int, hold3s: Int, installs: Int = 0, hook: String = "") =
        VideoPost(id = id, platform = "TikTok", postedAt = 1L, hook = hook, views = views, hold3s = hold3s, finished = hold3s / 2, installs = installs)

    private fun pack(id: String, status: PackStatus = PackStatus.New, at: Long = 0L, word: String = id, format: StudioFormat = StudioFormat.TomCurtis) =
        ContentPack(id = id, createdAt = at, format = format.name, title = "fikir $id", drawing = PackDrawing.of(drawing(id, word)), status = status, statusAt = at)

    // ---- what the packs learn from

    @Test
    fun theProfileCountsMadeVideosAndKnowsTheWordsAlreadyUsed() {
        val log = listOf(
            logLine(1, TOM_CURTIS_LOG, "Kedi", published = true),
            logLine(2, "Gerçek Olsaydı-Organik", "şemsiye, Balık"),
            logLine(3, "Düello", "araba", draft = true),
            logLine(4, MEMORY_LOG, "çizimler")
        )
        val library = listOf(piece("f", "Fil", RealReveal("f", topLine = "Bu neden yürüyor")))
        val p = PackStyle.profile(log, library, listOf(pack("u", word = "Uçak")), series = " Gerçek Olsa ", curtisLastEpisode = 6)
        assertEquals(3, p.made)
        assertEquals(1, p.posted)
        assertEquals(setOf("kedi", "semsiye", "balik", "fil", "ucak"), p.usedWords)
        assertEquals("Gerçek Olsa", p.series)
        assertEquals(7, p.nextCurtisEpisode)
        assertFalse(p.empty)
    }

    @Test
    fun measuredVideosLeadTheExamplesAndATopLineStandsForTheHook() {
        val curtis = piece(
            "a", "Kedi", RealReveal("a", topLine = "Bu neden yürüyor", motion = "0–2 sn: zıplar"),
            listOf(post("a1", views = 1000, hold3s = 60, installs = 5))
        )
        val unmeasured = piece("b", "Balık", RealReveal("b", hook = VoicedLine("Saatte kaç km?")), listOf(post("b1", views = 50, hold3s = 90)), savedAt = 9)
        val real = piece("c", "Araba", RealReveal("c", hook = VoicedLine("Bunu kim park etti")), listOf(post("c1", views = 500, hold3s = 40, hook = "Bunu kim park etti")))
        val p = PackStyle.profile(emptyList(), listOf(unmeasured, real, curtis), emptyList(), "", 0)
        assertEquals(listOf("Kedi", "Araba", "Balık"), p.examples.map { it.word })
        assertEquals(TOM_CURTIS_LOG, p.examples.first().format)
        assertEquals("Bu neden yürüyor", p.examples.first().hook)
        assertEquals("Bu neden yürüyor", p.bestHooks.first().hook)
        assertEquals(2, p.measuredVideos)
        val text = PackStyle.prompt(p)
        assertTrue(text.contains("“Bu neden yürüyor” — %60 3. sn"))
        assertTrue(text.contains("henüz sonucu girilmedi"))
    }

    @Test
    fun packsUsedAndThrownAwayAreShownAsTaste() {
        val packs = listOf(
            pack("1", PackStatus.Done, at = 5).copy(topLine = "Kim bıraktı bunu"),
            pack("2", PackStatus.Dismissed, at = 6).copy(topLine = "Çok tatlı değil mi"),
            pack("3", PackStatus.New, at = 7)
        )
        val p = PackStyle.profile(emptyList(), emptyList(), packs, "", 0)
        assertEquals(listOf("Kim bıraktı bunu"), p.liked)
        assertEquals(listOf("Çok tatlı değil mi"), p.disliked)
        val text = PackStyle.prompt(p)
        assertTrue(text.contains("BENZEME): “Çok tatlı değil mi”"))
        assertTrue(PackStyle.summary(p).any { it.contains("Kullandığın 1, sildiğin 1") })
    }

    @Test
    fun aMixedBatchFollowsTheDevelopersOwnMixAndMemoryIsNeverASlot() {
        val profile = StyleProfile(made = 15, byFormat = listOf(TOM_CURTIS_LOG to 6, MEMORY_LOG to 5, "Gerçek Olsaydı-Organik" to 3, "Düello" to 1))
        assertEquals(
            listOf(StudioFormat.TomCurtis, StudioFormat.TomCurtis, StudioFormat.RealOrganic),
            PackStyle.slots(PackChoice.Mixed, profile, 3)
        )
        assertEquals(List(3) { StudioFormat.TomCurtis }, PackStyle.slots(PackChoice.Mixed, StyleProfile(), 3))
        assertEquals(List(2) { StudioFormat.TomCurtis }, PackStyle.slots(PackChoice.Curtis, profile, 2))
        val ads = StyleProfile(byFormat = listOf("Gerçek Olsaydı-Ad" to 2, "Gerçek Olsaydı-Organik" to 1))
        assertEquals(List(3) { StudioFormat.RealLife }, PackStyle.slots(PackChoice.Real, ads, 3))
        assertEquals(List(3) { StudioFormat.ForgotOrganic }, PackStyle.slots(PackChoice.Duel, StyleProfile(), 3))
    }

    // ---- which drawings

    @Test
    fun candidatesSkipUsedWordsRepeatsAndScribbles() {
        val pool = listOf(
            drawing("1", "Kedi"), drawing("2", "kedi"), drawing("3", "Fil", points = 5),
            drawing("4", "Şemsiye"), drawing("5", "Araba", correct = false), drawing("6", "Balık")
        )
        val used = setOf("semsiye")
        assertEquals(listOf("1", "5", "6"), PackCopy.candidates(pool, used, unrecognizedOnly = false, max = 8).map { it.id })
        assertEquals(listOf("5"), PackCopy.candidates(pool, used, unrecognizedOnly = true, max = 8).map { it.id })
        assertEquals(listOf("1"), PackCopy.candidates(pool, used, unrecognizedOnly = false, max = 1).map { it.id })
        // a Düello in the batch keeps an unrecognised drawing aside for it
        assertEquals(listOf("1", "6", "5"), PackCopy.pick(pool, used, listOf(StudioFormat.TomCurtis, StudioFormat.Forgot)).map { it.id })
    }

    @Test
    fun aDuelWithNoUnrecognisedDrawingBecomesTomCurtis() {
        val known = listOf(drawing("1", "Kedi"), drawing("2", "Fil"))
        assertEquals(listOf(StudioFormat.TomCurtis, StudioFormat.TomCurtis), PackCopy.fit(listOf(StudioFormat.Forgot, StudioFormat.TomCurtis), known))
        assertTrue(PackCopy.fit(listOf(StudioFormat.Forgot, StudioFormat.Forgot), known).isEmpty())
        val mixed = known + drawing("3", "Araba", correct = false)
        assertEquals(listOf(StudioFormat.Forgot, StudioFormat.TomCurtis), PackCopy.fit(listOf(StudioFormat.Forgot, StudioFormat.TomCurtis), mixed))
        // never more packs than drawings
        assertEquals(1, PackCopy.fit(List(3) { StudioFormat.TomCurtis }, known.take(1)).size)
    }

    // ---- the prompt

    @Test
    fun thePromptCarriesTheStyleTheStudiosOwnRulesAndTheLanguage() {
        val shown = listOf(drawing("1", "kedi", seconds = 4), drawing("2", "araba", correct = false))
        val profile = StyleProfile(made = 3, series = "Gerçek Olsa", nextCurtisEpisode = 8)
        val text = PackCopy.prompt(listOf(StudioFormat.TomCurtis, StudioFormat.RealOrganic), shown, profile, StudioLang.En)
        assertTrue(text.contains("GEÇMİŞ VİDEOLARIN"))
        assertTrue(text.contains("1) “kedi” · 4 sn"))
        assertTrue(text.contains("2) “araba” · 5 sn · çizen bile bilemedi"))
        assertTrue(text.contains("“Gerçek Olsa • Bölüm 8”"))
        assertTrue(text.contains(RealCopy.CURTIS_SCENE_RULES.trim()))
        assertTrue(text.contains(RealRules.CRAFT))
        assertTrue(text.contains("Tom Curtis paketinde: ") && text.contains(" Gerçek Olsaydı paketinde: "))
        assertTrue(text.contains("\"hooks\""))
        assertTrue(text.contains("İngilizce yaz"))
        val duels = PackCopy.prompt(listOf(StudioFormat.Forgot), shown, profile, StudioLang.Tr)
        assertFalse(duels.contains("SAHNE KURALLARI"))
        assertFalse(duels.contains("GÖRSELİN TARİFİ"))
        assertFalse(duels.contains("İngilizce"))
    }

    // ---- the answer

    private val answer = """
        Here you go:
        {"packs":[
          {"slot":1,"index":1,"title":"Yürüyen kedi","why":"En iyi tutan kancan gibi soru soruyor.",
           "kind":"canlı","describe":"yuvarlak gövde; dört bacak","parts":["yuvarlak gövde → tüylü gövde","çubuk → bacak"],
           "material":"kısa tüy","size":"40 cm","scale_hint":"yanında bir terlik","fixed":"şekli değişmez","scene":"bir salon halısı",
           "joke":"Kedi ciddi ciddi yürüyor.","motion":"0–1,5 sn: zıplar. 1,5–5 sn: yürür. 5–8 sn: oturur.",
           "top_line":"“Bunu 99 saniyede kim çizdi”","top_line_options":["Bunu 99 saniyede kim çizdi","Tom Curtis yine yaptı","Bu neden yürüyor"],
           "caption":"Tom Curtis bunu da yaptı","hashtags":"karalak, #TomCurtis #kedi","yt_title":"Kedi gerçek olsaydı","pinned_comment":"\"Sence kaç saniyede çizildi?\""},
          {"slot":2,"index":1,"title":"Aynı çizim"},
          {"slot":2,"index":2,"title":"Uçan araba","hooks":["1. 3 saniyede uçtu","Bunu kim park etti","Bunu kim park etti"],
           "narrations":"Bu tür sabahları erken kalkar.\nNadiren görülür.","outros":["Sen daha kötüsünü çiz"],
           "joke":"yazılmamalı","motion":"yazılmamalı","caption":"Hangisi daha tuhaf?","hashtags":"çizim oyun","yt_title":"Tom Curtis","pinned_comment":"A mı B mi?"},
          {"slot":3,"index":4,"title":"Tanınan çizim"},
          {"slot":9,"index":3,"title":"Olmayan paket"}
        ]}
    """.trimIndent()

    private val shown = listOf(drawing("1", "kedi", seconds = 4), drawing("2", "araba", seconds = 7), drawing("3", "top", correct = false), drawing("4", "fil"))

    @Test
    fun theAnswerIsReadIntoPacksAndWhatWasNotAskedForIsLeftOut() {
        val packs = PackCopy.parse(answer, listOf(StudioFormat.TomCurtis, StudioFormat.RealOrganic, StudioFormat.Forgot), shown, StudioLang.Tr, now = 100, costUsd = 0.01, model = "m")
        assertNotNull(packs)
        assertEquals(listOf("pk100-1", "pk100-2"), packs!!.map { it.id })
        val curtis = packs[0]
        assertEquals(StudioFormat.TomCurtis, curtis.studioFormat)
        assertEquals("1", curtis.drawing?.id)
        // the time said is the drawing's own; the line that names the series is never kept
        assertEquals("Bunu 4 saniyede kim çizdi", curtis.topLine)
        assertEquals(listOf("Bu neden yürüyor"), curtis.topLineOptions)
        assertEquals(CurtisCopy.caption("kedi", 4, 0, StudioLang.Tr), curtis.caption)
        assertEquals("#karalak #kedi", curtis.hashtags)
        assertEquals("Sence kaç saniyede çizildi?", curtis.pinned)
        assertEquals("bir salon halısı", curtis.reveal?.place)
        assertEquals("yuvarlak gövde → tüylü gövde\nçubuk → bacak", curtis.reveal?.parts)
        assertTrue(curtis.scene.startsWith("0–1,5 sn"))
        assertEquals(0.01, curtis.costUsd!!, 1e-9)
        val real = packs[1]
        assertEquals(StudioFormat.RealOrganic, real.studioFormat)
        assertEquals(listOf("7 saniyede uçtu", "Bunu kim park etti"), real.hooks)
        assertEquals(listOf("Bu tür sabahları erken kalkar.", "Nadiren görülür."), real.narrations)
        assertEquals("", real.joke)
        assertEquals("", real.scene)
        assertEquals("", real.ytTitle)
        assertEquals("#karalak #çizim #oyun", real.hashtags)
        assertNull(real.reveal)
    }

    @Test
    fun anAnswerThatIsNotTheJsonAskedForIsNull() {
        assertNull(PackCopy.parse("Üzgünüm, yazamıyorum.", listOf(StudioFormat.TomCurtis), shown, StudioLang.Tr, 1))
        assertNull(PackCopy.parse("{\"reveals\":[]}", listOf(StudioFormat.TomCurtis), shown, StudioLang.Tr, 1))
        val duel = "{\"packs\":[{\"slot\":1,\"index\":3,\"title\":\"Top mu?\",\"caption\":\"Bil bakalım\"}]}"
        val packs = PackCopy.parse(duel, listOf(StudioFormat.ForgotOrganic), shown, StudioLang.En, 1)!!
        assertEquals("3", packs.single().drawing?.id)
        assertEquals(StudioLang.En, packs.single().studioLang)
        assertEquals("", packs.single().topLine)
    }

    @Test
    fun tagsAlwaysCarryKaralakWithoutRepeatsOrTheSeriesName() {
        assertEquals("#karalak #çizim #oyun", PackCopy.tags("çizim #Çizim, oyun"))
        assertEquals("#Karalak #kedi", PackCopy.tags("#Karalak kedi #tomcurtis"))
        assertTrue(PackCopy.namesSeries("TOM CURTIS"))
        assertTrue(PackCopy.namesSeries("#TomCurtis"))
        assertFalse(PackCopy.namesSeries("Tom amca"))
    }

    // ---- opening a pack

    private val curtisPack = ContentPack(
        id = "p", createdAt = 1, format = StudioFormat.TomCurtis.name,
        reveal = PackReveal(kind = "canlı", describe = "yuvarlak gövde", material = "kısa tüy", place = "salon halısı"),
        joke = "ciddi yürüyor", scene = "0–1,5 sn: zıplar", topLine = "Bunu kim çizdi", wordLabel = "cat"
    )

    @Test
    fun openingAPackFillsTheBlanksAndKeepsWhatWasTypedByHand() {
        val out = curtisPack.applyTo(RealReveal("a", describe = "kendi tarifim"), curtis = true)
        assertEquals("kendi tarifim", out.describe)
        assertEquals("kısa tüy", out.material)
        assertEquals("salon halısı", out.scene)
        assertEquals("0–1,5 sn: zıplar", out.motion)
        assertTrue(out.sceneChosen)
        assertEquals("Bunu kim çizdi", out.topLine)
        assertEquals("cat", out.wordLabel)
        // opened again: nothing is written twice, nothing typed since is undone
        val again = curtisPack.applyTo(out.copy(topLine = "Benim satırım"), curtis = true)
        assertEquals(1, again.pitches.size)
        assertEquals("Benim satırım", again.topLine)
    }

    @Test
    fun aRealPacksIdeasBecomeTheLinesOrTheirOptions() {
        val p = ContentPack(id = "r", createdAt = 1, format = StudioFormat.RealOrganic.name, hooks = listOf("a", "b"), outros = listOf("son"))
        val blank = p.applyTo(RealReveal("x"), curtis = false)
        assertEquals("a", blank.hook.text)
        assertEquals(listOf("a", "b"), blank.hook.options)
        assertEquals("son", blank.outro.text)
        assertEquals("", blank.narration.text)
        val typed = p.applyTo(RealReveal("x", hook = VoicedLine("benim", voice = "v.mp3", voiceMs = 900)), curtis = false)
        assertEquals("benim", typed.hook.text)
        assertEquals("v.mp3", typed.hook.voice)
        assertEquals(listOf("a", "b"), typed.hook.options)
    }

    // ---- kept on the phone

    @Test
    fun theListKeepsEveryWaitingPackAndTheNewestPastOnes() {
        val waiting = List(5) { pack("w$it", at = it.toLong()) }
        val past = List(Packs.MAX_KEPT) { pack("d$it", PackStatus.Done, at = 100L + it) }
        val kept = Packs.prune(waiting + past)
        assertEquals(Packs.MAX_KEPT, kept.size)
        assertTrue(kept.containsAll(waiting))
        assertFalse(kept.any { it.id in setOf("d0", "d1", "d2", "d3", "d4") })
        // a pack written again replaces its old self, on top
        val added = Packs.add(listOf(pack("a"), pack("b")), listOf(pack("b").copy(title = "yeni")))
        assertEquals(listOf("b", "a"), added.map { it.id })
        assertEquals("yeni", added.first().title)
    }

    @Test
    fun aStatusChangeIsStampedOnceAndTheListSurvivesSaving() {
        val list = listOf(pack("a"), pack("b"))
        val done = Packs.setStatus(list, "a", PackStatus.Done, now = 50)
        assertEquals(PackStatus.Done, done.first().status)
        assertEquals(50L, done.first().statusAt)
        assertEquals(50L, Packs.setStatus(done, "a", PackStatus.Done, now = 90).first().statusAt)
        assertEquals(listOf("b"), Packs.waiting(done).map { it.id })
        assertEquals(done, Packs.decode(Packs.encode(done)))
        assertTrue(Packs.decode("bozuk").isEmpty())
        assertTrue(Packs.decode(null).isEmpty())
    }

    @Test
    fun theStoreWritesAndReadsTheFile() {
        val dir = java.nio.file.Files.createTempDirectory("packs").toFile()
        try {
            val store = PackStore(java.io.File(dir, "studio_packs.json"))
            assertTrue(store.load().isEmpty())
            store.save(listOf(pack("a")))
            store.save(listOf(pack("a"), pack("b")))
            assertEquals(listOf("a", "b"), store.load().map { it.id })
            assertFalse(java.io.File(dir, "studio_packs.json.tmp").exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun theMemoryPackNeedsNoAssistant() {
        val p = PackCopy.memoryPack(StudioLang.En, nextEpisode = 4, now = 7)
        assertEquals(StudioFormat.Memory, p.studioFormat)
        assertEquals("pk7-memory", p.id)
        assertEquals(MemoryCopy.caption(StudioLang.En, 4, MemoryTimeline.DEFAULT_COUNT), p.caption)
        assertEquals(MemoryCopy.hashtags(StudioLang.En), p.hashtags)
        assertNull(p.drawing)
        assertNull(p.costUsd)
        assertTrue(p.waiting)
    }
}
