package com.sualtikasifi.cizimhafiza.presentation.common

import org.junit.Assert.assertEquals
import org.junit.Test

class PaintedSceneTest {
    @Test
    fun `the bottom band always ends on the bottom edge, even when the box is too short`() {
        // roomy: the middle band takes what is left and the bottom band sits right under it
        val roomy = bandLayout(h = 2000, off = 0, topDst = 400, botDst = 700)
        assertEquals(900, roomy.midDst)
        assertEquals(1300, roomy.bottomY)
        // too short (a tall keyboard): the bottom band used to start under the top band and run 66 px past the edge,
        // so the painted buttons slid down out from under what is drawn on them
        val short = bandLayout(h = 1060, off = 0, topDst = 435, botDst = 691)
        assertEquals(0, short.midDst)
        assertEquals(1060 - 691, short.bottomY)
        assertEquals(1060, short.bottomY + short.botDst)
    }

    @Test
    fun `a short box gives up plain paper rows, the bottom band's first`() {
        // enough room: nothing changes
        assertEquals(PaintedBands.Fit(430f, 1000f), PaintedBands.fit(1000f, 1200f, 430f, 360f, 1000f, 1230f))
        // 60 units short: all taken from where the bottom band starts
        assertEquals(PaintedBands.Fit(430f, 1060f), PaintedBands.fit(1000f, 940f, 430f, 360f, 1000f, 1230f))
        // 260 short: the bottom band gives its 230, the top band the remaining 30
        assertEquals(PaintedBands.Fit(400f, 1230f), PaintedBands.fit(1000f, 740f, 430f, 360f, 1000f, 1230f))
        // more than both can give: each stops at its limit (the drawing then overlaps rather than slides)
        assertEquals(PaintedBands.Fit(360f, 1230f), PaintedBands.fit(1000f, 100f, 430f, 360f, 1000f, 1230f))
    }
}
