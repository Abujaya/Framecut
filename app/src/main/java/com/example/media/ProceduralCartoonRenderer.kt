package com.example.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.example.model.AspectRatioPreset
import com.example.model.StoryboardShot
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * 100% Free, On-Device Procedural Illustration Studio.
 * Automatically picks matching environments, hero archetypes, cinematic lighting,
 * rim highlights, particles, and comic stickers per shot with ZERO API cost.
 */
object ProceduralCartoonRenderer {

    enum class CartoonMood { SHOCK, HAPPY, LAUGH, THINK, COOL }

    enum class SceneEnvironment {
        SPACE,
        NEON_CITY,
        NATURE_SUNSET,
        CAFE_INDOOR,
        STUDIO_STAGE,
        COMIC_POP,
    }

    enum class HeroArchetype {
        ROCKET,
        ROBOT,
        CAT,
        COFFEE,
        HUMAN_CHIBI,
    }

    private data class ComicPalette(
        val bgTop: Int,
        val bgMid: Int,
        val bgBottom: Int,
        val rayColor: Int,
        val characterMain: Int,
        val characterShade: Int,
        val accent: Int,
        val accentSecondary: Int,
        val rimLight: Int,
    )

    private val palettes = listOf(
        ComicPalette(
            bgTop = Color.parseColor("#FF5E62"),
            bgMid = Color.parseColor("#FF8F5A"),
            bgBottom = Color.parseColor("#FFC857"),
            rayColor = Color.parseColor("#FFF0B8"),
            characterMain = Color.parseColor("#38E1C6"),
            characterShade = Color.parseColor("#139E8A"),
            accent = Color.parseColor("#FF2E7E"),
            accentSecondary = Color.parseColor("#FFE066"),
            rimLight = Color.parseColor("#E0FFF9"),
        ),
        ComicPalette(
            bgTop = Color.parseColor("#0F172A"),
            bgMid = Color.parseColor("#1D4ED8"),
            bgBottom = Color.parseColor("#38BDF8"),
            rayColor = Color.parseColor("#BAE6FD"),
            characterMain = Color.parseColor("#FFD166"),
            characterShade = Color.parseColor("#D97706"),
            accent = Color.parseColor("#FF6B4A"),
            accentSecondary = Color.parseColor("#38E1C6"),
            rimLight = Color.parseColor("#FEF3C7"),
        ),
        ComicPalette(
            bgTop = Color.parseColor("#2E1065"),
            bgMid = Color.parseColor("#7C3AED"),
            bgBottom = Color.parseColor("#EC4899"),
            rayColor = Color.parseColor("#DDD6FE"),
            characterMain = Color.parseColor("#4ADE80"),
            characterShade = Color.parseColor("#15803D"),
            accent = Color.parseColor("#FFE066"),
            accentSecondary = Color.parseColor("#38E1C6"),
            rimLight = Color.parseColor("#DCFCE7"),
        ),
        ComicPalette(
            bgTop = Color.parseColor("#090D16"),
            bgMid = Color.parseColor("#132A4A"),
            bgBottom = Color.parseColor("#1E3A8A"),
            rayColor = Color.parseColor("#38E1C6"),
            characterMain = Color.parseColor("#FF6B4A"),
            characterShade = Color.parseColor("#C2410C"),
            accent = Color.parseColor("#FFD166"),
            accentSecondary = Color.parseColor("#38BDF8"),
            rimLight = Color.parseColor("#FFEDD5"),
        ),
    )

    fun inferMood(shot: StoryboardShot): CartoonMood {
        val text = "${shot.title} ${shot.visualDirection} ${shot.voiceover} ${shot.cameraCue}".lowercase()
        return when {
            listOf("kaget", "shock", "twist", "zonk", "gagal", "boom", "ah!", "waduh", "panic", "meledak").any { it in text } ->
                CartoonMood.SHOCK
            listOf("tawa", "ketawa", "ngakak", "haha", "laugh", "lucu", "konyol", "funny", "komedi").any { it in text } ->
                CartoonMood.LAUGH
            listOf("tunggu", "mikir", "bingung", "kenapa", "question", "mystery", "rahasia", "teka").any { it in text } ->
                CartoonMood.THINK
            listOf("keren", "cool", "pro", "neon", "roket", "robot", "epic", "cinematic", "juara").any { it in text } ->
                CartoonMood.COOL
            else -> CartoonMood.HAPPY
        }
    }

    fun inferEnvironment(shot: StoryboardShot, projectTitle: String): SceneEnvironment {
        val text = "${shot.title} ${shot.visualDirection} ${shot.voiceover} $projectTitle".lowercase()
        return when {
            listOf("roket", "rocket", "luar angkasa", "space", "planet", "bintang", "bulan", "galaxy", "astronot", "mars", "cosmos").any { it in text } ->
                SceneEnvironment.SPACE
            listOf("neon", "cyber", "kota", "city", "malam", "tokyo", "hujan", "rain", "robot", "futuristik", "jalan", "street").any { it in text } ->
                SceneEnvironment.NEON_CITY
            listOf("kopi", "coffee", "cafe", "kafe", "espresso", "dapur", "meja", "desk", "setup", "pagi", "morning", "room", "kamar").any { it in text } ->
                SceneEnvironment.CAFE_INDOOR
            listOf("alam", "gunung", "pantai", "danau", "lake", "mountain", "travel", "sunset", "senja", "hutan", "outdoor", "langit").any { it in text } ->
                SceneEnvironment.NATURE_SUNSET
            listOf("panggung", "stage", "konser", "musik", "produk", "product", "launch", "iklan", "review", "unboxing", "studio", "tutorial").any { it in text } ->
                SceneEnvironment.STUDIO_STAGE
            else -> SceneEnvironment.COMIC_POP
        }
    }

    fun inferArchetype(shot: StoryboardShot, projectTitle: String): HeroArchetype {
        val text = "${shot.title} ${shot.visualDirection} $projectTitle".lowercase()
        return when {
            listOf("roket", "rocket", "peluncuran", "spaceship", "pesawat luar").any { it in text } ->
                HeroArchetype.ROCKET
            listOf("robot", "cyborg", "android", "ai bot", "drone", "mech").any { it in text } ->
                HeroArchetype.ROBOT
            listOf("kucing", "cat", "kitten", "pus", "meong").any { it in text } ->
                HeroArchetype.CAT
            listOf("kopi", "coffee", "espresso", "latte", "matcha", "teh", "minuman", "cafe").any { it in text } ->
                HeroArchetype.COFFEE
            else -> HeroArchetype.HUMAN_CHIBI
        }
    }

    fun renderShotIllustration(
        shot: StoryboardShot,
        projectTitle: String,
        aspectRatio: AspectRatioPreset = AspectRatioPreset.PORTRAIT_9_16,
        shortDim: Int = 720,
    ): Bitmap {
        val ratio = aspectRatio.ratio.coerceIn(0.55f, 1.85f)
        val width = if (ratio >= 1f) (shortDim * ratio).toInt() else shortDim
        val height = if (ratio >= 1f) shortDim else (shortDim / ratio).toInt()
        val bitmap = Bitmap.createBitmap(width.coerceAtLeast(360), height.coerceAtLeast(360), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawIntoCanvas(canvas, bitmap.width, bitmap.height, shot, projectTitle)
        return bitmap
    }

    fun drawIntoCanvas(
        canvas: Canvas,
        width: Int,
        height: Int,
        shot: StoryboardShot,
        projectTitle: String,
    ) {
        val env = inferEnvironment(shot, projectTitle)
        val archetype = inferArchetype(shot, projectTitle)
        val mood = inferMood(shot)
        val palette = palettes[(shot.index.coerceAtLeast(1) - 1) % palettes.size]
        val rng = Random(shot.index * 1337 + projectTitle.hashCode())
        val unit = min(width, height).toFloat()
        val cx = width * 0.5f + ((shot.index % 3) - 1) * width * 0.03f
        val cy = height * 0.50f

        // 1. Rich thematic environment backdrop
        drawEnvironment(canvas, width, height, unit, env, palette, rng, shot.index)

        // 2. Shared bold comic ink stroke
        val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B0D14")
            style = Paint.Style.STROKE
            strokeWidth = (unit * 0.013f).coerceAtLeast(3.5f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        // 3. Atmospheric rim glow halo behind hero
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx,
                cy - unit * 0.04f,
                unit * 0.48f,
                intArrayOf(
                    Color.argb(120, Color.red(palette.rimLight), Color.green(palette.rimLight), Color.blue(palette.rimLight)),
                    Color.argb(0, Color.red(palette.accent), Color.green(palette.accent), Color.blue(palette.accent)),
                ),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy - unit * 0.04f, unit * 0.48f, haloPaint)

        // 4. Ground contact shadow (except deep space rocket)
        val groundTop = height * 0.72f
        if (env != SceneEnvironment.SPACE || archetype != HeroArchetype.ROCKET) {
            canvas.drawOval(
                RectF(cx - unit * 0.27f, groundTop + unit * 0.01f, cx + unit * 0.27f, groundTop + unit * 0.09f),
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(130, 0, 0, 0) },
            )
        }

        // 5. Dynamic Hero Illustration
        val tilt = when (mood) {
            CartoonMood.SHOCK -> -6f
            CartoonMood.LAUGH -> 5f
            CartoonMood.THINK -> -4f
            CartoonMood.COOL -> 3f
            CartoonMood.HAPPY -> if (shot.index % 2 == 0) 2.5f else -2.5f
        }
        canvas.save()
        canvas.rotate(tilt, cx, cy)
        when (archetype) {
            HeroArchetype.ROCKET -> drawRocketHero(canvas, cx, cy, unit, palette, inkPaint)
            HeroArchetype.ROBOT -> drawRobotHero(canvas, cx, cy, unit, palette, mood, inkPaint)
            HeroArchetype.CAT -> drawCatHero(canvas, cx, cy, unit, palette, mood, inkPaint)
            HeroArchetype.COFFEE -> drawCoffeeHero(canvas, cx, cy, unit, palette, mood, inkPaint)
            HeroArchetype.HUMAN_CHIBI -> drawChibiHero(canvas, cx, cy, unit, palette, mood, inkPaint, shot.index)
        }
        canvas.restore()

        // 6. Floating depth sparkles & energy particles
        drawParticlesAndSparkles(canvas, width, height, unit, env, palette, rng)

        // 7. Dynamic Comic Action Sticker
        val stickerText = when (mood) {
            CartoonMood.SHOCK -> "WADUH!"
            CartoonMood.LAUGH -> "NGAKAK!"
            CartoonMood.THINK -> "HMM?"
            CartoonMood.COOL -> if (shot.index == 1) "EPIC!" else "KEREN!"
            CartoonMood.HAPPY -> if (shot.index == 1) "LIHAT INI!" else "MANTAP!"
        }
        val stickerX = if (shot.index % 2 == 1) width * 0.77f else width * 0.23f
        drawComicSticker(
            canvas = canvas,
            cx = stickerX,
            cy = height * 0.23f,
            radius = unit * 0.125f,
            text = stickerText,
            fill = palette.accent,
            inkPaint = inkPaint,
        )

        // 8. Cinematic radial vignette for true film depth
        val vigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                width * 0.5f,
                height * 0.48f,
                maxOf(width, height) * 0.76f,
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.argb(65, 5, 8, 18),
                    Color.argb(150, 5, 8, 18),
                ),
                floatArrayOf(0.55f, 0.85f, 1.0f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), vigPaint)

        // 9. Sleek cinema-comic border frame
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B0D14")
            style = Paint.Style.STROKE
            strokeWidth = (unit * 0.018f).coerceAtLeast(6f)
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), framePaint)
        val innerAccent = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.rimLight
            alpha = 50
            style = Paint.Style.STROKE
            strokeWidth = (unit * 0.004f).coerceAtLeast(1.5f)
        }
        val inset = unit * 0.022f
        canvas.drawRect(inset, inset, width - inset, height - inset, innerAccent)
    }

    private fun drawEnvironment(
        canvas: Canvas,
        width: Int,
        height: Int,
        unit: Float,
        env: SceneEnvironment,
        palette: ComicPalette,
        rng: Random,
        shotIndex: Int,
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        val groundTop = h * 0.72f

        when (env) {
            SceneEnvironment.SPACE -> {
                val sky = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, 0f, h,
                        intArrayOf(Color.parseColor("#040613"), Color.parseColor("#0E1A40"), Color.parseColor("#1E1B4B")),
                        null, Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, w, h, sky)

                // Soft nebula clouds
                listOf(
                    Triple(w * 0.25f, h * 0.30f, Color.argb(72, 139, 92, 246)),
                    Triple(w * 0.76f, h * 0.62f, Color.argb(66, 56, 225, 198)),
                ).forEach { (nx, ny, nc) ->
                    val neb = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = RadialGradient(nx, ny, unit * 0.55f, nc, Color.TRANSPARENT, Shader.TileMode.CLAMP)
                    }
                    canvas.drawCircle(nx, ny, unit * 0.55f, neb)
                }

                // Twinkling stars
                val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                repeat(70) {
                    val sx = rng.nextFloat() * w
                    val sy = rng.nextFloat() * h
                    val sr = (1.5f + rng.nextFloat() * 3.8f) * (unit / 720f)
                    starPaint.color = if (rng.nextFloat() > 0.2f) Color.WHITE else Color.parseColor("#93C5FD")
                    starPaint.alpha = (110 + rng.nextInt(145))
                    canvas.drawCircle(sx, sy, sr, starPaint)
                }

                // Ringed planet in upper corner
                val px = if (shotIndex % 2 == 0) w * 0.22f else w * 0.78f
                val py = h * 0.25f
                val pr = unit * 0.14f
                canvas.drawOval(
                    RectF(px - pr * 1.9f, py - pr * 0.38f, px + pr * 1.9f, py + pr * 0.42f),
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.parseColor("#FDE68A")
                        style = Paint.Style.STROKE
                        strokeWidth = pr * 0.14f
                        alpha = 180
                    },
                )
                canvas.drawCircle(
                    px, py, pr,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(px - pr, py - pr, px + pr, py + pr, Color.parseColor("#F59E0B"), Color.parseColor("#7C3AED"), Shader.TileMode.CLAMP)
                    },
                )
            }

            SceneEnvironment.NEON_CITY -> {
                val sky = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, 0f, h,
                        intArrayOf(Color.parseColor("#070A1B"), Color.parseColor("#1E1B4B"), Color.parseColor("#4C1D95")),
                        null, Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, w, h, sky)

                // Neon skyline silhouettes with glowing windows
                val bldgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0D132B") }
                val winCyan = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#38E1C6"); alpha = 190 }
                val winPink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF2E7E"); alpha = 190 }
                var bx = -10f
                while (bx < w + 20f) {
                    val bw = unit * (0.11f + rng.nextFloat() * 0.11f)
                    val bh = h * (0.28f + rng.nextFloat() * 0.30f)
                    val top = groundTop - bh + h * 0.05f
                    canvas.drawRect(bx, top, bx + bw, groundTop + h * 0.08f, bldgPaint)
                    var wy = top + unit * 0.03f
                    while (wy < groundTop - unit * 0.02f) {
                        var wx = bx + unit * 0.02f
                        while (wx < bx + bw - unit * 0.025f) {
                            if (rng.nextFloat() > 0.42f) {
                                canvas.drawRect(
                                    wx, wy, wx + unit * 0.016f, wy + unit * 0.024f,
                                    if (rng.nextBoolean()) winCyan else winPink,
                                )
                            }
                            wx += unit * 0.03f
                        }
                        wy += unit * 0.048f
                    }
                    bx += bw - unit * 0.01f
                }

                // Glowing perspective neon floor grid
                canvas.drawRect(0f, groundTop, w, h, Paint().apply { color = Color.parseColor("#090C1C") })
                val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#38E1C6")
                    alpha = 110
                    strokeWidth = (unit * 0.004f).coerceAtLeast(1.5f)
                }
                for (i in 0..8) {
                    val t = i / 8f
                    val gy = groundTop + (h - groundTop) * (t * t)
                    canvas.drawLine(0f, gy, w, gy, gridPaint)
                }
                for (i in -5..5) {
                    canvas.drawLine(w * 0.5f + i * w * 0.06f, groundTop, w * 0.5f + i * w * 0.24f, h, gridPaint)
                }
                canvas.drawLine(0f, groundTop, w, groundTop, Paint().apply { color = Color.parseColor("#FF2E7E"); strokeWidth = unit * 0.008f })
            }

            SceneEnvironment.NATURE_SUNSET -> {
                val sky = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, 0f, groundTop,
                        intArrayOf(Color.parseColor("#1D4ED8"), Color.parseColor("#EC4899"), Color.parseColor("#FBBF24")),
                        null, Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, w, h, sky)

                // Sun with soft golden halo
                val sx = w * 0.5f
                val sy = groundTop - unit * 0.22f
                val sr = unit * 0.20f
                canvas.drawCircle(
                    sx, sy, sr * 1.9f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = RadialGradient(sx, sy, sr * 1.9f, Color.argb(135, 255, 240, 180), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                    },
                )
                canvas.drawCircle(sx, sy, sr, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FEF08A") })

                // Layered parallax mountains
                fun drawMountain(colorHex: String, peakY: Float, shift: Float) {
                    val p = Path().apply {
                        moveTo(0f, groundTop + h * 0.05f)
                        lineTo(w * (0.20f + shift), peakY + unit * 0.06f)
                        lineTo(w * (0.45f + shift), peakY + unit * 0.16f)
                        lineTo(w * (0.76f + shift), peakY)
                        lineTo(w, groundTop - unit * 0.05f)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }
                    canvas.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(colorHex) })
                }
                drawMountain("#4C1D95", groundTop - unit * 0.28f, -0.04f)
                drawMountain("#1E293B", groundTop - unit * 0.14f, 0.06f)

                // Reflective water/ground plane
                canvas.drawRect(
                    0f, groundTop, w, h,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(0f, groundTop, 0f, h, Color.parseColor("#0F172A"), Color.parseColor("#312E81"), Shader.TileMode.CLAMP)
                    },
                )
                // Soft shimmering sun reflection lines
                val refPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#FDE68A")
                    alpha = 110
                    strokeCap = Paint.Cap.ROUND
                }
                for (i in 0..7) {
                    val ry = groundTop + unit * 0.03f + i * unit * 0.045f
                    val half = unit * (0.18f - i * 0.015f).coerceAtLeast(0.04f)
                    refPaint.strokeWidth = unit * 0.008f
                    canvas.drawLine(sx - half, ry, sx + half, ry, refPaint)
                }
            }

            SceneEnvironment.CAFE_INDOOR -> {
                val wall = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, 0f, h,
                        intArrayOf(Color.parseColor("#1C1917"), Color.parseColor("#44403C"), Color.parseColor("#78350F")),
                        null, Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, w, h, wall)
                // Warm hanging Edison lamps
                listOf(w * 0.24f, w * 0.76f).forEachIndexed { idx, lx ->
                    val ly = h * (if (idx == 0) 0.18f else 0.14f)
                    canvas.drawLine(lx, 0f, lx, ly, Paint().apply { color = Color.parseColor("#0C0A09"); strokeWidth = unit * 0.008f })
                    canvas.drawCircle(
                        lx, ly + unit * 0.03f, unit * 0.24f,
                        Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            shader = RadialGradient(lx, ly + unit * 0.03f, unit * 0.24f, Color.argb(115, 253, 224, 71), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                        },
                    )
                    canvas.drawCircle(lx, ly + unit * 0.02f, unit * 0.035f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FEF08A") })
                }
                // Cozy bokeh circles
                val bokeh = Paint(Paint.ANTI_ALIAS_FLAG)
                repeat(12) {
                    val bx = rng.nextFloat() * w
                    val by = rng.nextFloat() * groundTop
                    bokeh.color = Color.parseColor(if (rng.nextBoolean()) "#FDE68A" else "#FB923C")
                    bokeh.alpha = 45 + rng.nextInt(45)
                    canvas.drawCircle(bx, by, unit * (0.04f + rng.nextFloat() * 0.05f), bokeh)
                }
                // Warm wooden counter top
                canvas.drawRect(
                    0f, groundTop, w, h,
                    Paint().apply {
                        shader = LinearGradient(0f, groundTop, 0f, h, Color.parseColor("#92400E"), Color.parseColor("#451A03"), Shader.TileMode.CLAMP)
                    },
                )
                canvas.drawRect(0f, groundTop, w, groundTop + unit * 0.015f, Paint().apply { color = Color.parseColor("#F59E0B"); alpha = 150 })
            }

            SceneEnvironment.STUDIO_STAGE -> {
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, 0f, h,
                        intArrayOf(Color.parseColor("#090D16"), Color.parseColor("#111827"), Color.parseColor("#1E293B")),
                        null, Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, w, h, bg)
                // Dramatic dual volumetric spotlights
                fun drawBeam(originX: Float, targetX: Float, colorHex: String) {
                    val path = Path().apply {
                        moveTo(originX - unit * 0.04f, 0f)
                        lineTo(originX + unit * 0.04f, 0f)
                        lineTo(targetX + unit * 0.34f, groundTop + unit * 0.08f)
                        lineTo(targetX - unit * 0.34f, groundTop + unit * 0.08f)
                        close()
                    }
                    val c = Color.parseColor(colorHex)
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(originX, 0f, targetX, groundTop, Color.argb(120, Color.red(c), Color.green(c), Color.blue(c)), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                    }
                    canvas.drawPath(path, p)
                }
                drawBeam(w * 0.16f, w * 0.48f, "#38E1C6")
                drawBeam(w * 0.84f, w * 0.52f, "#FF6B4A")

                // Glossy circular stage deck
                canvas.drawRect(0f, groundTop, w, h, Paint().apply { color = Color.parseColor("#070A12") })
                canvas.drawOval(
                    RectF(w * 0.05f, groundTop - unit * 0.06f, w * 0.95f, groundTop + unit * 0.22f),
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1E293B") },
                )
                canvas.drawOval(
                    RectF(w * 0.05f, groundTop - unit * 0.06f, w * 0.95f, groundTop + unit * 0.22f),
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.parseColor("#38E1C6")
                        style = Paint.Style.STROKE
                        strokeWidth = unit * 0.008f
                        alpha = 180
                    },
                )
            }

            SceneEnvironment.COMIC_POP -> {
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, 0f, h,
                        intArrayOf(palette.bgTop, palette.bgMid, palette.bgBottom),
                        null, Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, w, h, bgPaint)

                // Bold comic starburst rays
                val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.rayColor
                    alpha = 85
                }
                val rayCount = 16
                val outerR = maxOf(w, h) * 0.95f
                val step = (2.0 * PI) / rayCount
                val centerY = h * 0.48f
                for (i in 0 until rayCount) {
                    val a0 = i * step + (shotIndex * 0.16)
                    val a1 = a0 + step * 0.42
                    val path = Path().apply {
                        moveTo(w * 0.5f, centerY)
                        lineTo(w * 0.5f + (cos(a0) * outerR).toFloat(), centerY + (sin(a0) * outerR).toFloat())
                        lineTo(w * 0.5f + (cos(a1) * outerR).toFloat(), centerY + (sin(a1) * outerR).toFloat())
                        close()
                    }
                    canvas.drawPath(path, rayPaint)
                }

                // Crisp halftone comic dot strip
                val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.BLACK
                    alpha = 28
                }
                val dotStep = (unit * 0.052f).coerceAtLeast(16f)
                var dy = dotStep * 0.5f
                while (dy < h * 0.22f) {
                    val r = dotStep * 0.22f * (1f - dy / (h * 0.24f))
                    var dx = dotStep * 0.5f
                    while (dx < w) {
                        canvas.drawCircle(dx, dy, r, dotPaint)
                        dx += dotStep
                    }
                    dy += dotStep
                }

                // Curved bold horizon floor
                canvas.drawOval(
                    RectF(-w * 0.2f, groundTop, w * 1.2f, h * 1.35f),
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0D1224"); alpha = 195 },
                )
            }
        }
    }

    private fun drawRocketHero(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        unit: Float,
        palette: ComicPalette,
        inkPaint: Paint,
    ) {
        // Blazing rocket exhaust flame
        val flamePath = Path().apply {
            moveTo(cx - unit * 0.09f, cy + unit * 0.20f)
            quadTo(cx, cy + unit * 0.44f, cx + unit * 0.09f, cy + unit * 0.20f)
            close()
        }
        canvas.drawPath(flamePath, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF5E00") })
        val innerFlame = Path().apply {
            moveTo(cx - unit * 0.05f, cy + unit * 0.20f)
            quadTo(cx, cy + unit * 0.34f, cx + unit * 0.05f, cy + unit * 0.20f)
            close()
        }
        canvas.drawPath(innerFlame, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FEF08A") })

        // Left & right swept fins
        val finPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.accent }
        val leftFin = Path().apply {
            moveTo(cx - unit * 0.11f, cy + unit * 0.04f)
            lineTo(cx - unit * 0.24f, cy + unit * 0.24f)
            lineTo(cx - unit * 0.08f, cy + unit * 0.18f)
            close()
        }
        val rightFin = Path().apply {
            moveTo(cx + unit * 0.11f, cy + unit * 0.04f)
            lineTo(cx + unit * 0.24f, cy + unit * 0.24f)
            lineTo(cx + unit * 0.08f, cy + unit * 0.18f)
            close()
        }
        canvas.drawPath(leftFin, finPaint)
        canvas.drawPath(leftFin, inkPaint)
        canvas.drawPath(rightFin, finPaint)
        canvas.drawPath(rightFin, inkPaint)

        // Sleek rocket fuselage
        val hull = RectF(cx - unit * 0.13f, cy - unit * 0.28f, cx + unit * 0.13f, cy + unit * 0.21f)
        canvas.drawRoundRect(hull, unit * 0.13f, unit * 0.16f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F8FAFC") })
        // Nose cone accent
        val nose = Path().apply {
            moveTo(cx, cy - unit * 0.34f)
            quadTo(cx - unit * 0.12f, cy - unit * 0.20f, cx - unit * 0.12f, cy - unit * 0.12f)
            lineTo(cx + unit * 0.12f, cy - unit * 0.12f)
            quadTo(cx + unit * 0.12f, cy - unit * 0.20f, cx, cy - unit * 0.34f)
            close()
        }
        canvas.drawPath(nose, finPaint)
        canvas.drawPath(nose, inkPaint)
        canvas.drawRoundRect(hull, unit * 0.13f, unit * 0.16f, inkPaint)

        // Glowing cyan porthole window
        canvas.drawCircle(cx, cy - unit * 0.02f, unit * 0.068f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#38BDF8") })
        canvas.drawCircle(cx, cy - unit * 0.02f, unit * 0.068f, inkPaint)
        canvas.drawCircle(cx - unit * 0.02f, cy - unit * 0.04f, unit * 0.018f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
    }

    private fun drawRobotHero(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        unit: Float,
        palette: ComicPalette,
        mood: CartoonMood,
        inkPaint: Paint,
    ) {
        val metalLight = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E2E8F0") }
        val metalDark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#94A3B8") }
        val visorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A") }
        val ledPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.accentSecondary }

        // Antenna
        canvas.drawLine(cx, cy - unit * 0.22f, cx, cy - unit * 0.32f, inkPaint)
        canvas.drawCircle(cx, cy - unit * 0.34f, unit * 0.036f, ledPaint)
        canvas.drawCircle(cx, cy - unit * 0.34f, unit * 0.036f, inkPaint)

        // Arms
        val armLift = if (mood == CartoonMood.HAPPY || mood == CartoonMood.LAUGH) -unit * 0.08f else unit * 0.02f
        val lArm = RectF(cx - unit * 0.33f, cy + unit * 0.02f + armLift, cx - unit * 0.21f, cy + unit * 0.22f + armLift)
        val rArm = RectF(cx + unit * 0.21f, cy + unit * 0.02f - armLift * 0.5f, cx + unit * 0.33f, cy + unit * 0.22f - armLift * 0.5f)
        canvas.drawRoundRect(lArm, unit * 0.05f, unit * 0.05f, metalDark)
        canvas.drawRoundRect(lArm, unit * 0.05f, unit * 0.05f, inkPaint)
        canvas.drawRoundRect(rArm, unit * 0.05f, unit * 0.05f, metalDark)
        canvas.drawRoundRect(rArm, unit * 0.05f, unit * 0.05f, inkPaint)

        // Torso
        val torso = RectF(cx - unit * 0.20f, cy + unit * 0.03f, cx + unit * 0.20f, cy + unit * 0.28f)
        canvas.drawRoundRect(torso, unit * 0.06f, unit * 0.06f, metalLight)
        canvas.drawRoundRect(torso, unit * 0.06f, unit * 0.06f, inkPaint)
        // Glowing power core on chest
        canvas.drawCircle(cx, cy + unit * 0.15f, unit * 0.055f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.accent })
        canvas.drawCircle(cx, cy + unit * 0.15f, unit * 0.03f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })

        // Rounded Robot Head
        val head = RectF(cx - unit * 0.22f, cy - unit * 0.22f, cx + unit * 0.22f, cy + unit * 0.04f)
        canvas.drawRoundRect(head, unit * 0.09f, unit * 0.09f, metalLight)
        canvas.drawRoundRect(head, unit * 0.09f, unit * 0.09f, inkPaint)

        // Dark Visor Screen
        val visor = RectF(cx - unit * 0.17f, cy - unit * 0.16f, cx + unit * 0.17f, cy - unit * 0.01f)
        canvas.drawRoundRect(visor, unit * 0.04f, unit * 0.04f, visorPaint)

        // Expressive LED Eyes
        when (mood) {
            CartoonMood.LAUGH, CartoonMood.HAPPY -> {
                val eyeStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#38E1C6")
                    style = Paint.Style.STROKE
                    strokeWidth = unit * 0.018f
                    strokeCap = Paint.Cap.ROUND
                }
                canvas.drawArc(RectF(cx - unit * 0.12f, cy - unit * 0.12f, cx - unit * 0.03f, cy - unit * 0.04f), 190f, 160f, false, eyeStroke)
                canvas.drawArc(RectF(cx + unit * 0.03f, cy - unit * 0.12f, cx + unit * 0.12f, cy - unit * 0.04f), 190f, 160f, false, eyeStroke)
            }
            CartoonMood.SHOCK -> {
                canvas.drawCircle(cx - unit * 0.075f, cy - unit * 0.085f, unit * 0.036f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF6B4A") })
                canvas.drawCircle(cx + unit * 0.075f, cy - unit * 0.085f, unit * 0.036f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF6B4A") })
            }
            else -> {
                canvas.drawRoundRect(RectF(cx - unit * 0.11f, cy - unit * 0.11f, cx - unit * 0.04f, cy - unit * 0.06f), unit * 0.02f, unit * 0.02f, ledPaint)
                canvas.drawRoundRect(RectF(cx + unit * 0.04f, cy - unit * 0.11f, cx + unit * 0.11f, cy - unit * 0.06f), unit * 0.02f, unit * 0.02f, ledPaint)
            }
        }
    }

    private fun drawCatHero(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        unit: Float,
        palette: ComicPalette,
        mood: CartoonMood,
        inkPaint: Paint,
    ) {
        val fur = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FBBF24") }
        val innerEar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F472B6") }

        // Cute cat ears
        val lEar = Path().apply {
            moveTo(cx - unit * 0.21f, cy - unit * 0.10f)
            lineTo(cx - unit * 0.24f, cy - unit * 0.31f)
            lineTo(cx - unit * 0.06f, cy - unit * 0.22f)
            close()
        }
        val rEar = Path().apply {
            moveTo(cx + unit * 0.21f, cy - unit * 0.10f)
            lineTo(cx + unit * 0.24f, cy - unit * 0.31f)
            lineTo(cx + unit * 0.06f, cy - unit * 0.22f)
            close()
        }
        canvas.drawPath(lEar, fur)
        canvas.drawPath(lEar, inkPaint)
        canvas.drawPath(rEar, fur)
        canvas.drawPath(rEar, inkPaint)
        canvas.drawCircle(cx - unit * 0.17f, cy - unit * 0.21f, unit * 0.03f, innerEar)
        canvas.drawCircle(cx + unit * 0.17f, cy - unit * 0.21f, unit * 0.03f, innerEar)

        // Curled playful tail
        val tail = Path().apply {
            moveTo(cx + unit * 0.20f, cy + unit * 0.22f)
            cubicTo(cx + unit * 0.38f, cy + unit * 0.24f, cx + unit * 0.38f, cy + unit * 0.02f, cx + unit * 0.29f, cy + unit * 0.02f)
        }
        canvas.drawPath(tail, Paint(inkPaint).apply { color = Color.parseColor("#F59E0B"); strokeWidth = unit * 0.055f })
        canvas.drawPath(tail, inkPaint)

        // Plump body + head
        val body = RectF(cx - unit * 0.24f, cy - unit * 0.23f, cx + unit * 0.24f, cy + unit * 0.27f)
        canvas.drawRoundRect(body, unit * 0.22f, unit * 0.22f, fur)
        canvas.drawRoundRect(body, unit * 0.22f, unit * 0.22f, inkPaint)

        // Cute white belly patch
        canvas.drawOval(RectF(cx - unit * 0.14f, cy + unit * 0.06f, cx + unit * 0.14f, cy + unit * 0.24f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFFBEB") })

        // Face eyes + nose + whiskers
        drawStandardFace(canvas, cx, cy - unit * 0.04f, unit, palette, mood, inkPaint)
        canvas.drawCircle(cx, cy + unit * 0.035f, unit * 0.018f, innerEar)
        val whisk = Paint(inkPaint).apply { strokeWidth = (unit * 0.007f).coerceAtLeast(2f) }
        canvas.drawLine(cx - unit * 0.14f, cy + unit * 0.02f, cx - unit * 0.27f, cy + unit * 0.005f, whisk)
        canvas.drawLine(cx - unit * 0.14f, cy + unit * 0.05f, cx - unit * 0.26f, cy + unit * 0.07f, whisk)
        canvas.drawLine(cx + unit * 0.14f, cy + unit * 0.02f, cx + unit * 0.27f, cy + unit * 0.005f, whisk)
        canvas.drawLine(cx + unit * 0.14f, cy + unit * 0.05f, cx + unit * 0.26f, cy + unit * 0.07f, whisk)
    }

    private fun drawCoffeeHero(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        unit: Float,
        palette: ComicPalette,
        mood: CartoonMood,
        inkPaint: Paint,
    ) {
        // Rising aromatic steam swirls
        val steam = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            alpha = 185
            style = Paint.Style.STROKE
            strokeWidth = unit * 0.022f
            strokeCap = Paint.Cap.ROUND
        }
        listOf(-0.08f, 0f, 0.08f).forEachIndexed { idx, dx ->
            val sx = cx + unit * dx
            val sy = cy - unit * (0.20f + (idx % 2) * 0.03f)
            val p = Path().apply {
                moveTo(sx, sy)
                cubicTo(sx - unit * 0.04f, sy - unit * 0.07f, sx + unit * 0.04f, sy - unit * 0.12f, sx, sy - unit * 0.19f)
            }
            canvas.drawPath(p, steam)
        }

        // Cup handle
        canvas.drawArc(
            RectF(cx + unit * 0.13f, cy - unit * 0.05f, cx + unit * 0.30f, cy + unit * 0.16f),
            -90f, 180f, false, Paint(inkPaint).apply { strokeWidth = unit * 0.045f; color = Color.WHITE },
        )
        canvas.drawArc(
            RectF(cx + unit * 0.13f, cy - unit * 0.05f, cx + unit * 0.30f, cy + unit * 0.16f),
            -90f, 180f, false, inkPaint,
        )

        // Cup body
        val cup = Path().apply {
            moveTo(cx - unit * 0.21f, cy - unit * 0.14f)
            lineTo(cx + unit * 0.21f, cy - unit * 0.14f)
            lineTo(cx + unit * 0.16f, cy + unit * 0.23f)
            quadTo(cx, cy + unit * 0.29f, cx - unit * 0.16f, cy + unit * 0.23f)
            close()
        }
        canvas.drawPath(cup, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFF7ED") })
        canvas.drawPath(cup, inkPaint)

        // Rich espresso rim
        canvas.drawOval(RectF(cx - unit * 0.21f, cy - unit * 0.18f, cx + unit * 0.21f, cy - unit * 0.09f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#78350F") })
        canvas.drawOval(RectF(cx - unit * 0.21f, cy - unit * 0.18f, cx + unit * 0.21f, cy - unit * 0.09f), inkPaint)

        // Happy face on cup
        drawStandardFace(canvas, cx, cy + unit * 0.03f, unit, palette, mood, inkPaint)
    }

    private fun drawChibiHero(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        unit: Float,
        palette: ComicPalette,
        mood: CartoonMood,
        inkPaint: Paint,
        shotIndex: Int,
    ) {
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.characterMain }
        val shadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.characterShade }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.accent }

        // Dynamic expressive floating arms
        val armY = cy + unit * 0.06f
        val armOffset = if (mood == CartoonMood.SHOCK || mood == CartoonMood.LAUGH) -unit * 0.15f else unit * 0.02f
        val leftArm = RectF(cx - unit * 0.35f, armY + armOffset - unit * 0.08f, cx - unit * 0.18f, armY + armOffset + unit * 0.08f)
        val rightArm = RectF(cx + unit * 0.18f, armY - armOffset * 0.45f - unit * 0.08f, cx + unit * 0.35f, armY - armOffset * 0.45f + unit * 0.08f)
        canvas.drawOval(leftArm, bodyPaint)
        canvas.drawOval(leftArm, inkPaint)
        canvas.drawOval(rightArm, bodyPaint)
        canvas.drawOval(rightArm, inkPaint)

        // Rounded capsule character body
        val bodyRect = RectF(cx - unit * 0.24f, cy - unit * 0.24f, cx + unit * 0.24f, cy + unit * 0.28f)
        canvas.drawRoundRect(bodyRect, unit * 0.22f, unit * 0.22f, bodyPaint)
        // Side shading crescent
        val shadeRect = RectF(cx + unit * 0.06f, cy - unit * 0.20f, cx + unit * 0.22f, cy + unit * 0.24f)
        canvas.drawRoundRect(shadeRect, unit * 0.14f, unit * 0.14f, shadePaint)
        // Specular comic shine dot
        canvas.drawOval(
            RectF(cx - unit * 0.16f, cy - unit * 0.18f, cx - unit * 0.08f, cy - unit * 0.10f),
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(175, 255, 255, 255) },
        )
        canvas.drawRoundRect(bodyRect, unit * 0.22f, unit * 0.22f, inkPaint)

        // Stylish scarf/collar badge
        if (shotIndex % 2 == 0) {
            val scarf = RectF(cx - unit * 0.18f, cy + unit * 0.15f, cx + unit * 0.18f, cy + unit * 0.23f)
            canvas.drawRoundRect(scarf, unit * 0.04f, unit * 0.04f, accentPaint)
            canvas.drawRoundRect(scarf, unit * 0.04f, unit * 0.04f, inkPaint)
        }

        // Cute blush cheeks
        val blush = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(115, 255, 85, 125) }
        canvas.drawOval(RectF(cx - unit * 0.17f, cy + unit * 0.03f, cx - unit * 0.09f, cy + unit * 0.08f), blush)
        canvas.drawOval(RectF(cx + unit * 0.09f, cy + unit * 0.03f, cx + unit * 0.17f, cy + unit * 0.08f), blush)

        drawStandardFace(canvas, cx, cy - unit * 0.03f, unit, palette, mood, inkPaint)

        // Expressive top tuft / antenna
        canvas.drawLine(cx, cy - unit * 0.24f, cx + unit * 0.04f, cy - unit * 0.32f, inkPaint)
        canvas.drawCircle(cx + unit * 0.045f, cy - unit * 0.34f, unit * 0.038f, accentPaint)
        canvas.drawCircle(cx + unit * 0.045f, cy - unit * 0.34f, unit * 0.038f, inkPaint)
    }

    private fun drawStandardFace(
        canvas: Canvas,
        cx: Float,
        eyeY: Float,
        unit: Float,
        palette: ComicPalette,
        mood: CartoonMood,
        inkPaint: Paint,
    ) {
        val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.accent }
        val eyeDx = unit * 0.095f
        val eyeR = unit * 0.055f

        if (mood == CartoonMood.COOL) {
            val glassL = RectF(cx - unit * 0.17f, eyeY - unit * 0.045f, cx - unit * 0.02f, eyeY + unit * 0.045f)
            val glassR = RectF(cx + unit * 0.02f, eyeY - unit * 0.045f, cx + unit * 0.17f, eyeY + unit * 0.045f)
            val darkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0B0D14") }
            canvas.drawRoundRect(glassL, unit * 0.02f, unit * 0.02f, darkPaint)
            canvas.drawRoundRect(glassR, unit * 0.02f, unit * 0.02f, darkPaint)
            canvas.drawLine(glassL.right, eyeY - unit * 0.01f, glassR.left, eyeY - unit * 0.01f, inkPaint)
            val glint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeWidth = unit * 0.01f; strokeCap = Paint.Cap.ROUND }
            canvas.drawLine(glassL.left + unit * 0.03f, glassL.top + unit * 0.02f, glassL.left + unit * 0.06f, glassL.top + unit * 0.05f, glint)
            canvas.drawLine(glassR.left + unit * 0.03f, glassR.top + unit * 0.02f, glassR.left + unit * 0.06f, glassR.top + unit * 0.05f, glint)
        } else if (mood == CartoonMood.LAUGH) {
            canvas.drawArc(RectF(cx - eyeDx - eyeR, eyeY - eyeR * 0.7f, cx - eyeDx + eyeR, eyeY + eyeR * 0.7f), 190f, 160f, false, inkPaint)
            canvas.drawArc(RectF(cx + eyeDx - eyeR, eyeY - eyeR * 0.7f, cx + eyeDx + eyeR, eyeY + eyeR * 0.7f), 190f, 160f, false, inkPaint)
        } else {
            val rBoost = if (mood == CartoonMood.SHOCK) 1.24f else 1.0f
            canvas.drawCircle(cx - eyeDx, eyeY, eyeR * rBoost, whitePaint)
            canvas.drawCircle(cx + eyeDx, eyeY, eyeR * rBoost, whitePaint)
            canvas.drawCircle(cx - eyeDx, eyeY, eyeR * rBoost, inkPaint)
            canvas.drawCircle(cx + eyeDx, eyeY, eyeR * rBoost, inkPaint)
            val pupilR = if (mood == CartoonMood.SHOCK) eyeR * 0.34f else eyeR * 0.48f
            val pupilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0B0D14") }
            val pxShift = if (mood == CartoonMood.THINK) unit * 0.02f else 0f
            canvas.drawCircle(cx - eyeDx + pxShift, eyeY, pupilR, pupilPaint)
            canvas.drawCircle(cx + eyeDx + pxShift, eyeY, pupilR, pupilPaint)
            canvas.drawCircle(cx - eyeDx + pxShift - pupilR * 0.35f, eyeY - pupilR * 0.35f, pupilR * 0.32f, whitePaint)
            canvas.drawCircle(cx + eyeDx + pxShift - pupilR * 0.35f, eyeY - pupilR * 0.35f, pupilR * 0.32f, whitePaint)
        }

        val mouthY = eyeY + unit * 0.13f
        when (mood) {
            CartoonMood.SHOCK -> {
                val mRect = RectF(cx - unit * 0.06f, mouthY - unit * 0.055f, cx + unit * 0.06f, mouthY + unit * 0.075f)
                canvas.drawOval(mRect, accentPaint)
                canvas.drawOval(mRect, inkPaint)
            }
            CartoonMood.LAUGH, CartoonMood.HAPPY -> {
                val mRect = RectF(cx - unit * 0.10f, mouthY - unit * 0.03f, cx + unit * 0.10f, mouthY + unit * 0.09f)
                canvas.drawArc(mRect, 0f, 180f, true, accentPaint)
                canvas.drawArc(mRect, 0f, 180f, true, inkPaint)
            }
            CartoonMood.THINK -> {
                canvas.drawLine(cx - unit * 0.07f, mouthY + unit * 0.02f, cx + unit * 0.06f, mouthY - unit * 0.01f, inkPaint)
            }
            CartoonMood.COOL -> {
                val mRect = RectF(cx - unit * 0.07f, mouthY - unit * 0.02f, cx + unit * 0.09f, mouthY + unit * 0.05f)
                canvas.drawArc(mRect, 15f, 145f, false, inkPaint)
            }
        }
    }

    private fun drawParticlesAndSparkles(
        canvas: Canvas,
        width: Int,
        height: Int,
        unit: Float,
        env: SceneEnvironment,
        palette: ComicPalette,
        rng: Random,
    ) {
        drawSparkle(canvas, width * 0.16f, height * 0.30f, unit * 0.045f, Color.WHITE)
        drawSparkle(canvas, width * 0.85f, height * 0.54f, unit * 0.040f, palette.accentSecondary)
        drawSparkle(canvas, width * 0.20f, height * 0.62f, unit * 0.032f, palette.rimLight)

        val pPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        repeat(if (env == SceneEnvironment.STUDIO_STAGE) 18 else 10) {
            pPaint.color = if (rng.nextBoolean()) palette.accent else palette.accentSecondary
            pPaint.alpha = 140 + rng.nextInt(90)
            val px = rng.nextFloat() * width
            val py = rng.nextFloat() * height * 0.78f
            val r = unit * (0.008f + rng.nextFloat() * 0.012f)
            canvas.drawCircle(px, py, r, pPaint)
        }
    }

    private fun drawComicSticker(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        text: String,
        fill: Int,
        inkPaint: Paint,
    ) {
        val spikes = 10
        val path = Path()
        for (i in 0 until spikes * 2) {
            val r = if (i % 2 == 0) radius * 1.15f else radius * 0.78f
            val a = (i * PI / spikes) - PI / 2
            val px = cx + (cos(a) * r).toFloat()
            val py = cy + (sin(a) * r).toFloat()
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        canvas.save()
        canvas.rotate(10f, cx, cy)
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fill })
        canvas.drawPath(path, inkPaint)
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = radius * 0.36f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setShadowLayer(4f, 2f, 2f, Color.BLACK)
        }
        canvas.drawText(text, cx, cy + radius * 0.14f, tp)
        canvas.restore()
    }

    private fun drawSparkle(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        val p = Path().apply {
            moveTo(cx, cy - r)
            quadTo(cx, cy, cx + r, cy)
            quadTo(cx, cy, cx, cy + r)
            quadTo(cx, cy, cx - r, cy)
            quadTo(cx, cy, cx, cy - r)
            close()
        }
        canvas.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    }
}
