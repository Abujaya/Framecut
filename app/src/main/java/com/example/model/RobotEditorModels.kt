package com.example.model

import android.net.Uri
import java.util.UUID

enum class RobotMaterialType {
    PHOTO,
    VIDEO,
}

data class RobotMaterial(
    val id: String = UUID.randomUUID().toString(),
    val uri: Uri,
    val type: RobotMaterialType,
    val displayName: String,
)

enum class RobotEngineMode(
    val id: String,
    val label: String,
    val subtitle: String,
) {
    AUTO("AUTO", "Otomatis", "Foto, video, atau teks jadi MP4"),
    ANIMATION_3D("ANIMATION_3D", "Animasi 3D", "Dunia 3D Three.js interaktif");

    companion object {
        fun fromId(id: String?): RobotEngineMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: AUTO
    }
}

sealed interface RobotWorkState {
    data object Idle : RobotWorkState

    data class Working(
        val progress: Float,
        val stepLabel: String,
        val stepIndex: Int,
        val totalSteps: Int,
        val detail: String = "",
    ) : RobotWorkState

    data class Done(
        val projectId: String,
        val title: String,
        val summary: String,
        val exportUri: Uri?,
        val fileName: String,
        val savedToGallery: Boolean,
        val pipelineLabel: String,
        val qualityScore: Float? = null,
        val exportError: String? = null,
        val usedPrompt: String = "",
    ) : RobotWorkState

    data class Error(
        val message: String,
    ) : RobotWorkState
}

/**
 * Pure JVM helper describing which real editing engine the Robot will run
 * based on the user's attached materials and chosen mode.
 */
fun determineRobotPipelineLabel(
    photoCount: Int,
    videoCount: Int,
    mode: RobotEngineMode,
): String = when {
    mode == RobotEngineMode.ANIMATION_3D -> "Animasi 3D WebGL"
    videoCount > 0 -> if (videoCount == 1) "Edit Video AI + MP4" else "Gabung $videoCount Video AI + MP4"
    photoCount > 0 -> "Film $photoCount Foto + Narasi MP4"
    else -> "Video Otomatis dari Teks"
}

/**
 * Pure JVM helper to detect whether a user prompt explicitly requests voiceover/narration.
 */
fun promptRequestsNarration(prompt: String): Boolean {
    val lower = prompt.lowercase()
    return listOf("narasi", "suara", "voice", "ngomong", "bicara", "cerita", "dubbing", "tts").any {
        lower.contains(it)
    }
}
