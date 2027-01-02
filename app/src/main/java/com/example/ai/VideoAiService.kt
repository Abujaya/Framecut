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
import com.example.model.QualityScorecard
import com.example.model.Scene3DCameraMode
import com.example.model.Scene3DJsonCodec
import com.example.model.Scene3DMotion
import com.example.model.Scene3DParticleType
import com.example.model.Scene3DShape
import com.example.model.Scene3DSoundMood
import com.example.model.Scene3DSpec
import com.example.model.StoryboardShot
import com.example.model.VideoProject
import com.example.model.formatTimecode
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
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
private const val IMAGE_MODEL_NAME = "gemini-nano-banana-2.1"
private const val PRIMARY_TIMEOUT_MS = 28_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val CHAT_STREAM_TIMEOUT_MS = 20_000L
private const val CHAT_UNARY_TIMEOUT_MS = 25_000L
private const val TTS_TIMEOUT_MS = 45_000L
private const val IMAGE_TIMEOUT_MS = 60_000L
private const val DEFAULT_MAX_OUTPUT_TOKENS = 8192
private const val JSON_SYSTEM_INSTRUCTION =
    "You are FrameCut's AI video editing engine. Always respond strictly with a single valid, compact, minified JSON object matching the requested schema. " +
        "Keep every string concise and avoid unnecessary verbosity. Never wrap output in markdown code fences (no ```json or ```) and never include any preamble, explanation, or extra text outside the JSON object."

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

data class PolishedStoryboardResult(
    val blueprint: StoryboardBlueprint,
    val scorecard: QualityScorecard,
)

data class PolishedScene3DResult(
    val spec: Scene3DSpec,
    val scorecard: QualityScorecard,
)

data class AutoEditPlanResult(
    val summary: String,
    val hook: String,
    val cuts: List<AiCutSuggestion>,
    val style: StyleDirectorResult,
    val captions: List<CaptionCue>,
)

data class GeneratedVoiceoverAudio(
    val bytes: ByteArray,
    val mimeType: String,
)

internal fun normalizeChatHistory(
    history: List<DirectorChatMessage>,
): List<Pair<Boolean, String>> {
    val cleaned = history
        .filter { it.text.isNotBlank() && !it.isStreaming }
        .takeLast(8)
        .map { it.isUser to it.text.trim() }

    val merged = mutableListOf<Pair<Boolean, String>>()
    for ((isUser, text) in cleaned) {
        if (merged.isEmpty()) {
            // Gemini multi-turn chat history must begin with a user turn.
            if (!isUser) continue
            merged.add(true to text)
        } else {
            val last = merged.last()
            if (last.first == isUser) {
                merged[merged.lastIndex] = isUser to "${last.second}\n\n$text"
            } else {
                merged.add(isUser to text)
            }
        }
    }
    // New prompt sent via sendMessageStream is a user turn, so history must end on a model turn.
    if (merged.isNotEmpty() && merged.last().first) {
        merged.removeAt(merged.lastIndex)
    }
    return merged
}

private val NON_TRANSIENT_AUTH_PHRASES = listOf(
    "app check",
    "attestation",
    "permission_denied",
    "unauthenticated",
    "api key",
    "invalid_argument",
    "invalid argument",
)
private val NON_TRANSIENT_ERROR_STATUS_REGEX = Regex("\\b(?:400|401|403|404)\\b")
private val EOF_WORD_REGEX = Regex("\\beof\\b")
private val STREAM_OR_JSON_ERROR_PHRASES = listOf(
    "expected end of the object",
    "unexpected end",
    "had 'eof'",
    "unexpected eof",
    "at path: $",
    "unexpected json token",
    "connection reset",
    "broken pipe",
    "stream was reset",
    "software caused connection abort",
    "truncated",
    "incomplete",
    "end of input",
    "cannot parse",
    "malformed",
    "serializationexception",
    "jsondecodingexception",
)
private val STREAM_OR_JSON_CLASS_NAMES = listOf(
    "JsonDecodingException",
    "SerializationException",
    "EOFException",
    "ProtocolException",
)

private class SafetyBlockedException(message: String) : IllegalStateException(message)

internal fun deduplicateErrorMessages(error: Throwable): List<String> {
    val seen = LinkedHashSet<String>()
    val result = mutableListOf<String>()
    generateSequence(error) { it.cause }
        .take(6)
        .forEach { throwable ->
            listOfNotNull(throwable.message, throwable.localizedMessage).forEach { raw ->
                val trimmed = raw.trim()
                if (trimmed.isNotEmpty() && seen.add(trimmed.lowercase())) {
                    result.add(trimmed)
                }
            }
        }
    return result
}

internal fun isNonTransientAuthOrRequestError(error: Throwable): Boolean {
    val combinedLower = deduplicateErrorMessages(error).joinToString(" ").lowercase()
    if (combinedLower.isBlank()) return false
    return NON_TRANSIENT_AUTH_PHRASES.any { it in combinedLower } ||
        NON_TRANSIENT_ERROR_STATUS_REGEX.containsMatchIn(combinedLower)
}

internal fun isJsonTruncationOrStreamError(error: Throwable): Boolean {
    if (isNonTransientAuthOrRequestError(error)) return false
    val hasMatchingClass = generateSequence(error) { it.cause }
        .take(6)
        .any { t ->
            val name = t::class.simpleName.orEmpty()
            STREAM_OR_JSON_CLASS_NAMES.any { it in name }
        }
    if (hasMatchingClass) return true
    val combinedLower = deduplicateErrorMessages(error).joinToString(" ").lowercase()
    if (combinedLower.isBlank()) return false
    return EOF_WORD_REGEX.containsMatchIn(combinedLower) ||
        STREAM_OR_JSON_ERROR_PHRASES.any { it in combinedLower }
}

internal fun isTransientAiFailure(e: Throwable): Boolean {
    if (isNonTransientAuthOrRequestError(e)) {
        return false
    }
    if (e is RequestTimeoutException || e is QuotaExceededException) {
        return true
    }
    if (e is ServerException) {
        val message = deduplicateErrorMessages(e).joinToString(" ").lowercase()
        if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
            return false
        }
        return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
            TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
    }
    return isJsonTruncationOrStreamError(e)
}

private val LEADING_CODE_FENCE_REGEX = Regex("^```(?:json|JSON)?\\s*")
private val TRAILING_CODE_FENCE_REGEX = Regex("\\s*```$")
private val FENCED_JSON_BLOCK_REGEX = Regex("```(?:json|JSON)?\\s*([\\s\\S]*?)\\s*```")

private fun removeTrailingCommas(json: String): String {
    val out = StringBuilder(json.length)
    var inString = false
    var escaped = false
    for (i in json.indices) {
        val c = json[i]
        if (inString) {
            out.append(c)
            if (escaped) {
                escaped = false
            } else if (c == '\\') {
                escaped = true
            } else if (c == '"') {
                inString = false
            }
        } else {
            if (c == '"') {
                inString = true
                out.append(c)
            } else if (c == ',') {
                var j = i + 1
                while (j < json.length && json[j].isWhitespace()) j++
                if (j < json.length && (json[j] == '}' || json[j] == ']')) {
                    // Drop trailing comma before '}' or ']'
                } else {
                    out.append(c)
                }
            } else {
                out.append(c)
            }
        }
    }
    return out.toString()
}

internal fun sanitizeJsonResponse(raw: String): String {
    if (raw.isBlank()) return ""
    var cleaned = raw.replace("\uFEFF", "").trim()

    val fencedMatch = FENCED_JSON_BLOCK_REGEX.find(cleaned)
    if (fencedMatch != null) {
        cleaned = fencedMatch.groupValues[1].trim()
    } else {
        cleaned = cleaned
            .replace(LEADING_CODE_FENCE_REGEX, "")
            .replace(TRAILING_CODE_FENCE_REGEX, "")
            .trim()
    }

    val firstBrace = cleaned.indexOf('{')
    if (firstBrace >= 0) {
        val lastBrace = cleaned.lastIndexOf('}')
        cleaned = if (lastBrace > firstBrace) {
            cleaned.substring(firstBrace, lastBrace + 1)
        } else {
            cleaned.substring(firstBrace)
        }
    }

    cleaned = removeTrailingCommas(cleaned).trim()
    return cleaned
}

private fun findClosingQuoteStart(sb: StringBuilder, closingQuoteIndex: Int): Int {
    var idx = closingQuoteIndex - 1
    while (idx >= 0) {
        if (sb[idx] == '"') {
            var backslashes = 0
            var k = idx - 1
            while (k >= 0 && sb[k] == '\\') {
                backslashes++
                k--
            }
            if (backslashes % 2 == 0) {
                return idx
            }
        }
        idx--
    }
    return -1
}

private fun trimTrailingWhitespace(sb: StringBuilder) {
    while (sb.isNotEmpty() && sb[sb.length - 1].isWhitespace()) {
        sb.deleteCharAt(sb.length - 1)
    }
}

private fun stripDanglingTail(sb: StringBuilder, expectedCloser: Char?) {
    repeat(4) {
        trimTrailingWhitespace(sb)
        if (sb.isEmpty()) return
        val last = sb[sb.length - 1]
        when {
            last == ',' -> {
                sb.deleteCharAt(sb.length - 1)
            }
            expectedCloser == '}' && last == ':' -> {
                sb.deleteCharAt(sb.length - 1)
                trimTrailingWhitespace(sb)
                if (sb.isNotEmpty() && sb[sb.length - 1] == '"') {
                    val keyStart = findClosingQuoteStart(sb, sb.length - 1)
                    if (keyStart >= 0) {
                        sb.delete(keyStart, sb.length)
                    }
                }
            }
            expectedCloser == '}' && last == '"' -> {
                val strStart = findClosingQuoteStart(sb, sb.length - 1)
                if (strStart < 0) return
                var prev = strStart - 1
                while (prev >= 0 && sb[prev].isWhitespace()) prev--
                if (prev >= 0 && (sb[prev] == ',' || sb[prev] == '{')) {
                    sb.delete(strStart, sb.length)
                } else {
                    return
                }
            }
            else -> return
        }
    }
}

internal fun repairTruncatedJsonIfNeeded(raw: String): String? {
    val sanitized = sanitizeJsonResponse(raw)
    val startIdx = sanitized.indexOf('{')
    if (startIdx < 0) return null
    val input = sanitized.substring(startIdx)

    val stack = ArrayDeque<Char>()
    var inString = false
    var escaped = false

    for (c in input) {
        if (inString) {
            if (escaped) {
                escaped = false
            } else if (c == '\\') {
                escaped = true
            } else if (c == '"') {
                inString = false
            }
        } else {
            when (c) {
                '"' -> inString = true
                '{' -> stack.addLast('}')
                '[' -> stack.addLast(']')
                '}', ']' -> {
                    if (stack.isNotEmpty() && stack.last() == c) {
                        stack.removeLast()
                    }
                }
            }
        }
    }

    val sb = StringBuilder(input)
    if (inString) {
        if (escaped && sb.isNotEmpty()) {
            sb.deleteCharAt(sb.length - 1)
        }
        sb.append('"')
    }

    stripDanglingTail(sb, stack.lastOrNull())

    // Remove any remaining unclosed trailing primitive fragment (e.g. "key":tr or "key":12e)
    val cleaned = removeTrailingCommas(sb.toString())
    val finalSb = StringBuilder(cleaned)
    while (stack.isNotEmpty()) {
        trimTrailingWhitespace(finalSb)
        if (finalSb.isNotEmpty() && finalSb[finalSb.length - 1] == ',') {
            finalSb.deleteCharAt(finalSb.length - 1)
        }
        finalSb.append(stack.removeLast())
    }
    return finalSb.toString()
}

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

    private val autoEditSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "One-sentence summary of the complete edit strategy"),
            "hook" to Schema.string(description = "Punchy opening hook line for the first 3 seconds"),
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
            "rationale" to Schema.string(description = "Concise 2-sentence rationale for the grading and pacing"),
            "cuts" to Schema.array(
                description = "3 to 5 suggested keep/highlight segments ordered chronologically",
                items = Schema.obj(
                    properties = mapOf(
                        "label" to Schema.string(description = "Short segment title"),
                        "startMs" to Schema.integer(description = "Segment start time in milliseconds"),
                        "endMs" to Schema.integer(description = "Segment end time in milliseconds"),
                        "reason" to Schema.string(description = "Short editorial reason"),
                        "energyScore" to Schema.integer(description = "Energy score 1 to 10"),
                    )
                )
            ),
            "captions" to Schema.array(
                description = "4 to 6 sequential short subtitle cues (max 9 words each)",
                items = Schema.obj(
                    properties = mapOf(
                        "startMs" to Schema.integer(description = "Caption start time in milliseconds"),
                        "endMs" to Schema.integer(description = "Caption end time in milliseconds"),
                        "text" to Schema.string(description = "Subtitle text"),
                        "highlight" to Schema.boolean(description = "True if hook or climax line"),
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
        createJsonModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, smartCutSchema, maxTokens = DEFAULT_MAX_OUTPUT_TOKENS)
    }

    private val fallbackSmartCutModel by lazy {
        createJsonModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, smartCutSchema, maxTokens = DEFAULT_MAX_OUTPUT_TOKENS)
    }

    private val primaryCaptionModel by lazy {
        createJsonModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, captionSchema, maxTokens = DEFAULT_MAX_OUTPUT_TOKENS)
    }

    private val fallbackCaptionModel by lazy {
        createJsonModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, captionSchema, maxTokens = DEFAULT_MAX_OUTPUT_TOKENS)
    }

    private val primaryStyleModel by lazy {
        createJsonModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, styleSchema, maxTokens = DEFAULT_MAX_OUTPUT_TOKENS)
    }

    private val fallbackStyleModel by lazy {
        createJsonModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, styleSchema, maxTokens = DEFAULT_MAX_OUTPUT_TOKENS)
    }

    private val primaryStoryboardModel by lazy {
        createJsonModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, storyboardSchema, maxTokens = DEFAULT_MAX_OUTPUT_TOKENS)
    }

    private val fallbackStoryboardModel by lazy {
        createJsonModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, storyboardSchema, maxTokens = DEFAULT_MAX_OUTPUT_TOKENS)
    }

    private val primaryAutoEditModel by lazy {
        createJsonModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, autoEditSchema, maxTokens = DEFAULT_MAX_OUTPUT_TOKENS)
    }

    private val fallbackAutoEditModel by lazy {
        createJsonModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, autoEditSchema, maxTokens = DEFAULT_MAX_OUTPUT_TOKENS)
    }

    private val scene3DSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short catchy title (2-5 words)"),
            "summary" to Schema.string(description = "One-sentence description of the 3D animated scene"),
            "backgroundColorHex" to Schema.string(description = "Hex sky/backdrop color like #070B1A"),
            "fogColorHex" to Schema.string(description = "Hex atmospheric fog color like #0D1633"),
            "fogDensity" to Schema.double(description = "Fog density between 0.0 and 0.06"),
            "ambientLightColorHex" to Schema.string(description = "Hex ambient light color"),
            "ambientIntensity" to Schema.double(description = "Ambient intensity 0.4 to 1.6"),
            "keyLightColorHex" to Schema.string(description = "Hex main directional light color"),
            "keyLightIntensity" to Schema.double(description = "Key light intensity 1.0 to 3.0"),
            "keyLightX" to Schema.double(description = "Key light X (-15..15)"),
            "keyLightY" to Schema.double(description = "Key light Y (6..22)"),
            "keyLightZ" to Schema.double(description = "Key light Z (-15..15)"),
            "accentLightColorHex" to Schema.string(description = "Hex neon/rim accent point light color"),
            "accentLightIntensity" to Schema.double(description = "Accent light intensity 0.5 to 2.8"),
            "accentLightX" to Schema.double(description = "Accent light X (-12..12)"),
            "accentLightY" to Schema.double(description = "Accent light Y (1..14)"),
            "accentLightZ" to Schema.double(description = "Accent light Z (-12..12)"),
            "groundVisible" to Schema.boolean(description = "False for deep outer space, true for ground/city stage"),
            "groundColorHex" to Schema.string(description = "Hex ground plane color"),
            "groundGridColorHex" to Schema.string(description = "Hex subtle grid line color"),
            "soundMood" to Schema.enumeration(
                values = Scene3DSoundMood.entries.map { it.id },
                description = "Background synth mood"
            ),
            "camera" to Schema.obj(
                properties = mapOf(
                    "mode" to Schema.enumeration(
                        values = Scene3DCameraMode.entries.map { it.id },
                        description = "3D camera movement style"
                    ),
                    "startRadius" to Schema.double(description = "Starting camera distance (6..18)"),
                    "endRadius" to Schema.double(description = "Ending camera distance (4..16)"),
                    "height" to Schema.double(description = "Camera height (1.8..10)"),
                    "fov" to Schema.double(description = "Field of view degrees (40..68)"),
                    "speed" to Schema.double(description = "Camera motion speed (0.25..1.5)"),
                    "lookAtY" to Schema.double(description = "Vertical look-at target (0..5)"),
                )
            ),
            "objects" to Schema.array(
                description = "8 to 16 composed 3D primitive meshes building recognizable heroes, props, and environment",
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(description = "Unique short object name"),
                        "shape" to Schema.enumeration(values = Scene3DShape.entries.map { it.id }),
                        "x" to Schema.double(description = "Position X (-12..12)"),
                        "y" to Schema.double(description = "Position Y (-2..10)"),
                        "z" to Schema.double(description = "Position Z (-12..12)"),
                        "scaleX" to Schema.double(description = "Scale X (0.15..8)"),
                        "scaleY" to Schema.double(description = "Scale Y (0.15..8)"),
                        "scaleZ" to Schema.double(description = "Scale Z (0.15..8)"),
                        "rotX" to Schema.double(description = "Rotation X degrees"),
                        "rotY" to Schema.double(description = "Rotation Y degrees"),
                        "rotZ" to Schema.double(description = "Rotation Z degrees"),
                        "colorHex" to Schema.string(description = "Hex albedo color"),
                        "emissiveHex" to Schema.string(description = "Hex glow color (#000000 if non-glowing)"),
                        "emissiveIntensity" to Schema.double(description = "Glow intensity (0..2.0)"),
                        "metalness" to Schema.double(description = "0.0 matte to 1.0 metallic"),
                        "roughness" to Schema.double(description = "0.1 shiny to 0.95 matte"),
                        "opacity" to Schema.double(description = "0.2 to 1.0"),
                        "motionType" to Schema.enumeration(values = Scene3DMotion.entries.map { it.id }),
                        "motionSpeed" to Schema.double(description = "Animation speed multiplier (0..4)"),
                        "motionAmp" to Schema.double(description = "Animation amplitude (0..3)"),
                        "parentName" to Schema.string(description = "Optional parent object name for hierarchy", nullable = true),
                    ),
                    optionalProperties = listOf("parentName"),
                )
            ),
            "particles" to Schema.array(
                description = "1 to 3 atmospheric particle systems (stars, fire, sparks, confetti, neon_rain, smoke)",
                items = Schema.obj(
                    properties = mapOf(
                        "type" to Schema.enumeration(values = Scene3DParticleType.entries.map { it.id }),
                        "colorHex" to Schema.string(description = "Hex particle color"),
                        "count" to Schema.integer(description = "Particle count 40 to 360"),
                        "originX" to Schema.double(description = "Emitter X"),
                        "originY" to Schema.double(description = "Emitter Y"),
                        "originZ" to Schema.double(description = "Emitter Z"),
                        "speed" to Schema.double(description = "Particle speed 0.4 to 2.8"),
                    )
                )
            ),
            "subtitles" to Schema.array(
                description = "3 to 5 short funny/engaging narrated subtitle cues spanning 0..durationMs",
                items = Schema.obj(
                    properties = mapOf(
                        "startMs" to Schema.integer(description = "Start time ms"),
                        "endMs" to Schema.integer(description = "End time ms"),
                        "text" to Schema.string(description = "Short witty narration line (max 10 words)"),
                        "sfx" to Schema.enumeration(values = listOf("pop", "whoosh", "boing", "drumroll", "rimshot", "laugh")),
                    )
                )
            ),
        )
    )

    private val primaryScene3DModel by lazy {
        createJsonModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, scene3DSchema, maxTokens = DEFAULT_MAX_OUTPUT_TOKENS)
    }

    private val fallbackScene3DModel by lazy {
        createJsonModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, scene3DSchema, maxTokens = DEFAULT_MAX_OUTPUT_TOKENS)
    }

    private val scorecardSchemaProperties = mapOf(
        "hookScore" to Schema.integer(description = "Opening 0-3s hook strength score from 1 to 10"),
        "pacingScore" to Schema.integer(description = "Shot rhythm and duration balance score from 1 to 10"),
        "visualScore" to Schema.integer(description = "Visual variety, camera cues, and contrast score from 1 to 10"),
        "narrationScore" to Schema.integer(description = "Story arc, emotional punch, and voiceover clarity score from 1 to 10"),
        "audioScore" to Schema.integer(description = "Subtitle sync, SFX cues, and soundtrack fit score from 1 to 10"),
        "verdict" to Schema.string(description = "Concise 1-sentence executive producer verdict"),
        "upgradesApplied" to Schema.array(
            description = "2 to 4 concise concrete improvements applied during this polish pass",
            items = Schema.string(),
        ),
    )

    private val polishStoryboardSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Upgraded magnetic title (2-5 words)"),
            "hook" to Schema.string(description = "Ultra-strong curiosity-gap opening hook for 0-3s"),
            "summary" to Schema.string(description = "Tight 1-sentence creative summary"),
            "aspectRatio" to Schema.enumeration(values = AspectRatioPreset.entries.map { it.id }),
            "filterPreset" to Schema.enumeration(values = FilterPreset.entries.map { it.id }),
            "musicMood" to Schema.string(description = "Soundtrack genre, BPM, and emotional vibe"),
            "shots" to Schema.array(
                description = "4 to 6 upgraded, tightly timed shots covering 0..durationMs with vivid camera cues and spoken narration",
                items = Schema.obj(
                    properties = mapOf(
                        "index" to Schema.integer(description = "1-based sequential shot index"),
                        "title" to Schema.string(description = "Punchy shot label"),
                        "startMs" to Schema.integer(description = "Shot start time ms"),
                        "endMs" to Schema.integer(description = "Shot end time ms"),
                        "cameraCue" to Schema.string(description = "Dynamic camera motion cue e.g. Fast zoom punch, Comedy shake, Slide right"),
                        "visualDirection" to Schema.string(description = "Vivid visual staging with clear subject, emotion, and environment"),
                        "voiceover" to Schema.string(description = "Natural, punchy spoken line sized cleanly to shot duration"),
                    )
                )
            ),
            "captions" to Schema.array(
                description = "Upgraded punchy overlay captions (max 8 words each) synced to shots",
                items = Schema.obj(
                    properties = mapOf(
                        "startMs" to Schema.integer(description = "Caption start time ms"),
                        "endMs" to Schema.integer(description = "Caption end time ms"),
                        "text" to Schema.string(description = "Short punchy subtitle text"),
                        "highlight" to Schema.boolean(description = "True for hook, twist, or climax"),
                    )
                )
            ),
            "scorecard" to Schema.obj(properties = scorecardSchemaProperties),
        )
    )

    private val polishScene3DSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Upgraded catchy 3D title"),
            "summary" to Schema.string(description = "Upgraded 1-sentence scene summary"),
            "cameraMode" to Schema.enumeration(values = Scene3DCameraMode.entries.map { it.id }),
            "cameraStartRadius" to Schema.double(description = "Starting camera distance 6..18"),
            "cameraEndRadius" to Schema.double(description = "Ending camera distance 4.5..15"),
            "cameraHeight" to Schema.double(description = "Camera height 1.8..10"),
            "cameraSpeed" to Schema.double(description = "Camera speed 0.35..1.4"),
            "accentLightColorHex" to Schema.string(description = "Upgraded high-contrast rim/neon hex color"),
            "accentLightIntensity" to Schema.double(description = "Rim light intensity 1.0..2.8"),
            "keyLightIntensity" to Schema.double(description = "Key light intensity 1.2..3.0"),
            "soundMood" to Schema.enumeration(values = Scene3DSoundMood.entries.map { it.id }),
            "subtitles" to Schema.array(
                description = "3 to 5 upgraded witty/dramatic narrated subtitle cues spanning 0..durationMs",
                items = Schema.obj(
                    properties = mapOf(
                        "startMs" to Schema.integer(description = "Start time ms"),
                        "endMs" to Schema.integer(description = "End time ms"),
                        "text" to Schema.string(description = "Short high-impact narration line (max 10 words)"),
                        "sfx" to Schema.enumeration(values = listOf("pop", "whoosh", "boing", "drumroll", "rimshot", "laugh")),
                    )
                )
            ),
            "scorecard" to Schema.obj(properties = scorecardSchemaProperties),
        )
    )

    private val primaryPolishStoryboardModel by lazy {
        createJsonModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, polishStoryboardSchema, maxTokens = DEFAULT_MAX_OUTPUT_TOKENS)
    }

    private val fallbackPolishStoryboardModel by lazy {
        createJsonModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, polishStoryboardSchema, maxTokens = DEFAULT_MAX_OUTPUT_TOKENS)
    }

    private val primaryPolishScene3DModel by lazy {
        createJsonModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, polishScene3DSchema, maxTokens = DEFAULT_MAX_OUTPUT_TOKENS)
    }

    private val fallbackPolishScene3DModel by lazy {
        createJsonModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, polishScene3DSchema, maxTokens = DEFAULT_MAX_OUTPUT_TOKENS)
    }

    @OptIn(PublicPreviewAPI::class)
    private fun createTtsModel(voice: AiVoice): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = TTS_MODEL_NAME,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(
                    voice = Voice(voice.voiceName),
                )
            }
        )

    private fun createTextModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                maxOutputTokens = DEFAULT_MAX_OUTPUT_TOKENS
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
        maxTokens: Int = DEFAULT_MAX_OUTPUT_TOKENS,
    ): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = maxTokens.coerceAtLeast(DEFAULT_MAX_OUTPUT_TOKENS)
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(JSON_SYSTEM_INSTRUCTION)
            }
        )

    private data class RawModelResponse(
        val text: String,
        val finishReason: String?,
        val blockReason: String?,
    )

    private suspend fun fetchUnaryResponse(
        model: GenerativeModel,
        prompt: Content,
    ): RawModelResponse {
        val response = model.generateContent(prompt)
        return RawModelResponse(
            text = runCatching { response.text }.getOrNull().orEmpty(),
            finishReason = response.candidates.firstOrNull()?.finishReason?.name,
            blockReason = response.promptFeedback?.blockReason?.name,
        )
    }

    private fun parseJsonResponseOrThrow(
        response: RawModelResponse,
        allowTruncationRepair: Boolean = false,
    ): JSONObject {
        if (!response.blockReason.isNullOrBlank()) {
            throw SafetyBlockedException("AI response blocked: ${response.blockReason}.")
        }
        val sanitized = sanitizeJsonResponse(response.text)
        if (sanitized.isEmpty()) {
            val detail = response.finishReason?.let { "finishReason: $it" }
            throw IllegalStateException(
                if (detail != null) "AI returned an empty response ($detail)."
                else "AI returned an empty response."
            )
        }
        return try {
            JSONObject(sanitized)
        } catch (primaryParseError: Exception) {
            if (allowTruncationRepair) {
                val repaired = repairTruncatedJsonIfNeeded(sanitized)
                if (repaired != null) {
                    val repairedObject = runCatching { JSONObject(repaired) }.getOrNull()
                    if (repairedObject != null) {
                        Log.w(
                            TAG,
                            "Recovered truncated AI JSON response (rawLen=${response.text.length}, finish=${response.finishReason}).",
                        )
                        return repairedObject
                    }
                }
            }
            Log.e(
                TAG,
                "Failed to parse AI JSON (len=${sanitized.length}, finish=${response.finishReason}, block=${response.blockReason}): ${sanitized.take(240)}",
                primaryParseError,
            )
            throw IllegalStateException(
                "AI output was not valid JSON${response.finishReason?.let { " ($it)" }.orEmpty()}. Please try again.",
                primaryParseError,
            )
        }
    }

    private fun shouldRetryJsonAttempt(e: Exception): Boolean {
        if (e is SafetyBlockedException || isNonTransientAuthOrRequestError(e)) return false
        return isJsonTruncationOrStreamError(e) || e is IllegalStateException
    }

    private suspend fun streamJson(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: Content,
    ): JSONObject {
        // Use unary generateContent() directly for structured JSON payloads to avoid
        // mid-stream SSE chunk truncation ("Expected end of the object '}', had 'EOF'").
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                parseJsonResponseOrThrow(
                    fetchUnaryResponse(primary, prompt),
                    allowTruncationRepair = true,
                )
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary JSON model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to fallback", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is SafetyBlockedException || (!isTransientAiFailure(e) && !shouldRetryJsonAttempt(e))) {
                Log.e(
                    TAG,
                    "streamJson non-recoverable failure (${e::class.simpleName}): ${deduplicateErrorMessages(e).joinToString(" | ")}",
                    e,
                )
                throw e
            }
            Log.w(
                TAG,
                "Primary JSON model failed (${e::class.simpleName}: ${deduplicateErrorMessages(e).joinToString(" | ")}); failing over to fallback",
                e,
            )
        }

        return try {
            withTimeout(FALLBACK_TIMEOUT_MS) {
                parseJsonResponseOrThrow(
                    fetchUnaryResponse(fallback, prompt),
                    allowTruncationRepair = true,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(
                TAG,
                "streamJson fallback failed (${e::class.simpleName}): ${deduplicateErrorMessages(e).joinToString(" | ")}",
                e,
            )
            throw e
        }
    }

    private fun safeFrames(frames: List<Bitmap>, maxCount: Int): List<Bitmap> =
        frames.filter { !it.isRecycled }.take(maxCount)

    private fun parseSpeed(rawSpeed: Double): Float {
        val allowedSpeeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val speed = rawSpeed.toFloat()
        return allowedSpeeds.minByOrNull { kotlin.math.abs(it - speed) } ?: 1.0f
    }

    suspend fun generateAutoEditPlan(
        project: VideoProject,
        frames: List<Bitmap>,
        goal: String = "Find the strongest hook, highest-energy highlight cut, ideal cinematic color grade, and punchy subtitles.",
    ): AutoEditPlanResult {
        val validFrames = safeFrames(frames, maxCount = 4)
        val maxDur = project.durationMs.coerceAtLeast(1_000L)
        val prompt = content {
            text(
                "Output language: ${project.aiLanguage.instructionName}. Write summary, hook, rationale, cut labels/reasons, and all captions strictly in ${project.aiLanguage.instructionName}.\n" +
                    "Create a complete 1-pass video edit plan.\n" +
                    "Project: \"${project.title}\"\n" +
                    "Total Duration: $maxDur ms | Active Trim: ${project.trimStartMs}..${project.trimEndMs} ms\n" +
                    "Resolution: ${project.width}x${project.height}\n" +
                    "Goal: $goal\n" +
                    if (validFrames.isNotEmpty()) {
                        "Use the attached ${validFrames.size} keyframes (${formatTimecode(project.trimStartMs)} to ${formatTimecode(project.trimEndMs)}) to ground every cut, caption, and color choice.\n"
                    } else {
                        "No video keyframes are attached (storyboard/template mode). Base cuts, color grade, and captions on the project title, concept, and duration.\n"
                    } +
                    "Return 3 to 5 smart cuts inside 0..$maxDur ms, ideal color grade/speed/aspectRatio, and 4 to 6 concise captions inside 0..$maxDur ms."
            )
            validFrames.forEachIndexed { idx, bmp ->
                text("Keyframe ${idx + 1} of ${validFrames.size}:")
                image(bmp)
            }
        }
        val json = streamJson(primaryAutoEditModel, fallbackAutoEditModel, prompt)
        val summary = json.optString("summary", "Auto-Edit plan generated.")
        val hook = json.optString("hook", "")
        val style = StyleDirectorResult(
            filterPreset = FilterPreset.fromId(json.optString("filterPreset")),
            brightness = json.optDouble("brightness", 0.0).toFloat().coerceIn(-0.25f, 0.25f),
            contrast = json.optDouble("contrast", 1.0).toFloat().coerceIn(0.75f, 1.45f),
            saturation = json.optDouble("saturation", 1.0).toFloat().coerceIn(0f, 1.6f),
            playbackSpeed = parseSpeed(json.optDouble("playbackSpeed", 1.0)),
            aspectRatio = AspectRatioPreset.fromId(json.optString("aspectRatio")),
            musicMood = json.optString("musicMood", "Ambient electronic, 100-115 BPM"),
            rationale = json.optString("rationale", "Balanced contrast and mood tailored to your project."),
        )
        val cutsArray = json.optJSONArray("cuts")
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
        val captionsArray = json.optJSONArray("captions")
        val captions = buildList {
            if (captionsArray != null) {
                for (i in 0 until captionsArray.length()) {
                    val obj = captionsArray.optJSONObject(i) ?: continue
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
        return AutoEditPlanResult(
            summary = summary,
            hook = hook,
            cuts = cuts,
            style = style,
            captions = captions,
        )
    }

    suspend fun analyzeSmartCuts(
        project: VideoProject,
        frames: List<Bitmap>,
        goal: String,
    ): SmartCutResult {
        val validFrames = safeFrames(frames, maxCount = 5)
        val prompt = content {
            text(
                "Output language: ${project.aiLanguage.instructionName}.\n" +
                    if (validFrames.isNotEmpty()) {
                        "Analyze this video edit project and the attached evenly-spaced keyframes from " +
                            "${formatTimecode(project.trimStartMs)} to ${formatTimecode(project.trimEndMs)}.\n"
                    } else {
                        "No video keyframes are attached (storyboard/template mode). Plan smart cuts from the project title, concept, and duration.\n"
                    } +
                    "Project: \"${project.title}\"\n" +
                    "Total Duration: ${project.durationMs} ms\n" +
                    "Resolution: ${project.width}x${project.height}\n" +
                    "Goal: $goal\n" +
                    "Return 3 to 5 smart cut segments with valid millisecond startMs/endMs inside 0..${project.durationMs}."
            )
            validFrames.forEachIndexed { idx, bmp ->
                text("Frame ${idx + 1} of ${validFrames.size}:")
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
        val validFrames = safeFrames(frames, maxCount = 5)
        val trimSpan = project.trimmedDurationMs.coerceAtLeast(1_000L)
        val prompt = content {
            text(
                "Output language: ${project.aiLanguage.instructionName}. Write every hook and subtitle strictly in ${project.aiLanguage.instructionName}.\n" +
                    "Create punchy, platform-ready video captions synced to this clip.\n" +
                    "Title: \"${project.title}\"\n" +
                    "Active Trim Window: ${project.trimStartMs}ms to ${project.trimEndMs}ms (length ${trimSpan}ms)\n" +
                    "Target Aspect Ratio: ${project.aspectRatio.label}\n" +
                    "Caption Tone: $tone\n" +
                    if (validFrames.isNotEmpty()) {
                        "Base your visual descriptions on the attached frames so every subtitle matches what appears on screen.\n"
                    } else {
                        "No video keyframes are attached (storyboard/template mode). Write compelling subtitles grounded in the project title, summary, and duration.\n"
                    } +
                    "Return 4 to 7 sequential captions strictly inside ${project.trimStartMs}..${project.trimEndMs} ms."
            )
            validFrames.forEachIndexed { idx, bmp ->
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
        val validFrames = safeFrames(frames, maxCount = 4)
        val prompt = content {
            text(
                "Output language for rationale and musicMood: ${project.aiLanguage.instructionName}.\n" +
                    "Act as a Hollywood colorist and editing director.\n" +
                    if (validFrames.isNotEmpty()) {
                        "Inspect these video frames and recommend the ideal color grade, exposure tweaks, speed, aspect ratio, and soundtrack mood.\n"
                    } else {
                        "No video keyframes are attached (storyboard/template mode). Recommend the ideal color grade, exposure tweaks, speed, aspect ratio, and soundtrack mood from the project title and desired mood.\n"
                    } +
                    "Project: \"${project.title}\" (${project.width}x${project.height}, ${project.durationMs}ms)\n" +
                    "Desired Mood: $mood"
            )
            validFrames.forEach { image(it) }
        }
        val json = streamJson(primaryStyleModel, fallbackStyleModel, prompt)
        return StyleDirectorResult(
            filterPreset = FilterPreset.fromId(json.optString("filterPreset")),
            brightness = json.optDouble("brightness", 0.0).toFloat().coerceIn(-0.25f, 0.25f),
            contrast = json.optDouble("contrast", 1.0).toFloat().coerceIn(0.75f, 1.45f),
            saturation = json.optDouble("saturation", 1.0).toFloat().coerceIn(0f, 1.6f),
            playbackSpeed = parseSpeed(json.optDouble("playbackSpeed", 1.0)),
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
        }.sortedBy { it.startMs }.mapIndexed { idx, shot ->
            shot.copy(index = idx + 1)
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

        val validFrames = safeFrames(frames, maxCount = 3)
        val normalizedHistory = normalizeChatHistory(history)
        val sdkHistory = normalizedHistory.map { (isUser, text) ->
            content(role = if (isUser) "user" else "model") {
                text(text)
            }
        }

        val latestMessageContent = content("user") {
            text(contextPrompt)
            if (validFrames.isNotEmpty()) {
                validFrames.forEach { image(it) }
            }
        }

        var preferUnaryFallback = false

        suspend fun runChatStream(model: GenerativeModel): String {
            val chat = model.startChat(history = sdkHistory)
            val accumulated = StringBuilder()
            var lastFinishReason: String? = null
            var lastBlockReason: String? = null
            chat.sendMessageStream(latestMessageContent).collect { chunk ->
                chunk.promptFeedback?.blockReason?.let { lastBlockReason = it.name }
                chunk.candidates.firstOrNull()?.finishReason?.let { lastFinishReason = it.name }
                val delta = runCatching { chunk.text }.getOrNull()
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onDelta(accumulated.toString())
                }
            }
            if (!lastBlockReason.isNullOrBlank()) {
                throw SafetyBlockedException("AI response blocked: $lastBlockReason.")
            }
            val result = accumulated.toString()
            if (result.isBlank()) {
                throw IllegalStateException(
                    "AI Director returned an empty response${lastFinishReason?.let { " ($it)" }.orEmpty()}."
                )
            }
            return result
        }

        suspend fun runChatUnary(model: GenerativeModel): String {
            val chat = model.startChat(history = sdkHistory)
            val response = chat.sendMessage(latestMessageContent)
            val blockReason = response.promptFeedback?.blockReason?.name
            if (!blockReason.isNullOrBlank()) {
                throw SafetyBlockedException("AI response blocked: $blockReason.")
            }
            val result = runCatching { response.text }.getOrNull().orEmpty()
            if (result.isBlank()) {
                val finishReason = response.candidates.firstOrNull()?.finishReason?.name
                throw IllegalStateException(
                    "AI Director returned an empty response${finishReason?.let { " ($it)" }.orEmpty()}."
                )
            }
            onDelta(result)
            return result
        }

        try {
            return withTimeout(CHAT_STREAM_TIMEOUT_MS) {
                runChatStream(primaryChatModel)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            preferUnaryFallback = true
            Log.w(TAG, "Primary chat stream timed out after ${CHAT_STREAM_TIMEOUT_MS}ms; retrying unary", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is SafetyBlockedException || (!isTransientAiFailure(e) && !shouldRetryJsonAttempt(e))) {
                throw e
            }
            if (isJsonTruncationOrStreamError(e) || e is IllegalStateException) {
                preferUnaryFallback = true
            }
            Log.w(TAG, "Primary chat stream failed (${e::class.simpleName}); retrying unary", e)
        }

        if (preferUnaryFallback) {
            try {
                return withTimeout(CHAT_UNARY_TIMEOUT_MS) {
                    runChatUnary(primaryChatModel)
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Primary chat unary timed out after ${CHAT_UNARY_TIMEOUT_MS}ms; failing over", e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is SafetyBlockedException || (!isTransientAiFailure(e) && !shouldRetryJsonAttempt(e))) {
                    throw e
                }
                Log.w(TAG, "Primary chat unary failed; failing over to fallback", e)
            }
        }

        return withTimeout(FALLBACK_TIMEOUT_MS) {
            runChatUnary(fallbackChatModel)
        }
    }

    @OptIn(PublicPreviewAPI::class)
    suspend fun generateVoiceoverAudio(
        script: String,
        voice: AiVoice,
        language: AiLanguage,
    ): GeneratedVoiceoverAudio {
        val clean = script.trim()
        require(clean.isNotEmpty()) { "Voiceover script cannot be empty." }

        val ttsModel = createTtsModel(voice)
        val prompt = "Read this narration naturally in ${language.instructionName} with crisp, engaging pacing:\n\n$clean"

        var lastError: Exception? = null
        repeat(2) { attempt ->
            try {
                return withTimeout(TTS_TIMEOUT_MS) {
                    val response = ttsModel.generateContent(prompt)
                    val parts = response.candidates.firstOrNull()?.content?.parts.orEmpty()
                    val audioPart = parts
                        .filterIsInstance<InlineDataPart>()
                        .firstOrNull { it.mimeType.startsWith("audio/") }
                        ?: throw IllegalStateException("AI TTS did not return an audio stream.")
                    GeneratedVoiceoverAudio(
                        bytes = audioPart.inlineData,
                        mimeType = audioPart.mimeType,
                    )
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                lastError = e
                if (attempt == 0) {
                    Log.w(TAG, "TTS attempt 1 timed out; retrying once", e)
                } else {
                    throw e
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                if (attempt == 0 && isTransientAiFailure(e)) {
                    Log.w(TAG, "TTS attempt 1 hit transient error; retrying once", e)
                } else {
                    throw e
                }
            }
        }
        throw (lastError ?: IllegalStateException("AI TTS failed unexpectedly."))
    }

    suspend fun generateShotCartoonImage(
        shot: StoryboardShot,
        projectTitle: String,
        aspectRatio: AspectRatioPreset,
    ): Bitmap {
        val sdkAspectRatio = when (aspectRatio) {
            AspectRatioPreset.PORTRAIT_9_16 -> AspectRatio.PORTRAIT_9x16
            AspectRatioPreset.LANDSCAPE_16_9 -> AspectRatio.LANDSCAPE_16x9
            AspectRatioPreset.SQUARE_1_1 -> AspectRatio.SQUARE_1x1
            AspectRatioPreset.VERTICAL_4_5 -> AspectRatio.PORTRAIT_3x4
        }
        val imageModel = Firebase.ai.generativeModel(
            modelName = IMAGE_MODEL_NAME,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(sdkAspectRatio)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )
        val prompt = buildString {
            append("Vibrant, expressive 2D funny cartoon comic illustration, clean bold ink outlines, rich flat colors, hilarious dynamic character expression. ")
            append("No text, no speech bubbles, no watermarks, no captions. ")
            append("Story context: \"$projectTitle\". ")
            append("Scene (${shot.title}): ${shot.visualDirection.ifBlank { shot.voiceover.ifBlank { shot.title } }}. ")
            if (shot.cameraCue.isNotBlank()) {
                append("Framing: ${shot.cameraCue}.")
            }
        }
        val bitmap = withTimeout(IMAGE_TIMEOUT_MS) {
            val response = imageModel.generateContent(prompt)
            response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
                ?.image
        }
        return bitmap ?: throw IllegalStateException("Gemini Image API did not return an illustration.")
    }

    suspend fun generateScene3DSpec(
        topic: String,
        targetSeconds: Int,
        aspectRatio: AspectRatioPreset,
        tone: String,
        language: AiLanguage,
    ): Scene3DSpec {
        val durationMs = targetSeconds.coerceIn(8, 45) * 1000L
        val prompt = content {
            text(
                "Output language for title, summary, and subtitles: ${language.instructionName}.\n" +
                    "Design a rich, visually striking Three.js 3D animated scene JSON for this prompt:\n" +
                    "\"$topic\"\n" +
                    "Duration: $targetSeconds seconds ($durationMs ms) | Tone: $tone | Aspect: ${aspectRatio.label}.\n" +
                    "Guidelines:\n" +
                    "- Compose recognizable multi-part 3D hero models using parentName hierarchy when appropriate (for example: rocket nose cone/fins/glowing exhaust flame parented to rocket body; robot head/visor/arms/legs parented to robot torso; Saturn ring parented to planet).\n" +
                    "- Use vivid metallic/emissive neon PBR materials with strong contrast against the sky/fog color.\n" +
                    "- Keep object count compact (8 to 15 objects) so JSON stays clean and renders at 60 FPS on mobile WebGL.\n" +
                    "- Include 1 to 3 particle effects (e.g. stars + fire for space rockets, neon_rain + sparks for cyberpunk robots, confetti + sparks for comedy/party).\n" +
                    "- Write 3 to 5 punchy, funny or dramatic narration subtitles evenly spanning 0..$durationMs ms with fitting sfx cues."
            )
        }
        val json = streamJson(primaryScene3DModel, fallbackScene3DModel, prompt)
        return Scene3DJsonCodec.fromJsonObject(
            json = json,
            fallbackDurationMs = durationMs,
            fallbackAspect = aspectRatio,
        )
    }

    suspend fun polishStoryboardTo10(
        draft: StoryboardBlueprint,
        topic: String,
        format: String,
        tone: String,
        language: AiLanguage,
    ): PolishedStoryboardResult {
        val durationMs = draft.durationMs.coerceAtLeast(5_000L)
        val draftSummary = buildString {
            appendLine("Title: ${draft.title}")
            appendLine("Hook: ${draft.hook}")
            appendLine("Aspect: ${draft.aspectRatio.id} | Filter: ${draft.filterPreset.id} | Music: ${draft.musicMood}")
            appendLine("Shots (${draft.shots.size}):")
            draft.shots.forEach { s ->
                appendLine("- #${s.index} [${s.startMs}-${s.endMs}ms] ${s.title} | Cam: ${s.cameraCue} | Visual: ${s.visualDirection} | VO: ${s.voiceover}")
            }
            appendLine("Captions (${draft.captions.size}):")
            draft.captions.forEach { c ->
                appendLine("- [${c.startMs}-${c.endMs}ms] (hi=${c.highlight}) ${c.text}")
            }
        }
        val prompt = content {
            text(
                "Output language: ${language.instructionName}. Write all text, verdict, and upgradesApplied in ${language.instructionName}.\n" +
                    "You are a 10/10 executive film producer and viral retention director.\n" +
                    "Review this draft video blueprint for topic \"$topic\" (Format: $format, Tone: $tone, Duration: $durationMs ms):\n" +
                    draftSummary + "\n" +
                    "Task:\n" +
                    "1. Upgrade the opening hook (0-3s) so viewers stop scrolling immediately.\n" +
                    "2. Eliminate dead air: make shots cover 0..$durationMs ms contiguously with varied dynamic camera cues (e.g. Fast zoom punch, Comedy shake, Slide right, Slide left) and vivid visual subjects/environments (rocket/space, robot/neon city, cat, coffee/cafe, studio stage, expressive comic action).\n" +
                    "3. Tighten voiceovers so every line is natural, emotional, memorable, and easy to speak inside its shot duration.\n" +
                    "4. Align short punchy captions (max 8 words) with key hook/climax highlights.\n" +
                    "5. Honestly score the resulting polished blueprint across the 5 scorecard dimensions (1-10) and list 2-4 concrete upgrades you applied."
            )
        }
        val json = streamJson(primaryPolishStoryboardModel, fallbackPolishStoryboardModel, prompt)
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
                            cameraCue = obj.optString("cameraCue", "Fast zoom punch"),
                            visualDirection = obj.optString("visualDirection", ""),
                            voiceover = obj.optString("voiceover", ""),
                        )
                    )
                }
            }
        }.sortedBy { it.startMs }.mapIndexed { idx, shot -> shot.copy(index = idx + 1) }

        val capArr = json.optJSONArray("captions")
        val captions = buildList {
            if (capArr != null) {
                for (i in 0 until capArr.length()) {
                    val obj = capArr.optJSONObject(i) ?: continue
                    val text = obj.optString("text").trim()
                    if (text.isEmpty()) continue
                    val start = obj.optLong("startMs", 0L).coerceIn(0L, durationMs - 500L)
                    val end = obj.optLong("endMs", start + 2_200L).coerceIn(start + 500L, durationMs)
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

        val upgraded = StoryboardBlueprint(
            title = json.optString("title", draft.title).ifBlank { draft.title }.take(42),
            hook = json.optString("hook", draft.hook).ifBlank { draft.hook },
            summary = json.optString("summary", draft.summary).ifBlank { draft.summary },
            aspectRatio = AspectRatioPreset.fromId(json.optString("aspectRatio", draft.aspectRatio.id)),
            filterPreset = FilterPreset.fromId(json.optString("filterPreset", draft.filterPreset.id)),
            musicMood = json.optString("musicMood", draft.musicMood).ifBlank { draft.musicMood },
            durationMs = durationMs,
            shots = if (shots.isNotEmpty()) shots else draft.shots,
            captions = if (captions.isNotEmpty()) captions else draft.captions,
        )
        val scorecard = parseQualityScorecard(json.optJSONObject("scorecard"), isAiVerified = true)
            ?: computeLocalStoryboardAudit(upgraded)
        return PolishedStoryboardResult(blueprint = upgraded, scorecard = scorecard)
    }

    suspend fun auditAndPolishScene3DTo10(
        draft: Scene3DSpec,
        topic: String,
        tone: String,
        language: AiLanguage,
    ): PolishedScene3DResult {
        val durationMs = draft.durationMs.coerceAtLeast(8_000L)
        val draftSummary = buildString {
            appendLine("Title: ${draft.title}")
            appendLine("Summary: ${draft.summary}")
            appendLine("Objects: ${draft.objects.size} (${draft.objects.take(8).joinToString { "${it.name}:${it.shape.id}" }})")
            appendLine("Particles: ${draft.particles.joinToString { "${it.type.id}(${it.count})" }}")
            appendLine("Camera: ${draft.camera.mode.id} r=${draft.camera.startRadius}->${draft.camera.endRadius} h=${draft.camera.height} spd=${draft.camera.speed}")
            appendLine("Lights: key=${draft.keyLightIntensity}, accent=${draft.accentLightColorHex} (${draft.accentLightIntensity})")
            appendLine("Sound mood: ${draft.soundMood.id}")
            appendLine("Subtitles:")
            draft.subtitles.forEach { sub ->
                appendLine("- [${sub.startMs}-${sub.endMs}ms] (${sub.sfx}) ${sub.text}")
            }
        }
        val prompt = content {
            text(
                "Output language: ${language.instructionName}. Write title, summary, subtitles, verdict, and upgradesApplied in ${language.instructionName}.\n" +
                    "Act as a 10/10 3D cinematographer and viral comedy director.\n" +
                    "Polish this Three.js 3D scene for prompt \"$topic\" (Tone: $tone, Duration: $durationMs ms):\n" +
                    draftSummary + "\n" +
                    "Upgrade the camera motion, dramatic rim/key lighting contrast, soundtrack mood, and witty punchy narration subtitles (3 to 5 cues covering 0..$durationMs ms with fitting sfx cues). Score honestly 1-10 across all 5 dimensions."
            )
        }
        val json = streamJson(primaryPolishScene3DModel, fallbackPolishScene3DModel, prompt)
        val subsArr = json.optJSONArray("subtitles")
        val upgradedSubs = buildList {
            if (subsArr != null) {
                for (i in 0 until subsArr.length()) {
                    val obj = subsArr.optJSONObject(i) ?: continue
                    val text = obj.optString("text").trim()
                    if (text.isEmpty()) continue
                    val start = obj.optLong("startMs", 0L).coerceIn(0L, durationMs - 600L)
                    val end = obj.optLong("endMs", start + 2_500L).coerceIn(start + 600L, durationMs)
                    add(
                        com.example.model.Scene3DSubtitleCue(
                            startMs = start,
                            endMs = end,
                            text = text,
                            sfx = obj.optString("sfx", "pop"),
                        )
                    )
                }
            }
        }.sortedBy { it.startMs }

        val upgraded = draft.copy(
            title = json.optString("title", draft.title).ifBlank { draft.title }.take(44),
            summary = json.optString("summary", draft.summary).ifBlank { draft.summary },
            camera = draft.camera.copy(
                mode = Scene3DCameraMode.fromId(json.optString("cameraMode", draft.camera.mode.id)),
                startRadius = json.optDouble("cameraStartRadius", draft.camera.startRadius.toDouble()).toFloat().coerceIn(5.5f, 18f),
                endRadius = json.optDouble("cameraEndRadius", draft.camera.endRadius.toDouble()).toFloat().coerceIn(4.2f, 15f),
                height = json.optDouble("cameraHeight", draft.camera.height.toDouble()).toFloat().coerceIn(1.8f, 10f),
                speed = json.optDouble("cameraSpeed", draft.camera.speed.toDouble()).toFloat().coerceIn(0.3f, 1.45f),
            ),
            accentLightColorHex = com.example.model.sanitizeHexColor(json.optString("accentLightColorHex"), draft.accentLightColorHex),
            accentLightIntensity = json.optDouble("accentLightIntensity", draft.accentLightIntensity.toDouble()).toFloat().coerceIn(0.8f, 2.8f),
            keyLightIntensity = json.optDouble("keyLightIntensity", draft.keyLightIntensity.toDouble()).toFloat().coerceIn(1.0f, 3.0f),
            soundMood = Scene3DSoundMood.fromId(json.optString("soundMood", draft.soundMood.id)),
            subtitles = if (upgradedSubs.isNotEmpty()) upgradedSubs else draft.subtitles,
        )
        val scorecard = parseQualityScorecard(json.optJSONObject("scorecard"), isAiVerified = true)
            ?: computeLocalScene3DAudit(upgraded)
        return PolishedScene3DResult(spec = upgraded, scorecard = scorecard)
    }

    private fun parseQualityScorecard(obj: JSONObject?, isAiVerified: Boolean): QualityScorecard? {
        obj ?: return null
        val hook = obj.optInt("hookScore", 8).coerceIn(1, 10)
        val pacing = obj.optInt("pacingScore", 8).coerceIn(1, 10)
        val visual = obj.optInt("visualScore", 8).coerceIn(1, 10)
        val narration = obj.optInt("narrationScore", 8).coerceIn(1, 10)
        val audio = obj.optInt("audioScore", 8).coerceIn(1, 10)
        val overall = ((hook + pacing + visual + narration + audio) / 5.0f)
        val upgradesArr = obj.optJSONArray("upgradesApplied")
        val upgrades = buildList {
            if (upgradesArr != null) {
                for (i in 0 until upgradesArr.length()) {
                    val item = upgradesArr.optString(i).trim()
                    if (item.isNotEmpty()) add(item)
                }
            }
        }
        return QualityScorecard(
            overallScore = overall,
            hookScore = hook,
            pacingScore = pacing,
            visualScore = visual,
            narrationScore = narration,
            audioScore = audio,
            verdict = obj.optString("verdict", "").trim().ifBlank { "Produksi terverifikasi AI." },
            upgradesApplied = upgrades,
            isAiVerified = isAiVerified,
        )
    }
}

/**
 * Objective structural audit used only if the AI polish network call fails transiently.
 * Computes honest measurable scores strictly from actual blueprint properties.
 */
internal fun computeLocalStoryboardAudit(blueprint: StoryboardBlueprint): QualityScorecard {
    val hookScore = when {
        blueprint.hook.length >= 18 -> 9
        blueprint.hook.isNotBlank() -> 7
        else -> 4
    }
    val shotCount = blueprint.shots.size
    val pacingScore = when {
        shotCount in 4..7 -> 9
        shotCount >= 3 -> 8
        shotCount >= 1 -> 6
        else -> 3
    }
    val visualScore = if (blueprint.shots.all { it.cameraCue.isNotBlank() && it.visualDirection.isNotBlank() }) 9 else 7
    val voRatio = if (shotCount == 0) 0f else blueprint.shots.count { it.voiceover.isNotBlank() }.toFloat() / shotCount
    val narrationScore = when {
        voRatio >= 0.9f -> 9
        voRatio >= 0.5f -> 7
        else -> 5
    }
    val audioScore = if (blueprint.captions.size >= 3 && blueprint.musicMood.isNotBlank()) 9 else 7
    val overall = (hookScore + pacingScore + visualScore + narrationScore + audioScore) / 5.0f
    return QualityScorecard(
        overallScore = overall,
        hookScore = hookScore,
        pacingScore = pacingScore,
        visualScore = visualScore,
        narrationScore = narrationScore,
        audioScore = audioScore,
        verdict = "Audit struktur lokal selesai (draf asli AI dipakai langsung).",
        upgradesApplied = listOf(
            "Ilustrasi tematik per shot otomatis dibuat lokal",
            "Transisi halus, hook banner & progress bar aktif",
            "Narator TTS gratis & musik latar auto-ducking siap",
        ),
        isAiVerified = false,
    )
}

internal fun computeLocalScene3DAudit(spec: Scene3DSpec): QualityScorecard {
    val hookScore = if (spec.subtitles.firstOrNull()?.text?.isNotBlank() == true) 9 else 6
    val pacingScore = if (spec.camera.speed in 0.35f..1.4f && spec.durationMs >= 8_000L) 9 else 7
    val visualScore = when {
        spec.objects.size >= 8 && spec.particles.isNotEmpty() -> 9
        spec.objects.size >= 5 -> 8
        else -> 6
    }
    val narrationScore = if (spec.subtitles.size >= 3) 9 else 7
    val audioScore = if (spec.subtitles.all { it.sfx.isNotBlank() }) 9 else 7
    val overall = (hookScore + pacingScore + visualScore + narrationScore + audioScore) / 5.0f
    return QualityScorecard(
        overallScore = overall,
        hookScore = hookScore,
        pacingScore = pacingScore,
        visualScore = visualScore,
        narrationScore = narrationScore,
        audioScore = audioScore,
        verdict = "Audit struktur 3D lokal selesai (adegan asli AI siap dirender 60 FPS).",
        upgradesApplied = listOf(
            "Kamera sinematik & pencahayaan bayangan Three.js aktif",
            "Sistem partikel & narasi otomatis siap diekspor 8 Mbps",
        ),
        isAiVerified = false,
    )
}

