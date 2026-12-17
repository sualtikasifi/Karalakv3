package com.sualtikasifi.cizimhafiza.presentation.reports.studio.memory

import com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.Pcm
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * The test's sound effects, made from numbers rather than shipped as files (the APK stays the size it is): a whoosh
 * as a card flies, a pop as a word lands, the clock's ticks, a bell for each answer, a thud for the big stamps, a
 * card riffle for the deal and the shuffle, a riser into the test, sparkles and a chord for the score. Each is the
 * same every time for the same arguments, like the frames.
 */
object MemorySfx {
    const val RATE = 44_100

    /** Air rushing past: noise through a band that sweeps up and back down, swelling and fading. */
    fun whoosh(ms: Int = 260, seed: Int = 1): Pcm {
        val n = samples(ms)
        val noise = Noise(seed)
        val out = FloatArray(n)
        var low = 0f
        var high = 0f
        for (i in 0 until n) {
            val p = i.toFloat() / n
            val env = sin(PI * p).pow(1.6).toFloat()
            // the band's centre rises to its top two thirds of the way through, then falls back
            val fc = 350f + 3_600f * sin(PI * min1(p * 0.75f)).toFloat()
            low += onePole(fc * 1.6f) * (noise.next() - low)
            high += onePole(fc * 0.5f) * (low - high)
            out[i] = (low - high) * env * 2.6f
        }
        return pcm(out, 0.8f)
    }

    /** A bubble-like pop: a tone falling fast in pitch, gone in a tenth of a second. */
    fun pop(ms: Int = 110, from: Float = 920f, to: Float = 240f): Pcm {
        val n = samples(ms)
        val out = FloatArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            val f = to + (from - to) * exp(-t / 0.022)
            phase += 2 * PI * f / RATE
            out[i] = (sin(phase) * attack(i, 2) * exp(-t / 0.035)).toFloat()
        }
        return pcm(out, 0.85f)
    }

    /** The clock's tick; [last] is the higher one before the answer. */
    fun tick(last: Boolean = false): Pcm {
        val n = samples(45)
        val noise = Noise(if (last) 7 else 3)
        val f = if (last) 2_350.0 else 1_650.0
        val out = FloatArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            val body = sin(2 * PI * f * t) * exp(-t / 0.007)
            val click = if (i < samples(3)) noise.next() * 0.6 * (1 - i.toDouble() / samples(3)) else 0.0
            out[i] = (body + click).toFloat()
        }
        return pcm(out, 0.75f)
    }

    /** A deep thud under a big word: a low tone sliding down, with the hit of a soft noise burst on top. */
    fun stamp(): Pcm {
        val n = samples(320)
        val noise = Noise(11)
        val out = FloatArray(n)
        var phase = 0.0
        var low = 0f
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            val f = 46.0 + 120.0 * exp(-t / 0.045)
            phase += 2 * PI * f / RATE
            val body = sin(phase) * exp(-t / 0.11) * attack(i, 1)
            low += onePole(1_400f) * (noise.next() - low)
            val hit = low * exp(-t / 0.018) * 1.4
            out[i] = (body + hit).toFloat()
        }
        return pcm(out, 0.95f)
    }

    /** A small bell for an answer, at [freq]: a few inharmonic partials, each dying away at its own pace. */
    fun ding(freq: Float, ms: Int = 700): Pcm {
        val n = samples(ms)
        val partials = doubleArrayOf(1.0, 2.0, 2.76, 5.4)
        val amps = doubleArrayOf(1.0, 0.42, 0.28, 0.1)
        val decays = doubleArrayOf(0.34, 0.18, 0.11, 0.05)
        val out = FloatArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            var v = 0.0
            for (k in partials.indices) v += amps[k] * sin(2 * PI * freq * partials[k] * t) * exp(-t / decays[k])
            out[i] = (v * attack(i, 3)).toFloat()
        }
        return pcm(out, 0.7f)
    }

    /** The rising sweep into the test: noise opening up and a tone climbing under it, louder and louder, cut clean at the top. */
    fun riser(ms: Int = 900): Pcm {
        val n = samples(ms)
        val noise = Noise(5)
        val out = FloatArray(n)
        var low = 0f
        var phase = 0.0
        for (i in 0 until n) {
            val p = i.toDouble() / n
            val fc = (300.0 + 6_000.0 * p * p).toFloat()
            low += onePole(fc) * (noise.next() - low)
            phase += 2 * PI * (180.0 + 900.0 * p * p) / RATE
            val env = p.pow(2.2) * (1 - fade(n - i, samples(25)))
            out[i] = ((low * 0.8 + sin(phase) * 0.35) * env).toFloat()
        }
        return pcm(out, 0.7f)
    }

    /** Cards riffled: a quick run of small clicks, uneven like real paper. */
    fun riffle(ms: Int = 420, seed: Int = 9): Pcm {
        val n = samples(ms)
        val noise = Noise(seed)
        val out = FloatArray(n)
        var at = 0
        while (at < n) {
            val len = samples(4)
            val amp = 0.45f + 0.55f * noise.unit()
            var hp = 0f
            for (k in 0 until len) {
                val j = at + k
                if (j >= n) break
                val x = noise.next()
                hp += onePole(2_500f) * (x - hp)
                out[j] += (x - hp) * amp * (1f - k.toFloat() / len)
            }
            at += samples(11) + (noise.unit() * samples(9)).toInt()
        }
        // the run swells in and thins out
        for (i in 0 until n) out[i] *= sin(PI * i / n).toFloat().coerceAtLeast(0f).pow(0.6f)
        return pcm(out, 0.7f)
    }

    /** A few high glints, scattered over [ms]. */
    fun sparkle(ms: Int = 520, seed: Int = 13): Pcm {
        val n = samples(ms)
        val noise = Noise(seed)
        val out = FloatArray(n)
        repeat(5) {
            val start = (noise.unit() * n * 0.6f).toInt()
            val f = 2_600.0 + noise.unit() * 2_400.0
            val len = samples(180)
            for (k in 0 until len) {
                val j = start + k
                if (j >= n) break
                val t = k.toDouble() / RATE
                out[j] += (sin(2 * PI * f * t) * exp(-t / 0.04) * attack(k, 1) * 0.5).toFloat()
            }
        }
        return pcm(out, 0.55f)
    }

    /** The score's chord: the bell's notes one after another, [stepMs] apart, ringing together. */
    fun arpeggio(freqs: FloatArray = floatArrayOf(523.25f, 659.25f, 783.99f, 1046.5f), stepMs: Int = 75): Pcm {
        val bell = freqs.map { ding(it, 900).samples }
        val step = samples(stepMs)
        val n = step * (freqs.size - 1) + bell.maxOf { it.size }
        val out = FloatArray(n)
        bell.forEachIndexed { k, s -> for (i in s.indices) out[k * step + i] += s[i] / 32_768f }
        return pcm(out, 0.75f)
    }

    /** Pencil on paper, soft: a band of noise rising and falling as strokes would. */
    fun scribble(ms: Int, seed: Int = 17): Pcm {
        val n = samples(ms)
        val noise = Noise(seed)
        val out = FloatArray(n)
        var low = 0f
        var high = 0f
        // a new "stroke" pressure every ~90 ms, eased into
        val seg = samples(90)
        var from = noise.unit()
        var to = noise.unit()
        for (i in 0 until n) {
            if (i % seg == 0) { from = to; to = 0.25f + 0.75f * noise.unit() }
            val q = (i % seg).toFloat() / seg
            val pressure = from + (to - from) * q * q * (3 - 2 * q)
            low += onePole(5_200f) * (noise.next() - low)
            high += onePole(1_500f) * (low - high)
            out[i] = (low - high) * pressure * fadeInOut(i, n, samples(30))
        }
        return pcm(out, 0.45f)
    }

    /**
     * The bell's note for the [i]th answer: up a pentatonic scale, so the answers climb and never clash with one another.
     */
    fun answerNote(i: Int): Float {
        val scale = floatArrayOf(523.25f, 587.33f, 659.25f, 783.99f, 880f, 1046.5f, 1174.66f, 1318.51f)
        return scale[i.coerceIn(0, scale.lastIndex)]
    }

    // ---- helpers

    private fun samples(ms: Int) = (RATE.toLong() * ms / 1000).toInt().coerceAtLeast(1)
    private fun onePole(fc: Float): Float = (1.0 - exp(-2.0 * PI * fc / RATE)).toFloat()
    private fun attack(i: Int, ms: Int): Double = (i.toDouble() / samples(ms)).coerceAtMost(1.0)
    private fun fade(left: Int, len: Int): Double = (1.0 - left.toDouble() / len).coerceIn(0.0, 1.0)
    private fun fadeInOut(i: Int, n: Int, len: Int): Float = (minOf(i, n - 1 - i).toFloat() / len).coerceIn(0f, 1f)
    private fun min1(x: Float) = x.coerceAtMost(1f)

    /** Scales to [peak] of full scale and rounds off the very top softly, so no effect clips on its own. */
    private fun pcm(x: FloatArray, peak: Float): Pcm {
        var max = 1e-6f
        for (v in x) if (kotlin.math.abs(v) > max) max = kotlin.math.abs(v)
        val g = peak / max
        val out = ShortArray(x.size) { i -> (tanh((x[i] * g).toDouble() * 1.2) / tanh(1.2) * 32_767.0).toInt().coerceIn(-32_767, 32_767).toShort() }
        return Pcm(RATE, out)
    }

    /** A small fast noise source (xorshift), the same run of values for the same seed. */
    private class Noise(seed: Int) {
        private var s = (seed * 0x9E3779B1.toInt()) or 1
        fun unit(): Float {
            s = s xor (s shl 13); s = s xor (s ushr 17); s = s xor (s shl 5)
            return (s ushr 8) / 16_777_216f
        }
        fun next(): Float = unit() * 2f - 1f
    }
}
