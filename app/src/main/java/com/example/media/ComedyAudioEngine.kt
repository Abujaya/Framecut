package com.example.media

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.model.AiLanguage
import com.example.model.StoryboardShot
import com.example.model.VideoProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private const val TAG = "ComedyAudioEngine"
const val STORYBOARD_AUDIO_SAMPLE_RATE = 44_100

enum class ShotCameraMotion(val label: String) {
    FAST_ZOOM_IN("Zoom Punch"),
    COMEDY_SHAKE("Shake Lucu"),
    SLIDE_LEFT("Geser Kiri"),
    SLIDE_RIGHT("Geser Kanan"),
    KEN_BURNS("Drift Halus"),
}

enum class ComedySfxType(val label: String) {
    BOING("Boing"),
    DRUMROLL("Drumroll"),
    RIMSHOT("Rimshot"),
    POP("Pop"),
    WHOOSH("Whoosh"),
    LAUGH("Tawa"),
}

data class CameraMotionFrame(
    val scale: Float,
    val translateXRatio: Float,
    val translateYRatio: Float,
    val rotationDeg: Float,
    val showSpeedLines: Boolean,
    val impactAlpha: Float,
)

fun inferShotMotion(shot: StoryboardShot): ShotCameraMotion {
    val text = "${shot.cameraCue} ${shot.title} ${shot.visualDirection} ${shot.voiceover}".lowercase()
    return when {
        listOf("shake", "getar", "lucu", "funny", "kaget", "shock", "punchline", "tawa", "ngakak", "jatuh", "boing", "konyol").any { it in text } ->
            ShotCameraMotion.COMEDY_SHAKE
        listOf("zoom", "push", "close", "hook", "dramatic", "cepat", "whip").any { it in text } ->
            ShotCameraMotion.FAST_ZOOM_IN
        listOf("slide", "geser", "pan right", "kanan").any { it in text } ->
            ShotCameraMotion.SLIDE_RIGHT
        listOf("pan left", "kiri", "tracking", "sweep").any { it in text } ->
            ShotCameraMotion.SLIDE_LEFT
        else -> when (shot.index % 4) {
            1 -> ShotCameraMotion.FAST_ZOOM_IN
            2 -> ShotCameraMotion.SLIDE_RIGHT
            3 -> ShotCameraMotion.COMEDY_SHAKE
            else -> ShotCameraMotion.SLIDE_LEFT
        }
    }
}

fun inferShotSfx(shot: StoryboardShot): ComedySfxType {
    val text = "${shot.title} ${shot.visualDirection} ${shot.voiceover} ${shot.cameraCue}".lowercase()
    return when {
        listOf("tawa", "ketawa", "ngakak", "haha", "laugh", "giggle").any { it in text } -> ComedySfxType.LAUGH
        listOf("boing", "mantul", "lompat").any { it in text } -> ComedySfxType.BOING
        listOf("rimshot", "drumroll", "drum", "tunggu", "suspense", "penasaran", "akhirnya", "reveal", "kejutan").any { it in text } -> {
            if ("rimshot" in text) ComedySfxType.RIMSHOT else ComedySfxType.DRUMROLL
        }
        listOf("punchline", "plot twist", "ternyata", "boom", "gagal", "zonk").any { it in text } -> ComedySfxType.RIMSHOT
        listOf("kaget", "lucu", "konyol", "funny").any { it in text } -> ComedySfxType.BOING
        listOf("geser", "slide", "pindah", "transisi", "whoosh", "cepat", "whip").any { it in text } -> ComedySfxType.WHOOSH
        else -> when (shot.index % 5) {
            1 -> ComedySfxType.POP
            2 -> ComedySfxType.WHOOSH
            3 -> ComedySfxType.BOING
            4 -> ComedySfxType.DRUMROLL
            else -> ComedySfxType.RIMSHOT
        }
    }
}

fun computeCameraMotionFrame(
    motion: ShotCameraMotion,
    rawProgress: Float,
): CameraMotionFrame {
    val t = rawProgress.coerceIn(0f, 1f)
    return when (motion) {
        ShotCameraMotion.FAST_ZOOM_IN -> {
            // Fast punch-in over first 30%, subtle push afterward
            val eased = if (t < 0.3f) {
                val u = t / 0.3f
                1f - (1f - u) * (1f - u) * (1f - u)
            } else {
                1f + ((t - 0.3f) / 0.7f) * 0.22f
            }
            val scale = 1.0f + (eased * 0.24f)
            val impact = if (t < 0.22f) (1f - t / 0.22f) * 0.45f else 0f
            CameraMotionFrame(
                scale = scale,
                translateXRatio = 0f,
                translateYRatio = -0.015f * eased,
                rotationDeg = 0f,
                showSpeedLines = t < 0.35f,
                impactAlpha = impact,
            )
        }
        ShotCameraMotion.COMEDY_SHAKE -> {
            val env = exp((-t * 3.8).toDouble()).toFloat()
            val tx = sin(t * 52f) * 0.032f * env
            val ty = sin(t * 67f + 1.1f) * 0.022f * env
            val rot = sin(t * 44f) * 3.2f * env
            val scale = 1.14f + 0.12f * env
            CameraMotionFrame(
                scale = scale,
                translateXRatio = tx,
                translateYRatio = ty,
                rotationDeg = rot,
                showSpeedLines = env > 0.22f,
                impactAlpha = env * 0.5f,
            )
        }
        ShotCameraMotion.SLIDE_LEFT -> {
            val intro = (1f - (1f - (t / 0.28f).coerceAtMost(1f)).let { it * it })
            val slideOffset = (1f - intro) * 0.22f - t * 0.08f
            CameraMotionFrame(
                scale = 1.18f,
                translateXRatio = slideOffset,
                translateYRatio = 0f,
                rotationDeg = 0f,
                showSpeedLines = t < 0.22f,
                impactAlpha = if (t < 0.18f) (1f - t / 0.18f) * 0.25f else 0f,
            )
        }
        ShotCameraMotion.SLIDE_RIGHT -> {
            val intro = (1f - (1f - (t / 0.28f).coerceAtMost(1f)).let { it * it })
            val slideOffset = -(1f - intro) * 0.22f + t * 0.08f
            CameraMotionFrame(
                scale = 1.18f,
                translateXRatio = slideOffset,
                translateYRatio = 0f,
                rotationDeg = 0f,
                showSpeedLines = t < 0.22f,
                impactAlpha = if (t < 0.18f) (1f - t / 0.18f) * 0.25f else 0f,
            )
        }
        ShotCameraMotion.KEN_BURNS -> {
            val scale = 1.04f + t * 0.14f
            CameraMotionFrame(
                scale = scale,
                translateXRatio = (t - 0.5f) * 0.05f,
                translateYRatio = (0.5f - t) * 0.03f,
                rotationDeg = 0f,
                showSpeedLines = false,
                impactAlpha = 0f,
            )
        }
    }
}

object ComedySfxSynthesizer {

    fun synthesizeSfxPcm(
        type: ComedySfxType,
        sampleRate: Int = STORYBOARD_AUDIO_SAMPLE_RATE,
    ): ShortArray {
        val rng = Random(type.ordinal * 997 + 42)
        val durationSec = when (type) {
            ComedySfxType.BOING -> 0.55
            ComedySfxType.DRUMROLL -> 0.85
            ComedySfxType.RIMSHOT -> 0.90
            ComedySfxType.POP -> 0.18
            ComedySfxType.WHOOSH -> 0.36
            ComedySfxType.LAUGH -> 0.78
        }
        val count = (sampleRate * durationSec).roundToInt().coerceAtLeast(1)
        val out = ShortArray(count)
        var phase = 0.0
        var lastNoise = 0.0

        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val norm = i.toDouble() / count
            val sample: Double = when (type) {
                ComedySfxType.BOING -> {
                    val baseFreq = 190.0 + 380.0 * (1.0 - exp(-t * 9.0)) + sin(2.0 * PI * 14.0 * t) * 58.0 * exp(-t * 2.5)
                    phase += 2.0 * PI * baseFreq / sampleRate
                    val env = exp(-t * 4.2) * (1.0 - exp(-t * 80.0))
                    (sin(phase) * 0.75 + sin(phase * 2.0) * 0.25) * env * 0.8
                }
                ComedySfxType.DRUMROLL -> {
                    val beatRate = 18.0 + norm * 8.0
                    val hitPos = (t * beatRate) % 1.0
                    val hitEnv = exp(-hitPos * 12.0)
                    val crescendo = 0.22 + norm * 0.78
                    val noise = rng.nextDouble(-1.0, 1.0)
                    lastNoise = lastNoise * 0.4 + noise * 0.6
                    val tone = sin(2.0 * PI * 190.0 * t) * 0.3
                    (lastNoise * 0.7 + tone) * hitEnv * crescendo * 0.75
                }
                ComedySfxType.RIMSHOT -> {
                    val ba = if (t in 0.0..0.16) {
                        val dt = t
                        val f = 140.0 * exp(-dt * 12.0) + 55.0
                        sin(2.0 * PI * f * dt) * exp(-dt * 18.0) * 0.9
                    } else 0.0
                    val dum = if (t in 0.16..0.34) {
                        val dt = t - 0.16
                        val noise = rng.nextDouble(-1.0, 1.0)
                        (sin(2.0 * PI * 185.0 * dt) * 0.45 + noise * 0.55) * exp(-dt * 16.0) * 0.85
                    } else 0.0
                    val tss = if (t >= 0.34) {
                        val dt = t - 0.34
                        val noise = rng.nextDouble(-1.0, 1.0)
                        val metallic = sin(2.0 * PI * 5400.0 * dt) * 0.18 + sin(2.0 * PI * 7900.0 * dt) * 0.12
                        (noise * 0.7 + metallic) * exp(-dt * 4.5) * 0.75
                    } else 0.0
                    ba + dum + tss
                }
                ComedySfxType.POP -> {
                    val freq = 720.0 * exp(-t * 18.0) + 140.0
                    phase += 2.0 * PI * freq / sampleRate
                    val env = exp(-t * 22.0) * (1.0 - exp(-t * 200.0))
                    sin(phase) * env * 0.85
                }
                ComedySfxType.WHOOSH -> {
                    val env = sin(PI * norm).let { it * it }
                    val alpha = 0.08 + norm * 0.55
                    val noise = rng.nextDouble(-1.0, 1.0)
                    lastNoise = lastNoise * (1.0 - alpha) + noise * alpha
                    val hp = noise - lastNoise
                    hp * env * 0.7
                }
                ComedySfxType.LAUGH -> {
                    // 4 playful staccato chuckle bursts ("ha-ha-ha-ha!")
                    val burstLen = 0.175
                    val burstIdx = (t / burstLen).toInt()
                    val dt = t - burstIdx * burstLen
                    if (burstIdx < 4 && dt < 0.13) {
                        val env = sin(PI * (dt / 0.13)) * (1.0 - burstIdx * 0.12)
                        val pitch = (420.0 - burstIdx * 32.0) + sin(2.0 * PI * 18.0 * dt) * 28.0
                        phase += 2.0 * PI * pitch / sampleRate
                        val breath = rng.nextDouble(-1.0, 1.0) * 0.14
                        (sin(phase) * 0.65 + sin(phase * 2.0) * 0.25 + breath) * env * 0.72
                    } else {
                        0.0
                    }
                }
            }
            out[i] = (sample * Short.MAX_VALUE).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    fun playSfxAsync(type: ComedySfxType, volume: Float = 0.75f) {
        val safeVol = volume.coerceIn(0f, 1f)
        if (safeVol <= 0.01f) return
        Thread {
            var track: AudioTrack? = null
            try {
                val pcm = synthesizeSfxPcm(type, STORYBOARD_AUDIO_SAMPLE_RATE)
                val byteSize = pcm.size * 2
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(STORYBOARD_AUDIO_SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(byteSize)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.setVolume(safeVol)
                track.play()
                val sleepMs = ((pcm.size.toDouble() / STORYBOARD_AUDIO_SAMPLE_RATE) * 1000.0).toLong() + 120L
                Thread.sleep(sleepMs)
            } catch (e: Exception) {
                Log.w(TAG, "SFX playback error for $type", e)
            } finally {
                runCatching { track?.stop() }
                runCatching { track?.release() }
            }
        }.start()
    }
}

class StoryboardNarratorController(
    context: Context,
) {
    private val appContext = context.applicationContext
    @Volatile
    private var isReady = false
    private var tts: TextToSpeech? = null
    private var pendingText: Triple<String, AiLanguage, Float>? = null

    init {
        runCatching {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    isReady = true
                    pendingText?.let { (text, lang, rate) ->
                        pendingText = null
                        speak(text, lang, rate)
                    }
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Could not initialize Android TextToSpeech", err)
        }
    }

    fun speak(text: String, language: AiLanguage, rate: Float = 1.0f) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val engine = tts ?: return
        if (!isReady) {
            pendingText = Triple(clean, language, rate)
            return
        }
        runCatching {
            val targetLocale = if (language == AiLanguage.INDONESIAN) Locale("id", "ID") else Locale.US
            val avail = engine.isLanguageAvailable(targetLocale)
            if (avail >= TextToSpeech.LANG_AVAILABLE) {
                engine.language = targetLocale
            } else {
                engine.language = Locale.getDefault()
            }
            engine.setSpeechRate(rate.coerceIn(0.65f, 1.6f))
            engine.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "fc_shot_${System.currentTimeMillis()}")
        }.onFailure {
            Log.w(TAG, "TTS speak failed", it)
        }
    }

    fun stop() {
        pendingText = null
        runCatching { tts?.stop() }
    }

    fun release() {
        pendingText = null
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        tts = null
        isReady = false
    }
}

object StoryboardAudioMixer {

    suspend fun buildMixedStoryboardPcm(
        context: Context,
        project: VideoProject,
        totalDurationMs: Long,
        targetSampleRate: Int = STORYBOARD_AUDIO_SAMPLE_RATE,
        includeNarration: Boolean = true,
        includeSfx: Boolean = true,
        includeMusicBed: Boolean = true,
    ): ShortArray = withContext(Dispatchers.IO) {
        val totalSamples = ((totalDurationMs.coerceAtLeast(1_000L) / 1000.0) * targetSampleRate).roundToInt()
        val voiceLayer = FloatArray(totalSamples)
        val sfxLayer = FloatArray(totalSamples)
        val voiceActive = BooleanArray(totalSamples)
        val shots = resolveEffectiveShots(project, totalDurationMs)

        if (includeSfx) {
            for (shot in shots) {
                val sfxType = inferShotSfx(shot)
                val sfxPcm = ComedySfxSynthesizer.synthesizeSfxPcm(sfxType, targetSampleRate)
                val offsetSamples = ((shot.startMs / 1000.0) * targetSampleRate).roundToInt().coerceIn(0, totalSamples - 1)
                val gain = 0.36f
                for (i in sfxPcm.indices) {
                    val dst = offsetSamples + i
                    if (dst >= totalSamples) break
                    sfxLayer[dst] += (sfxPcm[i] / 32768f) * gain
                }
            }
        }

        if (includeNarration && !project.isMuted) {
            val ttsFiles = synthesizeShotNarrations(context, shots, project)
            try {
                for ((shot, wavFile) in ttsFiles) {
                    val rawPcm = readWavToMonoPcm(wavFile, targetSampleRate) ?: continue
                    val offsetSamples = ((shot.startMs / 1000.0) * targetSampleRate).roundToInt().coerceIn(0, totalSamples - 1)
                    val maxSamplesForShot = (((shot.endMs - shot.startMs).coerceAtLeast(600L) / 1000.0) * targetSampleRate).roundToInt()
                    val count = minOf(rawPcm.size, maxSamplesForShot, totalSamples - offsetSamples)
                    val gain = project.voiceoverVolume.coerceIn(0.2f, 1.3f)
                    for (i in 0 until count) {
                        val s = (rawPcm[i] / 32768f) * gain
                        voiceLayer[offsetSamples + i] += s
                        voiceActive[offsetSamples + i] = true
                    }
                }
            } finally {
                ttsFiles.forEach { (_, file) -> runCatching { file.delete() } }
            }
        }

        val musicBed = if (includeMusicBed && !project.isMuted) {
            synthesizeAmbientBedPcm(
                durationMs = totalDurationMs,
                moodHint = "${project.musicMood} ${project.aiSummary} ${project.title}",
                sampleRate = targetSampleRate,
            )
        } else {
            null
        }

        val out = ShortArray(totalSamples)
        var duckGain = 1.0f
        val duckTarget = if (project.autoDuckBgm) 0.32f else 0.72f
        val baseMusicGain = project.bgmVolume.coerceIn(0.08f, 0.42f)
        val fadeSamples = (targetSampleRate * 0.45f).roundToInt().coerceAtLeast(1)

        for (i in 0 until totalSamples) {
            val targetDuck = if (voiceActive[i]) duckTarget else 1.0f
            // Smooth attack/release envelope so music ducks cleanly under voiceover
            duckGain += (targetDuck - duckGain) * 0.0025f

            val musicSample = if (musicBed != null) {
                val env = when {
                    i < fadeSamples -> i.toFloat() / fadeSamples
                    i > totalSamples - fadeSamples -> (totalSamples - i).coerceAtLeast(0).toFloat() / fadeSamples
                    else -> 1f
                }
                (musicBed[i] / 32768f) * baseMusicGain * duckGain * env
            } else {
                0f
            }

            val sum = voiceLayer[i] + sfxLayer[i] + musicSample
            // Soft tanh-like saturation keeps audio loud, punchy, and free of harsh digital clipping
            val limited = kotlin.math.tanh(sum.toDouble() * 1.15).toFloat().coerceIn(-0.98f, 0.98f)
            out[i] = (limited * Short.MAX_VALUE).roundToInt().toShort()
        }
        out
    }

    /**
     * 100% free procedural ambient soundtrack bed tailored to the project's mood.
     * Uses warm chord progressions + subtle rhythmic pulse with zero external files or API costs.
     */
    internal fun synthesizeAmbientBedPcm(
        durationMs: Long,
        moodHint: String,
        sampleRate: Int = STORYBOARD_AUDIO_SAMPLE_RATE,
    ): ShortArray {
        val totalSamples = ((durationMs.coerceAtLeast(1_000L) / 1000.0) * sampleRate).roundToInt()
        val out = ShortArray(totalSamples)
        val lower = moodHint.lowercase()

        val (bpm, chords) = when {
            listOf("lucu", "funny", "comedy", "komedi", "ceria", "happy", "fun", "konyol").any { it in lower } ->
                116.0 to arrayOf(
                    doubleArrayOf(261.63, 329.63, 392.00), // C
                    doubleArrayOf(220.00, 261.63, 329.63), // Am
                    doubleArrayOf(174.61, 220.00, 261.63), // F
                    doubleArrayOf(196.00, 246.94, 293.66), // G
                )
            listOf("neon", "cyber", "synth", "robot", "energi", "energy", "reel", "fast", "pop").any { it in lower } ->
                122.0 to arrayOf(
                    doubleArrayOf(220.00, 261.63, 329.63), // Am
                    doubleArrayOf(174.61, 220.00, 261.63), // F
                    doubleArrayOf(261.63, 329.63, 392.00), // C
                    doubleArrayOf(196.00, 246.94, 293.66), // G
                )
            else -> // Cinematic / warm default
                96.0 to arrayOf(
                    doubleArrayOf(196.00, 246.94, 293.66), // G
                    doubleArrayOf(164.81, 196.00, 246.94), // Em
                    doubleArrayOf(130.81, 164.81, 196.00), // C
                    doubleArrayOf(146.83, 185.00, 220.00), // D
                )
        }

        val beatSec = 60.0 / bpm
        val barSec = beatSec * 4.0
        var padPhase0 = 0.0
        var padPhase1 = 0.0
        var padPhase2 = 0.0
        var bassPhase = 0.0

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val barIdx = (t / barSec).toInt() % chords.size
            val chord = chords[barIdx]
            val beatPos = (t % beatSec) / beatSec

            padPhase0 += 2.0 * PI * chord[0] / sampleRate
            padPhase1 += 2.0 * PI * chord[1] / sampleRate
            padPhase2 += 2.0 * PI * chord[2] / sampleRate
            bassPhase += 2.0 * PI * (chord[0] * 0.5) / sampleRate

            // Warm filtered pad + gentle sidechain breathing on each beat
            val pump = 0.65 + 0.35 * sin(PI * beatPos)
            val pad = (sin(padPhase0) + sin(padPhase1) * 0.8 + sin(padPhase2) * 0.65) * 0.16 * pump
            // Soft punchy bass pulse on beat start
            val bassEnv = exp(-beatPos * 4.8)
            val bass = sin(bassPhase) * bassEnv * 0.28
            // Gentle bell shimmer on off-beats
            val barPos = (t % barSec) / barSec
            val arpNote = chord[((barPos * 8.0).toInt()) % chord.size] * 2.0
            val arpEnv = exp(-(((t % (beatSec * 0.5)) / (beatSec * 0.5)) * 7.5))
            val arp = sin(2.0 * PI * arpNote * t) * arpEnv * 0.09

            val sample = (pad + bass + arp).coerceIn(-0.9, 0.9)
            out[i] = (sample * Short.MAX_VALUE).roundToInt().toShort()
        }
        return out
    }

    private fun resolveEffectiveShots(project: VideoProject, totalDurationMs: Long): List<StoryboardShot> {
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
                cameraCue = "Zoom in hook",
                visualDirection = project.aiSummary.ifBlank { project.title },
                voiceover = project.aiHook.ifBlank { project.voiceoverScript.ifBlank { project.title } },
            )
        )
    }

    private suspend fun synthesizeShotNarrations(
        context: Context,
        shots: List<StoryboardShot>,
        project: VideoProject,
    ): List<Pair<StoryboardShot, File>> {
        val pairs = shots.mapNotNull { shot ->
            val captionFallback = project.captions.firstOrNull {
                it.startMs < shot.endMs && it.endMs > shot.startMs
            }?.text.orEmpty()
            val spoken = shot.voiceover.ifBlank { captionFallback }.trim()
            if (spoken.isEmpty()) null else shot to spoken
        }
        if (pairs.isEmpty()) return emptyList()

        val cacheDir = File(context.cacheDir, "tts_export").apply { mkdirs() }
        val activeEngine = initTtsEngineOnMain(context, timeoutMs = 5_000L) ?: return emptyList()
        return try {
            val locale = if (project.aiLanguage == AiLanguage.INDONESIAN) Locale("id", "ID") else Locale.US
            if (activeEngine.isLanguageAvailable(locale) >= TextToSpeech.LANG_AVAILABLE) {
                activeEngine.language = locale
            } else {
                activeEngine.language = Locale.getDefault()
            }
            activeEngine.setSpeechRate(project.playbackSpeed.coerceIn(0.7f, 1.5f))

            val results = mutableListOf<Pair<StoryboardShot, File>>()
            for ((shot, text) in pairs) {
                val outFile = File(cacheDir, "shot_${shot.index}_${UUID.randomUUID()}.wav")
                val utteranceId = "export_${shot.index}_${UUID.randomUUID()}"
                val ok = withTimeoutOrNull(8_000L) {
                    suspendCancellableCoroutine<Boolean> { cont ->
                        activeEngine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(uid: String?) = Unit
                            override fun onDone(uid: String?) {
                                if (uid == utteranceId && cont.isActive) cont.resume(true)
                            }
                            @Deprecated("Deprecated in Java")
                            override fun onError(uid: String?) {
                                if (uid == utteranceId && cont.isActive) cont.resume(false)
                            }
                            override fun onError(uid: String?, errorCode: Int) {
                                if (uid == utteranceId && cont.isActive) cont.resume(false)
                            }
                        })
                        val params = Bundle().apply {
                            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
                        }
                        val status = activeEngine.synthesizeToFile(text, params, outFile, utteranceId)
                        if (status != TextToSpeech.SUCCESS && cont.isActive) {
                            cont.resume(false)
                        }
                    }
                } ?: false
                if (ok && outFile.exists() && outFile.length() > 44L) {
                    results.add(shot to outFile)
                } else {
                    runCatching { outFile.delete() }
                }
            }
            results
        } finally {
            runCatching { activeEngine.stop() }
            runCatching { activeEngine.shutdown() }
        }
    }

    private suspend fun initTtsEngineOnMain(
        context: Context,
        timeoutMs: Long,
    ): TextToSpeech? = withContext(Dispatchers.Main.immediate) {
        val timedOut = java.util.concurrent.atomic.AtomicBoolean(false)
        var createdEngine: TextToSpeech? = null
        val initialized = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                try {
                    createdEngine = TextToSpeech(context.applicationContext) { status ->
                        if (timedOut.get()) {
                            runCatching { createdEngine?.shutdown() }
                        } else if (cont.isActive) {
                            cont.resume(status == TextToSpeech.SUCCESS)
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to construct TextToSpeech on main looper", e)
                    if (cont.isActive) cont.resume(false)
                }
                cont.invokeOnCancellation {
                    timedOut.set(true)
                    runCatching { createdEngine?.shutdown() }
                }
            }
        } ?: false
        if (!initialized || createdEngine == null) {
            timedOut.set(true)
            runCatching { createdEngine?.shutdown() }
            null
        } else {
            createdEngine
        }
    }

    internal fun readWavToMonoPcm(file: File, targetSampleRate: Int): ShortArray? =
        runCatching { parseWavToMonoPcmBytes(file.readBytes(), targetSampleRate) }.getOrNull()

    internal fun parseWavToMonoPcmBytes(bytes: ByteArray, targetSampleRate: Int): ShortArray? {
        if (bytes.size <= 44) return null
        if (String(bytes, 0, 4, Charsets.US_ASCII) != "RIFF" ||
            String(bytes, 8, 4, Charsets.US_ASCII) != "WAVE"
        ) {
            return null
        }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        var channels = 0
        var srcRate = 0
        var bitsPerSample = 0
        var audioFormat = 0
        var dataOffset = -1
        var dataSize = 0

        var cursor = 12
        while (cursor + 8 <= bytes.size) {
            val chunkId = String(bytes, cursor, 4, Charsets.US_ASCII)
            val chunkSize = buf.getInt(cursor + 4)
            if (chunkSize < 0) break
            val payloadStart = cursor + 8
            if (payloadStart > bytes.size) break
            val available = (bytes.size - payloadStart).coerceAtLeast(0)
            val safeSize = chunkSize.coerceAtMost(available)

            when (chunkId) {
                "fmt " -> {
                    if (safeSize >= 16) {
                        audioFormat = buf.getShort(payloadStart).toInt() and 0xFFFF
                        channels = (buf.getShort(payloadStart + 2).toInt() and 0xFFFF).coerceAtLeast(1)
                        srcRate = buf.getInt(payloadStart + 4).coerceAtLeast(8_000)
                        bitsPerSample = (buf.getShort(payloadStart + 14).toInt() and 0xFFFF).coerceAtLeast(8)
                    }
                }
                "data" -> {
                    dataOffset = payloadStart
                    dataSize = safeSize
                }
            }
            if (dataOffset >= 0 && srcRate > 0) break
            val padded = if (chunkSize % 2 == 1) chunkSize + 1 else chunkSize
            val next = payloadStart.toLong() + padded.toLong()
            if (next <= cursor || next > bytes.size) break
            cursor = next.toInt()
        }

        if (audioFormat != 1 || dataOffset < 0 || dataSize <= 0 || channels <= 0 || srcRate <= 0 || bitsPerSample != 16) {
            return null
        }

        val frameSize = channels * 2
        val srcFrames = dataSize / frameSize
        if (srcFrames <= 0) return null

        val monoSrc = ShortArray(srcFrames)
        for (i in 0 until srcFrames) {
            var sum = 0
            for (ch in 0 until channels) {
                sum += buf.getShort(dataOffset + i * frameSize + ch * 2).toInt()
            }
            monoSrc[i] = (sum / channels).toShort()
        }
        if (srcRate == targetSampleRate) return monoSrc

        val dstCount = ((srcFrames.toDouble() / srcRate) * targetSampleRate).roundToInt().coerceAtLeast(1)
        val resampled = ShortArray(dstCount)
        val step = srcFrames.toDouble() / dstCount
        for (i in 0 until dstCount) {
            val pos = i * step
            val i0 = pos.toInt().coerceIn(0, srcFrames - 1)
            val i1 = (i0 + 1).coerceIn(0, srcFrames - 1)
            val frac = pos - i0
            resampled[i] = (monoSrc[i0] * (1.0 - frac) + monoSrc[i1] * frac).roundToInt().toShort()
        }
        return resampled
    }

    suspend fun synthesizeFreeVoiceoverWav(
        context: Context,
        script: String,
        language: AiLanguage,
        speechRate: Float = 1.0f,
    ): File? = withContext(Dispatchers.IO) {
        val clean = script.trim()
        if (clean.isEmpty()) return@withContext null

        val dir = File(context.filesDir, "voiceovers").apply { mkdirs() }
        val outFile = File(dir, "free_tts_${System.currentTimeMillis()}.wav")

        val activeEngine = initTtsEngineOnMain(context, timeoutMs = 5_000L) ?: return@withContext null
        try {
            val locale = if (language == AiLanguage.INDONESIAN) Locale("id", "ID") else Locale.US
            if (activeEngine.isLanguageAvailable(locale) >= TextToSpeech.LANG_AVAILABLE) {
                activeEngine.language = locale
            } else {
                activeEngine.language = Locale.getDefault()
            }
            activeEngine.setSpeechRate(speechRate.coerceIn(0.7f, 1.5f))

            val utteranceId = "free_vo_${UUID.randomUUID()}"
            val ok = withTimeoutOrNull(20_000L) {
                suspendCancellableCoroutine<Boolean> { cont ->
                    activeEngine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(uid: String?) = Unit
                        override fun onDone(uid: String?) {
                            if (uid == utteranceId && cont.isActive) cont.resume(true)
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onError(uid: String?) {
                            if (uid == utteranceId && cont.isActive) cont.resume(false)
                        }
                        override fun onError(uid: String?, errorCode: Int) {
                            if (uid == utteranceId && cont.isActive) cont.resume(false)
                        }
                    })
                    val params = Bundle().apply {
                        putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
                    }
                    val status = activeEngine.synthesizeToFile(clean, params, outFile, utteranceId)
                    if (status != TextToSpeech.SUCCESS && cont.isActive) {
                        cont.resume(false)
                    }
                }
            } ?: false

            if (ok && outFile.exists() && outFile.length() > 44L) outFile else {
                runCatching { outFile.delete() }
                null
            }
        } finally {
            runCatching { activeEngine.stop() }
            runCatching { activeEngine.shutdown() }
        }
    }
}
