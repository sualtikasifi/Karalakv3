package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CurtisEnding
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CurtisGroup
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CurtisLayout
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CurtisOpening
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealCopy
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealPhase
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealReveal
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealTimeline
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CurtisOpeningTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `message and band are off by default, also in a layout saved before they could be hidden`() {
        assertFalse(CurtisLayout().msgOn)
        assertFalse(CurtisLayout().bandOn)
        val old = json.decodeFromString(CurtisLayout.serializer(), """{"cardX":0.2,"msgScale":1.1}""")
        assertFalse(old.on(CurtisGroup.Message))
        assertFalse(old.on(CurtisGroup.Band))
        assertTrue(old.on(CurtisGroup.Card))
    }

    @Test
    fun `clamping and moving keep a group on`() {
        val l = CurtisLayout(cardScale = 9f).withOn(CurtisGroup.Band, true).withOn(CurtisGroup.Message, true)
        val c = l.clamped().with(CurtisGroup.Band, x = 0.3f).mirrored()
        assertTrue(c.bandOn)
        assertTrue(c.msgOn)
        assertEquals(CurtisLayout.MAX_SCALE, c.cardScale, 0f)
        // the card cannot be hidden
        assertTrue(CurtisLayout().withOn(CurtisGroup.Card, false).on(CurtisGroup.Card))
    }

    @Test
    fun `an opening is off at 0 and kept between its bounds otherwise`() {
        assertEquals(0L, CurtisOpening.clamp(0L))
        assertEquals(0L, CurtisOpening.clamp(-5L))
        assertEquals(CurtisOpening.MIN_MS, CurtisOpening.clamp(100L))
        assertEquals(CurtisOpening.MAX_MS, CurtisOpening.clamp(99_000L))
        assertEquals(1200L, CurtisOpening.clamp(1200L))
        assertEquals(CurtisOpening.WIPE_MS, CurtisOpening.wipeMs(1000L))
        assertEquals(500L, CurtisOpening.wipeMs(500L))
        assertEquals(CurtisOpening.DEFAULT_MS, RealReveal("a").openMs)
    }

    @Test
    fun `the clip starts after the opening`() {
        val r = RealReveal("a", clipMs = 6000L)
        val events = RealTimeline.build(listOf(r), CurtisOpening.clamp(r.openMs))
        assertEquals(RealPhase.Hook, events.first().phase)
        assertEquals(1000L, events.first().durationMs)
        assertEquals(1000L, events.first { it.phase == RealPhase.Clip }.clipAtMs)
    }

    @Test
    fun `the wipe's line runs from the frame's bottom to its top`() {
        assertEquals(1920f, CurtisOpening.lineY(0f, 1920), 0f)
        assertEquals(960f, CurtisOpening.lineY(0.5f, 1920), 0.01f)
        assertEquals(0f, CurtisOpening.lineY(1f, 1920), 0f)
        assertEquals(0f, CurtisOpening.lineY(3f, 1920), 0f)
        var last = 1921f
        for (i in 0..20) { val y = CurtisOpening.lineY(i / 20f, 1920); assertTrue(y <= last); last = y }
    }

    @Test
    fun `the video prompt asks for the big move in the first second`() {
        assertTrue(RealCopy.CURTIS_VIDEO_OPEN.contains("İLK SANİYENİN"))
    }

    @Test
    fun `the ending lies over the clip's last moment without making the video longer`() {
        val r = RealReveal("a", clipMs = 6000L)
        assertTrue(r.endOn)
        val events = RealTimeline.build(listOf(r), 1000L, outroMs = CurtisEnding.MS)
        val clip = events.first { it.phase == RealPhase.Clip }
        val end = events.last()
        assertEquals(RealPhase.Outro, end.phase)
        assertEquals(7000L, end.endMs)
        assertEquals(7000L - CurtisEnding.MS, end.startMs)
        assertEquals(clip.endMs, end.startMs)
        // the clip keeps playing under it
        assertEquals(1000L, end.clipAtMs)
        assertEquals(6000L, end.clipMs)
    }

    @Test
    fun `a looped video keeps its music up through the curtains`() {
        val total = 8000L
        val clip = 1000L until total
        val looped = { ms: Long -> com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealMix.gainAt(ms, total, emptyList(), clip, looped = true) }
        // the opening's wipe and the ending's: full music, none of the usual fade in or out
        assertEquals(1f, looped(100L), 0f)
        assertEquals(1f, looped(900L), 0f)
        assertEquals(com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealMix.UNDER_CLIP, looped(total - 500L), 0f)
        assertEquals(com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealMix.UNDER_CLIP, looped(total - 100L), 0f)
        // a video that does not loop still fades in and out
        val plain = com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealMix.gainAt(100L, total, emptyList(), clip)
        assertTrue(plain < 1f)
    }
}
