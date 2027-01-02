package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.rounded.LastPage
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.StyleDirectorResult
import com.example.media.ComedySfxSynthesizer
import com.example.media.VideoMediaHelper
import com.example.media.inferShotMotion
import com.example.media.inferShotSfx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.model.AiCutSuggestion
import com.example.model.AiLanguage
import com.example.model.AiVoice
import com.example.model.AspectRatioPreset
import com.example.model.CaptionCue
import com.example.model.CaptionPosition
import com.example.model.CaptionStyle
import com.example.model.DirectorChatMessage
import com.example.model.FilterPreset
import com.example.model.SpeedCurvePreset
import com.example.model.VideoProject
import com.example.model.WatermarkPosition
import com.example.model.formatDurationShort
import com.example.model.formatTimecode
import com.example.ui.AiTaskState
import com.example.ui.ShotImageGenState
import com.example.ui.VoiceoverUiState
import com.example.ui.components.TimecodePill
import com.example.ui.theme.CaptionContainer
import com.example.ui.theme.CaptionViolet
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
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import kotlin.math.roundToInt

@Composable
fun TrimToolPanel(
    project: VideoProject,
    playheadMs: Long,
    onSplitOrMarker: () -> Unit,
    onSetStart: () -> Unit,
    onSetEnd: () -> Unit,
    onResetTrim: () -> Unit,
    onApplyCut: (AiCutSuggestion) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Trim & Cuts", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
            TimecodePill(
                text = "Active ${formatDurationShort(project.trimmedDurationMs)}",
                accent = CoralPrimary,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ToolActionChip(
                icon = Icons.Rounded.FirstPage,
                label = "Set In",
                onClick = onSetStart,
                modifier = Modifier
                    .weight(1f)
                    .testTag("trim_set_start_button"),
            )
            ToolActionChip(
                icon = Icons.Rounded.ContentCut,
                label = "Split/Mark",
                accent = CoralPrimary,
                onClick = onSplitOrMarker,
                modifier = Modifier
                    .weight(1f)
                    .testTag("trim_split_button"),
            )
            ToolActionChip(
                icon = Icons.Rounded.LastPage,
                label = "Set Out",
                onClick = onSetEnd,
                modifier = Modifier
                    .weight(1f)
                    .testTag("trim_set_end_button"),
            )
            ToolActionChip(
                icon = Icons.Rounded.Refresh,
                label = "Reset",
                onClick = onResetTrim,
                modifier = Modifier
                    .weight(0.85f)
                    .testTag("trim_reset_button"),
            )
        }

        Text(
            text = "Playhead ${formatTimecode(playheadMs)} · In ${formatTimecode(project.trimStartMs)} · Out ${formatTimecode(project.trimEndMs)}",
            style = MaterialTheme.typography.labelSmall,
            color = InkSecondary,
        )

        if (project.aiCutSuggestions.isNotEmpty()) {
            Text(
                text = "Suggested Cut Segments",
                style = MaterialTheme.typography.labelLarge,
                color = CyanAi,
            )
            project.aiCutSuggestions.forEach { cut ->
                Surface(
                    onClick = { onApplyCut(cut) },
                    shape = RoundedCornerShape(12.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianBorder),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(cut.label, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Star, contentDescription = null, tint = CoralPrimary, modifier = Modifier.size(12.dp))
                                    Text("${cut.energyScore}", style = MaterialTheme.typography.labelSmall, color = CoralPrimary)
                                }
                            }
                            if (cut.reason.isNotBlank()) {
                                Text(
                                    cut.reason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        TimecodePill(
                            text = "${formatTimecode(cut.startMs)}–${formatTimecode(cut.endMs)}",
                            accent = CyanAi,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AiToolsPanel(
    project: VideoProject,
    aiTaskState: AiTaskState,
    voiceoverState: VoiceoverUiState,
    styleRecommendation: StyleDirectorResult?,
    chatMessages: List<DirectorChatMessage>,
    isChatStreaming: Boolean,
    onLanguageChange: (AiLanguage) -> Unit,
    onVoiceSelect: (AiVoice) -> Unit,
    onGenerateVoiceover: (script: String, voice: AiVoice) -> Unit,
    onGenerateFreeVoiceover: (script: String, voice: AiVoice) -> Unit = onGenerateVoiceover,
    onSaveVoiceoverDownloads: () -> Unit,
    onRunAutoEdit: () -> Unit,
    onRunSmartCuts: () -> Unit,
    onRunAutoCaptions: () -> Unit,
    onRunColorDirector: () -> Unit,
    onApplyStyle: (StyleDirectorResult) -> Unit,
    onApplyCut: (AiCutSuggestion) -> Unit,
    onSendChat: (String) -> Unit,
    onDismissAiBanner: () -> Unit,
    shotImageStates: Map<Int, ShotImageGenState> = emptyMap(),
    onGenerateShotImage: (Int) -> Unit = {},
    onGenerateAllShotImages: () -> Unit = {},
    onAttachShotPhoto: (Int, Uri) -> Unit = { _, _ -> },
) {
    val isBusy = aiTaskState is AiTaskState.Running
    var chatInput by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // AI Language selector row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Bahasa AI", style = MaterialTheme.typography.labelLarge, color = InkSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AiLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = project.aiLanguage == lang,
                        onClick = { onLanguageChange(lang) },
                        label = { Text(lang.shortLabel) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanContainer,
                            selectedLabelColor = CyanAi,
                            containerColor = ObsidianBg,
                            labelColor = InkSecondary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = project.aiLanguage == lang,
                            borderColor = ObsidianBorder,
                            selectedBorderColor = CyanAi,
                        ),
                    )
                }
            }
        }

        // 1-tap full AI Auto-Edit button (Cut + Color/Speed + Captions)
        Button(
            onClick = onRunAutoEdit,
            enabled = !isBusy,
            colors = ButtonDefaults.buttonColors(
                containerColor = CyanAi,
                contentColor = ObsidianBg,
                disabledContainerColor = CyanContainer,
                disabledContentColor = CyanAi,
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("ai_auto_edit_button"),
        ) {
            if (isBusy && aiTaskState is AiTaskState.Running) {
                CircularProgressIndicator(
                    color = CyanAi,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = aiTaskState.label,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Auto-Edit AI (${project.aiLanguage.shortLabel}) · Cut + Color + Subtitle",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // 3 primary AI action buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AiActionButton(
                icon = Icons.Rounded.ContentCut,
                label = "Smart Cuts",
                subtitle = if (project.hasVideo) "Frame vision" else "Clip plan",
                accent = CyanAi,
                enabled = !isBusy,
                onClick = onRunSmartCuts,
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_smart_cuts_button"),
            )
            AiActionButton(
                icon = Icons.Rounded.ClosedCaption,
                label = "Auto-Caption",
                subtitle = "Synced SRT",
                accent = CaptionViolet,
                enabled = !isBusy,
                onClick = onRunAutoCaptions,
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_auto_captions_button"),
            )
            AiActionButton(
                icon = Icons.Rounded.Palette,
                label = "Color AI",
                subtitle = "Grade & pace",
                accent = CoralPrimary,
                enabled = !isBusy,
                onClick = onRunColorDirector,
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_color_director_button"),
            )
        }

        // Inline status/error feedback directly visible where user tapped
        when (aiTaskState) {
            is AiTaskState.Running -> {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CyanContainer,
                    border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.55f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            color = CyanAi,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = aiTaskState.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = InkPrimary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            is AiTaskState.Error -> {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ErrorContainerDark,
                    border = BorderStroke(1.dp, StatusError.copy(alpha = 0.65f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = StatusError,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = aiTaskState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = OnErrorContainerDark,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onDismissAiBanner) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss error",
                                tint = OnErrorContainerDark,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
            is AiTaskState.Success -> {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ObsidianSurfaceHigh,
                    border = BorderStroke(1.dp, StatusSuccess.copy(alpha = 0.6f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = StatusSuccess,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = aiTaskState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = InkPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onDismissAiBanner) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss status",
                                tint = InkSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
            else -> Unit
        }

        // Style recommendation card if ready
        if (styleRecommendation != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CoralContainer.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, CoralPrimary.copy(alpha = 0.55f)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Recommended: ${styleRecommendation.filterPreset.label}",
                                style = MaterialTheme.typography.titleSmall,
                                color = InkPrimary,
                            )
                            Text(
                                "${styleRecommendation.aspectRatio.label} · ${styleRecommendation.playbackSpeed}x · ${styleRecommendation.musicMood}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CoralPrimary,
                            )
                        }
                        Button(
                            onClick = { onApplyStyle(styleRecommendation) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CoralPrimary,
                                contentColor = ObsidianBg,
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("apply_ai_style_button"),
                        ) {
                            Text("Apply", fontWeight = FontWeight.Bold)
                        }
                    }
                    Text(
                        text = styleRecommendation.rationale,
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                    )
                }
            }
        }

        // Quick smart cut preview strip
        if (project.aiCutSuggestions.isNotEmpty()) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                project.aiCutSuggestions.forEach { cut ->
                    Surface(
                        onClick = { onApplyCut(cut) },
                        shape = RoundedCornerShape(10.dp),
                        color = CyanContainer,
                        border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.45f)),
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = CyanAi, modifier = Modifier.size(13.dp))
                            Text(cut.label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = InkPrimary)
                            Text(formatTimecode(cut.startMs), style = MaterialTheme.typography.labelSmall, color = CyanAi)
                        }
                    }
                }
            }
        }

        // Ask Director inline streaming chat
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = ObsidianSurface,
            border = BorderStroke(1.dp, ObsidianBorder),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Ask AI Director", style = MaterialTheme.typography.labelLarge, color = CyanAi)

                chatMessages.takeLast(4).forEach { msg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (msg.isUser) CoralContainer else ObsidianSurfaceHigh,
                            border = BorderStroke(
                                1.dp,
                                if (msg.isUser) CoralPrimary.copy(alpha = 0.4f) else ObsidianBorder,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (msg.isStreaming && msg.text.isEmpty()) {
                                    CircularProgressIndicator(
                                        color = CyanAi,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                                Text(
                                    text = msg.text.ifBlank { "Thinking…" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkPrimary,
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = chatInput,
                        onValueChange = { chatInput = it },
                        placeholder = { Text("e.g. Write a punchier 5s hook…", color = InkMuted, style = MaterialTheme.typography.bodySmall) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyanAi,
                            unfocusedBorderColor = ObsidianBorder,
                            focusedContainerColor = ObsidianBg,
                            unfocusedContainerColor = ObsidianBg,
                            focusedTextColor = InkPrimary,
                            unfocusedTextColor = InkPrimary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_ai_chat_input"),
                    )
                    Surface(
                        onClick = {
                            if (chatInput.isNotBlank() && !isChatStreaming) {
                                val text = chatInput
                                chatInput = ""
                                onSendChat(text)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (chatInput.isNotBlank() && !isChatStreaming) CyanAi else ObsidianSurfaceHigh,
                        modifier = Modifier
                            .size(50.dp)
                            .testTag("editor_ai_chat_send"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isChatStreaming) {
                                CircularProgressIndicator(
                                    color = CyanAi,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Send prompt to AI Director",
                                    tint = if (chatInput.isNotBlank()) ObsidianBg else InkMuted,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // AI Voiceover (TTS) Studio Card
        VoiceoverStudioCard(
            project = project,
            voiceoverState = voiceoverState,
            onVoiceSelect = onVoiceSelect,
            onGenerateVoiceover = onGenerateVoiceover,
            onGenerateFreeVoiceover = onGenerateFreeVoiceover,
            onSaveVoiceoverDownloads = onSaveVoiceoverDownloads,
        )

        // Animated Storyboard Shot Studio (100% Free Motion + Comedy SFX + Procedural Cartoons + Photo Picker)
        if (project.storyboardShots.isNotEmpty()) {
            CartoonShotStudioCard(
                project = project,
                shotImageStates = shotImageStates,
                onGenerateShotImage = onGenerateShotImage,
                onGenerateAllShotImages = onGenerateAllShotImages,
                onAttachShotPhoto = onAttachShotPhoto,
            )
        }
    }
}

@Composable
private fun CartoonShotStudioCard(
    project: VideoProject,
    shotImageStates: Map<Int, ShotImageGenState>,
    onGenerateShotImage: (Int) -> Unit,
    onGenerateAllShotImages: () -> Unit,
    onAttachShotPhoto: (Int, Uri) -> Unit,
) {
    var pendingPhotoShotIndex by remember { mutableStateOf<Int?>(null) }
    val shotPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            val idx = pendingPhotoShotIndex
            pendingPhotoShotIndex = null
            if (uri != null && idx != null) {
                onAttachShotPhoto(idx, uri)
            }
        },
    )
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.4f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Animasi Shot & Kartun Gratis (0 Biaya)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = StatusSuccess,
                )
                Text(
                    text = "Ilustrasi komik prosedural, gerakan kamera, narator TTS Indonesia & SFX komedi 100% gratis dan bekerja offline di Preview maupun Export MP4.",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary,
                )
                val isAnyBatchLoading = shotImageStates.values.any { it is ShotImageGenState.Loading }
                Button(
                    onClick = onGenerateAllShotImages,
                    enabled = !isAnyBatchLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StatusSuccess,
                        contentColor = ObsidianBg,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("generate_all_cartoons_button"),
                ) {
                    if (isAnyBatchLoading) {
                        CircularProgressIndicator(
                            color = ObsidianBg,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Membuat Kartun…", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Buat Kartun Semua Shot (Gratis)", fontWeight = FontWeight.Bold)
                    }
                }
            }

            project.storyboardShots.sortedBy { it.startMs }.forEach { shot ->
                val motion = remember(shot) { inferShotMotion(shot) }
                val sfx = remember(shot) { inferShotSfx(shot) }
                val genState = shotImageStates[shot.index] ?: ShotImageGenState.Idle
                val shotBitmap by produceState<Bitmap?>(initialValue = null, key1 = shot.imagePath) {
                    val path = shot.imagePath
                    value = if (!path.isNullOrBlank()) {
                        withContext(Dispatchers.IO) {
                            VideoMediaHelper.decodeSampledBitmapFromFile(path, maxDimension = 180)
                        }
                    } else {
                        null
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ObsidianBg,
                    border = BorderStroke(1.dp, ObsidianBorder),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val currentShotBitmap = shotBitmap
                            if (currentShotBitmap != null) {
                                Image(
                                    bitmap = currentShotBitmap.asImageBitmap(),
                                    contentDescription = shot.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    text = "Shot ${shot.index}: ${shot.title}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${motion.label} · SFX: ${sfx.label} · ${formatTimecode(shot.startMs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanAi,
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
                                onClick = { ComedySfxSynthesizer.playSfxAsync(sfx) },
                                border = BorderStroke(1.dp, ObsidianBorder),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("test_sfx_shot_${shot.index}"),
                            ) {
                                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = CoralPrimary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Tes ${sfx.label}", style = MaterialTheme.typography.labelSmall, color = InkPrimary)
                            }
                            Button(
                                onClick = { onGenerateShotImage(shot.index) },
                                enabled = genState !is ShotImageGenState.Loading,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyanContainer,
                                    contentColor = CyanAi,
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("generate_shot_image_${shot.index}"),
                            ) {
                                if (genState is ShotImageGenState.Loading) {
                                    CircularProgressIndicator(
                                        color = CyanAi,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Membuat…", style = MaterialTheme.typography.labelSmall)
                                } else {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (shotBitmap != null) "Ulang Kartun" else "Kartun Gratis",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    pendingPhotoShotIndex = shot.index
                                    shotPhotoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                border = BorderStroke(1.dp, ObsidianBorder),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("pick_photo_shot_${shot.index}"),
                            ) {
                                Text("Galeri", style = MaterialTheme.typography.labelSmall, color = InkPrimary)
                            }
                        }

                        if (genState is ShotImageGenState.Error) {
                            Text(
                                text = genState.message,
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusError,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CaptionsToolPanel(
    project: VideoProject,
    onAddCaption: (String) -> Unit,
    onUpdateCaption: (CaptionCue) -> Unit,
    onDeleteCaption: (String) -> Unit,
    onSeekCaption: (Long) -> Unit,
    onStyleChange: (CaptionStyle) -> Unit,
    onPositionChange: (CaptionPosition) -> Unit,
    onRunAutoCaptions: () -> Unit,
) {
    var draftText by remember { mutableStateOf("") }
    var editingCue by remember { mutableStateOf<CaptionCue?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Captions (${project.captions.size})", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
            Surface(
                onClick = onRunAutoCaptions,
                shape = RoundedCornerShape(8.dp),
                color = CyanContainer,
                border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.5f)),
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = CyanAi, modifier = Modifier.size(13.dp))
                    Text("AI Generate", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = CyanAi)
                }
            }
        }

        // Caption style chips
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CaptionStyle.entries.forEach { style ->
                FilterChip(
                    selected = project.captionStyle == style,
                    onClick = { onStyleChange(style) },
                    label = { Text(style.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CaptionContainer,
                        selectedLabelColor = CaptionViolet,
                        containerColor = ObsidianBg,
                        labelColor = InkSecondary,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = project.captionStyle == style,
                        borderColor = ObsidianBorder,
                        selectedBorderColor = CaptionViolet,
                    ),
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            CaptionPosition.entries.forEach { pos ->
                FilterChip(
                    selected = project.captionPosition == pos,
                    onClick = { onPositionChange(pos) },
                    label = { Text(pos.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CoralContainer,
                        selectedLabelColor = CoralPrimary,
                        containerColor = ObsidianBg,
                        labelColor = InkSecondary,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = project.captionPosition == pos,
                        borderColor = ObsidianBorder,
                        selectedBorderColor = CoralPrimary,
                    ),
                )
            }
        }

        // Add caption input
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = draftText,
                onValueChange = { draftText = it },
                placeholder = { Text("Add caption at playhead…", color = InkMuted, style = MaterialTheme.typography.bodySmall) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CaptionViolet,
                    unfocusedBorderColor = ObsidianBorder,
                    focusedContainerColor = ObsidianBg,
                    unfocusedContainerColor = ObsidianBg,
                    focusedTextColor = InkPrimary,
                    unfocusedTextColor = InkPrimary,
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("add_caption_input"),
            )
            Surface(
                onClick = {
                    if (draftText.isNotBlank()) {
                        onAddCaption(draftText)
                        draftText = ""
                    }
                },
                shape = RoundedCornerShape(12.dp),
                color = CaptionViolet,
                modifier = Modifier
                    .size(50.dp)
                    .testTag("add_caption_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add caption", tint = InkPrimary)
                }
            }
        }

        // List of caption cues
        if (project.captions.isEmpty()) {
            Text(
                text = "No captions yet. Tap AI Generate or type one above.",
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted,
            )
        } else {
            project.captions.forEach { cue ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(
                        1.dp,
                        if (cue.highlight) CaptionViolet.copy(alpha = 0.65f) else ObsidianBorder,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSeekCaption(cue.startMs) },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${formatTimecode(cue.startMs)} → ${formatTimecode(cue.endMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (cue.highlight) CaptionViolet else InkMuted,
                            )
                            Text(
                                text = cue.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkPrimary,
                            )
                        }
                        IconButton(onClick = { editingCue = cue }) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Edit caption",
                                tint = CyanAi,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(onClick = { onDeleteCaption(cue.id) }) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Delete caption",
                                tint = InkMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    val activeCueToEdit = editingCue
    if (activeCueToEdit != null) {
        EditCaptionDialog(
            cue = activeCueToEdit,
            maxDurationMs = project.durationMs.coerceAtLeast(1_000L),
            onDismiss = { editingCue = null },
            onSave = { updated ->
                onUpdateCaption(updated)
                editingCue = null
            },
        )
    }
}

@Composable
private fun EditCaptionDialog(
    cue: CaptionCue,
    maxDurationMs: Long,
    onDismiss: () -> Unit,
    onSave: (CaptionCue) -> Unit,
) {
    var text by remember(cue.id) { mutableStateOf(cue.text) }
    var startMs by remember(cue.id) { mutableFloatStateOf(cue.startMs.toFloat()) }
    var endMs by remember(cue.id) { mutableFloatStateOf(cue.endMs.toFloat()) }
    var highlight by remember(cue.id) { mutableStateOf(cue.highlight) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurfaceHigh,
        title = { Text("Edit Caption", color = InkPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Subtitle text") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Start", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                        Text(formatTimecode(startMs.toLong()), style = MaterialTheme.typography.labelSmall, color = CoralPrimary)
                    }
                    Slider(
                        value = startMs,
                        onValueChange = { v ->
                            startMs = v.coerceAtMost((endMs - 500f).coerceAtLeast(0f))
                        },
                        valueRange = 0f..maxDurationMs.toFloat(),
                        colors = SliderDefaults.colors(thumbColor = CoralPrimary, activeTrackColor = CoralPrimary),
                    )
                }
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("End", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                        Text(formatTimecode(endMs.toLong()), style = MaterialTheme.typography.labelSmall, color = CyanAi)
                    }
                    Slider(
                        value = endMs,
                        onValueChange = { v ->
                            endMs = v.coerceAtLeast((startMs + 500f).coerceAtMost(maxDurationMs.toFloat()))
                        },
                        valueRange = 0f..maxDurationMs.toFloat(),
                        colors = SliderDefaults.colors(thumbColor = CyanAi, activeTrackColor = CyanAi),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Highlight (Hook Pop)", style = MaterialTheme.typography.bodySmall, color = InkPrimary)
                    Switch(
                        checked = highlight,
                        onCheckedChange = { highlight = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ObsidianBg,
                            checkedTrackColor = CoralPrimary,
                        ),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (text.isNotBlank()) {
                        onSave(
                            cue.copy(
                                text = text.trim(),
                                startMs = startMs.toLong(),
                                endMs = endMs.toLong(),
                                highlight = highlight,
                            )
                        )
                    }
                }
            ) {
                Text("Save", color = CoralPrimary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = InkSecondary)
            }
        },
    )
}

@Composable
fun ColorToolPanel(
    project: VideoProject,
    onSelectPreset: (FilterPreset) -> Unit,
    onAdjust: (brightness: Float, contrast: Float, saturation: Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Color Grading", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
            OutlinedButton(
                onClick = { onSelectPreset(FilterPreset.ORIGINAL) },
                border = BorderStroke(1.dp, ObsidianBorder),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                shape = RoundedCornerShape(8.dp),
            ) {
                Text("Reset", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
            }
        }

        // Preset strip
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterPreset.entries.forEach { preset ->
                val selected = project.filterPreset == preset
                Surface(
                    onClick = { onSelectPreset(preset) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) ObsidianSurfaceHigh else ObsidianSurface,
                    border = BorderStroke(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) CoralPrimary else ObsidianBorder,
                    ),
                    modifier = Modifier.testTag("filter_preset_${preset.id}"),
                ) {
                    Column(
                        modifier = Modifier
                            .width(86.dp)
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(preset.badgeColor),
                        )
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) InkPrimary else InkSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Sliders
        LabeledSlider(
            label = "Brightness",
            valueText = "${(project.brightness * 100).roundToInt()}%",
            value = project.brightness,
            range = -0.25f..0.25f,
            onValueChange = { onAdjust(it, project.contrast, project.saturation) },
        )
        LabeledSlider(
            label = "Contrast",
            valueText = "${(project.contrast * 100).roundToInt()}%",
            value = project.contrast,
            range = 0.7f..1.5f,
            onValueChange = { onAdjust(project.brightness, it, project.saturation) },
        )
        LabeledSlider(
            label = "Saturation",
            valueText = "${(project.saturation * 100).roundToInt()}%",
            value = project.saturation,
            range = 0f..1.7f,
            onValueChange = { onAdjust(project.brightness, project.contrast, it) },
        )
    }
}

@Composable
fun SpeedAudioToolPanel(
    project: VideoProject,
    onSpeedChange: (Float) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onToggleFadeIn: () -> Unit,
    onToggleFadeOut: () -> Unit,
    onPickBgm: () -> Unit,
    onClearBgm: () -> Unit,
    onBgmVolumeChange: (Float) -> Unit,
    onVoiceoverVolumeChange: (Float) -> Unit,
    onToggleAutoDuck: () -> Unit,
) {
    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Playback Speed", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            speeds.forEach { spd ->
                val selected = kotlin.math.abs(project.playbackSpeed - spd) < 0.05f
                FilterChip(
                    selected = selected,
                    onClick = { onSpeedChange(spd) },
                    label = { Text("${spd}x") },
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

        Text(
            text = "Preset Kurva Kecepatan (Velocity)",
            style = MaterialTheme.typography.labelLarge,
            color = InkSecondary,
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SpeedCurvePreset.entries.forEach { preset ->
                val selected = kotlin.math.abs(project.playbackSpeed - preset.baseSpeed) < 0.05f
                Surface(
                    onClick = { onSpeedChange(preset.baseSpeed) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) CyanContainer else ObsidianBg,
                    border = BorderStroke(1.dp, if (selected) CyanAi else ObsidianBorder),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("speed_curve_${preset.id.lowercase()}"),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) CyanAi else InkPrimary,
                        )
                        Text(
                            text = preset.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary,
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(onClick = onToggleMute) {
                    Icon(
                        imageVector = if (project.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = "Toggle audio mute",
                        tint = if (project.isMuted) CoralPrimary else CyanAi,
                    )
                }
                Text(
                    text = if (project.isMuted) "Audio Klip Muted" else "Audio Klip ${(project.volume * 100).roundToInt()}%",
                    style = MaterialTheme.typography.titleSmall,
                    color = InkPrimary,
                )
            }
        }
        Slider(
            value = if (project.isMuted) 0f else project.volume,
            onValueChange = onVolumeChange,
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = CyanAi,
                activeTrackColor = CyanAi,
                inactiveTrackColor = ObsidianSurfaceHigh,
            ),
        )

        // Background Music (BGM) & Multi-Track Audio Mix
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = ObsidianSurface,
            border = BorderStroke(1.dp, ObsidianBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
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
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = CyanAi, modifier = Modifier.size(16.dp))
                        Column {
                            Text("Musik Latar (BGM)", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                            Text(
                                text = project.bgmTitle.ifBlank { "Belum dipilih · otomatis loop saat export" },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (project.bgmUri != null) CyanAi else InkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (project.bgmUri != null) {
                            IconButton(onClick = onClearBgm) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Remove BGM", tint = CoralPrimary, modifier = Modifier.size(18.dp))
                            }
                        }
                        OutlinedButton(
                            onClick = onPickBgm,
                            border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("pick_bgm_button"),
                        ) {
                            Text(if (project.bgmUri != null) "Ganti" else "Pilih Audio", color = CyanAi, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                if (project.bgmUri != null) {
                    LabeledSlider(
                        label = "Volume BGM",
                        valueText = "${(project.bgmVolume * 100).roundToInt()}%",
                        value = project.bgmVolume,
                        range = 0f..1f,
                        onValueChange = onBgmVolumeChange,
                    )
                }

                if (!project.voiceoverPath.isNullOrBlank()) {
                    LabeledSlider(
                        label = "Volume AI Voiceover",
                        valueText = "${(project.voiceoverVolume * 100).roundToInt()}%",
                        value = project.voiceoverVolume,
                        range = 0f..1.5f,
                        onValueChange = onVoiceoverVolumeChange,
                    )
                }

                if (project.bgmUri != null && !project.voiceoverPath.isNullOrBlank()) {
                    ToggleOptionRow(
                        label = "Auto-Duck BGM saat voiceover",
                        checked = project.autoDuckBgm,
                        onToggle = onToggleAutoDuck,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ToggleOptionRow(
                label = "Fade In",
                checked = project.fadeIn,
                onToggle = onToggleFadeIn,
                modifier = Modifier.weight(1f),
            )
            ToggleOptionRow(
                label = "Fade Out",
                checked = project.fadeOut,
                onToggle = onToggleFadeOut,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
fun CanvasToolPanel(
    project: VideoProject,
    onAspectSelect: (AspectRatioPreset) -> Unit,
    onToggleFill: () -> Unit,
    onUpdateWatermark: (text: String, position: WatermarkPosition, opacity: Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Frame & Aspect Ratio", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AspectRatioPreset.entries.forEach { preset ->
                val selected = project.aspectRatio == preset
                Surface(
                    onClick = { onAspectSelect(preset) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) CoralContainer else ObsidianSurface,
                    border = BorderStroke(
                        if (selected) 2.dp else 1.dp,
                        if (selected) CoralPrimary else ObsidianBorder,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("canvas_ratio_${preset.id}"),
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (selected) CoralPrimary else InkPrimary,
                        )
                        Text(
                            text = preset.subtitle.substringBefore(" "),
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary,
                        )
                    }
                }
            }
        }
        ToggleOptionRow(
            label = if (project.fillFrame) "Fill Canvas (Crop)" else "Fit Canvas (Letterbox)",
            checked = project.fillFrame,
            onToggle = onToggleFill,
            modifier = Modifier.fillMaxWidth(),
        )

        // Watermark / Title Overlay Card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = ObsidianSurface,
            border = BorderStroke(1.dp, ObsidianBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Watermark / Judul Overlay", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                OutlinedTextField(
                    value = project.watermarkText,
                    onValueChange = { onUpdateWatermark(it, project.watermarkPosition, project.watermarkOpacity) },
                    placeholder = { Text("Contoh: @akunmu atau Judul", color = InkMuted, style = MaterialTheme.typography.bodySmall) },
                    singleLine = true,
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
                        .testTag("watermark_text_input"),
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WatermarkPosition.entries.forEach { pos ->
                        val selected = project.watermarkPosition == pos
                        FilterChip(
                            selected = selected,
                            onClick = { onUpdateWatermark(project.watermarkText, pos, project.watermarkOpacity) },
                            label = { Text(pos.label) },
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
                if (project.watermarkText.isNotBlank()) {
                    LabeledSlider(
                        label = "Opasitas Watermark",
                        valueText = "${(project.watermarkOpacity * 100).roundToInt()}%",
                        value = project.watermarkOpacity,
                        range = 0.2f..1f,
                        onValueChange = { onUpdateWatermark(project.watermarkText, project.watermarkPosition, it) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AiActionButton(
    icon: ImageVector,
    label: String,
    subtitle: String,
    accent: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = if (enabled) 0.14f else 0.06f),
        border = BorderStroke(1.dp, accent.copy(alpha = if (enabled) 0.5f else 0.2f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) accent else InkMuted,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (enabled) InkPrimary else InkMuted,
                maxLines = 1,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (enabled) InkSecondary else InkMuted,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ToolActionChip(
    icon: ImageVector,
    label: String,
    accent: Color = InkPrimary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = InkPrimary, maxLines = 1)
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
            Text(valueText, style = MaterialTheme.typography.labelSmall, color = CoralPrimary)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = CoralPrimary,
                activeTrackColor = CoralPrimary,
                inactiveTrackColor = ObsidianSurfaceHigh,
            ),
        )
    }
}

@Composable
private fun ToggleOptionRow(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onToggle,
        shape = RoundedCornerShape(12.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = InkPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
            )
            Switch(
                checked = checked,
                onCheckedChange = { onToggle() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ObsidianBg,
                    checkedTrackColor = CoralPrimary,
                    uncheckedTrackColor = ObsidianSurfaceHigh,
                ),
            )
        }
    }
}
