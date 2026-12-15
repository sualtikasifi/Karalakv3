package com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Mono 16-bit PCM at [sampleRate]. */
class Pcm(val sampleRate: Int, val samples: ShortArray) {
    val durationMs: Long get() = samples.size * 1000L / sampleRate
}

/**
 * Reads the WAV files the phone's text-to-speech engine writes. Engines differ in what they put
 * around the sound (LIST chunks, odd header sizes), so the chunks are walked rather than assuming
 * the classic 44-byte header. Stereo is folded down to mono; anything but 16-bit PCM is refused.
 */
object WavReader {
    fun parse(bytes: ByteArray): Pcm {
        require(bytes.size >= 12 && String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" && String(bytes, 8, 4, Charsets.US_ASCII) == "WAVE") { "WAV değil" }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 12
        var channels = 1
        var rate = 0
        var bits = 16
        var format = 1
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val size = buf.getInt(pos + 4).let { if (it < 0 || pos + 8 + it > bytes.size) bytes.size - pos - 8 else it }
            val body = pos + 8
            when (id) {
                "fmt " -> {
                    format = buf.getShort(body).toInt() and 0xFFFF
                    channels = buf.getShort(body + 2).toInt().coerceAtLeast(1)
                    rate = buf.getInt(body + 4)
                    bits = buf.getShort(body + 14).toInt()
                }
                "data" -> {
                    require(rate > 0) { "WAV biçim bilgisi yok" }
                    require((format == 1 || format == 0xFFFE) && bits == 16) { "Yalnızca 16-bit PCM okunur" }
                    val frames = size / (2 * channels)
                    val out = ShortArray(frames)
                    for (f in 0 until frames) {
                        var sum = 0
                        for (c in 0 until channels) sum += buf.getShort(body + (f * channels + c) * 2)
                        out[f] = (sum / channels).toShort()
                    }
                    return Pcm(rate, out)
                }
            }
            pos = body + size + (size and 1)
        }
        error("WAV içinde ses yok")
    }
}

/** Writes mono 16-bit PCM as a WAV file, for playing a processed voice on the phone's own player. */
object WavWriter {
    fun bytes(pcm: Pcm): ByteArray {
        val data = pcm.samples.size * 2
        val buf = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.US_ASCII)).putInt(36 + data).put("WAVE".toByteArray(Charsets.US_ASCII))
        buf.put("fmt ".toByteArray(Charsets.US_ASCII)).putInt(16).putShort(1).putShort(1).putInt(pcm.sampleRate).putInt(pcm.sampleRate * 2).putShort(2).putShort(16)
        buf.put("data".toByteArray(Charsets.US_ASCII)).putInt(data)
        pcm.samples.forEach { buf.putShort(it) }
        return buf.array()
    }
}

object PcmOps {
    /** Linear-interpolation resampling: plenty for a voice track that ends up as AAC anyway. */
    fun resample(pcm: Pcm, toRate: Int): Pcm {
        if (pcm.sampleRate == toRate || pcm.samples.isEmpty()) return Pcm(toRate, pcm.samples.copyOf())
        val ratio = pcm.sampleRate.toDouble() / toRate
        val outSize = max(1, (pcm.samples.size / ratio).toInt())
        val out = ShortArray(outSize)
        val src = pcm.samples
        for (i in 0 until outSize) {
            val x = i * ratio
            val i0 = x.toInt().coerceAtMost(src.size - 1)
            val i1 = min(i0 + 1, src.size - 1)
            val t = x - i0
            out[i] = (src[i0] * (1 - t) + src[i1] * t).toInt().toShort()
        }
        return Pcm(toRate, out)
    }

    /**
     * [pcm] played [speed] times as fast (above 1: faster, shorter) with its pitch kept: overlap-add of short windows
     * (WSOLA), each taken from where it best continues the one before, so a voice speeds up without turning into a
     * chipmunk. Close to 1 (or too short to cut into windows) it is returned as it is.
     */
    fun stretch(pcm: Pcm, speed: Float): Pcm {
        val x = pcm.samples
        val frame = (pcm.sampleRate * 0.032).toInt() / 2 * 2
        if (kotlin.math.abs(speed - 1f) < 0.02f || x.size < frame * 3) return pcm
        val half = frame / 2
        val tol = (pcm.sampleRate * 0.012).toInt()
        val outLen = (x.size / speed).toInt()
        val acc = FloatArray(outLen + frame)
        val norm = FloatArray(outLen + frame)
        val win = FloatArray(frame) { (0.5 - 0.5 * kotlin.math.cos(2.0 * Math.PI * (it + 0.5) / frame)).toFloat() }
        var prev = 0
        var k = 0
        while (true) {
            val outAt = k * half
            if (outAt >= outLen) break
            val target = (outAt * speed).toInt()
            var best = target.coerceIn(0, x.size - frame)
            if (k > 0) {
                // where the last window's own continuation is, and which nearby start fits it best
                val ref = prev + half
                if (ref + frame <= x.size) {
                    var bestScore = Double.NEGATIVE_INFINITY
                    var c = (target - tol).coerceAtLeast(0)
                    val end = (target + tol).coerceAtMost(x.size - frame)
                    while (c <= end) {
                        var score = 0.0
                        var i = 0
                        while (i < frame) { score += x[c + i].toDouble() * x[ref + i]; i += 4 }
                        if (score > bestScore) { bestScore = score; best = c }
                        c += 2
                    }
                }
            }
            for (i in 0 until frame) {
                acc[outAt + i] += x[best + i] * win[i]
                norm[outAt + i] += win[i]
            }
            prev = best
            k++
            if (target + frame > x.size) break
        }
        val out = ShortArray(outLen) { i ->
            val n = norm[i]
            (if (n > 1e-3f) acc[i] / n else 0f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return Pcm(pcm.sampleRate, out)
    }

    /**
     * [pcm] with its last [fadeMs] faded to silence: a voice that stops on a sound (rather than after it) would end
     * in a click and sound cut off.
     */
    fun softEnd(pcm: Pcm, fadeMs: Int = VOICE_FADE_MS): Pcm {
        val n = (pcm.sampleRate * fadeMs / 1000).coerceAtMost(pcm.samples.size)
        if (n <= 0) return pcm
        val out = pcm.samples.copyOf()
        val from = out.size - n
        for (i in 0 until n) out[from + i] = (out[from + i] * (1f - (i + 1).toFloat() / n)).toInt().toShort()
        return Pcm(pcm.sampleRate, out)
    }

    /** How long a voice's very end takes to fade out (see [softEnd]). */
    const val VOICE_FADE_MS = 30

    /** [pcm] with each sample scaled by [gainAt] its time in ms from the start: music ducked under a voice, faded out. */
    fun shaped(pcm: Pcm, gainAt: (Long) -> Float): Pcm {
        val out = ShortArray(pcm.samples.size)
        for (i in out.indices) {
            val g = gainAt(i * 1000L / pcm.sampleRate)
            out[i] = (pcm.samples[i] * g).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return Pcm(pcm.sampleRate, out)
    }

    /**
     * Lays clips onto one silent track of [totalMs]: each clip at its own start time, mixed (and clipped) where two
     * overlap, scaled by its own gain.
     */
    fun mix(totalMs: Long, rate: Int, clips: List<Placed>): Pcm {
        val out = IntArray(((totalMs * rate) / 1000).toInt().coerceAtLeast(1))
        clips.forEach { c ->
            val pcm = if (c.pcm.sampleRate == rate) c.pcm else resample(c.pcm, rate)
            val start = ((c.startMs * rate) / 1000).toInt()
            for (i in pcm.samples.indices) {
                val j = start + i
                if (j < 0) continue
                if (j >= out.size) break
                out[j] += (pcm.samples[i] * c.gain).toInt()
            }
        }
        return Pcm(rate, ShortArray(out.size) { out[it].coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort() })
    }

    /**
     * How loud the voice is at each video frame, 0..1 relative to the clip's own loud parts. Drives the mouth: a
     * quiet consonant and the gap between words close it, a vowel opens it.
     */
    fun envelope(pcm: Pcm, fps: Int): FloatArray {
        val window = max(1, pcm.sampleRate / fps)
        val frames = (pcm.samples.size + window - 1) / window
        val rms = FloatArray(frames)
        for (f in 0 until frames) {
            var sum = 0.0
            val from = f * window
            val to = min(pcm.samples.size, from + window)
            for (i in from until to) {
                val v = pcm.samples[i] / 32768.0
                sum += v * v
            }
            rms[f] = sqrt(sum / max(1, to - from)).toFloat()
        }
        // normalise against a loud-but-not-peak level so one shout does not leave every other word "quiet"
        val sorted = rms.sorted()
        val ref = sorted.getOrElse((sorted.size * 0.9).toInt().coerceAtMost(sorted.size - 1)) { 0f }.coerceAtLeast(1e-4f)
        return FloatArray(frames) { (rms[it] / ref).coerceIn(0f, 1f) }
    }

    /** True when the clip holds anything above a whisper (an engine that failed quietly writes silence). */
    fun audible(pcm: Pcm): Boolean = pcm.samples.any { abs(it.toInt()) > 600 }
}

/** A clip placed on the master track. */
class Placed(val pcm: Pcm, val startMs: Long, val gain: Float = 1f)
