package com.example.data

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.model.AiCutSuggestion
import com.example.model.AiLanguage
import com.example.model.AspectRatioPreset
import com.example.model.CaptionCue
import com.example.model.CaptionPosition
import com.example.model.CaptionStyle
import com.example.model.FilterPreset
import com.example.model.StoryboardShot
import com.example.model.VideoProject
import com.example.model.WatermarkPosition
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

@Keep
@IgnoreExtraProperties
data class CloudProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val aspectRatio: String = AspectRatioPreset.PORTRAIT_9_16.id,
    val filterPreset: String = FilterPreset.ORIGINAL.id,
    val brightness: Double = 0.0,
    val contrast: Double = 1.0,
    val saturation: Double = 1.0,
    val playbackSpeed: Double = 1.0,
    val durationMs: Long = 15_000L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 15_000L,
    val captionStyle: String = CaptionStyle.BOLD_POP.id,
    val captionPosition: String = CaptionPosition.BOTTOM.id,
    val watermarkText: String = "",
    val watermarkPosition: String = WatermarkPosition.TOP_RIGHT.id,
    val watermarkOpacity: Double = 0.85,
    val musicMood: String = "",
    val aiLanguage: String = AiLanguage.INDONESIAN.code,
    val aiSummary: String = "",
    val aiHook: String = "",
    val voiceoverScript: String = "",
    val templateBackdropResName: String = "city",
    val captions: List<Map<String, Any>> = emptyList(),
    val aiCutSuggestions: List<Map<String, Any>> = emptyList(),
    val storyboardShots: List<Map<String, Any>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toLocalVideoProject(): VideoProject {
        val safeDur = durationMs.coerceIn(1_000L, 86_400_000L)
        val safeStart = trimStartMs.coerceIn(0L, safeDur)
        val safeEnd = trimEndMs.coerceIn(safeStart, safeDur)
        val parsedCaptions = captions.mapNotNull { map ->
            val text = (map["text"] as? String)?.trim().orEmpty()
            if (text.isEmpty()) return@mapNotNull null
            CaptionCue(
                id = (map["id"] as? String)?.takeIf(String::isNotBlank) ?: UUID.randomUUID().toString(),
                startMs = (map["startMs"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                endMs = (map["endMs"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 2_500L,
                text = text,
                highlight = (map["highlight"] as? Boolean) ?: false,
            )
        }
        val parsedCuts = aiCutSuggestions.mapNotNull { map ->
            val label = (map["label"] as? String)?.trim().orEmpty()
            if (label.isEmpty()) return@mapNotNull null
            AiCutSuggestion(
                id = (map["id"] as? String)?.takeIf(String::isNotBlank) ?: UUID.randomUUID().toString(),
                label = label,
                startMs = (map["startMs"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                endMs = (map["endMs"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 3_000L,
                reason = (map["reason"] as? String).orEmpty(),
                energyScore = (map["energyScore"] as? Number)?.toInt()?.coerceIn(1, 10) ?: 8,
            )
        }
        val parsedShots = storyboardShots.mapIndexedNotNull { idx, map ->
            val title = (map["title"] as? String)?.trim().orEmpty()
            if (title.isEmpty()) return@mapIndexedNotNull null
            StoryboardShot(
                index = (map["index"] as? Number)?.toInt() ?: (idx + 1),
                title = title,
                startMs = (map["startMs"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                endMs = (map["endMs"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 4_000L,
                cameraCue = (map["cameraCue"] as? String).orEmpty(),
                visualDirection = (map["visualDirection"] as? String).orEmpty(),
                voiceover = (map["voiceover"] as? String).orEmpty(),
            )
        }
        return VideoProject(
            id = id.ifBlank { UUID.randomUUID().toString() },
            title = title.ifBlank { "Cloud Project" },
            templateBackdropResName = templateBackdropResName.ifBlank { "city" },
            durationMs = safeDur,
            trimStartMs = safeStart,
            trimEndMs = safeEnd,
            aspectRatio = AspectRatioPreset.fromId(aspectRatio),
            filterPreset = FilterPreset.fromId(filterPreset),
            brightness = brightness.toFloat().coerceIn(-0.25f, 0.25f),
            contrast = contrast.toFloat().coerceIn(0.7f, 1.5f),
            saturation = saturation.toFloat().coerceIn(0f, 1.7f),
            playbackSpeed = playbackSpeed.toFloat().coerceIn(0.5f, 2.0f),
            captionStyle = CaptionStyle.fromId(captionStyle),
            captionPosition = CaptionPosition.fromId(captionPosition),
            watermarkText = watermarkText.take(40),
            watermarkPosition = WatermarkPosition.fromId(watermarkPosition),
            watermarkOpacity = watermarkOpacity.toFloat().coerceIn(0.2f, 1.0f),
            musicMood = musicMood,
            aiLanguage = AiLanguage.fromCode(aiLanguage),
            aiSummary = aiSummary,
            aiHook = aiHook,
            voiceoverScript = voiceoverScript,
            captions = parsedCaptions,
            aiCutSuggestions = parsedCuts,
            storyboardShots = parsedShots,
            updatedAt = updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
        )
    }
}

private fun VideoProject.toFirestoreMutableFields(): Map<String, Any> {
    val safeDuration = durationMs.coerceIn(0L, 86_400_000L)
    val safeTrimStart = trimStartMs.coerceIn(0L, safeDuration)
    val safeTrimEnd = trimEndMs.coerceIn(safeTrimStart, safeDuration)
    val safeTitle = title.trim().ifBlank { "Untitled Project" }.take(120)

    val captionMaps = captions.take(100).map { cue ->
        mapOf<String, Any>(
            "id" to cue.id,
            "startMs" to cue.startMs.coerceAtLeast(0L),
            "endMs" to cue.endMs.coerceAtLeast(cue.startMs),
            "text" to cue.text.take(240),
            "highlight" to cue.highlight,
        )
    }
    val cutMaps = aiCutSuggestions.take(50).map { cut ->
        mapOf<String, Any>(
            "id" to cut.id,
            "label" to cut.label.take(80),
            "startMs" to cut.startMs.coerceAtLeast(0L),
            "endMs" to cut.endMs.coerceAtLeast(cut.startMs),
            "reason" to cut.reason.take(300),
            "energyScore" to cut.energyScore.coerceIn(1, 10),
        )
    }
    val shotMaps = storyboardShots.take(50).map { shot ->
        mapOf<String, Any>(
            "index" to shot.index,
            "title" to shot.title.take(120),
            "startMs" to shot.startMs.coerceAtLeast(0L),
            "endMs" to shot.endMs.coerceAtLeast(shot.startMs),
            "cameraCue" to shot.cameraCue.take(240),
            "visualDirection" to shot.visualDirection.take(400),
            "voiceover" to shot.voiceover.take(400),
        )
    }

    return mapOf(
        "title" to safeTitle,
        "aspectRatio" to aspectRatio.id,
        "filterPreset" to filterPreset.id,
        "brightness" to brightness.toDouble().coerceIn(-0.5, 0.5),
        "contrast" to contrast.toDouble().coerceIn(0.5, 2.0),
        "saturation" to saturation.toDouble().coerceIn(0.0, 2.0),
        "playbackSpeed" to playbackSpeed.toDouble().coerceIn(0.25, 3.0),
        "durationMs" to safeDuration,
        "trimStartMs" to safeTrimStart,
        "trimEndMs" to safeTrimEnd,
        "captionStyle" to captionStyle.id,
        "captionPosition" to captionPosition.id,
        "watermarkText" to watermarkText.take(80),
        "watermarkPosition" to watermarkPosition.id,
        "watermarkOpacity" to watermarkOpacity.toDouble().coerceIn(0.1, 1.0),
        "musicMood" to musicMood.take(200),
        "aiLanguage" to aiLanguage.code,
        "aiSummary" to aiSummary.take(1000),
        "aiHook" to aiHook.take(400),
        "voiceoverScript" to voiceoverScript.take(4000),
        "templateBackdropResName" to (templateBackdropResName ?: "city").take(40),
        "captions" to captionMaps,
        "aiCutSuggestions" to cutMaps,
        "storyboardShots" to shotMaps,
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

class CloudProjectRepository(private val db: FirebaseFirestore?) {
    constructor(context: Context) : this(
        runCatching {
            if (FirebaseApp.getApps(context.applicationContext).isNotEmpty()) {
                FirebaseFirestore.getInstance(
                    context.applicationContext.getString(R.string.firestore_database_id)
                )
            } else {
                null
            }
        }.getOrNull()
    )

    private val auth = runCatching { Firebase.auth }.getOrNull()

    private fun requireUserId(): String {
        return auth?.currentUser?.uid?.takeIf(String::isNotBlank)
            ?: throw IllegalStateException("Silakan masuk dengan Google terlebih dahulu untuk Cloud Sync.")
    }

    private fun requireDb(): FirebaseFirestore {
        return db ?: throw IllegalStateException(
            "Konfigurasi Firebase belum tersedia. Tambahkan google-services.json lalu build ulang aplikasi."
        )
    }

    private fun sanitizeDocId(rawId: String): String {
        val cleaned = rawId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
        return cleaned.ifBlank { UUID.randomUUID().toString() }
    }

    fun observeCloudProjects(): Flow<List<CloudProject>> = flow {
        val uid = requireUserId()
        val firestore = requireDb()
        val path = "users/$uid/projects"
        emitAll(
            firestore.collection("users").document(uid).collection("projects")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertProject(project: VideoProject): Result<Unit> {
        val uidSnapshot = auth?.currentUser?.uid ?: "unauthenticated"
        val docId = sanitizeDocId(project.id)
        val docPath = "users/$uidSnapshot/projects/$docId"
        return try {
            val uid = requireUserId()
            val ref = requireDb().collection("users").document(uid).collection("projects").document(docId)
            val existing = ref.get().await()
            val fields = project.toFirestoreMutableFields()
            if (existing.exists()) {
                ref.update(fields).await()
            } else {
                val createPayload = fields.toMutableMap().apply {
                    put("userId", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                }
                ref.set(createPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        val uidSnapshot = auth?.currentUser?.uid ?: "unauthenticated"
        val docId = sanitizeDocId(projectId)
        val docPath = "users/$uidSnapshot/projects/$docId"
        return try {
            val uid = requireUserId()
            requireDb().collection("users").document(uid).collection("projects").document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
