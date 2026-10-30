package com.nbdtech.podcastthingy.data.loudness

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.nio.ByteOrder

// Decodes a whole audio file with the platform decoders and measures its loudness.
object EpisodeLoudness {

    private const val AUDIO_MIME_PREFIX = "audio/"
    private const val DEQUEUE_TIMEOUT_MICROS = 10_000L
    private const val PCM_16_BIT_SCALE = 32768f
    private const val BYTES_PER_16_BIT_SAMPLE = 2
    private const val BYTES_PER_FLOAT_SAMPLE = 4

    /**
     * The file's integrated loudness in LUFS, or null when it has no sound to measure (silence, or too short). With
     * [maxSeconds], only that much from the start is measured, for a quick estimate. Throws IOException, or the
     * decoder's IllegalStateException or IllegalArgumentException, when the file can't be decoded. Blocks while
     * decoding; call it off the main thread.
     */
    suspend fun measure(file: File, maxSeconds: Double? = null): Double? {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.path)
            val track = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith(AUDIO_MIME_PREFIX) == true
            } ?: throw IOException("No audio track in $file")
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: throw IOException("No audio type in $file")
            val codec = MediaCodec.createDecoderByType(mime)
            try {
                codec.configure(format, null, null, 0)
                codec.start()
                return decode(extractor, codec, maxSeconds)
            } finally {
                codec.release()
            }
        } finally {
            extractor.release()
        }
    }

    private suspend fun decode(extractor: MediaExtractor, codec: MediaCodec, maxSeconds: Double?): Double? {
        val info = MediaCodec.BufferInfo()
        var output: OutputFormat? = null
        var meter: LoudnessMeter? = null
        var samples = FloatArray(0)
        var inputDone = false
        while (true) {
            currentCoroutineContext().ensureActive()
            // Fills every free input buffer and takes every ready output without waiting, and waits only when
            // nothing is ready: waiting on each buffer in turn leaves the decoder idle most of the time.
            while (!inputDone) {
                val inputIndex = codec.dequeueInputBuffer(0)
                if (inputIndex < 0) break
                val input = codec.getInputBuffer(inputIndex) ?: throw IOException("No decoder input buffer")
                val size = extractor.readSampleData(input, 0)
                if (size < 0) {
                    codec.queueInputBuffer(inputIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    inputDone = true
                } else {
                    codec.queueInputBuffer(inputIndex, 0, size, extractor.sampleTime, 0)
                    extractor.advance()
                }
            }
            var timeout = DEQUEUE_TIMEOUT_MICROS
            while (true) {
                val outputIndex = codec.dequeueOutputBuffer(info, timeout)
                timeout = 0
                if (outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER) break
                if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val changed = OutputFormat.of(codec.outputFormat)
                    // The meter can't follow a change in the middle; a format arriving again unchanged is fine.
                    if (output != null && output != changed) throw IOException("Audio format changed while decoding")
                    if (meter == null) meter = LoudnessMeter(changed.sampleRate, changed.channelCount)
                    output = changed
                } else if (outputIndex >= 0) {
                    val buffer = codec.getOutputBuffer(outputIndex) ?: throw IOException("No decoder output buffer")
                    val format = output ?: OutputFormat.of(codec.outputFormat).also { output = it }
                    val currentMeter =
                        meter ?: LoudnessMeter(format.sampleRate, format.channelCount).also { meter = it }
                    buffer.position(info.offset)
                    buffer.limit(info.offset + info.size)
                    buffer.order(ByteOrder.nativeOrder())
                    val count = info.size / (if (format.float) BYTES_PER_FLOAT_SAMPLE else BYTES_PER_16_BIT_SAMPLE)
                    if (samples.size < count) samples = FloatArray(count)
                    if (format.float) {
                        buffer.asFloatBuffer().get(samples, 0, count)
                    } else {
                        val shorts = buffer.asShortBuffer()
                        for (index in 0 until count) samples[index] = shorts.get(index) / PCM_16_BIT_SCALE
                    }
                    currentMeter.add(samples, count)
                    codec.releaseOutputBuffer(outputIndex, false)
                    val enough = maxSeconds != null && currentMeter.seconds >= maxSeconds
                    if (enough || info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        return currentMeter.integratedLoudness()
                    }
                }
            }
        }
    }

    private data class OutputFormat(val sampleRate: Int, val channelCount: Int, val float: Boolean) {
        companion object {
            fun of(format: MediaFormat) = OutputFormat(
                sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE),
                channelCount = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT),
                float = format.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                    format.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT,
            )
        }
    }
}
