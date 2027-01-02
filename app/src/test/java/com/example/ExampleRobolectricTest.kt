package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.model.AspectRatioPreset
import com.example.model.CaptionCue
import com.example.model.ProjectJsonCodec
import com.example.model.Scene3DCameraMode
import com.example.model.Scene3DJsonCodec
import com.example.model.Scene3DMotion
import com.example.model.Scene3DParticleType
import com.example.model.Scene3DShape
import com.example.media.ProceduralCartoonRenderer
import com.example.model.Scene3DPresets
import com.example.model.Scene3DSoundMood
import com.example.model.StoryboardShot
import com.example.model.VideoClip
import com.example.model.sanitizeHexColor
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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

  @Test
  fun `scene3D codec round trips and sanitizes values`() {
    assertEquals("#38E1C6", sanitizeHexColor("38e1c6", "#000000"))
    assertEquals("#090C18", sanitizeHexColor("not-a-color", "#090C18"))
    assertEquals(Scene3DShape.SPHERE, Scene3DShape.fromId("planet"))
    assertEquals(Scene3DMotion.LAUNCH_UP, Scene3DMotion.fromId("rocket launch"))
    assertEquals(Scene3DCameraMode.ZOOM_IN, Scene3DCameraMode.fromId("zoom_dramatic"))
    assertEquals(Scene3DParticleType.FIRE, Scene3DParticleType.fromId("api"))
    assertEquals(Scene3DSoundMood.SPACE, Scene3DSoundMood.fromId("rocket"))

    val raw = JSONObject(
      """
      {
        "title": "Roket Neon",
        "summary": "Roket meluncur ke Mars",
        "backgroundColorHex": "070b1a",
        "soundMood": "space",
        "camera": { "mode": "tracking", "startRadius": 12, "endRadius": 7, "height": 4 },
        "objects": [
          { "name": "rocket_body", "shape": "cylinder", "y": 1.2, "colorHex": "#FFFFFF", "metalness": 0.9, "motionType": "launch_up" },
          { "name": "flame", "shape": "cone", "y": -0.9, "colorHex": "ff6b4a", "emissiveHex": "#FFAA00", "emissiveIntensity": 2.0, "parentName": "rocket_body" }
        ],
        "particles": [
          { "type": "fire", "colorHex": "#FF8822", "count": 999, "speed": 1.8 }
        ],
        "subtitles": [
          { "startMs": 0, "endMs": 4000, "text": "Siap meluncur!", "sfx": "drumroll" },
          { "startMs": 4000, "endMs": 99999, "text": "Wussh ke angkasa!", "sfx": "whoosh" }
        ]
      }
      """.trimIndent()
    )

    val parsed = Scene3DJsonCodec.fromJsonObject(
      json = raw,
      fallbackDurationMs = 15_000L,
      fallbackAspect = AspectRatioPreset.PORTRAIT_9_16,
    )
    assertEquals("Roket Neon", parsed.title)
    assertEquals("#070B1A", parsed.backgroundColorHex)
    assertEquals(Scene3DCameraMode.TRACKING, parsed.camera.mode)
    assertEquals(2, parsed.objects.size)
    assertEquals("rocket_body", parsed.objects[1].parentName)
    assertEquals("#FF6B4A", parsed.objects[1].colorHex)
    assertEquals(450, parsed.particles.first().count)
    assertEquals(15_000L, parsed.subtitles.last().endMs)

    val reEncoded = Scene3DJsonCodec.toJsonString(parsed)
    val reparsed = Scene3DJsonCodec.fromJsonObject(
      json = JSONObject(reEncoded),
      fallbackDurationMs = 15_000L,
      fallbackAspect = AspectRatioPreset.PORTRAIT_9_16,
    )
    assertEquals(parsed.title, reparsed.title)
    assertEquals(parsed.objects.size, reparsed.objects.size)
    assertEquals(parsed.subtitles.size, reparsed.subtitles.size)
  }

  @Test
  fun `scene3D presets build valid hierarchical scenes and round trip`() {
    assertTrue("Expected at least 4 offline 3D presets", Scene3DPresets.all.size >= 4)

    for (preset in Scene3DPresets.all) {
      val spec = preset.builder(16_000L, AspectRatioPreset.PORTRAIT_9_16)
      assertTrue("Preset ${preset.id} should have objects", spec.objects.isNotEmpty())
      assertTrue("Preset ${preset.id} should have particles", spec.particles.isNotEmpty())
      assertTrue("Preset ${preset.id} should have subtitles", spec.subtitles.isNotEmpty())

      val names = spec.objects.map { it.name }.toSet()
      for (obj in spec.objects) {
        val parent = obj.parentName
        if (!parent.isNullOrBlank()) {
          assertTrue("Preset ${preset.id}: parent '$parent' missing for '${obj.name}'", parent in names)
        }
      }

      for (cue in spec.subtitles) {
        assertTrue("Preset ${preset.id}: subtitle startMs >= 0", cue.startMs >= 0L)
        assertTrue("Preset ${preset.id}: subtitle endMs > startMs", cue.endMs > cue.startMs)
        assertTrue("Preset ${preset.id}: subtitle endMs <= durationMs", cue.endMs <= spec.durationMs)
      }
    }

    val rocket = Scene3DPresets.buildById("rocket_space", 12_000L, AspectRatioPreset.LANDSCAPE_16_9)
    assertNotNull(rocket)
    val encoded = Scene3DJsonCodec.toJsonString(rocket!!)
    val decoded = Scene3DJsonCodec.fromJsonObject(
      json = JSONObject(encoded),
      fallbackDurationMs = 12_000L,
      fallbackAspect = AspectRatioPreset.LANDSCAPE_16_9,
    )
    assertEquals(rocket.title, decoded.title)
    assertEquals(rocket.objects.size, decoded.objects.size)
    assertEquals(rocket.particles.size, decoded.particles.size)
  }

  @Test
  fun `procedural cartoon renderer infers moods and renders bitmap`() {
    fun shot(index: Int, title: String, direction: String, vo: String) = StoryboardShot(
      index = index,
      title = title,
      startMs = 0L,
      endMs = 3_000L,
      cameraCue = "Zoom",
      visualDirection = direction,
      voiceover = vo,
    )

    assertEquals(
      ProceduralCartoonRenderer.CartoonMood.SHOCK,
      ProceduralCartoonRenderer.inferMood(shot(1, "Plot Twist!", "Karakter kaget banget", "Waduh gagal total!")),
    )
    assertEquals(
      ProceduralCartoonRenderer.CartoonMood.LAUGH,
      ProceduralCartoonRenderer.inferMood(shot(2, "Komedi", "Adegannya konyol", "Ngakak banget haha")),
    )
    assertEquals(
      ProceduralCartoonRenderer.CartoonMood.COOL,
      ProceduralCartoonRenderer.inferMood(shot(3, "Intro Neon", "Robot keren", "Mode pro aktif")),
    )
    assertEquals(
      ProceduralCartoonRenderer.CartoonMood.THINK,
      ProceduralCartoonRenderer.inferMood(shot(4, "Misteri", "Lagi bingung", "Kenapa bisa begini?")),
    )
    assertEquals(
      ProceduralCartoonRenderer.CartoonMood.HAPPY,
      ProceduralCartoonRenderer.inferMood(shot(5, "Pembukaan", "Senyum ceria", "Selamat datang teman!")),
    )

    val bitmap = ProceduralCartoonRenderer.renderShotIllustration(
      shot = shot(1, "Roket Meluncur", "Robot keren di kota neon", "Siap meluncur gratis!"),
      projectTitle = "FrameCut Gratis",
      aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
      shortDim = 360,
    )
    assertNotNull(bitmap)
    assertEquals(360, bitmap.width)
    assertTrue("Expected tall portrait bitmap, got ${bitmap.height}", bitmap.height > bitmap.width)
    bitmap.recycle()
  }

  @Test
  fun `procedural cartoon renderer infers environments and hero archetypes`() {
    fun shot(title: String, direction: String, vo: String = "") = StoryboardShot(
      index = 1,
      title = title,
      startMs = 0L,
      endMs = 3_000L,
      cameraCue = "Zoom",
      visualDirection = direction,
      voiceover = vo,
    )

    val rocketShot = shot("Peluncuran Roket", "Roket terbang ke luar angkasa melewati planet")
    assertEquals(
      ProceduralCartoonRenderer.SceneEnvironment.SPACE,
      ProceduralCartoonRenderer.inferEnvironment(rocketShot, "Misi Mars"),
    )
    assertEquals(
      ProceduralCartoonRenderer.HeroArchetype.ROCKET,
      ProceduralCartoonRenderer.inferArchetype(rocketShot, "Misi Mars"),
    )

    val robotShot = shot("Robot Kota Neon", "Robot menari di jalan kota neon malam hujan")
    assertEquals(
      ProceduralCartoonRenderer.SceneEnvironment.NEON_CITY,
      ProceduralCartoonRenderer.inferEnvironment(robotShot, "Cyber Dance"),
    )
    assertEquals(
      ProceduralCartoonRenderer.HeroArchetype.ROBOT,
      ProceduralCartoonRenderer.inferArchetype(robotShot, "Cyber Dance"),
    )

    val coffeeShot = shot("Espresso Pagi", "Tuangan kopi hangat di meja kafe")
    assertEquals(
      ProceduralCartoonRenderer.SceneEnvironment.CAFE_INDOOR,
      ProceduralCartoonRenderer.inferEnvironment(coffeeShot, "Rutinitas Pagi"),
    )
    assertEquals(
      ProceduralCartoonRenderer.HeroArchetype.COFFEE,
      ProceduralCartoonRenderer.inferArchetype(coffeeShot, "Rutinitas Pagi"),
    )

    val catShot = shot("Kucing Lucu", "Anak kucing meong loncat kaget")
    assertEquals(
      ProceduralCartoonRenderer.HeroArchetype.CAT,
      ProceduralCartoonRenderer.inferArchetype(catShot, "Komedi Kucing"),
    )

    listOf(rocketShot, robotShot, coffeeShot, catShot).forEach { s ->
      val bmp = ProceduralCartoonRenderer.renderShotIllustration(
        shot = s,
        projectTitle = s.title,
        aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
        shortDim = 360,
      )
      assertNotNull(bmp)
      assertEquals(360, bmp.width)
      val firstPixel = bmp.getPixel(0, 0)
      var variedPixels = 0
      for (y in 0 until bmp.height step 24) {
        for (x in 0 until bmp.width step 24) {
          if (bmp.getPixel(x, y) != firstPixel) variedPixels++
        }
      }
      assertTrue("Expected rich non-blank illustration for ${s.title}", variedPixels > 10)
      bmp.recycle()
    }
  }
}
