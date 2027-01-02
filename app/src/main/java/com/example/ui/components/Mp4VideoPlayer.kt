package com.example.ui.components

import android.net.Uri
import android.util.Log
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.example.media.VideoMediaHelper
import com.example.model.formatDurationShort
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.CyanAi
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StatusError
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun InlineMp4Player(
    videoUri: Uri,
    mimeType: String = "video/mp4",
    autoStart: Boolean = true,
    height: Dp = 280.dp,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var isReady by remember(videoUri) { mutableStateOf(false) }
    var isPlaying by remember(videoUri) { mutableStateOf(autoStart) }
    var isMuted by remember(videoUri) { mutableStateOf(false) }
    var durationMs by remember(videoUri) { mutableLongStateOf(0L) }
    var positionMs by remember(videoUri) { mutableLongStateOf(0L) }
    var isScrubbing by remember(videoUri) { mutableStateOf(false) }
    var scrubFraction by remember(videoUri) { mutableFloatStateOf(0f) }
    var playbackError by remember(videoUri) { mutableStateOf<String?>(null) }
    var reloadKey by remember(videoUri) { mutableIntStateOf(0) }
    var videoAspect by remember(videoUri) { mutableFloatStateOf(0f) }

    val exoPlayer = remember(context, videoUri, reloadKey) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
            playWhenReady = autoStart
            volume = 1f
            setMediaItem(
                MediaItem.Builder()
                    .setUri(videoUri)
                    .setMimeType(mimeType)
                    .build()
            )
            prepare()
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_READY -> {
                        isReady = true
                        playbackError = null
                        val d = exoPlayer.duration
                        if (d > 0L) durationMs = d
                    }
                    Player.STATE_BUFFERING -> {
                        if (!isReady) playbackError = null
                    }
                    Player.STATE_ENDED -> {
                        isPlaying = false
                    }
                    else -> Unit
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoAspect = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e("InlineMp4Player", "ExoPlayer error code=${error.errorCodeName} uri=$videoUri", error)
                isReady = false
                isPlaying = false
                playbackError = "Video tidak dapat diputar (${error.errorCodeName}). Coba buka lewat Pemutar HP."
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            runCatching { exoPlayer.stop() }
            runCatching { exoPlayer.release() }
        }
    }

    LaunchedEffect(exoPlayer, isMuted) {
        exoPlayer.volume = if (isMuted) 0f else 1f
    }

    LaunchedEffect(exoPlayer, isReady, isScrubbing) {
        while (isReady) {
            if (!isScrubbing) {
                val dur = exoPlayer.duration
                if (dur > 0L) durationMs = dur
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            }
            delay(180L)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        if (playbackError == null) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable {
                        if (isReady) {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                val aspect = if (videoAspect > 0.05f) videoAspect else 0f
                val videoModifier = if (aspect > 0f && maxWidth > 0.dp && maxHeight > 0.dp) {
                    val containerAspect = maxWidth / maxHeight
                    if (containerAspect > aspect) {
                        Modifier
                            .height(maxHeight)
                            .width(maxHeight * aspect)
                    } else {
                        Modifier
                            .width(maxWidth)
                            .height(maxWidth / aspect)
                    }
                } else {
                    Modifier.fillMaxSize()
                }
                AndroidView(
                    modifier = videoModifier,
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            exoPlayer.setVideoTextureView(this)
                        }
                    },
                    update = { textureView ->
                        exoPlayer.setVideoTextureView(textureView)
                    },
                    onRelease = { textureView ->
                        runCatching { exoPlayer.clearVideoTextureView(textureView) }
                    },
                )

                if (isReady && !isPlaying) {
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .background(ObsidianBg.copy(alpha = 0.72f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(CyanAi.copy(alpha = 0.94f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Putar video",
                                tint = ObsidianBg,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                    }
                }
            }

            if (!isReady) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(
                        color = CyanAi,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(28.dp),
                    )
                    Text(
                        text = "Memuat video MP4…",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkSecondary,
                    )
                }
            } else {
                // Bottom playback control overlay
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))
                            )
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconButton(
                            onClick = {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            },
                            modifier = Modifier.testTag("inline_player_toggle_play"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(CyanAi.copy(alpha = 0.92f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Jeda" else "Putar",
                                    tint = ObsidianBg,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        val progress = if (isScrubbing) {
                            scrubFraction
                        } else if (durationMs > 0L) {
                            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        } else 0f

                        Slider(
                            value = progress,
                            onValueChange = { f ->
                                isScrubbing = true
                                scrubFraction = f
                            },
                            onValueChangeFinished = {
                                if (durationMs > 0L) {
                                    exoPlayer.seekTo((scrubFraction * durationMs).toLong())
                                }
                                isScrubbing = false
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = CyanAi,
                                activeTrackColor = CyanAi,
                                inactiveTrackColor = Color.White.copy(alpha = 0.3f),
                            ),
                            modifier = Modifier.weight(1f),
                        )

                        Text(
                            text = formatDurationShort(if (isScrubbing) (scrubFraction * durationMs).toLong() else positionMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = InkPrimary,
                        )

                        IconButton(
                            onClick = { isMuted = !isMuted },
                            modifier = Modifier.testTag("inline_player_toggle_mute"),
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                contentDescription = if (isMuted) "Aktifkan suara" else "Bisukan",
                                tint = InkPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = StatusError,
                    modifier = Modifier.size(30.dp),
                )
                Text(
                    text = playbackError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = InkPrimary,
                    textAlign = TextAlign.Center,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            playbackError = null
                            isReady = false
                            reloadKey++
                        },
                        border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanAi),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Ulangi")
                    }
                    OutlinedButton(
                        onClick = { VideoMediaHelper.openVideoExternal(context, videoUri, mimeType) },
                        border = BorderStroke(1.dp, CoralPrimary.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralPrimary),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Pemutar HP")
                    }
                }
            }
        }
    }
}

@Composable
fun Mp4PreviewDialog(
    videoUri: Uri,
    title: String = "Preview Hasil Video",
    mimeType: String = "video/mp4",
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianBg,
        title = { Text(title, color = InkPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                InlineMp4Player(
                    videoUri = videoUri,
                    mimeType = mimeType,
                    autoStart = true,
                    height = 340.dp,
                    modifier = Modifier.testTag("mp4_preview_dialog_player"),
                )
                OutlinedButton(
                    onClick = { VideoMediaHelper.openVideoExternal(context, videoUri, mimeType) },
                    border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanAi),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Buka di Galeri / Pemutar HP")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup", color = CoralPrimary, fontWeight = FontWeight.Bold)
            }
        },
    )
}
