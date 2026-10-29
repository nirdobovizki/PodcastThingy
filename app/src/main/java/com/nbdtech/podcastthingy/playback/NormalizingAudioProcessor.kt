package com.nbdtech.podcastthingy.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import java.nio.ByteBuffer

/**
 * Plays the current episode at the volume [gain] sets, in the player's audio pipeline (so it can turn quiet episodes
 * up, which the player's volume can't), with the [Limiter] keeping turned-up peaks from clipping. At a gain of 1 the
 * sound passes through untouched.
 */
@OptIn(UnstableApi::class)
class NormalizingAudioProcessor : BaseAudioProcessor() {

    private companion object {
        const val BYTES_PER_SAMPLE = 2
        const val PCM_16_BIT_SCALE = 32768f
    }

    /** Set from the main thread, used on the playback thread. */
    @Volatile
    var gain = 1f

    private var limiter: Limiter? = null
    private var samples = FloatArray(0)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    // Called when the configured format starts being used, and after seeking or changing episodes.
    override fun onFlush() {
        limiter = Limiter(inputAudioFormat.sampleRate, inputAudioFormat.channelCount)
    }

    override fun onReset() {
        limiter = null
        samples = FloatArray(0)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        // The player also calls this with Media3's shared empty buffer, which is this processor's own output buffer
        // until the first audio arrives.
        if (!inputBuffer.hasRemaining()) return
        val currentLimiter = limiter ?: throw IllegalStateException("Audio arrived before the format was set up")
        val currentGain = gain
        val output = replaceOutputBuffer(inputBuffer.remaining())
        if (currentGain == 1f) {
            currentLimiter.reset()
            output.put(inputBuffer)
        } else {
            val count = inputBuffer.remaining() / BYTES_PER_SAMPLE
            if (samples.size < count) samples = FloatArray(count)
            for (index in 0 until count) samples[index] = inputBuffer.getShort() / PCM_16_BIT_SCALE
            currentLimiter.process(samples, count, currentGain)
            // The limiter keeps every sample under 1, so it fits back in 16 bits.
            for (index in 0 until count) output.putShort((samples[index] * PCM_16_BIT_SCALE).toInt().toShort())
        }
        output.flip()
    }
}

/** The player's standard renderers, with [normalizer] in the audio pipeline. */
@OptIn(UnstableApi::class)
class NormalizingRenderersFactory(
    context: Context,
    private val normalizer: NormalizingAudioProcessor,
) : DefaultRenderersFactory(context) {

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
    ): AudioSink = DefaultAudioSink.Builder(context)
        .setAudioProcessors(arrayOf(normalizer))
        .setEnableFloatOutput(enableFloatOutput)
        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
        .build()
}
