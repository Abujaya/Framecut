package com.example.model

/**
 * 100% Free, Offline-Ready, Multi-Part 3D Hero Presets.
 * Users can launch studio-grade animated 3D videos instantly with ZERO API cost or quota.
 */
data class Scene3DPresetTemplate(
    val id: String,
    val label: String,
    val tag: String,
    val defaultPrompt: String,
    val builder: (durationMs: Long, aspectRatio: AspectRatioPreset) -> Scene3DSpec,
)

object Scene3DPresets {

    val all: List<Scene3DPresetTemplate> = listOf(
        Scene3DPresetTemplate(
            id = "rocket_space",
            label = "Roket Luar Angkasa",
            tag = "SCI-FI",
            defaultPrompt = "Animasi 3D roket meluncur ke luar angkasa dengan efek api dan planet",
            builder = { dur, aspect -> buildRocketSpace(dur, aspect) },
        ),
        Scene3DPresetTemplate(
            id = "neon_robot",
            label = "Robot Kota Neon",
            tag = "CYBER",
            defaultPrompt = "Karakter robot 3D menari di kota neon penuh hujan cahaya",
            builder = { dur, aspect -> buildNeonRobot(dur, aspect) },
        ),
        Scene3DPresetTemplate(
            id = "crystal_island",
            label = "Pulau Kristal",
            tag = "FANTASI",
            defaultPrompt = "Pulau melayang 3D dengan kristal bercahaya dan orbit bintang",
            builder = { dur, aspect -> buildCrystalIsland(dur, aspect) },
        ),
        Scene3DPresetTemplate(
            id = "comedy_party",
            label = "Pesta Komedi",
            tag = "LUCU",
            defaultPrompt = "Pesta 3D karakter lucu lompat-lompat dengan konfeti warna-warni",
            builder = { dur, aspect -> buildComedyParty(dur, aspect) },
        ),
    )

    fun buildById(id: String, durationMs: Long, aspectRatio: AspectRatioPreset): Scene3DSpec? =
        all.firstOrNull { it.id == id }?.builder?.invoke(durationMs, aspectRatio)

    private fun buildRocketSpace(durationMs: Long, aspectRatio: AspectRatioPreset): Scene3DSpec {
        val d = durationMs.coerceIn(8_000L, 45_000L)
        return Scene3DSpec(
            title = "Misi Roket Neon",
            summary = "Roket metalik meluncur menembus bintang melewati planet bercincin.",
            durationMs = d,
            aspectRatio = aspectRatio,
            backgroundColorHex = "#050816",
            fogColorHex = "#0B1330",
            fogDensity = 0.016f,
            ambientLightColorHex = "#8DA8FF",
            ambientIntensity = 0.78f,
            keyLightColorHex = "#FFF6E5",
            keyLightIntensity = 2.3f,
            keyLightX = 10f,
            keyLightY = 14f,
            keyLightZ = 10f,
            accentLightColorHex = "#38E1C6",
            accentLightIntensity = 2.1f,
            accentLightX = -6f,
            accentLightY = 4f,
            accentLightZ = -5f,
            groundVisible = false,
            soundMood = Scene3DSoundMood.SPACE,
            camera = Scene3DCameraConfig(
                mode = Scene3DCameraMode.TRACKING,
                startRadius = 11.5f,
                endRadius = 8.0f,
                height = 3.2f,
                fov = 54f,
                speed = 0.75f,
                lookAtY = 1.6f,
            ),
            objects = listOf(
                Scene3DObject(name = "rocket_body", shape = Scene3DShape.CYLINDER, y = 0.6f, scaleX = 1.25f, scaleY = 2.3f, scaleZ = 1.25f, colorHex = "#EEF3FF", metalness = 0.85f, roughness = 0.2f, motionType = Scene3DMotion.LAUNCH_UP, motionSpeed = 1f, motionAmp = 0.55f),
                Scene3DObject(name = "rocket_nose", shape = Scene3DShape.CONE, y = 1.15f, scaleX = 0.88f, scaleY = 1.0f, scaleZ = 0.88f, colorHex = "#FF6B4A", emissiveHex = "#FF3D1F", emissiveIntensity = 0.35f, metalness = 0.65f, roughness = 0.25f, motionType = Scene3DMotion.NONE, parentName = "rocket_body"),
                Scene3DObject(name = "rocket_window", shape = Scene3DShape.SPHERE, y = 0.35f, z = 0.42f, scaleX = 0.36f, scaleY = 0.36f, scaleZ = 0.22f, colorHex = "#38E1C6", emissiveHex = "#38E1C6", emissiveIntensity = 1.6f, metalness = 0.2f, roughness = 0.1f, motionType = Scene3DMotion.NONE, parentName = "rocket_body"),
                Scene3DObject(name = "fin_left", shape = Scene3DShape.CONE, x = -0.58f, y = -0.45f, rotZ = 22f, scaleX = 0.45f, scaleY = 0.85f, scaleZ = 0.22f, colorHex = "#FF6B4A", metalness = 0.7f, roughness = 0.3f, motionType = Scene3DMotion.NONE, parentName = "rocket_body"),
                Scene3DObject(name = "fin_right", shape = Scene3DShape.CONE, x = 0.58f, y = -0.45f, rotZ = -22f, scaleX = 0.45f, scaleY = 0.85f, scaleZ = 0.22f, colorHex = "#FF6B4A", metalness = 0.7f, roughness = 0.3f, motionType = Scene3DMotion.NONE, parentName = "rocket_body"),
                Scene3DObject(name = "flame_core", shape = Scene3DShape.CONE, y = -1.05f, rotX = 180f, scaleX = 0.68f, scaleY = 1.25f, scaleZ = 0.68f, colorHex = "#FFD166", emissiveHex = "#FF7B00", emissiveIntensity = 2.3f, metalness = 0.0f, roughness = 0.4f, motionType = Scene3DMotion.PULSE, motionSpeed = 3.2f, motionAmp = 0.45f, parentName = "rocket_body"),
                Scene3DObject(name = "saturn", shape = Scene3DShape.SPHERE, x = 4.6f, y = 4.8f, z = -4.5f, scaleX = 2.3f, scaleY = 2.3f, scaleZ = 2.3f, colorHex = "#F4A261", emissiveHex = "#E76F51", emissiveIntensity = 0.25f, metalness = 0.15f, roughness = 0.75f, motionType = Scene3DMotion.SPIN, motionSpeed = 0.28f),
                Scene3DObject(name = "saturn_ring", shape = Scene3DShape.TORUS, x = 0f, y = 0f, z = 0f, rotX = 72f, rotY = 18f, scaleX = 1.5f, scaleY = 1.5f, scaleZ = 0.2f, colorHex = "#FFE2B5", emissiveHex = "#FFB703", emissiveIntensity = 0.55f, metalness = 0.3f, roughness = 0.5f, motionType = Scene3DMotion.NONE, parentName = "saturn"),
                Scene3DObject(name = "moon", shape = Scene3DShape.SPHERE, x = -4.2f, y = 2.8f, z = -2.8f, scaleX = 1.0f, scaleY = 1.0f, scaleZ = 1.0f, colorHex = "#7C8CFF", emissiveHex = "#4C5CFF", emissiveIntensity = 0.45f, metalness = 0.25f, roughness = 0.6f, motionType = Scene3DMotion.ORBIT, motionSpeed = 0.35f),
            ),
            particles = listOf(
                Scene3DParticleEffect(type = Scene3DParticleType.STARS, colorHex = "#FFFFFF", count = 320, speed = 1.0f),
                Scene3DParticleEffect(type = Scene3DParticleType.FIRE, colorHex = "#FF8822", count = 180, originY = -0.6f, speed = 1.8f),
                Scene3DParticleEffect(type = Scene3DParticleType.SMOKE, colorHex = "#9AA8C7", count = 110, originY = -1.6f, speed = 1.2f),
            ),
            subtitles = evenSubtitles(
                d,
                listOf(
                    "Hitungan mundur dimulai… 3, 2, 1!" to "drumroll",
                    "Roket meluncur kencang membelah angkasa!" to "whoosh",
                    "Lihat planet bercincin super keren itu!" to "pop",
                    "Wussh! Siap mendarat di galaksi baru!" to "rimshot",
                ),
            ),
        )
    }

    private fun buildNeonRobot(durationMs: Long, aspectRatio: AspectRatioPreset): Scene3DSpec {
        val d = durationMs.coerceIn(8_000L, 45_000L)
        return Scene3DSpec(
            title = "Robot Joget Kota Neon",
            summary = "Robot metalik bergoyang di panggung neon di tengah hujan cahaya.",
            durationMs = d,
            aspectRatio = aspectRatio,
            backgroundColorHex = "#08061A",
            fogColorHex = "#1A0E38",
            fogDensity = 0.024f,
            ambientLightColorHex = "#A78BFA",
            ambientIntensity = 0.85f,
            keyLightColorHex = "#FFFFFF",
            keyLightIntensity = 2.0f,
            keyLightX = 7f,
            keyLightY = 12f,
            keyLightZ = 9f,
            accentLightColorHex = "#38E1C6",
            accentLightIntensity = 2.4f,
            accentLightX = -5f,
            accentLightY = 4f,
            accentLightZ = 4f,
            groundVisible = true,
            groundColorHex = "#0E0B24",
            groundGridColorHex = "#4C2E91",
            soundMood = Scene3DSoundMood.NEON,
            camera = Scene3DCameraConfig(
                mode = Scene3DCameraMode.ORBIT,
                startRadius = 9.5f,
                endRadius = 6.5f,
                height = 3.4f,
                fov = 52f,
                speed = 0.85f,
                lookAtY = 2.0f,
            ),
            objects = listOf(
                Scene3DObject(name = "robot_torso", shape = Scene3DShape.BOX, y = 2.0f, scaleX = 1.4f, scaleY = 1.55f, scaleZ = 0.85f, colorHex = "#1E293B", metalness = 0.88f, roughness = 0.2f, motionType = Scene3DMotion.DANCE, motionSpeed = 1.15f, motionAmp = 0.45f),
                Scene3DObject(name = "core_heart", shape = Scene3DShape.OCTAHEDRON, y = 0.1f, z = 0.56f, scaleX = 0.45f, scaleY = 0.45f, scaleZ = 0.35f, colorHex = "#FF4D8D", emissiveHex = "#FF2E7E", emissiveIntensity = 2.1f, metalness = 0.2f, roughness = 0.15f, motionType = Scene3DMotion.PULSE, motionSpeed = 2.2f, parentName = "robot_torso"),
                Scene3DObject(name = "robot_head", shape = Scene3DShape.BOX, y = 1.18f, scaleX = 0.78f, scaleY = 0.66f, scaleZ = 0.76f, colorHex = "#DCE6FA", metalness = 0.82f, roughness = 0.2f, motionType = Scene3DMotion.NONE, parentName = "robot_torso"),
                Scene3DObject(name = "visor", shape = Scene3DShape.BOX, y = 0.08f, z = 0.52f, scaleX = 0.78f, scaleY = 0.28f, scaleZ = 0.15f, colorHex = "#38E1C6", emissiveHex = "#38E1C6", emissiveIntensity = 2.2f, metalness = 0.1f, roughness = 0.1f, motionType = Scene3DMotion.NONE, parentName = "robot_head"),
                Scene3DObject(name = "antenna", shape = Scene3DShape.SPHERE, y = 0.72f, scaleX = 0.26f, scaleY = 0.26f, scaleZ = 0.26f, colorHex = "#FFD166", emissiveHex = "#FFD166", emissiveIntensity = 2.0f, motionType = Scene3DMotion.PULSE, motionSpeed = 2.8f, parentName = "robot_head"),
                Scene3DObject(name = "arm_l", shape = Scene3DShape.CAPSULE, x = -0.82f, y = 0.08f, rotZ = 28f, scaleX = 0.46f, scaleY = 0.9f, scaleZ = 0.46f, colorHex = "#64748B", metalness = 0.82f, roughness = 0.25f, motionType = Scene3DMotion.SWAY, motionSpeed = 1.8f, parentName = "robot_torso"),
                Scene3DObject(name = "arm_r", shape = Scene3DShape.CAPSULE, x = 0.82f, y = 0.08f, rotZ = -28f, scaleX = 0.46f, scaleY = 0.9f, scaleZ = 0.46f, colorHex = "#64748B", metalness = 0.82f, roughness = 0.25f, motionType = Scene3DMotion.SWAY, motionSpeed = 1.8f, parentName = "robot_torso"),
                Scene3DObject(name = "leg_l", shape = Scene3DShape.CYLINDER, x = -0.32f, y = -0.95f, scaleX = 0.48f, scaleY = 0.9f, scaleZ = 0.48f, colorHex = "#334155", metalness = 0.8f, roughness = 0.3f, motionType = Scene3DMotion.NONE, parentName = "robot_torso"),
                Scene3DObject(name = "leg_r", shape = Scene3DShape.CYLINDER, x = 0.32f, y = -0.95f, scaleX = 0.48f, scaleY = 0.9f, scaleZ = 0.48f, colorHex = "#334155", metalness = 0.8f, roughness = 0.3f, motionType = Scene3DMotion.NONE, parentName = "robot_torso"),
                Scene3DObject(name = "stage_ring", shape = Scene3DShape.TORUS, y = 0.08f, rotX = 90f, scaleX = 2.8f, scaleY = 2.8f, scaleZ = 0.4f, colorHex = "#38E1C6", emissiveHex = "#38E1C6", emissiveIntensity = 1.6f, motionType = Scene3DMotion.SPIN, motionSpeed = 0.7f),
                Scene3DObject(name = "tower_l", shape = Scene3DShape.BOX, x = -5.2f, y = 3.2f, z = -4.2f, scaleX = 2.0f, scaleY = 6.5f, scaleZ = 2.0f, colorHex = "#18143B", emissiveHex = "#6D28D9", emissiveIntensity = 0.65f, metalness = 0.6f, roughness = 0.35f, motionType = Scene3DMotion.NONE),
                Scene3DObject(name = "tower_r", shape = Scene3DShape.BOX, x = 5.4f, y = 4.0f, z = -4.6f, scaleX = 2.2f, scaleY = 8.0f, scaleZ = 2.0f, colorHex = "#161B3E", emissiveHex = "#0EA5E9", emissiveIntensity = 0.65f, metalness = 0.6f, roughness = 0.35f, motionType = Scene3DMotion.NONE),
            ),
            particles = listOf(
                Scene3DParticleEffect(type = Scene3DParticleType.NEON_RAIN, colorHex = "#38E1C6", count = 200, speed = 1.4f),
                Scene3DParticleEffect(type = Scene3DParticleType.SPARKS, colorHex = "#FF4D8D", count = 140, originY = 0.3f, speed = 1.3f),
            ),
            subtitles = evenSubtitles(
                d,
                listOf(
                    "Siapa bilang robot nggak bisa joget?!" to "boing",
                    "Kota neon langsung menyala ikut irama!" to "pop",
                    "Lihat gaya putar kepala 360 derajat!" to "whoosh",
                    "Auto viral, nggak pakai bayar sepeser pun!" to "laugh",
                ),
            ),
        )
    }

    private fun buildCrystalIsland(durationMs: Long, aspectRatio: AspectRatioPreset): Scene3DSpec {
        val d = durationMs.coerceIn(8_000L, 45_000L)
        return Scene3DSpec(
            title = "Pulau Kristal Melayang",
            summary = "Kristal bercahaya berputar di atas pulau melayang penuh bintang.",
            durationMs = d,
            aspectRatio = aspectRatio,
            backgroundColorHex = "#071321",
            fogColorHex = "#0E293D",
            fogDensity = 0.018f,
            ambientLightColorHex = "#8EE3F5",
            ambientIntensity = 0.9f,
            keyLightColorHex = "#FFF3DB",
            keyLightIntensity = 2.1f,
            accentLightColorHex = "#38E1C6",
            accentLightIntensity = 2.2f,
            groundVisible = false,
            soundMood = Scene3DSoundMood.CALM,
            camera = Scene3DCameraConfig(
                mode = Scene3DCameraMode.FLYBY,
                startRadius = 11f,
                endRadius = 7.5f,
                height = 3.8f,
                fov = 50f,
                speed = 0.55f,
                lookAtY = 1.8f,
            ),
            objects = listOf(
                Scene3DObject(name = "island_base", shape = Scene3DShape.CONE, y = -0.3f, rotX = 180f, scaleX = 4.2f, scaleY = 2.2f, scaleZ = 4.2f, colorHex = "#243B55", metalness = 0.2f, roughness = 0.8f, motionType = Scene3DMotion.FLOAT, motionSpeed = 0.7f, motionAmp = 0.28f),
                Scene3DObject(name = "main_crystal", shape = Scene3DShape.OCTAHEDRON, y = 2.2f, scaleX = 1.15f, scaleY = 2.4f, scaleZ = 1.15f, colorHex = "#38E1C6", emissiveHex = "#00F5D4", emissiveIntensity = 1.75f, metalness = 0.5f, roughness = 0.08f, opacity = 0.92f, motionType = Scene3DMotion.SPIN, motionSpeed = 0.7f),
                Scene3DObject(name = "halo_ring", shape = Scene3DShape.TORUS, y = 2.2f, rotX = 78f, scaleX = 2.3f, scaleY = 2.3f, scaleZ = 0.25f, colorHex = "#FFD166", emissiveHex = "#FFB703", emissiveIntensity = 1.4f, motionType = Scene3DMotion.SPIN, motionSpeed = 0.9f),
                Scene3DObject(name = "crystal_l", shape = Scene3DShape.OCTAHEDRON, x = -2.2f, y = 1.3f, z = 0.6f, scaleX = 0.65f, scaleY = 1.3f, scaleZ = 0.65f, colorHex = "#A78BFA", emissiveHex = "#8B5CF6", emissiveIntensity = 1.5f, motionType = Scene3DMotion.FLOAT, motionSpeed = 1.2f, motionAmp = 0.45f),
                Scene3DObject(name = "crystal_r", shape = Scene3DShape.OCTAHEDRON, x = 2.3f, y = 1.5f, z = -0.5f, scaleX = 0.7f, scaleY = 1.4f, scaleZ = 0.7f, colorHex = "#FF6B8B", emissiveHex = "#FF4D79", emissiveIntensity = 1.4f, motionType = Scene3DMotion.FLOAT, motionSpeed = 1.1f, motionAmp = 0.4f),
                Scene3DObject(name = "orb_1", shape = Scene3DShape.ICOSAHEDRON, x = 3.2f, y = 2.4f, z = 0f, scaleX = 0.42f, scaleY = 0.42f, scaleZ = 0.42f, colorHex = "#FFFFFF", emissiveHex = "#38E1C6", emissiveIntensity = 1.8f, motionType = Scene3DMotion.ORBIT, motionSpeed = 1.1f),
                Scene3DObject(name = "orb_2", shape = Scene3DShape.ICOSAHEDRON, x = -3.4f, y = 2.0f, z = 0f, scaleX = 0.36f, scaleY = 0.36f, scaleZ = 0.36f, colorHex = "#FFFFFF", emissiveHex = "#FF6B4A", emissiveIntensity = 1.8f, motionType = Scene3DMotion.ORBIT, motionSpeed = 0.9f),
            ),
            particles = listOf(
                Scene3DParticleEffect(type = Scene3DParticleType.STARS, colorHex = "#BDF8FF", count = 280, speed = 0.8f),
                Scene3DParticleEffect(type = Scene3DParticleType.SPARKS, colorHex = "#38E1C6", count = 160, originY = 0.8f, speed = 1.0f),
            ),
            subtitles = evenSubtitles(
                d,
                listOf(
                    "Tarik napas… selamat datang di pulau kristal." to "pop",
                    "Energi cahaya berputar membawa tenang." to "whoosh",
                    "Setiap sudut memantulkan warna masa depan." to "pop",
                    "Buat konten sinematik gratis kapan saja." to "rimshot",
                ),
            ),
        )
    }

    private fun buildComedyParty(durationMs: Long, aspectRatio: AspectRatioPreset): Scene3DSpec {
        val d = durationMs.coerceIn(8_000L, 45_000L)
        return Scene3DSpec(
            title = "Pesta Bola Komedi",
            summary = "Karakter kapsul lucu lompat berirama di tengah hujan konfeti.",
            durationMs = d,
            aspectRatio = aspectRatio,
            backgroundColorHex = "#170C29",
            fogColorHex = "#2A124C",
            fogDensity = 0.022f,
            ambientLightColorHex = "#FFE4A3",
            ambientIntensity = 0.95f,
            keyLightColorHex = "#FFFFFF",
            keyLightIntensity = 2.1f,
            accentLightColorHex = "#FF6B4A",
            accentLightIntensity = 2.3f,
            groundVisible = true,
            groundColorHex = "#1E1038",
            groundGridColorHex = "#6B2D8A",
            soundMood = Scene3DSoundMood.COMEDY,
            camera = Scene3DCameraConfig(
                mode = Scene3DCameraMode.SHAKE_ZOOM,
                startRadius = 11.2f,
                endRadius = 6.8f,
                height = 3.5f,
                fov = 54f,
                speed = 0.9f,
                lookAtY = 1.4f,
            ),
            objects = listOf(
                Scene3DObject(name = "hero_buddy", shape = Scene3DShape.CAPSULE, y = 1.0f, scaleX = 1.4f, scaleY = 1.35f, scaleZ = 1.4f, colorHex = "#FF6B4A", metalness = 0.35f, roughness = 0.25f, motionType = Scene3DMotion.BOUNCE, motionSpeed = 1.35f, motionAmp = 0.9f),
                Scene3DObject(name = "eye_l", shape = Scene3DShape.SPHERE, x = -0.25f, y = 0.35f, z = 0.38f, scaleX = 0.24f, scaleY = 0.24f, scaleZ = 0.24f, colorHex = "#FFFFFF", emissiveHex = "#FFFFFF", emissiveIntensity = 0.6f, motionType = Scene3DMotion.NONE, parentName = "hero_buddy"),
                Scene3DObject(name = "eye_r", shape = Scene3DShape.SPHERE, x = 0.25f, y = 0.35f, z = 0.38f, scaleX = 0.24f, scaleY = 0.24f, scaleZ = 0.24f, colorHex = "#FFFFFF", emissiveHex = "#FFFFFF", emissiveIntensity = 0.6f, motionType = Scene3DMotion.NONE, parentName = "hero_buddy"),
                Scene3DObject(name = "crown_ring", shape = Scene3DShape.TORUS, y = 0.95f, rotX = 90f, scaleX = 0.62f, scaleY = 0.62f, scaleZ = 0.45f, colorHex = "#FFD166", emissiveHex = "#FFD166", emissiveIntensity = 1.5f, motionType = Scene3DMotion.SPIN, motionSpeed = 1.6f, parentName = "hero_buddy"),
                Scene3DObject(name = "side_l", shape = Scene3DShape.SPHERE, x = -2.4f, y = 0.8f, z = 0.4f, scaleX = 1.0f, scaleY = 1.0f, scaleZ = 1.0f, colorHex = "#38E1C6", emissiveHex = "#38E1C6", emissiveIntensity = 0.7f, metalness = 0.45f, roughness = 0.2f, motionType = Scene3DMotion.BOUNCE, motionSpeed = 1.6f, motionAmp = 0.7f),
                Scene3DObject(name = "side_r", shape = Scene3DShape.DODECAHEDRON, x = 2.4f, y = 0.9f, z = 0.3f, scaleX = 1.05f, scaleY = 1.05f, scaleZ = 1.05f, colorHex = "#A78BFA", emissiveHex = "#8B5CF6", emissiveIntensity = 0.8f, metalness = 0.55f, roughness = 0.2f, motionType = Scene3DMotion.DANCE, motionSpeed = 1.4f, motionAmp = 0.65f),
                Scene3DObject(name = "disco_ball", shape = Scene3DShape.ICOSAHEDRON, y = 4.6f, scaleX = 1.25f, scaleY = 1.25f, scaleZ = 1.25f, colorHex = "#F8FAFC", emissiveHex = "#FFD166", emissiveIntensity = 1.1f, metalness = 0.95f, roughness = 0.08f, motionType = Scene3DMotion.SPIN, motionSpeed = 1.2f),
            ),
            particles = listOf(
                Scene3DParticleEffect(type = Scene3DParticleType.CONFETTI, colorHex = "#FFD166", count = 220, speed = 1.1f),
                Scene3DParticleEffect(type = Scene3DParticleType.CONFETTI, colorHex = "#38E1C6", count = 160, speed = 0.9f),
                Scene3DParticleEffect(type = Scene3DParticleType.SPARKS, colorHex = "#FF6B4A", count = 120, originY = 0.5f, speed = 1.4f),
            ),
            subtitles = evenSubtitles(
                d,
                listOf(
                    "Siap-siap… pesta paling absurd dimulai!" to "drumroll",
                    "BOING! Semua langsung lompat kegirangan!" to "boing",
                    "Lampu disko nyala, dompet tetap aman!" to "laugh",
                    "Share ke temanmu yang butuh hiburan!" to "rimshot",
                ),
            ),
        )
    }

    private fun evenSubtitles(durationMs: Long, items: List<Pair<String, String>>): List<Scene3DSubtitleCue> {
        if (items.isEmpty()) return emptyList()
        val slice = durationMs / items.size
        return items.mapIndexed { idx, (text, sfx) ->
            val start = idx * slice
            val end = if (idx == items.lastIndex) durationMs else (start + slice - 150L).coerceAtLeast(start + 800L)
            Scene3DSubtitleCue(startMs = start, endMs = end.coerceAtMost(durationMs), text = text, sfx = sfx)
        }
    }
}
