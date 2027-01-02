package com.example.model

enum class AutoProduceMode(val label: String, val subtitle: String) {
    VIDEO_2D_PRO("Video 2D Sinematik", "Ilustrasi + Gerak Kamera + TTS + Musik"),
    ANIMATION_3D_PRO("Animasi 3D (Three.js)", "WebGL 60 FPS + Partikel + Narasi"),
}

enum class AutoProduceStepStatus {
    PENDING,
    RUNNING,
    DONE,
    SKIPPED,
    FAILED,
}

data class AutoProduceStep(
    val id: String,
    val title: String,
    val detail: String = "",
    val status: AutoProduceStepStatus = AutoProduceStepStatus.PENDING,
)

data class QualityDimension(
    val label: String,
    val score: Int,
    val note: String = "",
)

data class QualityScorecard(
    val overallScore: Float,
    val hookScore: Int,
    val pacingScore: Int,
    val visualScore: Int,
    val narrationScore: Int,
    val audioScore: Int,
    val verdict: String,
    val upgradesApplied: List<String> = emptyList(),
    val isAiVerified: Boolean = true,
) {
    val dimensions: List<QualityDimension>
        get() = listOf(
            QualityDimension("Hook 0–3s", hookScore),
            QualityDimension("Pacing & Ritme", pacingScore),
            QualityDimension("Visual & Komposisi", visualScore),
            QualityDimension("Narasi & Emosi", narrationScore),
            QualityDimension("Audio & Subtitle", audioScore),
        )
}

fun buildAutoProduceInitialSteps(
    is3D: Boolean,
    autoExportMp4: Boolean,
): List<AutoProduceStep> = buildList {
    add(AutoProduceStep("draft", "Riset & Naskah AI", "Menyusun konsep, hook & alur adegan"))
    add(AutoProduceStep("polish", "Audit & Polish → 10/10", "AI Critic memperbaiki hook, ritme & visual"))
    add(
        if (is3D) AutoProduceStep("visual", "Bangun Dunia 3D Three.js", "Menyusun objek, cahaya, partikel & kamera")
        else AutoProduceStep("visual", "Gambar Semua Adegan HD", "Render ilustrasi tematik per shot (gratis)")
    )
    add(
        if (is3D) AutoProduceStep("audio", "Siapkan Narator & SFX 3D", "Sinkronisasi suara Bahasa & mood musik")
        else AutoProduceStep("audio", "Rekam Narator TTS & Musik", "Suara gratis + musik latar auto-ducking")
    )
    add(AutoProduceStep("master", "Finalisasi & Color Grade", "Sinkronisasi caption, transisi & simpan proyek"))
    if (autoExportMp4 && !is3D) {
        add(AutoProduceStep("export", "Render MP4 ke Galeri", "24 FPS HD + Hook Banner + Progress Bar"))
    }
}
