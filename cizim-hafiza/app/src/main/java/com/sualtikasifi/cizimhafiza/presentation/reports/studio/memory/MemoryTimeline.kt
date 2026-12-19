package com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory

import kotlin.math.max

/**
 * How fast "Hafıza Testi" runs: how long each drawing is shown to be memorised ([encodeMs]), how long the viewer has to
 * remember its word ([askMs]) and how long the answer stays ([answerMs]). The game itself gives a player 10 seconds to
 * remember; a feed gives a viewer about two, which is what makes it a test worth commenting on.
 */
enum class MemoryPace(val title: String, val encodeMs: Long, val askMs: Long, val answerMs: Long) {
    Relaxed("Rahat", 1_700L, 2_100L, 750L),
    Normal("Normal", 1_400L, 1_700L, 650L),
    Fast("Hızlı", 1_150L, 1_400L, 550L);

    companion object {
        fun of(name: String?): MemoryPace = entries.find { it.name == name } ?: Normal
    }
}

/** The parts of the video, in order: the deck dealt under the hook, the drawings to memorise, the break, the test, the score. */
enum class MemoryPhase { Intro, Encode, Break, Recall, Finale }

/**
 * Where a moment of the video falls: its [phase], the drawing it is about ([index], -1 when none), how far into that
 * part it is ([localMs]) and how long the part lasts ([lengthMs]). In [MemoryPhase.Recall], [answering] says whether the
 * answer is already showing ([localMs] then counts from the answer's start).
 */
data class MemoryMoment(
    val phase: MemoryPhase,
    val index: Int,
    val localMs: Long,
    val lengthMs: Long,
    val answering: Boolean = false
) {
    val progress: Float get() = if (lengthMs <= 0L) 1f else (localMs.toFloat() / lengthMs).coerceIn(0f, 1f)
}

/**
 * The whole video in time, from the number of drawings, the pace and how long two of the spoken lines run (the
 * distraction over the break, the call to comment over the score; 0 when silent). Every frame is drawn from this
 * alone, so the preview can show any moment and the export comes out the same.
 *
 *  0 ─ intro (deck, hook) ─ encode × n ─ break (distraction) ─ recall × n (question, answer) ─ finale (score, comments) ─ loop
 */
class MemoryTimeline(
    val count: Int,
    val pace: MemoryPace,
    distractMs: Long = 0L,
    ctaMs: Long = 0L
) {
    init {
        require(count in MIN_COUNT..MAX_COUNT) { "Hafıza Testi $MIN_COUNT–$MAX_COUNT çizimle yapılır" }
    }

    val encodeStart: Long = INTRO_MS
    val breakStart: Long = encodeStart + count * pace.encodeMs
    /** The break lasts at least [BREAK_MIN_MS], longer when the distraction takes longer to say. */
    val breakMs: Long = max(BREAK_MIN_MS, distractMs + BREAK_TAIL_MS)
    val recallStart: Long = breakStart + breakMs
    val recallItemMs: Long = pace.askMs + pace.answerMs
    val finaleStart: Long = recallStart + count * recallItemMs
    val finaleMs: Long = max(FINALE_MIN_MS, ctaMs + FINALE_TAIL_MS)
    val totalMs: Long = finaleStart + finaleMs

    /** When each spoken line starts: the hook at once, the distraction just into the break, the call as the score lands. */
    val hookAt: Long = HOOK_AT_MS
    val distractAt: Long = breakStart + DISTRACT_DELAY_MS
    val ctaAt: Long = finaleStart + CTA_DELAY_MS

    fun encodeAt(i: Int): Long = encodeStart + i * pace.encodeMs
    fun askAt(i: Int): Long = recallStart + i * recallItemMs
    fun answerAt(i: Int): Long = askAt(i) + pace.askMs

    fun at(t: Long): MemoryMoment {
        val ms = t.coerceIn(0L, totalMs)
        return when {
            ms < encodeStart -> MemoryMoment(MemoryPhase.Intro, -1, ms, INTRO_MS)
            ms < breakStart -> {
                val i = ((ms - encodeStart) / pace.encodeMs).toInt().coerceAtMost(count - 1)
                MemoryMoment(MemoryPhase.Encode, i, ms - encodeAt(i), pace.encodeMs)
            }
            ms < recallStart -> MemoryMoment(MemoryPhase.Break, -1, ms - breakStart, breakMs)
            ms < finaleStart -> {
                val i = ((ms - recallStart) / recallItemMs).toInt().coerceAtMost(count - 1)
                val local = ms - askAt(i)
                if (local < pace.askMs) MemoryMoment(MemoryPhase.Recall, i, local, pace.askMs)
                else MemoryMoment(MemoryPhase.Recall, i, local - pace.askMs, pace.answerMs, answering = true)
            }
            else -> MemoryMoment(MemoryPhase.Finale, -1, ms - finaleStart, finaleMs)
        }
    }

    /**
     * The number on the question's clock at [localMs] into it: 3, 2, 1, evenly spaced over the question (a stylised
     * count, not real seconds: a 3-2-1 reads at a glance however long the question runs).
     */
    fun clockAt(localMs: Long): Int =
        CLOCK_STEPS - (localMs.coerceIn(0L, pace.askMs - 1) * CLOCK_STEPS / pace.askMs).toInt()

    /** The moments the clock ticks during question [i]: as each number comes up. */
    fun ticks(i: Int): List<Long> = (0 until CLOCK_STEPS).map { askAt(i) + it * pace.askMs / CLOCK_STEPS }

    companion object {
        const val MIN_COUNT = 3
        const val MAX_COUNT = 8
        const val DEFAULT_COUNT = 5

        /** The deck is dealt and the hook is read before the first drawing turns over. */
        const val INTRO_MS = 850L
        const val BREAK_MIN_MS = 2_400L
        /** After the distraction is said, the deck still needs this long to settle before the test. */
        const val BREAK_TAIL_MS = 700L
        const val FINALE_MIN_MS = 3_000L
        const val FINALE_TAIL_MS = 1_000L
        const val HOOK_AT_MS = 140L
        const val DISTRACT_DELAY_MS = 300L
        const val CTA_DELAY_MS = 450L
        /** The video's end runs into its start over this long, so a replay starts without a cut. */
        const val LOOP_MS = 360L
        /** The question's clock counts down from this. */
        const val CLOCK_STEPS = 3

        /** The spoken lines by their index in the format's line list. */
        const val LINE_HOOK = 0
        const val LINE_DISTRACT = 1
        const val LINE_CTA = 2
    }
}
