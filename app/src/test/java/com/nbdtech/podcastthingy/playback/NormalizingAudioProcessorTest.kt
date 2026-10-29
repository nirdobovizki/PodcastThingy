package com.nbdtech.podcastthingy.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class NormalizingAudioProcessorTest {

    private fun configured(gain: Float): NormalizingAudioProcessor {
        val processor = NormalizingAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        processor.flush()
        processor.gain = gain
        return processor
    }

    private fun pcm(vararg samples: Short): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        for (sample in samples) buffer.putShort(sample)
        buffer.flip()
        return buffer
    }

    private fun samples(buffer: ByteBuffer): List<Short> = List(buffer.remaining() / 2) { buffer.getShort() }

    @Test
    fun noInputAtUnchangedVolumeGivesNoOutput() {
        // The player asks for output with Media3's shared empty buffer when no new audio is waiting.
        val processor = configured(gain = 1f)
        processor.queueInput(AudioProcessor.EMPTY_BUFFER)
        assertFalse(processor.getOutput().hasRemaining())
    }

    @Test
    fun noInputAtChangedVolumeGivesNoOutput() {
        val processor = configured(gain = 2f)
        processor.queueInput(AudioProcessor.EMPTY_BUFFER)
        assertFalse(processor.getOutput().hasRemaining())
    }

    @Test
    fun unchangedVolumePassesTheSoundThrough() {
        val processor = configured(gain = 1f)
        val input = pcm(100, -200, 30000, -30000)
        processor.queueInput(input)
        assertFalse(input.hasRemaining())
        assertEquals(listOf<Short>(100, -200, 30000, -30000), samples(processor.getOutput()))
    }

    @Test
    fun changedVolumeIsApplied() {
        val processor = configured(gain = 2f)
        processor.queueInput(pcm(100, -200))
        assertEquals(listOf<Short>(200, -400), samples(processor.getOutput()))
    }
}
