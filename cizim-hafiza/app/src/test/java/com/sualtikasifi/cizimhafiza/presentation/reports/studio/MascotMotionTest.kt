package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import com.sualtikasifi.cizimhafiza.presentation.reports.studio.mascot.MascotEmotion
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.mascot.MascotMotion
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.mascot.MouthState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MascotMotionTest {
    @Test
    fun `the mouth opens at once but closes over a couple of frames`() {
        val level = { t: Long -> if (t in 0L..99L) 1f else 0f }
        assertEquals(1f, MascotMotion.mouthLevel(0L, level), 0.001f)
        // just after the syllable the mouth is still partly open, then it is shut
        assertTrue(MascotMotion.mouthLevel(110L, level) > 0.5f)
        assertEquals(0f, MascotMotion.mouthLevel(200L, level), 0.001f)
    }

    @Test
    fun `a change of pose is found with how long ago it was`() {
        val a = MascotMotion.Pose(MascotEmotion.Excited, MouthState.Closed)
        val b = MascotMotion.Pose(MascotEmotion.Excited, MouthState.Open)
        val pose = { t: Long -> if (t < 1_000L) a else b }
        val c = MascotMotion.lastChange(1_040L, 180L, pose)
        assertNotNull(c)
        c!!
        assertEquals(a, c.from)
        assertTrue(c.sinceMs in 30L..45L)
        assertNull(MascotMotion.lastChange(1_500L, 180L, pose))
        assertEquals(MascotMotion.MOUTH_FADE_MS, MascotMotion.fadeMs(a, b))
        assertEquals(MascotMotion.MOOD_FADE_MS, MascotMotion.fadeMs(a, MascotMotion.Pose(MascotEmotion.Laughing, MouthState.Open)))
    }

    @Test
    fun `the crossfade never leaves Karalak see-through`() {
        for (i in 0..20) {
            val (out, inc) = MascotMotion.crossfade(i / 20f)
            // one of the two is always nearly whole
            assertTrue(maxOf(out, inc) >= 0.85f)
        }
        assertEquals(1f to 0f, MascotMotion.crossfade(0f))
        assertEquals(0f to 1f, MascotMotion.crossfade(1f))
    }

    @Test
    fun `blinks come at an uneven pace and are the same every time`() {
        val a = MascotMotion.Blinks(60_000L)
        val b = MascotMotion.Blinks(60_000L)
        val starts = (0L until 60_000L step 10L).filter { a.isBlinking(it) && !a.isBlinking(it - 10L) }
        assertTrue(starts.size in 12..30)
        val gaps = starts.zipWithNext { x, y -> y - x }.toSet()
        assertTrue(gaps.size > 3)
        assertEquals(starts, (0L until 60_000L step 10L).filter { b.isBlinking(it) && !b.isBlinking(it - 10L) })
    }

    @Test
    fun `Karalak only hops for a moment after his mood changes`() {
        assertEquals(0f, MascotMotion.moodHop(null).first, 0f)
        assertTrue(MascotMotion.moodHop(MascotMotion.MOOD_HOP_MS / 2).first > 10f)
        assertEquals(0f, MascotMotion.moodHop(MascotMotion.MOOD_HOP_MS).first, 0f)
    }
}
