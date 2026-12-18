package com.siyam.tgapp

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(repo: TdRepo, item: VideoItem, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val player = remember {
        val source = ProgressiveMediaSource.Factory(TdDataSource.Factory(repo))
            .createMediaSource(MediaItem.fromUri(Uri.parse("td:///${item.fileId}?size=${item.size}")))
        ExoPlayer.Builder(ctx).build().apply {
            setMediaSource(source)
            prepare()
            playWhenReady = true
        }
    }
    val exo: ExoPlayer = player
    DisposableEffect(Unit) { onDispose { exo.release() } }
    BackHandler(onBack = onClose)

    var isPlaying by remember { mutableStateOf(true) }
    var positionMs by remember { mutableFloatStateOf(0f) }
    var durationMs by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var fastHold by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }
    var playerError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                playerError = error.cause?.message ?: error.message
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }

    LaunchedEffect(player) {
        while (true) {
            if (!dragging) {
                positionMs = player.currentPosition.toFloat()
                durationMs = player.duration.coerceAtLeast(0L).toFloat()
            }
            delay(500)
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c -> PlayerView(c).apply { this.player = exo; useController = false } },
        )

        // Gesture layer: tap toggles controls, press-and-hold = temporary 2x speed.
        Box(
            Modifier
                .fillMaxSize()
                .padding(bottom = 140.dp)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { showControls = !showControls },
                        onPress = {
                            val job = scope.launch {
                                delay(350)
                                player.playbackParameters = PlaybackParameters(2f)
                                fastHold = true
                            }
                            tryAwaitRelease()
                            job.cancel()
                            if (fastHold) {
                                fastHold = false
                                player.playbackParameters = PlaybackParameters(speed)
                            }
                        },
                    )
                },
        )

        if (fastHold) {
            Text("2x ▶▶", color = Color.White, modifier = Modifier.align(Alignment.TopCenter).padding(top = 32.dp))
        }
        playerError?.let {
            Text(it, color = Color.Red, modifier = Modifier.align(Alignment.Center).padding(24.dp))
        }

        if (showControls) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color(0xAA000000))
                    .padding(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
                    }
                    Text(item.title, color = Color.White, maxLines = 1)
                }
                Slider(
                    value = positionMs,
                    valueRange = 0f..maxOf(durationMs, 1f),
                    onValueChange = { dragging = true; positionMs = it },
                    onValueChangeFinished = { player.seekTo(positionMs.toLong()); dragging = false },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { if (isPlaying) player.pause() else player.play() }) {
                        Text(if (isPlaying) "Pause" else "Play")
                    }
                    Text(
                        "  ${formatDuration((positionMs / 1000).toInt())} / ${formatDuration((durationMs / 1000).toInt())}",
                        color = Color.White,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    for (s in listOf(1f, 1.25f, 1.5f, 2f)) {
                        TextButton(onClick = {
                            speed = s
                            player.playbackParameters = PlaybackParameters(s)
                        }) { Text("${s}x", color = if (speed == s) Color.Yellow else Color.White) }
                    }
                }
            }
        }
    }
}
