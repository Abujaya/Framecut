package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.QuickTemplate
import com.example.model.VideoProject
import com.example.model.formatDurationShort
import com.example.ui.theme.CaptionViolet
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.CyanAi
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.ScrimDark
import com.example.ui.theme.TimecodeTextStyle

@Composable
fun StudioDrawableImage(
    resId: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    colorFilter: androidx.compose.ui.graphics.ColorFilter? = null,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(resId)
    } else {
        null
    }
    AsyncImage(
        model = resId,
        contentDescription = contentDescription,
        placeholder = previewPainter,
        error = previewPainter,
        contentScale = contentScale,
        colorFilter = colorFilter,
        modifier = modifier,
    )
}

@Composable
fun AiBadge(
    text: String = "GEMINI AI",
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = CyanContainer,
        border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = CyanAi,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = CyanAi,
            )
        }
    }
}

@Composable
fun TimecodePill(
    text: String,
    accent: Color = InkPrimary,
    background: Color = ScrimDark,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = background,
        border = BorderStroke(0.5.dp, ObsidianBorder.copy(alpha = 0.7f)),
    ) {
        Text(
            text = text,
            style = TimecodeTextStyle,
            color = accent,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun QuickTemplateCard(
    template: QuickTemplate,
    onStartBlank: () -> Unit,
    onSeedDirector: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val imageRes = if (template.isCityImage) {
        R.drawable.img_sample_reel_city_1798596579459
    } else {
        R.drawable.img_sample_reel_nature_1798596578480
    }

    Surface(
        modifier = modifier
            .width(216.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onStartBlank)
            .testTag("template_card_${template.id}"),
        shape = RoundedCornerShape(18.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
            ) {
                StudioDrawableImage(
                    resId = imageRes,
                    contentDescription = template.title,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, ObsidianSurface.copy(alpha = 0.9f)),
                                startY = 40f,
                            )
                        )
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = ScrimDark,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                ) {
                    Text(
                        text = template.aspectRatio.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = InkPrimary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = template.filterPreset.badgeColor.copy(alpha = 0.25f),
                    border = BorderStroke(1.dp, template.filterPreset.badgeColor.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp),
                ) {
                    Text(
                        text = template.filterPreset.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = InkPrimary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = template.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = template.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = formatDurationShort(template.defaultDurationMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = CoralPrimary,
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = CyanContainer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onSeedDirector)
                            .testTag("template_ai_${template.id}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = CyanAi,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = "Script",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = CyanAi,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProjectCard(
    project: VideoProject,
    onOpen: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val backdropRes = when (project.templateBackdropResName) {
        "nature" -> R.drawable.img_sample_reel_nature_1798596578480
        "city" -> R.drawable.img_sample_reel_city_1798596579459
        else -> R.drawable.img_studio_hero_1798596577101
    }

    val thumbFile = remember(project.thumbnailPath) {
        project.thumbnailPath?.let { path -> java.io.File(path).takeIf { it.exists() } }
    }
    val previewPlaceholder = if (LocalInspectionMode.current) {
        painterResource(backdropRes)
    } else {
        null
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen)
            .testTag("project_card_${project.id}"),
        shape = RoundedCornerShape(16.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(64.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ObsidianSurfaceHigh),
            ) {
                AsyncImage(
                    model = thumbFile ?: backdropRes,
                    contentDescription = project.title,
                    placeholder = previewPlaceholder,
                    error = previewPlaceholder,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(project.filterPreset.tintColor.copy(alpha = project.filterPreset.tintAlpha))
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(ScrimDark),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (project.hasVideo) Icons.Rounded.Videocam else Icons.Rounded.Movie,
                        contentDescription = null,
                        tint = if (project.hasVideo) CoralPrimary else CyanAi,
                        modifier = Modifier.size(12.dp),
                    )
                }
                if (project.effectiveClips.size > 1) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = CoralPrimary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp),
                    ) {
                        Text(
                            text = "${project.effectiveClips.size}×",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = ObsidianBg,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = ScrimDark,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp),
                ) {
                    Text(
                        text = formatDurationShort(project.totalSequenceDurationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = InkPrimary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = project.aspectRatio.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = CoralPrimary,
                    )
                    Text(
                        text = "·",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkMuted,
                    )
                    Text(
                        text = project.filterPreset.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                        maxLines = 1,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (project.captions.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ClosedCaption,
                                contentDescription = null,
                                tint = CaptionViolet,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "${project.captions.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkSecondary,
                            )
                        }
                    }
                    if (project.aiCutSuggestions.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = CyanAi,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "${project.aiCutSuggestions.size} cuts",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanAi,
                            )
                        }
                    }
                    if (project.storyboardShots.isNotEmpty()) {
                        Text(
                            text = "${project.storyboardShots.size} shots",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary,
                        )
                    }
                    if (!project.hasVideo && project.storyboardShots.isEmpty()) {
                        Text(
                            text = "Template ready",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted,
                        )
                    }
                }
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("project_menu_${project.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Project options",
                        tint = InkSecondary,
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = ObsidianSurfaceHigh,
                ) {
                    DropdownMenuItem(
                        text = { Text("Duplicate", color = InkPrimary) },
                        leadingIcon = {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, tint = InkSecondary)
                        },
                        onClick = {
                            menuExpanded = false
                            onDuplicate()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = CoralPrimary) },
                        leadingIcon = {
                            Icon(Icons.Outlined.Delete, contentDescription = null, tint = CoralPrimary)
                        },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun StudioEmptyBanner(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(ObsidianBg),
            ) {
                StudioDrawableImage(
                    resId = R.drawable.img_empty_timeline_1798596579381,
                    contentDescription = "Minimalist obsidian clapperboard and glowing film strip",
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = InkPrimary,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}
