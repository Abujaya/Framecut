package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.model.CaptionCue
import com.example.model.ProjectJsonCodec
import com.example.model.VideoClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun `project json codec round trips clips and captions`() {
    val clips = listOf(
      VideoClip(
        id = "c1",
        uri = "content://media/video/1",
        title = "Opening",
        durationMs = 12_000L,
        trimStartMs = 1_000L,
        trimEndMs = 9_000L,
        width = 1080,
        height = 1920,
      ),
      VideoClip(
        id = "c2",
        uri = "content://media/video/2",
        title = "Closing",
        durationMs = 8_000L,
        trimStartMs = 0L,
        trimEndMs = 7_500L,
        width = 1920,
        height = 1080,
      ),
    )
    val decodedClips = ProjectJsonCodec.decodeClips(ProjectJsonCodec.encodeClips(clips))
    assertEquals(2, decodedClips.size)
    assertEquals("c1", decodedClips[0].id)
    assertEquals(8_000L, decodedClips[0].trimmedDurationMs)
    assertEquals("Closing", decodedClips[1].title)

    val captions = listOf(
      CaptionCue(id = "q1", startMs = 500L, endMs = 2_500L, text = "Halo dunia", highlight = true),
      CaptionCue(id = "q2", startMs = 2_600L, endMs = 5_000L, text = "FrameCut siap"),
    )
    val decodedCaptions = ProjectJsonCodec.decodeCaptions(ProjectJsonCodec.encodeCaptions(captions))
    assertEquals(2, decodedCaptions.size)
    assertEquals("Halo dunia", decodedCaptions[0].text)
    assertTrue(decodedCaptions[0].highlight)
    assertEquals(5_000L, decodedCaptions[1].endMs)
  }
}
