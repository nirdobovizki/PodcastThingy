package com.nbdtech.podcastthingy.playback

import kotlin.math.pow

object Normalization {

    /** The loudness every episode is brought to; the usual level for podcasts. */
    const val TARGET_LUFS = -16.0

    /** The media item extra with the episode's measured loudness in LUFS; missing when not measured yet. */
    const val LOUDNESS_EXTRA = "loudnessLufs"

    /** Very quiet episodes are turned up at most this much, so their background noise doesn't come up too. */
    private const val MAX_BOOST_DB = 12.0

    /**
     * The volume multiplier that brings an episode measured at [loudnessLufs] to the target. Episodes not measured
     * yet, and all episodes while Normalize volume is off, play as they are.
     */
    fun gain(loudnessLufs: Double?, enabled: Boolean): Float {
        if (!enabled || loudnessLufs == null) return 1f
        val gainDb = minOf(TARGET_LUFS - loudnessLufs, MAX_BOOST_DB)
        return 10.0.pow(gainDb / 20).toFloat()
    }
}
