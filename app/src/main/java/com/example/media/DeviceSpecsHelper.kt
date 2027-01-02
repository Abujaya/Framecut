package com.example.media

import android.app.ActivityManager
import android.content.Context
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import android.os.Environment
import android.os.StatFs
import com.example.BuildConfig
import java.io.File
import java.util.Locale

enum class DeviceReadinessTier(val label: String, val summary: String) {
    OPTIMAL(
        label = "Optimal Studio",
        summary = "HP siap render 1080p/4K, multi-layer & animasi 3D lancar.",
    ),
    READY_HD(
        label = "Siap HD 720p–1080p",
        summary = "Nyaman untuk Auto-Produce 1 Prompt & export MP4 harian.",
    ),
    LIGHT_MODE(
        label = "Mode Ringan",
        summary = "Gunakan 720p & bersihkan cache rutin agar export tidak force close.",
    ),
}

data class DeviceVideoSpecs(
    val deviceModel: String,
    val androidVersionLabel: String,
    val apiLevel: Int,
    val primaryAbi: String,
    val is64Bit: Boolean,
    val totalRamBytes: Long,
    val freeStorageBytes: Long,
    val hasHardwareAvcEncoder: Boolean,
    val hasHardwareHevcEncoder: Boolean,
    val glEsVersion: String,
    val readinessTier: DeviceReadinessTier,
    val appVersion: String,
    val tempCacheBytes: Long,
    val savedMediaBytes: Long,
)

object DeviceSpecsHelper {

    fun inspect(context: Context): DeviceVideoSpecs {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamBytes = memInfo.totalMem.coerceAtLeast(0L)

        val freeStorageBytes = runCatching {
            val path = context.filesDir ?: Environment.getDataDirectory()
            val stat = StatFs(path.absolutePath)
            stat.availableBytes.coerceAtLeast(0L)
        }.getOrDefault(0L)

        val abis = Build.SUPPORTED_ABIS.orEmpty()
        val primaryAbi = abis.firstOrNull().orEmpty().ifBlank { "unknown" }
        val is64Bit = abis.any { it.contains("64") }

        val hasHwAvc = hasHardwareEncoder(MediaFormat.MIMETYPE_VIDEO_AVC)
        val hasHwHevc = hasHardwareEncoder(MediaFormat.MIMETYPE_VIDEO_HEVC)

        val glEsVersion = runCatching {
            val config = am?.deviceConfigurationInfo
            val raw = config?.reqGlEsVersion ?: 0
            if (raw > 0) {
                val major = (raw and 0xFFFF0000.toInt()) ushr 16
                val minor = raw and 0x0000FFFF
                "$major.$minor"
            } else {
                "3.0"
            }
        }.getOrDefault("3.0")

        val tier = computeReadinessTier(
            totalRamBytes = totalRamBytes,
            freeStorageBytes = freeStorageBytes,
            apiLevel = Build.VERSION.SDK_INT,
            is64Bit = is64Bit,
        )

        val tempCacheBytes = directorySizeBytes(context.cacheDir)
        val savedMediaBytes = directorySizeBytes(File(context.filesDir, "rendered_videos")) +
            directorySizeBytes(File(context.filesDir, "shot_images")) +
            directorySizeBytes(File(context.filesDir, "voiceovers"))

        val modelName = listOf(Build.MANUFACTURER, Build.MODEL)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }

        return DeviceVideoSpecs(
            deviceModel = modelName.ifBlank { "Android Device" },
            androidVersionLabel = "Android ${Build.VERSION.RELEASE ?: Build.VERSION.SDK_INT}",
            apiLevel = Build.VERSION.SDK_INT,
            primaryAbi = primaryAbi,
            is64Bit = is64Bit,
            totalRamBytes = totalRamBytes,
            freeStorageBytes = freeStorageBytes,
            hasHardwareAvcEncoder = hasHwAvc,
            hasHardwareHevcEncoder = hasHwHevc,
            glEsVersion = glEsVersion,
            readinessTier = tier,
            appVersion = BuildConfig.VERSION_NAME,
            tempCacheBytes = tempCacheBytes,
            savedMediaBytes = savedMediaBytes,
        )
    }

    /**
     * Safely removes temporary cache files inside cacheDir while preserving
     * saved rendered MP4s, storyboard shot artwork, and voiceovers under filesDir.
     */
    fun clearTemporaryCache(context: Context): Long {
        val before = directorySizeBytes(context.cacheDir)
        deleteDirectoryChildren(context.cacheDir)
        val after = directorySizeBytes(context.cacheDir)
        return (before - after).coerceAtLeast(0L)
    }

    internal fun computeReadinessTier(
        totalRamBytes: Long,
        freeStorageBytes: Long,
        apiLevel: Int,
        is64Bit: Boolean,
    ): DeviceReadinessTier {
        val gb = 1024L * 1024L * 1024L
        val ramGb = totalRamBytes.toDouble() / gb
        val storageGb = freeStorageBytes.toDouble() / gb
        return when {
            is64Bit && apiLevel >= Build.VERSION_CODES.O && ramGb >= 7.0 && storageGb >= 4.0 ->
                DeviceReadinessTier.OPTIMAL
            ramGb >= 5.0 && storageGb >= 1.5 && apiLevel >= Build.VERSION_CODES.N ->
                DeviceReadinessTier.READY_HD
            else -> DeviceReadinessTier.LIGHT_MODE
        }
    }

    internal fun formatStorageBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            safe >= gb -> String.format(Locale.US, "%.1f GB", safe / gb)
            safe >= mb -> String.format(Locale.US, "%.1f MB", safe / mb)
            safe >= kb -> String.format(Locale.US, "%.0f KB", safe / kb)
            else -> "$safe B"
        }
    }

    private fun hasHardwareEncoder(mimeType: String): Boolean = runCatching {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        list.codecInfos.any { info ->
            if (!info.isEncoder) return@any false
            val supportsMime = info.supportedTypes.any { it.equals(mimeType, ignoreCase = true) }
            if (!supportsMime) return@any false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                info.isHardwareAccelerated
            } else {
                val lower = info.name.lowercase(Locale.US)
                !lower.startsWith("omx.google.") && !lower.startsWith("c2.android.")
            }
        }
    }.getOrDefault(false)

    private fun directorySizeBytes(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return runCatching {
            dir.walkTopDown()
                .filter { it.isFile }
                .sumOf { it.length() }
        }.getOrDefault(0L)
    }

    private fun deleteDirectoryChildren(dir: File?) {
        if (dir == null || !dir.exists() || !dir.isDirectory) return
        dir.listFiles()?.forEach { child ->
            runCatching { child.deleteRecursively() }
        }
    }
}
