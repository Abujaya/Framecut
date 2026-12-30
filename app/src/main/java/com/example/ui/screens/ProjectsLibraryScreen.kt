package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.VideoProject
import com.example.ui.ProjectFilter
import com.example.ui.components.ProjectCard
import com.example.ui.components.StudioEmptyBanner
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface

@Composable
fun ProjectsLibraryScreen(
    projects: List<VideoProject>,
    searchQuery: String,
    activeFilter: ProjectFilter,
    onSearchChange: (String) -> Unit,
    onFilterSelect: (ProjectFilter) -> Unit,
    onOpenProject: (VideoProject) -> Unit,
    onDuplicateProject: (VideoProject) -> Unit,
    onDeleteProject: (VideoProject) -> Unit,
    modifier: Modifier = Modifier,
) {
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.tab_projects),
                            style = MaterialTheme.typography.headlineLarge,
                            color = InkPrimary,
                        )
                        Text(
                            text = "${filteredProjects.size} saved",
                            style = MaterialTheme.typography.labelMedium,
                            color = InkSecondary,
                        )
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.search_projects_hint), color = InkMuted) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = InkSecondary) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = InkSecondary)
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
                        title = if (searchQuery.isNotBlank()) "No matching projects" else stringResource(R.string.empty_projects_title),
                        body = if (searchQuery.isNotBlank()) {
                            "Try another search term or switch filters."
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
        }
    }
}
