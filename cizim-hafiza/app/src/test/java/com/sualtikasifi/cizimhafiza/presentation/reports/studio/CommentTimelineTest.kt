package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.CommentTimeline
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealComment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentTimelineTest {
    private fun voiced(ms: Long, pause: Boolean) = RealComment("a", "yorum", voice = "v.mp3", voiceMs = ms, pause = pause)

    @Test
    fun commentsFollowOneAnother() {
        val spans = CommentTimeline.spans(listOf(voiced(2000, false), voiced(1000, true)))
        assertEquals(2, spans.size)
        assertEquals(CommentTimeline.FIRST_AT, spans[0].startMs)
        assertEquals(CommentTimeline.FIRST_AT + CommentTimeline.VOICE_LEAD, spans[0].voiceAt)
        assertEquals(spans[0].endMs + CommentTimeline.GAP_MS, spans[1].startMs)
    }

    @Test
    fun blankCommentsAreSkipped() {
        val spans = CommentTimeline.spans(listOf(RealComment(text = " "), voiced(1000, false)))
        assertEquals(1, spans.size)
        assertEquals(1, spans[0].index)
    }

    @Test
    fun theVideoStandsStillOnlyThroughPausedComments() {
        val spans = CommentTimeline.spans(listOf(voiced(2000, false), voiced(1000, true)))
        val p = spans[1]
        // before the pause the video runs as it is
        assertEquals(p.startMs - 1, CommentTimeline.sourceAt(p.startMs - 1, spans))
        // during it, it stands on the frame where it stopped
        assertEquals(p.startMs, CommentTimeline.sourceAt(p.startMs + 500, spans))
        assertEquals(p.startMs, CommentTimeline.sourceAt(p.endMs - 1, spans))
        // after it, it carries on from there
        assertEquals(p.startMs + 100, CommentTimeline.sourceAt(p.endMs + 100, spans))
        assertEquals(p.durationMs, CommentTimeline.pausedMs(spans))
    }

    @Test
    fun theClipSoundIsCutAroundAPause() {
        val spans = CommentTimeline.spans(listOf(voiced(1000, true).copy(startMs = 2000L)))
        val p = spans[0]
        val pieces = CommentTimeline.pieces(500L, 8500L, spans)
        assertEquals(2, pieces.size)
        val (out1, src1, len1) = pieces[0]
        assertEquals(500L, out1); assertEquals(500L, src1); assertEquals(p.startMs - 500L, len1)
        val (out2, src2, len2) = pieces[1]
        assertEquals(p.endMs, out2); assertEquals(p.startMs, src2)
        assertEquals(8000L, len1 + len2)
    }

    @Test
    fun aPauseAfterTheClipLeavesItWhole() {
        val spans = CommentTimeline.spans(listOf(voiced(1000, true).copy(startMs = 20_000L)))
        val pieces = CommentTimeline.pieces(500L, 8500L, spans)
        assertEquals(listOf(Triple(500L, 500L, 8000L)), pieces)
    }

    @Test
    fun aCommentComesInAtItsOwnSecond() {
        val spans = CommentTimeline.spans(listOf(voiced(1000, false).copy(startMs = 4500L), voiced(1000, false).copy(startMs = 9000L)))
        assertEquals(4500L, spans[0].startMs)
        assertEquals(9000L, spans[1].startMs)
    }

    @Test
    fun aCardPlacedByHandKeepsItsSecondAndAnAutomaticOneWaits() {
        val spans = CommentTimeline.spans(listOf(voiced(3000, false).copy(startMs = 2000L), voiced(1000, false).copy(startMs = 2500L)))
        assertEquals(2500L, spans[1].startMs)
        val auto = CommentTimeline.spans(listOf(voiced(3000, false).copy(startMs = 2000L), voiced(1000, false)))
        assertEquals(auto[0].endMs + CommentTimeline.GAP_MS, auto[1].startMs)
        assertEquals(spans[0].endMs, CommentTimeline.earliestAt(listOf(voiced(3000, false).copy(startMs = 2000L), voiced(1000, false)), 1))
    }

    @Test
    fun aFasterReadingIsShorterAndCardsFollowIt() {
        val c = voiced(3000, false)
        assertEquals(2000L, c.readMs(1.5f))
        // a pace beyond the limit is held at it (1.8)
        assertEquals(1666L, c.copy(speed = 3f).readMs(1.5f))
        val slow = CommentTimeline.spans(listOf(c, c), 1f)
        val fast = CommentTimeline.spans(listOf(c, c), 1.5f)
        assertTrue(fast[0].durationMs < slow[0].durationMs)
        assertEquals(fast[0].endMs + CommentTimeline.GAP_MS, fast[1].startMs)
        assertEquals(2000L, fast[0].voiceMs)
        assertEquals(1.5f, fast[0].speed, 0.001f)
    }

    @Test
    fun aCommentsOwnSpeedBeatsTheVideos() {
        val c = voiced(3000, false).copy(speed = 1.8f)
        assertEquals(1.8f, c.speedOf(1.25f), 0.001f)
        assertEquals(1.25f, voiced(3000, false).speedOf(1.25f), 0.001f)
    }

    @Test
    fun anotherVoiceDropsTheReading() {
        val c = voiced(1000, false).copy(voiceId = "a")
        assertEquals(null, c.withVoiceId("b").voice)
        assertEquals("v.mp3", c.withVoiceId("a").voice)
    }
}
