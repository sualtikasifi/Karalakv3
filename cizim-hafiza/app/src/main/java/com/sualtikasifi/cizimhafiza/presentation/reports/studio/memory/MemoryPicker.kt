package com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory

import com.sualtikasifi.cizimhafiza.domain.model.DrawingStroke
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** Where the test's drawings come from: the players' pool, Sude's own set ("Çizimlerim"), or both. */
enum class MemorySource(val title: String) {
    Pool("Havuz"),
    Own("Çizimlerim"),
    Mixed("Karışık");

    companion object {
        fun of(name: String?): MemorySource = entries.find { it.name == name } ?: Mixed
    }
}

/**
 * One drawing of the test, kept by its word's id so its word can be shown in whatever language the video is made in.
 * [key] tells the drawings apart ("pool:<round>#<i>", "own:<wordId>"); [drawerForgot] is true for a pool round whose own
 * drawer typed the wrong word for it in the game.
 */
data class MemoryItem(
    val key: String,
    val wordId: Long,
    val strokes: List<DrawingStroke>,
    val drawerForgot: Boolean = false,
    val fromPool: Boolean = false
)

/** A drawing that could go into the test, with what the picker weighs: its word in the video's language, category and difficulty. */
data class MemoryCandidate(val item: MemoryItem, val word: String, val category: String, val difficulty: Int)

/**
 * Chooses the test's drawings and the order they are asked in. Everything is decided by the seed, so the same episode
 * always deals the same cards and "Karıştır" (a new seed) deals new ones.
 */
object MemoryPicker {
    /** Words longer than this do not fit the letter boxes at a size worth reading. */
    const val MAX_LETTERS = 14

    /**
     * Whether a drawing reads as a drawing at a glance: enough points, not a single line or a dot, not a scribble so
     * dense it is a blot, and not so heavy that replaying it costs too much.
     */
    fun drawable(strokes: List<DrawingStroke>): Boolean {
        val points = strokes.sumOf { it.size }
        if (points < 6 || points > 6_000 || strokes.size > 90) return false
        val all = strokes.flatten()
        val w = all.maxOf { it.x } - all.minOf { it.x }
        val h = all.maxOf { it.y } - all.minOf { it.y }
        val big = max(w, h)
        if (big <= 0f || min(w, h) / big < 0.08f) return false
        var ink = 0f
        strokes.forEach { s -> for (k in 1 until s.size) ink += hypot(s[k].x - s[k - 1].x, s[k].y - s[k - 1].y) }
        // a lone stroke across the box is not a picture; forty times across is a blot
        return ink >= big * 1.3f && ink <= big * 40f
    }

    /** Whether a word fits the letter boxes: 2 to [MAX_LETTERS] letters, at most three words. */
    fun fits(word: String): Boolean {
        val letters = word.count { !it.isWhitespace() }
        return letters in 2..MAX_LETTERS && word.trim().split(Regex("\\s+")).size <= 3
    }

    /**
     * [count] drawings for the test, in the order they are shown, from [candidates] (already in the video's language).
     * Each word once; the categories as varied as the candidates allow; words in [avoid] (used in recent episodes) only
     * when there are not enough others. [source] says where they come from; a mixed test takes the pool first. With the
     * pool in, one drawing its own drawer forgot (two in a long test) goes in when there is one: it is the hardest card,
     * and it is shown early so it is asked last (see [recallOrder]).
     */
    fun pick(candidates: List<MemoryCandidate>, count: Int, seed: Long, source: MemorySource, avoid: Set<Long> = emptySet()): List<MemoryCandidate> {
        val r = Random(seed)
        val usable = candidates
            .filter { c -> fits(c.word) && drawable(c.item.strokes) }
            .filter { c -> when (source) { MemorySource.Pool -> c.item.fromPool; MemorySource.Own -> !c.item.fromPool; MemorySource.Mixed -> true } }
            .shuffled(r)
            // one drawing per word: the first after the shuffle
            .distinctBy { it.item.wordId }
        val fresh = usable.filter { it.item.wordId !in avoid }
        val pool = if (fresh.size >= count) fresh else fresh + usable.filter { it.item.wordId in avoid }
        val chosen = ArrayList<MemoryCandidate>(count)
        val categories = HashSet<String>()
        fun take(c: MemoryCandidate) { chosen += c; categories += c.category }

        val forgotWanted = if (source == MemorySource.Own) 0 else if (count >= 6) 2 else 1
        pool.filter { it.item.drawerForgot }.forEach { c ->
            if (chosen.size < forgotWanted && c.category !in categories) take(c)
        }
        // the pool first in a mixed test (the players' own drawings are the format's point), Sude's to fill in
        val order = if (source == MemorySource.Mixed) pool.sortedBy { if (it.item.fromPool) 0 else 1 } else pool
        for (pass in 0..1) {
            for (c in order) {
                if (chosen.size >= count) break
                if (c in chosen) continue
                // first pass: a category not used yet; second pass: anything
                if (pass == 0 && c.category in categories) continue
                take(c)
            }
        }
        return arrange(chosen, r)
    }

    /**
     * The order the chosen drawings are shown in: shuffled, with the hardest one (see [hardest]) moved near the front so
     * the longest wait comes before its question, which is asked last.
     */
    private fun arrange(chosen: List<MemoryCandidate>, r: Random): List<MemoryCandidate> {
        val shown = chosen.shuffled(r).toMutableList()
        val hard = hardest(shown) ?: return shown
        if (shown.size >= 2 && hard >= 2) {
            val c = shown.removeAt(hard)
            shown.add(r.nextInt(0, 2), c)
        }
        return shown
    }

    /**
     * The index of the test's hardest drawing, or null when none stands out: the first one its drawer forgot, otherwise
     * the only one with the hardest word (a tie is no "hardest").
     */
    fun hardest(items: List<MemoryCandidate>): Int? {
        items.indexOfFirst { it.item.drawerForgot }.takeIf { it >= 0 }?.let { return it }
        val top = items.maxOfOrNull { it.difficulty } ?: return null
        val at = items.withIndex().filter { it.value.difficulty == top }
        return at.singleOrNull()?.index
    }

    /**
     * The order the drawings are asked in, as indices into the shown order: no drawing asked in the place it was shown
     * (a test of memory, not of order), and [last] (the hardest, when there is one) asked last.
     */
    fun recallOrder(count: Int, last: Int?, seed: Long): List<Int> {
        if (count <= 1) return List(count) { it }
        val r = Random(seed xor 0x5DEECE66DL)
        // the hardest can only go last when it was not shown last
        val end = last?.takeIf { it in 0 until count - 1 }
        val rest = (0 until count).filter { it != end }
        repeat(500) {
            val p = rest.shuffled(r) + listOfNotNull(end)
            if (p.withIndex().none { it.index == it.value }) return p
        }
        // a rotation is always deranged
        return List(count) { (it + 1) % count }
    }
}
