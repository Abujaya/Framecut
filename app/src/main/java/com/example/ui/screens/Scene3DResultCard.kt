package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.media.VideoMediaHelper
import com.example.model.AiLanguage
import com.example.model.Scene3DCameraMode
import com.example.model.Scene3DSoundMood
import com.example.model.Scene3DSpec
import com.example.model.formatDurationShort
import com.example.model.formatTimecode
import com.example.ui.Scene3DExportState
import com.example.ui.components.Mp4PreviewDialog
import com.example.ui.components.ThreeSceneController
import com.example.ui.components.ThreeScenePreview
import com.example.ui.components.TimecodePill
import com.example.ui.theme.CaptionViolet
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
import java.io.File

@Composable
fun Scene3DResultCard(
    spec: Scene3DSpec,
    language: AiLanguage,
    exportState: Scene3DExportState,
    onExportProgress: (Float, String) -> Unit,
    onExportRecordedDone: (File, String) -> Unit,
    onExportError: (String) -> Unit,
    onExportMp4Universal: (Scene3DSpec, ThreeSceneController) -> Unit,
    onCancelExport: () -> Unit,
    onResetExport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val controller = remember { ThreeSceneController() }
    var isPlaying by remember(spec) { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var webError by remember(spec) { mutableStateOf<String?>(null) }
    var currentTimeMs by remember(spec) { mutableLongStateOf(0L) }
    var isScrubbing by remember(spec) { mutableStateOf(false) }
    var activeCamMode by remember(spec) { mutableStateOf(spec.camera.mode) }
    var activeMood by remember(spec) { mutableStateOf(spec.soundMood) }
    var previewExportMedia by remember(spec) { mutableStateOf<Pair<android.net.Uri, String>?>(null) }

    val remixedSpec = remember(spec, activeCamMode, activeMood) {
        spec.copy(
            camera = spec.camera.copy(mode = activeCamMode),
            soundMood = activeMood,
        )
    }

    val isExporting = exportState is Scene3DExportState.Exporting

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.55f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ViewInAr,
                            contentDescription = null,
                            tint = CyanAi,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = spec.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = InkPrimary,
                        )
                    }
                    if (spec.summary.isNotBlank()) {
                        Text(
                            text = spec.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary,
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TimecodePill(text = formatDurationShort(spec.durationMs), accent = CoralPrimary)
                    TimecodePill(text = "100% GRATIS", accent = StatusSuccess)
                }
            }

            ThreeScenePreview(
                spec = spec,
                language = language,
                isPlaying = isPlaying && !isExporting && !isScrubbing,
                isMuted = isMuted,
                controller = controller,
                onSceneReady = {
                    webError = null
                    controller.setCameraMode(activeCamMode.id)
                    controller.setSoundMood(activeMood.id)
                },
                onSceneError = { webError = it },
                onExportProgress = { p ->
                    onExportProgress(p, "Merekam Canvas 3D (MediaRecorder 8 Mbps)…")
                },
                onExportFinished = { file, mime ->
                    onExportRecordedDone(file, mime)
                },
                onExportFailed = { err ->
                    onExportError(err)
                },
                onTimeUpdate = { ms ->
                    if (!isScrubbing) currentTimeMs = ms
                },
            )

            webError?.let { err ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ErrorContainerDark,
                    border = BorderStroke(1.dp, StatusError.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = OnErrorContainerDark,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            // Playback + Timeline Scrubber Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ObsidianBg,
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = formatTimecode(currentTimeMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanAi,
                        )
                        Slider(
                            value = (currentTimeMs.toFloat() / spec.durationMs.coerceAtLeast(1000L)).coerceIn(0f, 1f),
                            onValueChange = { frac ->
                                isScrubbing = true
                                val targetMs = (frac * spec.durationMs).toLong()
                                currentTimeMs = targetMs
                                controller.seekTo(targetMs)
                            },
                            onValueChangeFinished = { isScrubbing = false },
                            enabled = !isExporting,
                            colors = SliderDefaults.colors(
                                thumbColor = CyanAi,
                                activeTrackColor = CyanAi,
                                inactiveTrackColor = ObsidianSurfaceHigh,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("scene3d_timeline_slider"),
                        )
                        Text(
                            text = formatTimecode(spec.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { isPlaying = !isPlaying },
                                enabled = !isExporting,
                                modifier = Modifier.testTag("scene3d_play_pause_button"),
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Jeda animasi 3D" else "Putar animasi 3D",
                                    tint = CyanAi,
                                )
                            }
                            IconButton(
                                onClick = {
                                    currentTimeMs = 0L
                                    controller.restart()
                                    isPlaying = true
                                },
                                enabled = !isExporting,
                                modifier = Modifier.testTag("scene3d_restart_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Replay,
                                    contentDescription = "Ulangi dari awal",
                                    tint = InkSecondary,
                                )
                            }
                        }

                        Text(
                            text = "Geser putar · Cubit zoom",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted,
                        )

                        IconButton(
                            onClick = { isMuted = !isMuted },
                            modifier = Modifier.testTag("scene3d_mute_button"),
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                contentDescription = if (isMuted) "Nyalakan suara narator" else "Bisukan suara",
                                tint = if (isMuted) StatusError else CoralPrimary,
                            )
                        }
                    }
                }
            }

            // Live Camera Remix Chips (Zero API Cost!)
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(Icons.Rounded.Videocam, contentDescription = null, tint = CyanAi, modifier = Modifier.size(15.dp))
                    Text("Ganti Kamera Langsung (Gratis)", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Scene3DCameraMode.entries.forEach { mode ->
                        val selected = activeCamMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = {
                                activeCamMode = mode
                                controller.setCameraMode(mode.id)
                            },
                            enabled = !isExporting,
                            label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanContainer,
                                selectedLabelColor = CyanAi,
                                containerColor = ObsidianBg,
                                labelColor = InkSecondary,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = !isExporting,
                                selected = selected,
                                borderColor = ObsidianBorder,
                                selectedBorderColor = CyanAi,
                            ),
                            modifier = Modifier.testTag("scene3d_cam_${mode.id}"),
                        )
                    }
                }
            }

            // Live Soundtrack Mood Remix Chips (Zero API Cost!)
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = CoralPrimary, modifier = Modifier.size(15.dp))
                    Text("Ganti Musik Synth Langsung (Gratis)", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Scene3DSoundMood.entries.forEach { mood ->
                        val selected = activeMood == mood
                        FilterChip(
                            selected = selected,
                            onClick = {
                                activeMood = mood
                                controller.setSoundMood(mood.id)
                            },
                            enabled = !isExporting,
                            label = { Text(mood.label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CoralPrimary.copy(alpha = 0.2f),
                                selectedLabelColor = CoralPrimary,
                                containerColor = ObsidianBg,
                                labelColor = InkSecondary,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = !isExporting,
                                selected = selected,
                                borderColor = ObsidianBorder,
                                selectedBorderColor = CoralPrimary,
                            ),
                            modifier = Modifier.testTag("scene3d_mood_${mood.id}"),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SceneMetaPill(icon = Icons.Rounded.Layers, label = "${spec.objects.size} Objek 3D", tint = CyanAi)
                SceneMetaPill(icon = Icons.Rounded.AutoAwesome, label = "${spec.particles.size} Efek Partikel", tint = CoralPrimary)
                SceneMetaPill(icon = Icons.Rounded.ViewInAr, label = activeCamMode.label, tint = CaptionViolet)
                SceneMetaPill(icon = Icons.Rounded.GraphicEq, label = activeMood.label, tint = CyanAi)
            }

            if (spec.subtitles.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Narasi & Efek Suara (${spec.subtitles.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = InkPrimary,
                    )
                    spec.subtitles.forEach { cue ->
                        val isActiveCue = currentTimeMs in cue.startMs..cue.endMs
                        Surface(
                            onClick = {
                                if (!isExporting) {
                                    currentTimeMs = cue.startMs
                                    controller.seekTo(cue.startMs)
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isActiveCue) CyanContainer.copy(alpha = 0.45f) else ObsidianBg,
                            border = BorderStroke(1.dp, if (isActiveCue) CyanAi else ObsidianBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                TimecodePill(text = formatTimecode(cue.startMs), accent = CyanAi)
                                Text(
                                    text = cue.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = CoralPrimary.copy(alpha = 0.16f),
                                ) {
                                    Text(
                                        text = cue.sfx.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CoralPrimary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            when (exportState) {
                is Scene3DExportState.Exporting -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CyanContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = exportState.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = InkPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "${(exportState.progress * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = CyanAi,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { exportState.progress.coerceIn(0f, 1f) },
                                color = CyanAi,
                                trackColor = ObsidianBg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                            )
                            TextButton(
                                onClick = {
                                    controller.cancelMediaRecorderExport()
                                    onCancelExport()
                                },
                                modifier = Modifier.align(Alignment.End),
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp), tint = InkSecondary)
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Batalkan", color = InkSecondary)
                            }
                        }
                    }
                }
                is Scene3DExportState.Completed -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CyanContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = CyanAi)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (exportState.savedToGallery) "Tersimpan di Galeri (Movies/FrameCut)" else "Video 3D siap dibagikan",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = InkPrimary,
                                    )
                                    Text(
                                        text = exportState.fileName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InkSecondary,
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        isPlaying = false
                                        previewExportMedia = exportState.shareUri to exportState.mimeType
                                    },
                                    border = BorderStroke(1.dp, StatusSuccess.copy(alpha = 0.7f)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("scene3d_play_export_button"),
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = StatusSuccess, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Putar", color = InkPrimary, fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = {
                                        VideoMediaHelper.shareVideoUri(
                                            context = context,
                                            shareUri = exportState.shareUri,
                                            title = spec.title,
                                            mimeType = exportState.mimeType,
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = CyanAi, contentColor = ObsidianBg),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Bagikan", fontWeight = FontWeight.Bold)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(onClick = onResetExport) {
                                    Text("Export Lagi", color = InkSecondary)
                                }
                            }
                        }
                    }
                }
                is Scene3DExportState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ErrorContainerDark,
                        border = BorderStroke(1.dp, StatusError.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = exportState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = OnErrorContainerDark,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                    Export3DButtons(
                        controller = controller,
                        onExportProgress = onExportProgress,
                        onExportError = onExportError,
                        onExportMp4Universal = { onExportMp4Universal(remixedSpec, controller) },
                    )
                }
                Scene3DExportState.Idle -> {
                    Export3DButtons(
                        controller = controller,
                        onExportProgress = onExportProgress,
                        onExportError = onExportError,
                        onExportMp4Universal = { onExportMp4Universal(remixedSpec, controller) },
                    )
                }
            }
        }
    }

    val mediaToPlay = previewExportMedia
    if (mediaToPlay != null) {
        Mp4PreviewDialog(
            videoUri = mediaToPlay.first,
            title = spec.title,
            mimeType = mediaToPlay.second,
            onDismiss = { previewExportMedia = null },
        )
    }
}

@Composable
private fun Export3DButtons(
    controller: ThreeSceneController,
    onExportProgress: (Float, String) -> Unit,
    onExportError: (String) -> Unit,
    onExportMp4Universal: () -> Unit,
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = {
                val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                val targetFile = File(exportDir, "framecut_3d_${System.currentTimeMillis()}.webm")
                onExportProgress(0.02f, "Memulai MediaRecorder 8 Mbps…")
                controller.startMediaRecorderExport(targetFile, bitrateBps = 8_000_000) { started ->
                    if (!started) {
                        onExportError("MediaRecorder belum siap atau tidak didukung. Gunakan Export MP4 Universal di bawah.")
                    }
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = CoralPrimary, contentColor = ObsidianBg),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("export_3d_mediarecorder_button"),
        ) {
            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.size(8.dp))
            Text(
                text = "Export Video 3D (MediaRecorder 8 Mbps)",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            )
        }
        OutlinedButton(
            onClick = onExportMp4Universal,
            border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.65f)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("export_3d_mp4_button"),
        ) {
            Icon(Icons.Rounded.ViewInAr, contentDescription = null, tint = CyanAi, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.size(8.dp))
            Text(
                text = "Export MP4 Universal (8 Mbps + TTS ID)",
                style = MaterialTheme.typography.labelLarge,
                color = CyanAi,
            )
        }
    }
}

@Composable
private fun SceneMetaPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: androidx.compose.ui.graphics.Color,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = ObsidianSurfaceHigh,
        border = BorderStroke(1.dp, ObsidianBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = InkPrimary)
        }
    }
}
