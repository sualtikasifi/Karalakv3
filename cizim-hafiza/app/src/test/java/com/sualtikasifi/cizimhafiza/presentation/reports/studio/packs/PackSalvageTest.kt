package com.sualtikasifi.cizimhafiza.presentation.reports.studio.packs

import kotlinx.serialization.json.JsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PackSalvageTest {
    @Test
    fun aCutAnswerKeepsItsWholePacks() {
        val cut = """{"packs":[{"slot":1,"index":1,"title":"a } b \"q\"","why":"x"},{"slot":2,"index":2,"title":"b","why":"y"},{"slot":3,"index":3,"title":"yarım kal"""
        val o = PackCopy.salvage(cut)
        assertNotNull(o)
        assertEquals(2, (o!!["packs"] as JsonArray).size)
    }

    @Test
    fun nothingWholeIsNull() {
        assertNull(PackCopy.salvage("""{"packs":[{"slot":1,"ind"""))
        assertNull(PackCopy.salvage("merhaba"))
    }
}
