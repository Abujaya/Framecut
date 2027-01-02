package com.example.media

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.util.Locale

data class RenderedVideoEntry(
    val id: String,
    val projectId: String?,
    val title: String,
    val file: File,
    val fileName: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val is3D: Boolean,
    val shareUri: Uri? = null,
)

data class SavedExportRecord(
    val file: File,
    val fileName: String,
    val shareUri: Uri,
    val savedToGallery: Boolean,
    val title: String,
)

/**
 * Persistent lightweight registry of rendered MP4 videos stored in app-private
 * `filesDir/rendered_videos/` so exported videos survive cache cleans and app restarts
 * without requiring a Room database migration.
 */
object RenderedVideoRegistry {
    private const val TAG = "RenderedVideoRegistry"
    private const val PREFS_NAME = "framecut_rendered_videos"
    private const val KEY_PROJECT_MAP = "project_to_export_json"
    private const val KEY_FILE_META = "file_meta_json"
    private const val RENDERED_DIR_NAME = "rendered_videos"
    private const val MIN_VALID_BYTES = 1024L

    fun getRenderedDir(context: Context): File =
        File(context.filesDir, RENDERED_DIR_NAME).apply { mkdirs() }

    /**
     * Registers a completed export for [projectId] (optional for standalone 3D renders).
     * If the exporter wrote into `cacheDir/exports/`, copies the file safely into
     * `filesDir/rendered_videos/` so it persists across cache cleanups and restarts.
     */
    fun register(
        context: Context,
        projectId: String?,
        fileName: String,
        title: String? = null,
        savedToGallery: Boolean = false,
    ): RenderedVideoEntry? = runCatching {
        val cleanName = fileName.trim()
        if (cleanName.isEmpty()) return null

        val renderedDir = getRenderedDir(context)
        var targetFile = File(renderedDir, cleanName)
        if (!targetFile.exists() || targetFile.length() <= MIN_VALID_BYTES) {
            val cacheCandidate = File(File(context.cacheDir, "exports"), cleanName)
            if (cacheCandidate.exists() && cacheCandidate.length() > MIN_VALID_BYTES) {
                cacheCandidate.copyTo(targetFile, overwrite = true)
            }
        }
        if (!targetFile.exists() || targetFile.length() <= MIN_VALID_BYTES) {
            return null
        }

        val resolvedTitle = title?.trim()?.takeIf { it.isNotEmpty() }
            ?: deriveTitleFromFileName(cleanName)

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val fileMeta = JSONObject(prefs.getString(KEY_FILE_META, "{}").orEmpty().ifBlank { "{}" })
        fileMeta.put(
            cleanName,
            JSONObject()
                .put("title", resolvedTitle)
                .put("projectId", projectId.orEmpty())
                .put("savedToGallery", savedToGallery)
                .put("updatedAt", System.currentTimeMillis()),
        )

        val editor = prefs.edit().putString(KEY_FILE_META, fileMeta.toString())

        if (!projectId.isNullOrBlank()) {
            val projectMap = JSONObject(prefs.getString(KEY_PROJECT_MAP, "{}").orEmpty().ifBlank { "{}" })
            projectMap.put(
                projectId,
                JSONObject()
                    .put("fileName", cleanName)
                    .put("title", resolvedTitle)
                    .put("savedToGallery", savedToGallery)
                    .put("updatedAt", System.currentTimeMillis()),
            )
            editor.putString(KEY_PROJECT_MAP, projectMap.toString())
        }
        editor.apply()

        buildEntry(
            context = context,
            file = targetFile,
            projectId = projectId,
            titleOverride = resolvedTitle,
        )
    }.onFailure {
        Log.w(TAG, "Failed to register rendered video $fileName", it)
    }.getOrNull()

    fun getLatestRecordForProject(context: Context, projectId: String): SavedExportRecord? = runCatching {
        if (projectId.isBlank()) return null
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val projectMap = JSONObject(prefs.getString(KEY_PROJECT_MAP, "{}").orEmpty().ifBlank { "{}" })
        val obj = projectMap.optJSONObject(projectId) ?: return null
        val fileName = obj.optString("fileName").trim()
        if (fileName.isEmpty()) return null
        val file = File(getRenderedDir(context), fileName)
        if (!file.exists() || file.length() <= MIN_VALID_BYTES) {
            return null
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        SavedExportRecord(
            file = file,
            fileName = fileName,
            shareUri = uri,
            savedToGallery = obj.optBoolean("savedToGallery", false),
            title = obj.optString("title").ifBlank { deriveTitleFromFileName(fileName) },
        )
    }.getOrNull()

    fun listAllRenderedVideos(context: Context): List<RenderedVideoEntry> = runCatching {
        val dir = getRenderedDir(context)
        val files = dir.listFiles { f ->
            f.isFile && f.length() > MIN_VALID_BYTES && f.extension.equals("mp4", ignoreCase = true)
        }?.sortedByDescending { it.lastModified() } ?: return emptyList()

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val fileMeta = JSONObject(prefs.getString(KEY_FILE_META, "{}").orEmpty().ifBlank { "{}" })

        files.mapNotNull { file ->
            val meta = fileMeta.optJSONObject(file.name)
            val title = meta?.optString("title")?.takeIf { it.isNotBlank() }
                ?: deriveTitleFromFileName(file.name)
            val projectId = meta?.optString("projectId")?.takeIf { it.isNotBlank() }
            buildEntry(
                context = context,
                file = file,
                projectId = projectId,
                titleOverride = title,
            )
        }
    }.getOrDefault(emptyList())

    fun deleteRenderedVideo(context: Context, entry: RenderedVideoEntry): Boolean = runCatching {
        val renderedDir = getRenderedDir(context).canonicalFile
        val target = entry.file.canonicalFile
        if (!target.path.startsWith(renderedDir.path + File.separator)) {
            Log.w(TAG, "Refusing to delete outside rendered_videos dir: ${target.path}")
            return false
        }
        val deleted = if (target.exists()) target.delete() else true
        if (deleted) {
            removeFileMappings(context, entry.fileName)
        }
        deleted
    }.getOrDefault(false)

    private fun removeFileMappings(context: Context, fileName: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val fileMeta = JSONObject(prefs.getString(KEY_FILE_META, "{}").orEmpty().ifBlank { "{}" })
        fileMeta.remove(fileName)

        val projectMap = JSONObject(prefs.getString(KEY_PROJECT_MAP, "{}").orEmpty().ifBlank { "{}" })
        val keysToRemove = mutableListOf<String>()
        val keys = projectMap.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (projectMap.optJSONObject(k)?.optString("fileName") == fileName) {
                keysToRemove.add(k)
            }
        }
        keysToRemove.forEach { projectMap.remove(it) }

        prefs.edit()
            .putString(KEY_FILE_META, fileMeta.toString())
            .putString(KEY_PROJECT_MAP, projectMap.toString())
            .apply()
    }

    private fun buildEntry(
        context: Context,
        file: File,
        projectId: String?,
        titleOverride: String,
    ): RenderedVideoEntry {
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
        val is3D = file.name.contains("_3d_", ignoreCase = true) ||
            file.name.startsWith("framecut_3d", ignoreCase = true)
        return RenderedVideoEntry(
            id = file.name,
            projectId = projectId,
            title = titleOverride,
            file = file,
            fileName = file.name,
            sizeBytes = file.length(),
            lastModifiedMs = file.lastModified(),
            is3D = is3D,
            shareUri = uri,
        )
    }

    /**
     * Pure JVM helper to turn raw exported MP4 filenames into clean, readable gallery titles.
     */
    fun deriveTitleFromFileName(fileName: String): String {
        val noExt = fileName.substringBeforeLast('.').trim()
        if (noExt.isEmpty()) return "Video FrameCut"
        val cleaned = noExt
            .replace(Regex("^framecut_?", RegexOption.IGNORE_CASE), "")
            .replace(Regex("(?:^|_)[0-9]{8}_[0-9]{6}$"), "")
            .replace(Regex("(?:^|_)[0-9]{10,}$"), "")
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.isEmpty()) return "Video FrameCut"
        return cleaned.split(' ').joinToString(" ") { word ->
            when {
                word.equals("3d", ignoreCase = true) -> "3D"
                word.equals("hd", ignoreCase = true) -> "HD"
                word.equals("ai", ignoreCase = true) -> "AI"
                word.equals("mp4", ignoreCase = true) -> "MP4"
                else -> word.replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(Locale.getDefault()) else ch.toString()
                }
            }
        }
    }
}
