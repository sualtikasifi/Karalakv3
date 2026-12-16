package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CurtisCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CurtisGroup
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CurtisLayout
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealDrawing
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealProject
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealPhase
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealRenderer
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealReveal
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealTimeline
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Tom Curtis": its own prompts (a real photograph, the video starting on it), its words in four languages, its layout and its loop. */
class CurtisTest {

    private val cow = RealReveal("c", kind = "canlı", describe = "yuvarlak gövde, dört çubuk bacak, benekler", scene = "bir çiftlik çitinin önü")
    private val mug = RealReveal("m", kind = "nesne", describe = "eğri bir kulp, dar gövde")
    private val car = RealReveal("a", kind = "nesne", describe = "üç tekerlekli uzun bir kutu, üstte tek yuvarlak pencere", scene = "bir mahalle yolu", size = "yaklaşık 4 metre")

    @Test
    fun thePictureIsARealPhotographWithTheSubjectInTheLowerHalf() {
        val prompt = RealCopy.imagePrompt("inek", cow, curtis = true)
        assertTrue(prompt, prompt.contains(RealCopy.CURTIS_REALISM))
        assertTrue(prompt, prompt.contains("ALT yarısında"))
        assertTrue(prompt, prompt.contains("yumuşak, yaygın doğal ışık"))
        // said first and last, so a long prompt never ends in a cartoon: the medium, and the follow-up that worked
        assertTrue(prompt, prompt.startsWith(RealCopy.CURTIS_PHOTO_FIRST))
        assertTrue(prompt, prompt.endsWith(RealCopy.curtisPhotoLast("inek")))
        assertTrue(prompt, prompt.contains("Çizimi bozmadan daha gerçekçi"))
        // the follow-up that turned a cartoon into the photograph, with the word in it, said last, once and plainly
        assertTrue(prompt, prompt.endsWith("Absürtlüğünü bozmadan, daha gerçekçi bir \"inek\" olmalı."))
        assertFalse(prompt, prompt.contains("TEKRAR EDİYORUM"))
        val other = RealCopy.imagePrompt("inek", cow)
        assertFalse(other, other.contains("ÇIKTI BİR FOTOĞRAF"))
        assertFalse(other, other.contains("Absürtlüğünü bozmadan"))
        // not the cartoon tone of the other tabs, and no square of paper to fit the drawing into
        assertFalse(prompt, prompt.contains("komik ve sevimli bir tuhaflık"))
        assertFalse(prompt, prompt.contains("kâğıdın ortasına"))
        assertFalse(prompt, prompt.contains("Tarz: sıradan bir telefon fotoğrafı"))
    }

    @Test
    fun theDrawingIsNotCorrected() {
        val drawn = cow.copy(parts = "yuvarlak gövde → benekli gerçek deri\nçubuk bacaklar → ince, tüylü bacaklar")
        val prompt = RealCopy.imagePrompt("inek", drawn, curtis = true)
        assertTrue(prompt, prompt.contains(RealCopy.CURTIS_FIDELITY))
        // the rule comes before everything that could pull the picture towards the real species
        assertTrue(prompt, prompt.indexOf("ÇİZİMİN TUHAFLIĞINI KORU") < prompt.indexOf("Çizimden gerçeğe eşleme"))
        assertTrue(prompt, prompt.indexOf("ÇİZİMİN TUHAFLIĞINI KORU") < prompt.indexOf("Gerçekçilik:"))
        assertTrue(prompt, prompt.contains("yalnızca her parçanın hangi gerçek malzemeden"))
        // real anatomy, not a stencil of tubes: the proportions come from the drawing, the body from a real specimen
        assertTrue(prompt, prompt.contains("Anatomi gerçektir"))
        // the limbs are counted and placed as drawn, and the real species' own pattern (plates, scales, spots) is not added
        assertTrue(prompt, prompt.contains("Sayı ve yer"))
        assertTrue(prompt, prompt.contains("yüzey düzdür"))
        assertTrue(prompt, prompt.contains("yoksa yoktur"))
        assertTrue(prompt, prompt.contains("heykel"))
        assertFalse(prompt, prompt.contains("ürün çekimi"))
        assertFalse(prompt, prompt.contains("kalınlığı ve genişliği çizimdeki gibi"))
        val other = RealCopy.imagePrompt("inek", drawn)
        assertFalse(other, other.contains("ÇİZİMİN TUHAFLIĞINI KORU"))
        assertTrue(other, other.contains("hacimli"))
    }

    @Test
    fun theOtherTabsKeepTheirOwnPicturePrompt() {
        val prompt = RealCopy.imagePrompt("inek", cow)
        assertTrue(prompt, prompt.contains("Tarz: sıradan bir telefon fotoğrafı"))
        assertTrue(prompt, prompt.contains("kâğıdın ortasına"))
        assertFalse(prompt, prompt.contains("Gerçekçilik:"))
    }

    @Test
    fun theVideoStartsOnThePictureAndHasNoVoiceOrMusic() {
        listOf(RealCopy.videoPrompt("kupa", mug, curtis = true), RealCopy.videoPrompt("inek", cow, curtis = true), RealCopy.videoPrompt("araba", car, curtis = true)).forEach { prompt ->
            assertTrue(prompt, prompt.startsWith(RealCopy.CURTIS_VIDEO_OPEN))
            assertTrue(prompt, prompt.contains("BİREBİR"))
            assertTrue(prompt, prompt.contains("tripodda SABİT"))
            assertTrue(prompt, prompt.contains("üst yarı sakin"))
            assertTrue(prompt, prompt.contains("Müzik yok"))
            assertTrue(prompt, prompt.contains("konuşma yok"))
        }
        assertFalse(RealCopy.videoPrompt("kupa", mug).contains("BİREBİR"))
        assertFalse(RealCopy.videoPrompt("inek", cow).contains("ŞEKLİ DÜZELTME"))
        assertFalse(RealCopy.videoPrompt("inek", cow).contains("tripodda"))
    }

    @Test
    fun whateverWasDrawnBehavesLikeItsRealSelfAndKeepsItsDrawnShape() {
        // a seahorse told to move "small and slow" stood frozen while fish swam past it; an object told to stay put
        // never drove or worked. Now one prompt for every kind: the shape holds, the behaviour is the real thing's.
        listOf("inek" to cow, "kupa" to mug, "araba" to car).forEach { (word, reveal) ->
            val prompt = RealCopy.videoPrompt(word, reveal, curtis = true)
            assertEquals(prompt, RealCopy.curtisVideoPrompt(word, reveal))
            assertTrue(prompt, prompt.contains(RealCopy.CURTIS_VIDEO_FIDELITY))
            assertTrue(prompt, prompt.contains(RealCopy.curtisBehaviour(word)))
            // the shape rule comes first and wins a clash, but never by leaving the thing still
            assertTrue(prompt, prompt.indexOf("ŞEKİL KURALI") < prompt.indexOf("DAVRANIŞ KURALI"))
            assertTrue(prompt, prompt.contains("hareketsiz kalmaz"))
            // absurdity is guarded first and last, so the video never turns the odd drawing into a tidy one
            assertTrue(prompt, prompt.contains("EN ÖNEMLİ ŞEY ABSÜRTLÜKTÜR"))
            assertTrue(prompt, prompt.endsWith(RealCopy.CURTIS_VIDEO_LAST))
            assertTrue(prompt, prompt.contains(reveal.describe))
            // nothing left over from the rules that froze it
            listOf("küçük ve yavaş", "neredeyse hareketsiz", "Hareket küçük", "yerinde SABİT", "hiç hareket etmez").forEach {
                assertFalse("$word: $it", prompt.contains(it))
            }
        }
        val behaviour = RealCopy.curtisBehaviour("araba")
        assertTrue(behaviour, behaviour.contains("\"araba\" bu mekânda ne yapıyorsa"))
        assertTrue(behaviour, behaviour.contains("Kendi kendine yaşayan bir canlıysa"))
        assertTrue(behaviour, behaviour.contains("Kendi kendine çalışan ya da yol alan bir şeyse"))
        assertTrue(behaviour, behaviour.contains("biri kullandığında iş gören bir şeyse"))
        assertTrue(behaviour, behaviour.contains("çizimdeki parçalarla"))
        // a thing that travels is followed, still in the lower half
        assertTrue(RealCopy.CURTIS_VIDEO_LOOK.contains("takip çekimiyle"))
        // the video model is never primed with the real species or its real physics (it then rebuilds the perfect one), and the body keeps its view
        val video = RealCopy.curtisVideoPrompt("kaplumbağa", cow)
        listOf("gerçek bir hayvanınki", "gerçek türünün", "gerçek karşılığı", "DÜZELTME", "GÜZELLEŞTİR", "doğal bir kayıt").forEach { assertFalse(it, video.contains(it)) }
        assertTrue(video, video.contains("kameraya ya da arkaya dönmez"))
        // the other tabs keep their own rules
        assertTrue(RealCopy.videoPrompt("kupa", mug).contains("nesne yerinde SABİT durur"))
        assertFalse(RealCopy.videoPrompt("inek", cow).contains("DAVRANIŞ KURALI"))
    }

    @Test
    fun theScenesAreTheThingsOwnNaturalBehaviour() {
        listOf("inek" to cow, "kupa" to mug, "araba" to car).forEach { (word, reveal) ->
            val pitch = RealCopy.pitchPrompt(word, reveal, curtis = true)
            assertEquals(pitch, RealCopy.curtisPitchPrompt(word, reveal))
            assertTrue(pitch, pitch.contains("ilk 1,5 saniyede ani ve absürt bir hareket"))
            assertTrue(pitch, pitch.contains("2. KANCA"))
            assertFalse(pitch, pitch.contains("yavaş ve sakin"))
            assertTrue(pitch, pitch.contains("1. Yıldız bu şeydir"))
            assertTrue(pitch, pitch.contains("3. Şekil hiç değişmez"))
            assertTrue(pitch, pitch.contains("8. Kamera tripodda sabit"))
            assertTrue(pitch, pitch.contains("\"candidates\""))
            assertFalse(pitch, pitch.contains("yerinde SABİT"))
            assertFalse(pitch, pitch.contains("Hareket küçük"))
        }
        // the other tabs keep their own scene rules
        val other = RealCopy.pitchPrompt("kupa", mug)
        assertTrue(other, other.contains("Nesne yerinde SABİT kalır"))
        assertFalse(other, other.contains("8. Kamera"))
    }

    @Test
    fun everyWordIsWrittenInEachLanguage() {
        StudioLang.entries.forEach { lang ->
            val asks = CurtisCopy.ASKS.indices.map { CurtisCopy.ask(it, lang) }
            assertEquals(asks.size, asks.toSet().size)
            asks.forEach { assertTrue(it.isNotBlank()) }
            assertTrue(CurtisCopy.kicker(lang).isNotBlank())
            // one short line under the name: what you do in the app, no web address
            val intro = CurtisCopy.intro(lang)
            assertTrue(intro.isNotBlank())
            assertTrue(intro, intro.length <= 30)
            assertFalse(intro.contains("karalak.com"))
            assertTrue(CurtisCopy.anonymous(lang).isNotBlank())
            assertTrue(CurtisCopy.hashtags(lang).startsWith("#karalak"))
        }
        assertEquals(CurtisCopy.ASKS, CurtisCopy.ASKS.indices.map { CurtisCopy.ask(it, StudioLang.Tr) })
        assertNotEquals(CurtisCopy.ask(0, StudioLang.Tr), CurtisCopy.ask(0, StudioLang.En))
    }

    @Test
    fun anAskOutOfRangeWrapsAround() {
        val n = CurtisCopy.ASKS.size
        assertEquals(CurtisCopy.ask(0, StudioLang.En), CurtisCopy.ask(n, StudioLang.En))
        assertEquals(CurtisCopy.ask(n - 1, StudioLang.Es), CurtisCopy.ask(-1, StudioLang.Es))
    }

    @Test
    fun theUnitAgreesWithTheNumber() {
        assertEquals("second", CurtisCopy.unit(1, StudioLang.En))
        assertEquals("seconds", CurtisCopy.unit(6, StudioLang.En))
        assertEquals("segundo", CurtisCopy.unit(1, StudioLang.Pt))
        assertEquals("segundos", CurtisCopy.unit(6, StudioLang.Es))
        assertEquals("saniyede", CurtisCopy.unit(6, StudioLang.Tr))
        // the small line, the number and the two stacked words read as one sentence
        fun sentence(n: Int, lang: StudioLang) = "${CurtisCopy.kicker(lang)} $n ${CurtisCopy.unit(n, lang)} ${CurtisCopy.tail(n, lang)}"
        assertEquals("KARALAK'TA 5 saniyede çizildi!", sentence(5, StudioLang.Tr))
        assertEquals("DRAWN ON KARALAK IN 1 second flat!", sentence(1, StudioLang.En))
        assertEquals("DESENHADO NO KARALAK EM 6 segundos cravados!", sentence(6, StudioLang.Pt))
        assertEquals("¡DIBUJADO EN KARALAK EN 1 segundo justo!", sentence(1, StudioLang.Es))
    }

    @Test
    fun thePostTextHasTheTimeAndTheChallengeAndNamesTheWordOnlyInTurkish() {
        val tr = CurtisCopy.caption("inek", 6, 1, StudioLang.Tr)
        assertTrue(tr, tr.contains("6 saniyede “inek” çizdim"))
        assertTrue(tr, tr.contains(CurtisCopy.ask(1, StudioLang.Tr)))
        val en = CurtisCopy.caption("inek", 6, 0, StudioLang.En)
        assertTrue(en, en.contains("6 seconds"))
        assertTrue(en, en.contains(CurtisCopy.ask(0, StudioLang.En)))
        assertFalse(en, en.contains("inek"))
        // no time kept: at least a second, never "0"
        assertTrue(CurtisCopy.caption("", 0, 0, StudioLang.Tr).contains("1 saniyede"))
        assertFalse(listOf(tr, en).any { it.contains("Curtis", ignoreCase = true) })
    }

    @Test
    fun theLayoutStaysInsideTheFrameAndMirrorsTheCardAndTheMessage() {
        val wild = CurtisLayout(cardX = -1f, cardY = 3f, cardScale = 9f, msgScale = 0f).clamped()
        assertEquals(0f, wild.cardX)
        assertEquals(1f, wild.cardY)
        assertEquals(CurtisLayout.MAX_SCALE, wild.cardScale)
        assertEquals(CurtisLayout.MIN_SCALE, wild.msgScale)
        val d = CurtisLayout()
        val m = d.mirrored()
        assertEquals(1f - d.cardX, m.cardX, 1e-6f)
        assertEquals(1f - d.msgX, m.msgX, 1e-6f)
        assertEquals(d.bandX, m.bandX)
        assertEquals(d.cardX, m.mirrored().cardX, 1e-6f)
        assertEquals(1.4f, d.with(CurtisGroup.Band, scale = 5f).bandScale)
        assertEquals(0.3f, d.with(CurtisGroup.Message, y = 0.3f).msgY)
    }

    @Test
    fun theLayoutIsKeptAsJson() {
        val json = Json { ignoreUnknownKeys = true }
        val l = CurtisLayout(cardX = 0.2f, msgY = 0.4f, bandScale = 1.2f)
        assertEquals(l, json.decodeFromString(CurtisLayout.serializer(), json.encodeToString(CurtisLayout.serializer(), l)))
        // what an older version kept (fewer fields) still reads, the rest at their defaults
        assertEquals(CurtisLayout(cardX = 0.5f), json.decodeFromString(CurtisLayout.serializer(), """{"cardX":0.5}"""))
    }

    @Test
    fun theVideoPlaysTheClipFromItsFirstFrameWithNothingAfter() {
        val r = RealReveal("a", clip = "a.mp4", clipMs = 8_000)
        val events = RealTimeline.build(listOf(r), RealRenderer.CURTIS_STILL_MS)
        // no still beat first: the real thing moves from the very first frame
        assertEquals(0L, RealRenderer.CURTIS_STILL_MS)
        assertEquals(listOf(RealPhase.Clip), events.map { it.phase })
        assertEquals(0L, events[0].clipAtMs)
        assertEquals(8_000L, RealTimeline.totalMs(events))
    }

    @Test
    fun joinedVideosPlayBackToBackAndEachFadesIntoTheNext() {
        val a = RealReveal("a", clip = "a.mp4", clipMs = 8_000)
        val b = RealReveal("b", clip = "b.mp4", clipMs = 6_000)
        val events = RealTimeline.build(listOf(a, b), RealRenderer.CURTIS_STILL_MS)
        assertEquals(listOf(RealPhase.Clip, RealPhase.Clip), events.map { it.phase })
        assertEquals(listOf(0, 1), events.map { it.index })
        // the second clip starts where the first ends, so the fade sits inside the first one's last moment
        assertEquals(events[0].endMs, events[1].startMs)
        assertEquals(14_000L, RealTimeline.totalMs(events))
        assertTrue(RealRenderer.CURTIS_FADE_MS in 1 until 1_000L)
    }

    @Test
    fun eachJoinedVideoKeepsItsOwnPlaceAndThePreviewLandsInsideItsClip() {
        val a = RealReveal("a", clip = "a.mp4", clipMs = 8_000)
        val b = RealReveal("b", clip = "b.mp4", clipMs = 6_000)
        val ui = RealUi(
            project = RealProject(listOf(RealDrawing("a", emptyList()), RealDrawing("b", emptyList())), listOf(a, b)),
            curtisMulti = true,
            multiLayouts = mapOf("b" to CurtisLayout().mirrored())
        )
        // the first video has none of its own, so it uses the shared place; the second has the mirrored one
        assertEquals(CurtisLayout().cardX, (ui.multiLayouts["a"] ?: ui.curtis).cardX, 0f)
        assertEquals(1f - CurtisLayout().cardX, (ui.multiLayouts["b"] ?: ui.curtis).cardX, 0.0001f)
        // nothing picked: the first video; a picked one that is left out falls back to the first that stays
        assertEquals("a", multiTarget(ui))
        assertEquals("b", multiTarget(ui.copy(multiPick = "b")))
        assertEquals("b", multiTarget(ui.copy(multiPick = "a", multiOff = setOf("a"))))
        // the preview of the second video stands inside its clip, after the whole first one
        val at = multiLayoutPreviewMs(ui, "b")
        assertTrue(at.toString(), at > RealRenderer.CURTIS_STILL_MS + 8_000L && at < RealRenderer.CURTIS_STILL_MS + 14_000L)
    }
}
