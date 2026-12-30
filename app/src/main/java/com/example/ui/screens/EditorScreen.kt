package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.util.Log
import android.view.Surface as AndroidSurface
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.ai.StyleDirectorResult
import com.example.media.VideoMediaHelper
import com.example.model.AiCutSuggestion
import com.example.model.AiLanguage
import com.example.model.AiVoice
import com.example.model.AspectRatioPreset
import com.example.model.CaptionCue
import com.example.model.CaptionPosition
import com.example.model.CaptionStyle
import com.example.model.ClipTransition
import com.example.model.DirectorChatMessage
import com.example.model.EditorTool
import com.example.model.ExportQuality
import com.example.model.FilterPreset
import com.example.model.VideoProject
import com.example.model.WatermarkPosition
import com.example.model.formatTimecode
import com.example.ui.AiTaskState
import com.example.ui.ExportUiState
import com.example.ui.VoiceoverUiState
import com.example.ui.components.InteractiveTimeline
import com.example.ui.components.StudioDrawableImage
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
import com.example.ui.theme.ScrimDark
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.TimecodeTextStyle
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    project: VideoProject,
    selectedClipIndex: Int,
    activeTool: EditorTool,
    playheadMs: Long,
    isPlaying: Boolean,
    filmstripFrames: List<Bitmap>,
    canUndo: Boolean,
    canRedo: Boolean,
    aiTaskState: AiTaskState,
    voiceoverState: VoiceoverUiState,
    styleRecommendation: StyleDirectorResult?,
    chatMessages: List<DirectorChatMessage>,
    isChatStreaming: Boolean,
    exportState: ExportUiState,
    onBack: () -> Unit,
    onRename: (String) -> Unit,
    onAttachVideo: () -> Unit,
    onAddClips: () -> Unit,
    onSelectClip: (Int) -> Unit,
    onMoveClipLeft: (Int) -> Unit,
    onMoveClipRight: (Int) -> Unit,
    onDuplicateClip: (Int) -> Unit,
    onRemoveClip: (Int) -> Unit,
    onAdvanceClip: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSelectTool: (EditorTool) -> Unit,
    onTogglePlay: () -> Unit,
    onSetPlaying: (Boolean) -> Unit,
    onSeek: (Long) -> Unit,
    onJumpStart: () -> Unit,
    onJumpEnd: () -> Unit,
    onTrimChange: (Long, Long) -> Unit,
    onSetTrimStartToPlayhead: () -> Unit,
    onSetTrimEndToPlayhead: () -> Unit,
    onResetTrim: () -> Unit,
    onSplitOrMarker: () -> Unit,
    onApplyCut: (AiCutSuggestion) -> Unit,
    onLanguageChange: (AiLanguage) -> Unit,
    onVoiceSelect: (AiVoice) -> Unit,
    onGenerateVoiceover: (script: String, voice: AiVoice) -> Unit,
    onRunSmartCuts: () -> Unit,
    onRunAutoCaptions: () -> Unit,
    onRunColorDirector: () -> Unit,
    onApplyStyle: (StyleDirectorResult) -> Unit,
    onSendChat: (String) -> Unit,
    onDismissAiBanner: () -> Unit,
    onAddCaption: (String) -> Unit,
    onUpdateCaption: (CaptionCue) -> Unit,
    onDeleteCaption: (String) -> Unit,
    onCaptionStyleChange: (CaptionStyle) -> Unit,
    onCaptionPositionChange: (CaptionPosition) -> Unit,
    onSelectFilter: (FilterPreset) -> Unit,
    onAdjustColor: (Float, Float, Float) -> Unit,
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
    onTransitionSelect: (ClipTransition) -> Unit,
    onAspectSelect: (AspectRatioPreset) -> Unit,
    onToggleFill: () -> Unit,
    onUpdateWatermark: (text: String, position: WatermarkPosition, opacity: Float) -> Unit,
    onExportQualityChange: (ExportQuality) -> Unit,
    onExportBurnIn: () -> Unit,
    onExportLossless: () -> Unit,
    onCancelExport: () -> Unit,
    onSaveSrtDownloads: () -> Unit,
    onSaveVoiceoverDownloads: () -> Unit,
    onResetExport: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var showRenameDialog by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }

    // Playback simulation ticker when no video file is attached (for storyboard preview)
    LaunchedEffect(isPlaying, project.hasVideo, project.playbackSpeed, project.trimStartMs, project.trimEndMs) {
        if (isPlaying && !project.hasVideo) {
            var current = playheadMs
            val stepMs = 40L
            while (isPlaying) {
                delay(stepMs)
                current += (stepMs * project.playbackSpeed).toLong()
                if (current >= project.trimEndMs) {
                    current = project.trimStartMs
                }
                onSeek(current)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // 1. Top Studio Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("editor_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back), tint = InkPrimary)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { showRenameDialog = true }
                    .padding(vertical = 4.dp),
            ) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val clipBadge = if (project.effectiveClips.size > 1) {
                    " · Clip ${selectedClipIndex + 1}/${project.effectiveClips.size}"
                } else ""
                Text(
                    text = "${project.aspectRatio.label} · ${project.filterPreset.label} · ${project.aiLanguage.shortLabel}$clipBadge",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onUndo,
                enabled = canUndo,
                modifier = Modifier.testTag("editor_undo_button"),
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = stringResource(R.string.cd_undo),
                    tint = if (canUndo) InkPrimary else InkMuted,
                )
            }
            IconButton(
                onClick = onRedo,
                enabled = canRedo,
                modifier = Modifier.testTag("editor_redo_button"),
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Redo,
                    contentDescription = stringResource(R.string.cd_redo),
                    tint = if (canRedo) InkPrimary else InkMuted,
                )
            }
            Button(
                onClick = { showExportSheet = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CoralPrimary,
                    contentColor = ObsidianBg,
                ),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier
                    .height(48.dp)
                    .padding(end = 6.dp)
                    .testTag("editor_export_button"),
            ) {
                Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.action_export),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
        }

        // 2. Scrollable Editor Workspace Body (Monitor + Transport + Timeline + Tool Panel)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Monitor Preview Stage
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF07080B))
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                val activeCaption = project.captions.firstOrNull { playheadMs in it.startMs..it.endMs }
                val activeShot = project.storyboardShots.firstOrNull { playheadMs in it.startMs..it.endMs }
                val previewAlpha = remember(playheadMs, project.trimStartMs, project.trimEndMs, project.fadeIn, project.fadeOut) {
                    var a = 1f
                    if (project.fadeIn && playheadMs - project.trimStartMs < 700L) {
                        a = ((playheadMs - project.trimStartMs).toFloat() / 700f).coerceIn(0.15f, 1f)
                    }
                    if (project.fadeOut && project.trimEndMs - playheadMs < 700L) {
                        a = minOf(a, ((project.trimEndMs - playheadMs).toFloat() / 700f).coerceIn(0.15f, 1f))
                    }
                    a
                }

                Box(
                    modifier = Modifier
                        .fillMaxHeight(0.94f)
                        .aspectRatio(project.aspectRatio.ratio.coerceIn(0.56f, 1.85f))
                        .clip(RoundedCornerShape(10.dp))
                        .background(ObsidianSurface)
                        .alpha(previewAlpha),
                ) {
                    if (project.hasVideo) {
                        val activeClipUri = project.effectiveClips.getOrNull(selectedClipIndex)?.uri ?: project.videoUri.orEmpty()
                        val hasMultipleClips = project.effectiveClips.size > 1
                        VideoPreviewPlayer(
                            videoUri = activeClipUri,
                            isPlaying = isPlaying,
                            playheadMs = playheadMs,
                            trimStartMs = project.trimStartMs,
                            trimEndMs = project.trimEndMs,
                            playbackSpeed = project.playbackSpeed,
                            volume = if (project.isMuted) 0f else project.volume,
                            brightness = project.brightness,
                            contrast = project.contrast,
                            saturation = project.saturation,
                            filterPreset = project.filterPreset,
                            autoAdvanceOnEnd = hasMultipleClips,
                            onProgressUpdate = { posMs ->
                                if (isPlaying) onSeek(posMs)
                            },
                            onPlaybackEnded = {
                                if (hasMultipleClips) {
                                    onAdvanceClip()
                                } else {
                                    onSeek(project.trimStartMs)
                                    onSetPlaying(false)
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        val backdropRes = when (project.templateBackdropResName) {
                            "nature" -> R.drawable.img_sample_reel_nature_1798596578480
                            else -> R.drawable.img_sample_reel_city_1798596579459
                        }
                        val colorFilter = remember(project.brightness, project.contrast, project.saturation) {
                            buildColorMatrixFilter(
                                brightness = project.brightness,
                                contrast = project.contrast,
                                saturation = project.saturation,
                            )
                        }
                        StudioDrawableImage(
                            resId = backdropRes,
                            contentDescription = project.title,
                            contentScale = if (project.fillFrame) ContentScale.Crop else ContentScale.Fit,
                            colorFilter = colorFilter,
                            modifier = Modifier.fillMaxSize(),
                        )
                        // Subtle color tint overlay matching preset
                        if (project.filterPreset.tintAlpha > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(project.filterPreset.tintColor.copy(alpha = project.filterPreset.tintAlpha)),
                            )
                        }
                    }

                    // Fallback tint/brightness overlay for real video on API < 31 (API 31+ uses GPU RenderEffect ColorMatrix)
                    if (project.hasVideo && Build.VERSION.SDK_INT < Build.VERSION_CODES.S &&
                        (project.filterPreset != FilterPreset.ORIGINAL || project.brightness != 0f)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    if (project.saturation < 0.1f) {
                                        Color(0xFF0C0E13).copy(alpha = 0.36f)
                                    } else {
                                        project.filterPreset.tintColor.copy(alpha = project.filterPreset.tintAlpha)
                                    }
                                ),
                        )
                        if (project.brightness != 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        if (project.brightness > 0f) {
                                            Color.White.copy(alpha = (project.brightness * 0.5f).coerceIn(0f, 0.2f))
                                        } else {
                                            Color.Black.copy(alpha = (-project.brightness * 0.8f).coerceIn(0f, 0.35f))
                                        }
                                    ),
                            )
                        }
                    }

                    // Active storyboard shot cue pill
                    if (!project.hasVideo && activeShot != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ScrimDark,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp),
                        ) {
                            Text(
                                text = "SHOT ${activeShot.index}: ${activeShot.title}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = CyanAi,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }

                    // Time-synced Caption Overlay
                    if (activeCaption != null) {
                        val captionAlign = when (project.captionPosition) {
                            CaptionPosition.TOP -> Alignment.TopCenter
                            CaptionPosition.CENTER -> Alignment.Center
                            CaptionPosition.BOTTOM -> Alignment.BottomCenter
                        }
                        Box(
                            modifier = Modifier
                                .align(captionAlign)
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                        ) {
                            LiveCaptionOverlay(
                                text = activeCaption.text,
                                style = project.captionStyle,
                                highlight = activeCaption.highlight,
                            )
                        }
                    }

                    // Live Watermark Overlay preview
                    if (project.watermarkText.isNotBlank()) {
                        val wmAlign = when (project.watermarkPosition) {
                            WatermarkPosition.TOP_LEFT -> Alignment.TopStart
                            WatermarkPosition.TOP_RIGHT -> Alignment.TopEnd
                            WatermarkPosition.BOTTOM_LEFT -> Alignment.BottomStart
                            WatermarkPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFF0A0C12).copy(alpha = 0.45f * project.watermarkOpacity),
                            modifier = Modifier
                                .align(wmAlign)
                                .padding(8.dp),
                        ) {
                            Text(
                                text = project.watermarkText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = InkPrimary.copy(alpha = project.watermarkOpacity.coerceIn(0.2f, 1f)),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }
                }

                // Attach Video CTA when editing a storyboard without attached video
                if (!project.hasVideo) {
                    Surface(
                        onClick = onAttachVideo,
                        shape = RoundedCornerShape(10.dp),
                        color = ScrimDark,
                        border = BorderStroke(1.dp, CoralPrimary.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .testTag("editor_attach_video_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = CoralPrimary, modifier = Modifier.size(14.dp))
                            Text(
                                text = "Attach Video",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = InkPrimary,
                            )
                        }
                    }
                }
            }

            // Transport Controls Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ObsidianSurface)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "${formatTimecode(playheadMs)} / ${formatTimecode(project.durationMs)}",
                    style = TimecodeTextStyle,
                    color = InkPrimary,
                    modifier = Modifier.padding(start = 6.dp),
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onJumpStart) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = stringResource(R.string.cd_skip_start), tint = InkSecondary)
                    }
                    Surface(
                        onClick = onTogglePlay,
                        shape = CircleShape,
                        color = CoralPrimary,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("editor_play_pause_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.cd_play_pause),
                                tint = ObsidianBg,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                    IconButton(onClick = onJumpEnd) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = stringResource(R.string.cd_skip_end), tint = InkSecondary)
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onToggleMute) {
                        Icon(
                            imageVector = if (project.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = stringResource(R.string.cd_mute_toggle),
                            tint = if (project.isMuted) CoralPrimary else InkSecondary,
                        )
                    }
                }
            }

            // AI Task Status Banner
            AnimatedVisibility(visible = aiTaskState !is AiTaskState.Idle) {
                when (aiTaskState) {
                    is AiTaskState.Running -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = CyanContainer,
                            border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.5f)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(color = CyanAi, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                Text(aiTaskState.label, style = MaterialTheme.typography.bodySmall, color = InkPrimary)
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
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = StatusSuccess, modifier = Modifier.size(16.dp))
                                    Text(aiTaskState.message, style = MaterialTheme.typography.bodySmall, color = InkPrimary)
                                }
                                IconButton(onClick = onDismissAiBanner) {
                                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close), tint = InkSecondary, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                    is AiTaskState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ErrorContainerDark,
                            border = BorderStroke(1.dp, StatusError.copy(alpha = 0.6f)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    aiTaskState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OnErrorContainerDark,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = onDismissAiBanner) {
                                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close), tint = OnErrorContainerDark, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                    AiTaskState.Idle -> Unit
                }
            }

            // Interactive Multi-Track Timeline
            InteractiveTimeline(
                durationMs = project.durationMs,
                trimStartMs = project.trimStartMs,
                trimEndMs = project.trimEndMs,
                playheadMs = playheadMs,
                isMuted = project.isMuted,
                filmstripFrames = filmstripFrames,
                captions = project.captions,
                aiCuts = project.aiCutSuggestions,
                onSeek = onSeek,
                onTrimChange = onTrimChange,
                onCutMarkerTap = onApplyCut,
            )

            // Active Tool Panel Deck
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ObsidianBg,
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(modifier = Modifier.padding(14.dp)) {
                    when (activeTool) {
                        EditorTool.CLIPS -> ClipsToolPanel(
                            project = project,
                            selectedClipIndex = selectedClipIndex,
                            onAddClips = onAddClips,
                            onSelectClip = onSelectClip,
                            onMoveLeft = onMoveClipLeft,
                            onMoveRight = onMoveClipRight,
                            onDuplicateClip = onDuplicateClip,
                            onRemoveClip = onRemoveClip,
                            onTransitionSelect = onTransitionSelect,
                        )
                        EditorTool.TRIM -> TrimToolPanel(
                            project = project,
                            playheadMs = playheadMs,
                            onSplitOrMarker = onSplitOrMarker,
                            onSetStart = onSetTrimStartToPlayhead,
                            onSetEnd = onSetTrimEndToPlayhead,
                            onResetTrim = onResetTrim,
                            onApplyCut = onApplyCut,
                        )
                        EditorTool.AI -> AiToolsPanel(
                            project = project,
                            aiTaskState = aiTaskState,
                            voiceoverState = voiceoverState,
                            styleRecommendation = styleRecommendation,
                            chatMessages = chatMessages,
                            isChatStreaming = isChatStreaming,
                            onLanguageChange = onLanguageChange,
                            onVoiceSelect = onVoiceSelect,
                            onGenerateVoiceover = onGenerateVoiceover,
                            onSaveVoiceoverDownloads = onSaveVoiceoverDownloads,
                            onRunSmartCuts = onRunSmartCuts,
                            onRunAutoCaptions = onRunAutoCaptions,
                            onRunColorDirector = onRunColorDirector,
                            onApplyStyle = onApplyStyle,
                            onApplyCut = onApplyCut,
                            onSendChat = onSendChat,
                        )
                        EditorTool.CAPTIONS -> CaptionsToolPanel(
                            project = project,
                            onAddCaption = onAddCaption,
                            onUpdateCaption = onUpdateCaption,
                            onDeleteCaption = onDeleteCaption,
                            onSeekCaption = onSeek,
                            onStyleChange = onCaptionStyleChange,
                            onPositionChange = onCaptionPositionChange,
                            onRunAutoCaptions = onRunAutoCaptions,
                        )
                        EditorTool.COLOR -> ColorToolPanel(
                            project = project,
                            onSelectPreset = onSelectFilter,
                            onAdjust = onAdjustColor,
                        )
                        EditorTool.SPEED -> SpeedAudioToolPanel(
                            project = project,
                            onSpeedChange = onSpeedChange,
                            onVolumeChange = onVolumeChange,
                            onToggleMute = onToggleMute,
                            onToggleFadeIn = onToggleFadeIn,
                            onToggleFadeOut = onToggleFadeOut,
                            onPickBgm = onPickBgm,
                            onClearBgm = onClearBgm,
                            onBgmVolumeChange = onBgmVolumeChange,
                            onVoiceoverVolumeChange = onVoiceoverVolumeChange,
                            onToggleAutoDuck = onToggleAutoDuck,
                        )
                        EditorTool.CANVAS -> CanvasToolPanel(
                            project = project,
                            onAspectSelect = onAspectSelect,
                            onToggleFill = onToggleFill,
                            onUpdateWatermark = onUpdateWatermark,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }

        // 3. Bottom NLE Tool Dock (horizontally scrollable for 7 studio tools)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianSurface)
                .border(width = 0.5.dp, color = ObsidianBorder)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            EditorTool.entries.forEach { tool ->
                val selected = activeTool == tool
                val icon: ImageVector = when (tool) {
                    EditorTool.CLIPS -> Icons.Rounded.Layers
                    EditorTool.TRIM -> Icons.Rounded.ContentCut
                    EditorTool.AI -> Icons.Rounded.AutoAwesome
                    EditorTool.CAPTIONS -> Icons.Rounded.ClosedCaption
                    EditorTool.COLOR -> Icons.Rounded.Palette
                    EditorTool.SPEED -> Icons.Rounded.Speed
                    EditorTool.CANVAS -> Icons.Rounded.AspectRatio
                }
                val activeColor = if (tool == EditorTool.AI) CyanAi else CoralPrimary
                Column(
                    modifier = Modifier
                        .width(66.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) activeColor.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable { onSelectTool(tool) }
                        .padding(vertical = 8.dp, horizontal = 4.dp)
                        .testTag("editor_tool_${tool.name.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = tool.label,
                        tint = if (selected) activeColor else InkSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = tool.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        ),
                        color = if (selected) activeColor else InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    // Rename Project Dialog
    if (showRenameDialog) {
        var nameDraft by remember(project.title) { mutableStateOf(project.title) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = ObsidianSurfaceHigh,
            title = { Text("Rename Project", color = InkPrimary) },
            text = {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    singleLine = true,
                    label = { Text("Title") },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRename(nameDraft)
                        showRenameDialog = false
                    }
                ) { Text("Save", color = CoralPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel", color = InkSecondary) }
            },
        )
    }

    // Export Studio Modal Bottom Sheet
    if (showExportSheet) {
        var previewExportUri by remember { mutableStateOf<Uri?>(null) }

        ModalBottomSheet(
            onDismissRequest = {
                previewExportUri = null
                showExportSheet = false
                if (exportState is ExportUiState.Completed || exportState is ExportUiState.Error) {
                    onResetExport()
                }
            },
            containerColor = ObsidianSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.export_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = InkPrimary,
                )
                val safeSpeed = project.playbackSpeed.coerceIn(0.5f, 2f)
                val outputDurationMs = (project.totalSequenceDurationMs / safeSpeed).toLong()
                val durationLabel = if (kotlin.math.abs(safeSpeed - 1f) > 0.02f) {
                    "${formatTimecode(outputDurationMs)} (${safeSpeed}x)"
                } else {
                    formatTimecode(project.totalSequenceDurationMs)
                }
                Text(
                    text = "${project.title} · ${project.aspectRatio.label} · ${project.effectiveClips.size} clip(s) · $durationLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                )

                when (exportState) {
                    is ExportUiState.Idle -> {
                        // Quality / Resolution selector
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ExportQuality.entries.forEach { quality ->
                                val selected = project.exportQuality == quality
                                Surface(
                                    onClick = { onExportQualityChange(quality) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) CyanContainer else ObsidianBg,
                                    border = BorderStroke(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) CyanAi else ObsidianBorder,
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("export_quality_${quality.id.lowercase()}"),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = quality.label,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = if (selected) CyanAi else InkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = quality.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) InkPrimary.copy(alpha = 0.85f) else InkSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = onExportBurnIn,
                            enabled = project.hasVideo,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CoralPrimary,
                                contentColor = ObsidianBg,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("export_burnin_mp4_button"),
                        ) {
                            Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Render ${project.exportQuality.label} Burn-in MP4",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                        val mixNotes = buildList {
                            add("${project.filterPreset.label} grade")
                            add("${project.playbackSpeed}x speed")
                            if (project.captions.isNotEmpty()) add("${project.captions.size} subtitle")
                            if (project.watermarkText.isNotBlank()) add("watermark")
                            if (!project.voiceoverPath.isNullOrBlank()) add("AI voiceover")
                            if (!project.bgmUri.isNullOrBlank()) add("BGM${if (project.autoDuckBgm) " + ducking" else ""}")
                        }.joinToString(" · ")
                        Text(
                            text = "Ikut ter-render: $mixNotes",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary,
                        )
                        OutlinedButton(
                            onClick = onExportLossless,
                            enabled = project.hasVideo,
                            border = BorderStroke(1.dp, CyanAi.copy(alpha = if (project.hasVideo) 0.6f else 0.25f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("export_lossless_mp4_button"),
                        ) {
                            Icon(Icons.Rounded.ContentCut, contentDescription = null, tint = CyanAi, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Fast Lossless Trim (Active Clip)",
                                color = InkPrimary,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        if (!project.hasVideo) {
                            Text(
                                text = "Attach a real video clip to export an MP4. You can still share your SRT captions and AI edit plan right now.",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkMuted,
                            )
                        }
                    }
                    is ExportUiState.Exporting -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ObsidianSurfaceHigh,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    "${exportState.modeLabel} ${(exportState.progress * 100).toInt()}%",
                                    color = InkPrimary,
                                )
                                LinearProgressIndicator(
                                    progress = { exportState.progress },
                                    color = CoralPrimary,
                                    trackColor = ObsidianBg,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                OutlinedButton(
                                    onClick = onCancelExport,
                                    border = BorderStroke(1.dp, StatusError.copy(alpha = 0.7f)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("export_cancel_button"),
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = null, tint = StatusError, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Batalkan Render", color = StatusError)
                                }
                            }
                        }
                    }
                    is ExportUiState.Completed -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = CyanContainer,
                            border = BorderStroke(1.dp, StatusSuccess.copy(alpha = 0.6f)),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = StatusSuccess)
                                    Text(
                                        if (exportState.savedToGallery) "Tersimpan di Movies/FrameCut" else "Siap dibagikan / disimpan",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = InkPrimary,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = { previewExportUri = exportState.shareUri },
                                        border = BorderStroke(1.dp, StatusSuccess.copy(alpha = 0.65f)),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("export_preview_mp4_button"),
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = StatusSuccess, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Putar", color = InkPrimary, fontWeight = FontWeight.Bold)
                                    }
                                    Button(
                                        onClick = {
                                            VideoMediaHelper.shareVideoUri(context, exportState.shareUri, project.title)
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = CyanAi, contentColor = ObsidianBg),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp),
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Share MP4", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                    is ExportUiState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ErrorContainerDark,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(exportState.message, style = MaterialTheme.typography.bodySmall, color = OnErrorContainerDark)
                                TextButton(onClick = onResetExport) {
                                    Text("Dismiss", color = CoralPrimary)
                                }
                            }
                        }
                    }
                }

                // SRT Save & Share row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onSaveSrtDownloads,
                        enabled = project.captions.isNotEmpty(),
                        border = BorderStroke(1.dp, CaptionViolet.copy(alpha = if (project.captions.isNotEmpty()) 0.6f else 0.25f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_srt_downloads_button"),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, tint = CaptionViolet, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Simpan SRT", color = InkPrimary)
                    }
                    OutlinedButton(
                        onClick = { VideoMediaHelper.shareSrtFile(context, project) },
                        enabled = project.captions.isNotEmpty(),
                        border = BorderStroke(1.dp, ObsidianBorder),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_srt_button"),
                    ) {
                        Icon(Icons.Rounded.ClosedCaption, contentDescription = null, tint = CaptionViolet, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share SRT", color = InkPrimary)
                    }
                }

                OutlinedButton(
                    onClick = { VideoMediaHelper.shareEditPlanText(context, project) },
                    border = BorderStroke(1.dp, ObsidianBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("export_plan_button"),
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, tint = CyanAi, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share Edit Plan", color = InkPrimary)
                }

                val voiceoverWavPath = project.voiceoverPath
                if (!voiceoverWavPath.isNullOrBlank() && java.io.File(voiceoverWavPath).exists()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onSaveVoiceoverDownloads,
                            border = BorderStroke(1.dp, StatusSuccess.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("save_voiceover_downloads_button"),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, tint = StatusSuccess, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Simpan WAV", color = InkPrimary)
                        }
                        OutlinedButton(
                            onClick = { VideoMediaHelper.shareVoiceoverWav(context, voiceoverWavPath, project.title) },
                            border = BorderStroke(1.dp, ObsidianBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_voiceover_button"),
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = null, tint = StatusSuccess, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share WAV", color = InkPrimary)
                        }
                    }
                }
            }
        }

        val uriToPreview = previewExportUri
        if (uriToPreview != null) {
            AlertDialog(
                onDismissRequest = { previewExportUri = null },
                containerColor = ObsidianBg,
                title = { Text("Preview Hasil Export", color = InkPrimary) },
                text = {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black),
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                val controller = MediaController(ctx)
                                controller.setAnchorView(this)
                                setMediaController(controller)
                                setVideoURI(uriToPreview)
                                setOnPreparedListener { mp ->
                                    mp.isLooping = true
                                    start()
                                }
                            }
                        },
                        onRelease = { videoView ->
                            runCatching { videoView.stopPlayback() }
                        },
                    )
                },
                confirmButton = {
                    TextButton(onClick = { previewExportUri = null }) {
                        Text("Tutup", color = CoralPrimary, fontWeight = FontWeight.Bold)
                    }
                },
            )
        }
    }
}

@Composable
private fun LiveCaptionOverlay(
    text: String,
    style: CaptionStyle,
    highlight: Boolean,
) {
    when (style) {
        CaptionStyle.BOLD_POP -> {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (highlight) CoralPrimary else Color(0xCC0A0C12),
            ) {
                Text(
                    text = text.uppercase(),
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = if (highlight) ObsidianBg else InkPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
        CaptionStyle.CINEMA -> {
            Box(
                modifier = Modifier
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color.Transparent, Color(0xB3000000), Color.Transparent)
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 4.dp),
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.titleSmall.copy(letterSpacing = 0.6.sp),
                    color = Color(0xFFF6E9D7),
                    textAlign = TextAlign.Center,
                )
            }
        }
        CaptionStyle.NEON -> {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xBF0B1D20),
                border = BorderStroke(1.5.dp, if (highlight) CyanAi else CaptionViolet),
            ) {
                Text(
                    text = text,
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = if (highlight) CyanAi else InkPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
        CaptionStyle.MINIMAL -> {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0x88000000),
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = InkPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun VideoPreviewPlayer(
    videoUri: String,
    isPlaying: Boolean,
    playheadMs: Long,
    trimStartMs: Long,
    trimEndMs: Long,
    playbackSpeed: Float,
    volume: Float,
    brightness: Float,
    contrast: Float,
    saturation: Float,
    filterPreset: FilterPreset,
    autoAdvanceOnEnd: Boolean,
    onProgressUpdate: (Long) -> Unit,
    onPlaybackEnded: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPrepared by remember { mutableStateOf(false) }

    // Switch data source cleanly when switching between clips in a multi-clip sequence
    LaunchedEffect(videoUri) {
        val player = mediaPlayer ?: return@LaunchedEffect
        isPrepared = false
        runCatching {
            player.reset()
            player.setDataSource(context, Uri.parse(videoUri))
            player.setOnPreparedListener { prepared ->
                isPrepared = true
                prepared.setVolume(volume, volume)
                runCatching {
                    val params = prepared.playbackParams
                    params.speed = playbackSpeed.coerceIn(0.5f, 2.0f)
                    prepared.playbackParams = params
                }
                prepared.seekTo(trimStartMs.toInt())
                if (isPlaying) prepared.start() else prepared.pause()
            }
            player.setOnCompletionListener { onPlaybackEnded() }
            player.prepareAsync()
        }.onFailure { err ->
            Log.e("VideoPreviewPlayer", "Failed to switch clip URI", err)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                mediaPlayer?.stop()
                mediaPlayer?.release()
            }
            mediaPlayer = null
            isPrepared = false
        }
    }

    LaunchedEffect(isPlaying, isPrepared) {
        val player = mediaPlayer ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        runCatching {
            if (isPlaying) {
                if (player.currentPosition.toLong() >= trimEndMs - 100L ||
                    player.currentPosition.toLong() < trimStartMs
                ) {
                    player.seekTo(trimStartMs.toInt())
                }
                player.start()
            } else if (player.isPlaying) {
                player.pause()
            }
        }
    }

    LaunchedEffect(volume, isPrepared) {
        if (isPrepared) {
            runCatching { mediaPlayer?.setVolume(volume, volume) }
        }
    }

    LaunchedEffect(playbackSpeed, isPrepared) {
        if (isPrepared) {
            runCatching {
                val player = mediaPlayer ?: return@runCatching
                val wasPlaying = player.isPlaying
                val params = player.playbackParams
                params.speed = playbackSpeed.coerceIn(0.5f, 2.0f)
                player.playbackParams = params
                if (!wasPlaying) player.pause()
            }
        }
    }

    // Sync seek when paused or scrubbed far from current player position
    LaunchedEffect(playheadMs, isPlaying, isPrepared) {
        val player = mediaPlayer ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        val currentPos = runCatching { player.currentPosition.toLong() }.getOrDefault(playheadMs)
        val diff = kotlin.math.abs(currentPos - playheadMs)
        if (!isPlaying || diff > 450L) {
            runCatching { player.seekTo(playheadMs.toInt()) }
        }
    }

    // Emit live playback timecode updates & handle multi-clip auto-advance
    LaunchedEffect(isPlaying, isPrepared, trimStartMs, trimEndMs, autoAdvanceOnEnd, videoUri) {
        while (isPlaying && isPrepared) {
            val player = mediaPlayer ?: break
            val pos = runCatching { player.currentPosition.toLong() }.getOrDefault(playheadMs)
            if (pos >= trimEndMs) {
                if (autoAdvanceOnEnd) {
                    onPlaybackEnded()
                    break
                } else {
                    runCatching { player.seekTo(trimStartMs.toInt()) }
                    onProgressUpdate(trimStartMs)
                }
            } else {
                onProgressUpdate(pos)
            }
            delay(50L)
        }
    }

    val androidColorMatrix = remember(brightness, contrast, saturation, filterPreset) {
        buildAndroidColorMatrix(
            brightness = brightness,
            contrast = contrast,
            saturation = saturation,
            filterPreset = filterPreset,
        )
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            TextureView(ctx).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                        runCatching {
                            val mp = MediaPlayer().apply {
                                setSurface(AndroidSurface(surface))
                                setDataSource(context, Uri.parse(videoUri))
                                setOnPreparedListener { prepared ->
                                    isPrepared = true
                                    prepared.setVolume(volume, volume)
                                    prepared.seekTo(playheadMs.toInt())
                                    if (isPlaying) prepared.start()
                                }
                                setOnCompletionListener { onPlaybackEnded() }
                                prepareAsync()
                            }
                            mediaPlayer = mp
                        }.onFailure { err ->
                            Log.e("VideoPreviewPlayer", "Failed to initialize MediaPlayer", err)
                        }
                    }

                    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit
                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                        runCatching {
                            mediaPlayer?.release()
                            mediaPlayer = null
                            isPrepared = false
                        }
                        return true
                    }

                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                }
            }
        },
        update = { textureView ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                textureView.setRenderEffect(
                    androidColorMatrix?.let { matrix ->
                        RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(matrix))
                    }
                )
            }
        },
    )
}

private fun buildAndroidColorMatrix(
    brightness: Float,
    contrast: Float,
    saturation: Float,
    filterPreset: FilterPreset,
): android.graphics.ColorMatrix? {
    val isNeutral = brightness == 0f && contrast == 1f && saturation == 1f && filterPreset == FilterPreset.ORIGINAL
    if (isNeutral) return null

    val result = android.graphics.ColorMatrix().apply {
        setSaturation(saturation.coerceIn(0f, 2f))
    }

    val c = contrast.coerceIn(0.5f, 2f)
    val t = (-0.5f * c + 0.5f) * 255f + (brightness * 255f)
    result.postConcat(
        android.graphics.ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, t,
                0f, c, 0f, 0f, t,
                0f, 0f, c, 0f, t,
                0f, 0f, 0f, 1f, 0f,
            )
        )
    )

    if (filterPreset.tintAlpha > 0f && saturation > 0.05f) {
        val alpha = (filterPreset.tintAlpha * 0.7f).coerceIn(0f, 0.25f)
        val rGain = 1f + (filterPreset.tintColor.red - 0.5f) * alpha
        val gGain = 1f + (filterPreset.tintColor.green - 0.5f) * alpha
        val bGain = 1f + (filterPreset.tintColor.blue - 0.5f) * alpha
        result.postConcat(
            android.graphics.ColorMatrix(
                floatArrayOf(
                    rGain, 0f, 0f, 0f, 0f,
                    0f, gGain, 0f, 0f, 0f,
                    0f, 0f, bGain, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
    }

    return result
}

private fun buildColorMatrixFilter(
    brightness: Float,
    contrast: Float,
    saturation: Float,
): ColorFilter? {
    if (brightness == 0f && contrast == 1f && saturation == 1f) return null
    val matrix = ColorMatrix().apply { setToSaturation(saturation) }
    val c = contrast
    val t = (-0.5f * c + 0.5f) * 255f + (brightness * 255f)
    val contrastMatrix = ColorMatrix(
        floatArrayOf(
            c, 0f, 0f, 0f, t,
            0f, c, 0f, 0f, t,
            0f, 0f, c, 0f, t,
            0f, 0f, 0f, 1f, 0f,
        )
    )
    matrix.timesAssign(contrastMatrix)
    return ColorFilter.colorMatrix(matrix)
}
