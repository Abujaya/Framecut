package com.example.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class DirectorVisualStyle(val label: String) {
    STORYBOARD_2D("2D Storyboard"),
    ANIMATION_3D("3D Animation (Three.js)"),
}

enum class Scene3DShape(val id: String) {
    BOX("box"),
    SPHERE("sphere"),
    CYLINDER("cylinder"),
    CONE("cone"),
    TORUS("torus"),
    OCTAHEDRON("octahedron"),
    ICOSAHEDRON("icosahedron"),
    DODECAHEDRON("dodecahedron"),
    RING("ring"),
    CAPSULE("capsule"),
    PLANE("plane");

    companion object {
        fun fromId(raw: String?): Scene3DShape {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.id == clean } ?: when {
                "cube" in clean || "block" in clean || "kotak" in clean || "gedung" in clean -> BOX
                "ball" in clean || "planet" in clean || "bola" in clean || "orb" in clean -> SPHERE
                "tube" in clean || "pillar" in clean || "body" in clean || "tabung" in clean -> CYLINDER
                "pyramid" in clean || "nose" in clean || "kerucut" in clean || "api" in clean -> CONE
                "donut" in clean || "ring" in clean || "cincin" in clean -> TORUS
                "diamond" in clean || "crystal" in clean || "kristal" in clean -> OCTAHEDRON
                else -> BOX
            }
        }
    }
}

enum class Scene3DMotion(val id: String) {
    NONE("none"),
    SPIN("spin"),
    FLOAT("float"),
    BOUNCE("bounce"),
    ORBIT("orbit"),
    LAUNCH_UP("launch_up"),
    DANCE("dance"),
    PULSE("pulse"),
    SWAY("sway");

    companion object {
        fun fromId(raw: String?): Scene3DMotion {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.id == clean } ?: when {
                "rotate" in clean || "putar" in clean -> SPIN
                "hover" in clean || "drift" in clean || "melayang" in clean -> FLOAT
                "jump" in clean || "lompat" in clean || "mantul" in clean -> BOUNCE
                "rocket" in clean || "launch" in clean || "naik" in clean || "terbang" in clean -> LAUNCH_UP
                "groove" in clean || "joget" in clean || "tari" in clean -> DANCE
                "glow" in clean || "blink" in clean || "detak" in clean -> PULSE
                "wave" in clean || "goyang" in clean -> SWAY
                else -> FLOAT
            }
        }
    }
}

enum class Scene3DCameraMode(val id: String, val label: String) {
    ORBIT("orbit", "Orbit 360°"),
    ZOOM_IN("zoom_in", "Zoom Dramatis"),
    TRACKING("tracking", "Tracking"),
    FLYBY("flyby", "Flyby Sinematik"),
    SHAKE_ZOOM("shake_zoom", "Shake Punch");

    companion object {
        fun fromId(raw: String?): Scene3DCameraMode {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.id == clean } ?: when {
                "zoom" in clean -> ZOOM_IN
                "track" in clean || "follow" in clean -> TRACKING
                "fly" in clean || "pan" in clean -> FLYBY
                "shake" in clean -> SHAKE_ZOOM
                else -> ORBIT
            }
        }
    }
}

enum class Scene3DParticleType(val id: String) {
    STARS("stars"),
    FIRE("fire"),
    SPARKS("sparks"),
    CONFETTI("confetti"),
    NEON_RAIN("neon_rain"),
    SMOKE("smoke");

    companion object {
        fun fromId(raw: String?): Scene3DParticleType {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.id == clean } ?: when {
                "flame" in clean || "exhaust" in clean || "api" in clean -> FIRE
                "rain" in clean || "hujan" in clean -> NEON_RAIN
                "spark" in clean || "percik" in clean -> SPARKS
                "smoke" in clean || "asap" in clean -> SMOKE
                "confetti" in clean || "party" in clean -> CONFETTI
                else -> STARS
            }
        }
    }
}

enum class Scene3DSoundMood(val id: String, val label: String) {
    SPACE("space", "Luar Angkasa"),
    NEON("neon", "Synth Neon"),
    COMEDY("comedy", "Komedi Ceria"),
    HEROIC("heroic", "Epik Heroik"),
    CALM("calm", "Santai Ambient");

    companion object {
        fun fromId(raw: String?): Scene3DSoundMood {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.id == clean } ?: when {
                "space" in clean || "rocket" in clean || "roket" in clean || "sci" in clean -> SPACE
                "neon" in clean || "cyber" in clean || "robot" in clean -> NEON
                "funny" in clean || "lucu" in clean || "party" in clean -> COMEDY
                "epic" in clean || "action" in clean -> HEROIC
                else -> NEON
            }
        }
    }
}

data class Scene3DObject(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val shape: Scene3DShape,
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val scaleZ: Float = 1f,
    val rotX: Float = 0f,
    val rotY: Float = 0f,
    val rotZ: Float = 0f,
    val colorHex: String = "#38E1C6",
    val emissiveHex: String = "#000000",
    val emissiveIntensity: Float = 0f,
    val metalness: Float = 0.35f,
    val roughness: Float = 0.45f,
    val opacity: Float = 1f,
    val motionType: Scene3DMotion = Scene3DMotion.FLOAT,
    val motionSpeed: Float = 1f,
    val motionAmp: Float = 0.4f,
    val parentName: String? = null,
)

data class Scene3DParticleEffect(
    val type: Scene3DParticleType,
    val colorHex: String = "#FFAA44",
    val count: Int = 120,
    val originX: Float = 0f,
    val originY: Float = 0f,
    val originZ: Float = 0f,
    val speed: Float = 1.0f,
)

data class Scene3DCameraConfig(
    val mode: Scene3DCameraMode = Scene3DCameraMode.ORBIT,
    val startRadius: Float = 11f,
    val endRadius: Float = 7.5f,
    val height: Float = 4.2f,
    val fov: Float = 52f,
    val speed: Float = 0.65f,
    val lookAtY: Float = 1.4f,
)

data class Scene3DSubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val sfx: String = "pop",
)

data class Scene3DSpec(
    val title: String,
    val summary: String,
    val durationMs: Long = 15_000L,
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.PORTRAIT_9_16,
    val backgroundColorHex: String = "#090C18",
    val fogColorHex: String = "#0B1024",
    val fogDensity: Float = 0.025f,
    val ambientLightColorHex: String = "#8CA4FF",
    val ambientIntensity: Float = 0.7f,
    val keyLightColorHex: String = "#FFFFFF",
    val keyLightIntensity: Float = 1.9f,
    val keyLightX: Float = 8f,
    val keyLightY: Float = 14f,
    val keyLightZ: Float = 9f,
    val accentLightColorHex: String = "#38E1C6",
    val accentLightIntensity: Float = 1.6f,
    val accentLightX: Float = -7f,
    val accentLightY: Float = 5f,
    val accentLightZ: Float = -6f,
    val groundVisible: Boolean = true,
    val groundColorHex: String = "#11162B",
    val groundGridColorHex: String = "#274060",
    val soundMood: Scene3DSoundMood = Scene3DSoundMood.NEON,
    val camera: Scene3DCameraConfig = Scene3DCameraConfig(),
    val objects: List<Scene3DObject> = emptyList(),
    val particles: List<Scene3DParticleEffect> = emptyList(),
    val subtitles: List<Scene3DSubtitleCue> = emptyList(),
)

private val HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6}$")
private val HEX_COLOR_NO_HASH_REGEX = Regex("^[0-9A-Fa-f]{6}$")

fun sanitizeHexColor(raw: String?, fallback: String): String {
    val clean = raw?.trim().orEmpty()
    return when {
        HEX_COLOR_REGEX.matches(clean) -> clean.uppercase()
        HEX_COLOR_NO_HASH_REGEX.matches(clean) -> "#${clean.uppercase()}"
        else -> fallback
    }
}

object Scene3DJsonCodec {

    fun toJsonString(spec: Scene3DSpec): String {
        val root = JSONObject()
            .put("title", spec.title)
            .put("summary", spec.summary)
            .put("durationMs", spec.durationMs)
            .put("aspectRatio", spec.aspectRatio.id)
            .put("backgroundColorHex", sanitizeHexColor(spec.backgroundColorHex, "#090C18"))
            .put("fogColorHex", sanitizeHexColor(spec.fogColorHex, "#0B1024"))
            .put("fogDensity", spec.fogDensity.coerceIn(0f, 0.12f).toDouble())
            .put("ambientLightColorHex", sanitizeHexColor(spec.ambientLightColorHex, "#8CA4FF"))
            .put("ambientIntensity", spec.ambientIntensity.coerceIn(0.1f, 2.5f).toDouble())
            .put("keyLightColorHex", sanitizeHexColor(spec.keyLightColorHex, "#FFFFFF"))
            .put("keyLightIntensity", spec.keyLightIntensity.coerceIn(0.2f, 4.0f).toDouble())
            .put("keyLightX", spec.keyLightX.toDouble())
            .put("keyLightY", spec.keyLightY.toDouble())
            .put("keyLightZ", spec.keyLightZ.toDouble())
            .put("accentLightColorHex", sanitizeHexColor(spec.accentLightColorHex, "#38E1C6"))
            .put("accentLightIntensity", spec.accentLightIntensity.coerceIn(0f, 4.0f).toDouble())
            .put("accentLightX", spec.accentLightX.toDouble())
            .put("accentLightY", spec.accentLightY.toDouble())
            .put("accentLightZ", spec.accentLightZ.toDouble())
            .put("groundVisible", spec.groundVisible)
            .put("groundColorHex", sanitizeHexColor(spec.groundColorHex, "#11162B"))
            .put("groundGridColorHex", sanitizeHexColor(spec.groundGridColorHex, "#274060"))
            .put("soundMood", spec.soundMood.id)

        root.put(
            "camera",
            JSONObject()
                .put("mode", spec.camera.mode.id)
                .put("startRadius", spec.camera.startRadius.coerceIn(4f, 28f).toDouble())
                .put("endRadius", spec.camera.endRadius.coerceIn(3f, 28f).toDouble())
                .put("height", spec.camera.height.coerceIn(0.5f, 18f).toDouble())
                .put("fov", spec.camera.fov.coerceIn(30f, 80f).toDouble())
                .put("speed", spec.camera.speed.coerceIn(0.1f, 2.5f).toDouble())
                .put("lookAtY", spec.camera.lookAtY.coerceIn(-4f, 10f).toDouble())
        )

        val objectsArr = JSONArray()
        spec.objects.forEach { obj ->
            val o = JSONObject()
                .put("name", obj.name)
                .put("shape", obj.shape.id)
                .put("x", obj.x.toDouble())
                .put("y", obj.y.toDouble())
                .put("z", obj.z.toDouble())
                .put("scaleX", obj.scaleX.coerceIn(0.1f, 14f).toDouble())
                .put("scaleY", obj.scaleY.coerceIn(0.1f, 14f).toDouble())
                .put("scaleZ", obj.scaleZ.coerceIn(0.1f, 14f).toDouble())
                .put("rotX", obj.rotX.toDouble())
                .put("rotY", obj.rotY.toDouble())
                .put("rotZ", obj.rotZ.toDouble())
                .put("colorHex", sanitizeHexColor(obj.colorHex, "#38E1C6"))
                .put("emissiveHex", sanitizeHexColor(obj.emissiveHex, "#000000"))
                .put("emissiveIntensity", obj.emissiveIntensity.coerceIn(0f, 3f).toDouble())
                .put("metalness", obj.metalness.coerceIn(0f, 1f).toDouble())
                .put("roughness", obj.roughness.coerceIn(0.05f, 1f).toDouble())
                .put("opacity", obj.opacity.coerceIn(0.1f, 1f).toDouble())
                .put("motionType", obj.motionType.id)
                .put("motionSpeed", obj.motionSpeed.coerceIn(0f, 6f).toDouble())
                .put("motionAmp", obj.motionAmp.coerceIn(0f, 6f).toDouble())
            if (!obj.parentName.isNullOrBlank()) {
                o.put("parentName", obj.parentName)
            }
            objectsArr.put(o)
        }
        root.put("objects", objectsArr)

        val particlesArr = JSONArray()
        spec.particles.forEach { p ->
            particlesArr.put(
                JSONObject()
                    .put("type", p.type.id)
                    .put("colorHex", sanitizeHexColor(p.colorHex, "#FFAA44"))
                    .put("count", p.count.coerceIn(20, 600))
                    .put("originX", p.originX.toDouble())
                    .put("originY", p.originY.toDouble())
                    .put("originZ", p.originZ.toDouble())
                    .put("speed", p.speed.coerceIn(0.2f, 4f).toDouble())
            )
        }
        root.put("particles", particlesArr)

        val subsArr = JSONArray()
        spec.subtitles.sortedBy { it.startMs }.forEach { cue ->
            subsArr.put(
                JSONObject()
                    .put("startMs", cue.startMs)
                    .put("endMs", cue.endMs)
                    .put("text", cue.text)
                    .put("sfx", cue.sfx)
            )
        }
        root.put("subtitles", subsArr)
        return root.toString()
    }

    fun fromJsonObject(
        json: JSONObject,
        fallbackDurationMs: Long,
        fallbackAspect: AspectRatioPreset,
    ): Scene3DSpec {
        val durationMs = fallbackDurationMs.coerceIn(8_000L, 60_000L)
        val camObj = json.optJSONObject("camera")
        val camera = Scene3DCameraConfig(
            mode = Scene3DCameraMode.fromId(camObj?.optString("mode")),
            startRadius = (camObj?.optDouble("startRadius", 11.0) ?: 11.0).toFloat().coerceIn(4f, 26f),
            endRadius = (camObj?.optDouble("endRadius", 7.5) ?: 7.5).toFloat().coerceIn(3f, 26f),
            height = (camObj?.optDouble("height", 4.2) ?: 4.2).toFloat().coerceIn(0.8f, 16f),
            fov = (camObj?.optDouble("fov", 52.0) ?: 52.0).toFloat().coerceIn(35f, 75f),
            speed = (camObj?.optDouble("speed", 0.65) ?: 0.65).toFloat().coerceIn(0.15f, 2.2f),
            lookAtY = (camObj?.optDouble("lookAtY", 1.5) ?: 1.5).toFloat().coerceIn(-2f, 8f),
        )

        val objectsArr = json.optJSONArray("objects")
        val objects = buildList {
            if (objectsArr != null) {
                for (i in 0 until minOf(objectsArr.length(), 28)) {
                    val o = objectsArr.optJSONObject(i) ?: continue
                    val name = o.optString("name", "obj_${i + 1}").trim().ifBlank { "obj_${i + 1}" }
                    val parent = o.optString("parentName", "").trim().takeIf { it.isNotEmpty() && !it.equals("none", true) && !it.equals("null", true) }
                    add(
                        Scene3DObject(
                            name = name,
                            shape = Scene3DShape.fromId(o.optString("shape")),
                            x = o.optDouble("x", 0.0).toFloat().coerceIn(-18f, 18f),
                            y = o.optDouble("y", 0.0).toFloat().coerceIn(-6f, 18f),
                            z = o.optDouble("z", 0.0).toFloat().coerceIn(-18f, 18f),
                            scaleX = o.optDouble("scaleX", 1.0).toFloat().coerceIn(0.1f, 12f),
                            scaleY = o.optDouble("scaleY", 1.0).toFloat().coerceIn(0.1f, 12f),
                            scaleZ = o.optDouble("scaleZ", 1.0).toFloat().coerceIn(0.1f, 12f),
                            rotX = o.optDouble("rotX", 0.0).toFloat().coerceIn(-360f, 360f),
                            rotY = o.optDouble("rotY", 0.0).toFloat().coerceIn(-360f, 360f),
                            rotZ = o.optDouble("rotZ", 0.0).toFloat().coerceIn(-360f, 360f),
                            colorHex = sanitizeHexColor(o.optString("colorHex"), "#38E1C6"),
                            emissiveHex = sanitizeHexColor(o.optString("emissiveHex"), "#000000"),
                            emissiveIntensity = o.optDouble("emissiveIntensity", 0.0).toFloat().coerceIn(0f, 2.5f),
                            metalness = o.optDouble("metalness", 0.35).toFloat().coerceIn(0f, 1f),
                            roughness = o.optDouble("roughness", 0.45).toFloat().coerceIn(0.05f, 1f),
                            opacity = o.optDouble("opacity", 1.0).toFloat().coerceIn(0.15f, 1f),
                            motionType = Scene3DMotion.fromId(o.optString("motionType")),
                            motionSpeed = o.optDouble("motionSpeed", 1.0).toFloat().coerceIn(0f, 5f),
                            motionAmp = o.optDouble("motionAmp", 0.4).toFloat().coerceIn(0f, 5f),
                            parentName = parent,
                        )
                    )
                }
            }
        }

        val particlesArr = json.optJSONArray("particles")
        val particles = buildList {
            if (particlesArr != null) {
                for (i in 0 until minOf(particlesArr.length(), 6)) {
                    val p = particlesArr.optJSONObject(i) ?: continue
                    add(
                        Scene3DParticleEffect(
                            type = Scene3DParticleType.fromId(p.optString("type")),
                            colorHex = sanitizeHexColor(p.optString("colorHex"), "#FFAA44"),
                            count = p.optInt("count", 140).coerceIn(25, 450),
                            originX = p.optDouble("originX", 0.0).toFloat().coerceIn(-12f, 12f),
                            originY = p.optDouble("originY", 0.0).toFloat().coerceIn(-6f, 12f),
                            originZ = p.optDouble("originZ", 0.0).toFloat().coerceIn(-12f, 12f),
                            speed = p.optDouble("speed", 1.0).toFloat().coerceIn(0.2f, 3.5f),
                        )
                    )
                }
            }
        }

        val subsArr = json.optJSONArray("subtitles")
        val subtitles = buildList {
            if (subsArr != null) {
                for (i in 0 until minOf(subsArr.length(), 10)) {
                    val s = subsArr.optJSONObject(i) ?: continue
                    val text = s.optString("text", "").trim()
                    if (text.isEmpty()) continue
                    val start = s.optLong("startMs", (i * 2_800L)).coerceIn(0L, durationMs - 600L)
                    val end = s.optLong("endMs", start + 2_600L).coerceIn(start + 600L, durationMs)
                    add(
                        Scene3DSubtitleCue(
                            startMs = start,
                            endMs = end,
                            text = text,
                            sfx = s.optString("sfx", "pop").trim().lowercase().ifBlank { "pop" },
                        )
                    )
                }
            }
        }.sortedBy { it.startMs }

        return Scene3DSpec(
            title = json.optString("title", "Animasi 3D FrameCut").trim().take(48).ifBlank { "Animasi 3D FrameCut" },
            summary = json.optString("summary", "").trim().take(220),
            durationMs = durationMs,
            aspectRatio = fallbackAspect,
            backgroundColorHex = sanitizeHexColor(json.optString("backgroundColorHex"), "#090C18"),
            fogColorHex = sanitizeHexColor(json.optString("fogColorHex"), "#0B1024"),
            fogDensity = json.optDouble("fogDensity", 0.025).toFloat().coerceIn(0f, 0.1f),
            ambientLightColorHex = sanitizeHexColor(json.optString("ambientLightColorHex"), "#8CA4FF"),
            ambientIntensity = json.optDouble("ambientIntensity", 0.75).toFloat().coerceIn(0.15f, 2.2f),
            keyLightColorHex = sanitizeHexColor(json.optString("keyLightColorHex"), "#FFFFFF"),
            keyLightIntensity = json.optDouble("keyLightIntensity", 2.0).toFloat().coerceIn(0.3f, 3.8f),
            keyLightX = json.optDouble("keyLightX", 8.0).toFloat().coerceIn(-25f, 25f),
            keyLightY = json.optDouble("keyLightY", 14.0).toFloat().coerceIn(2f, 30f),
            keyLightZ = json.optDouble("keyLightZ", 9.0).toFloat().coerceIn(-25f, 25f),
            accentLightColorHex = sanitizeHexColor(json.optString("accentLightColorHex"), "#38E1C6"),
            accentLightIntensity = json.optDouble("accentLightIntensity", 1.6).toFloat().coerceIn(0f, 3.5f),
            accentLightX = json.optDouble("accentLightX", -7.0).toFloat().coerceIn(-25f, 25f),
            accentLightY = json.optDouble("accentLightY", 5.0).toFloat().coerceIn(0f, 22f),
            accentLightZ = json.optDouble("accentLightZ", -6.0).toFloat().coerceIn(-25f, 25f),
            groundVisible = json.optBoolean("groundVisible", true),
            groundColorHex = sanitizeHexColor(json.optString("groundColorHex"), "#11162B"),
            groundGridColorHex = sanitizeHexColor(json.optString("groundGridColorHex"), "#274060"),
            soundMood = Scene3DSoundMood.fromId(json.optString("soundMood")),
            camera = camera,
            objects = objects,
            particles = particles,
            subtitles = subtitles,
        )
    }
}
