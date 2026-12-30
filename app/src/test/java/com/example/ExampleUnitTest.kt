package com.example

import com.example.model.AiLanguage
import com.example.model.AiVoice
import com.example.model.CaptionCue
import com.example.model.ClipTransition
import com.example.model.ExportQuality
import com.example.model.VideoClip
import com.example.model.VideoProject
import com.example.model.WatermarkPosition
import com.example.model.buildSrtContent
import com.example.model.formatDurationShort
import com.example.model.formatSrtTimestamp
import com.example.model.formatTimecode
import org.junit.Assert.assertEquals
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
}
