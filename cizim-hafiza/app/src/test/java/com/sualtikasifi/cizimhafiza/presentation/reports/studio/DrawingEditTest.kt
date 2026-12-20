package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import com.sualtikasifi.cizimhafiza.domain.model.DrawingPoint
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.RealDrawing
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawingEditTest {
    private val line = listOf(DrawingPoint(0.1f, 0.1f), DrawingPoint(0.5f, 0.5f))
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun aDrawingSavedBeforeEditingStillReads() {
        val old = """{"id":"a","strokes":[[{"x":0.1,"y":0.1}]],"word":"tavus"}"""
        val d = json.decodeFromString<RealDrawing>(old)
        assertNull(d.originalStrokes)
        assertFalse(d.edited)
    }

    @Test
    fun theOriginalSurvivesSaving() {
        val d = RealDrawing("a", listOf(line, line), originalStrokes = listOf(line))
        val back = json.decodeFromString<RealDrawing>(json.encodeToString(d))
        assertTrue(back.edited)
        assertEquals(listOf(line), back.originalStrokes)
        assertEquals(2, back.strokes.size)
    }
}
