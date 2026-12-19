package com.siyam.tgapp

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlin.math.abs
import kotlin.math.roundToInt

private val Accent = Color(0xFF2ECC71)
private val Scrim = Color(0x99000000)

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

private fun clockText(ms: Long): String = formatDuration((ms / 1000).toInt()).ifBlank { "0:00" }

/** Round play/pause button, drawn without needing the extended icon set. */
@Composable
private fun PlayPauseButton(playing: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(Scrim)
            .border(2.dp, Color.White, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (playing) {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.width(7.dp).height(26.dp).clip(RoundedCornerShape(2.dp)).background(Color.White))
                Box(Modifier.width(7.dp).height(26.dp).clip(RoundedCornerShape(2.dp)).background(Color.White))
            }
        } else {
            Icon(Icons.Filled.PlayArrow, "Play", tint = Color.White, modifier = Modifier.size(44.dp))
        }
    }
}

@Composable
private fun SideSeekButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(Scrim)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
}

/** The speed meter shown while holding and dragging: 0.1x - 4.0x in ten segments. */
@Composable
private fun SpeedPanel(speed: Float) {
    val filled = (((speed - 0.1f) / 3.9f) * 10f).let { kotlin.math.ceil(it.toDouble()).toInt() }.coerceIn(0, 10)
    Column(
        Modifier
            .background(Color(0xCC303030), RoundedCornerShape(12.dp))
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("%.1fX".format(speed), color = Accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("0.1X", color = Color.White, fontSize = 16.sp)
            Spacer(Modifier.width(10.dp))
            Row(Modifier.width(240.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (i in 0 until 10) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(6.dp)
                            .background(if (i < filled) Accent else Color(0xFF666666), RoundedCornerShape(2.dp)),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Text("4.0X", color = Color.White, fontSize = 16.sp)
        }
        Spacer(Modifier.height(6.dp))
        Text("▶▶ %.1fX speed playing".format(speed), color = Color.White, fontWeight = FontWeight.Bold)
    }
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(repo: TdRepo, queue: List<VideoItem>, startIndex: Int, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("tgapp", 0) }
    val activity = remember(ctx) { findActivity(ctx) }
    val audio = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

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
    var holdDragged by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var landscape by remember { mutableStateOf(true) }
    var dialog by remember { mutableStateOf<Int?>(null) }
    var tracksVersion by remember { mutableIntStateOf(0) }
    var hudText by remember { mutableStateOf<String?>(null) }
    var hudProgress by remember { mutableStateOf<Float?>(null) }
    var hudTick by remember { mutableIntStateOf(0) }

    fun showHud(text: String, progress: Float? = null) {
        hudText = text
        hudProgress = progress
        hudTick++
    }

    BackHandler {
        savePosition(currentItem)
        onClose()
    }

    // ---- window: orientation, immersive, brightness reset -------------------
    DisposableEffect(landscape) {
        activity?.requestedOrientation =
            if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onDispose { }
    }
    DisposableEffect(Unit) {
        val window = activity?.window
        val ctrl = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        ctrl?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ctrl?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            ctrl?.show(WindowInsetsCompat.Type.systemBars())
            window?.let {
                val lp = it.attributes
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                it.attributes = lp
            }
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

    // HUD (brightness / volume / seek hint) fades after a moment
    LaunchedEffect(hudTick) {
        if (hudText != null) {
            delay(900)
            hudText = null
            hudProgress = null
        }
    }

    fun seekBy(ms: Long) {
        val target = (exo.currentPosition + ms).coerceAtLeast(0L)
        exo.seekTo(if (exo.duration > 0) target.coerceAtMost(exo.duration) else target)
        showHud((if (ms > 0) "+" else "−") + (abs(ms) / 1000) + "s")
    }

    fun togglePlay() {
        if (exo.isPlaying) exo.pause() else exo.play()
    }

    fun setSpeed(s: Float) {
        speed = s
        exo.playbackParameters = PlaybackParameters(s)
    }

    fun currentBrightness(): Float {
        val w = activity?.window ?: return 0.5f
        val b = w.attributes.screenBrightness
        if (b >= 0f) return b
        return try {
            Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
        } catch (e: Exception) {
            0.5f
        }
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
                    bottom = if (showControls) 130.dp else 0.dp,
                )
                .pointerInput(Unit) {
                    // taps: single = show/hide controls; double = left -10s, centre play/pause, right +10s
                    detectTapGestures(
                        onTap = { showControls = !showControls },
                        onDoubleTap = { o ->
                            val third = size.width / 3f
                            when {
                                o.x < third -> seekBy(-10_000)
                                o.x > third * 2f -> seekBy(10_000)
                                else -> togglePlay()
                            }
                        },
                    )
                }
                .pointerInput(Unit) {
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var slop: PointerInputChange? = null
                        var over = Offset.Zero
                        var finishedEarly = false
                        withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            slop = awaitTouchSlopOrCancellation(down.id) { change, overSlop ->
                                over = overSlop
                                change.consume()
                            }
                            finishedEarly = true
                        }

                        if (!finishedEarly) {
                            // ---- press and hold: 2x, drag up/down to change speed ----
                            holdSpeed = 2f
                            holdDragged = false
                            fastHold = true
                            exo.playbackParameters = PlaybackParameters(2f)
                            val unit = 120.dp.toPx()
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                val dy = down.position.y - ch.position.y
                                val s = (((2f + dy / unit) * 10f).roundToInt() / 10f).coerceIn(0.1f, 4.0f)
                                if (abs(dy) > 12.dp.toPx()) holdDragged = true
                                if (s != holdSpeed) {
                                    holdSpeed = s
                                    exo.playbackParameters = PlaybackParameters(s)
                                }
                                ch.consume()
                            }
                            fastHold = false
                            holdDragged = false
                            exo.playbackParameters = PlaybackParameters(speed)
                        } else if (slop != null) {
                            val horizontal = abs(over.x) > abs(over.y)
                            if (horizontal) {
                                // ---- horizontal drag: scrub ----
                                val startPos = exo.currentPosition
                                val dur = exo.duration.coerceAtLeast(0L)
                                var dx = over.x
                                fun preview() {
                                    val delta = (dx / w * 90_000f).toLong()
                                    val target = (startPos + delta).coerceIn(0L, if (dur > 0) dur else Long.MAX_VALUE)
                                    val sign = if (delta >= 0) "+" else "−"
                                    showHud("${clockText(target)} / ${clockText(dur)}  ($sign${abs(delta) / 1000}s)")
                                }
                                preview()
                                drag(down.id) { change ->
                                    dx += change.positionChange().x
                                    preview()
                                    change.consume()
                                }
                                val delta = (dx / w * 90_000f).toLong()
                                val target = (startPos + delta).coerceIn(0L, if (dur > 0) dur else Long.MAX_VALUE)
                                exo.seekTo(target)
                            } else if (down.position.x < w / 2f) {
                                // ---- left side, vertical drag: brightness ----
                                var b = currentBrightness()
                                fun apply(delta: Float) {
                                    b = (b + delta).coerceIn(0.01f, 1f)
                                    activity?.window?.let {
                                        val lp = it.attributes
                                        lp.screenBrightness = b
                                        it.attributes = lp
                                    }
                                    showHud("Brightness ${(b * 100).roundToInt()}%", b)
                                }
                                apply(-over.y / (h * 0.8f))
                                drag(down.id) { change ->
                                    apply(-change.positionChange().y / (h * 0.8f))
                                    change.consume()
                                }
                            } else {
                                // ---- right side, vertical drag: volume ----
                                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                var v = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                                fun apply(delta: Float) {
                                    v = (v + delta * max).coerceIn(0f, max.toFloat())
                                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, v.roundToInt(), 0)
                                    showHud("Volume ${(v / max * 100).roundToInt()}%", v / max)
                                }
                                apply(-over.y / (h * 0.8f))
                                drag(down.id) { change ->
                                    apply(-change.positionChange().y / (h * 0.8f))
                                    change.consume()
                                }
                            }
                        }
                    }
                },
        )

        // speed overlay while holding
        if (fastHold) {
            Box(Modifier.align(Alignment.TopCenter).padding(top = 20.dp)) {
                if (holdDragged) {
                    SpeedPanel(holdSpeed)
                } else {
                    Text(
                        "▶▶ %.1fX".format(holdSpeed),
                        color = Accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        modifier = Modifier
                            .background(Color(0xCC303030), RoundedCornerShape(10.dp))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }

        // brightness / volume / seek hint
        hudText?.let { text ->
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 72.dp)
                    .background(Color(0xCC303030), RoundedCornerShape(10.dp))
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(text, color = Color.White, fontWeight = FontWeight.Bold)
                hudProgress?.let {
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { it },
                        modifier = Modifier.width(140.dp),
                        color = Accent,
                        trackColor = Color(0xFF666666),
                    )
                }
            }
        }

        playerError?.let {
            Text(it, color = Color.Red, modifier = Modifier.align(Alignment.Center).padding(24.dp))
        }

        if (showControls) {
            // centre: -10 | play/pause | +10
            Row(
                Modifier.align(Alignment.Center),
                horizontalArrangement = Arrangement.spacedBy(28.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SideSeekButton("−10") { seekBy(-10_000) }
                PlayPauseButton(isPlaying) { togglePlay() }
                SideSeekButton("+10") { seekBy(10_000) }
            }

            // top bar
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(Scrim)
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
                    .background(Scrim)
                    .padding(horizontal = 12.dp, vertical = 2.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(clockText(positionMs.toLong()), color = Color.White, fontSize = 13.sp)
                    Slider(
                        value = positionMs,
                        valueRange = 0f..maxOf(durationMs, 1f),
                        onValueChange = { dragging = true; positionMs = it },
                        onValueChangeFinished = { exo.seekTo(positionMs.toLong()); dragging = false },
                        colors = SliderDefaults.colors(
                            thumbColor = Accent,
                            activeTrackColor = Accent,
                            inactiveTrackColor = Color(0x55FFFFFF),
                        ),
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    )
                    Text(clockText(durationMs.toLong()), color = Color.White, fontSize = 13.sp)
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = { savePosition(item); if (index > 0) index-- },
                        enabled = index > 0,
                    ) { Text("Prev", color = Color.White) }
                    TextButton(
                        onClick = { savePosition(item); if (index < queue.lastIndex) index++ },
                        enabled = index < queue.lastIndex,
                    ) { Text("Next", color = Color.White) }
                    TextButton(onClick = { seekBy(85_000) }) { Text("Skip 85s", color = Color.White) }
                    for (s in listOf(0.75f, 1f, 1.25f, 1.5f, 2f)) {
                        TextButton(onClick = { setSpeed(s) }) {
                            Text("${s}x", color = if (speed == s) Accent else Color.White)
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
