package com.example.media

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/**
 * Custom PCM 16-bit audio processor that applies gain scaling (volume),
 * smooth fade-in / fade-out envelopes, and optional auto-ducking while
 * narration voiceover is active.
 */
@UnstableApi
class GainFadeAudioProcessor(
    private val gain: Float = 1f,
    private val totalDurationMs: Long = 0L,
    private val fadeInMs: Long = 0L,
    private val fadeOutMs: Long = 0L,
    private val duckEndMs: Long = 0L,
    private val duckFactor: Float = 0.28f,
) : BaseAudioProcessor() {

    private var processedFrames: Long = 0L
    private var currentSampleRate: Int = 44_100
    private var currentChannelCount: Int = 2

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        currentSampleRate = inputAudioFormat.sampleRate.coerceAtLeast(1)
        currentChannelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        return inputAudioFormat
    }

    override fun onFlush() {
        processedFrames = 0L
    }

    override fun onReset() {
        processedFrames = 0L
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        val bytesPerFrame = currentChannelCount * 2
        val totalFrames = remaining / bytesPerFrame

        for (frame in 0 until totalFrames) {
            val timeMs = (processedFrames * 1000L) / currentSampleRate
            val envGain = computeEnvelopeGain(timeMs)

            for (ch in 0 until currentChannelCount) {
                val sample = inputBuffer.short
                val scaled = (sample * envGain).roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
                outputBuffer.putShort(scaled)
            }
            processedFrames++
        }

        // Preserve any trailing odd byte safely (should not occur for aligned PCM 16-bit)
        while (inputBuffer.hasRemaining()) {
            outputBuffer.put(inputBuffer.get())
        }
        outputBuffer.flip()
    }

    private fun computeEnvelopeGain(timeMs: Long): Float {
        var factor = gain.coerceIn(0f, 1.5f)
        if (fadeInMs > 0L && timeMs < fadeInMs) {
            factor *= (timeMs.toFloat() / fadeInMs.toFloat()).coerceIn(0f, 1f)
        }
        if (fadeOutMs > 0L && totalDurationMs > 0L) {
            val remainingMs = totalDurationMs - timeMs
            if (remainingMs < fadeOutMs) {
                factor *= (remainingMs.toFloat() / fadeOutMs.toFloat()).coerceIn(0f, 1f)
            }
        }
        if (duckEndMs > 0L) {
            val rampMs = 250L
            val duckWeight = when {
                timeMs <= duckEndMs -> 1f
                timeMs <= duckEndMs + rampMs -> 1f - ((timeMs - duckEndMs).toFloat() / rampMs.toFloat())
                else -> 0f
            }
            val duckGain = 1f - (1f - duckFactor.coerceIn(0.1f, 1f)) * duckWeight
            factor *= duckGain
        }
        return factor
    }
}
