package com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory

import com.sualtikasifi.cizimhafiza.domain.model.DrawingPoint
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioLang
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.PcmOps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryTest {

    // ---- the timeline

    @Test
    fun theVideoRunsDealThenDrawingsThenBreakThenTestThenScore() {
        val tl = MemoryTimeline(5, MemoryPace.Normal)
        assertEquals(MemoryPhase.Intro, tl.at(0).phase)
        assertEquals(MemoryPhase.Encode, tl.at(tl.encodeStart).phase)
        assertEquals(0, tl.at(tl.encodeStart).index)
        assertEquals(4, tl.at(tl.breakStart - 1).index)
        assertEquals(MemoryPhase.Break, tl.at(tl.breakStart).phase)
        assertEquals(MemoryPhase.Recall, tl.at(tl.recallStart).phase)
        assertFalse(tl.at(tl.recallStart).answering)
        assertTrue(tl.at(tl.answerAt(0)).answering)
        assertEquals(0L, tl.at(tl.answerAt(0)).localMs)
        assertEquals(1, tl.at(tl.askAt(1)).index)
        assertEquals(MemoryPhase.Finale, tl.at(tl.finaleStart).phase)
        assertEquals(MemoryPhase.Finale, tl.at(tl.totalMs + 500).phase)
        // five drawings at the normal pace: a short video, about 25 seconds
        assertTrue(tl.totalMs in 20_000L..28_000L)
    }

    @Test
    fun aLongDistractionOrCallMakesItsPartLongerNeverShorter() {
        val quiet = MemoryTimeline(4, MemoryPace.Fast)
        val talky = MemoryTimeline(4, MemoryPace.Fast, distractMs = 4_000, ctaMs = 5_000)
        assertEquals(MemoryTimeline.BREAK_MIN_MS, quiet.breakMs)
        assertEquals(4_000 + MemoryTimeline.BREAK_TAIL_MS, talky.breakMs)
        assertEquals(5_000 + MemoryTimeline.FINALE_TAIL_MS, talky.finaleMs)
        assertTrue(talky.totalMs > quiet.totalMs)
        // the spoken lines start inside their own parts
        assertTrue(talky.distractAt in talky.breakStart until talky.recallStart)
        assertTrue(talky.ctaAt in talky.finaleStart until talky.totalMs)
    }

    @Test
    fun theClockCountsThreeTwoOneAndTicksAsEachNumberComesUp() {
        val tl = MemoryTimeline(3, MemoryPace.Normal)
        val ask = tl.pace.askMs
        assertEquals(3, tl.clockAt(0))
        assertEquals(2, tl.clockAt(ask / 3 + 1))
        assertEquals(1, tl.clockAt(ask - 1))
        assertEquals(1, tl.clockAt(ask + 400))
        val ticks = tl.ticks(1)
        assertEquals(3, ticks.size)
        assertEquals(tl.askAt(1), ticks.first())
        assertTrue(ticks.all { it in tl.askAt(1) until tl.answerAt(1) })
    }

    @Test(expected = IllegalArgumentException::class)
    fun aTestNeedsAtLeastThreeDrawings() {
        MemoryTimeline(2, MemoryPace.Normal)
    }

    // ---- the copy

    @Test
    fun accentsAreMarkedWithAsterisksAndLeftOutOfTheSpokenLine() {
        val line = MemoryCopy.fill(MemoryCopy.hook(MemoryHook.Count, StudioLang.Tr), 5, 7, null)
        assertEquals("*5 çizim* ezberle. Kaçını hatırlayacaksın?", line)
        assertEquals("5 çizim ezberle. Kaçını hatırlayacaksın?", MemoryCopy.plain(line))
        assertEquals(listOf("5 çizim" to true, " ezberle. Kaçını hatırlayacaksın?" to false), MemoryCopy.spans(line))
        // an asterisk left open marks the rest
        assertEquals(listOf("a " to false, "b c" to true), MemoryCopy.spans("a *b c"))
    }

    @Test
    fun everyLineExistsInEveryLanguage() {
        for (lang in StudioLang.entries) {
            MemoryHook.entries.forEach { assertTrue(MemoryCopy.hook(it, lang).isNotBlank()) }
            assertEquals(5, MemoryCopy.distractions(lang).size)
            MemoryPhase.entries.forEach { assertTrue(MemoryCopy.phase(it, lang).isNotBlank()) }
            assertTrue(MemoryCopy.caption(lang, 3, 5).contains("3"))
            assertTrue(MemoryCopy.hashtags(lang).contains("#karalak"))
        }
    }

    @Test
    fun theScoreLadderCoversEveryScoreOnce() {
        for (n in MemoryTimeline.MIN_COUNT..MemoryTimeline.MAX_COUNT) {
            val ladder = MemoryCopy.ladder(n, StudioLang.En)
            assertEquals("$n/$n", ladder[0].first)
            val sharp = MemoryCopy.sharpFrom(n)
            assertTrue(sharp in 1 until n)
            assertTrue(ladder[2].first.startsWith("0"))
        }
        assertEquals(listOf("5/5", "3–4", "0–2"), MemoryCopy.ladder(5, StudioLang.Tr).map { it.first })
        assertEquals(listOf("3/3", "2", "0–1"), MemoryCopy.ladder(3, StudioLang.Tr).map { it.first })
    }

    // ---- the words

    private val words = MemoryWords.parse(
        mapOf(
            StudioLang.Tr to """[{"id":1,"text":"kedi","category":"Hayvanlar","difficulty":"EASY"},{"id":2,"text":"simitçi","category":"Meslekler","difficulty":"HARD"}]""",
            StudioLang.En to """[{"id":1,"text":"cat","category":"Animals","difficulty":"EASY"},{"id":2,"text":"simit seller","category":"Professions","difficulty":"HARD","approved":false}]"""
        )
    )

    @Test
    fun aWordIsFoundByItsTextInAnyLanguageAndShownInTheVideosLanguage() {
        assertEquals(1L, words.idOf("cat"))
        assertEquals(1L, words.idOf("  Kedi "))
        assertEquals("kedi", words.word(1, StudioLang.Tr))
        assertEquals("cat", words.word(1, StudioLang.En))
        assertEquals("Animals", words.category(1, StudioLang.En))
        assertEquals(2, words.difficulty(2))
        // a word kept out of the other languages is not shown in them
        assertNull(words.word(2, StudioLang.En))
        assertEquals("simitçi", words.word(2, StudioLang.Tr))
        assertNull(words.word(1, StudioLang.Pt))
        assertNull(words.idOf("köpek"))
    }

    // ---- the picker

    private fun scribble(seed: Int): List<List<DrawingPoint>> {
        val r = kotlin.random.Random(seed)
        return List(3) { List(12) { DrawingPoint(r.nextFloat() * 300f, r.nextFloat() * 300f) } }
    }

    private fun candidate(id: Long, category: String, forgot: Boolean = false, pool: Boolean = true, difficulty: Int = 0, word: String = "word$id") =
        MemoryCandidate(MemoryItem((if (pool) "pool:" else "own:") + id, id, scribble(id.toInt()), forgot, pool), word, category, difficulty)

    @Test
    fun aDrawingMustReadAsADrawing() {
        assertTrue(MemoryPicker.drawable(scribble(1)))
        // a dot, a straight line, nothing
        assertFalse(MemoryPicker.drawable(listOf(listOf(DrawingPoint(5f, 5f)))))
        assertFalse(MemoryPicker.drawable(listOf(List(20) { DrawingPoint(it * 10f, 50f) })))
        assertFalse(MemoryPicker.drawable(emptyList()))
    }

    @Test
    fun wordsMustFitTheLetterBoxes() {
        assertTrue(MemoryPicker.fits("su aygırı"))
        assertFalse(MemoryPicker.fits("x"))
        assertFalse(MemoryPicker.fits("çok uzun bir kelime grubu"))
        assertFalse(MemoryPicker.fits("abcdefghijklmnopq"))
    }

    @Test
    fun theTestTakesEachWordOnceVariesCategoriesAndPutsInADrawingItsDrawerForgot() {
        val cats = listOf("A", "B", "C", "D", "E", "F")
        val candidates = (1L..30L).map { candidate(it, cats[(it % cats.size).toInt()], forgot = it == 17L) } +
            candidate(5L, "A") // the same word drawn twice
        val picked = MemoryPicker.pick(candidates, 5, seed = 42, source = MemorySource.Pool)
        assertEquals(5, picked.size)
        assertEquals(5, picked.map { it.item.wordId }.toSet().size)
        assertEquals(5, picked.map { it.category }.toSet().size)
        assertTrue(picked.any { it.item.drawerForgot })
        // the forgotten one is the hardest, shown early so it is asked last
        val hard = MemoryPicker.hardest(picked)!!
        assertTrue(picked[hard].item.drawerForgot)
        assertTrue(hard <= 1)
        // the same seed deals the same cards; another seed deals others
        assertEquals(picked, MemoryPicker.pick(candidates, 5, seed = 42, source = MemorySource.Pool))
        assertNotEquals(picked, MemoryPicker.pick(candidates, 5, seed = 43, source = MemorySource.Pool))
    }

    @Test
    fun recentlyUsedWordsAreLeftOutWhileThereAreEnoughOthers() {
        val candidates = (1L..8L).map { candidate(it, "C$it") }
        val avoid = setOf(1L, 2L, 3L)
        val picked = MemoryPicker.pick(candidates, 5, seed = 1, source = MemorySource.Pool, avoid = avoid)
        assertTrue(picked.none { it.item.wordId in avoid })
        // not enough fresh ones: the used ones fill in
        assertEquals(5, MemoryPicker.pick(candidates, 5, seed = 1, source = MemorySource.Pool, avoid = (1L..6L).toSet()).size)
    }

    @Test
    fun theSourceDecidesWhereTheDrawingsComeFrom() {
        val candidates = (1L..6L).map { candidate(it, "P$it", pool = true) } + (7L..12L).map { candidate(it, "O$it", pool = false) }
        assertTrue(MemoryPicker.pick(candidates, 4, 3, MemorySource.Own).none { it.item.fromPool })
        assertTrue(MemoryPicker.pick(candidates, 4, 3, MemorySource.Pool).all { it.item.fromPool })
        // mixed: the pool first
        assertTrue(MemoryPicker.pick(candidates, 4, 3, MemorySource.Mixed).all { it.item.fromPool })
        assertEquals(8, MemoryPicker.pick(candidates, 8, 3, MemorySource.Mixed).size)
    }

    @Test
    fun aTieForHardestIsNoHardest() {
        val two = listOf(candidate(1, "A", difficulty = 2), candidate(2, "B", difficulty = 2), candidate(3, "C"))
        assertNull(MemoryPicker.hardest(two))
        assertEquals(1, MemoryPicker.hardest(listOf(candidate(1, "A"), candidate(2, "B", difficulty = 1), candidate(3, "C"))))
    }

    @Test
    fun noDrawingIsAskedWhereItWasShownAndTheHardestIsAskedLast() {
        for (n in 3..8) {
            for (seed in 0L..30L) {
                val last = (seed % 2).toInt()
                val order = MemoryPicker.recallOrder(n, last, seed)
                assertEquals((0 until n).toSet(), order.toSet())
                assertTrue(order.withIndex().none { it.index == it.value })
                assertEquals(last, order.last())
            }
        }
        assertEquals(3, MemoryPicker.recallOrder(3, null, 5).size)
    }

    // ---- the sounds

    @Test
    fun everyEffectIsAudibleBoundedAndTheSameEachTime() {
        val all = listOf(
            MemorySfx.whoosh(), MemorySfx.pop(), MemorySfx.tick(), MemorySfx.tick(last = true), MemorySfx.stamp(),
            MemorySfx.ding(MemorySfx.answerNote(2)), MemorySfx.riser(600), MemorySfx.riffle(), MemorySfx.sparkle(),
            MemorySfx.arpeggio(), MemorySfx.scribble(400)
        )
        all.forEach { pcm ->
            assertEquals(MemorySfx.RATE, pcm.sampleRate)
            assertTrue(pcm.samples.isNotEmpty())
            assertTrue(PcmOps.audible(pcm))
            assertTrue(pcm.samples.all { it in -32_767..32_767 })
        }
        assertEquals(MemorySfx.whoosh(300, 4).samples.toList(), MemorySfx.whoosh(300, 4).samples.toList())
        assertEquals(MemorySfx.RATE * 400 / 1000, MemorySfx.scribble(400).samples.size)
        // the answers' bells climb
        assertTrue((0 until 7).all { MemorySfx.answerNote(it) < MemorySfx.answerNote(it + 1) })
    }
}
