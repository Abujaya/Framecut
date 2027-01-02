package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.media.DeviceSpecsHelper
import com.example.media.RenderedVideoEntry
import com.example.media.VideoMediaHelper
import com.example.model.QuickTemplate
import com.example.model.StudioQuickTemplates
import com.example.model.VideoProject
import com.example.ui.components.AiBadge
import com.example.ui.components.Mp4PreviewDialog
import com.example.ui.components.ProjectCard
import com.example.ui.components.QuickTemplateCard
import com.example.ui.components.StudioDrawableImage
import com.example.ui.components.StudioEmptyBanner
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.CyanAi
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.StatusSuccess

@Composable
fun StudioHomeScreen(
    projects: List<VideoProject>,
    renderedVideos: List<RenderedVideoEntry> = emptyList(),
    onDeleteRenderedVideo: (RenderedVideoEntry) -> Unit = {},
    onImportVideo: () -> Unit,
    onImportMultiClip: () -> Unit,
    onOpenDirector: () -> Unit,
    onOpenDirector3D: () -> Unit = onOpenDirector,
    onOpenProjectsTab: () -> Unit,
    onOpenTemplate: (QuickTemplate) -> Unit,
    onSeedDirectorTemplate: (QuickTemplate) -> Unit,
    onOpenProject: (VideoProject) -> Unit,
    onDuplicateProject: (VideoProject) -> Unit,
    onDeleteProject: (VideoProject) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showSpecsSheet by remember { mutableStateOf(false) }
    var previewVideo by remember { mutableStateOf<RenderedVideoEntry?>(null) }
    var videoToDelete by remember { mutableStateOf<RenderedVideoEntry?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 860.dp),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Brand header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        StudioDrawableImage(
                            resId = R.drawable.ic_framecut_logo_1798596578540,
                            contentDescription = stringResource(R.string.cd_app_logo),
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp)),
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                color = InkPrimary,
                            )
                            Text(
                                text = stringResource(R.string.studio_tagline),
                                style = MaterialTheme.typography.labelSmall,
                                color = CoralPrimary,
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        AiBadge(text = stringResource(R.string.ai_powered_badge))
                        IconButton(
                            onClick = { showSpecsSheet = true },
                            modifier = Modifier.testTag("studio_specs_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Memory,
                                contentDescription = "Spec & Performa APK",
                                tint = CyanAi,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }

            // Cinema Hero Banner
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianBorder),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(252.dp),
                    ) {
                        StudioDrawableImage(
                            resId = R.drawable.img_studio_hero_1798596577101,
                            contentDescription = stringResource(R.string.cd_hero_banner),
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            ObsidianBg.copy(alpha = 0.96f),
                                            ObsidianBg.copy(alpha = 0.80f),
                                            ObsidianBg.copy(alpha = 0.35f),
                                        )
                                    )
                                )
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            ObsidianBg.copy(alpha = 0.88f),
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(0.84f),
                            ) {
                                Text(
                                    text = stringResource(R.string.hero_title),
                                    style = MaterialTheme.typography.displayMedium,
                                    color = InkPrimary,
                                )
                                Text(
                                    text = stringResource(R.string.hero_subtitle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = InkSecondary,
                                    maxLines = 3,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = onImportVideo,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CoralPrimary,
                                        contentColor = ObsidianBg,
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("hero_import_video_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VideoLibrary,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text(
                                        text = stringResource(R.string.action_import_video),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    )
                                }

                                FilledTonalButton(
                                    onClick = onOpenDirector,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = CyanContainer,
                                        contentColor = CyanAi,
                                    ),
                                    border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.5f)),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .height(50.dp)
                                        .testTag("hero_ai_storyboard_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(
                                        text = "Auto 10/10",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Compact secondary action row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    QuickActionTile(
                        icon = Icons.Rounded.AddPhotoAlternate,
                        label = stringResource(R.string.action_multi_clip),
                        caption = "Pick multiple clips",
                        accent = CoralPrimary,
                        onClick = onImportMultiClip,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_multi_clip_button"),
                    )
                    QuickActionTile(
                        icon = Icons.Rounded.ViewInAr,
                        label = "3D Video Gratis",
                        caption = "Three.js · 0 biaya",
                        accent = CyanAi,
                        onClick = onOpenDirector3D,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_3d_video_button"),
                    )
                }
            }

            // Playable MP4 Gallery Shelf (only shown when real rendered MP4 files exist)
            if (renderedVideos.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Video Jadi (Siap Putar)",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = InkPrimary,
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = StatusSuccess.copy(alpha = 0.16f),
                                ) {
                                    Text(
                                        text = "${renderedVideos.size} MP4",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = StatusSuccess,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                            Text(
                                text = "Tersimpan lokal",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary,
                            )
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(renderedVideos, key = { it.id }) { entry ->
                                RenderedVideoShelfCard(
                                    entry = entry,
                                    onPlay = { previewVideo = entry },
                                    onShare = {
                                        entry.shareUri?.let { uri ->
                                            VideoMediaHelper.shareVideoUri(context, uri, entry.title)
                                        }
                                    },
                                    onDelete = { videoToDelete = entry },
                                )
                            }
                        }
                    }
                }
            }

            // Quick templates carousel
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.section_templates),
                            style = MaterialTheme.typography.titleLarge,
                            color = InkPrimary,
                        )
                        Text(
                            text = "Tap to edit",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary,
                        )
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(StudioQuickTemplates, key = { it.id }) { template ->
                            QuickTemplateCard(
                                template = template,
                                onStartBlank = { onOpenTemplate(template) },
                                onSeedDirector = { onSeedDirectorTemplate(template) },
                            )
                        }
                    }
                }
            }

            // Recent projects section
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.section_recent_projects),
                        style = MaterialTheme.typography.titleLarge,
                        color = InkPrimary,
                    )
                    if (projects.size > 3) {
                        TextButton(onClick = onOpenProjectsTab) {
                            Text("See all (${projects.size})", color = CoralPrimary)
                        }
                    }
                }
            }

            if (projects.isEmpty()) {
                item {
                    StudioEmptyBanner(
                        title = stringResource(R.string.empty_projects_title),
                        body = stringResource(R.string.empty_projects_body),
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
            } else {
                items(projects.take(4), key = { it.id }) { project ->
                    ProjectCard(
                        project = project,
                        onOpen = { onOpenProject(project) },
                        onDuplicate = { onDuplicateProject(project) },
                        onDelete = { onDeleteProject(project) },
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
            }
        }
    }

    if (showSpecsSheet) {
        AppSpecsBottomSheet(
            renderedVideoCount = renderedVideos.size,
            onDismiss = { showSpecsSheet = false },
        )
    }

    val activePreview = previewVideo
    if (activePreview != null && activePreview.shareUri != null) {
        Mp4PreviewDialog(
            videoUri = activePreview.shareUri,
            title = activePreview.title,
            onDismiss = { previewVideo = null },
        )
    }

    val pendingDelete = videoToDelete
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { videoToDelete = null },
            containerColor = ObsidianBg,
            title = { Text("Hapus Video MP4?", color = InkPrimary) },
            text = {
                Text(
                    text = "\"${pendingDelete.title}\" (${DeviceSpecsHelper.formatStorageBytes(pendingDelete.sizeBytes)}) akan dihapus dari penyimpanan aplikasi.",
                    color = InkSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteRenderedVideo(pendingDelete)
                        videoToDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_rendered_mp4"),
                ) {
                    Text("Hapus", color = CoralPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { videoToDelete = null }) {
                    Text("Batal", color = InkSecondary)
                }
            },
        )
    }
}

@Composable
private fun RenderedVideoShelfCard(
    entry: RenderedVideoEntry,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        onClick = onPlay,
        shape = RoundedCornerShape(16.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, if (entry.is3D) CyanAi.copy(alpha = 0.45f) else ObsidianBorder),
        modifier = Modifier
            .width(236.dp)
            .testTag("rendered_video_card_${entry.id}"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (entry.is3D) CyanContainer else StatusSuccess.copy(alpha = 0.16f)
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (entry.is3D) Icons.Rounded.ViewInAr else Icons.Rounded.VideoFile,
                        contentDescription = null,
                        tint = if (entry.is3D) CyanAi else StatusSuccess,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${if (entry.is3D) "3D MP4" else "MP4"} · ${DeviceSpecsHelper.formatStorageBytes(entry.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkSecondary,
                        maxLines = 1,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    onClick = onPlay,
                    shape = RoundedCornerShape(999.dp),
                    color = CyanAi.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("rendered_video_play_${entry.id}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(CyanAi),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = ObsidianBg,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                        Text(
                            text = "Putar",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = CyanAi,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onShare,
                        enabled = entry.shareUri != null,
                        modifier = Modifier.testTag("rendered_video_share_${entry.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Bagikan MP4",
                            tint = InkPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("rendered_video_delete_${entry.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Hapus MP4",
                            tint = CoralPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    caption: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    color = InkPrimary,
                )
                Text(
                    text = caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                )
            }
        }
    }
}
