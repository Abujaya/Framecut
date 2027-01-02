package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.media.VideoMediaHelper
import com.example.model.AspectRatioPreset
import com.example.model.ExportQuality
import com.example.model.RobotEngineMode
import com.example.model.RobotMaterial
import com.example.model.RobotMaterialType
import com.example.model.RobotWorkState
import com.example.model.determineRobotPipelineLabel
import com.example.ui.components.InlineMp4Player
import com.example.ui.components.StudioDrawableImage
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
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private val RobotPromptIdeas = listOf(
    "Video promosi produk yang keren & subtitle besar",
    "Cerita singkat lucu penuh kejutan dengan narasi",
    "Highlight sinematik estetik dengan musik santai",
)

private val RobotDurations = listOf(15, 30, 60)

@Composable
fun RobotStudioScreen(
    materials: List<RobotMaterial>,
    workState: RobotWorkState,
    renderedVideoCount: Int,
    onAddPhotos: () -> Unit,
    onAddVideos: () -> Unit,
    onRemoveMaterial: (String) -> Unit,
    onClearMaterials: () -> Unit,
    onExecute: (
        prompt: String,
        aspectRatio: AspectRatioPreset,
        targetSeconds: Int,
        quality: ExportQuality,
        mode: RobotEngineMode,
    ) -> Unit,
    onCancelWork: () -> Unit,
    onResetWork: () -> Unit,
    onSaveToGallery: (String) -> Unit,
    onOpenInEditor: (String) -> Unit,
    onOpenResultsTab: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var prompt by remember { mutableStateOf("") }
    var showAdvanced by remember { mutableStateOf(false) }
    var aspectRatio by remember { mutableStateOf(AspectRatioPreset.PORTRAIT_9_16) }
    var targetSeconds by remember { mutableIntStateOf(30) }
    var quality by remember { mutableStateOf(ExportQuality.HD_720P) }
    var engineMode by remember { mutableStateOf(RobotEngineMode.AUTO) }
    var showSpecsSheet by remember { mutableStateOf(false) }

    val photoCount = materials.count { it.type == RobotMaterialType.PHOTO }
    val videoCount = materials.count { it.type == RobotMaterialType.VIDEO }
    val pipelineLabel = determineRobotPipelineLabel(photoCount, videoCount, engineMode)
    val isWorking = workState is RobotWorkState.Working

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF101521),
                        ObsidianBg,
                        ObsidianBg,
                    )
                )
            ),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Minimal, clean header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = InkPrimary,
                            )
                            Text(
                                text = stringResource(R.string.studio_tagline),
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanAi,
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = StatusSuccess.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, StatusSuccess.copy(alpha = 0.45f)),
                        ) {
                            Text(
                                text = "GRATIS",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = StatusSuccess,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                        IconButton(
                            onClick = { showSpecsSheet = true },
                            modifier = Modifier.testTag("studio_specs_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Memory,
                                contentDescription = "Cek Spec HP & Cache",
                                tint = InkSecondary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }

            // Friendly compact Robot greeting banner
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(CyanAi.copy(alpha = 0.25f), CoralPrimary.copy(alpha = 0.25f))
                                )
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SmartToy,
                            contentDescription = null,
                            tint = CyanAi,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Tinggal tambah bahan & tulis prompt",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = InkPrimary,
                        )
                        Text(
                            text = "Robot akan edit, beri subtitle, warna, musik & render MP4.",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary,
                        )
                    }
                }
            }

            // RESULT CARD (shown right here immediately when Robot finishes!)
            if (workState is RobotWorkState.Done) {
                item {
                    RobotResultCard(
                        state = workState,
                        onSaveToGallery = { onSaveToGallery(workState.fileName) },
                        onShare = {
                            workState.exportUri?.let { uri ->
                                VideoMediaHelper.shareVideoUri(context, uri, workState.title)
                            }
                        },
                        onEditManual = { onOpenInEditor(workState.projectId) },
                        onNewVideo = {
                            prompt = ""
                            onClearMaterials()
                            onResetWork()
                        },
                        onOpenResults = onOpenResultsTab,
                    )
                }
            }

            // WORKING CARD
            if (workState is RobotWorkState.Working) {
                item {
                    RobotWorkingCard(
                        state = workState,
                        onCancel = onCancelWork,
                    )
                }
            }

            // ERROR BANNER
            if (workState is RobotWorkState.Error) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = StatusError.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, StatusError.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = StatusError)
                            Text(
                                text = workState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = InkPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onResetWork) {
                                Text("Tutup", color = CoralPrimary)
                            }
                        }
                    }
                }
            }

            // STEP 1: Tambah Bahan (Opsional)
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                StepNumberBadge("1", CyanAi)
                                Text(
                                    text = "Tambah Bahan",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = InkPrimary,
                                )
                                Text(
                                    text = "(opsional)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkMuted,
                                )
                            }
                            if (materials.isNotEmpty()) {
                                TextButton(onClick = onClearMaterials, enabled = !isWorking) {
                                    Text("Hapus semua", color = CoralPrimary, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = onAddPhotos,
                                enabled = !isWorking,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.55f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanAi),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("robot_add_photo_button"),
                            ) {
                                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(19.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Tambah Foto", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onAddVideos,
                                enabled = !isWorking,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, CoralPrimary.copy(alpha = 0.6f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralPrimary),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("robot_add_video_button"),
                            ) {
                                Icon(Icons.Rounded.VideoCall, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Tambah Video", fontWeight = FontWeight.Bold)
                            }
                        }

                        if (materials.isNotEmpty()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(materials, key = { it.id }) { mat ->
                                    RobotMaterialThumbCard(
                                        material = mat,
                                        enabled = !isWorking,
                                        onRemove = { onRemoveMaterial(mat.id) },
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "Tanpa foto/video juga bisa! Robot akan membuat video otomatis dari kata-katamu.",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkMuted,
                            )
                        }
                    }
                }
            }

            // STEP 2: Tulis Perintah (Prompt)
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            StepNumberBadge("2", CoralPrimary)
                            Text(
                                text = "Tulis Perintah / Prompt",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = InkPrimary,
                            )
                        }

                        OutlinedTextField(
                            value = prompt,
                            onValueChange = { prompt = it },
                            enabled = !isWorking,
                            minLines = 3,
                            maxLines = 5,
                            placeholder = {
                                Text(
                                    text = "Contoh: Buat video promosi kopi susu kekinian yang semangat, warna cerah, subtitle besar & musik ceria…",
                                    color = InkMuted,
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanAi,
                                unfocusedBorderColor = ObsidianBorder,
                                focusedContainerColor = ObsidianBg,
                                unfocusedContainerColor = ObsidianBg,
                                focusedTextColor = InkPrimary,
                                unfocusedTextColor = InkPrimary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("robot_prompt_input"),
                        )

                        // Quick idea chips
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RobotPromptIdeas.forEach { idea ->
                                FilterChip(
                                    selected = false,
                                    enabled = !isWorking,
                                    onClick = { prompt = idea },
                                    label = {
                                        Text(
                                            text = idea,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = ObsidianSurfaceHigh,
                                        labelColor = InkSecondary,
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = false,
                                        borderColor = ObsidianBorder,
                                    ),
                                )
                            }
                        }

                        // Collapsed Advanced Options Toggle
                        Surface(
                            onClick = { showAdvanced = !showAdvanced },
                            shape = RoundedCornerShape(12.dp),
                            color = ObsidianBg,
                            border = BorderStroke(1.dp, ObsidianBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("robot_advanced_toggle"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = InkSecondary, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "Opsi Lanjutan (${aspectRatio.label} · ${targetSeconds}d · ${quality.id})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = InkSecondary,
                                    )
                                }
                                Icon(
                                    imageVector = if (showAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (showAdvanced) "Tutup opsi lanjutan" else "Buka opsi lanjutan",
                                    tint = InkSecondary,
                                )
                            }
                        }

                        AnimatedVisibility(visible = showAdvanced) {
                            Column(
                                modifier = Modifier.padding(top = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                // Engine mode
                                Text("Gaya Pembuatan", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    RobotEngineMode.entries.forEach { m ->
                                        val selected = engineMode == m
                                        FilterChip(
                                            selected = selected,
                                            onClick = { engineMode = m },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (m == RobotEngineMode.ANIMATION_3D) Icons.Rounded.ViewInAr else Icons.Rounded.AutoAwesome,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            },
                                            label = { Text(m.label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = CyanContainer,
                                                selectedLabelColor = CyanAi,
                                                selectedLeadingIconColor = CyanAi,
                                                containerColor = ObsidianBg,
                                                labelColor = InkSecondary,
                                            ),
                                        )
                                    }
                                }

                                // Format
                                Text("Ukuran Video", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    listOf(
                                        AspectRatioPreset.PORTRAIT_9_16 to "9:16 HP",
                                        AspectRatioPreset.LANDSCAPE_16_9 to "16:9 YouTube",
                                        AspectRatioPreset.SQUARE_1_1 to "1:1 Kotak",
                                    ).forEach { (preset, lbl) ->
                                        FilterChip(
                                            selected = aspectRatio == preset,
                                            onClick = { aspectRatio = preset },
                                            label = { Text(lbl) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = CoralPrimary.copy(alpha = 0.2f),
                                                selectedLabelColor = CoralPrimary,
                                                containerColor = ObsidianBg,
                                                labelColor = InkSecondary,
                                            ),
                                        )
                                    }
                                }

                                // Duration & Quality
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("Durasi", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            RobotDurations.forEach { sec ->
                                                FilterChip(
                                                    selected = targetSeconds == sec,
                                                    onClick = { targetSeconds = sec },
                                                    label = { Text("${sec}d") },
                                                    colors = FilterChipDefaults.filterChipColors(
                                                        selectedContainerColor = CyanContainer,
                                                        selectedLabelColor = CyanAi,
                                                        containerColor = ObsidianBg,
                                                        labelColor = InkSecondary,
                                                    ),
                                                )
                                            }
                                        }
                                    }
                                }

                                Text("Kualitas Video", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ExportQuality.entries.forEach { q ->
                                        FilterChip(
                                            selected = quality == q,
                                            onClick = { quality = q },
                                            label = { Text("${q.label} · ${q.subtitle}") },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = StatusSuccess.copy(alpha = 0.18f),
                                                selectedLabelColor = StatusSuccess,
                                                containerColor = ObsidianBg,
                                                labelColor = InkSecondary,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // STEP 3: Big 1-Tap Execute Button
            item {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Button(
                        onClick = {
                            onExecute(prompt, aspectRatio, targetSeconds, quality, engineMode)
                        },
                        enabled = !isWorking,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CoralPrimary,
                            contentColor = ObsidianBg,
                            disabledContainerColor = ObsidianSurfaceHigh,
                            disabledContentColor = InkMuted,
                        ),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .testTag("robot_execute_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (isWorking) "ROBOT SEDANG BEKERJA…" else "KERJAKAN SEKARANG",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                        )
                    }
                    Text(
                        text = "Mode aktif: $pipelineLabel · 0 watermark · 100% gratis",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkSecondary,
                    )
                }
            }

            // Shortcut pill to Hasil tab if user already has rendered videos
            if (renderedVideoCount > 0 && workState !is RobotWorkState.Done) {
                item {
                    Surface(
                        onClick = onOpenResultsTab,
                        shape = RoundedCornerShape(14.dp),
                        color = ObsidianSurface,
                        border = BorderStroke(1.dp, StatusSuccess.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("robot_open_results_pill"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = StatusSuccess, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Kamu punya $renderedVideoCount video MP4 siap putar",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = InkPrimary,
                                )
                            }
                            Text(
                                text = "Lihat →",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = StatusSuccess,
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }

    if (showSpecsSheet) {
        AppSpecsBottomSheet(
            renderedVideoCount = renderedVideoCount,
            onDismiss = { showSpecsSheet = false },
        )
    }
}

@Composable
private fun StepNumberBadge(number: String, accent: Color) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.2f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = number,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = accent,
        )
    }
}

@Composable
private fun RobotMaterialThumbCard(
    material: RobotMaterial,
    enabled: Boolean,
    onRemove: () -> Unit,
) {
    val context = LocalContext.current
    val thumb by produceState<Bitmap?>(initialValue = null, key1 = material.uri) {
        value = withContext(Dispatchers.IO) {
            if (material.type == RobotMaterialType.PHOTO) {
                VideoMediaHelper.decodeSampledBitmapFromUri(context, material.uri, 240)
            } else {
                VideoMediaHelper.extractAiKeyframes(context, material.uri.toString(), 0L, 5_000L, 1).firstOrNull()
            }
        }
    }

    Box(
        modifier = Modifier
            .width(94.dp)
            .height(110.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianBg),
    ) {
        val bmp = thumb
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = material.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (material.type == RobotMaterialType.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.AddPhotoAlternate,
                    contentDescription = null,
                    tint = InkMuted,
                    modifier = Modifier.size(26.dp),
                )
            }
        }

        // Bottom label scrim
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.65f))
                .padding(horizontal = 6.dp, vertical = 3.dp),
        ) {
            Text(
                text = if (material.type == RobotMaterialType.VIDEO) "VIDEO" else "FOTO",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (material.type == RobotMaterialType.VIDEO) CoralPrimary else CyanAi,
            )
        }

        // 48dp accessible remove button
        IconButton(
            onClick = onRemove,
            enabled = enabled,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .testTag("robot_remove_material_${material.id}"),
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Hapus bahan",
                    tint = InkPrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun RobotWorkingCard(
    state: RobotWorkState.Working,
    onCancel: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = CyanContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("robot_working_card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(
                    color = CyanAi,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(24.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.stepLabel,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = InkPrimary,
                    )
                    Text(
                        text = "Langkah ${state.stepIndex}/${state.totalSteps} · ${state.detail}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanAi,
                    )
                }
                TextButton(onClick = onCancel) {
                    Text("Batal", color = CoralPrimary, fontWeight = FontWeight.Bold)
                }
            }
            LinearProgressIndicator(
                progress = { state.progress.coerceIn(0f, 1f) },
                color = CyanAi,
                trackColor = ObsidianBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp)),
            )
        }
    }
}

@Composable
private fun RobotResultCard(
    state: RobotWorkState.Done,
    onSaveToGallery: () -> Unit,
    onShare: () -> Unit,
    onEditManual: () -> Unit,
    onNewVideo: () -> Unit,
    onOpenResults: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.5.dp, StatusSuccess.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("robot_result_card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = StatusSuccess, modifier = Modifier.size(22.dp))
                    Column {
                        Text(
                            text = "Selesai! Video Siap Disimpan",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = StatusSuccess,
                        )
                        Text(
                            text = state.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                val score = state.qualityScore
                if (score != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = StatusSuccess.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = "${String.format(Locale.US, "%.1f", score)}/10",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = StatusSuccess,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            if (state.exportUri != null) {
                InlineMp4Player(
                    videoUri = state.exportUri,
                    autoStart = true,
                    height = 290.dp,
                    modifier = Modifier.testTag("robot_result_player"),
                )
            }

            if (state.summary.isNotBlank()) {
                Text(
                    text = state.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (state.exportError != null) {
                Text(
                    text = "Catatan render MP4: ${state.exportError}. Kamu tetap bisa buka & simpan lewat Edit Manual.",
                    style = MaterialTheme.typography.bodySmall,
                    color = CoralPrimary,
                )
            }

            if (state.exportUri != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onSaveToGallery,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StatusSuccess,
                            contentColor = ObsidianBg,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("robot_download_mp4_button"),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(19.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (state.savedToGallery) "Simpan Ulang" else "Simpan MP4",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    OutlinedButton(
                        onClick = onShare,
                        border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanAi),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("robot_share_mp4_button"),
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Bagikan", fontWeight = FontWeight.Bold)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onEditManual,
                    modifier = Modifier.testTag("robot_edit_manual_button"),
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = InkSecondary)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Edit Manual (Pro)", color = InkSecondary)
                }
                TextButton(
                    onClick = onOpenResults,
                ) {
                    Text("Lihat Semua Hasil", color = CyanAi)
                }
                TextButton(
                    onClick = onNewVideo,
                    modifier = Modifier.testTag("robot_new_video_button"),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = CoralPrimary)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Buat Baru", color = CoralPrimary)
                }
            }
        }
    }
}
