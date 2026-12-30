package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.StoryboardBlueprint
import com.example.model.AiLanguage
import com.example.model.formatTimecode
import com.example.ui.BlueprintUiState
import com.example.ui.components.AiBadge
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

private val VideoFormats = listOf("Reel / Short", "YouTube Vlog", "Product Ad", "Tutorial", "Travel Film")
private val VideoLengths = listOf(15, 30, 60)
private val VideoTones = listOf("High-Energy", "Cinematic", "Minimal", "Educational")
private val IdeaSeeds = listOf(
    "24 hours shooting neon street photography in the rain",
    "Minimalist desk setup makeover with satisfying sound design",
    "Espresso pour morning routine shot like an indie film",
)

@Composable
fun AiDirectorScreen(
    blueprintState: BlueprintUiState,
    promptSeed: String,
    onConsumeSeed: () -> String,
    onGenerate: (topic: String, format: String, targetSeconds: Int, tone: String, language: AiLanguage) -> Unit,
    onOpenBlueprintInEditor: (StoryboardBlueprint, AiLanguage) -> Unit,
    modifier: Modifier = Modifier,
) {
    var topic by remember { mutableStateOf("") }
    var selectedFormat by remember { mutableStateOf(VideoFormats.first()) }
    var selectedSeconds by remember { mutableIntStateOf(30) }
    var selectedTone by remember { mutableStateOf(VideoTones.first()) }
    var selectedLanguage by remember { mutableStateOf(AiLanguage.INDONESIAN) }

    LaunchedEffect(promptSeed) {
        if (promptSeed.isNotBlank()) {
            topic = onConsumeSeed()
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
                .widthIn(max = 820.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.director_title),
                            style = MaterialTheme.typography.headlineLarge,
                            color = InkPrimary,
                        )
                        AiBadge()
                    }
                    Text(
                        text = stringResource(R.string.director_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSecondary,
                    )
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianBorder),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        OutlinedTextField(
                            value = topic,
                            onValueChange = { topic = it },
                            placeholder = {
                                Text(
                                    stringResource(R.string.director_prompt_hint),
                                    color = InkMuted,
                                )
                            },
                            minLines = 3,
                            maxLines = 5,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanAi,
                                unfocusedBorderColor = ObsidianBorder,
                                focusedContainerColor = ObsidianBg,
                                unfocusedContainerColor = ObsidianBg,
                                focusedTextColor = InkPrimary,
                                unfocusedTextColor = InkPrimary,
                                cursorColor = CyanAi,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("director_prompt_input"),
                        )

                        // Quick idea chips
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            IdeaSeeds.forEach { idea ->
                                Surface(
                                    onClick = { topic = idea },
                                    shape = RoundedCornerShape(10.dp),
                                    color = ObsidianSurfaceHigh,
                                    border = BorderStroke(1.dp, ObsidianBorder),
                                ) {
                                    Text(
                                        text = idea.take(32) + "…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkSecondary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }

                        // Format selector
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Format", style = MaterialTheme.typography.labelLarge, color = InkSecondary)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                VideoFormats.forEach { format ->
                                    FilterChip(
                                        selected = selectedFormat == format,
                                        onClick = { selectedFormat = format },
                                        label = { Text(format) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CyanContainer,
                                            selectedLabelColor = CyanAi,
                                            containerColor = ObsidianBg,
                                            labelColor = InkSecondary,
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = selectedFormat == format,
                                            borderColor = ObsidianBorder,
                                            selectedBorderColor = CyanAi,
                                        ),
                                    )
                                }
                            }
                        }

                        // Length & Tone row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text("Length", style = MaterialTheme.typography.labelLarge, color = InkSecondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    VideoLengths.forEach { secs ->
                                        FilterChip(
                                            selected = selectedSeconds == secs,
                                            onClick = { selectedSeconds = secs },
                                            label = { Text("${secs}s") },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = CoralPrimary.copy(alpha = 0.2f),
                                                selectedLabelColor = CoralPrimary,
                                                containerColor = ObsidianBg,
                                                labelColor = InkSecondary,
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = selectedSeconds == secs,
                                                borderColor = ObsidianBorder,
                                                selectedBorderColor = CoralPrimary,
                                            ),
                                        )
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Tone", style = MaterialTheme.typography.labelLarge, color = InkSecondary)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                VideoTones.forEach { tone ->
                                    FilterChip(
                                        selected = selectedTone == tone,
                                        onClick = { selectedTone = tone },
                                        label = { Text(tone) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CyanContainer,
                                            selectedLabelColor = CyanAi,
                                            containerColor = ObsidianBg,
                                            labelColor = InkSecondary,
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = selectedTone == tone,
                                            borderColor = ObsidianBorder,
                                            selectedBorderColor = CyanAi,
                                        ),
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Bahasa / Language", style = MaterialTheme.typography.labelLarge, color = InkSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AiLanguage.entries.forEach { lang ->
                                    FilterChip(
                                        selected = selectedLanguage == lang,
                                        onClick = { selectedLanguage = lang },
                                        label = { Text(lang.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CoralPrimary.copy(alpha = 0.2f),
                                            selectedLabelColor = CoralPrimary,
                                            containerColor = ObsidianBg,
                                            labelColor = InkSecondary,
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = selectedLanguage == lang,
                                            borderColor = ObsidianBorder,
                                            selectedBorderColor = CoralPrimary,
                                        ),
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                onGenerate(topic, selectedFormat, selectedSeconds, selectedTone, selectedLanguage)
                            },
                            enabled = blueprintState !is BlueprintUiState.Generating && topic.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanAi,
                                contentColor = ObsidianBg,
                                disabledContainerColor = ObsidianSurfaceHigh,
                                disabledContentColor = InkMuted,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("director_generate_button"),
                        ) {
                            if (blueprintState is BlueprintUiState.Generating) {
                                CircularProgressIndicator(
                                    color = CyanAi,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.size(10.dp))
                                Text("Crafting Edit Blueprint…")
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(
                                    text = stringResource(R.string.director_generate),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                        }
                    }
                }
            }

            when (blueprintState) {
                is BlueprintUiState.Idle -> Unit
                is BlueprintUiState.Generating -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = ObsidianSurface,
                            border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.4f)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                CircularProgressIndicator(
                                    color = CyanAi,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(26.dp),
                                )
                                Column {
                                    Text(
                                        "Gemini is directing your storyboard",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = InkPrimary,
                                    )
                                    Text(
                                        "Designing opening hook, camera cues, color grade & timed captions…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkSecondary,
                                    )
                                }
                            }
                        }
                    }
                }
                is BlueprintUiState.Error -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = ErrorContainerDark,
                            border = BorderStroke(1.dp, StatusError.copy(alpha = 0.5f)),
                        ) {
                            Text(
                                text = blueprintState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = OnErrorContainerDark,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }
                is BlueprintUiState.Ready -> {
                    val bp = blueprintState.blueprint
                    item {
                        BlueprintResultCard(
                            blueprint = bp,
                            onOpenInEditor = { onOpenBlueprintInEditor(bp, selectedLanguage) },
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun BlueprintResultCard(
    blueprint: StoryboardBlueprint,
    onOpenInEditor: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = blueprint.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = InkPrimary,
                    )
                    Text(
                        text = blueprint.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSecondary,
                    )
                }
                TimecodePill(text = blueprint.aspectRatio.label, accent = CoralPrimary)
            }

            // Hook highlight box
            if (blueprint.hook.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CoralPrimary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, CoralPrimary.copy(alpha = 0.45f)),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "OPENING HOOK (0–3s)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = CoralPrimary,
                        )
                        Text(
                            text = "“${blueprint.hook}”",
                            style = MaterialTheme.typography.titleSmall,
                            color = InkPrimary,
                        )
                    }
                }
            }

            // Metadata row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ObsidianSurfaceHigh,
                    modifier = Modifier.weight(1f),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = CyanAi, modifier = Modifier.size(16.dp))
                        Text(blueprint.filterPreset.label, style = MaterialTheme.typography.bodySmall, color = InkPrimary)
                    }
                }
                if (blueprint.musicMood.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ObsidianSurfaceHigh,
                        modifier = Modifier.weight(1.4f),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = CaptionViolet, modifier = Modifier.size(16.dp))
                            Text(
                                blueprint.musicMood,
                                style = MaterialTheme.typography.bodySmall,
                                color = InkPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Shot-by-shot list
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Shot Breakdown (${blueprint.shots.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = InkPrimary,
                )
                blueprint.shots.forEach { shot ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ObsidianBg,
                        border = BorderStroke(1.dp, ObsidianBorder),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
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
                                    Icon(Icons.Rounded.Videocam, contentDescription = null, tint = CoralPrimary, modifier = Modifier.size(15.dp))
                                    Text(
                                        text = "${shot.index}. ${shot.title}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = InkPrimary,
                                    )
                                }
                                TimecodePill(
                                    text = "${formatTimecode(shot.startMs)}–${formatTimecode(shot.endMs)}",
                                    accent = CyanAi,
                                )
                            }
                            Text(
                                text = "Camera: ${shot.cameraCue}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanAi,
                            )
                            Text(
                                text = shot.visualDirection,
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary,
                            )
                            if (shot.voiceover.isNotBlank()) {
                                Text(
                                    text = "VO: “${shot.voiceover}”",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkPrimary,
                                )
                            }
                        }
                    }
                }
            }

            if (blueprint.captions.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.ClosedCaption, contentDescription = null, tint = CaptionViolet, modifier = Modifier.size(16.dp))
                    Text(
                        text = "${blueprint.captions.size} synced overlay captions included",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                    )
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
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("open_blueprint_editor_button"),
            ) {
                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = "Open Blueprint in Editor",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
        }
    }
}
