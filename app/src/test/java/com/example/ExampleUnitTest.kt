package com.example

import com.example.ai.StoryboardBlueprint
import com.example.ai.computeLocalScene3DAudit
import com.example.ai.computeLocalStoryboardAudit
import com.example.ai.deduplicateErrorMessages
import com.example.ai.isJsonTruncationOrStreamError
import com.example.ai.isTransientAiFailure
import com.example.ai.normalizeChatHistory
import com.example.ai.repairTruncatedJsonIfNeeded
import com.example.ai.sanitizeJsonResponse
import com.example.media.ComedySfxSynthesizer
import com.example.media.ComedySfxType
import com.example.media.DeviceReadinessTier
import com.example.media.DeviceSpecsHelper
import com.example.media.RenderedVideoRegistry
import com.example.media.ShotCameraMotion
import com.example.media.StoryboardAudioMixer
import com.example.media.VideoMediaHelper
import com.example.media.computeCameraMotionFrame
import com.example.media.inferShotMotion
import com.example.media.inferShotSfx
import com.example.model.AiLanguage
import com.example.model.AiVoice
import com.example.model.AspectRatioPreset
import com.example.model.CaptionCue
import com.example.model.ClipTransition
import com.example.model.DirectorChatMessage
import com.example.model.EditorTool
import com.example.model.ExportQuality
import com.example.model.FilterPreset
import com.example.model.RobotEngineMode
import com.example.model.Scene3DCameraConfig
import com.example.model.Scene3DObject
import com.example.model.Scene3DParticleEffect
import com.example.model.Scene3DParticleType
import com.example.model.Scene3DShape
import com.example.model.Scene3DSpec
import com.example.model.Scene3DSubtitleCue
import com.example.model.SpeedCurvePreset
import com.example.model.StoryboardShot
import com.example.model.VideoClip
import com.example.model.VideoProject
import com.example.model.WatermarkPosition
import com.example.model.buildAutoProduceInitialSteps
import com.example.model.buildSrtContent
import com.example.model.computeSpeedCurveMultiplier
import com.example.model.determineRobotPipelineLabel
import com.example.model.formatDurationShort
import com.example.model.formatSrtTimestamp
import com.example.model.formatTimecode
import com.example.model.promptRequestsNarration
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

  @Test
  fun formatTimecode_formatsMinutesSecondsCentiseconds() {
    assertEquals("00:00.00", formatTimecode(-500L))
    assertEquals("00:05.25", formatTimecode(5_250L))
    assertEquals("01:02.09", formatTimecode(62_090L))
  }

  @Test
  fun formatDurationShort_formatsSecondsAndMinutes() {
    assertEquals("0s", formatDurationShort(0L))
    assertEquals("15s", formatDurationShort(15_000L))
    assertEquals("1:05", formatDurationShort(65_000L))
  }

  @Test
  fun formatSrtTimestamp_formatsHoursMinutesSecondsMillis() {
    assertEquals("00:00:00,000", formatSrtTimestamp(0L))
    assertEquals("01:02:03,456", formatSrtTimestamp(3_723_456L))
  }

  @Test
  fun buildSrtContent_sortsAndEnforcesMinimumDuration() {
    val cues = listOf(
      CaptionCue(id = "2", startMs = 4_000L, endMs = 4_100L, text = "  Kedua  "),
      CaptionCue(id = "1", startMs = 1_000L, endMs = 3_500L, text = "Pertama"),
    )
    val srt = buildSrtContent(cues)
    assertTrue(srt.startsWith("1\n00:00:01,000 --> 00:00:03,500\nPertama\n"))
    assertTrue(srt.contains("2\n00:00:04,000 --> 00:00:04,500\nKedua\n"))
    assertEquals("", buildSrtContent(emptyList()))
  }

  @Test
  fun enumParsers_resolveExpectedIdsAndFallbacks() {
    assertEquals(ExportQuality.HD_720P, ExportQuality.fromId("720P"))
    assertEquals(ExportQuality.FHD_1080P, ExportQuality.fromId("1080p"))
    assertEquals(ExportQuality.HD_720P, ExportQuality.fromId("unknown"))

    assertEquals(ClipTransition.FADE_BLACK, ClipTransition.fromId("FADE_BLACK"))
    assertEquals(ClipTransition.NONE, ClipTransition.fromId("bad"))

    assertEquals(WatermarkPosition.BOTTOM_LEFT, WatermarkPosition.fromId("bottom_left"))
    assertEquals(WatermarkPosition.TOP_RIGHT, WatermarkPosition.fromId(null))

    assertEquals(AiLanguage.ENGLISH, AiLanguage.fromCode("en-US"))
    assertEquals(AiLanguage.INDONESIAN, AiLanguage.fromCode("xx"))

    assertEquals(AiVoice.CHARON, AiVoice.fromName("charon"))
    assertEquals(AiVoice.KORE, AiVoice.fromName("missing"))
  }

  @Test
  fun videoProject_totalSequenceDurationSumsMultiClipTrims() {
    val single = VideoProject(title = "Single", trimStartMs = 2_000L, trimEndMs = 9_000L)
    assertEquals(7_000L, single.totalSequenceDurationMs)

    val multi = VideoProject(
      title = "Multi",
      clips = listOf(
        VideoClip(uri = "content://a", title = "A", durationMs = 10_000L, trimStartMs = 1_000L, trimEndMs = 6_000L),
        VideoClip(uri = "content://b", title = "B", durationMs = 8_000L, trimStartMs = 2_000L, trimEndMs = 5_000L),
      ),
    )
    assertEquals(8_000L, multi.totalSequenceDurationMs)
  }

  @Test
  fun normalizeChatHistory_enforcesUserStartAlternationAndModelEnd() {
    val raw = listOf(
      DirectorChatMessage(isUser = false, text = "leading model"),
      DirectorChatMessage(isUser = true, text = "first user"),
      DirectorChatMessage(isUser = true, text = "second user"),
      DirectorChatMessage(isUser = false, text = "model reply"),
      DirectorChatMessage(isUser = false, text = "   ", isStreaming = true),
      DirectorChatMessage(isUser = true, text = "dangling user"),
    )
    val normalized = normalizeChatHistory(raw)
    assertEquals(2, normalized.size)
    assertEquals(true to "first user\n\nsecond user", normalized[0])
    assertEquals(false to "model reply", normalized[1])
  }

  @Test
  fun ttsAudioHelpers_detectWavAndParseSampleRate() {
    assertEquals(16_000, VideoMediaHelper.parseSampleRateFromMimeType("audio/L16;rate=16000"))
    assertEquals(24_000, VideoMediaHelper.parseSampleRateFromMimeType("audio/pcm; codec=pcm; rate=24000"))
    assertEquals(24_000, VideoMediaHelper.parseSampleRateFromMimeType("audio/wav"))

    val wavHeader = "RIFF\u0024\u0000\u0000\u0000WAVEfmt ".toByteArray(Charsets.US_ASCII)
    val rawPcm = byteArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11)
    assertTrue(VideoMediaHelper.isWavContainer(wavHeader))
    assertFalse(VideoMediaHelper.isWavContainer(rawPcm))
  }

  @Test
  fun aiErrorHelpers_deduplicateAndClassifyTruncatedEofErrors() {
    val eofCause = IllegalStateException(
      "Expected end of the object '}', but had 'EOF' instead at path: $"
    )
    val wrapped = RuntimeException("Something unexpected happened.", eofCause)

    val messages = deduplicateErrorMessages(wrapped)
    assertEquals(
      listOf(
        "Something unexpected happened.",
        "Expected end of the object '}', but had 'EOF' instead at path: $",
      ),
      messages,
    )
    assertTrue(isJsonTruncationOrStreamError(wrapped))
    assertTrue(isTransientAiFailure(wrapped))

    val appCheckError = RuntimeException("HTTP 403 App Check token invalid: unexpected EOF")
    assertFalse(isJsonTruncationOrStreamError(appCheckError))
    assertFalse(isTransientAiFailure(appCheckError))

    val invalidArgError = RuntimeException("INVALID_ARGUMENT (400): malformed schema")
    assertFalse(isJsonTruncationOrStreamError(invalidArgError))
    assertFalse(isTransientAiFailure(invalidArgError))
  }

  @Test
  fun jsonSanitizer_stripsMarkdownFencesAndTrailingCommas() {
    val wrapped = "\uFEFFBerikut hasilnya:\n```json\n{\"title\":\"Lucu\",\"shots\":[{\"index\":1,},],}\n```\nSelesai."
    assertEquals("{\"title\":\"Lucu\",\"shots\":[{\"index\":1}]}", sanitizeJsonResponse(wrapped))

    val plainWithFence = "```{\"hook\":\"Tunggu!\",}```"
    assertEquals("{\"hook\":\"Tunggu!\"}", sanitizeJsonResponse(plainWithFence))
  }

  @Test
  fun jsonRepair_closesTruncatedStringsKeysAndBrackets() {
    val truncatedInString = "{\"title\":\"Video Lucu\",\"shots\":[{\"index\":1,\"cameraCue\":\"Close"
    assertEquals(
      "{\"title\":\"Video Lucu\",\"shots\":[{\"index\":1,\"cameraCue\":\"Close\"}]}",
      repairTruncatedJsonIfNeeded(truncatedInString),
    )

    val truncatedAfterColon = "{\"title\":\"Video Lucu\",\"hook\":"
    assertEquals("{\"title\":\"Video Lucu\"}", repairTruncatedJsonIfNeeded(truncatedAfterColon))

    val truncatedAfterKey = "{\"title\":\"Video Lucu\",\"ho"
    assertEquals("{\"title\":\"Video Lucu\"}", repairTruncatedJsonIfNeeded(truncatedAfterKey))

    val truncatedAfterComma = "{\"title\":\"Tes\",\"shots\":[{\"index\":1},"
    assertEquals("{\"title\":\"Tes\",\"shots\":[{\"index\":1}]}", repairTruncatedJsonIfNeeded(truncatedAfterComma))

    assertEquals(null, repairTruncatedJsonIfNeeded("no json object here"))
  }

  @Test
  fun storyboardMotionAndSfx_inferAndSynthesizeAudiblePcm() {
    val funnyShot = StoryboardShot(
      index = 1,
      title = "Plot Twist Lucu",
      startMs = 0L,
      endMs = 3_000L,
      cameraCue = "Shake cepat",
      visualDirection = "Ekspresi kaget dan jatuh konyol",
      voiceover = "Eh ternyata boing!",
    )
    assertEquals(ShotCameraMotion.COMEDY_SHAKE, inferShotMotion(funnyShot))
    assertEquals(ComedySfxType.BOING, inferShotSfx(funnyShot))

    val laughShot = funnyShot.copy(index = 2, title = "Penutup", cameraCue = "Zoom hook", visualDirection = "Semua ngakak tertawa", voiceover = "Haha lucu banget")
    assertEquals(ComedySfxType.LAUGH, inferShotSfx(laughShot))

    val zoomShot = funnyShot.copy(index = 3, title = "Hook", cameraCue = "Fast zoom in", visualDirection = "Wajah fokus", voiceover = "Lihat ini")
    assertEquals(ShotCameraMotion.FAST_ZOOM_IN, inferShotMotion(zoomShot))

    val shakePeak = computeCameraMotionFrame(ShotCameraMotion.COMEDY_SHAKE, 0.05f)
    assertTrue(shakePeak.showSpeedLines)
    assertTrue(shakePeak.scale > 1.1f)

    val zoomEnd = computeCameraMotionFrame(ShotCameraMotion.FAST_ZOOM_IN, 1.0f)
    assertTrue(zoomEnd.scale > 1.2f)

    ComedySfxType.entries.forEach { type ->
      val pcm = ComedySfxSynthesizer.synthesizeSfxPcm(type, sampleRate = 24_000)
      assertTrue("PCM for $type should not be empty", pcm.size > 1_000)
      val peak = pcm.maxOf { kotlin.math.abs(it.toInt()) }
      assertTrue("PCM for $type should be audible (peak=$peak)", peak > 2_000)
    }
  }

  @Test
  fun wavParser_handlesStereoDownmixResamplingJunkChunksAndInvalidInputs() {
    fun buildWav(
      channels: Int,
      sampleRate: Int,
      frames: ShortArray,
      extraChunksBeforeFmt: List<Pair<String, ByteArray>> = emptyList(),
    ): ByteArray {
      val dataBytes = ByteBuffer.allocate(frames.size * 2).order(ByteOrder.LITTLE_ENDIAN)
      frames.forEach { dataBytes.putShort(it) }
      val dataPayload = dataBytes.array()

      val fmtPayload = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).apply {
        putShort(1) // PCM
        putShort(channels.toShort())
        putInt(sampleRate)
        putInt(sampleRate * channels * 2) // byteRate
        putShort((channels * 2).toShort()) // blockAlign
        putShort(16) // bitsPerSample
      }.array()

      val bodySize = 4 +
        extraChunksBeforeFmt.sumOf { 8 + it.second.size + (it.second.size % 2) } +
        (8 + fmtPayload.size) +
        (8 + dataPayload.size)

      return ByteBuffer.allocate(8 + bodySize).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray(Charsets.US_ASCII))
        putInt(bodySize)
        put("WAVE".toByteArray(Charsets.US_ASCII))
        extraChunksBeforeFmt.forEach { (id, payload) ->
          put(id.toByteArray(Charsets.US_ASCII))
          putInt(payload.size)
          put(payload)
          if (payload.size % 2 == 1) put(0)
        }
        put("fmt ".toByteArray(Charsets.US_ASCII))
        putInt(fmtPayload.size)
        put(fmtPayload)
        put("data".toByteArray(Charsets.US_ASCII))
        putInt(dataPayload.size)
        put(dataPayload)
      }.array()
    }

    // 1. Standard stereo 16-bit PCM WAV at 16kHz -> resampled to 32kHz mono
    val stereoFrames = shortArrayOf(
      1000, 3000,   // avg 2000
      -2000, 2000,  // avg 0
      4000, 4000,   // avg 4000
      -4000, -4000, // avg -4000
    )
    val stereoWav = buildWav(channels = 2, sampleRate = 16_000, frames = stereoFrames)
    val stereoPcm = StoryboardAudioMixer.parseWavToMonoPcmBytes(stereoWav, targetSampleRate = 32_000)
    assertNotNull(stereoPcm)
    assertEquals(8, stereoPcm!!.size)
    assertEquals(2000.toShort(), stereoPcm[0])

    // 2. WAV with odd-sized JUNK chunk before fmt/data (tests dynamic chunk walking + pad byte)
    val monoFrames = shortArrayOf(1200, 2400, 3600, 4800)
    val junkWav = buildWav(
      channels = 1,
      sampleRate = 24_000,
      frames = monoFrames,
      extraChunksBeforeFmt = listOf("JUNK" to byteArrayOf(1, 2, 3, 4, 5)), // odd size = 5
    )
    val junkPcm = StoryboardAudioMixer.parseWavToMonoPcmBytes(junkWav, targetSampleRate = 24_000)
    assertNotNull(junkPcm)
    assertEquals(4, junkPcm!!.size)
    assertEquals(1200.toShort(), junkPcm[0])
    assertEquals(4800.toShort(), junkPcm[3])

    // 3. Invalid / truncated headers return null
    assertNull(StoryboardAudioMixer.parseWavToMonoPcmBytes(ByteArray(10), 24_000))
    assertNull(StoryboardAudioMixer.parseWavToMonoPcmBytes(ByteArray(64) { 0x41 }, 24_000))
  }

  @Test
  fun computeInSampleSize_handlesSmallLargeAndInvalidDimensions() {
    assertEquals(1, VideoMediaHelper.computeInSampleSize(0, 1080, 1280))
    assertEquals(1, VideoMediaHelper.computeInSampleSize(1920, -1, 1280))
    assertEquals(1, VideoMediaHelper.computeInSampleSize(1080, 720, 0))
    assertEquals(1, VideoMediaHelper.computeInSampleSize(1280, 720, 1280))
    assertEquals(1, VideoMediaHelper.computeInSampleSize(1800, 1000, 1280))
    assertEquals(2, VideoMediaHelper.computeInSampleSize(3000, 2000, 1280))
    assertEquals(4, VideoMediaHelper.computeInSampleSize(4000, 3000, 1280))
    assertEquals(8, VideoMediaHelper.computeInSampleSize(8000, 6000, 1280))
  }

  @Test
  fun autoProduceInitialSteps_buildsExpectedPipelines() {
    val twoDExport = buildAutoProduceInitialSteps(is3D = false, autoExportMp4 = true)
    assertEquals(6, twoDExport.size)
    assertEquals("export", twoDExport.last().id)

    val twoDNoExport = buildAutoProduceInitialSteps(is3D = false, autoExportMp4 = false)
    assertEquals(5, twoDNoExport.size)
    assertFalse(twoDNoExport.any { it.id == "export" })

    val threeD = buildAutoProduceInitialSteps(is3D = true, autoExportMp4 = true)
    assertEquals(5, threeD.size)
    assertFalse(threeD.any { it.id == "export" })
  }

  @Test
  fun localAudits_computeHonestUnverifiedScorecards() {
    val richBlueprint = StoryboardBlueprint(
      title = "Roket Lucu ke Mars",
      summary = "Petualangan komedi luar angkasa",
      hook = "Jangan kedip, roket ini salah arah ke bulan!",
      durationMs = 15_000L,
      aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
      filterPreset = FilterPreset.CINEMATIC,
      musicMood = "energi komedi ceria",
      shots = (1..5).map { idx ->
        StoryboardShot(
          index = idx,
          title = "Adegan $idx",
          startMs = (idx - 1) * 3_000L,
          endMs = idx * 3_000L,
          cameraCue = "Zoom in cepat",
          visualDirection = "Roket terbang melewati planet",
          voiceover = "Ini kalimat narasi nomor $idx yang seru!",
        )
      },
      captions = (1..4).map { idx ->
        CaptionCue(id = "c$idx", startMs = (idx - 1) * 3_000L, endMs = idx * 3_000L, text = "Sub $idx")
      },
    )
    val richAudit = computeLocalStoryboardAudit(richBlueprint)
    assertFalse(richAudit.isAiVerified)
    assertEquals(9.0f, richAudit.overallScore, 0.01f)

    val emptyBlueprint = StoryboardBlueprint(
      title = "Kosong",
      summary = "",
      hook = "",
      durationMs = 10_000L,
      aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
      filterPreset = FilterPreset.ORIGINAL,
      musicMood = "",
      shots = emptyList(),
      captions = emptyList(),
    )
    val emptyAudit = computeLocalStoryboardAudit(emptyBlueprint)
    assertFalse(emptyAudit.isAiVerified)
    assertTrue("Expected low score for empty blueprint, got ${emptyAudit.overallScore}", emptyAudit.overallScore < 6.0f)

    val richSpec = Scene3DSpec(
      title = "Kota Neon Robot",
      summary = "Robot menari di kota neon",
      durationMs = 15_000L,
      camera = Scene3DCameraConfig(speed = 0.8f),
      objects = (1..8).map { idx -> Scene3DObject(name = "obj_$idx", shape = Scene3DShape.BOX) },
      particles = listOf(Scene3DParticleEffect(type = Scene3DParticleType.FIRE)),
      subtitles = (1..3).map { idx ->
        Scene3DSubtitleCue(startMs = (idx - 1) * 4_000L, endMs = idx * 4_000L, text = "Baris $idx", sfx = "whoosh")
      },
    )
    val rich3DAudit = computeLocalScene3DAudit(richSpec)
    assertFalse(rich3DAudit.isAiVerified)
    assertEquals(9.0f, rich3DAudit.overallScore, 0.01f)
  }

  @Test
  fun ambientBedSynthesizer_generatesAudibleMoodMatchedPcm() {
    val funnyBed = StoryboardAudioMixer.synthesizeAmbientBedPcm(
      durationMs = 2_000L,
      moodHint = "lucu komedi ceria",
      sampleRate = 24_000,
    )
    val neonBed = StoryboardAudioMixer.synthesizeAmbientBedPcm(
      durationMs = 2_000L,
      moodHint = "neon cyber robot",
      sampleRate = 24_000,
    )
    assertEquals(48_000, funnyBed.size)
    assertEquals(48_000, neonBed.size)

    val funnyPeak = funnyBed.maxOf { kotlin.math.abs(it.toInt()) }
    val neonPeak = neonBed.maxOf { kotlin.math.abs(it.toInt()) }
    assertTrue("Funny bed should be audible (peak=$funnyPeak)", funnyPeak > 500)
    assertTrue("Neon bed should be audible (peak=$neonPeak)", neonPeak > 500)

    // Verify different moods actually produce different waveforms
    val diffCount = funnyBed.indices.count { funnyBed[it] != neonBed[it] }
    assertTrue("Expected distinct waveforms across moods", diffCount > 10_000)
  }

  @Test
  fun deviceSpecsHelper_computesReadinessTierAndFormatsBytes() {
    val gb = 1024L * 1024L * 1024L
    assertEquals(
      DeviceReadinessTier.OPTIMAL,
      DeviceSpecsHelper.computeReadinessTier(
        totalRamBytes = 8L * gb,
        freeStorageBytes = 10L * gb,
        apiLevel = 34,
        is64Bit = true,
      ),
    )
    assertEquals(
      DeviceReadinessTier.READY_HD,
      DeviceSpecsHelper.computeReadinessTier(
        totalRamBytes = 6L * gb,
        freeStorageBytes = 2L * gb,
        apiLevel = 29,
        is64Bit = true,
      ),
    )
    assertEquals(
      DeviceReadinessTier.LIGHT_MODE,
      DeviceSpecsHelper.computeReadinessTier(
        totalRamBytes = 4L * gb,
        freeStorageBytes = 1L * gb,
        apiLevel = 26,
        is64Bit = false,
      ),
    )

    assertEquals("0 B", DeviceSpecsHelper.formatStorageBytes(-10L))
    assertEquals("512 B", DeviceSpecsHelper.formatStorageBytes(512L))
    assertEquals("12 KB", DeviceSpecsHelper.formatStorageBytes(12L * 1024L))
    assertEquals("4.5 MB", DeviceSpecsHelper.formatStorageBytes((4.5 * 1024 * 1024).toLong()))
    assertEquals("8.0 GB", DeviceSpecsHelper.formatStorageBytes(8L * gb))
  }

  @Test
  fun proFiltersAndSpeedCurves_parseAndStayWithinBounds() {
    assertEquals(11, FilterPreset.entries.size)
    assertEquals(FilterPreset.CYBER_NEON, FilterPreset.fromId("CYBER_NEON"))
    assertEquals(FilterPreset.GOLDEN_HOUR, FilterPreset.fromId("golden_hour"))
    assertEquals(FilterPreset.PASTEL_SOFT, FilterPreset.fromId("Pastel Soft"))
    assertEquals(FilterPreset.HDR_CRISP, FilterPreset.fromId("hdr_crisp"))

    assertEquals(SpeedCurvePreset.HERO_SLOWMO, SpeedCurvePreset.fromId("hero_slowmo"))
    assertEquals(SpeedCurvePreset.NORMAL, SpeedCurvePreset.fromId("unknown"))

    SpeedCurvePreset.entries.forEach { preset ->
      listOf(-0.2f, 0f, 0.25f, 0.5f, 0.75f, 1.0f, 1.5f).forEach { progress ->
        val m = computeSpeedCurveMultiplier(preset, progress)
        assertTrue("Expected $preset multiplier in [0.5, 2.0], got $m", m in 0.5f..2.0f)
      }
    }
    assertEquals(0.5f, computeSpeedCurveMultiplier(SpeedCurvePreset.HERO_SLOWMO, 0.5f), 0.01f)
    assertEquals(1.0f, computeSpeedCurveMultiplier(SpeedCurvePreset.NORMAL, 0.5f), 0.01f)
    assertTrue(computeSpeedCurveMultiplier(SpeedCurvePreset.FLASH_IN, 0f) > 1.5f)
  }

  @Test
  fun renderedVideoRegistry_derivesCleanTitlesFromFilenames() {
    assertEquals(
      "3D Kota Neon",
      RenderedVideoRegistry.deriveTitleFromFileName("framecut_3d_kota_neon_20270102_120000.mp4"),
    )
    assertEquals(
      "Video Lucu AI HD",
      RenderedVideoRegistry.deriveTitleFromFileName("framecut_video-lucu_ai_hd_1735800000000.mp4"),
    )
    assertEquals(
      "Video FrameCut",
      RenderedVideoRegistry.deriveTitleFromFileName("framecut_1735800000000.mp4"),
    )
    assertEquals(
      "Video FrameCut",
      RenderedVideoRegistry.deriveTitleFromFileName("   .mp4"),
    )
  }

  @Test
  fun robotEditorHelpers_routeMaterialsAndDetectNarration() {
    assertEquals("Video Otomatis dari Teks", determineRobotPipelineLabel(0, 0, RobotEngineMode.AUTO))
    assertEquals("Film 3 Foto + Narasi MP4", determineRobotPipelineLabel(3, 0, RobotEngineMode.AUTO))
    assertEquals("Edit Video AI + MP4", determineRobotPipelineLabel(0, 1, RobotEngineMode.AUTO))
    assertEquals("Gabung 2 Video AI + MP4", determineRobotPipelineLabel(1, 2, RobotEngineMode.AUTO))
    assertEquals("Animasi 3D WebGL", determineRobotPipelineLabel(0, 0, RobotEngineMode.ANIMATION_3D))

    assertEquals(RobotEngineMode.ANIMATION_3D, RobotEngineMode.fromId("animation_3d"))
    assertEquals(RobotEngineMode.AUTO, RobotEngineMode.fromId("unknown"))

    assertTrue(promptRequestsNarration("Buatkan narasi suara ceria tentang kopi"))
    assertTrue(promptRequestsNarration("Add voiceover explaining the steps"))
    assertFalse(promptRequestsNarration("Potong cepat warna teal dan coral"))

    assertEquals("Robot AI", EditorTool.AI.label)
    assertEquals("Potong", EditorTool.TRIM.label)
    assertEquals("Subtitle", EditorTool.CAPTIONS.label)
    assertEquals("Warna", EditorTool.COLOR.label)
  }
}
