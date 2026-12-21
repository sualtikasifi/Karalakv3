package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.DoodleAnimals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DoodleAnimalsTest {
    @Test
    fun theSameWordSeedAndAbsurdityDrawTheSamePicture() {
        val a = DoodleAnimals.draw("kedi", 42, .5f)
        val b = DoodleAnimals.draw("kedi", 42, .5f)
        assertEquals(a.strokes, b.strokes)
        assertNotEquals(a.strokes, DoodleAnimals.draw("kedi", 43, .5f).strokes)
    }

    @Test
    fun everyRecipeDrawsAFiniteDoodleOfARealDrawingsSize() {
        for (t in DoodleAnimals.TEMPLATES) for (a in listOf(0f, .5f, 1f)) for (seed in 1..8) {
            val d = DoodleAnimals.draw(t, seed, a)
            val pts = d.strokes.flatten()
            assertTrue("$t has strokes", d.strokes.size in 3..60)
            assertTrue("$t has points", pts.size in 60..2500)
            assertTrue("$t is finite", pts.all { it.x.isFinite() && it.y.isFinite() && it.x >= 0f && it.y >= 0f && it.x < 700f && it.y < 700f })
            assertTrue(d.seconds in 3..9)
            assertTrue(d.exact)
        }
    }

    @Test
    fun nearAnimalsUseAnotherRecipeAndSayIt() {
        assertEquals("baykuş" to true, DoodleAnimals.resolve("Baykuş"))
        assertEquals("tilki" to false, DoodleAnimals.resolve("kurt"))
        assertEquals("kuş" to false, DoodleAnimals.resolve("güvercin"))
        assertEquals("fil" to true, DoodleAnimals.resolve("FİL"))
        assertEquals("köpek" to false, DoodleAnimals.resolve("bilgisayar"))
        assertTrue(DoodleAnimals.knows("tarantula"))
        assertFalse(DoodleAnimals.knows("bilgisayar"))
    }

    @Test
    fun everyAnimalWordOfTheGameIsKnown() {
        val words = "ahtapot, akrep, anakonda, arı, aslan, at, ateş böceği, ayı, ağaçkakan, ağustos böceği, balina, balon balığı, balık, baykuş, bit, bokböceği, boğa, böcek, bülbül, bıldırcın, dana, dağ keçisi, deniz aslanı, denizanası, denizatı, denizkestanesi, denizyıldızı, deve, dinozor, domuz, engerek, eşek, fare, fil, flamingo, gergedan, geyik, goril, güvercin, hamsi, hindi, horoz, inek, istiridye, kanguru, kaplan, kaplumbağa, karga, karides, karınca, karıncayiyen, katil balina, kedi, kelebek, kene, kertenkele, keçi, kirpi, koala, kobra, koyun, kunduz, kurbağa, kutup ayısı, kutup tilkisi, kuğu, kuş, köpek, köpekbalığı, kılıç balığı, kırkayak, lama, leopar, leylek, mamut, manda, maymun, muhabbet kuşu, panda, papağan, penguen, pervane, piton, puma, salyangoz, sincap, sinek, sivrisinek, solucan, su aygırı, sırtlan, tarantula, tavuk, tavus kuşu, tavşan, timsah, tosbağa, tırtıl, uğur böceği, yaban domuzu, yarasa, yarış atı, yengeç, yunus, yılan, yılan balığı, zebra, zürafa, çakal, çekirge, çita, çıngıraklı yılan, öküz, ördek, örümcek, örümcek maymunu".split(", ")
        val missing = words.filterNot { DoodleAnimals.knows(it) }
        assertEquals(emptyList<String>(), missing)
    }

    @Test
    fun aTypedWordGivesCountDifferentDoodlesAndEachRoundGivesNewOnes() {
        val a = DoodleAnimals.batch("fil", .5f, 0, 6)
        val b = DoodleAnimals.batch("fil", .5f, 1, 6)
        assertEquals(6, a.size)
        assertEquals(6, a.map { it.seed }.distinct().size)
        assertTrue(a.map { it.seed }.intersect(b.map { it.seed }.toSet()).isEmpty())
    }

    @Test
    fun theMixedPoolIsDifferentAnimalsOfTheKindAsked() {
        val m = DoodleAnimals.mixed(.5f, 0, 9)
        assertEquals(9, m.size)
        assertEquals(9, m.map { it.word }.distinct().size)
        val birds = DoodleAnimals.mixed(.5f, 3, 6, DoodleAnimals.Kind.Bird)
        assertTrue(birds.isNotEmpty() && birds.all { it.template in DoodleAnimals.Kind.Bird.templates })
        assertNotEquals(m.map { it.word }, DoodleAnimals.mixed(.5f, 1, 9).map { it.word })
    }

    @Test
    fun aFavouriteKeyDrawsTheSameDoodleAgain() {
        val d = DoodleAnimals.draw("zürafa", 777, .65f)
        assertEquals("zürafa|777|65", d.key)
    }
}

class DoodleAiTest {
    @Test
    fun anAnswerOfDoodlesBecomesDoodlesAndABrokenOneIsNotOne() {
        val stroke = "[[10,10],[40,12],[80,30],[120,60],[150,100]]"
        val one = "{\"strokes\":[$stroke,$stroke,$stroke,$stroke]}"
        val answer = "Tabii: {\"doodles\":[$one,$one]}"
        val parsed = com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.DoodleAiRules.parse(answer)!!
        assertEquals(2, parsed.size)
        val d = DoodleAnimals.fromPoints("kurbağa", 5, .5f, parsed.first())!!
        assertTrue(d.ai)
        assertEquals("yz|kurbağa|5", d.key)
        assertEquals(4, d.strokes.size)
        assertTrue(d.strokes.flatten().all { it.x >= 0f && it.y >= 0f && it.x.isFinite() })
        assertEquals(null, com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.DoodleAiRules.parse("olmaz"))
        assertEquals(null, com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.DoodleAiRules.parse("{\"doodles\":[{\"strokes\":[[[1,2],[3,4]]]}]}"))
        assertEquals(null, DoodleAnimals.fromPoints("x", 1, .5f, listOf(listOf(1.0 to 1.0, 2.0 to 2.0))))
    }
}
