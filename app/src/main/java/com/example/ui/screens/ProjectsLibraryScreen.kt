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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.model.VideoProject
import com.example.ui.ProjectFilter
import com.example.ui.auth.CloudSyncCard
import com.example.ui.auth.CloudSyncUiState
import com.example.ui.components.Mp4PreviewDialog
import com.example.ui.components.ProjectCard
import com.example.ui.components.StudioEmptyBanner
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.CyanAi
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.StatusSuccess
import com.google.firebase.auth.FirebaseUser

@Composable
fun ProjectsLibraryScreen(
    projects: List<VideoProject>,
    renderedVideos: List<RenderedVideoEntry> = emptyList(),
    onSaveRenderedToGallery: (String) -> Unit = {},
    onDeleteRenderedVideo: (RenderedVideoEntry) -> Unit = {},
    searchQuery: String,
    activeFilter: ProjectFilter,
    cloudUser: FirebaseUser?,
    cloudProjectCount: Int,
    cloudSyncState: CloudSyncUiState,
    onBeforeSignOut: () -> Unit,
    onCloudAuthChanged: () -> Unit,
    onBackupAllToCloud: () -> Unit,
    onRestoreFromCloud: () -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterSelect: (ProjectFilter) -> Unit,
    onOpenProject: (VideoProject) -> Unit,
    onDuplicateProject: (VideoProject) -> Unit,
    onDeleteProject: (VideoProject) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var previewVideo by remember { mutableStateOf<RenderedVideoEntry?>(null) }
    var videoToDelete by remember { mutableStateOf<RenderedVideoEntry?>(null) }

    val filteredProjects by remember(projects, searchQuery, activeFilter) {
        derivedStateOf {
            projects.filter { project ->
                val matchesFilter = when (activeFilter) {
                    ProjectFilter.ALL -> true
                    ProjectFilter.WITH_VIDEO -> project.hasVideo
                    ProjectFilter.STORYBOARDS -> !project.hasVideo
                }
                val matchesQuery = searchQuery.isBlank() ||
                    project.title.contains(searchQuery, ignoreCase = true) ||
                    project.aiSummary.contains(searchQuery, ignoreCase = true)
                matchesFilter && matchesQuery
            }
        }
    }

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
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "Hasil Video",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = InkPrimary,
                        )
                        Text(
                            text = "${renderedVideos.size} MP4 siap putar · ${projects.size} proyek",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary,
                        )
                    }
                }
            }

            // Playable MP4 Gallery Shelf
            if (renderedVideos.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Video MP4 Siap Putar",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = InkPrimary,
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = StatusSuccess.copy(alpha = 0.16f),
                            ) {
                                Text(
                                    text = "${renderedVideos.size}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = StatusSuccess,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(renderedVideos, key = { it.id }) { entry ->
                                ResultsMp4Card(
                                    entry = entry,
                                    onPlay = { previewVideo = entry },
                                    onDownload = { onSaveRenderedToGallery(entry.fileName) },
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

            // Projects section header + search & filter
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Proyek Tersimpan",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = InkPrimary,
                    )

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.search_projects_hint), color = InkMuted) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = InkSecondary) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Hapus pencarian", tint = InkSecondary)
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CoralPrimary,
                            unfocusedBorderColor = ObsidianBorder,
                            focusedContainerColor = ObsidianSurface,
                            unfocusedContainerColor = ObsidianSurface,
                            focusedTextColor = InkPrimary,
                            unfocusedTextColor = InkPrimary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("projects_search_input"),
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            ProjectFilter.ALL to stringResource(R.string.filter_all),
                            ProjectFilter.WITH_VIDEO to stringResource(R.string.filter_videos),
                            ProjectFilter.STORYBOARDS to stringResource(R.string.filter_storyboards),
                        ).forEach { (filter, label) ->
                            FilterChip(
                                selected = activeFilter == filter,
                                onClick = { onFilterSelect(filter) },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CoralPrimary.copy(alpha = 0.2f),
                                    selectedLabelColor = CoralPrimary,
                                    containerColor = ObsidianSurface,
                                    labelColor = InkSecondary,
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = activeFilter == filter,
                                    borderColor = ObsidianBorder,
                                    selectedBorderColor = CoralPrimary,
                                ),
                            )
                        }
                    }
                }
            }

            if (filteredProjects.isEmpty()) {
                item {
                    StudioEmptyBanner(
                        title = if (searchQuery.isNotBlank()) "Tidak ada yang cocok" else stringResource(R.string.empty_projects_title),
                        body = if (searchQuery.isNotBlank()) {
                            "Coba kata kunci lain atau ubah filter di atas."
                        } else {
                            stringResource(R.string.empty_projects_body)
                        },
                    )
                }
            } else {
                items(filteredProjects, key = { it.id }) { project ->
                    ProjectCard(
                        project = project,
                        onOpen = { onOpenProject(project) },
                        onDuplicate = { onDuplicateProject(project) },
                        onDelete = { onDeleteProject(project) },
                    )
                }
            }

            // Cloud Backup neatly placed at the bottom so it never clutters the top
            item {
                CloudSyncCard(
                    currentUser = cloudUser,
                    cloudProjectCount = cloudProjectCount,
                    localProjectCount = projects.size,
                    syncState = cloudSyncState,
                    onBeforeSignOut = onBeforeSignOut,
                    onAuthChanged = onCloudAuthChanged,
                    onBackupAll = onBackupAllToCloud,
                    onRestoreAll = onRestoreFromCloud,
                )
            }
        }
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
                    text = "\"${pendingDelete.title}\" (${DeviceSpecsHelper.formatStorageBytes(pendingDelete.sizeBytes)}) akan dihapus dari aplikasi.",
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
private fun ResultsMp4Card(
    entry: RenderedVideoEntry,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        onClick = onPlay,
        shape = RoundedCornerShape(16.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, if (entry.is3D) CyanAi.copy(alpha = 0.45f) else StatusSuccess.copy(alpha = 0.35f)),
        modifier = Modifier
            .width(260.dp)
            .testTag("results_mp4_card_${entry.id}"),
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
                        .background(if (entry.is3D) CyanContainer else StatusSuccess.copy(alpha = 0.16f)),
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
                        .testTag("results_mp4_play_${entry.id}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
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
                        onClick = onDownload,
                        modifier = Modifier.testTag("results_mp4_download_${entry.id}"),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = "Simpan ke Galeri", tint = StatusSuccess, modifier = Modifier.size(19.dp))
                    }
                    IconButton(
                        onClick = onShare,
                        enabled = entry.shareUri != null,
                        modifier = Modifier.testTag("results_mp4_share_${entry.id}"),
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Bagikan MP4", tint = InkPrimary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("results_mp4_delete_${entry.id}"),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus MP4", tint = CoralPrimary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
