package com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory

import com.sualtikasifi.cizimhafiza.domain.model.DrawingStroke
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.SpokenLine
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioLang
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.mascot.MascotEmotion

/** One card of the test as the video shows it: its word and category in the video's language, the drawing, and whether its drawer forgot it. */
data class MemoryCard(val word: String, val category: String, val strokes: List<DrawingStroke>, val drawerForgot: Boolean = false)

/**
 * Everything one "Hafıza Testi" video is made from: the cards in the order they are shown, the order they are asked in
 * ([order], indices into [cards]), the pace, the three lines (the hook and the call may mark words with asterisks), the
 * episode, whether each answer's first letter is given away, and the players' own recall rate when it is known.
 */
data class MemoryPlan(
    val lang: StudioLang,
    val cards: List<MemoryCard>,
    val order: List<Int>,
    val pace: MemoryPace,
    val hook: String,
    val distract: String,
    val cta: String,
    val episode: Int,
    val firstLetter: Boolean = false,
    val rate: Int? = null,
    /** Decides the scatter of the confetti and the like, so the same plan always makes the same video. */
    val seed: Long = 1L
) {
    val count: Int get() = cards.size

    /** The spoken lines in the order of [MemoryTimeline.LINE_HOOK], [MemoryTimeline.LINE_DISTRACT], [MemoryTimeline.LINE_CTA]. */
    fun lines(): List<SpokenLine> = listOf(
        SpokenLine(MemoryCopy.plain(hook), MascotEmotion.Excited),
        SpokenLine(MemoryCopy.plain(distract), MascotEmotion.Suspicious),
        SpokenLine(MemoryCopy.plain(cta), MascotEmotion.Point)
    )
}
