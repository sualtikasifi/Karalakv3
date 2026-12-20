package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import com.sualtikasifi.cizimhafiza.domain.model.DrawingPoint
import com.sualtikasifi.cizimhafiza.util.GuessCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FriendLinkTest {
    @Test
    fun theLinkWithoutAWordIsThePlainOne() {
        assertEquals("https://karalak.com/c/", friendLink(""))
        assertEquals("https://karalak.com/c/", friendLink("   "))
    }

    @Test
    fun aWordRidesInTheLinkEscaped() {
        assertEquals("https://karalak.com/c/?w=tavus%20ku%C5%9Fu", friendLink(" tavus kuşu "))
    }

    @Test
    fun aSentDrawingReadsBackAsStrokes() {
        val strokes = listOf(listOf(DrawingPoint(10f, 10f), DrawingPoint(200f, 300f)), listOf(DrawingPoint(50f, 60f)))
        val back = GuessCodec.decodeStrokes(GuessCodec.encodeStrokes(strokes))
        assertEquals(2, back.size)
        assertTrue(back.all { it.isNotEmpty() })
    }
}
