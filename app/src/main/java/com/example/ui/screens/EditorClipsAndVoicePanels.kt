package com.example.ui.screens

import android.media.MediaPlayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.media.VideoMediaHelper
import com.example.model.AiVoice
import com.example.model.ClipTransition
import com.example.model.VideoProject
import com.example.model.formatDurationShort
import com.example.model.formatTimecode
import com.example.ui.VoiceoverUiState
import com.example.ui.components.TimecodePill
import com.example.ui.theme.CoralContainer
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
import com.example.ui.theme.StatusSuccess

@Composable
fun ClipsToolPanel(
    project: VideoProject,
    selectedClipIndex: Int,
    onAddClips: () -> Unit,
    onSelectClip: (Int) -> Unit,
    onMoveLeft: (Int) -> Unit,
    onMoveRight: (Int) -> Unit,
    onDuplicateClip: (Int) -> Unit,
    onRemoveClip: (Int) -> Unit,
    onTransitionSelect: (ClipTransition) -> Unit,
) {
    val clips = project.effectiveClips
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "Sequence Clips (${clips.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = InkPrimary,
                )
                Text(
                    text = "Total ${formatDurationShort(project.totalSequenceDurationMs)} · Tap to trim each clip",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary,
                )
            }
            Button(
                onClick = onAddClips,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CoralPrimary,
                    contentColor = ObsidianBg,
                ),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("clips_add_button"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Clips", fontWeight = FontWeight.Bold)
            }
        }

        // Clip transition chips for multi-clip sequences
        if (clips.size > 1) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Transisi antar klip", style = MaterialTheme.typography.labelLarge, color = InkSecondary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ClipTransition.entries.forEach { tr ->
                        val selected = project.clipTransition == tr
                        FilterChip(
                            selected = selected,
                            onClick = { onTransitionSelect(tr) },
                            label = { Text(tr.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanContainer,
                                selectedLabelColor = CyanAi,
                                containerColor = ObsidianBg,
                                labelColor = InkSecondary,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = ObsidianBorder,
                                selectedBorderColor = CyanAi,
                            ),
                        )
                    }
                }
            }
        }

        if (clips.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "No video clips yet. Tap Add Clips to pick one or multiple videos for your timeline.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted,
                    modifier = Modifier.padding(14.dp),
                )
            }
        } else {
            clips.forEachIndexed { index, clip ->
                val isSelected = index == selectedClipIndex
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) CoralContainer.copy(alpha = 0.45f) else ObsidianSurface,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) CoralPrimary else ObsidianBorder,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectClip(index) }
                        .testTag("sequence_clip_$index"),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSelected) CoralPrimary else ObsidianSurfaceHigh),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (isSelected) ObsidianBg else InkPrimary,
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Videocam,
                                        contentDescription = null,
                                        tint = if (isSelected) CoralPrimary else InkSecondary,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = clip.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = InkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = "${formatTimecode(clip.trimStartMs)} – ${formatTimecode(clip.trimEndMs)} (${formatDurationShort(clip.trimmedDurationMs)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkSecondary,
                                )
                            }
                            if (isSelected) {
                                TimecodePill(text = "ACTIVE", accent = CoralPrimary)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = { onMoveLeft(index) },
                                enabled = index > 0,
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Move clip earlier",
                                    tint = if (index > 0) InkPrimary else InkMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = { onMoveRight(index) },
                                enabled = index < clips.lastIndex,
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = "Move clip later",
                                    tint = if (index < clips.lastIndex) InkPrimary else InkMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(onClick = { onDuplicateClip(index) }) {
                                Icon(
                                    Icons.Outlined.ContentCopy,
                                    contentDescription = "Duplicate clip",
                                    tint = InkSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = { onRemoveClip(index) },
                                enabled = clips.size > 1,
                            ) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = "Remove clip",
                                    tint = if (clips.size > 1) CoralPrimary else InkMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VoiceoverStudioCard(
    project: VideoProject,
    voiceoverState: VoiceoverUiState,
    onVoiceSelect: (AiVoice) -> Unit,
    onGenerateVoiceover: (script: String, voice: AiVoice) -> Unit,
    onGenerateFreeVoiceover: (script: String, voice: AiVoice) -> Unit = onGenerateVoiceover,
    onSaveVoiceoverDownloads: () -> Unit,
) {
    val context = LocalContext.current
    var scriptDraft by remember(project.id) {
        mutableStateOf(
            project.voiceoverScript.ifBlank {
                project.aiHook.ifBlank {
                    project.captions.joinToString(". ") { it.text }
                }
            }
        )
    }
    var isPlayingWav by remember { mutableStateOf(false) }
    var audioPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var autoFillHint by remember { mutableStateOf<String?>(null) }
    var playbackError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(project.voiceoverScript, project.aiHook, project.captions) {
        if (scriptDraft.isBlank()) {
            val candidate = project.voiceoverScript.ifBlank {
                project.aiHook.ifBlank {
                    project.captions.joinToString(". ") { it.text }
                }
            }
            if (candidate.isNotBlank()) {
                scriptDraft = candidate
                autoFillHint = null
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { audioPlayer?.release() }
            audioPlayer = null
        }
    }

    val wavPath = when (voiceoverState) {
        is VoiceoverUiState.Ready -> voiceoverState.wavPath
        else -> project.voiceoverPath
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = null, tint = CoralPrimary, modifier = Modifier.size(16.dp))
                    Text("AI Voiceover (TTS)", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                }
                Surface(
                    onClick = {
                        val filled = buildString {
                            if (project.storyboardShots.isNotEmpty()) {
                                append(project.storyboardShots.mapNotNull { it.voiceover.takeIf(String::isNotBlank) }.joinToString(" "))
                            } else if (project.captions.isNotEmpty()) {
                                append(project.captions.joinToString(". ") { it.text })
                            } else if (project.aiHook.isNotBlank()) {
                                append(project.aiHook)
                            }
                        }
                        if (filled.isNotBlank()) {
                            scriptDraft = filled
                            autoFillHint = null
                        } else {
                            autoFillHint = "Belum ada caption/storyboard — jalankan Auto-Caption dulu atau ketik manual."
                        }
                    },
                    shape = RoundedCornerShape(8.dp),
                    color = CyanContainer,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text(
                        text = "Auto-fill script",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = CyanAi,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }

            if (autoFillHint != null) {
                Text(
                    text = autoFillHint.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = InkMuted,
                )
            }

            // Voice selector chips
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AiVoice.entries.forEach { voice ->
                    val selected = project.voiceoverVoice == voice
                    FilterChip(
                        selected = selected,
                        onClick = { onVoiceSelect(voice) },
                        label = { Text("${voice.label} · ${voice.mood}") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CoralContainer,
                            selectedLabelColor = CoralPrimary,
                            containerColor = ObsidianBg,
                            labelColor = InkSecondary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = ObsidianBorder,
                            selectedBorderColor = CoralPrimary,
                        ),
                    )
                }
            }

            OutlinedTextField(
                value = scriptDraft,
                onValueChange = { scriptDraft = it },
                placeholder = { Text("Tulis naskah narasi voiceover…", color = InkMuted, style = MaterialTheme.typography.bodySmall) },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CoralPrimary,
                    unfocusedBorderColor = ObsidianBorder,
                    focusedContainerColor = ObsidianBg,
                    unfocusedContainerColor = ObsidianBg,
                    focusedTextColor = InkPrimary,
                    unfocusedTextColor = InkPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("voiceover_script_input"),
            )

            if (voiceoverState is VoiceoverUiState.Error) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ErrorContainerDark,
                ) {
                    Text(
                        text = voiceoverState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = OnErrorContainerDark,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            Button(
                onClick = { onGenerateFreeVoiceover(scriptDraft, project.voiceoverVoice) },
                enabled = voiceoverState !is VoiceoverUiState.Generating && scriptDraft.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = StatusSuccess,
                    contentColor = ObsidianBg,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("generate_free_voiceover_button"),
            ) {
                if (voiceoverState is VoiceoverUiState.Generating) {
                    CircularProgressIndicator(color = ObsidianBg, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Membuat suara…", fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Narator Gratis (TTS HP · 0 Kuota)", fontWeight = FontWeight.Bold)
                }
            }

            OutlinedButton(
                onClick = { onGenerateVoiceover(scriptDraft, project.voiceoverVoice) },
                enabled = voiceoverState !is VoiceoverUiState.Generating && scriptDraft.isNotBlank(),
                border = BorderStroke(1.dp, CoralPrimary.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("generate_voiceover_button"),
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = CoralPrimary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    "Suara AI (${project.aiLanguage.shortLabel} · Kuota Gemini)",
                    color = CoralPrimary,
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            if (!wavPath.isNullOrBlank() && java.io.File(wavPath).exists()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ObsidianSurfaceHigh)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            onClick = {
                                if (isPlayingWav) {
                                    runCatching { audioPlayer?.stop() }
                                    runCatching { audioPlayer?.release() }
                                    audioPlayer = null
                                    isPlayingWav = false
                                } else {
                                    playbackError = null
                                    runCatching {
                                        audioPlayer?.release()
                                        audioPlayer = MediaPlayer().apply {
                                            setDataSource(wavPath)
                                            setOnCompletionListener { mp ->
                                                isPlayingWav = false
                                                runCatching { mp.release() }
                                                if (audioPlayer === mp) audioPlayer = null
                                            }
                                            setOnErrorListener { mp, _, _ ->
                                                isPlayingWav = false
                                                playbackError = "Gagal memutar audio voiceover."
                                                runCatching { mp.release() }
                                                if (audioPlayer === mp) audioPlayer = null
                                                true
                                            }
                                            prepare()
                                            start()
                                        }
                                        isPlayingWav = true
                                    }.onFailure {
                                        isPlayingWav = false
                                        playbackError = "File audio tidak dapat diputar."
                                    }
                                }
                            },
                            shape = CircleShape,
                            color = StatusSuccess,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("voiceover_play_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isPlayingWav) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "Play or pause voiceover",
                                    tint = ObsidianBg,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Voiceover siap",
                                style = MaterialTheme.typography.labelLarge,
                                color = InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = playbackError ?: "Suara ${project.voiceoverVoice.label} · WAV 24kHz",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (playbackError != null) OnErrorContainerDark else InkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onSaveVoiceoverDownloads,
                            border = BorderStroke(1.dp, StatusSuccess.copy(alpha = 0.5f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("voiceover_save_wav_button"),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = "Save WAV", tint = StatusSuccess, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Simpan",
                                color = InkPrimary,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = { VideoMediaHelper.shareVoiceoverWav(context, wavPath, project.title) },
                            border = BorderStroke(1.dp, ObsidianBorder),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("voiceover_share_wav_button"),
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share WAV", tint = CyanAi, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Share",
                                color = InkPrimary,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
