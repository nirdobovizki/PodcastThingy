package com.nbdtech.podcastthingy.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class NormalizationTest {

    private val tolerance = 0.001f

    @Test
    fun loudEpisodeIsTurnedDown() {
        // -10 LUFS is 6 dB above the -16 LUFS target.
        assertEquals(0.501f, Normalization.gain(-10.0, enabled = true), tolerance)
    }

    @Test
    fun quietEpisodeIsTurnedUp() {
        assertEquals(1.995f, Normalization.gain(-22.0, enabled = true), tolerance)
    }

    @Test
    fun episodeAtTheTargetIsUnchanged() {
        assertEquals(1f, Normalization.gain(-16.0, enabled = true), tolerance)
    }

    @Test
    fun boostIsLimitedTo12Db() {
        assertEquals(3.981f, Normalization.gain(-40.0, enabled = true), tolerance)
    }

    @Test
    fun unmeasuredEpisodePlaysAsIs() {
        assertEquals(1f, Normalization.gain(null, enabled = true), tolerance)
    }

    @Test
    fun normalizeVolumeOffPlaysAsIs() {
        assertEquals(1f, Normalization.gain(-10.0, enabled = false), tolerance)
    }

    private fun sine(frames: Int, channels: Int, amplitude: Float): FloatArray {
        val samples = FloatArray(frames * channels)
        for (frame in 0 until frames) {
            val value = amplitude * sin(2 * PI * 1000 * frame / 48_000).toFloat()
            for (channel in 0 until channels) samples[frame * channels + channel] = value
        }
        return samples
    }

    @Test
    fun boostedPeaksNeverGoAboveTheLimit() {
        val limiter = Limiter(48_000, 2)
        val samples = sine(48_000, 2, 0.9f)
        limiter.process(samples, samples.size, gain = 4f)
        assertTrue(samples.all { abs(it) <= Limiter.CEILING })
    }

    @Test
    fun quietSoundsOnlyGetTheGain() {
        val limiter = Limiter(48_000, 2)
        val samples = sine(4800, 2, 0.1f)
        val expected = samples.map { it * 2f }
        limiter.process(samples, samples.size, gain = 2f)
        expected.forEachIndexed { index, value -> assertEquals(value, samples[index], 0.00001f) }
    }

    @Test
    fun levelRecoversAfterAPeak() {
        val limiter = Limiter(48_000, 2)
        val peak = sine(4800, 2, 0.9f)
        limiter.process(peak, peak.size, gain = 4f)
        // A second of quiet sound later, it's back to the plain gain.
        val quiet = sine(48_000, 2, 0.1f)
        limiter.process(quiet, quiet.size, gain = 2f)
        val lastSecond = sine(48_000, 2, 0.1f)
        for (index in quiet.size - 4800 until quiet.size) {
            assertEquals(lastSecond[index] * 2f, quiet[index], 0.002f)
        }
    }

    @Test
    fun allChannelsAreTurnedDownTogether() {
        // A peak on the left channel only also turns the right one down, so the stereo image doesn't shift.
        val limiter = Limiter(48_000, 2)
        val samples = floatArrayOf(0.9f, 0.1f)
        limiter.process(samples, samples.size, gain = 4f)
        assertEquals(samples[0] / 9f, samples[1], 0.0001f)
    }
}
