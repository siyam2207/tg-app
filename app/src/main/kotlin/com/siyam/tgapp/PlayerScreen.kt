package com.siyam.tgapp

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

private class TrackOpt(val label: String, val group: Tracks.Group, val index: Int, val selected: Boolean)

private fun trackOptions(player: Player, type: Int): List<TrackOpt> {
    val out = mutableListOf<TrackOpt>()
    var n = 1
    for (g in player.currentTracks.groups) {
        if (g.type != type) continue
        for (i in 0 until g.length) {
            if (!g.isTrackSupported(i)) continue
            val f = g.getTrackFormat(i)
            val label = listOfNotNull(f.label, f.language).joinToString(" · ").ifBlank { "Track $n" }
            out.add(TrackOpt(label, g, i, g.isTrackSelected(i)))
            n++
        }
    }
    return out
}

private fun findActivity(ctx: Context): Activity? {
    var c = ctx
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

private fun posKey(v: VideoItem) = "pos_${v.chatId}_${v.messageId}"

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(repo: TdRepo, queue: List<VideoItem>, startIndex: Int, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("tgapp", 0) }
    val activity = remember(ctx) { findActivity(ctx) }

    var index by remember { mutableIntStateOf(startIndex.coerceIn(0, queue.lastIndex)) }
    val item = queue[index]

    val exo: ExoPlayer = remember { ExoPlayer.Builder(ctx).build() }
    val currentItem by rememberUpdatedState(item)

    fun savePosition(v: VideoItem) {
        val pos = exo.currentPosition
        val dur = exo.duration
        val edit = prefs.edit()
        if (pos > 5_000 && (dur <= 0 || pos < dur - 30_000)) edit.putLong(posKey(v), pos) else edit.remove(posKey(v))
        edit.apply()
    }

    fun dropCache(v: VideoItem) {
        if (!prefs.getBoolean("keep_cache", false)) repo.deleteFile(v.fileId)
    }

    // ---- state ---------------------------------------------------------
    var isPlaying by remember { mutableStateOf(true) }
    var positionMs by remember { mutableFloatStateOf(0f) }
    var durationMs by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var fastHold by remember { mutableStateOf(false) }
    var holdSpeed by remember { mutableFloatStateOf(2f) }
    var showControls by remember { mutableStateOf(true) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var landscape by remember { mutableStateOf(true) }
    var dialog by remember { mutableStateOf<Int?>(null) }
    var tracksVersion by remember { mutableIntStateOf(0) }
    var seekHint by remember { mutableStateOf<String?>(null) }

    BackHandler {
        savePosition(currentItem)
        onClose()
    }

    // ---- window: orientation + immersive ---------------------------------
    DisposableEffect(landscape) {
        activity?.requestedOrientation =
            if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onDispose { }
    }
    DisposableEffect(Unit) {
        val window = activity?.window
        val ctrl = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        ctrl?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOWS_TRANSIENT_BARS_BY_SWIPE
        ctrl?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            ctrl?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // ---- load media whenever the episode changes --------------------------
    LaunchedEffect(index) {
        val v = queue[index]
        val src = ProgressiveMediaSource.Factory(TdDataSource.Factory(repo))
            .createMediaSource(MediaItem.fromUri(Uri.parse("td:///${v.fileId}?size=${v.size}")))
        val saved = prefs.getLong(posKey(v), 0L)
        exo.setMediaSource(src, saved)
        exo.playbackParameters = PlaybackParameters(speed)
        exo.prepare()
        exo.playWhenReady = true
        playerError = null
    }

    DisposableEffect(exo) {
        val l = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onTracksChanged(tracks: Tracks) { tracksVersion++ }
            override fun onPlayerError(error: PlaybackException) {
                playerError = error.cause?.message ?: error.message
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) {
                    val finished = currentItem
                    prefs.edit().remove(posKey(finished)).apply()
                    dropCache(finished)
                    if (index < queue.lastIndex) index++ else onClose()
                }
            }
        }
        exo.addListener(l)
        onDispose {
            exo.removeListener(l)
            savePosition(currentItem)
            exo.release()
            dropCache(currentItem)
        }
    }

    // progress + periodic position save
    LaunchedEffect(exo) {
        var ticks = 0
        while (true) {
            if (!dragging) {
                positionMs = exo.currentPosition.toFloat()
                durationMs = exo.duration.coerceAtLeast(0L).toFloat()
            }
            if (++ticks % 10 == 0) savePosition(currentItem)
            delay(500)
        }
    }

    LaunchedEffect(seekHint) {
        if (seekHint != null) {
            delay(700)
            seekHint = null
        }
    }

    fun seekBy(ms: Long) {
        val target = (exo.currentPosition + ms).coerceAtLeast(0L)
        exo.seekTo(if (exo.duration > 0) target.coerceAtMost(exo.duration) else target)
        seekHint = (if (ms > 0) "+" else "−") + (kotlin.math.abs(ms) / 1000) + "s"
    }

    fun setSpeed(s: Float) {
        speed = s
        exo.playbackParameters = PlaybackParameters(s)
    }

    // ---- UI -------------------------------------------------------------
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c ->
                PlayerView(c).apply {
                    this.player = exo
                    useController = false
                    keepScreenOn = true
                }
            },
            update = { it.resizeMode = resizeMode },
        )

        // Gesture layer
        Box(
            Modifier
                .fillMaxSize()
                .padding(
                    top = if (showControls) 56.dp else 0.dp,
                    bottom = if (showControls) 150.dp else 0.dp,
                )
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { showControls = !showControls },
                        onDoubleTap = { o ->
                            if (o.x < size.width / 2f) seekBy(-10_000) else seekBy(10_000)
                        },
                    )
                }
                .pointerInput(Unit) {
                    // Press-and-hold = 2x; keep holding and drag up/down to speed up or slow down.
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val released = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            waitForUpOrCancellation()
                        }
                        if (released == null) {
                            holdSpeed = 2f
                            fastHold = true
                            exo.playbackParameters = PlaybackParameters(2f)
                            val stepPx = 56.dp.toPx()
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                val steps = ((down.position.y - ch.position.y) / stepPx).toInt()
                                val s = (2f + steps * 0.25f).coerceIn(0.25f, 4f)
                                if (s != holdSpeed) {
                                    holdSpeed = s
                                    exo.playbackParameters = PlaybackParameters(s)
                                }
                                ch.consume()
                            }
                            fastHold = false
                            exo.playbackParameters = PlaybackParameters(speed)
                        }
                    }
                },
        )

        if (fastHold) {
            Text(
                "${holdSpeed}x   ▲ faster · ▼ slower",
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 24.dp)
                    .background(Color(0x99000000))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        seekHint?.let {
            Text(
                it,
                color = Color.White,
                modifier = Modifier.align(Alignment.Center).background(Color(0x99000000)).padding(12.dp),
            )
        }
        playerError?.let {
            Text(it, color = Color.Red, modifier = Modifier.align(Alignment.Center).padding(24.dp))
        }

        if (showControls) {
            // top bar
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(Color(0x99000000))
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { savePosition(currentItem); onClose() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
                }
                Text(item.title, color = Color.White, maxLines = 1, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    resizeMode = when (resizeMode) {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                }) {
                    Text(
                        when (resizeMode) {
                            AspectRatioFrameLayout.RESIZE_MODE_FIT -> "Fit"
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Zoom"
                            else -> "Stretch"
                        },
                        color = Color.White,
                    )
                }
                TextButton(onClick = { landscape = !landscape }) { Text("Rotate", color = Color.White) }
            }

            // bottom controls
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color(0x99000000))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(formatDuration((positionMs / 1000).toInt()).ifBlank { "0:00" }, color = Color.White)
                    Slider(
                        value = positionMs,
                        valueRange = 0f..maxOf(durationMs, 1f),
                        onValueChange = { dragging = true; positionMs = it },
                        onValueChangeFinished = { exo.seekTo(positionMs.toLong()); dragging = false },
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    )
                    Text(formatDuration((durationMs / 1000).toInt()).ifBlank { "0:00" }, color = Color.White)
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = { savePosition(item); if (index > 0) index-- },
                        enabled = index > 0,
                    ) { Text("Prev", color = Color.White) }
                    TextButton(onClick = { seekBy(-10_000) }) { Text("−10", color = Color.White) }
                    TextButton(onClick = { if (isPlaying) exo.pause() else exo.play() }) {
                        Text(if (isPlaying) "Pause" else "Play", color = Color.Yellow)
                    }
                    TextButton(onClick = { seekBy(10_000) }) { Text("+10", color = Color.White) }
                    TextButton(onClick = { seekBy(85_000) }) { Text("Skip 85s", color = Color.White) }
                    TextButton(
                        onClick = { savePosition(item); if (index < queue.lastIndex) index++ },
                        enabled = index < queue.lastIndex,
                    ) { Text("Next", color = Color.White) }
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (s in listOf(0.75f, 1f, 1.25f, 1.5f, 2f, 3f)) {
                        TextButton(onClick = { setSpeed(s) }) {
                            Text("${s}x", color = if (speed == s) Color.Yellow else Color.White)
                        }
                    }
                    TextButton(onClick = { dialog = C.TRACK_TYPE_AUDIO }) { Text("Audio", color = Color.White) }
                    TextButton(onClick = { dialog = C.TRACK_TYPE_TEXT }) { Text("Subtitles", color = Color.White) }
                }
            }
        }
    }

    // ---- audio / subtitle picker ------------------------------------------
    dialog?.let { type ->
        val opts = remember(type, tracksVersion) { trackOptions(exo, type) }
        AlertDialog(
            onDismissRequest = { dialog = null },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Close") } },
            title = { Text(if (type == C.TRACK_TYPE_AUDIO) "Audio track" else "Subtitles") },
            text = {
                Column {
                    if (type == C.TRACK_TYPE_TEXT) {
                        Text(
                            "Off",
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    exo.trackSelectionParameters = exo.trackSelectionParameters
                                        .buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
                                    dialog = null
                                }
                                .padding(vertical = 12.dp),
                        )
                    }
                    if (opts.isEmpty()) Text("No tracks in this video")
                    for (o in opts) {
                        Text(
                            (if (o.selected) "● " else "○ ") + o.label,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    exo.trackSelectionParameters = exo.trackSelectionParameters
                                        .buildUpon()
                                        .setTrackTypeDisabled(type, false)
                                        .setOverrideForType(TrackSelectionOverride(o.group.mediaTrackGroup, o.index))
                                        .build()
                                    dialog = null
                                }
                                .padding(vertical = 12.dp),
                        )
                    }
                }
            },
        )
    }
}
