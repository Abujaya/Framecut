package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.model.AiCutSuggestion
import com.example.model.AiLanguage
import com.example.model.AiVoice
import com.example.model.AspectRatioPreset
import com.example.model.CaptionCue
import com.example.model.DirectorChatMessage
import com.example.model.FilterPreset
import com.example.model.StoryboardShot
import com.example.model.VideoProject
import com.example.model.formatTimecode
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "VideoAiService"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val TTS_MODEL_NAME = "gemini-3.1-flash-tts-preview"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val TTS_TIMEOUT_MS = 45_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class SmartCutResult(
    val summary: String,
    val hook: String,
    val cuts: List<AiCutSuggestion>,
)

data class AutoCaptionResult(
    val hook: String,
    val captions: List<CaptionCue>,
)

data class StyleDirectorResult(
    val filterPreset: FilterPreset,
    val brightness: Float,
    val contrast: Float,
    val saturation: Float,
    val playbackSpeed: Float,
    val aspectRatio: AspectRatioPreset,
    val musicMood: String,
    val rationale: String,
)

data class StoryboardBlueprint(
    val title: String,
    val hook: String,
    val summary: String,
    val aspectRatio: AspectRatioPreset,
    val filterPreset: FilterPreset,
    val musicMood: String,
    val durationMs: Long,
    val shots: List<StoryboardShot>,
    val captions: List<CaptionCue>,
)

class VideoAiService {

    private val smartCutSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "One-sentence summary of the video edit strategy"),
            "hook" to Schema.string(description = "Compelling opening hook line for the first 3 seconds"),
            "cuts" to Schema.array(
                description = "Suggested keep/highlight segments ordered chronologically",
                items = Schema.obj(
                    properties = mapOf(
                        "label" to Schema.string(description = "Short segment title such as Hook, Peak Action, or Outro"),
                        "startMs" to Schema.integer(description = "Segment start time in milliseconds"),
                        "endMs" to Schema.integer(description = "Segment end time in milliseconds"),
                        "reason" to Schema.string(description = "Concise editorial reason for keeping this segment"),
                        "energyScore" to Schema.integer(description = "Visual pacing energy score from 1 to 10"),
                    )
                )
            ),
        )
    )

    private val captionSchema = Schema.obj(
        properties = mapOf(
            "hook" to Schema.string(description = "Punchy opening caption hook"),
            "captions" to Schema.array(
                description = "Time-synced subtitle cues spanning the trimmed clip",
                items = Schema.obj(
                    properties = mapOf(
                        "startMs" to Schema.integer(description = "Cue start time in milliseconds"),
                        "endMs" to Schema.integer(description = "Cue end time in milliseconds"),
                        "text" to Schema.string(description = "Short punchy subtitle text (max 9 words)"),
                        "highlight" to Schema.boolean(description = "True if this cue is a key hook or climax line"),
                    )
                )
            ),
        )
    )

    private val styleSchema = Schema.obj(
        properties = mapOf(
            "filterPreset" to Schema.enumeration(
                values = FilterPreset.entries.map { it.id },
                description = "Recommended color grade preset ID"
            ),
            "brightness" to Schema.double(description = "Brightness offset from -0.25 to 0.25"),
            "contrast" to Schema.double(description = "Contrast multiplier from 0.75 to 1.45"),
            "saturation" to Schema.double(description = "Saturation multiplier from 0.0 to 1.6"),
            "playbackSpeed" to Schema.double(description = "Recommended playback speed: 0.5, 0.75, 1.0, 1.25, 1.5, or 2.0"),
            "aspectRatio" to Schema.enumeration(
                values = AspectRatioPreset.entries.map { it.id },
                description = "Best delivery aspect ratio"
            ),
            "musicMood" to Schema.string(description = "Recommended soundtrack genre, BPM range, and vibe"),
            "rationale" to Schema.string(description = "Concise 2-sentence explanation of the grading and pacing choices"),
        )
    )

    private val storyboardSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short compelling video project title (2-5 words)"),
            "hook" to Schema.string(description = "Attention-grabbing opening line for the first 3 seconds"),
            "summary" to Schema.string(description = "Concise creative concept summary"),
            "aspectRatio" to Schema.enumeration(
                values = AspectRatioPreset.entries.map { it.id },
                description = "Target aspect ratio"
            ),
            "filterPreset" to Schema.enumeration(
                values = FilterPreset.entries.map { it.id },
                description = "Recommended color grade preset ID"
            ),
            "musicMood" to Schema.string(description = "Soundtrack mood and tempo cue"),
            "shots" to Schema.array(
                description = "Sequential shot-by-shot storyboard plan",
                items = Schema.obj(
                    properties = mapOf(
                        "index" to Schema.integer(description = "1-based shot number"),
                        "title" to Schema.string(description = "Short shot label"),
                        "startMs" to Schema.integer(description = "Shot start time in milliseconds"),
                        "endMs" to Schema.integer(description = "Shot end time in milliseconds"),
                        "cameraCue" to Schema.string(description = "Camera framing or movement direction"),
                        "visualDirection" to Schema.string(description = "What happens on screen"),
                        "voiceover" to Schema.string(description = "Optional narration or on-screen spoken line"),
                    )
                )
            ),
            "captions" to Schema.array(
                description = "Ready-to-overlay timed captions matching the storyboard",
                items = Schema.obj(
                    properties = mapOf(
                        "startMs" to Schema.integer(description = "Caption start in milliseconds"),
                        "endMs" to Schema.integer(description = "Caption end in milliseconds"),
                        "text" to Schema.string(description = "Punchy subtitle text"),
                        "highlight" to Schema.boolean(description = "Whether to emphasize visually"),
                    )
                )
            ),
        )
    )

    private val primaryChatModel by lazy {
        createTextModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW)
    }

    private val fallbackChatModel by lazy {
        createTextModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL)
    }

    private val primarySmartCutModel by lazy {
        createJsonModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, smartCutSchema, maxTokens = 4096)
    }

    private val fallbackSmartCutModel by lazy {
        createJsonModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, smartCutSchema, maxTokens = 4096)
    }

    private val primaryCaptionModel by lazy {
        createJsonModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, captionSchema, maxTokens = 4096)
    }

    private val fallbackCaptionModel by lazy {
        createJsonModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, captionSchema, maxTokens = 4096)
    }

    private val primaryStyleModel by lazy {
        createJsonModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, styleSchema, maxTokens = 4096)
    }

    private val fallbackStyleModel by lazy {
        createJsonModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, styleSchema, maxTokens = 4096)
    }

    private val primaryStoryboardModel by lazy {
        createJsonModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, storyboardSchema, maxTokens = 8192)
    }

    private val fallbackStoryboardModel by lazy {
        createJsonModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, storyboardSchema, maxTokens = 8192)
    }

    private fun createTextModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You are FrameCut's senior film editor and creative director. " +
                        "Give crisp, practical, high-impact editing direction grounded in real visual cues, pacing, hooks, framing, and sound design."
                )
            }
        )

    private fun createJsonModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        maxTokens: Int,
    ): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = maxTokens
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private suspend fun streamJson(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: Content,
    ): JSONObject {
        val raw = runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        if (raw.isBlank()) {
            throw IllegalStateException("AI returned an empty response.")
        }
        return JSONObject(raw)
    }

    suspend fun analyzeSmartCuts(
        project: VideoProject,
        frames: List<Bitmap>,
        goal: String,
    ): SmartCutResult {
        val prompt = content {
            text(
                "Output language: ${project.aiLanguage.instructionName}.\n" +
                    "Analyze this video edit project and the attached evenly-spaced keyframes from " +
                    "${formatTimecode(project.trimStartMs)} to ${formatTimecode(project.trimEndMs)}.\n" +
                    "Project: \"${project.title}\"\n" +
                    "Total Duration: ${project.durationMs} ms\n" +
                    "Resolution: ${project.width}x${project.height}\n" +
                    "Goal: $goal\n" +
                    "Return 3 to 5 smart cut segments with valid millisecond startMs/endMs inside 0..${project.durationMs}."
            )
            frames.forEachIndexed { idx, bmp ->
                text("Frame ${idx + 1} of ${frames.size}:")
                image(bmp)
            }
        }
        val json = streamJson(primarySmartCutModel, fallbackSmartCutModel, prompt)
        val summary = json.optString("summary", "Smart cut plan generated.")
        val hook = json.optString("hook", "")
        val cutsArray = json.optJSONArray("cuts")
        val maxDur = project.durationMs.coerceAtLeast(1_000L)
        val cuts = buildList {
            if (cutsArray != null) {
                for (i in 0 until cutsArray.length()) {
                    val item = cutsArray.optJSONObject(i) ?: continue
                    val start = item.optLong("startMs", 0L).coerceIn(0L, maxDur - 500L)
                    val end = item.optLong("endMs", start + 3_000L).coerceIn(start + 500L, maxDur)
                    add(
                        AiCutSuggestion(
                            label = item.optString("label", "Cut ${i + 1}"),
                            startMs = start,
                            endMs = end,
                            reason = item.optString("reason", ""),
                            energyScore = item.optInt("energyScore", 8).coerceIn(1, 10),
                        )
                    )
                }
            }
        }.sortedBy { it.startMs }
        return SmartCutResult(summary = summary, hook = hook, cuts = cuts)
    }

    suspend fun generateAutoCaptions(
        project: VideoProject,
        frames: List<Bitmap>,
        tone: String,
    ): AutoCaptionResult {
        val trimSpan = project.trimmedDurationMs.coerceAtLeast(1_000L)
        val prompt = content {
            text(
                "Output language: ${project.aiLanguage.instructionName}. Write every hook and subtitle strictly in ${project.aiLanguage.instructionName}.\n" +
                    "Create punchy, platform-ready video captions synced to this clip.\n" +
                    "Title: \"${project.title}\"\n" +
                    "Active Trim Window: ${project.trimStartMs}ms to ${project.trimEndMs}ms (length ${trimSpan}ms)\n" +
                    "Target Aspect Ratio: ${project.aspectRatio.label}\n" +
                    "Caption Tone: $tone\n" +
                    "Base your visual descriptions on the attached frames so every subtitle matches what appears on screen.\n" +
                    "Return 4 to 7 sequential captions strictly inside ${project.trimStartMs}..${project.trimEndMs} ms."
            )
            frames.forEachIndexed { idx, bmp ->
                text("Keyframe ${idx + 1}:")
                image(bmp)
            }
        }
        val json = streamJson(primaryCaptionModel, fallbackCaptionModel, prompt)
        val hook = json.optString("hook", "")
        val arr = json.optJSONArray("captions")
        val maxDur = project.durationMs.coerceAtLeast(1_000L)
        val captions = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val text = obj.optString("text").trim()
                    if (text.isEmpty()) continue
                    val start = obj.optLong("startMs", project.trimStartMs).coerceIn(0L, maxDur - 500L)
                    val end = obj.optLong("endMs", start + 2_200L).coerceIn(start + 500L, maxDur)
                    add(
                        CaptionCue(
                            startMs = start,
                            endMs = end,
                            text = text,
                            highlight = obj.optBoolean("highlight", i == 0),
                        )
                    )
                }
            }
        }.sortedBy { it.startMs }
        return AutoCaptionResult(hook = hook, captions = captions)
    }

    suspend fun recommendColorAndStyle(
        project: VideoProject,
        frames: List<Bitmap>,
        mood: String,
    ): StyleDirectorResult {
        val prompt = content {
            text(
                "Output language for rationale and musicMood: ${project.aiLanguage.instructionName}.\n" +
                    "Act as a Hollywood colorist and editing director.\n" +
                    "Inspect these video frames and recommend the ideal color grade, exposure tweaks, speed, aspect ratio, and soundtrack mood.\n" +
                    "Project: \"${project.title}\" (${project.width}x${project.height}, ${project.durationMs}ms)\n" +
                    "Desired Mood: $mood"
            )
            frames.forEach { image(it) }
        }
        val json = streamJson(primaryStyleModel, fallbackStyleModel, prompt)
        val allowedSpeeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val rawSpeed = json.optDouble("playbackSpeed", 1.0).toFloat()
        val snappedSpeed = allowedSpeeds.minByOrNull { kotlin.math.abs(it - rawSpeed) } ?: 1.0f
        return StyleDirectorResult(
            filterPreset = FilterPreset.fromId(json.optString("filterPreset")),
            brightness = json.optDouble("brightness", 0.0).toFloat().coerceIn(-0.25f, 0.25f),
            contrast = json.optDouble("contrast", 1.0).toFloat().coerceIn(0.75f, 1.45f),
            saturation = json.optDouble("saturation", 1.0).toFloat().coerceIn(0f, 1.6f),
            playbackSpeed = snappedSpeed,
            aspectRatio = AspectRatioPreset.fromId(json.optString("aspectRatio")),
            musicMood = json.optString("musicMood", "Ambient electronic, 100-115 BPM"),
            rationale = json.optString("rationale", "Balanced contrast and mood tailored to your footage."),
        )
    }

    suspend fun generateStoryboardBlueprint(
        topic: String,
        format: String,
        targetSeconds: Int,
        tone: String,
        language: AiLanguage,
    ): StoryboardBlueprint {
        val durationMs = targetSeconds.coerceIn(10, 120) * 1000L
        val prompt = content {
            text(
                "Output language: ${language.instructionName}. Write title, hook, summary, shot titles, camera/visual cues, voiceovers, and captions in ${language.instructionName}.\n" +
                    "Create a complete, production-ready video editing blueprint.\n" +
                    "Topic / Concept: $topic\n" +
                    "Format: $format\n" +
                    "Target Length: $targetSeconds seconds ($durationMs ms)\n" +
                    "Tone / Style: $tone\n" +
                    "Provide 4 to 6 timed shots covering 0..$durationMs ms and matching timed overlay captions."
            )
        }
        val json = streamJson(primaryStoryboardModel, fallbackStoryboardModel, prompt)
        val shotsArr = json.optJSONArray("shots")
        val shots = buildList {
            if (shotsArr != null) {
                for (i in 0 until shotsArr.length()) {
                    val obj = shotsArr.optJSONObject(i) ?: continue
                    val start = obj.optLong("startMs", 0L).coerceIn(0L, durationMs - 500L)
                    val end = obj.optLong("endMs", start + 3_000L).coerceIn(start + 500L, durationMs)
                    add(
                        StoryboardShot(
                            index = obj.optInt("index", i + 1),
                            title = obj.optString("title", "Shot ${i + 1}"),
                            startMs = start,
                            endMs = end,
                            cameraCue = obj.optString("cameraCue", "Medium shot"),
                            visualDirection = obj.optString("visualDirection", ""),
                            voiceover = obj.optString("voiceover", ""),
                        )
                    )
                }
            }
        }
        val capArr = json.optJSONArray("captions")
        val captions = buildList {
            if (capArr != null) {
                for (i in 0 until capArr.length()) {
                    val obj = capArr.optJSONObject(i) ?: continue
                    val text = obj.optString("text").trim()
                    if (text.isEmpty()) continue
                    val start = obj.optLong("startMs", 0L).coerceIn(0L, durationMs - 500L)
                    val end = obj.optLong("endMs", start + 2_500L).coerceIn(start + 500L, durationMs)
                    add(
                        CaptionCue(
                            startMs = start,
                            endMs = end,
                            text = text,
                            highlight = obj.optBoolean("highlight", i == 0),
                        )
                    )
                }
            }
        }.sortedBy { it.startMs }

        return StoryboardBlueprint(
            title = json.optString("title", "AI Edit Blueprint").take(42),
            hook = json.optString("hook", ""),
            summary = json.optString("summary", ""),
            aspectRatio = AspectRatioPreset.fromId(json.optString("aspectRatio")),
            filterPreset = FilterPreset.fromId(json.optString("filterPreset")),
            musicMood = json.optString("musicMood", ""),
            durationMs = durationMs,
            shots = shots,
            captions = captions,
        )
    }

    suspend fun streamDirectorChat(
        project: VideoProject,
        frames: List<Bitmap>,
        history: List<DirectorChatMessage>,
        userMessage: String,
        onDelta: (String) -> Unit,
    ): String {
        val contextPrompt = buildString {
            appendLine("Reply in ${project.aiLanguage.instructionName}.")
            appendLine("Active project context:")
            appendLine("- Title: ${project.title}")
            appendLine("- Clips: ${project.effectiveClips.size} | Total: ${project.totalSequenceDurationMs}ms")
            appendLine("- Aspect ratio: ${project.aspectRatio.label}, Filter: ${project.filterPreset.label}, Speed: ${project.playbackSpeed}x")
            appendLine("- Captions count: ${project.captions.size}, AI cuts count: ${project.aiCutSuggestions.size}")
            if (project.aiSummary.isNotBlank()) appendLine("- Summary: ${project.aiSummary}")
            appendLine()
            append("User request: $userMessage")
        }

        val sdkHistory = history
            .filter { it.text.isNotBlank() && !it.isStreaming }
            .takeLast(8)
            .map { msg ->
                content(role = if (msg.isUser) "user" else "model") {
                    text(msg.text)
                }
            }

        val latestMessageContent = content("user") {
            text(contextPrompt)
            frames.take(3).forEach { image(it) }
        }

        return runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val chat = model.startChat(history = sdkHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(latestMessageContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onDelta(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }

    @OptIn(PublicPreviewAPI::class)
    suspend fun generateVoiceoverPcm(
        script: String,
        voice: AiVoice,
        language: AiLanguage,
    ): ByteArray {
        val clean = script.trim()
        require(clean.isNotEmpty()) { "Voiceover script cannot be empty." }

        val ttsModel = Firebase.ai.generativeModel(
            modelName = TTS_MODEL_NAME,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(
                    voice = Voice(voice.voiceName),
                )
            }
        )

        val prompt = "Read this narration naturally in ${language.instructionName} with crisp, engaging pacing:\n\n$clean"

        return withTimeout(TTS_TIMEOUT_MS) {
            val response = ttsModel.generateContent(prompt)
            val parts = response.candidates.firstOrNull()?.content?.parts.orEmpty()
            val audioPart = parts
                .filterIsInstance<InlineDataPart>()
                .firstOrNull { it.mimeType.startsWith("audio/") }
                ?: throw IllegalStateException("AI TTS did not return an audio stream.")
            audioPart.inlineData
        }
    }
}
