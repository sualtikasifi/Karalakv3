package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import com.sualtikasifi.cizimhafiza.domain.model.AvatarFrame
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.Gender
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.NameStyle
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.PlayerProfiles
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealReveal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/** The made-up player on the card, and the developer's own idea steering the scene (which must leave the prompt untouched without one). */
class PlayerProfilesAndIdeaTest {

    private fun answer(name: String, level: Int, avatar: String, frame: String) =
        "{\"nickname\":\"$name\",\"gender\":\"f\",\"level\":$level,\"avatar\":\"$avatar\",\"frame\":\"$frame\"}"

    @Test
    fun aGirlsNameNeverGetsABoysPicture() {
        repeat(30) { seed ->
            val p = PlayerProfiles.parse(answer("zeynep_34", 12, "wolf", "SCRIBBLER"), Gender.Female, emptyList(), Random(seed.toLong()))!!
            assertFalse(PlayerProfiles.AVATAR_GENDER[p.avatar] == "m")
        }
        val boy = PlayerProfiles.parse(answer("mert07", 12, "puppy_girl", "SCRIBBLER"), Gender.Male, emptyList(), Random(1))!!
        assertFalse(PlayerProfiles.AVATAR_GENDER[boy.avatar] == "f")
        // a fitting picture is kept
        assertEquals("fox", PlayerProfiles.parse(answer("kara.kedi", 8, "fox", "SCRIBBLER"), Gender.Neutral, emptyList())!!.avatar)
    }

    @Test
    fun theFrameNeverOutrunsTheLevel() {
        val low = PlayerProfiles.parse(answer("can2009", 5, "fox", "GRAND_MASTER"), Gender.Male, emptyList())!!
        assertEquals(AvatarFrame.SCRIBBLER.name, low.frame)
        val mid = PlayerProfiles.parse(answer("can2009", 35, "fox", "ARTIST"), Gender.Male, emptyList())!!
        assertEquals("ARTIST", mid.frame)
        val store = PlayerProfiles.parse(answer("can2009", 10, "fox", "FLAME_RING"), Gender.Male, emptyList())!!
        assertEquals(AvatarFrame.ARTIST.name, store.frame)
        val rich = PlayerProfiles.parse(answer("can2009", 40, "fox", "FLAME_RING"), Gender.Male, emptyList())!!
        assertEquals("FLAME_RING", rich.frame)
        assertEquals(100, PlayerProfiles.parse(answer("can2009", 900, "fox", "x"), Gender.Male, emptyList())!!.level)
    }

    @Test
    fun namesAreCleanedAndRepeatsRefused() {
        assertEquals("ayse_34", PlayerProfiles.parse(answer("@ayse 34", 9, "fox", ""), Gender.Female, emptyList())!!.nickname)
        assertNull(PlayerProfiles.parse(answer("ab", 9, "fox", ""), Gender.Female, emptyList()))
        assertNull(PlayerProfiles.parse(answer("Ayşe_34", 9, "fox", ""), Gender.Female, listOf("ayse_34")))
        assertNull(PlayerProfiles.parse("üzgünüm", Gender.Female, emptyList()))
        assertTrue(PlayerProfiles.parse(answer("x".repeat(50), 9, "fox", ""), Gender.Female, emptyList())!!.nickname.length <= PlayerProfiles.NAME_CHARS)
    }

    @Test
    fun thePromptAsksForTheKindOfNameAndListsOnlyRealChoices() {
        val text = PlayerProfiles.prompt(StudioLang.Pt, Gender.Female, NameStyle.NameDigits, listOf("mert07"))
        assertTrue(text.contains("Brezilya"))
        assertTrue(text.contains("mert07"))
        assertTrue(text.contains("puppy_girl (kız)"))
        assertTrue(text.contains("wolf (erkek)"))
        assertFalse(text.contains("CHERRY_BLOSSOM_GOLD"))
    }

    private val reveal = RealReveal("a", kind = "canlı", describe = "yuvarlak gövde")

    @Test
    fun withoutAnIdeaTheScenePromptsAreExactlyAsTheyWere() {
        assertEquals("", RealCopy.ideaBlock("  "))
        for (curtis in listOf(false, true)) {
            val plain = RealCopy.pitchPrompt("kedi", reveal, curtis)
            assertEquals(plain, RealCopy.pitchPrompt("kedi", reveal, curtis, idea = ""))
            assertFalse(plain.contains("GELİŞTİRİCİNİN FİKRİ"))
        }
    }

    @Test
    fun anIdeaIsAddedBeforeTheAnswerFormatAndTheRulesStay() {
        for (curtis in listOf(false, true)) {
            val plain = RealCopy.pitchPrompt("kedi", reveal, curtis)
            val steered = RealCopy.pitchPrompt("kedi", reveal, curtis, idea = "Kedi bir kapıdan sessizce geçsin")
            assertTrue(steered.contains("“Kedi bir kapıdan sessizce geçsin”"))
            assertTrue(steered.indexOf("GELİŞTİRİCİNİN FİKRİ") < steered.indexOf("Yalnızca şu JSON'u yaz"))
            assertTrue(steered.contains("KESİN KURALLAR"))
            // nothing of the original is lost: removing the idea block gives the original back
            assertEquals(plain, steered.replace(RealCopy.ideaBlock("Kedi bir kapıdan sessizce geçsin"), ""))
            assertNotNull(RealCopy.parsePitches("{\"ideas\":[{\"joke\":\"a\",\"scene\":\"b\"}]}"))
        }
    }
}
