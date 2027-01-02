package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaCodecInfo
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.example.model.CaptionCue
import com.example.model.CaptionPosition
import com.example.model.CaptionStyle
import com.example.model.ClipTransition
import com.example.model.FilterPreset
import com.example.model.VideoProject
import com.example.model.WatermarkPosition
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToInt

private const val TAG = "Media3BurnInExporter"
private const val FADE_MS = 650L
private const val TRANSITION_MS = 380L

@OptIn(UnstableApi::class)
object Media3BurnInExporter {

    suspend fun exportBurnInMp4(
        context: Context,
        project: VideoProject,
        onProgress: (Float) -> Unit,
    ): ExportOutcome = withContext(Dispatchers.Main) {
        val clips = project.effectiveClips
        if (clips.isEmpty()) {
            return@withContext ExportOutcome.Error("No video clips attached to this project.")
        }

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeBase = project.title.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "framecut" }
        val fileName = "${safeBase}_${project.exportQuality.id.lowercase()}_${System.currentTimeMillis()}.mp4"
        val outFile = File(exportDir, fileName)

        // Compute even target dimensions matching aspect ratio & quality tier
        val (targetWidth, targetHeight) = computeTargetDimensions(
            ratio = project.aspectRatio.ratio,
            shortDim = project.exportQuality.shortDim,
        )

        val speed = project.playbackSpeed.coerceIn(0.5f, 2.0f)
        val rawSequenceDurationMs = clips.sumOf { it.trimmedDurationMs }.coerceAtLeast(1_000L)
        val finalDurationMs = (rawSequenceDurationMs / speed).toLong().coerceAtLeast(500L)

        // Compute clip boundaries in final (speed-adjusted) output timeline for Fade-Black transitions
        val clipBoundariesMs = mutableListOf<Long>()
        if (project.clipTransition == ClipTransition.FADE_BLACK && clips.size > 1) {
            var cursor = 0L
            for (i in 0 until clips.lastIndex) {
                cursor += (clips[i].trimmedDurationMs / speed).toLong()
                clipBoundariesMs.add(cursor)
            }
        }

        // Build shared video effects list
        val videoEffects = mutableListOf<Effect>()

        if (project.filterPreset == FilterPreset.NOIR) {
            videoEffects.add(RgbFilter.createGrayscaleFilter())
        } else {
            val contrastAdj = (project.contrast - 1f).coerceIn(-0.75f, 0.75f)
            if (abs(contrastAdj) > 0.02f) {
                videoEffects.add(Contrast(contrastAdj))
            }
            val satAdj = ((project.saturation - 1f) * 100f).coerceIn(-100f, 100f)
            if (abs(satAdj) > 2f) {
                videoEffects.add(HslAdjustment.Builder().adjustSaturation(satAdj).build())
            }
        }

        val presentationLayout = if (project.fillFrame) {
            Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
        } else {
            Presentation.LAYOUT_SCALE_TO_FIT
        }
        videoEffects.add(Presentation.createForWidthAndHeight(targetWidth, targetHeight, presentationLayout))

        if (abs(speed - 1f) > 0.02f) {
            videoEffects.add(SpeedChangeEffect(speed))
        }

        // Dynamic overlay handles color tint, brightness wash, fades, transitions, captions, and watermark
        val hasCaptions = project.captions.isNotEmpty()
        val hasTint = project.filterPreset.tintAlpha > 0.02f && project.filterPreset != FilterPreset.NOIR
        val hasWatermark = project.watermarkText.isNotBlank()
        val hasFade = project.fadeIn || project.fadeOut || clipBoundariesMs.isNotEmpty()
        val hasBrightness = abs(project.brightness) > 0.02f

        if (hasCaptions || hasTint || hasWatermark || hasFade || hasBrightness) {
            val overlay = DynamicCompositionOverlay(
                canvasWidth = targetWidth,
                canvasHeight = targetHeight,
                captions = project.captions,
                captionStyle = project.captionStyle,
                captionPosition = project.captionPosition,
                tintColorArgb = if (hasTint) colorToArgb(project.filterPreset.tintColor, project.filterPreset.tintAlpha) else 0,
                brightnessOffset = project.brightness,
                totalDurationMs = finalDurationMs,
                fadeIn = project.fadeIn,
                fadeOut = project.fadeOut,
                clipBoundariesMs = clipBoundariesMs,
                watermarkText = project.watermarkText.trim(),
                watermarkPosition = project.watermarkPosition,
                watermarkOpacity = project.watermarkOpacity,
                speed = speed,
            )
            videoEffects.add(OverlayEffect(ImmutableList.of<TextureOverlay>(overlay)))
        }

        // Build per-clip audio processors (speed + volume + fades)
        val clipAudioProcessors = buildList<AudioProcessor> {
            if (abs(speed - 1f) > 0.02f) {
                add(SonicAudioProcessor().apply { setSpeed(speed) })
            }
            if (!project.isMuted && (abs(project.volume - 1f) > 0.02f || project.fadeIn || project.fadeOut)) {
                add(
                    GainFadeAudioProcessor(
                        gain = project.volume,
                        totalDurationMs = finalDurationMs,
                        fadeInMs = if (project.fadeIn) FADE_MS else 0L,
                        fadeOutMs = if (project.fadeOut) FADE_MS else 0L,
                    )
                )
            }
        }

        val editedItems = clips.map { clip ->
            val mediaItem = MediaItem.Builder()
                .setUri(clip.uri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(clip.trimStartMs.coerceAtLeast(0L))
                        .setEndPositionMs(clip.trimEndMs.coerceAtLeast(clip.trimStartMs + 500L))
                        .build()
                )
                .build()
            EditedMediaItem.Builder(mediaItem)
                .setRemoveAudio(project.isMuted)
                .setEffects(Effects(clipAudioProcessors, videoEffects))
                .build()
        }

        val sequences = mutableListOf<EditedMediaItemSequence>()
        val mainSequence = EditedMediaItemSequence(editedItems)
        sequences.add(mainSequence)

        // Optional AI Voiceover track (WAV)
        val voiceoverFile = project.voiceoverPath?.let { File(it) }?.takeIf { it.exists() }
        val voiceoverDurationMs = if (voiceoverFile != null && project.voiceoverVolume > 0.01f) {
            val voUri = Uri.fromFile(voiceoverFile)
            val voRawDur = withContext(Dispatchers.IO) {
                VideoMediaHelper.getAudioDurationMs(context, voUri)
            }
            val clippedVoDur = voRawDur.coerceAtMost(finalDurationMs).coerceAtLeast(500L)
            val voItem = MediaItem.Builder()
                .setUri(voUri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(0L)
                        .setEndPositionMs(clippedVoDur)
                        .build()
                )
                .build()
            val voProcessors = if (abs(project.voiceoverVolume - 1f) > 0.02f) {
                listOf<AudioProcessor>(GainFadeAudioProcessor(gain = project.voiceoverVolume))
            } else {
                emptyList()
            }
            val editedVo = EditedMediaItem.Builder(voItem)
                .setRemoveVideo(true)
                .setEffects(Effects(voProcessors, emptyList()))
                .build()
            sequences.add(EditedMediaItemSequence(listOf(editedVo)))
            clippedVoDur
        } else {
            0L
        }

        // Optional Background Music (BGM) track (repeated to match video length + auto-ducked during voiceover)
        val bgmUriString = project.bgmUri?.takeIf { it.isNotBlank() }
        if (bgmUriString != null && project.bgmVolume > 0.01f) {
            val bgmUri = Uri.parse(bgmUriString)
            val bgmRawDur = withContext(Dispatchers.IO) {
                VideoMediaHelper.getAudioDurationMs(context, bgmUri)
            }.coerceAtLeast(500L)
            val bgmItems = mutableListOf<EditedMediaItem>()
            var remainingMs = finalDurationMs
            var offsetMs = 0L
            while (remainingMs > 200L) {
                val segDur = remainingMs.coerceAtMost(bgmRawDur)
                val bgmItem = MediaItem.Builder()
                    .setUri(bgmUri)
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(0L)
                            .setEndPositionMs(segDur)
                            .build()
                    )
                    .build()
                val segFadeIn = if (offsetMs == 0L) 500L else 0L
                val segFadeOut = if (remainingMs <= bgmRawDur) 800L else 0L
                val segDuckEnd = if (project.autoDuckBgm && voiceoverDurationMs > offsetMs) {
                    (voiceoverDurationMs - offsetMs).coerceAtMost(segDur)
                } else {
                    0L
                }
                val bgmProcessors = listOf<AudioProcessor>(
                    GainFadeAudioProcessor(
                        gain = project.bgmVolume,
                        totalDurationMs = segDur,
                        fadeInMs = segFadeIn,
                        fadeOutMs = segFadeOut,
                        duckEndMs = segDuckEnd,
                        duckFactor = 0.28f,
                    )
                )
                bgmItems.add(
                    EditedMediaItem.Builder(bgmItem)
                        .setRemoveVideo(true)
                        .setEffects(Effects(bgmProcessors, emptyList()))
                        .build()
                )
                offsetMs += segDur
                remainingMs -= segDur
            }
            if (bgmItems.isNotEmpty()) {
                sequences.add(EditedMediaItemSequence(bgmItems))
            }
        }

        val composition = Composition.Builder(ImmutableList.copyOf(sequences)).build()

        // Encoder settings matching chosen quality tier (720p / 1080p)
        val encoderSettings = VideoEncoderSettings.Builder()
            .setBitrate(project.exportQuality.bitrateBps)
            .setBitrateMode(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
            .build()
        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(encoderSettings)
            .setEnableFallback(true)
            .build()

        var finished = false
        val result = suspendCancellableCoroutine<ExportOutcome> { continuation ->
            val transformer = Transformer.Builder(context)
                .setEncoderFactory(encoderFactory)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        finished = true
                        if (continuation.isActive) {
                            val shareUri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                outFile,
                            )
                            continuation.resume(
                                ExportOutcome.VideoSaved(
                                    shareUri = shareUri,
                                    savedToGallery = false,
                                    fileName = fileName,
                                )
                            )
                        }
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException,
                    ) {
                        finished = true
                        Log.e(TAG, "Media3 Transformer export failed", exportException)
                        runCatching { outFile.delete() }
                        if (continuation.isActive) {
                            continuation.resume(
                                ExportOutcome.Error(
                                    exportException.localizedMessage
                                        ?: "Export gagal. Coba klip atau pengaturan lain."
                                )
                            )
                        }
                    }
                })
                .build()

            transformer.start(composition, outFile.absolutePath)

            continuation.invokeOnCancellation {
                if (!finished) {
                    finished = true
                    runCatching { transformer.cancel() }
                    runCatching { outFile.delete() }
                }
            }

            // Poll progress cooperatively via Handler on Main looper
            val handler = android.os.Handler(android.os.Looper.getMainLooper())
            val holder = ProgressHolder()
            val progressRunnable = object : Runnable {
                override fun run() {
                    if (!finished && continuation.isActive) {
                        val state = transformer.getProgress(holder)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onProgress((holder.progress / 100f).coerceIn(0.02f, 0.98f))
                        }
                        handler.postDelayed(this, 180L)
                    }
                }
            }
            handler.postDelayed(progressRunnable, 150L)
        }

        if (result is ExportOutcome.VideoSaved) {
            val savedToGallery = withContext(Dispatchers.IO) {
                VideoMediaHelper.saveFileToGallery(context, outFile, fileName)
            }
            onProgress(1f)
            result.copy(savedToGallery = savedToGallery)
        } else {
            result
        }
    }

    private fun computeTargetDimensions(ratio: Float, shortDim: Int): Pair<Int, Int> {
        val safeShort = (shortDim / 2) * 2
        return if (ratio >= 1f) {
            val h = safeShort
            val w = (((h * ratio).roundToInt() + 1) / 2) * 2
            w to h
        } else {
            val w = safeShort
            val h = (((w / ratio).roundToInt() + 1) / 2) * 2
            w to h
        }
    }

    private fun colorToArgb(color: androidx.compose.ui.graphics.Color, alphaOverride: Float): Int {
        val a = (alphaOverride.coerceIn(0f, 1f) * 255).roundToInt()
        val r = (color.red * 255).roundToInt()
        val g = (color.green * 255).roundToInt()
        val b = (color.blue * 255).roundToInt()
        return Color.argb(a, r, g, b)
    }

    private class DynamicCompositionOverlay(
        private val canvasWidth: Int,
        private val canvasHeight: Int,
        private val captions: List<CaptionCue>,
        private val captionStyle: CaptionStyle,
        private val captionPosition: CaptionPosition,
        private val tintColorArgb: Int,
        private val brightnessOffset: Float,
        private val totalDurationMs: Long,
        private val fadeIn: Boolean,
        private val fadeOut: Boolean,
        private val clipBoundariesMs: List<Long>,
        private val watermarkText: String,
        private val watermarkPosition: WatermarkPosition,
        private val watermarkOpacity: Float,
        private val speed: Float = 1f,
    ) : BitmapOverlay() {

        private val bitmap: Bitmap = Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
        private val canvas = Canvas(bitmap)
        private var lastRenderedKey: String = "__init__"
        private val scaleFactor: Float = minOf(canvasWidth, canvasHeight) / 720f

        override fun getBitmap(presentationTimeUs: Long): Bitmap {
            val timeMs = presentationTimeUs / 1000L
            val activeCue = captions.firstOrNull { cue ->
                val scaledStart = (cue.startMs / speed).toLong()
                val scaledEnd = (cue.endMs / speed).toLong().coerceAtLeast(scaledStart + 100L)
                timeMs in scaledStart..scaledEnd
            }
            val blackAlpha = computeBlackOverlayAlpha(timeMs)
            val blackBucket = (blackAlpha * 20).roundToInt()
            val key = buildString {
                append(activeCue?.id ?: "__empty__")
                append('|')
                append(activeCue?.text.orEmpty())
                append('|')
                append(activeCue?.highlight ?: false)
                append('|')
                append(blackBucket)
                append('|')
                append(watermarkText)
                append('|')
                append(watermarkPosition.id)
                append('|')
                append((watermarkOpacity * 20).roundToInt())
            }
            if (key == lastRenderedKey) {
                return bitmap
            }
            lastRenderedKey = key

            bitmap.eraseColor(Color.TRANSPARENT)

            if (tintColorArgb != 0) {
                canvas.drawColor(tintColorArgb)
            }
            if (abs(brightnessOffset) > 0.02f) {
                val wash = if (brightnessOffset > 0f) {
                    Color.argb((brightnessOffset * 110).roundToInt().coerceIn(0, 60), 255, 255, 255)
                } else {
                    Color.argb((-brightnessOffset * 160).roundToInt().coerceIn(0, 95), 0, 0, 0)
                }
                canvas.drawColor(wash)
            }

            if (activeCue != null) {
                drawCaptionCue(canvas, activeCue)
            }

            if (watermarkText.isNotBlank()) {
                drawWatermark(canvas)
            }

            if (blackAlpha > 0.01f) {
                val a = (blackAlpha.coerceIn(0f, 1f) * 255).roundToInt()
                canvas.drawColor(Color.argb(a, 0, 0, 0))
            }
            return bitmap
        }

        private fun computeBlackOverlayAlpha(timeMs: Long): Float {
            var alpha = 0f
            if (fadeIn && timeMs < FADE_MS) {
                alpha = maxOf(alpha, 1f - (timeMs.toFloat() / FADE_MS.toFloat()).coerceIn(0f, 1f))
            }
            if (fadeOut && totalDurationMs > FADE_MS && timeMs > totalDurationMs - FADE_MS) {
                val remain = (totalDurationMs - timeMs).coerceAtLeast(0L)
                alpha = maxOf(alpha, 1f - (remain.toFloat() / FADE_MS.toFloat()).coerceIn(0f, 1f))
            }
            for (boundary in clipBoundariesMs) {
                val dist = abs(timeMs - boundary)
                if (dist < TRANSITION_MS) {
                    val t = 1f - (dist.toFloat() / TRANSITION_MS.toFloat()).coerceIn(0f, 1f)
                    alpha = maxOf(alpha, t)
                }
            }
            return alpha
        }

        private fun drawCaptionCue(c: Canvas, cue: CaptionCue) {
            val text = if (captionStyle == CaptionStyle.BOLD_POP) cue.text.uppercase() else cue.text
            val maxTextWidth = (canvasWidth * 0.84f).roundToInt()

            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = when (captionStyle) {
                    CaptionStyle.BOLD_POP -> 40f * scaleFactor
                    CaptionStyle.CINEMA -> 34f * scaleFactor
                    CaptionStyle.NEON -> 36f * scaleFactor
                    CaptionStyle.MINIMAL -> 30f * scaleFactor
                }
                typeface = Typeface.create(
                    Typeface.SANS_SERIF,
                    if (captionStyle == CaptionStyle.MINIMAL) Typeface.NORMAL else Typeface.BOLD,
                )
                color = when (captionStyle) {
                    CaptionStyle.BOLD_POP -> if (cue.highlight) Color.parseColor("#0E1014") else Color.parseColor("#F2F4F8")
                    CaptionStyle.CINEMA -> Color.parseColor("#F6E9D7")
                    CaptionStyle.NEON -> if (cue.highlight) Color.parseColor("#38E1C6") else Color.parseColor("#F2F4F8")
                    CaptionStyle.MINIMAL -> Color.parseColor("#F2F4F8")
                }
            }

            val layout = StaticLayout.Builder
                .obtain(text, 0, text.length, textPaint, maxTextWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setIncludePad(false)
                .build()

            val boxPadH = 26f * scaleFactor
            val boxPadV = 14f * scaleFactor
            val actualTextWidth = (0 until layout.lineCount)
                .maxOfOrNull { layout.getLineWidth(it) }
                ?: maxTextWidth.toFloat()
            val boxWidth = actualTextWidth + boxPadH * 2f
            val boxHeight = layout.height + boxPadV * 2f
            val left = (canvasWidth - boxWidth) / 2f
            val top = when (captionPosition) {
                CaptionPosition.TOP -> canvasHeight * 0.11f
                CaptionPosition.CENTER -> (canvasHeight - boxHeight) / 2f
                CaptionPosition.BOTTOM -> canvasHeight * 0.84f - boxHeight
            }
            val rect = RectF(left, top, left + boxWidth, top + boxHeight)

            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = when (captionStyle) {
                    CaptionStyle.BOLD_POP -> if (cue.highlight) Color.parseColor("#FF6B4A") else Color.argb(205, 10, 12, 18)
                    CaptionStyle.CINEMA -> Color.argb(145, 0, 0, 0)
                    CaptionStyle.NEON -> Color.argb(195, 11, 29, 32)
                    CaptionStyle.MINIMAL -> Color.argb(140, 0, 0, 0)
                }
            }
            val corner = (if (captionStyle == CaptionStyle.MINIMAL) 12f else 18f) * scaleFactor
            c.drawRoundRect(rect, corner, corner, bgPaint)

            if (captionStyle == CaptionStyle.NEON) {
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 4f * scaleFactor
                    color = if (cue.highlight) Color.parseColor("#38E1C6") else Color.parseColor("#8B7BFF")
                }
                c.drawRoundRect(rect, corner, corner, strokePaint)
            }

            c.save()
            val textOffsetX = (canvasWidth - maxTextWidth) / 2f
            c.translate(textOffsetX, top + boxPadV)
            layout.draw(c)
            c.restore()
        }

        private fun drawWatermark(c: Canvas) {
            val alphaInt = (watermarkOpacity.coerceIn(0.15f, 1f) * 255).roundToInt()
            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 24f * scaleFactor
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                color = Color.argb(alphaInt, 245, 247, 250)
            }
            val padH = 16f * scaleFactor
            val padV = 8f * scaleFactor
            val margin = 28f * scaleFactor
            val maxTextWidth = (canvasWidth - margin * 2f - padH * 2f).coerceAtLeast(80f * scaleFactor)
            val displayText = TextUtils.ellipsize(
                watermarkText,
                textPaint,
                maxTextWidth,
                TextUtils.TruncateAt.END,
            ).toString()
            val textW = textPaint.measureText(displayText)
            val fm = textPaint.fontMetrics
            val textH = fm.descent - fm.ascent
            val boxW = (textW + padH * 2f).coerceAtMost(canvasWidth - margin * 2f)
            val boxH = textH + padV * 2f

            val left = when (watermarkPosition) {
                WatermarkPosition.TOP_LEFT, WatermarkPosition.BOTTOM_LEFT -> margin
                WatermarkPosition.TOP_RIGHT, WatermarkPosition.BOTTOM_RIGHT -> canvasWidth - boxW - margin
            }
            val top = when (watermarkPosition) {
                WatermarkPosition.TOP_LEFT, WatermarkPosition.TOP_RIGHT -> margin
                WatermarkPosition.BOTTOM_LEFT, WatermarkPosition.BOTTOM_RIGHT -> canvasHeight - boxH - margin
            }
            val rect = RectF(left, top, left + boxW, top + boxH)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.argb((alphaInt * 0.45f).roundToInt(), 10, 12, 18)
            }
            c.drawRoundRect(rect, 10f * scaleFactor, 10f * scaleFactor, bgPaint)
            c.drawText(displayText, left + padH, top + padV - fm.ascent, textPaint)
        }
    }
}
