package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.Log
import android.view.Surface
import androidx.core.content.FileProvider
import com.example.model.AiLanguage
import com.example.model.CaptionCue
import com.example.model.Scene3DSoundMood
import com.example.model.Scene3DSpec
import com.example.model.StoryboardShot
import com.example.model.VideoProject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private const val TAG = "Scene3DMp4Exporter"
private const val EXPORT_3D_FPS = 20
private const val EXPORT_3D_BITRATE_BPS = 8_000_000
private const val AUDIO_3D_BITRATE_BPS = 128_000
private const val CODEC_TIMEOUT_US = 10_000L

object Scene3DMp4Exporter {

    suspend fun exportScene3DMp4(
        context: Context,
        spec: Scene3DSpec,
        language: AiLanguage,
        fetchFrameBitmap: suspend (timeMs: Long) -> Bitmap?,
        onProgress: (Float, String) -> Unit,
    ): ExportOutcome = withContext(Dispatchers.Default) {
        val exportDir = File(context.filesDir, "rendered_videos").apply { mkdirs() }
        val safeBase = spec.title.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "framecut_3d" }
        val fileName = "${safeBase}_3d_${System.currentTimeMillis()}.mp4"
        val outFile = File(exportDir, fileName)

        val (width, height) = computeEvenDimensions(spec.aspectRatio.ratio, shortDim = 720)
        val totalDurationMs = spec.durationMs.coerceIn(4_000L, 45_000L)

        onProgress(0.05f, "Menyiapkan narator TTS & audio 3D…")
        val pcmAudio = runCatching {
            val pseudoProject = VideoProject(
                title = spec.title,
                durationMs = totalDurationMs,
                aiLanguage = language,
                voiceoverVolume = 1.0f,
                storyboardShots = spec.subtitles.mapIndexed { idx, cue ->
                    StoryboardShot(
                        index = idx + 1,
                        title = "Cue ${idx + 1}",
                        startMs = cue.startMs,
                        endMs = cue.endMs,
                        cameraCue = cue.sfx,
                        visualDirection = cue.sfx,
                        voiceover = cue.text,
                    )
                },
                captions = spec.subtitles.map { cue ->
                    CaptionCue(startMs = cue.startMs, endMs = cue.endMs, text = cue.text, highlight = true)
                },
            )
            val basePcm = StoryboardAudioMixer.buildMixedStoryboardPcm(
                context = context,
                project = pseudoProject,
                totalDurationMs = totalDurationMs,
                targetSampleRate = STORYBOARD_AUDIO_SAMPLE_RATE,
                includeNarration = true,
                includeSfx = true,
            )
            layerAmbientMood(basePcm, spec.soundMood, STORYBOARD_AUDIO_SAMPLE_RATE)
        }.onFailure {
            Log.w(TAG, "3D audio mix failed; exporting silent MP4", it)
        }.getOrNull()

        currentCoroutineContext().ensureActive()

        val scaleFactor = minOf(width, height) / 720f
        var videoEncoder: MediaCodec? = null
        var audioEncoder: MediaCodec? = null
        var inputSurface: Surface? = null
        var muxer: MediaMuxer? = null
        var videoTrackIndex = -1
        var audioTrackIndex = -1
        var muxerStarted = false

        val hasAudio = pcmAudio != null && pcmAudio.isNotEmpty()
        var videoFormatReady = false
        var audioFormatReady = !hasAudio
        var writtenVideoFrames = 0L
        var lastAudioPtsUs = -1L
        val frameDurationUs = 1_000_000L / EXPORT_3D_FPS

        val pendingVideo = mutableListOf<PendingSample>()
        val pendingAudio = mutableListOf<PendingSample>()

        fun maybeStartMuxer() {
            val activeMuxer = muxer ?: return
            if (!muxerStarted && videoFormatReady && audioFormatReady) {
                activeMuxer.start()
                muxerStarted = true
                pendingVideo.forEach { s ->
                    activeMuxer.writeSampleData(videoTrackIndex, ByteBuffer.wrap(s.data), s.info)
                }
                pendingVideo.clear()
                pendingAudio.forEach { s ->
                    activeMuxer.writeSampleData(audioTrackIndex, ByteBuffer.wrap(s.data), s.info)
                }
                pendingAudio.clear()
            }
        }

        val callerContext = currentCoroutineContext()

        fun drainEncoder(encoder: MediaCodec, isVideo: Boolean, endOfStream: Boolean) {
            if (endOfStream && isVideo) {
                encoder.signalEndOfInputStream()
            }
            val info = MediaCodec.BufferInfo()
            var tryAgainLoops = 0
            while (true) {
                callerContext.ensureActive()
                val outIdx = encoder.dequeueOutputBuffer(info, CODEC_TIMEOUT_US)
                when {
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!endOfStream) break
                        tryAgainLoops++
                        if (tryAgainLoops > 200) break
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val activeMuxer = muxer ?: break
                        val format = encoder.outputFormat
                        if (isVideo) {
                            videoTrackIndex = activeMuxer.addTrack(format)
                            videoFormatReady = true
                        } else {
                            audioTrackIndex = activeMuxer.addTrack(format)
                            audioFormatReady = true
                        }
                        maybeStartMuxer()
                    }
                    outIdx >= 0 -> {
                        tryAgainLoops = 0
                        val encoded = encoder.getOutputBuffer(outIdx)
                        if (encoded != null && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0) {
                            encoded.position(info.offset)
                            encoded.limit(info.offset + info.size)
                            val ptsUs = if (isVideo) {
                                (writtenVideoFrames * frameDurationUs).also { writtenVideoFrames++ }
                            } else {
                                val rawPts = info.presentationTimeUs.coerceAtLeast(0L)
                                val safePts = if (rawPts <= lastAudioPtsUs) lastAudioPtsUs + 1L else rawPts
                                lastAudioPtsUs = safePts
                                safePts
                            }
                            val copyInfo = MediaCodec.BufferInfo().apply {
                                set(0, info.size, ptsUs, info.flags)
                            }
                            val activeMuxer = muxer
                            if (muxerStarted && activeMuxer != null) {
                                val track = if (isVideo) videoTrackIndex else audioTrackIndex
                                activeMuxer.writeSampleData(track, encoded, copyInfo)
                            } else {
                                val bytes = ByteArray(info.size)
                                encoded.get(bytes)
                                val sample = PendingSample(bytes, copyInfo)
                                if (isVideo) pendingVideo.add(sample) else pendingAudio.add(sample)
                            }
                        }
                        encoder.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                    else -> break
                }
            }
        }

        try {
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, EXPORT_3D_BITRATE_BPS)
                setInteger(MediaFormat.KEY_FRAME_RATE, EXPORT_3D_FPS)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            val vEnc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            videoEncoder = vEnc
            val baselineFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, EXPORT_3D_BITRATE_BPS)
                setInteger(MediaFormat.KEY_FRAME_RATE, EXPORT_3D_FPS)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
                }
            }
            val configured = runCatching {
                vEnc.configure(baselineFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                true
            }.getOrDefault(false)
            if (!configured) {
                runCatching { vEnc.reset() }
                vEnc.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            }
            val surface = vEnc.createInputSurface()
            inputSurface = surface
            vEnc.start()

            if (hasAudio) {
                runCatching {
                    val audioFormat = MediaFormat.createAudioFormat(
                        MediaFormat.MIMETYPE_AUDIO_AAC,
                        STORYBOARD_AUDIO_SAMPLE_RATE,
                        1,
                    ).apply {
                        setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                        setInteger(MediaFormat.KEY_BIT_RATE, AUDIO_3D_BITRATE_BPS)
                        setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
                    }
                    val aEnc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
                    aEnc.configure(audioFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    aEnc.start()
                    audioEncoder = aEnc
                }.onFailure { err ->
                    Log.w(TAG, "AAC encoder unavailable; continuing video-only", err)
                    audioEncoder = null
                    audioFormatReady = true
                }
            }

            val totalFrames = ((totalDurationMs / 1000.0) * EXPORT_3D_FPS).roundToInt().coerceAtLeast(EXPORT_3D_FPS)
            var pcmCursor = 0
            val totalPcm = pcmAudio?.size ?: 0
            var audioEosQueued = false
            val bgColor = runCatching { Color.parseColor(spec.backgroundColorHex) }.getOrDefault(Color.parseColor("#090C18"))

            for (frameIdx in 0 until totalFrames) {
                currentCoroutineContext().ensureActive()
                val timeMs = ((frameIdx * 1000L) / EXPORT_3D_FPS).coerceAtMost(totalDurationMs)
                val frameBmp = fetchFrameBitmap(timeMs)
                val activeSub = spec.subtitles.firstOrNull { timeMs in it.startMs..it.endMs }?.text

                val canvas = surface.lockCanvas(null)
                try {
                    drawFrame(
                        canvas = canvas,
                        width = width,
                        height = height,
                        scaleFactor = scaleFactor,
                        bgColor = bgColor,
                        bitmap = frameBmp,
                        subtitle = activeSub,
                    )
                } finally {
                    surface.unlockCanvasAndPost(canvas)
                    if (frameBmp != null && !frameBmp.isRecycled) frameBmp.recycle()
                }
                drainEncoder(vEnc, isVideo = true, endOfStream = false)

                val aEnc = audioEncoder
                if (aEnc != null && pcmAudio != null && !audioEosQueued) {
                    val inIdx = aEnc.dequeueInputBuffer(0L)
                    if (inIdx >= 0) {
                        val inBuf = aEnc.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            val remaining = totalPcm - pcmCursor
                            if (remaining <= 0) {
                                val ptsUs = (totalPcm.toLong() * 1_000_000L) / STORYBOARD_AUDIO_SAMPLE_RATE
                                aEnc.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                audioEosQueued = true
                            } else {
                                val maxSamples = minOf(remaining, inBuf.remaining() / 2)
                                for (s in 0 until maxSamples) {
                                    val sample = pcmAudio[pcmCursor + s]
                                    inBuf.put((sample.toInt() and 0xFF).toByte())
                                    inBuf.put(((sample.toInt() shr 8) and 0xFF).toByte())
                                }
                                val ptsUs = (pcmCursor.toLong() * 1_000_000L) / STORYBOARD_AUDIO_SAMPLE_RATE
                                aEnc.queueInputBuffer(inIdx, 0, maxSamples * 2, ptsUs, 0)
                                pcmCursor += maxSamples
                            }
                        }
                    }
                    drainEncoder(aEnc, isVideo = false, endOfStream = false)
                }

                if (frameIdx % 3 == 0 || frameIdx == totalFrames - 1) {
                    val p = 0.12f + (frameIdx.toFloat() / totalFrames) * 0.80f
                    onProgress(p.coerceIn(0.12f, 0.92f), "Merender 3D MP4 8 Mbps (${frameIdx + 1}/$totalFrames)…")
                }
            }

            drainEncoder(vEnc, isVideo = true, endOfStream = true)

            val aEnc = audioEncoder
            if (aEnc != null && pcmAudio != null) {
                while (!audioEosQueued) {
                    currentCoroutineContext().ensureActive()
                    val inIdx = aEnc.dequeueInputBuffer(CODEC_TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = aEnc.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            val remaining = totalPcm - pcmCursor
                            if (remaining <= 0) {
                                val ptsUs = (totalPcm.toLong() * 1_000_000L) / STORYBOARD_AUDIO_SAMPLE_RATE
                                aEnc.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                audioEosQueued = true
                            } else {
                                val maxSamples = minOf(remaining, inBuf.remaining() / 2)
                                for (s in 0 until maxSamples) {
                                    val sample = pcmAudio[pcmCursor + s]
                                    inBuf.put((sample.toInt() and 0xFF).toByte())
                                    inBuf.put(((sample.toInt() shr 8) and 0xFF).toByte())
                                }
                                val ptsUs = (pcmCursor.toLong() * 1_000_000L) / STORYBOARD_AUDIO_SAMPLE_RATE
                                aEnc.queueInputBuffer(inIdx, 0, maxSamples * 2, ptsUs, 0)
                                pcmCursor += maxSamples
                            }
                        }
                    }
                    drainEncoder(aEnc, isVideo = false, endOfStream = false)
                }
                drainEncoder(aEnc, isVideo = false, endOfStream = true)
            }

            onProgress(0.95f, "Menyimpan video 3D MP4 ke Galeri…")
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            muxer?.release()
            muxer = null

            if (!muxerStarted || !outFile.exists() || outFile.length() <= 1024L || !StoryboardMp4Exporter.isPlayableMp4(outFile)) {
                runCatching { outFile.delete() }
                return@withContext ExportOutcome.Error(
                    "File video 3D MP4 gagal diverifikasi (codec tidak kompatibel/kosong). Coba render ulang."
                )
            }

            val savedToGallery = VideoMediaHelper.saveVideoFileWithMimeToGallery(
                context = context,
                file = outFile,
                fileName = fileName,
                mimeType = "video/mp4",
            )
            val shareUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile,
            )
            onProgress(1f, "Selesai!")
            ExportOutcome.VideoSaved(shareUri = shareUri, savedToGallery = savedToGallery, fileName = fileName)
        } catch (e: CancellationException) {
            runCatching { outFile.delete() }
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "3D MP4 export failed", e)
            runCatching { outFile.delete() }
            ExportOutcome.Error(e.localizedMessage ?: "Gagal merender video 3D MP4.")
        } finally {
            runCatching { videoEncoder?.stop() }
            runCatching { videoEncoder?.release() }
            runCatching { inputSurface?.release() }
            runCatching { audioEncoder?.stop() }
            runCatching { audioEncoder?.release() }
            runCatching { if (muxerStarted) muxer?.stop() }
            runCatching { muxer?.release() }
        }
    }

    private data class PendingSample(val data: ByteArray, val info: MediaCodec.BufferInfo)

    private fun computeEvenDimensions(ratio: Float, shortDim: Int): Pair<Int, Int> {
        val safeRatio = ratio.coerceIn(0.5f, 2.0f)
        val rawW: Int
        val rawH: Int
        if (safeRatio >= 1f) {
            rawH = shortDim
            rawW = (shortDim * safeRatio).roundToInt()
        } else {
            rawW = shortDim
            rawH = (shortDim / safeRatio).roundToInt()
        }
        val w = ((rawW / 16) * 16).coerceAtLeast(320)
        val h = ((rawH / 16) * 16).coerceAtLeast(320)
        return w to h
    }

    private fun layerAmbientMood(
        base: ShortArray,
        mood: Scene3DSoundMood,
        sampleRate: Int,
    ): ShortArray {
        val triad: DoubleArray
        val arp: DoubleArray
        val stepSec: Double
        when (mood) {
            Scene3DSoundMood.SPACE -> {
                triad = doubleArrayOf(65.41, 98.0, 146.83)
                arp = doubleArrayOf(261.63, 329.63, 392.0, 493.88, 392.0, 329.63)
                stepSec = 0.42
            }
            Scene3DSoundMood.COMEDY -> {
                triad = doubleArrayOf(130.81, 164.81, 196.0)
                arp = doubleArrayOf(523.25, 659.25, 587.33, 783.99, 659.25, 523.25)
                stepSec = 0.26
            }
            Scene3DSoundMood.HEROIC -> {
                triad = doubleArrayOf(82.41, 123.47, 164.81)
                arp = doubleArrayOf(246.94, 329.63, 392.0, 493.88, 440.0, 329.63)
                stepSec = 0.31
            }
            Scene3DSoundMood.CALM -> {
                triad = doubleArrayOf(110.0, 164.81, 220.0)
                arp = doubleArrayOf(329.63, 392.0, 440.0, 523.25)
                stepSec = 0.56
            }
            Scene3DSoundMood.NEON -> {
                triad = doubleArrayOf(98.0, 146.83, 196.0)
                arp = doubleArrayOf(293.66, 392.0, 440.0, 587.33, 440.0, 349.23)
                stepSec = 0.28
            }
        }
        val out = ShortArray(base.size)
        for (i in base.indices) {
            val t = i.toDouble() / sampleRate
            val swell = 0.72 + 0.28 * sin(2.0 * PI * 0.22 * t)
            val pad = (sin(2.0 * PI * triad[0] * t) * 0.45 +
                sin(2.0 * PI * triad[1] * t) * 0.32 +
                sin(2.0 * PI * triad[2] * t) * 0.23) * 0.065 * swell

            val stepIdx = (t / stepSec).toInt()
            val stepLocal = t - (stepIdx * stepSec)
            val arpEnv = kotlin.math.exp(-stepLocal * 9.5) * (1.0 - kotlin.math.exp(-stepLocal * 120.0))
            val arpFreq = arp[stepIdx % arp.size]
            val arpSample = sin(2.0 * PI * arpFreq * t) * arpEnv * 0.042

            val mixed = (base[i] / 32768.0) + pad + arpSample
            val clamped = mixed.coerceIn(-0.98, 0.98)
            out[i] = (clamped * Short.MAX_VALUE).roundToInt().toShort()
        }
        return out
    }

    private fun drawFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        scaleFactor: Float,
        bgColor: Int,
        bitmap: Bitmap?,
        subtitle: String?,
    ) {
        canvas.drawColor(bgColor)
        if (bitmap != null && !bitmap.isRecycled) {
            val bw = bitmap.width.toFloat()
            val bh = bitmap.height.toFloat()
            val scale = maxOf(width / bw, height / bh)
            val dw = bw * scale
            val dh = bh * scale
            val dst = RectF((width - dw) / 2f, (height - dh) / 2f, (width + dw) / 2f, (height + dh) / 2f)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(bitmap, Rect(0, 0, bitmap.width, bitmap.height), dst, paint)
        }

        if (!subtitle.isNullOrBlank()) {
            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 30f * scaleFactor
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                color = Color.WHITE
            }
            val maxW = (width * 0.84f).roundToInt().coerceAtLeast(120)
            val layout = StaticLayout.Builder.obtain(subtitle, 0, subtitle.length, textPaint, maxW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(3)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()
            val padH = 22f * scaleFactor
            val padV = 12f * scaleFactor
            val actualW = (0 until layout.lineCount).maxOfOrNull { layout.getLineWidth(it) } ?: maxW.toFloat()
            val boxW = actualW + padH * 2f
            val boxH = layout.height + padV * 2f
            val left = (width - boxW) / 2f
            val top = height * 0.86f - boxH
            val rect = RectF(left, top, left + boxW, top + boxH)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(200, 9, 12, 24) }
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3f * scaleFactor
                color = Color.argb(180, 56, 225, 198)
            }
            canvas.drawRoundRect(rect, 14f * scaleFactor, 14f * scaleFactor, bgPaint)
            canvas.drawRoundRect(rect, 14f * scaleFactor, 14f * scaleFactor, strokePaint)
            canvas.save()
            canvas.translate((width - maxW) / 2f, top + padV)
            layout.draw(canvas)
            canvas.restore()
        }
    }
}
