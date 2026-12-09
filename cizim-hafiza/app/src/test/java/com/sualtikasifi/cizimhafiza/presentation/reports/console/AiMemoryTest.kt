package com.sualtikasifi.cizimhafiza.presentation.reports.console

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiMemoryTest {
    @Test fun noNotesAddNothing() = assertEquals("", AiMemory.block(emptyList()))

    @Test fun notesAreListedOldestFirstSoTheNewestWins() {
        val b = AiMemory.block(listOf(MemoryNote("yeni", 2), MemoryNote("eski", 1)))
        assertTrue(b.indexOf("- eski") in 1 until b.indexOf("- yeni"))
    }

    @Test fun anOverlongBlockKeepsTheNewestNotes() {
        val list = (1L..40L).map { MemoryNote("not$it " + "x".repeat(500), it) }
        val b = AiMemory.block(list)
        assertTrue(b.length <= 8200)
        assertTrue(b.contains("not40 "))
        assertTrue(!b.contains("not1 "))
    }

    @Test fun jsonRoundTripsAndTidyKeepsTheNewest() {
        val list = (1L..70L).map { MemoryNote("n$it", it) }
        val tidy = AiMemory.tidy(list)
        assertEquals(AiMemory.MAX_NOTES, tidy.size)
        assertEquals(11L, tidy.first().at)
        assertEquals(tidy, AiMemory.fromJson(AiMemory.toJson(tidy)))
    }
}
