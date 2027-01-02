package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.media.VideoMediaHelper
import com.example.model.AutoProduceStep
import com.example.model.AutoProduceStepStatus
import com.example.model.QualityScorecard
import com.example.ui.AutoProduceUiState
import com.example.ui.components.InlineMp4Player
import com.example.ui.components.Mp4PreviewDialog
import com.example.ui.components.TimecodePill
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.CyanAi
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ErrorContainerDark
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.OnErrorContainerDark
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import java.util.Locale

@Composable
fun AutoProduceControlsCard(
    autoModeEnabled: Boolean,
    onAutoModeChange: (Boolean) -> Unit,
    autoExportMp4: Boolean,
    onAutoExportMp4Change: (Boolean) -> Unit,
    is3D: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (autoModeEnabled) CyanContainer.copy(alpha = 0.55f) else ObsidianBg,
        border = BorderStroke(
            width = 1.dp,
            color = if (autoModeEnabled) CyanAi.copy(alpha = 0.65f) else ObsidianBorder,
        ),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(CyanAi.copy(alpha = 0.25f), CoralPrimary.copy(alpha = 0.25f))
                                )
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = CyanAi,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "Auto-Produce 1 Prompt",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = InkPrimary,
                            )
                            TimecodePill(text = "TARGET 10/10", accent = StatusSuccess)
                        }
                        Text(
                            text = "Naskah + Audit AI + Gambar/3D + TTS Gratis + Musik",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary,
                        )
                    }
                }
                Switch(
                    checked = autoModeEnabled,
                    onCheckedChange = onAutoModeChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBg,
                        checkedTrackColor = CyanAi,
                        uncheckedThumbColor = InkSecondary,
                        uncheckedTrackColor = ObsidianSurfaceHigh,
                    ),
                    modifier = Modifier.testTag("auto_produce_toggle"),
                )
            }

            if (autoModeEnabled && !is3D) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Langsung Export MP4 ke Galeri",
                            style = MaterialTheme.typography.labelLarge,
                            color = InkPrimary,
                        )
                        Text(
                            text = "24 FPS HD + Hook Banner + Progress Bar (0 biaya)",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted,
                        )
                    }
                    Switch(
                        checked = autoExportMp4,
                        onCheckedChange = onAutoExportMp4Change,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ObsidianBg,
                            checkedTrackColor = CoralPrimary,
                            uncheckedThumbColor = InkSecondary,
                            uncheckedTrackColor = ObsidianSurfaceHigh,
                        ),
                        modifier = Modifier.testTag("auto_export_mp4_toggle"),
                    )
                }
            }
        }
    }
}

@Composable
fun AutoProduceProgressCard(
    state: AutoProduceUiState.Running,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    CircularProgressIndicator(
                        color = CyanAi,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp),
                    )
                    Column {
                        Text(
                            text = "Memproduksi Video Otomatis…",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = InkPrimary,
                        )
                        Text(
                            text = state.currentLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = CyanAi,
                        )
                    }
                }
                Text(
                    text = "${(state.progress * 100).toInt()}%",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = CoralPrimary,
                )
            }

            LinearProgressIndicator(
                progress = { state.progress.coerceIn(0f, 1f) },
                color = CyanAi,
                trackColor = ObsidianSurfaceHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.steps.forEach { step ->
                    AutoProduceStepRow(step)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("auto_produce_cancel_button"),
                ) {
                    Text("Batalkan", color = InkSecondary)
                }
            }
        }
    }
}

@Composable
fun AutoProduceCompleted2DCard(
    state: AutoProduceUiState.Completed2D,
    onOpenInEditor: () -> Unit,
    onRenderMp4: () -> Unit = {},
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showFullscreenPlayer by remember(state.exportUri) { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val shareUri: Uri? = state.exportUri
        if (shareUri != null) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, StatusSuccess.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MovieCreation,
                                contentDescription = null,
                                tint = StatusSuccess,
                                modifier = Modifier.size(22.dp),
                            )
                            Column {
                                Text(
                                    text = if (state.savedToGallery) "Video MP4 Siap & Tersimpan!" else "Video MP4 Siap Diputar!",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = InkPrimary,
                                )
                                Text(
                                    text = state.exportFileName.ifBlank { "Movies/FrameCut" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkSecondary,
                                )
                            }
                        }
                        TimecodePill(text = "MP4", accent = StatusSuccess)
                    }

                    InlineMp4Player(
                        videoUri = shareUri,
                        mimeType = "video/mp4",
                        autoStart = true,
                        height = 300.dp,
                        modifier = Modifier.testTag("auto_produce_inline_mp4_player"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { showFullscreenPlayer = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StatusSuccess,
                                contentColor = ObsidianBg,
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("auto_produce_play_fullscreen_button"),
                        ) {
                            Icon(Icons.Rounded.Fullscreen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Putar Besar", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                VideoMediaHelper.openVideoExternal(context, shareUri, "video/mp4")
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("auto_produce_open_external_button"),
                        ) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = CyanAi, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Pemutar HP", color = CyanAi, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (state.exportError != null) ErrorContainerDark else ObsidianSurface,
                border = BorderStroke(
                    1.dp,
                    if (state.exportError != null) StatusError.copy(alpha = 0.6f) else CyanAi.copy(alpha = 0.5f),
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = if (state.isRenderingMp4) {
                            "Merender Video MP4… ${(state.renderProgress * 100).toInt()}%"
                        } else if (state.exportError != null) {
                            "Video MP4 belum berhasil dirender: ${state.exportError}"
                        } else {
                            "Proyek & ilustrasi sudah siap, tapi file MP4 belum dirender."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.exportError != null) OnErrorContainerDark else InkPrimary,
                    )
                    if (state.isRenderingMp4) {
                        LinearProgressIndicator(
                            progress = { state.renderProgress.coerceIn(0f, 1f) },
                            color = CyanAi,
                            trackColor = ObsidianSurfaceHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(4.dp)),
                        )
                    } else {
                        Button(
                            onClick = onRenderMp4,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanAi,
                                contentColor = ObsidianBg,
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("auto_produce_render_mp4_button"),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Render & Putar MP4 Sekarang", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        QualityScorecardCard(
            title = state.projectTitle,
            scorecard = state.scorecard,
            steps = state.steps,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (shareUri != null) {
                OutlinedButton(
                    onClick = {
                        VideoMediaHelper.shareVideoUri(
                            context = context,
                            shareUri = shareUri,
                            title = state.projectTitle,
                            mimeType = "video/mp4",
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("auto_produce_share_mp4_button"),
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, tint = CyanAi, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Bagikan MP4", color = CyanAi, fontWeight = FontWeight.Bold)
                }
            }
            Button(
                onClick = onOpenInEditor,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CoralPrimary,
                    contentColor = ObsidianBg,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("auto_produce_open_editor_button"),
            ) {
                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("Buka Editor", fontWeight = FontWeight.Bold)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onReset) {
                Text("Buat Video Baru", color = InkSecondary)
            }
        }
    }

    val fullscreenUri = state.exportUri
    if (showFullscreenPlayer && fullscreenUri != null) {
        Mp4PreviewDialog(
            videoUri = fullscreenUri,
            title = state.projectTitle,
            mimeType = "video/mp4",
            onDismiss = { showFullscreenPlayer = false },
        )
    }
}

@Composable
fun QualityScorecardCard(
    title: String,
    scorecard: QualityScorecard,
    steps: List<AutoProduceStep>,
    modifier: Modifier = Modifier,
) {
    val scoreText = String.format(Locale.US, "%.1f", scorecard.overallScore)
    val accent = if (scorecard.overallScore >= 9.0f) StatusSuccess else CyanAi

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.Verified, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                        Text(
                            text = if (scorecard.isAiVerified) "Audit Kualitas AI" else "Audit Struktur Lokal",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = accent,
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = InkPrimary,
                    )
                    if (scorecard.verdict.isNotBlank()) {
                        Text(
                            text = scorecard.verdict,
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = scoreText,
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = accent,
                        )
                        Text(
                            text = "/ 10",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary,
                        )
                    }
                }
            }

            // 5 quality dimensions bars
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                scorecard.dimensions.forEach { dim ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(dim.label, style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                            Text(
                                text = "${dim.score}/10",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (dim.score >= 9) StatusSuccess else InkPrimary,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (dim.score / 10f).coerceIn(0f, 1f) },
                            color = if (dim.score >= 9) StatusSuccess else CyanAi,
                            trackColor = ObsidianSurfaceHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                        )
                    }
                }
            }

            if (scorecard.upgradesApplied.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ObsidianBg,
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Peningkatan Otomatis Diterapkan",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = CyanAi,
                        )
                        scorecard.upgradesApplied.forEach { item ->
                            Text(
                                text = "• $item",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary,
                            )
                        }
                    }
                }
            }

            if (steps.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    steps.forEach { step ->
                        AutoProduceStepRow(step)
                    }
                }
            }
        }
    }
}

@Composable
fun AutoProduceErrorCard(
    state: AutoProduceUiState.Error,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ErrorContainerDark,
        border = BorderStroke(1.dp, StatusError.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = state.message,
                style = MaterialTheme.typography.bodyMedium,
                color = OnErrorContainerDark,
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) {
                    Text("Tutup", color = OnErrorContainerDark)
                }
            }
        }
    }
}

@Composable
private fun AutoProduceStepRow(step: AutoProduceStep) {
    val iconColor: Color = when (step.status) {
        AutoProduceStepStatus.DONE -> StatusSuccess
        AutoProduceStepStatus.RUNNING -> CyanAi
        AutoProduceStepStatus.SKIPPED -> InkMuted
        AutoProduceStepStatus.FAILED -> StatusError
        AutoProduceStepStatus.PENDING -> InkMuted
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (step.status) {
            AutoProduceStepStatus.RUNNING -> CircularProgressIndicator(
                color = CyanAi,
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp),
            )
            AutoProduceStepStatus.DONE -> Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = iconColor, modifier = Modifier.size(16.dp))
            AutoProduceStepStatus.SKIPPED -> Icon(Icons.Rounded.SkipNext, contentDescription = null, tint = iconColor, modifier = Modifier.size(16.dp))
            AutoProduceStepStatus.FAILED -> Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = iconColor, modifier = Modifier.size(16.dp))
            AutoProduceStepStatus.PENDING -> Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(ObsidianBorder),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = step.title,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (step.status == AutoProduceStepStatus.RUNNING) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (step.status == AutoProduceStepStatus.PENDING) InkMuted else InkPrimary,
            )
            if (step.detail.isNotBlank()) {
                Text(
                    text = step.detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary,
                )
            }
        }
    }
}
