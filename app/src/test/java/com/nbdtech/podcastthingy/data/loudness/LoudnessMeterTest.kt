package com.nbdtech.podcastthingy.data.loudness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class LoudnessMeterTest {

    private val tolerance = 0.1

    /** [seconds] of a 1 kHz sine with the given peak [amplitude], the same on every channel, interleaved. */
    private fun sine(sampleRate: Int, channels: Int, seconds: Double, amplitude: Double): FloatArray {
        val frames = (sampleRate * seconds).toInt()
        val samples = FloatArray(frames * channels)
        for (frame in 0 until frames) {
            val value = (amplitude * sin(2 * PI * 1000 * frame / sampleRate)).toFloat()
            for (channel in 0 until channels) samples[frame * channels + channel] = value
        }
        return samples
    }

    private fun measure(sampleRate: Int, channels: Int, vararg parts: FloatArray): Double? {
        val meter = LoudnessMeter(sampleRate, channels)
        for (part in parts) meter.add(part, part.size)
        return meter.integratedLoudness()
    }

    @Test
    fun stereoSineAtMinus20DbfsMeasuresMinus20Lufs() {
        // The BS.1770 calibration: a 1 kHz sine on both channels reads its peak level in LUFS.
        val loudness = measure(48_000, 2, sine(48_000, 2, 5.0, 0.1))
        assertEquals(-20.0, loudness ?: Double.NaN, tolerance)
    }

    @Test
    fun otherSampleRatesMeasureTheSame() {
        val loudness = measure(44_100, 2, sine(44_100, 2, 5.0, 0.1))
        assertEquals(-20.0, loudness ?: Double.NaN, tolerance)
    }

    @Test
    fun monoIsMeasuredAsPlayedOnBothSpeakers() {
        val loudness = measure(44_100, 1, sine(44_100, 1, 5.0, 0.1))
        assertEquals(-20.0, loudness ?: Double.NaN, tolerance)
    }

    @Test
    fun louderSignalMeasuresLouder() {
        val loudness = measure(48_000, 2, sine(48_000, 2, 5.0, 0.5))
        assertEquals(-6.02, loudness ?: Double.NaN, tolerance)
    }

    @Test
    fun silenceDoesNotLowerTheLoudness() {
        // Only the few blocks around the change, partly silent, count a little.
        val loudness = measure(48_000, 2, sine(48_000, 2, 5.0, 0.1), FloatArray(48_000 * 2 * 20))
        assertEquals(-20.0, loudness ?: Double.NaN, 0.3)
    }

    @Test
    fun muchQuieterPartsDoNotLowerTheLoudness() {
        // 30 dB quieter: below the relative gate, so only the blocks around the change count a little.
        val loudness = measure(48_000, 2, sine(48_000, 2, 10.0, 0.1), sine(48_000, 2, 10.0, 0.00316))
        assertEquals(-20.0, loudness ?: Double.NaN, 0.3)
    }

    @Test
    fun onlySilenceHasNoLoudness() {
        assertNull(measure(48_000, 2, FloatArray(48_000 * 2 * 5)))
    }

    @Test
    fun tooShortToMeasureHasNoLoudness() {
        // Less than one 400 ms block.
        assertNull(measure(48_000, 2, sine(48_000, 2, 0.3, 0.1)))
    }

    @Test
    fun countsTheSecondsMeasured() {
        val meter = LoudnessMeter(44_100, 2)
        val samples = sine(44_100, 2, 2.5, 0.1)
        meter.add(samples, samples.size)
        assertEquals(2.5, meter.seconds, 0.001)
    }

    @Test
    fun samplesAddedInPiecesMeasureTheSameAsAllAtOnce() {
        val samples = sine(48_000, 2, 5.0, 0.1)
        val meter = LoudnessMeter(48_000, 2)
        val buffer = FloatArray(1234)
        var offset = 0
        while (offset < samples.size) {
            // Whole frames, but pieces that don't line up with blocks; only the first count samples are used.
            val count = minOf(1234 - 2 * (offset % 7), samples.size - offset)
            samples.copyInto(buffer, 0, offset, offset + count)
            meter.add(buffer, count)
            offset += count
        }
        assertEquals(measure(48_000, 2, samples) ?: Double.NaN, meter.integratedLoudness() ?: Double.NaN, 0.001)
    }
}
