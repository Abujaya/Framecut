package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.model.AiCutSuggestion
import com.example.model.CaptionCue
import com.example.model.formatDurationShort
import com.example.ui.theme.CaptionContainer
import com.example.ui.theme.CaptionViolet
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.CyanAi
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun InteractiveTimeline(
    durationMs: Long,
    trimStartMs: Long,
    trimEndMs: Long,
    playheadMs: Long,
    isMuted: Boolean,
    filmstripFrames: List<Bitmap>,
    captions: List<CaptionCue>,
    aiCuts: List<AiCutSuggestion>,
    onSeek: (Long) -> Unit,
    onTrimChange: (Long, Long) -> Unit,
    onCutMarkerTap: (AiCutSuggestion) -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeDuration = durationMs.coerceAtLeast(1_000L)
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val handleWidthDp = 16.dp
    val handleWidthPx = with(density) { handleWidthDp.toPx() }

    val currentSafeDuration by rememberUpdatedState(safeDuration)
    val currentTrimStartMs by rememberUpdatedState(trimStartMs)
    val currentTrimEndMs by rememberUpdatedState(trimEndMs)
    val currentOnSeek by rememberUpdatedState(onSeek)
    val currentOnTrimChange by rememberUpdatedState(onTrimChange)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ObsidianSurface)
            .border(width = 1.dp, color = ObsidianBorder, shape = RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth(),
        ) {
            val trackWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val currentTrackWidthPx by rememberUpdatedState(trackWidthPx)
            val startFrac = (trimStartMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
            val endFrac = (trimEndMs.toFloat() / safeDuration.toFloat()).coerceIn(startFrac, 1f)
            val playFrac = (playheadMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                // 1. Timecode ruler + AI cut marker pins
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val frac = (offset.x / currentTrackWidthPx).coerceIn(0f, 1f)
                                currentOnSeek((frac * currentSafeDuration).toLong())
                            }
                        },
                ) {
                    val tickCount = 5
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.Center),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        for (i in 0..tickCount) {
                            val ms = (safeDuration * i) / tickCount
                            Text(
                                text = formatDurationShort(ms),
                                style = MaterialTheme.typography.labelSmall,
                                color = InkMuted,
                            )
                        }
                    }

                    // AI cut pins
                    aiCuts.forEach { cut ->
                        val frac = (cut.startMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 0.94f)
                        val xPx = (frac * trackWidthPx).roundToInt()
                        Box(
                            modifier = Modifier
                                .offset { IntOffset((xPx - 14).coerceAtLeast(0), 1) }
                                .minimumInteractiveComponentSize()
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(CyanAi.copy(alpha = 0.25f))
                                .clickable { onCutMarkerTap(cut) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = cut.label,
                                tint = CyanAi,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }

                // 2. Video filmstrip track with trim brackets & playhead
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(ObsidianBg)
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val frac = (offset.x / currentTrackWidthPx).coerceIn(0f, 1f)
                                currentOnSeek((frac * currentSafeDuration).toLong())
                            }
                        }
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                val frac = (change.position.x / currentTrackWidthPx).coerceIn(0f, 1f)
                                currentOnSeek((frac * currentSafeDuration).toLong())
                            }
                        },
                ) {
                    if (filmstripFrames.isNotEmpty()) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            filmstripFrames.forEach { bitmap ->
                                if (!bitmap.isRecycled) {
                                    Image(
                                        bitmap = bitmap.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                    )
                                }
                            }
                        }
                    } else {
                        // Stylized storyboard film strip bars when no local video is attached
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val segmentW = size.width / 12f
                            for (i in 0 until 12) {
                                val alpha = if (i % 2 == 0) 0.35f else 0.18f
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            CoralPrimary.copy(alpha = alpha),
                                            CyanAi.copy(alpha = alpha * 0.6f),
                                        )
                                    ),
                                    topLeft = Offset(i * segmentW + 2f, 4f),
                                    size = androidx.compose.ui.geometry.Size(
                                        (segmentW - 4f).coerceAtLeast(1f),
                                        size.height - 8f,
                                    ),
                                )
                            }
                        }
                    }

                    // Dimmed excluded regions outside trim range
                    if (startFrac > 0.005f) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(with(density) { (startFrac * trackWidthPx).toDp() })
                                .background(ObsidianBg.copy(alpha = 0.72f)),
                        )
                    }
                    if (endFrac < 0.995f) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight()
                                .width(with(density) { ((1f - endFrac) * trackWidthPx).toDp() })
                                .background(ObsidianBg.copy(alpha = 0.72f)),
                        )
                    }

                    // Active trim selection border
                    val selectionStartPx = (startFrac * trackWidthPx).roundToInt()
                    val selectionWidthDp = with(density) { ((endFrac - startFrac) * trackWidthPx).toDp() }
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(selectionStartPx, 0) }
                            .width(selectionWidthDp.coerceAtLeast(24.dp))
                            .fillMaxHeight()
                            .border(2.dp, CoralPrimary, RoundedCornerShape(6.dp)),
                    )

                    // Left draggable trim handle (16dp visual bar + 36dp touch target)
                    val touchHalfPx = with(density) { 10.dp.toPx() }.roundToInt()
                    Box(
                        modifier = Modifier
                            .offset { IntOffset((selectionStartPx - touchHalfPx).coerceAtLeast(0), 0) }
                            .width(36.dp)
                            .fillMaxHeight()
                            .pointerInput(Unit) {
                                var dragStartBaseMs = 0f
                                var dragFixedEndMs = 0L
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        dragStartBaseMs = currentTrimStartMs.toFloat()
                                        dragFixedEndMs = currentTrimEndMs
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                ) { change, dragAmount ->
                                    change.consume()
                                    val deltaMs = (dragAmount / currentTrackWidthPx) * currentSafeDuration
                                    dragStartBaseMs = (dragStartBaseMs + deltaMs)
                                        .coerceIn(0f, (dragFixedEndMs - 500L).coerceAtLeast(0L).toFloat())
                                    currentOnTrimChange(dragStartBaseMs.toLong(), dragFixedEndMs)
                                }
                            },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(if (selectionStartPx >= touchHalfPx) touchHalfPx else selectionStartPx, 0) }
                                .width(handleWidthDp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp))
                                .background(CoralPrimary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(20.dp)
                                    .clip(CircleShape)
                                    .background(ObsidianBg),
                            )
                        }
                    }

                    // Right draggable trim handle (16dp visual bar + 36dp touch target)
                    val rightHandleX = ((endFrac * trackWidthPx) - handleWidthPx).roundToInt().coerceAtLeast(0)
                    val rightTouchW = with(density) { 36.dp.toPx() }.roundToInt()
                    val rightTouchX = ((endFrac * trackWidthPx) - rightTouchW + touchHalfPx).roundToInt()
                        .coerceIn(0, (trackWidthPx.roundToInt() - rightTouchW).coerceAtLeast(0))
                    val rightVisualInTouchX = (rightHandleX - rightTouchX).coerceIn(0, (rightTouchW - handleWidthPx.roundToInt()).coerceAtLeast(0))
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(rightTouchX, 0) }
                            .width(36.dp)
                            .fillMaxHeight()
                            .pointerInput(Unit) {
                                var dragEndBaseMs = 0f
                                var dragFixedStartMs = 0L
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        dragEndBaseMs = currentTrimEndMs.toFloat()
                                        dragFixedStartMs = currentTrimStartMs
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                ) { change, dragAmount ->
                                    change.consume()
                                    val deltaMs = (dragAmount / currentTrackWidthPx) * currentSafeDuration
                                    dragEndBaseMs = (dragEndBaseMs + deltaMs)
                                        .coerceIn((dragFixedStartMs + 500L).toFloat(), currentSafeDuration.toFloat())
                                    currentOnTrimChange(dragFixedStartMs, dragEndBaseMs.toLong())
                                }
                            },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(rightVisualInTouchX, 0) }
                                .width(handleWidthDp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(topEnd = 6.dp, bottomEnd = 6.dp))
                                .background(CoralPrimary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(20.dp)
                                    .clip(CircleShape)
                                    .background(ObsidianBg),
                            )
                        }
                    }

                    // Playhead needle
                    val playX = (playFrac * trackWidthPx).roundToInt()
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(playX - 1, 0) }
                            .width(2.5.dp)
                            .fillMaxHeight()
                            .background(InkPrimary),
                    )
                }

                // 3. Captions track
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(ObsidianSurfaceHigh),
                ) {
                    if (captions.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ClosedCaption,
                                contentDescription = null,
                                tint = InkMuted,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "Caption track · Run AI Auto-Caption or add manually",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        captions.forEach { cue ->
                            val cStart = (cue.startMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 0.95f)
                            val cEnd = (cue.endMs.toFloat() / safeDuration.toFloat()).coerceIn(cStart + 0.04f, 1f)
                            val xPx = (cStart * trackWidthPx).roundToInt()
                            val widthDp = with(density) { ((cEnd - cStart) * trackWidthPx).toDp() }
                            Box(
                                modifier = Modifier
                                    .offset { IntOffset(xPx, 2) }
                                    .width(widthDp.coerceAtLeast(22.dp))
                                    .height(22.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (cue.highlight) CaptionViolet else CaptionContainer)
                                    .border(
                                        0.5.dp,
                                        CaptionViolet.copy(alpha = 0.8f),
                                        RoundedCornerShape(5.dp),
                                    )
                                    .clickable { onSeek(cue.startMs) }
                                    .padding(horizontal = 4.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(
                                    text = cue.text,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                // 4. Stylized audio waveform track
                val waveformSeed = remember(safeDuration, isMuted) {
                    List(48) { i ->
                        if (isMuted) 0.12f
                        else (0.28f + 0.65f * abs(sin(i * 0.52f + 0.8f)).toFloat() * (0.5f + 0.5f * abs(sin(i * 1.13f)).toFloat()))
                            .coerceIn(0.15f, 0.95f)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(ObsidianSurfaceHigh),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    ) {
                        val barCount = waveformSeed.size
                        val spacing = size.width / barCount
                        val barWidth = (spacing * 0.55f).coerceAtLeast(2f)
                        waveformSeed.forEachIndexed { idx, amp ->
                            val x = idx * spacing + spacing * 0.2f
                            val barH = size.height * amp
                            val y = (size.height - barH) / 2f
                            val insideTrim = (idx.toFloat() / barCount) in startFrac..endFrac
                            val barColor = when {
                                isMuted -> InkMuted.copy(alpha = 0.4f)
                                insideTrim -> CyanAi.copy(alpha = 0.72f)
                                else -> InkMuted.copy(alpha = 0.35f)
                            }
                            drawRoundRect(
                                color = barColor,
                                topLeft = Offset(x, y),
                                size = androidx.compose.ui.geometry.Size(barWidth, barH),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f, 2f),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = if (isMuted) InkMuted else InkSecondary,
                            modifier = Modifier.size(11.dp),
                        )
                        Text(
                            text = if (isMuted) "Muted" else "Original Audio",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isMuted) InkMuted else InkSecondary,
                        )
                    }
                }
            }
        }
    }
}
