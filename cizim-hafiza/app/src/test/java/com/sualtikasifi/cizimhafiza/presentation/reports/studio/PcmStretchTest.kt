package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.Pcm
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.PcmOps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class PcmStretchTest {
    private val rate = 44_100
    private fun tone(hz: Double, seconds: Double) = Pcm(rate, ShortArray((rate * seconds).toInt()) { (sin(2 * PI * hz * it / rate) * 12000).toInt().toShort() })

    /** Rising zero crossings per second: the pitch. */
    private fun hz(p: Pcm): Double {
        var n = 0
        for (i in 1 until p.samples.size) if (p.samples[i - 1] < 0 && p.samples[i] >= 0) n++
        return n / (p.samples.size.toDouble() / p.sampleRate)
    }

    @Test
    fun fasterIsShorterAndKeepsThePitch() {
        val src = tone(220.0, 3.0)
        val out = PcmOps.stretch(src, 1.5f)
        assertEquals(src.samples.size / 1.5, out.samples.size.toDouble(), 2.0)
        assertEquals(220.0, hz(out), 6.0)
    }

    @Test
    fun slowerIsLongerAndKeepsThePitch() {
        val src = tone(330.0, 2.0)
        val out = PcmOps.stretch(src, 0.8f)
        assertEquals(src.samples.size / 0.8, out.samples.size.toDouble(), 2.0)
        assertEquals(330.0, hz(out), 8.0)
    }

    @Test
    fun theSoundStaysLoudAndNothingGoesSilentInTheMiddle() {
        val out = PcmOps.stretch(tone(220.0, 3.0), 1.4f)
        val mid = out.samples.copyOfRange(out.samples.size / 2, out.samples.size / 2 + 4000)
        assertTrue(mid.maxOf { it.toInt() } > 9000)
    }

    @Test
    fun theSpedUpVoiceWrittenForListeningReadsBackTheSame() {
        val out = PcmOps.stretch(tone(220.0, 1.0), 1.25f)
        val back = com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.WavReader.parse(
            com.sualtikasifi.cizimhafiza.presentation.reports.studio.audio.WavWriter.bytes(out)
        )
        assertEquals(out.sampleRate, back.sampleRate)
        assertTrue(out.samples.contentEquals(back.samples))
    }

    @Test
    fun speedOneLeavesItAlone() {
        val src = tone(220.0, 1.0)
        assertTrue(PcmOps.stretch(src, 1.0f) === src)
    }
}
