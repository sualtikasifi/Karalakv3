package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CommentIdeaRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentIdeasTest {
    private fun answer(vararg c: String) = """{"candidates":["x"],"comments":[${c.joinToString(",")}]}"""
    private fun c(user: String, text: String, likes: String = "5605", age: String = "3g", voice: String = "kadin") =
        """{"user":"$user","text":"$text","likes":"$likes","age":"$age","voice":"$voice","type":"gözlem"}"""

    @Test
    fun likesAreWrittenWithDots() {
        assertEquals("5.605", CommentIdeaRules.likes("5605"))
        assertEquals("5.605", CommentIdeaRules.likes("5,605"))
        assertEquals("12", CommentIdeaRules.likes("12"))
        assertEquals("1.234.567", CommentIdeaRules.likes("1234567"))
    }

    @Test
    fun ageKeepsOnlyKnownUnits() {
        assertEquals("3g", CommentIdeaRules.age("3g"))
        assertEquals("5sa", CommentIdeaRules.age(" 5 SA "))
        assertEquals("", CommentIdeaRules.age("üç gün önce"))
    }

    @Test
    fun emojiTagsAndTheSeriesNameAreCleanedOrDropped() {
        val out = CommentIdeaRules.parse(
            answer(
                c("ayse.t", "geçen yaz bir tane çarptı bacağıma 😂 #komik"),
                c("tomcurtis_fan", "güzel video"),
                c("kerem_07", "Tom Curtis bunu çizmiş")
            ), emptyList(), 1L
        )
        assertNotNull(out)
        assertEquals(1, out!!.size)
        assertEquals("geçen yaz bir tane çarptı bacağıma", out[0].text)
        assertEquals("5.605", out[0].likes)
        assertEquals("kadin", out[0].voice)
    }

    @Test
    fun commentsLikeOnesSeenOrLikeEachOtherAreLeftOut() {
        val out = CommentIdeaRules.parse(
            answer(
                c("a_one", "annem bir şey olmaz deyip girmişti üç gün şişti kolu"),
                c("b_two", "Annem bir şey olmaz deyip girmişti 3 gün şişti kolu"),
                c("c_three", "çamaşır filesi sandım ilk"),
                c("d_four", "tamamen farklı bir yorum yazıyorum burada")
            ), listOf("çamaşır filesi sandım ilk"), 1L
        )!!
        assertEquals(listOf("a_one", "d_four"), out.map { it.user })
    }

    @Test
    fun longCommentsAreCutAndBadUsersDropped() {
        val long = (1..40).joinToString(" ") { "kelime$it" }
        val out = CommentIdeaRules.parse(answer(c("ok_user", long), c("x", "kısa kullanıcı adı çok kısa")), emptyList(), 1L)!!
        assertEquals(1, out.size)
        assertTrue(out[0].text.split(' ').size <= CommentIdeaRules.MAX_WORDS)
    }

    @Test
    fun notJsonIsNull() {
        assertNull(CommentIdeaRules.parse("özür dilerim", emptyList(), 1L))
    }

    @Test
    fun promptCarriesVideoExamplesAndWhatToAvoid() {
        val p = CommentIdeaRules.prompt("- Kelime: \"denizanası\"\n", "KUMSALDA KARŞIMA ÇIKAN", listOf("örnek yorum bir"), listOf("eski yorum"), listOf("kötü yorum"), StudioLang.Tr, 0)
        assertTrue(p.contains("denizanası") && p.contains("KUMSALDA KARŞIMA ÇIKAN"))
        assertTrue(p.contains("örnek yorum bir") && p.contains("eski yorum") && p.contains("kötü yorum"))
        assertFalse(p.contains("İngilizce"))
        assertTrue(CommentIdeaRules.prompt("", "", emptyList(), emptyList(), emptyList(), StudioLang.En, 1).contains("İngilizce"))
    }

    @Test
    fun anAnswerCutOffInTheMiddleKeepsTheWholeCommentsBeforeTheCut() {
        val cut = """{"candidates":["a"],"comments":[""" + c("ayse.t", "geçen yaz çarptı bacağıma") + "," + c("kerem_07", "çamaşır filesi sandım") + """,{"user":"yarim_kal","text":"bu yorum yarıda kes"""
        val out = CommentIdeaRules.parse(cut, emptyList(), 1L)!!
        assertEquals(listOf("ayse.t", "kerem_07"), out.map { it.user })
    }

    @Test
    fun aBrokenCommentDoesNotCostTheOthers() {
        // an unescaped quote breaks the whole JSON; the comments that are whole still come through
        val broken = """{"comments":[""" + c("ok_user", "düzgün bir yorum yazıyorum") + """,{"user":"bozuk_user","text":"annem "bir şey olmaz" dedi","likes":"5"},""" + c("sonraki_k", "bu da düzgün ikinci yorum") + "]}"
        val out = CommentIdeaRules.parse(broken, emptyList(), 1L)!!
        assertTrue(out.any { it.user == "ok_user" })
        assertTrue(out.any { it.user == "sonraki_k" })
    }
}

class PromptTemplatesTest {
    @Test
    fun placesAreFilledAndUnknownOnesStayAndEmptyOnesCloseTheirGap() {
        val out = com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.PromptTemplates.render("a {{x}} b\n{{bos}}\n\n\n{{y}}\n{{yok}}", mapOf("x" to "1", "bos" to "", "y" to "2"))
        assertEquals("a 1 b\n\n2\n{{yok}}", out)
    }

    @Test
    fun theStudiosOwnPromptsLeaveNoPlaceUnfilledAndKeepTheirAnswerFormat() {
        val p = CommentIdeaRules.prompt("- Kelime: \"fil\"\n", "", emptyList(), emptyList(), emptyList(), StudioLang.Tr, 0)
        assertFalse(p.contains("{{"))
        assertTrue(p.contains("\"comments\""))
        // an own prompt without any place still gets the fixed answer format
        val own = CommentIdeaRules.prompt("- Kelime: \"fil\"\n", "", emptyList(), emptyList(), emptyList(), StudioLang.Tr, 0, "Sadece komik yorumlar yaz.")
        assertTrue(own.startsWith("Sadece komik yorumlar yaz."))
        assertTrue(own.contains("\"comments\""))
        for (k in com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.PromptKind.entries) {
            val used = Regex("\\{\\{(\\w+)}}").findAll(k.defaultBody).map { it.groupValues[1] }.toSet()
            assertTrue("${k.key}: every place is documented", used.all { u -> k.placeholders.any { it.first == u } })
        }
    }
}
