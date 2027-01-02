package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.Log
import android.view.Surface
import androidx.core.content.FileProvider
import com.example.R
import com.example.model.CaptionCue
import com.example.model.CaptionPosition
import com.example.model.CaptionStyle
import com.example.model.FilterPreset
import com.example.model.StoryboardShot
import com.example.model.VideoProject
import com.example.model.WatermarkPosition
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val TAG = "StoryboardMp4Exporter"
private const val EXPORT_FPS = 24
private const val AUDIO_BITRATE_BPS = 128_000
private const val TIMEOUT_US = 10_000L
private const val TRANSITION_MS = 280L

object StoryboardMp4Exporter {

    internal fun isPlayableMp4(file: File): Boolean = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            hasVideo.equals("yes", ignoreCase = true) && durationMs > 0L
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrDefault(false)

    suspend fun exportAnimatedStoryboardMp4(
        context: Context,
        project: VideoProject,
        onProgress: (Float, String) -> Unit,
    ): ExportOutcome = withContext(Dispatchers.Default) {
        val exportDir = File(context.filesDir, "rendered_videos").apply { mkdirs() }
        val safeBase = project.title.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "framecut_anim" }
        val fileName = "${safeBase}_anim_${System.currentTimeMillis()}.mp4"
        val outFile = File(exportDir, fileName)

        val (width, height) = computeEvenDimensions(
            ratio = project.aspectRatio.ratio,
            shortDim = project.exportQuality.shortDim.coerceAtMost(1080),
        )
        val totalDurationMs = project.durationMs.coerceIn(2_000L, 60_000L)
        val effectiveShots = resolveShots(project, totalDurationMs)

        // 1. Prepare audio (Free Indonesian TTS + synthesized comedy SFX)
        onProgress(0.05f, "Menyiapkan narator TTS & efek suara…")
        val pcmAudio = runCatching {
            StoryboardAudioMixer.buildMixedStoryboardPcm(
                context = context,
                project = project,
                totalDurationMs = totalDurationMs,
                targetSampleRate = STORYBOARD_AUDIO_SAMPLE_RATE,
                includeNarration = true,
                includeSfx = true,
            )
        }.onFailure {
            Log.w(TAG, "Audio mix failed; continuing with silent video", it)
        }.getOrNull()

        currentCoroutineContext().ensureActive()

        // 2. Decode real shot illustrations (downsampled) and decode backdrop lazily only if needed
        val defaultBackdropRes = when (project.templateBackdropResName) {
            "nature" -> R.drawable.img_sample_reel_nature_1798596578480
            else -> R.drawable.img_sample_reel_city_1798596579459
        }
        var backdropBitmap: Bitmap? = null
        fun getBackdropBitmap(): Bitmap? {
            if (backdropBitmap == null) {
                backdropBitmap = runCatching {
                    BitmapFactory.decodeResource(context.resources, defaultBackdropRes)
                }.getOrNull()
            }
            return backdropBitmap
        }

        val maxShotDim = maxOf(width, height).coerceAtLeast(720)
        val shotBitmaps = mutableMapOf<Int, Bitmap>()
        effectiveShots.forEach { shot ->
            val path = shot.imagePath
            val decoded = if (!path.isNullOrBlank()) {
                VideoMediaHelper.decodeSampledBitmapFromFile(path, maxShotDim)
            } else {
                null
            }
            shotBitmaps[shot.index] = decoded ?: runCatching {
                ProceduralCartoonRenderer.renderShotIllustration(
                    shot = shot,
                    projectTitle = project.title,
                    aspectRatio = project.aspectRatio,
                    shortDim = minOf(width, height).coerceAtLeast(480),
                )
            }.getOrNull() ?: return@forEach
        }

        val scaleFactor = minOf(width, height) / 720f
        val filterPaint = buildFilterPaint(project)

        var videoEncoder: MediaCodec? = null
        var audioEncoder: MediaCodec? = null
        var inputSurface: Surface? = null
        var muxer: MediaMuxer? = null
        var videoTrackIndex = -1
        var audioTrackIndex = -1
        var muxerStarted = false

        val hasAudio = pcmAudio != null && pcmAudio.isNotEmpty()
        var videoDone = false
        var audioDone = !hasAudio
        var videoFormatReady = false
        var audioFormatReady = !hasAudio
        var writtenVideoFrames = 0L
        var lastAudioPtsUs = -1L
        val frameDurationUs = 1_000_000L / EXPORT_FPS

        val pendingVideoSamples = mutableListOf<PendingSample>()
        val pendingAudioSamples = mutableListOf<PendingSample>()

        fun maybeStartMuxer() {
            if (!muxerStarted && videoFormatReady && audioFormatReady && muxer != null) {
                muxer!!.start()
                muxerStarted = true
                pendingVideoSamples.forEach { s ->
                    muxer!!.writeSampleData(videoTrackIndex, ByteBuffer.wrap(s.data), s.info)
                }
                pendingVideoSamples.clear()
                pendingAudioSamples.forEach { s ->
                    muxer!!.writeSampleData(audioTrackIndex, ByteBuffer.wrap(s.data), s.info)
                }
                pendingAudioSamples.clear()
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
                val outIdx = encoder.dequeueOutputBuffer(info, TIMEOUT_US)
                when {
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!endOfStream) break
                        tryAgainLoops++
                        if (tryAgainLoops > 200) {
                            Log.w(TAG, "EOS drain timed out after 200 tries (isVideo=$isVideo)")
                            if (isVideo) videoDone = true else audioDone = true
                            break
                        }
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val format = encoder.outputFormat
                        if (isVideo) {
                            videoTrackIndex = muxer!!.addTrack(format)
                            videoFormatReady = true
                        } else {
                            audioTrackIndex = muxer!!.addTrack(format)
                            audioFormatReady = true
                        }
                        maybeStartMuxer()
                    }
                    outIdx >= 0 -> {
                        tryAgainLoops = 0
                        val encodedData = encoder.getOutputBuffer(outIdx)
                        if (encodedData != null && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0) {
                            encodedData.position(info.offset)
                            encodedData.limit(info.offset + info.size)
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
                            if (muxerStarted) {
                                val track = if (isVideo) videoTrackIndex else audioTrackIndex
                                muxer!!.writeSampleData(track, encodedData, copyInfo)
                            } else {
                                val bytes = ByteArray(info.size)
                                encodedData.get(bytes)
                                val sample = PendingSample(bytes, copyInfo)
                                if (isVideo) pendingVideoSamples.add(sample) else pendingAudioSamples.add(sample)
                            }
                        }
                        encoder.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            if (isVideo) videoDone = true else audioDone = true
                            break
                        }
                    }
                    else -> break
                }
            }
        }

        try {
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, (width * height * 5).coerceIn(2_000_000, 8_000_000))
                setInteger(MediaFormat.KEY_FRAME_RATE, EXPORT_FPS)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            val baselineFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, (width * height * 4).coerceIn(1_800_000, 6_000_000))
                setInteger(MediaFormat.KEY_FRAME_RATE, EXPORT_FPS)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
                }
            }
            val configured = runCatching {
                videoEncoder.configure(baselineFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                true
            }.getOrDefault(false)
            if (!configured) {
                runCatching { videoEncoder.reset() }
                videoEncoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            }
            inputSurface = videoEncoder.createInputSurface()
            videoEncoder.start()

            if (hasAudio) {
                runCatching {
                    val audioFormat = MediaFormat.createAudioFormat(
                        MediaFormat.MIMETYPE_AUDIO_AAC,
                        STORYBOARD_AUDIO_SAMPLE_RATE,
                        1,
                    ).apply {
                        setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                        setInteger(MediaFormat.KEY_BIT_RATE, AUDIO_BITRATE_BPS)
                        setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
                    }
                    val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
                    enc.configure(audioFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    enc.start()
                    audioEncoder = enc
                }.onFailure { err ->
                    Log.w(TAG, "AAC encoder unavailable; exporting video without audio track", err)
                    audioEncoder = null
                    audioFormatReady = true
                    audioDone = true
                }
            }

            // 3. Render & encode every video frame with live camera motion, captions & SFX timing
            val totalFrames = ((totalDurationMs / 1000.0) * EXPORT_FPS).roundToInt().coerceAtLeast(EXPORT_FPS)
            var pcmCursor = 0
            val totalPcm = pcmAudio?.size ?: 0
            var audioEosQueued = false

            for (frameIdx in 0 until totalFrames) {
                currentCoroutineContext().ensureActive()

                val timeMs = ((frameIdx * 1000L) / EXPORT_FPS).coerceAtMost(totalDurationMs)
                val activeShotIdx = effectiveShots.indexOfFirst { timeMs in it.startMs..it.endMs }
                    .takeIf { it >= 0 }
                    ?: effectiveShots.indexOfLast { timeMs >= it.startMs }.coerceAtLeast(0)
                val activeShot = effectiveShots[activeShotIdx]
                val prevShot = if (activeShotIdx > 0) effectiveShots[activeShotIdx - 1] else null
                val timeInShotMs = (timeMs - activeShot.startMs).coerceAtLeast(0L)
                val shotDur = (activeShot.endMs - activeShot.startMs).coerceAtLeast(500L)
                val shotProgress = (timeInShotMs.toFloat() / shotDur).coerceIn(0f, 1f)
                val shotBitmap = shotBitmaps[activeShot.index] ?: getBackdropBitmap()
                val prevBitmap = prevShot?.let { shotBitmaps[it.index] }
                val activeCaption = project.captions.firstOrNull { timeMs in it.startMs..it.endMs }
                val captionAgeMs = if (activeCaption != null) (timeMs - activeCaption.startMs).coerceAtLeast(0L) else timeInShotMs
                val videoProgress = (timeMs.toFloat() / totalDurationMs).coerceIn(0f, 1f)

                val canvas = inputSurface.lockCanvas(null)
                try {
                    drawStoryboardFrame(
                        canvas = canvas,
                        width = width,
                        height = height,
                        scaleFactor = scaleFactor,
                        shot = activeShot,
                        shotProgress = shotProgress,
                        timeInShotMs = timeInShotMs,
                        timeMs = timeMs,
                        videoProgress = videoProgress,
                        bitmap = shotBitmap,
                        previousBitmap = prevBitmap,
                        filterPaint = filterPaint,
                        filterPreset = project.filterPreset,
                        fillFrame = project.fillFrame,
                        hookText = project.aiHook,
                        activeCaption = activeCaption,
                        captionAgeMs = captionAgeMs,
                        captionStyle = project.captionStyle,
                        captionPosition = project.captionPosition,
                        watermarkText = project.watermarkText,
                        watermarkPosition = project.watermarkPosition,
                        watermarkOpacity = project.watermarkOpacity,
                    )
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }
                drainEncoder(videoEncoder, isVideo = true, endOfStream = false)

                // Interleave audio PCM feeding for smooth muxer timestamps
                val encA = audioEncoder
                if (encA != null && pcmAudio != null && !audioEosQueued) {
                    val inIdx = encA.dequeueInputBuffer(0L)
                    if (inIdx >= 0) {
                        val inBuf = encA.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            val remaining = totalPcm - pcmCursor
                            if (remaining <= 0) {
                                val ptsUs = ((totalPcm.toLong() * 1_000_000L) / STORYBOARD_AUDIO_SAMPLE_RATE)
                                encA.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                audioEosQueued = true
                            } else {
                                val maxSamples = minOf(remaining, inBuf.remaining() / 2)
                                for (s in 0 until maxSamples) {
                                    val sample = pcmAudio[pcmCursor + s]
                                    inBuf.put((sample.toInt() and 0xFF).toByte())
                                    inBuf.put(((sample.toInt() shr 8) and 0xFF).toByte())
                                }
                                val ptsUs = ((pcmCursor.toLong() * 1_000_000L) / STORYBOARD_AUDIO_SAMPLE_RATE)
                                encA.queueInputBuffer(inIdx, 0, maxSamples * 2, ptsUs, 0)
                                pcmCursor += maxSamples
                            }
                        }
                    }
                    drainEncoder(encA, isVideo = false, endOfStream = false)
                }

                if (frameIdx % 4 == 0 || frameIdx == totalFrames - 1) {
                    val p = 0.12f + (frameIdx.toFloat() / totalFrames) * 0.78f
                    onProgress(p.coerceIn(0.12f, 0.90f), "Merender animasi MP4…")
                }
            }

            // Flush video EOS
            drainEncoder(videoEncoder, isVideo = true, endOfStream = true)

            // Flush remaining PCM audio and audio EOS
            val encA = audioEncoder
            if (encA != null && pcmAudio != null) {
                while (!audioEosQueued) {
                    currentCoroutineContext().ensureActive()
                    val inIdx = encA.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = encA.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            val remaining = totalPcm - pcmCursor
                            if (remaining <= 0) {
                                val ptsUs = ((totalPcm.toLong() * 1_000_000L) / STORYBOARD_AUDIO_SAMPLE_RATE)
                                encA.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                audioEosQueued = true
                            } else {
                                val maxSamples = minOf(remaining, inBuf.remaining() / 2)
                                for (s in 0 until maxSamples) {
                                    val sample = pcmAudio[pcmCursor + s]
                                    inBuf.put((sample.toInt() and 0xFF).toByte())
                                    inBuf.put(((sample.toInt() shr 8) and 0xFF).toByte())
                                }
                                val ptsUs = ((pcmCursor.toLong() * 1_000_000L) / STORYBOARD_AUDIO_SAMPLE_RATE)
                                encA.queueInputBuffer(inIdx, 0, maxSamples * 2, ptsUs, 0)
                                pcmCursor += maxSamples
                            }
                        }
                    }
                    drainEncoder(encA, isVideo = false, endOfStream = false)
                }
                drainEncoder(encA, isVideo = false, endOfStream = true)
            }

            onProgress(0.95f, "Menyimpan MP4 ke Galeri HP…")
            if (muxerStarted) {
                runCatching { muxer.stop() }
            }
            muxer.release()
            muxer = null

            if (!muxerStarted || !outFile.exists() || outFile.length() <= 1024L || !isPlayableMp4(outFile)) {
                runCatching { outFile.delete() }
                return@withContext ExportOutcome.Error(
                    "File MP4 gagal diverifikasi (codec tidak kompatibel/kosong). Coba render ulang."
                )
            }

            val savedToGallery = VideoMediaHelper.saveFileToGallery(context, outFile, fileName)
            val shareUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile,
            )
            onProgress(1f, "Selesai!")
            ExportOutcome.VideoSaved(
                shareUri = shareUri,
                savedToGallery = savedToGallery,
                fileName = fileName,
            )
        } catch (e: CancellationException) {
            runCatching { outFile.delete() }
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Animated storyboard MP4 export failed", e)
            runCatching { outFile.delete() }
            ExportOutcome.Error(e.localizedMessage ?: "Gagal merender video animasi MP4.")
        } finally {
            runCatching { videoEncoder?.stop() }
            runCatching { videoEncoder?.release() }
            runCatching { inputSurface?.release() }
            runCatching { audioEncoder?.stop() }
            runCatching { audioEncoder?.release() }
            runCatching { if (muxerStarted) muxer?.stop() }
            runCatching { muxer?.release() }
            shotBitmaps.values.forEach { if (!it.isRecycled) it.recycle() }
            backdropBitmap?.let { if (!it.isRecycled) it.recycle() }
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

    private fun resolveShots(project: VideoProject, totalDurationMs: Long): List<StoryboardShot> {
        if (project.storyboardShots.isNotEmpty()) {
            return project.storyboardShots.sortedBy { it.startMs }
        }
        val captions = project.captions.sortedBy { it.startMs }
        if (captions.isNotEmpty()) {
            return captions.mapIndexed { idx, cue ->
                StoryboardShot(
                    index = idx + 1,
                    title = "Scene ${idx + 1}",
                    startMs = cue.startMs.coerceIn(0L, totalDurationMs - 400L),
                    endMs = cue.endMs.coerceIn(cue.startMs + 400L, totalDurationMs),
                    cameraCue = if (cue.highlight) "Fast zoom comedy shake" else "Slide transition",
                    visualDirection = cue.text,
                    voiceover = cue.text,
                )
            }
        }
        return listOf(
            StoryboardShot(
                index = 1,
                title = project.title,
                startMs = 0L,
                endMs = totalDurationMs,
                cameraCue = "Zoom punch",
                visualDirection = project.aiSummary.ifBlank { project.title },
                voiceover = project.aiHook.ifBlank { project.title },
            )
        )
    }

    private fun buildFilterPaint(project: VideoProject): Paint {
        val matrix = ColorMatrix().apply { setSaturation(project.saturation.coerceIn(0f, 2f)) }
        val c = project.contrast.coerceIn(0.5f, 2f)
        val t = (-0.5f * c + 0.5f) * 255f + (project.brightness * 255f)
        matrix.postConcat(
            ColorMatrix(
                floatArrayOf(
                    c, 0f, 0f, 0f, t,
                    0f, c, 0f, 0f, t,
                    0f, 0f, c, 0f, t,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
        return Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        }
    }

    private fun drawStoryboardFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        scaleFactor: Float,
        shot: StoryboardShot,
        shotProgress: Float,
        timeInShotMs: Long,
        timeMs: Long,
        videoProgress: Float,
        bitmap: Bitmap?,
        previousBitmap: Bitmap?,
        filterPaint: Paint,
        filterPreset: FilterPreset,
        fillFrame: Boolean,
        hookText: String,
        activeCaption: CaptionCue?,
        captionAgeMs: Long,
        captionStyle: CaptionStyle,
        captionPosition: CaptionPosition,
        watermarkText: String,
        watermarkPosition: WatermarkPosition,
        watermarkOpacity: Float,
    ) {
        canvas.drawColor(Color.parseColor("#0B0D12"))

        val motion = inferShotMotion(shot)
        val cam = computeCameraMotionFrame(motion, shotProgress)

        fun drawScaledBitmap(bmp: Bitmap?, alpha: Int) {
            if (bmp == null || bmp.isRecycled || alpha <= 0) return
            val bw = bmp.width.toFloat()
            val bh = bmp.height.toFloat()
            val scale = if (fillFrame) {
                maxOf(width / bw, height / bh)
            } else {
                minOf(width / bw, height / bh)
            }
            val dw = bw * scale
            val dh = bh * scale
            val dst = RectF((width - dw) / 2f, (height - dh) / 2f, (width + dw) / 2f, (height + dh) / 2f)
            val prevAlpha = filterPaint.alpha
            filterPaint.alpha = alpha.coerceIn(0, 255)
            canvas.drawBitmap(bmp, Rect(0, 0, bmp.width, bmp.height), dst, filterPaint)
            filterPaint.alpha = prevAlpha
        }

        // Smooth crossfade from previous shot during the first 280ms
        val crossfadeFrac = (timeInShotMs.toFloat() / TRANSITION_MS).coerceIn(0f, 1f)
        if (previousBitmap != null && crossfadeFrac < 1f) {
            drawScaledBitmap(previousBitmap, ((1f - crossfadeFrac) * 255).roundToInt())
        }

        canvas.save()
        canvas.translate(
            width / 2f + cam.translateXRatio * width,
            height / 2f + cam.translateYRatio * height,
        )
        canvas.rotate(cam.rotationDeg)
        canvas.scale(cam.scale, cam.scale)
        canvas.translate(-width / 2f, -height / 2f)
        drawScaledBitmap(bitmap, (crossfadeFrac * 255).roundToInt())
        canvas.restore()

        if (filterPreset.tintAlpha > 0f) {
            val tintPaint = Paint().apply {
                color = Color.argb(
                    (filterPreset.tintAlpha * 255).roundToInt().coerceIn(0, 180),
                    (filterPreset.tintColor.red * 255).roundToInt(),
                    (filterPreset.tintColor.green * 255).roundToInt(),
                    (filterPreset.tintColor.blue * 255).roundToInt(),
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), tintPaint)
        }

        // Subtle punchy impact flash on comedy shake transitions
        if (previousBitmap != null && motion == ShotCameraMotion.COMEDY_SHAKE && timeInShotMs < 140L) {
            val flashAlpha = ((1f - timeInShotMs / 140f) * 115f).roundToInt().coerceIn(0, 130)
            canvas.drawColor(Color.argb(flashAlpha, 255, 255, 255))
        }

        // Dynamic comic speed-lines during punch zoom / comedy shake peaks
        if (cam.showSpeedLines && cam.impactAlpha > 0.05f) {
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((cam.impactAlpha * 165).roundToInt().coerceIn(0, 200), 255, 255, 255)
                strokeWidth = 3f * scaleFactor
                strokeCap = Paint.Cap.ROUND
            }
            val cx = width / 2f
            val cy = height / 2f
            val innerR = minOf(width, height) * 0.34f
            val outerR = maxOf(width, height) * 0.85f
            val rays = 16
            val phase = shotProgress * 6f
            for (r in 0 until rays) {
                val angle = (r.toFloat() / rays) * (2.0 * PI) + phase * 0.12
                val x1 = cx + (cos(angle) * innerR).toFloat()
                val y1 = cy + (sin(angle) * innerR).toFloat()
                val x2 = cx + (cos(angle) * outerR).toFloat()
                val y2 = cy + (sin(angle) * outerR).toFloat()
                canvas.drawLine(x1, y1, x2, y2, linePaint)
            }
        }

        // Sleek top retention progress bar (0% -> 100%)
        val barH = (6f * scaleFactor).coerceAtLeast(4f)
        canvas.drawRect(0f, 0f, width.toFloat(), barH, Paint().apply { color = Color.argb(95, 255, 255, 255) })
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(
                0f, 0f, width * videoProgress, 0f,
                Color.parseColor("#FF6B4A"),
                Color.parseColor("#38E1C6"),
                android.graphics.Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width * videoProgress, barH, barPaint)

        // Opening Hook banner (first 2.8 seconds)
        if (hookText.isNotBlank() && timeMs < 2_800L) {
            val hookAlpha = when {
                timeMs < 220L -> (timeMs / 220f)
                timeMs > 2_450L -> ((2_800L - timeMs) / 350f)
                else -> 1f
            }.coerceIn(0f, 1f)
            val hookPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 23f * scaleFactor
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                color = Color.argb((hookAlpha * 255).roundToInt(), 11, 13, 18)
            }
            val cleanHook = TextUtils.ellipsize(hookText.trim(), hookPaint, width * 0.78f, TextUtils.TruncateAt.END).toString()
            val tw = hookPaint.measureText(cleanHook)
            val padH = 18f * scaleFactor
            val padV = 10f * scaleFactor
            val fm = hookPaint.fontMetrics
            val boxW = tw + padH * 2f
            val boxH = (fm.descent - fm.ascent) + padV * 2f
            val left = (width - boxW) / 2f
            val top = barH + 28f * scaleFactor
            val hookBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((hookAlpha * 245).roundToInt(), 255, 107, 74)
            }
            canvas.drawRoundRect(RectF(left, top, left + boxW, top + boxH), boxH / 2f, boxH / 2f, hookBg)
            canvas.drawText(cleanHook, left + padH, top + padV - fm.ascent, hookPaint)
        } else {
            // Subtle shot indicator badge after hook fades
            val badgeText = "SHOT ${shot.index} · ${motion.label}"
            val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 18f * scaleFactor
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                color = Color.parseColor("#38E1C6")
            }
            val bPadH = 12f * scaleFactor
            val bPadV = 7f * scaleFactor
            val bMargin = 22f * scaleFactor
            val bWidth = badgePaint.measureText(badgeText) + bPadH * 2f
            val bFm = badgePaint.fontMetrics
            val bHeight = (bFm.descent - bFm.ascent) + bPadV * 2f
            val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(175, 11, 13, 18) }
            canvas.drawRoundRect(
                RectF(bMargin, barH + bMargin, bMargin + bWidth, barH + bMargin + bHeight),
                10f * scaleFactor,
                10f * scaleFactor,
                badgeBg,
            )
            canvas.drawText(badgeText, bMargin + bPadH, barH + bMargin + bPadV - bFm.ascent, badgePaint)
        }

        // Active caption with springy pop-in entrance
        val captionText = activeCaption?.text?.takeIf { it.isNotBlank() }
            ?: shot.voiceover.takeIf { it.isNotBlank() }
        if (!captionText.isNullOrBlank()) {
            val isHighlight = activeCaption?.highlight == true || motion == ShotCameraMotion.COMEDY_SHAKE
            val popT = (captionAgeMs.toFloat() / 190f).coerceIn(0f, 1f)
            val popScale = 0.86f + 0.14f * (1f - (1f - popT) * (1f - popT) * (1f - popT)) +
                if (popT < 0.7f) sin(popT * PI).toFloat() * 0.05f else 0f
            canvas.save()
            val pivotY = when (captionPosition) {
                CaptionPosition.TOP -> height * 0.16f
                CaptionPosition.CENTER -> height * 0.5f
                CaptionPosition.BOTTOM -> height * 0.80f
            }
            canvas.scale(popScale, popScale, width / 2f, pivotY)
            drawCaption(
                canvas = canvas,
                width = width,
                height = height,
                scaleFactor = scaleFactor,
                text = captionText,
                style = captionStyle,
                position = captionPosition,
                highlight = isHighlight,
            )
            canvas.restore()
        }

        // Optional watermark
        if (watermarkText.isNotBlank()) {
            val wmAlpha = (watermarkOpacity.coerceIn(0.15f, 1f) * 255).roundToInt()
            val wmPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 22f * scaleFactor
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                color = Color.argb(wmAlpha, 245, 247, 250)
            }
            val padH = 14f * scaleFactor
            val padV = 7f * scaleFactor
            val margin = 24f * scaleFactor
            val display = TextUtils.ellipsize(watermarkText, wmPaint, width * 0.45f, TextUtils.TruncateAt.END).toString()
            val tw = wmPaint.measureText(display)
            val fm = wmPaint.fontMetrics
            val boxW = tw + padH * 2f
            val boxH = (fm.descent - fm.ascent) + padV * 2f
            val left = when (watermarkPosition) {
                WatermarkPosition.TOP_LEFT, WatermarkPosition.BOTTOM_LEFT -> margin
                WatermarkPosition.TOP_RIGHT, WatermarkPosition.BOTTOM_RIGHT -> width - boxW - margin
            }
            val top = when (watermarkPosition) {
                WatermarkPosition.TOP_LEFT, WatermarkPosition.TOP_RIGHT -> margin
                WatermarkPosition.BOTTOM_LEFT, WatermarkPosition.BOTTOM_RIGHT -> height - boxH - margin
            }
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb((wmAlpha * 0.45f).roundToInt(), 10, 12, 18) }
            canvas.drawRoundRect(RectF(left, top, left + boxW, top + boxH), 8f * scaleFactor, 8f * scaleFactor, bg)
            canvas.drawText(display, left + padH, top + padV - fm.ascent, wmPaint)
        }
    }

    private fun drawCaption(
        canvas: Canvas,
        width: Int,
        height: Int,
        scaleFactor: Float,
        text: String,
        style: CaptionStyle,
        position: CaptionPosition,
        highlight: Boolean,
    ) {
        val displayText = if (style == CaptionStyle.BOLD_POP) text.uppercase() else text
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = (if (style == CaptionStyle.BOLD_POP) 34f else 30f) * scaleFactor
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            color = when {
                style == CaptionStyle.BOLD_POP && highlight -> Color.parseColor("#0B0D12")
                style == CaptionStyle.NEON && highlight -> Color.parseColor("#38E1C6")
                style == CaptionStyle.CINEMA -> Color.parseColor("#F6E9D7")
                else -> Color.WHITE
            }
        }
        val maxTextWidth = (width * 0.82f).roundToInt().coerceAtLeast(100)
        val layout = StaticLayout.Builder.obtain(displayText, 0, displayText.length, textPaint, maxTextWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(4f * scaleFactor, 1.05f)
            .setMaxLines(3)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()

        val padH = 22f * scaleFactor
        val padV = 12f * scaleFactor
        val actualW = (0 until layout.lineCount).maxOfOrNull { layout.getLineWidth(it) } ?: maxTextWidth.toFloat()
        val boxW = actualW + padH * 2f
        val boxH = layout.height + padV * 2f
        val left = (width - boxW) / 2f
        val top = when (position) {
            CaptionPosition.TOP -> height * 0.13f
            CaptionPosition.CENTER -> (height - boxH) / 2f
            CaptionPosition.BOTTOM -> height * 0.84f - boxH
        }
        val rect = RectF(left, top, left + boxW, top + boxH)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = when (style) {
                CaptionStyle.BOLD_POP -> if (highlight) Color.parseColor("#FF6B4A") else Color.argb(210, 10, 12, 18)
                CaptionStyle.CINEMA -> Color.argb(150, 0, 0, 0)
                CaptionStyle.NEON -> Color.argb(200, 11, 29, 32)
                CaptionStyle.MINIMAL -> Color.argb(145, 0, 0, 0)
            }
        }
        val corner = 14f * scaleFactor
        canvas.drawRoundRect(rect, corner, corner, bg)
        if (style == CaptionStyle.NEON) {
            val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = 3f * scaleFactor
                color = if (highlight) Color.parseColor("#38E1C6") else Color.parseColor("#8B7BFF")
            }
            canvas.drawRoundRect(rect, corner, corner, stroke)
        }
        canvas.save()
        canvas.translate((width - maxTextWidth) / 2f, top + padV)
        layout.draw(canvas)
        canvas.restore()
    }
}
