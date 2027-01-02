package com.example.model

import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

enum class AppTab {
    STUDIO,
    DIRECTOR,
    PROJECTS,
}

enum class EditorTool(val label: String) {
    CLIPS("Klip"),
    TRIM("Potong"),
    AI("Robot AI"),
    CAPTIONS("Subtitle"),
    COLOR("Warna"),
    SPEED("Kecepatan"),
    CANVAS("Kanvas"),
}

enum class AiLanguage(
    val code: String,
    val label: String,
    val shortLabel: String,
    val instructionName: String,
) {
    INDONESIAN("id-ID", "Bahasa Indonesia", "ID", "Indonesian (Bahasa Indonesia)"),
    ENGLISH("en-US", "English", "EN", "English");

    companion object {
        fun fromCode(code: String?): AiLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: INDONESIAN
    }
}

enum class AiVoice(
    val voiceName: String,
    val label: String,
    val mood: String,
) {
    KORE("Kore", "Kore", "Hangat & jelas"),
    PUCK("Puck", "Puck", "Energik"),
    CHARON("Charon", "Charon", "Sinematik dalam"),
    ZEPHYR("Zephyr", "Zephyr", "Cerah & santai");

    companion object {
        fun fromName(name: String?): AiVoice =
            entries.firstOrNull { it.voiceName.equals(name, ignoreCase = true) } ?: KORE
    }
}

enum class AspectRatioPreset(
    val id: String,
    val label: String,
    val subtitle: String,
    val ratio: Float,
) {
    PORTRAIT_9_16("9:16", "9:16", "Reels & Shorts", 9f / 16f),
    LANDSCAPE_16_9("16:9", "16:9", "YouTube", 16f / 9f),
    SQUARE_1_1("1:1", "1:1", "Feed Post", 1f),
    VERTICAL_4_5("4:5", "4:5", "Social Portrait", 4f / 5f);

    companion object {
        fun fromId(id: String?): AspectRatioPreset =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: PORTRAIT_9_16
    }
}

enum class FilterPreset(
    val id: String,
    val label: String,
    val defaultBrightness: Float = 0f,
    val defaultContrast: Float = 1f,
    val defaultSaturation: Float = 1f,
    val tintColor: Color = Color.Transparent,
    val tintAlpha: Float = 0f,
    val badgeColor: Color = Color(0xFF4F596E),
) {
    ORIGINAL(
        id = "ORIGINAL",
        label = "Original",
        badgeColor = Color(0xFF5D677D),
    ),
    CINEMATIC(
        id = "CINEMATIC",
        label = "Cinematic",
        defaultBrightness = -0.04f,
        defaultContrast = 1.18f,
        defaultSaturation = 0.88f,
        tintColor = Color(0xFF0E3A47),
        tintAlpha = 0.16f,
        badgeColor = Color(0xFF2B8C9E),
    ),
    WARM_FILM(
        id = "WARM_FILM",
        label = "Warm Film",
        defaultBrightness = 0.03f,
        defaultContrast = 1.08f,
        defaultSaturation = 1.12f,
        tintColor = Color(0xFFFF8C42),
        tintAlpha = 0.14f,
        badgeColor = Color(0xFFE07A3D),
    ),
    TEAL_ORANGE(
        id = "TEAL_ORANGE",
        label = "Teal & Coral",
        defaultBrightness = -0.02f,
        defaultContrast = 1.22f,
        defaultSaturation = 1.18f,
        tintColor = Color(0xFF147A80),
        tintAlpha = 0.18f,
        badgeColor = Color(0xFFFF6B4A),
    ),
    NOIR(
        id = "NOIR",
        label = "Noir B&W",
        defaultBrightness = -0.06f,
        defaultContrast = 1.32f,
        defaultSaturation = 0f,
        tintColor = Color(0xFF10131A),
        tintAlpha = 0.12f,
        badgeColor = Color(0xFF8E96A8),
    ),
    VIVID(
        id = "VIVID",
        label = "Vivid Pop",
        defaultBrightness = 0.05f,
        defaultContrast = 1.14f,
        defaultSaturation = 1.38f,
        tintColor = Color(0xFF38E1C6),
        tintAlpha = 0.08f,
        badgeColor = Color(0xFF38E1C6),
    ),
    VINTAGE(
        id = "VINTAGE",
        label = "35mm Fade",
        defaultBrightness = 0.06f,
        defaultContrast = 0.88f,
        defaultSaturation = 0.72f,
        tintColor = Color(0xFFD6A86E),
        tintAlpha = 0.20f,
        badgeColor = Color(0xFFC99D66),
    ),
    CYBER_NEON(
        id = "CYBER_NEON",
        label = "Cyber Neon",
        defaultBrightness = -0.02f,
        defaultContrast = 1.24f,
        defaultSaturation = 1.32f,
        tintColor = Color(0xFF8B5CF6),
        tintAlpha = 0.16f,
        badgeColor = Color(0xFF9D6BFF),
    ),
    GOLDEN_HOUR(
        id = "GOLDEN_HOUR",
        label = "Golden Hour",
        defaultBrightness = 0.05f,
        defaultContrast = 1.10f,
        defaultSaturation = 1.22f,
        tintColor = Color(0xFFFFB74D),
        tintAlpha = 0.16f,
        badgeColor = Color(0xFFFFB74D),
    ),
    PASTEL_SOFT(
        id = "PASTEL_SOFT",
        label = "Pastel Soft",
        defaultBrightness = 0.07f,
        defaultContrast = 0.92f,
        defaultSaturation = 0.84f,
        tintColor = Color(0xFFF9A8D4),
        tintAlpha = 0.14f,
        badgeColor = Color(0xFFF48FB1),
    ),
    HDR_CRISP(
        id = "HDR_CRISP",
        label = "HDR Crisp",
        defaultBrightness = 0.02f,
        defaultContrast = 1.30f,
        defaultSaturation = 1.28f,
        tintColor = Color(0xFF0EA5E9),
        tintAlpha = 0.06f,
        badgeColor = Color(0xFF38BDF8),
    );

    companion object {
        fun fromId(id: String?): FilterPreset =
            entries.firstOrNull {
                it.id.equals(id, ignoreCase = true) ||
                    it.label.equals(id, ignoreCase = true)
            } ?: ORIGINAL
    }
}

enum class SpeedCurvePreset(
    val id: String,
    val label: String,
    val baseSpeed: Float,
    val subtitle: String,
) {
    NORMAL("NORMAL", "Normal", 1.0f, "Konstan 1.0x"),
    HERO_SLOWMO("HERO_SLOWMO", "Hero Slow", 0.5f, "Dramatis 0.5x"),
    FLASH_IN("FLASH_IN", "Flash In", 1.5f, "Masuk cepat 1.5x"),
    MONTAGE_FAST("MONTAGE_FAST", "Montage", 2.0f, "Tempo tinggi 2.0x"),
    BEAT_BOUNCE("BEAT_BOUNCE", "Beat Sync", 1.25f, "Ritme reels 1.25x");

    companion object {
        fun fromId(id: String?): SpeedCurvePreset =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: NORMAL
    }
}

/**
 * Computes a smooth velocity multiplier for a normalized clip progress [0f..1f].
 */
fun computeSpeedCurveMultiplier(preset: SpeedCurvePreset, progress: Float): Float {
    val t = progress.coerceIn(0f, 1f)
    return when (preset) {
        SpeedCurvePreset.NORMAL -> 1.0f
        SpeedCurvePreset.HERO_SLOWMO -> when {
            t < 0.25f -> 1.2f - (t / 0.25f) * 0.7f
            t > 0.75f -> 0.5f + ((t - 0.75f) / 0.25f) * 0.7f
            else -> 0.5f
        }
        SpeedCurvePreset.FLASH_IN -> if (t < 0.35f) 1.8f - (t / 0.35f) * 0.8f else 1.0f
        SpeedCurvePreset.MONTAGE_FAST -> 1.4f + 0.6f * kotlin.math.sin(t * kotlin.math.PI).toFloat()
        SpeedCurvePreset.BEAT_BOUNCE -> 1.0f + 0.45f * kotlin.math.abs(kotlin.math.sin(t * kotlin.math.PI * 2.0)).toFloat()
    }.coerceIn(0.5f, 2.0f)
}

enum class CaptionStyle(val id: String, val label: String) {
    BOLD_POP("BOLD_POP", "Bold Pop"),
    CINEMA("CINEMA", "Cinema"),
    NEON("NEON", "Neon AI"),
    MINIMAL("MINIMAL", "Minimal");

    companion object {
        fun fromId(id: String?): CaptionStyle =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: BOLD_POP
    }
}

enum class CaptionPosition(val id: String, val label: String) {
    TOP("TOP", "Top"),
    CENTER("CENTER", "Center"),
    BOTTOM("BOTTOM", "Bottom");

    companion object {
        fun fromId(id: String?): CaptionPosition =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: BOTTOM
    }
}

enum class ExportQuality(
    val id: String,
    val label: String,
    val shortDim: Int,
    val bitrateBps: Int,
    val subtitle: String,
) {
    HD_720P("720P", "720p HD", 720, 4_000_000, "Cepat & hemat"),
    FHD_1080P("1080P", "1080p Full HD", 1080, 8_000_000, "Tajam & jernih");

    companion object {
        fun fromId(id: String?): ExportQuality =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: HD_720P
    }
}

enum class ClipTransition(
    val id: String,
    val label: String,
) {
    NONE("NONE", "Hard Cut"),
    FADE_BLACK("FADE_BLACK", "Fade Black");

    companion object {
        fun fromId(id: String?): ClipTransition =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: NONE
    }
}

enum class WatermarkPosition(
    val id: String,
    val label: String,
) {
    TOP_LEFT("TOP_LEFT", "Top Left"),
    TOP_RIGHT("TOP_RIGHT", "Top Right"),
    BOTTOM_LEFT("BOTTOM_LEFT", "Bottom Left"),
    BOTTOM_RIGHT("BOTTOM_RIGHT", "Bottom Right");

    companion object {
        fun fromId(id: String?): WatermarkPosition =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: TOP_RIGHT
    }
}

data class VideoClip(
    val id: String = UUID.randomUUID().toString(),
    val uri: String,
    val title: String,
    val durationMs: Long,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = durationMs,
    val width: Int = 1080,
    val height: Int = 1920,
) {
    val trimmedDurationMs: Long
        get() = (trimEndMs - trimStartMs).coerceAtLeast(500L)
}

data class CaptionCue(
    val id: String = UUID.randomUUID().toString(),
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val highlight: Boolean = false,
)

data class AiCutSuggestion(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val startMs: Long,
    val endMs: Long,
    val reason: String,
    val energyScore: Int = 8,
)

data class StoryboardShot(
    val index: Int,
    val title: String,
    val startMs: Long,
    val endMs: Long,
    val cameraCue: String,
    val visualDirection: String,
    val voiceover: String,
    val imagePath: String? = null,
)

data class DirectorChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false,
)

data class VideoProject(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val videoUri: String? = null,
    val clips: List<VideoClip> = emptyList(),
    val thumbnailPath: String? = null,
    val templateBackdropResName: String? = null,
    val durationMs: Long = 15_000L,
    val width: Int = 1080,
    val height: Int = 1920,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 15_000L,
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.PORTRAIT_9_16,
    val fillFrame: Boolean = true,
    val filterPreset: FilterPreset = FilterPreset.ORIGINAL,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val playbackSpeed: Float = 1f,
    val volume: Float = 1f,
    val isMuted: Boolean = false,
    val fadeIn: Boolean = false,
    val fadeOut: Boolean = false,
    val captionStyle: CaptionStyle = CaptionStyle.BOLD_POP,
    val captionPosition: CaptionPosition = CaptionPosition.BOTTOM,
    val captions: List<CaptionCue> = emptyList(),
    val aiCutSuggestions: List<AiCutSuggestion> = emptyList(),
    val storyboardShots: List<StoryboardShot> = emptyList(),
    val aiSummary: String = "",
    val aiHook: String = "",
    val musicMood: String = "",
    val aiLanguage: AiLanguage = AiLanguage.INDONESIAN,
    val voiceoverPath: String? = null,
    val voiceoverScript: String = "",
    val voiceoverVoice: AiVoice = AiVoice.KORE,
    val voiceoverVolume: Float = 1f,
    val bgmUri: String? = null,
    val bgmTitle: String = "",
    val bgmVolume: Float = 0.35f,
    val autoDuckBgm: Boolean = true,
    val clipTransition: ClipTransition = ClipTransition.NONE,
    val watermarkText: String = "",
    val watermarkPosition: WatermarkPosition = WatermarkPosition.TOP_RIGHT,
    val watermarkOpacity: Float = 0.75f,
    val exportQuality: ExportQuality = ExportQuality.HD_720P,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val effectiveClips: List<VideoClip>
        get() = if (clips.isNotEmpty()) {
            clips
        } else if (!videoUri.isNullOrBlank()) {
            listOf(
                VideoClip(
                    id = "primary_$id",
                    uri = videoUri,
                    title = title,
                    durationMs = durationMs,
                    trimStartMs = trimStartMs,
                    trimEndMs = trimEndMs,
                    width = width,
                    height = height,
                )
            )
        } else {
            emptyList()
        }

    val totalSequenceDurationMs: Long
        get() = if (clips.size > 1) {
            clips.sumOf { it.trimmedDurationMs }.coerceAtLeast(1_000L)
        } else {
            trimmedDurationMs
        }

    val trimmedDurationMs: Long
        get() = (trimEndMs - trimStartMs).coerceAtLeast(0L)

    val hasVideo: Boolean
        get() = !videoUri.isNullOrBlank() || clips.isNotEmpty()
}

data class QuickTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val aspectRatio: AspectRatioPreset,
    val filterPreset: FilterPreset,
    val defaultDurationMs: Long,
    val promptSeed: String,
    val formatTag: String,
    val isCityImage: Boolean,
)

fun formatTimecode(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val totalSeconds = safe / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val centiseconds = (safe % 1000L) / 10L
    return String.format(Locale.US, "%02d:%02d.%02d", minutes, seconds, centiseconds)
}

fun formatDurationShort(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val totalSeconds = (safe + 500L) / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return if (minutes > 0L) {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    } else {
        String.format(Locale.US, "%ds", seconds)
    }
}

fun formatSrtTimestamp(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val hours = safe / 3_600_000L
    val minutes = (safe % 3_600_000L) / 60_000L
    val seconds = (safe % 60_000L) / 1000L
    val millis = safe % 1000L
    return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
}

fun buildSrtContent(captions: List<CaptionCue>): String {
    if (captions.isEmpty()) return ""
    return captions.sortedBy { it.startMs }.mapIndexed { index, cue ->
        val end = cue.endMs.coerceAtLeast(cue.startMs + 500L)
        "${index + 1}\n${formatSrtTimestamp(cue.startMs)} --> ${formatSrtTimestamp(end)}\n${cue.text.trim()}\n"
    }.joinToString("\n")
}

fun buildEditPlanText(project: VideoProject): String = buildString {
    appendLine("FRAMECUT AI EDIT PLAN")
    appendLine("Title: ${project.title}")
    appendLine("Language: ${project.aiLanguage.label}")
    appendLine("Format: ${project.aspectRatio.label} (${project.aspectRatio.subtitle})")
    appendLine("Clips: ${project.effectiveClips.size} | Total: ${formatDurationShort(project.totalSequenceDurationMs)}")
    appendLine("Grade: ${project.filterPreset.label} | Speed: ${project.playbackSpeed}x | Audio: ${if (project.isMuted) "Muted" else "${(project.volume * 100).toInt()}%"}")
    if (project.aiHook.isNotBlank()) {
        appendLine()
        appendLine("HOOK")
        appendLine(project.aiHook)
    }
    if (project.voiceoverScript.isNotBlank()) {
        appendLine()
        appendLine("VOICEOVER (${project.voiceoverVoice.voiceName})")
        appendLine(project.voiceoverScript)
    }
    if (project.aiSummary.isNotBlank()) {
        appendLine()
        appendLine("SUMMARY")
        appendLine(project.aiSummary)
    }
    if (project.musicMood.isNotBlank()) {
        appendLine()
        appendLine("MUSIC MOOD")
        appendLine(project.musicMood)
    }
    if (project.aiCutSuggestions.isNotEmpty()) {
        appendLine()
        appendLine("AI SMART CUTS")
        project.aiCutSuggestions.forEach { cut ->
            appendLine("- [${formatTimecode(cut.startMs)} - ${formatTimecode(cut.endMs)}] ${cut.label}: ${cut.reason}")
        }
    }
    if (project.storyboardShots.isNotEmpty()) {
        appendLine()
        appendLine("STORYBOARD SHOTS")
        project.storyboardShots.forEach { shot ->
            appendLine("${shot.index}. ${shot.title} (${formatTimecode(shot.startMs)}-${formatTimecode(shot.endMs)})")
            appendLine("   Camera: ${shot.cameraCue}")
            appendLine("   Visual: ${shot.visualDirection}")
            if (shot.voiceover.isNotBlank()) appendLine("   VO: \"${shot.voiceover}\"")
        }
    }
    if (project.captions.isNotEmpty()) {
        appendLine()
        appendLine("CAPTIONS")
        project.captions.sortedBy { it.startMs }.forEach { cue ->
            appendLine("[${formatTimecode(cue.startMs)}] ${cue.text}")
        }
    }
}

object ProjectJsonCodec {
    fun encodeClips(clips: List<VideoClip>): String {
        val arr = JSONArray()
        clips.forEach { clip ->
            arr.put(
                JSONObject()
                    .put("id", clip.id)
                    .put("uri", clip.uri)
                    .put("title", clip.title)
                    .put("durationMs", clip.durationMs)
                    .put("trimStartMs", clip.trimStartMs)
                    .put("trimEndMs", clip.trimEndMs)
                    .put("width", clip.width)
                    .put("height", clip.height)
            )
        }
        return arr.toString()
    }

    fun decodeClips(raw: String): List<VideoClip> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx)
                if (obj != null) {
                    val uri = obj.optString("uri").trim()
                    if (uri.isEmpty()) return@mapNotNull null
                    val duration = obj.optLong("durationMs", 15_000L).coerceAtLeast(1_000L)
                    val start = obj.optLong("trimStartMs", 0L).coerceIn(0L, duration - 500L)
                    val end = obj.optLong("trimEndMs", duration).coerceIn(start + 500L, duration)
                    VideoClip(
                        id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                        uri = uri,
                        title = obj.optString("title", "Clip ${idx + 1}"),
                        durationMs = duration,
                        trimStartMs = start,
                        trimEndMs = end,
                        width = obj.optInt("width", 1080),
                        height = obj.optInt("height", 1920),
                    )
                } else {
                    val legacyUri = arr.optString(idx).trim()
                    if (legacyUri.isEmpty()) null else VideoClip(
                        uri = legacyUri,
                        title = "Clip ${idx + 1}",
                        durationMs = 15_000L,
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun encodeCaptions(captions: List<CaptionCue>): String {
        val arr = JSONArray()
        captions.forEach { cue ->
            arr.put(
                JSONObject()
                    .put("id", cue.id)
                    .put("startMs", cue.startMs)
                    .put("endMs", cue.endMs)
                    .put("text", cue.text)
                    .put("highlight", cue.highlight)
            )
        }
        return arr.toString()
    }

    fun decodeCaptions(raw: String): List<CaptionCue> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val text = obj.optString("text").trim()
                if (text.isEmpty()) return@mapNotNull null
                CaptionCue(
                    id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                    startMs = obj.optLong("startMs", 0L).coerceAtLeast(0L),
                    endMs = obj.optLong("endMs", 2_000L).coerceAtLeast(500L),
                    text = text,
                    highlight = obj.optBoolean("highlight", false),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun encodeCuts(cuts: List<AiCutSuggestion>): String {
        val arr = JSONArray()
        cuts.forEach { cut ->
            arr.put(
                JSONObject()
                    .put("id", cut.id)
                    .put("label", cut.label)
                    .put("startMs", cut.startMs)
                    .put("endMs", cut.endMs)
                    .put("reason", cut.reason)
                    .put("energyScore", cut.energyScore)
            )
        }
        return arr.toString()
    }

    fun decodeCuts(raw: String): List<AiCutSuggestion> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                AiCutSuggestion(
                    id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                    label = obj.optString("label", "Highlight"),
                    startMs = obj.optLong("startMs", 0L).coerceAtLeast(0L),
                    endMs = obj.optLong("endMs", 3_000L).coerceAtLeast(500L),
                    reason = obj.optString("reason", ""),
                    energyScore = obj.optInt("energyScore", 8).coerceIn(1, 10),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun encodeShots(shots: List<StoryboardShot>): String {
        val arr = JSONArray()
        shots.forEach { shot ->
            val obj = JSONObject()
                .put("index", shot.index)
                .put("title", shot.title)
                .put("startMs", shot.startMs)
                .put("endMs", shot.endMs)
                .put("cameraCue", shot.cameraCue)
                .put("visualDirection", shot.visualDirection)
                .put("voiceover", shot.voiceover)
            if (!shot.imagePath.isNullOrBlank()) {
                obj.put("imagePath", shot.imagePath)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decodeShots(raw: String): List<StoryboardShot> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val imagePath = obj.optString("imagePath", "").takeIf { it.isNotBlank() }
                StoryboardShot(
                    index = obj.optInt("index", idx + 1),
                    title = obj.optString("title", "Shot ${idx + 1}"),
                    startMs = obj.optLong("startMs", 0L).coerceAtLeast(0L),
                    endMs = obj.optLong("endMs", 3_000L).coerceAtLeast(500L),
                    cameraCue = obj.optString("cameraCue", ""),
                    visualDirection = obj.optString("visualDirection", ""),
                    voiceover = obj.optString("voiceover", ""),
                    imagePath = imagePath,
                )
            }
        }.getOrDefault(emptyList())
    }
}

val StudioQuickTemplates = listOf(
    QuickTemplate(
        id = "tokyo_reel",
        title = "Night Reel Cut",
        subtitle = "Fast neon pacing · 9:16",
        aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
        filterPreset = FilterPreset.TEAL_ORANGE,
        defaultDurationMs = 15_000L,
        promptSeed = "High-energy 15-second night city walking reel with rain reflections, beat-synced jump cuts, and punchy captions.",
        formatTag = "Reel / Short",
        isCityImage = true,
    ),
    QuickTemplate(
        id = "alpine_cinema",
        title = "Travel Film",
        subtitle = "Slow golden grade · 16:9",
        aspectRatio = AspectRatioPreset.LANDSCAPE_16_9,
        filterPreset = FilterPreset.CINEMATIC,
        defaultDurationMs = 30_000L,
        promptSeed = "Atmospheric 30-second golden hour alpine lake travel film with sweeping opening shot, calm pacing, and poetic voiceover.",
        formatTag = "Travel Film",
        isCityImage = false,
    ),
    QuickTemplate(
        id = "product_launch",
        title = "Product Hook",
        subtitle = "Conversion-first ad · 9:16",
        aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
        filterPreset = FilterPreset.VIVID,
        defaultDurationMs = 20_000L,
        promptSeed = "20-second crisp product launch ad that hooks viewers in 2 seconds, showcases 3 core benefits, and closes with a strong CTA.",
        formatTag = "Product Ad",
        isCityImage = true,
    ),
)
