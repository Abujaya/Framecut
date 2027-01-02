package com.example.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.FileProvider
import com.example.model.VideoProject
import com.example.model.buildEditPlanText
import com.example.model.buildSrtContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

private const val TAG = "VideoMediaHelper"
private const val EXPORT_DIR_NAME = "exports"
private const val THUMBS_DIR_NAME = "thumbnails"
private const val VOICEOVER_DIR_NAME = "voiceovers"
private const val MAX_AI_FRAME_DIMENSION = 512
private const val MAX_THUMB_DIMENSION = 180
private const val MAX_PROJECT_THUMB_DIMENSION = 360

data class ExtractedVideoMetadata(
    val title: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
)

sealed interface ExportOutcome {
    data class VideoSaved(val shareUri: Uri, val savedToGallery: Boolean, val fileName: String) : ExportOutcome
    data class Error(val message: String) : ExportOutcome
}

object VideoMediaHelper {

    fun tryTakePersistablePermission(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    suspend fun extractMetadata(context: Context, uri: Uri): ExtractedVideoMetadata =
        withContext(Dispatchers.IO) {
            val title = queryDisplayName(context, uri)
                ?.substringBeforeLast('.')
                ?.takeIf { it.isNotBlank() }
                ?: "Studio Clip"

            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val durationMs = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()
                    ?.coerceAtLeast(1_000L)
                    ?: 15_000L
                val rawWidth = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull()
                    ?: 1080
                val rawHeight = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull()
                    ?: 1920
                val rotation = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                    ?.toIntOrNull()
                    ?: 0
                val swapped = rotation == 90 || rotation == 270
                ExtractedVideoMetadata(
                    title = title,
                    durationMs = durationMs,
                    width = if (swapped) rawHeight else rawWidth,
                    height = if (swapped) rawWidth else rawHeight,
                )
            } catch (e: Exception) {
                Log.w(TAG, "Unable to extract full metadata for $uri", e)
                ExtractedVideoMetadata(
                    title = title,
                    durationMs = 15_000L,
                    width = 1080,
                    height = 1920,
                )
            } finally {
                runCatching { retriever.release() }
            }
        }

    suspend fun createAndCacheProjectThumbnail(
        context: Context,
        projectId: String,
        videoUri: String,
    ): String? = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, THUMBS_DIR_NAME).apply { mkdirs() }
        val outFile = File(dir, "$projectId.jpg")
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, Uri.parse(videoUri))
            val durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(1_000L)
                ?: 2_000L
            val targetUs = (durationMs.coerceAtMost(4_000L) * 250L)
            val raw = retriever.getFrameAtTime(targetUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return@withContext null
            val scaled = scaleBitmapDown(raw, MAX_PROJECT_THUMB_DIMENSION)
            outFile.outputStream().use { stream ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, stream)
            }
            if (scaled !== raw) raw.recycle()
            if (!scaled.isRecycled) scaled.recycle()
            outFile.absolutePath
        } catch (e: Exception) {
            Log.w(TAG, "Thumbnail generation failed for $projectId", e)
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun saveAudioBytesAsWavFile(
        context: Context,
        projectId: String,
        audioBytes: ByteArray,
        mimeType: String,
    ): String = withContext(Dispatchers.IO) {
        require(audioBytes.isNotEmpty()) { "Audio stream from AI TTS is empty." }
        val dir = File(context.filesDir, VOICEOVER_DIR_NAME).apply { mkdirs() }
        val file = File(dir, "vo_${projectId}_${System.currentTimeMillis()}.wav")
        val finalBytes = if (isWavContainer(audioBytes)) {
            audioBytes
        } else {
            val sampleRate = parseSampleRateFromMimeType(mimeType)
            wrapPcmInWav(audioBytes, sampleRate = sampleRate, channels = 1, bitsPerSample = 16)
        }
        file.writeBytes(finalBytes)
        file.absolutePath
    }

    suspend fun savePcmAsWavFile(
        context: Context,
        projectId: String,
        pcmBytes: ByteArray,
        sampleRate: Int = 24_000,
        channels: Int = 1,
        bitsPerSample: Int = 16,
    ): String = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, VOICEOVER_DIR_NAME).apply { mkdirs() }
        val file = File(dir, "vo_${projectId}_${System.currentTimeMillis()}.wav")
        val wavBytes = wrapPcmInWav(pcmBytes, sampleRate, channels, bitsPerSample)
        file.writeBytes(wavBytes)
        file.absolutePath
    }

    internal fun isWavContainer(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        return bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'A'.code.toByte() &&
            bytes[10] == 'V'.code.toByte() &&
            bytes[11] == 'E'.code.toByte()
    }

    internal fun parseSampleRateFromMimeType(mimeType: String?, defaultRate: Int = 24_000): Int {
        if (mimeType.isNullOrBlank()) return defaultRate
        val match = Regex("rate\\s*=\\s*(\\d+)", RegexOption.IGNORE_CASE).find(mimeType)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(8_000, 48_000) ?: defaultRate
    }

    private fun wrapPcmInWav(
        pcmData: ByteArray,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int,
    ): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        val dataSize = pcmData.size
        val totalSize = 36 + dataSize
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(totalSize)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1.toShort())
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort(blockAlign)
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataSize)
        val out = ByteArrayOutputStream(44 + dataSize)
        out.write(header.array())
        out.write(pcmData)
        return out.toByteArray()
    }

    suspend fun extractFilmstripThumbnails(
        context: Context,
        uriString: String,
        frameCount: Int = 10,
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        val uri = Uri.parse(uriString)
        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<Bitmap>()
        try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(1_000L)
                ?: 10_000L
            val safeCount = frameCount.coerceIn(2, 16)
            for (i in 0 until safeCount) {
                val timeUs = ((durationMs * 1000L) * i / safeCount.coerceAtLeast(1))
                    .coerceAtLeast(0L)
                val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (raw != null) {
                    val scaled = scaleBitmapDown(raw, MAX_THUMB_DIMENSION)
                    if (scaled !== raw) raw.recycle()
                    frames.add(scaled)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Filmstrip extraction failed", e)
        } finally {
            runCatching { retriever.release() }
        }
        frames
    }

    suspend fun extractAiKeyframes(
        context: Context,
        uriString: String,
        trimStartMs: Long,
        trimEndMs: Long,
        maxFrames: Int = 5,
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        val uri = Uri.parse(uriString)
        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<Bitmap>()
        try {
            retriever.setDataSource(context, uri)
            val totalDurationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(1_000L)
                ?: 10_000L
            val start = trimStartMs.coerceIn(0L, totalDurationMs)
            val end = trimEndMs.coerceIn(start + 500L, totalDurationMs.coerceAtLeast(start + 500L))
            val span = (end - start).coerceAtLeast(500L)
            val count = maxFrames.coerceIn(1, 6)
            for (i in 0 until count) {
                val fraction = if (count == 1) 0.5f else i.toFloat() / (count - 1).toFloat()
                val timeMs = start + (span * fraction).toLong()
                try {
                    val raw = retriever.getFrameAtTime(
                        timeMs * 1000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    )
                    if (raw != null) {
                        val safe = ensureSoftwareArgbBitmap(scaleBitmapDown(raw, MAX_AI_FRAME_DIMENSION), raw)
                        frames.add(safe)
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Skipping AI keyframe at ${timeMs}ms", e)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "AI keyframe extraction failed", e)
        } finally {
            runCatching { retriever.release() }
        }
        frames
    }

    suspend fun exportTrimmedVideoLossless(
        context: Context,
        project: VideoProject,
        selectedClipIndex: Int = 0,
        onProgress: (Float) -> Unit,
    ): ExportOutcome = withContext(Dispatchers.IO) {
        val activeClip = project.effectiveClips.getOrNull(selectedClipIndex)
            ?: project.effectiveClips.firstOrNull()
        val sourceUriString = activeClip?.uri ?: project.videoUri
            ?: return@withContext ExportOutcome.Error("No video clip is attached to this project.")
        val sourceUri = Uri.parse(sourceUriString)
        val exportDir = File(context.cacheDir, EXPORT_DIR_NAME).apply { mkdirs() }
        val safeBase = project.title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "framecut" }
        val fileName = "${safeBase}_${System.currentTimeMillis()}.mp4"
        val outFile = File(exportDir, fileName)

        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            onProgress(0.08f)
            extractor.setDataSource(context, sourceUri, null)

            val trackCount = extractor.trackCount
            if (trackCount <= 0) {
                return@withContext ExportOutcome.Error("Unsupported video container format.")
            }

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val indexMap = mutableMapOf<Int, Int>()
            var maxBufferSize = 1024 * 1024
            var rotationDegrees = 0

            val retriever = MediaMetadataRetriever()
            runCatching {
                retriever.setDataSource(context, sourceUri)
                rotationDegrees = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                    ?.toIntOrNull() ?: 0
            }
            runCatching { retriever.release() }
            if (rotationDegrees != 0) {
                muxer.setOrientationHint(rotationDegrees)
            }

            for (i in 0 until trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                val includeVideo = mime.startsWith("video/")
                val includeAudio = mime.startsWith("audio/") && !project.isMuted
                if (includeVideo || includeAudio) {
                    extractor.selectTrack(i)
                    val dstIndex = muxer.addTrack(format)
                    indexMap[i] = dstIndex
                    if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        val size = format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
                        if (size > maxBufferSize) maxBufferSize = size
                    }
                }
            }

            if (indexMap.isEmpty()) {
                return@withContext ExportOutcome.Error("No compatible video or audio tracks found.")
            }

            muxer.start()
            val clipStart = activeClip?.trimStartMs ?: project.trimStartMs
            val clipEnd = activeClip?.trimEndMs ?: project.trimEndMs
            val startUs = clipStart.coerceAtLeast(0L) * 1000L
            val endUs = clipEnd.coerceAtLeast(clipStart + 500L) * 1000L
            val spanUs = (endUs - startUs).coerceAtLeast(500_000L)

            if (startUs > 0L) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            }

            val buffer = ByteBuffer.allocate(maxBufferSize)
            val bufferInfo = MediaCodec.BufferInfo()
            var baseTimeUs = -1L

            while (true) {
                currentCoroutineContext().ensureActive()
                bufferInfo.offset = 0
                bufferInfo.size = extractor.readSampleData(buffer, 0)
                if (bufferInfo.size < 0) break

                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs > endUs) break

                if (sampleTimeUs >= 0L) {
                    if (baseTimeUs < 0L) baseTimeUs = sampleTimeUs
                    bufferInfo.presentationTimeUs = (sampleTimeUs - baseTimeUs).coerceAtLeast(0L)
                    val sampleFlags = extractor.sampleFlags
                    var codecFlags = 0
                    if (sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
                        codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
                    }
                    if (sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME != 0) {
                        codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
                    }
                    bufferInfo.flags = codecFlags
                    val trackIndex = extractor.sampleTrackIndex
                    val dstTrack = indexMap[trackIndex]
                    if (dstTrack != null) {
                        muxer.writeSampleData(dstTrack, buffer, bufferInfo)
                    }
                    val progress = 0.1f + 0.78f * ((sampleTimeUs - startUs).toFloat() / spanUs.toFloat()).coerceIn(0f, 1f)
                    onProgress(progress)
                }
                extractor.advance()
            }

            muxer.stop()
            muxer.release()
            muxer = null

            val savedToGallery = saveFileToGallery(context, outFile, fileName)
            onProgress(1f)

            val shareUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile,
            )
            ExportOutcome.VideoSaved(shareUri = shareUri, savedToGallery = savedToGallery, fileName = fileName)
        } catch (e: Exception) {
            Log.e(TAG, "Trim export failed", e)
            runCatching { outFile.delete() }
            ExportOutcome.Error(e.localizedMessage ?: "Export failed. Try a different clip or trim range.")
        } finally {
            runCatching { extractor.release() }
            runCatching { muxer?.release() }
        }
    }

    fun saveFileToGallery(context: Context, file: File, fileName: String): Boolean =
        saveVideoFileWithMimeToGallery(context, file, fileName, "video/mp4")

    fun saveVideoFileWithMimeToGallery(
        context: Context,
        file: File,
        fileName: String,
        mimeType: String,
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val resolver = context.contentResolver
        var insertedUri: Uri? = null
        return runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, mimeType)
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/FrameCut")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return false
            insertedUri = uri
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(file).use { input -> input.copyTo(out) }
            } ?: run {
                runCatching { resolver.delete(uri, null, null) }
                return false
            }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        }.getOrElse {
            insertedUri?.let { uri -> runCatching { resolver.delete(uri, null, null) } }
            Log.w(TAG, "Could not copy video ($mimeType) to MediaStore", it)
            false
        }
    }

    fun saveSrtToDownloads(context: Context, project: VideoProject): String? {
        val srt = buildSrtContent(project.captions)
        if (srt.isBlank()) return null
        val safeBase = project.title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "captions" }
        val fileName = "${safeBase}_${System.currentTimeMillis()}.srt"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val resolver = context.contentResolver
        var insertedUri: Uri? = null
        return runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/x-subrip")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/FrameCut")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
            insertedUri = uri
            resolver.openOutputStream(uri)?.use { out ->
                out.write(srt.toByteArray(Charsets.UTF_8))
            } ?: run {
                runCatching { resolver.delete(uri, null, null) }
                return null
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            "Downloads/FrameCut/$fileName"
        }.getOrElse {
            insertedUri?.let { uri -> runCatching { resolver.delete(uri, null, null) } }
            Log.w(TAG, "Could not save SRT to Downloads", it)
            null
        }
    }

    fun saveVoiceoverToDownloads(context: Context, wavPath: String, title: String): String? {
        val file = File(wavPath)
        if (!file.exists()) return null
        val safeBase = title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "voiceover" }
        val fileName = "${safeBase}_voiceover_${System.currentTimeMillis()}.wav"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val resolver = context.contentResolver
        var insertedUri: Uri? = null
        return runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "audio/wav")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/FrameCut")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
            insertedUri = uri
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(file).use { input -> input.copyTo(out) }
            } ?: run {
                runCatching { resolver.delete(uri, null, null) }
                return null
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            "Downloads/FrameCut/$fileName"
        }.getOrElse {
            insertedUri?.let { uri -> runCatching { resolver.delete(uri, null, null) } }
            Log.w(TAG, "Could not save WAV to Downloads", it)
            null
        }
    }

    fun extractAudioDisplayName(context: Context, uri: Uri): String {
        return queryDisplayName(context, uri)
            ?.substringBeforeLast('.')
            ?.takeIf { it.isNotBlank() }
            ?: "Background Music"
    }

    fun getAudioDurationMs(context: Context, uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(500L)
                ?: 10_000L
        } catch (_: Exception) {
            10_000L
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun shareSrtFile(context: Context, project: VideoProject): Boolean {
        val srt = buildSrtContent(project.captions)
        if (srt.isBlank()) return false
        return runCatching {
            val exportDir = File(context.cacheDir, EXPORT_DIR_NAME).apply { mkdirs() }
            val safeBase = project.title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "captions" }
            val file = File(exportDir, "${safeBase}.srt")
            file.writeText(srt)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/x-subrip"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "${project.title} Subtitles (.srt)")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share SRT Subtitles"))
            true
        }.getOrDefault(false)
    }

    fun shareVoiceoverWav(context: Context, wavPath: String, title: String): Boolean {
        val file = File(wavPath)
        if (!file.exists()) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "audio/wav"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "$title AI Voiceover")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Voiceover (.wav)"))
            true
        }.getOrDefault(false)
    }

    fun shareEditPlanText(context: Context, project: VideoProject) {
        val text = buildEditPlanText(project)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "FrameCut Edit Plan: ${project.title}")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Share AI Edit Plan"))
    }

    fun shareVideoUri(context: Context, shareUri: Uri, title: String, mimeType: String = "video/mp4") {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Video"))
    }

    fun openVideoExternal(context: Context, shareUri: Uri, mimeType: String = "video/mp4"): Boolean {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(shareUri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(Intent.createChooser(intent, "Putar Video"))
            true
        }.getOrDefault(false)
    }

    suspend fun saveShotIllustrationBitmap(
        context: Context,
        projectId: String,
        shotIndex: Int,
        bitmap: Bitmap,
    ): String = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "shot_images/$projectId").apply { mkdirs() }
        val file = File(dir, "shot_${shotIndex}_${System.currentTimeMillis()}.jpg")
        file.outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        file.absolutePath
    }

    internal fun computeInSampleSize(srcWidth: Int, srcHeight: Int, maxDimension: Int): Int {
        if (srcWidth <= 0 || srcHeight <= 0 || maxDimension <= 0) return 1
        var inSampleSize = 1
        var largest = maxOf(srcWidth, srcHeight)
        while (largest / inSampleSize > maxDimension * 1.5f) {
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }

    fun decodeSampledBitmapFromFile(path: String, maxDimension: Int): Bitmap? {
        return runCatching {
            val file = File(path)
            if (!file.exists()) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = BitmapFactory.decodeFile(path, opts) ?: return null
            val scaled = scaleBitmapDown(raw, maxDimension)
            if (scaled !== raw && !raw.isRecycled) raw.recycle()
            scaled
        }.getOrNull()
    }

    fun decodeSampledBitmapFromUri(context: Context, uri: Uri, maxDimension: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return null
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            } ?: return null
            val scaled = scaleBitmapDown(raw, maxDimension)
            if (scaled !== raw && !raw.isRecycled) raw.recycle()
            scaled
        }.getOrNull()
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull()
    }

    private fun scaleBitmapDown(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDimension && h <= maxDimension) return bitmap
        val ratio = if (w >= h) {
            maxDimension.toFloat() / w.toFloat()
        } else {
            maxDimension.toFloat() / h.toFloat()
        }
        val targetW = (w * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (h * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun ensureSoftwareArgbBitmap(scaled: Bitmap, original: Bitmap): Bitmap {
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && scaled.config == Bitmap.Config.HARDWARE) {
            scaled.copy(Bitmap.Config.ARGB_8888, false)
        } else if (scaled.config != Bitmap.Config.ARGB_8888) {
            scaled.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            scaled
        }
        if (result == null) {
            if (scaled !== original && !scaled.isRecycled) scaled.recycle()
            if (!original.isRecycled) return original
            throw IllegalStateException("Unable to copy keyframe bitmap.")
        }
        if (scaled !== result && !scaled.isRecycled) scaled.recycle()
        if (original !== result && original !== scaled && !original.isRecycled) original.recycle()
        return result
    }
}
