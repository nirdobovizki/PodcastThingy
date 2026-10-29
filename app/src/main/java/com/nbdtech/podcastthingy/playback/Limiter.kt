package com.nbdtech.podcastthingy.playback

import kotlin.math.abs
import kotlin.math.exp

/**
 * Applies a gain to interleaved samples and keeps peaks at or below [CEILING], so a turned-up episode never clips.
 * A peak turns the level down at once, for all channels together; the level then comes back over about
 * [RELEASE_SECONDS], so a single loud moment doesn't pump the sound after it.
 */
class Limiter(sampleRate: Int, private val channelCount: Int) {

    companion object {
        /** -1 dBFS. */
        const val CEILING = 0.891f
        private const val RELEASE_SECONDS = 0.2
    }

    private val releaseStep = (1 - exp(-1 / (RELEASE_SECONDS * sampleRate))).toFloat()

    /** How much the level is turned down now: 1 when it isn't. */
    private var reduction = 1f

    /** Applies [gain] to the first [count] samples of [samples], in place. */
    fun process(samples: FloatArray, count: Int, gain: Float) {
        var frame = 0
        while (frame < count) {
            var peak = 0f
            for (channel in 0 until channelCount) peak = maxOf(peak, abs(samples[frame + channel] * gain))
            val needed = if (peak > CEILING) CEILING / peak else 1f
            reduction = minOf(reduction + (1 - reduction) * releaseStep, needed)
            val frameGain = gain * reduction
            // Clamped too, so float rounding can't take a turned-down peak a hair over the ceiling.
            for (channel in 0 until channelCount) {
                samples[frame + channel] = (samples[frame + channel] * frameGain).coerceIn(-CEILING, CEILING)
            }
            frame += channelCount
        }
    }

    /** Forgets any turning down, for a new episode or after seeking. */
    fun reset() {
        reduction = 1f
    }
}
