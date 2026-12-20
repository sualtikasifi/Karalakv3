package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs.ContentPack
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CommentLibrary
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.PlayerProfiles
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealComment
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealReveal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class CurtisWorkloadTest {
    private fun c(user: String, text: String, voice: String? = null) = RealComment(user, text, voice = voice, voiceMs = if (voice != null) 2000L else 0L)

    @Test fun libraryCountsVideosAndPrefersTheVoicedOne() {
        val videos = listOf(
            listOf(c("kara.kedi", "keşke olsa"), c("mert", "çok iyi", "a.mp3")),
            listOf(c("Kara.Kedi", "keşke olsa", "b.mp3"), c("kara.kedi", "keşke olsa"))
        )
        val out = CommentLibrary.collect(videos, emptyList())
        assertEquals(2, out.size)
        val kedi = out.first { it.comment.user.equals("kara.kedi", true) }
        assertEquals(2, kedi.uses)            // two videos, the repeat inside one video is not counted twice
        assertEquals("b.mp3", kedi.comment.voice)
        assertEquals("mert", out.first().comment.user) // the least used comes first
    }

    @Test fun libraryLeavesOutWhatTheVideoAlreadyHas() {
        val out = CommentLibrary.collect(listOf(listOf(c("a", "x"), c("b", "y"))), listOf(c("A", "X")))
        assertEquals(listOf("b"), out.map { it.comment.user })
    }

    @Test fun libraryCommentLosesItsPlaceAndAMissingVoice() {
        val old = c("a", "x", "v.mp3").copy(startMs = 5000L)
        val kept = CommentLibrary.forVideo(old) { true }
        assertEquals(RealComment.AUTO, kept.startMs)
        assertEquals("v.mp3", kept.voice)
        val lost = CommentLibrary.forVideo(old) { false }
        assertNull(lost.voice)
        assertFalse(lost.voiced)
    }

    @Test fun localProfileHoldsTogether() {
        val random = Random(7)
        val seen = HashSet<String>()
        repeat(300) {
            StudioLang.entries.forEach { lang ->
                val p = PlayerProfiles.local(lang, emptyList(), random)
                assertTrue(p.nickname, p.nickname.length in 3..PlayerProfiles.NAME_CHARS)
                assertTrue(p.nickname, p.nickname.all { it in 'a'..'z' || it in '0'..'9' || it == '.' || it == '_' })
                assertTrue(p.level in 1..PlayerProfiles.MAX_LEVEL)
                seen += p.nickname
            }
        }
        assertTrue(seen.size > 200)
    }

    @Test fun localProfileAvoidsRecentNames() {
        val p = PlayerProfiles.local(StudioLang.Tr, emptyList(), Random(1))
        repeat(50) { assertFalse(PlayerProfiles.local(StudioLang.Tr, listOf(p.nickname), Random(1)).nickname == p.nickname) }
    }

    @Test fun packOptionsFillTheHookList() {
        val pack = ContentPack(id = "p", createdAt = 0L, format = StudioFormat.TomCurtis.name, topLine = "Bir", topLineOptions = listOf("İki", "Bir", " "))
        val out = pack.applyTo(RealReveal("s"), curtis = true)
        assertEquals("Bir", out.topLine)
        assertEquals(listOf("Bir", "İki"), out.topOptions)
        // a list the developer already has is left alone
        assertEquals(listOf("Z"), pack.applyTo(RealReveal("s", topOptions = listOf("Z")), curtis = true).topOptions)
    }
}
