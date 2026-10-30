package com.nbdtech.podcastthingy.data.loudness

import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.tan

/**
 * Measures integrated loudness in LUFS (EBU R128 / ITU-R BS.1770): K-weighted, in 400 ms blocks that overlap by
 * 75%, ignoring blocks below -70 LUFS and then blocks 10 LU below the average, so silence and quiet passages don't
 * lower it. Samples are added as interleaved floats from -1 to 1, in whole frames.
 *
 * Every channel counts the same. Mono counts twice, as it plays on both speakers, so a mono episode and a stereo
 * one of the same level measure the same.
 */
class LoudnessMeter(private val sampleRate: Int, private val channelCount: Int) {

    private companion object {
        const val SUBBLOCKS_PER_BLOCK = 4
        const val SUBBLOCKS_PER_SECOND = 10
        const val LOUDNESS_OFFSET = -0.691
        const val ABSOLUTE_GATE_LUFS = -70.0
        const val RELATIVE_GATE_LU = -10.0
        const val MONO_WEIGHT = 2.0
        const val INITIAL_SUBBLOCKS = 1024

        // The K-weighting filter's two stages, as defined in BS.1770 for any sample rate.
        const val SHELF_FREQUENCY = 1681.974450955533
        const val SHELF_GAIN_DB = 3.999843853973347
        const val SHELF_Q = 0.7071752369554196
        const val SHELF_BAND_EXPONENT = 0.4996667741545416
        const val HIGH_PASS_FREQUENCY = 38.13547087602444
        const val HIGH_PASS_Q = 0.5003270373238773
    }

    private val shelf: Biquad
    private val highPass: Biquad
    private val shelfState = Array(channelCount) { DoubleArray(2) }
    private val highPassState = Array(channelCount) { DoubleArray(2) }
    private val channelWeight = if (channelCount == 1) MONO_WEIGHT else 1.0

    // Mean squares are summed in 100 ms subblocks; a block is four of them in a row.
    private val framesPerSubblock = sampleRate / SUBBLOCKS_PER_SECOND
    private var subblockFrames = 0
    private var subblockSum = 0.0
    private var subblockPowers = DoubleArray(INITIAL_SUBBLOCKS)
    private var subblockCount = 0
    private var frameCount = 0L

    /** How much sound has been added so far. */
    val seconds: Double
        get() = frameCount.toDouble() / sampleRate

    init {
        val shelfK = tan(PI * SHELF_FREQUENCY / sampleRate)
        val shelfVh = 10.0.pow(SHELF_GAIN_DB / 20)
        val shelfVb = shelfVh.pow(SHELF_BAND_EXPONENT)
        val shelfA0 = 1 + shelfK / SHELF_Q + shelfK * shelfK
        shelf = Biquad(
            b0 = (shelfVh + shelfVb * shelfK / SHELF_Q + shelfK * shelfK) / shelfA0,
            b1 = 2 * (shelfK * shelfK - shelfVh) / shelfA0,
            b2 = (shelfVh - shelfVb * shelfK / SHELF_Q + shelfK * shelfK) / shelfA0,
            a1 = 2 * (shelfK * shelfK - 1) / shelfA0,
            a2 = (1 - shelfK / SHELF_Q + shelfK * shelfK) / shelfA0,
        )
        val highPassK = tan(PI * HIGH_PASS_FREQUENCY / sampleRate)
        val highPassA0 = 1 + highPassK / HIGH_PASS_Q + highPassK * highPassK
        highPass = Biquad(
            b0 = 1.0,
            b1 = -2.0,
            b2 = 1.0,
            a1 = 2 * (highPassK * highPassK - 1) / highPassA0,
            a2 = (1 - highPassK / HIGH_PASS_Q + highPassK * highPassK) / highPassA0,
        )
    }

    /** Adds the first [count] samples of [samples]. */
    fun add(samples: FloatArray, count: Int) {
        var index = 0
        while (index < count) {
            for (channel in 0 until channelCount) {
                val filtered = highPass.filter(shelf.filter(samples[index + channel].toDouble(), shelfState[channel]),
                    highPassState[channel])
                subblockSum += filtered * filtered * channelWeight
            }
            index += channelCount
            frameCount++
            subblockFrames++
            if (subblockFrames == framesPerSubblock) {
                if (subblockCount == subblockPowers.size) subblockPowers = subblockPowers.copyOf(subblockCount * 2)
                subblockPowers[subblockCount++] = subblockSum / framesPerSubblock
                subblockSum = 0.0
                subblockFrames = 0
            }
        }
    }

    /** The loudness of everything added so far, or null when there's no block above the absolute gate. */
    fun integratedLoudness(): Double? {
        val blockCount = subblockCount - SUBBLOCKS_PER_BLOCK + 1
        if (blockCount <= 0) return null
        val blockPowers = DoubleArray(blockCount) { block ->
            var sum = 0.0
            for (subblock in block until block + SUBBLOCKS_PER_BLOCK) sum += subblockPowers[subblock]
            sum / SUBBLOCKS_PER_BLOCK
        }
        val aboveAbsolute = blockPowers.filter { loudness(it) > ABSOLUTE_GATE_LUFS }
        if (aboveAbsolute.isEmpty()) return null
        val relativeGate = loudness(aboveAbsolute.average()) + RELATIVE_GATE_LU
        val aboveRelative = aboveAbsolute.filter { loudness(it) > relativeGate }
        return loudness(aboveRelative.average())
    }

    private fun loudness(power: Double): Double = LOUDNESS_OFFSET + 10 * log10(power)

    /** A second-order filter, normalized so a0 is 1; the state is the filter's two delays for one channel. */
    private class Biquad(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double) {
        fun filter(input: Double, state: DoubleArray): Double {
            val output = b0 * input + state[0]
            state[0] = b1 * input - a1 * output + state[1]
            state[1] = b2 * input - a2 * output
            return output
        }
    }
}
