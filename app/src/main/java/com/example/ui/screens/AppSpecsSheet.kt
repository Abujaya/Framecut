package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.media.DeviceReadinessTier
import com.example.media.DeviceSpecsHelper
import com.example.media.DeviceVideoSpecs
import com.example.ui.components.TimecodePill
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
import com.example.ui.theme.StatusSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSpecsBottomSheet(
    renderedVideoCount: Int = 0,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var specs by remember { mutableStateOf<DeviceVideoSpecs?>(null) }
    var lastClearedMsg by remember { mutableStateOf<String?>(null) }
    var isCleaning by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        specs = withContext(Dispatchers.IO) { DeviceSpecsHelper.inspect(context) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Spec & Performa APK",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = InkPrimary,
                    )
                    Text(
                        text = "Pemeriksaan perangkat nyata & arsitektur FrameCut",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                    )
                }
                TimecodePill(text = "0 WATERMARK", accent = StatusSuccess)
            }

            val currentSpecs = specs
            if (currentSpecs != null) {
                val tierColor = when (currentSpecs.readinessTier) {
                    DeviceReadinessTier.OPTIMAL -> StatusSuccess
                    DeviceReadinessTier.READY_HD -> CyanAi
                    DeviceReadinessTier.LIGHT_MODE -> CoralPrimary
                }

                // Readiness Hero Card
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = tierColor.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, tierColor.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Speed, contentDescription = null, tint = tierColor, modifier = Modifier.size(20.dp))
                            Text(
                                text = "Status HP: ${currentSpecs.readinessTier.label}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = tierColor,
                            )
                        }
                        Text(
                            text = currentSpecs.readinessTier.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = InkPrimary,
                        )
                        Text(
                            text = "${currentSpecs.deviceModel} · ${currentSpecs.androidVersionLabel} (API ${currentSpecs.apiLevel})",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary,
                        )
                    }
                }

                // Hardware Metrics Grid
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Spesifikasi Perangkat Saat Ini",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = InkPrimary,
                        )
                        SpecMetricRow(
                            icon = Icons.Rounded.Memory,
                            label = "RAM & Arsitektur CPU",
                            value = "${DeviceSpecsHelper.formatStorageBytes(currentSpecs.totalRamBytes)} · ${currentSpecs.primaryAbi}",
                            accent = if (currentSpecs.is64Bit) StatusSuccess else CoralPrimary,
                        )
                        SpecMetricRow(
                            icon = Icons.Rounded.Storage,
                            label = "Ruang Kosong Perangkat",
                            value = DeviceSpecsHelper.formatStorageBytes(currentSpecs.freeStorageBytes),
                            accent = CyanAi,
                        )
                        SpecMetricRow(
                            icon = Icons.Rounded.CheckCircle,
                            label = "Encoder H.264 (AVC) / HEVC",
                            value = "AVC: ${if (currentSpecs.hasHardwareAvcEncoder) "HW" else "SW"} · HEVC: ${if (currentSpecs.hasHardwareHevcEncoder) "HW" else "SW"}",
                            accent = if (currentSpecs.hasHardwareAvcEncoder) StatusSuccess else CoralPrimary,
                        )
                        SpecMetricRow(
                            icon = Icons.Rounded.Shield,
                            label = "Grafis WebGL / OpenGL ES",
                            value = "OpenGL ES ${currentSpecs.glEsVersion}",
                            accent = CyanAi,
                        )
                    }
                }

                // Safe Cache Manager Card
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = "Kelola Cache Sementara",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = InkPrimary,
                                )
                                Text(
                                    text = "Cache: ${DeviceSpecsHelper.formatStorageBytes(currentSpecs.tempCacheBytes)} · $renderedVideoCount Video MP4 (${DeviceSpecsHelper.formatStorageBytes(currentSpecs.savedMediaBytes)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkSecondary,
                                )
                            }
                        }
                        if (lastClearedMsg != null) {
                            Text(
                                text = lastClearedMsg.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusSuccess,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                if (isCleaning) return@OutlinedButton
                                isCleaning = true
                                scope.launch {
                                    val freed = withContext(Dispatchers.IO) {
                                        DeviceSpecsHelper.clearTemporaryCache(context)
                                    }
                                    val refreshed = withContext(Dispatchers.IO) {
                                        DeviceSpecsHelper.inspect(context)
                                    }
                                    specs = refreshed
                                    lastClearedMsg = "Berhasil membersihkan ${DeviceSpecsHelper.formatStorageBytes(freed)} cache sementara (video MP4 & proyek tetap aman)."
                                    isCleaning = false
                                }
                            },
                            enabled = !isCleaning,
                            border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanAi),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("clear_temp_cache_button"),
                        ) {
                            Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = if (isCleaning) "Membersihkan…" else "Bersihkan Cache Sementara",
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            // Internal APK Architecture Summary (truthful)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Arsitektur Resmi FrameCut v${specs?.appVersion ?: "1.0"}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = CyanAi,
                    )
                    ArchLine("SDK Target", "minSdk 24 (Android 7+) · targetSdk 37")
                    ArchLine("Mesin Video", "Media3 Transformer 1.6.1 + Hardware MediaCodec (MP4)")
                    ArchLine("Mesin AI", "Firebase AI Logic (Gemini) + Auto-Produce 10/10")
                    ArchLine("Animasi 2D/3D", "Procedural Studio HD + Three.js WebGL 60 FPS")
                    ArchLine("Audio Gratis", "Device TTS Bahasa + SFX Synthesizer + Auto-Ducking")
                    ArchLine("Privasi & Izin", "Zero-Permission Photo Picker (hanya izin INTERNET)")
                }
            }

            // Benchmark Comparison Card (matching user's pasted APK guide)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Perbandingan Standar APK Edit Video AI",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = InkPrimary,
                    )
                    ComparisonHeaderRow()
                    HorizontalDivider(color = ObsidianBorder)
                    ComparisonRow("FrameCut", "4–6 GB", "Auto 1-Prompt + 3D", "Gratis 0 WM", highlight = true)
                    ComparisonRow("CapCut", "6 GB+", "Auto Caption/Cut", "Sebagian Pro")
                    ComparisonRow("Node Video", "6–8 GB+", "Optical Flow/3D", "Kurva rumit")
                    ComparisonRow("Alight Motion", "8 GB+", "Keyframe/Tracking", "Berat di GPU")
                    ComparisonRow("InShot/YouCut", "3–4 GB", "Ringan Dasar", "AI terbatas")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Tutup", color = CoralPrimary, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SpecMetricRow(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = InkSecondary)
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = InkPrimary,
            )
        }
    }
}

@Composable
private fun ArchLine(key: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = key,
            style = MaterialTheme.typography.labelSmall,
            color = InkMuted,
            modifier = Modifier.weight(0.36f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = InkPrimary,
            modifier = Modifier.weight(0.64f),
        )
    }
}

@Composable
private fun ComparisonHeaderRow() {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text("APK", style = MaterialTheme.typography.labelSmall, color = InkMuted, modifier = Modifier.weight(1.1f))
        Text("RAM", style = MaterialTheme.typography.labelSmall, color = InkMuted, modifier = Modifier.weight(0.75f))
        Text("AI / Fitur", style = MaterialTheme.typography.labelSmall, color = InkMuted, modifier = Modifier.weight(1.2f))
        Text("Catatan", style = MaterialTheme.typography.labelSmall, color = InkMuted, modifier = Modifier.weight(0.95f))
    }
}

@Composable
private fun ComparisonRow(
    name: String,
    ram: String,
    feature: String,
    note: String,
    highlight: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (highlight) CyanContainer.copy(alpha = 0.5f) else Color.Transparent)
            .padding(horizontal = if (highlight) 6.dp else 0.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium),
            color = if (highlight) CyanAi else InkPrimary,
            modifier = Modifier.weight(1.1f),
        )
        Text(ram, style = MaterialTheme.typography.labelSmall, color = InkSecondary, modifier = Modifier.weight(0.75f))
        Text(feature, style = MaterialTheme.typography.labelSmall, color = InkPrimary, modifier = Modifier.weight(1.2f))
        Text(
            text = note,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal),
            color = if (highlight) StatusSuccess else InkSecondary,
            modifier = Modifier.weight(0.95f),
        )
    }
}
