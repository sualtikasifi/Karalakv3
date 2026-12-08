package com.sualtikasifi.cizimhafiza.presentation.reports.studio.mascot

import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/**
 * What makes Karalak move like an animated character rather than a set of pictures swapped in turn. Everything here is a
 * function of the time alone (no state carried from frame to frame), so a frame comes out the same whether the video is
 * played through, previewed out of order or exported.
 */
object MascotMotion {
    /** One picture of Karalak: the mood and the mouth (with or without a blink). */
    data class Pose(val emotion: MascotEmotion, val mouth: MouthState)

    /** A change from one pose to another, [sinceMs] ago. */
    data class Change(val from: Pose, val sinceMs: Long)

    /** How long one pose takes to give way to the next: a mood melts slower than a mouth, a blink is quick. */
    const val MOOD_FADE_MS = 180L
    const val MOUTH_FADE_MS = 70L
    const val BLINK_FADE_MS = 40L
    /** The little hop Karalak gives when his mood changes. */
    const val MOOD_HOP_MS = 320L
    private const val STEP_MS = 10L

    /**
     * The voice level the mouth follows: it opens at once but closes over a couple of frames, so it does not snap shut
     * between every syllable and flicker (a mouth that holds a little reads as speech; one that chatters reads as a glitch).
     */
    fun mouthLevel(t: Long, level: (Long) -> Float): Float =
        max(level(t), max(0.72f * level(t - 33L), 0.45f * level(t - 66L)))

    /** How long the change into the pose at [t] takes, by what changed. */
    fun fadeMs(from: Pose, to: Pose): Long = when {
        from.emotion != to.emotion -> MOOD_FADE_MS
        from.mouth.isBlink() != to.mouth.isBlink() -> BLINK_FADE_MS
        else -> MOUTH_FADE_MS
    }

    /** The last change into the pose at [t], if it happened less than [withinMs] ago (searched in 10 ms steps). */
    fun lastChange(t: Long, withinMs: Long, pose: (Long) -> Pose): Change? {
        val now = pose(t)
        var dt = STEP_MS
        while (dt <= withinMs && t - dt >= 0) {
            val p = pose(t - dt)
            if (p != now) return Change(p, dt - STEP_MS / 2)
            dt += STEP_MS
        }
        return null
    }

    /** The last change of mood (only the mood) before [t], if less than [withinMs] ago. */
    fun lastMoodChange(t: Long, withinMs: Long, emotion: (Long) -> MascotEmotion): Long? {
        val now = emotion(t)
        var dt = STEP_MS
        while (dt <= withinMs && t - dt >= 0) {
            if (emotion(t - dt) != now) return dt - STEP_MS / 2
            dt += STEP_MS
        }
        return null
    }

    /**
     * How opaque the outgoing and incoming pictures are, [p] (0..1) of the way through a change. The incoming one comes in
     * over the first part while the outgoing one stays whole underneath, then the outgoing one goes: the figure never
     * turns see-through halfway, and parts only the old pose had (a raised arm) melt away instead of vanishing.
     */
    fun crossfade(p: Float): Pair<Float, Float> {
        val x = p.coerceIn(0f, 1f)
        val incoming = smooth((x / 0.6f).coerceIn(0f, 1f))
        val outgoing = 1f - smooth(((x - 0.4f) / 0.6f).coerceIn(0f, 1f))
        return outgoing to incoming
    }

    private fun smooth(x: Float) = x * x * (3f - 2f * x)
    private fun MouthState.isBlink() = this == MouthState.Blink || this == MouthState.BlinkHalf || this == MouthState.BlinkOpen

    /**
     * When Karalak blinks: every 2.2 to 4.4 seconds at an uneven pace (now and then twice in a row), the same for the same
     * video. A blink at a fixed beat is the giveaway of a puppet.
     */
    class Blinks(totalMs: Long, seed: Int = 7) {
        private val starts: LongArray

        init {
            val r = Random(seed)
            val out = ArrayList<Long>()
            var at = 900L + r.nextLong(0L, 700L)
            while (at < totalMs + 5_000L) {
                out += at
                if (r.nextFloat() < 0.18f) out += at + BLINK_MS + 120L
                at += 2_200L + r.nextLong(0L, 2_200L)
            }
            starts = out.toLongArray()
        }

        fun isBlinking(t: Long): Boolean {
            // the last start at or before t
            var lo = 0
            var hi = starts.size - 1
            var found = -1
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                if (starts[mid] <= t) { found = mid; lo = mid + 1 } else hi = mid - 1
            }
            return found >= 0 && t - starts[found] < BLINK_MS
        }

        companion object {
            const val BLINK_MS = 150L
        }
    }

    /**
     * How Karalak's body moves at [t] with the voice level [level] (0..1, already smoothed): a slow sway of the head
     * (degrees), and a squash and stretch with the syllables (x and y scales about his feet).
     */
    data class Body(val tiltDeg: Float, val scaleX: Float, val scaleY: Float)

    fun body(t: Long, level: Float, speaking: Boolean): Body {
        val idle = 1.1f * sin(t / 950.0).toFloat()
        val talk = if (speaking) 1.6f * sin(t / 310.0).toFloat() * (0.4f + level) else 0f
        val s = if (speaking) level else 0f
        return Body(idle + talk, 1f - 0.018f * s, 1f + 0.032f * s)
    }

    /** The hop when the mood changes, [sinceMs] after it: how high (in px at full size) and how much bigger for a moment. */
    fun moodHop(sinceMs: Long?): Pair<Float, Float> {
        if (sinceMs == null || sinceMs >= MOOD_HOP_MS) return 0f to 1f
        val p = sinceMs.toFloat() / MOOD_HOP_MS
        val arc = sin(Math.PI * p).toFloat()
        return arc * 16f to 1f + 0.035f * arc
    }
}
