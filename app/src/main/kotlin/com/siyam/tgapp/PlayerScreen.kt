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
import androidx.annotation.DrawableRes
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import kotlin.math.ceil
import kotlin.math.roundToInt

private val Accent = Color(0xFF7AAEFF)
private val Panel = Color(0xDD14161A)
private val Glass = Color(0x40FFFFFF)
private val GlassBorder = Color(0x33FFFFFF)

private const val DIALOG_SPEED = -1
private const val DIALOG_QUALITY = -2

/** Speeds you can pick by holding and dragging left/right. Holding starts at 2x. */
private val SPEED_STOPS = listOf(0.25f, 0.5f, 1f, 1.5f, 2f, 2.5f, 3f, 3.5f, 4f)
private const val HOLD_START_INDEX = 4

private fun speedLabel(s: Float): String = java.text.DecimalFormat("0.0#").format(s.toDouble())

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

@Composable
private fun Ic(@DrawableRes id: Int, size: Dp = 24.dp, tint: Color = Color.White, modifier: Modifier = Modifier) {
    Icon(painterResource(id), null, modifier.size(size), tint)
}

@Composable
private fun IconBtn(@DrawableRes id: Int, enabled: Boolean = true, size: Dp = 24.dp, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) {
        Ic(id, size, Color.White, Modifier.alpha(if (enabled) 1f else 0.35f))
    }
}

@Composable
private fun Pill(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(Glass)
            .border(1.dp, GlassBorder, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) { Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
}

/** The speed meter shown while holding and dragging: one segment per speed stop. */
@Composable
private fun SpeedPanel(speed: Float) {
    val filled = SPEED_STOPS.indexOfFirst { it >= speed }.let { if (it < 0) SPEED_STOPS.size else it + 1 }
    Column(
        Modifier
            .background(Panel, RoundedCornerShape(12.dp))
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("${speedLabel(speed)}X", color = Accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("0.25X", color = Color.White, fontSize = 14.sp)
            Spacer(Modifier.width(10.dp))
            Row(Modifier.width(240.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (i in SPEED_STOPS.indices) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(6.dp)
                            .background(if (i < filled) Accent else Color(0xFF5F6368), RoundedCornerShape(2.dp)),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Text("4.0X", color = Color.White, fontSize = 14.sp)
        }
        Spacer(Modifier.height(6.dp))
        Text("◀ slower   ${speedLabel(speed)}X speed playing   faster ▶", color = Color.White, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(UnstableApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(repo: TdRepo, queue: List<VideoItem>, startIndex: Int, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("tgapp", 0) }
    val activity = remember(ctx) { findActivity(ctx) }
    val seekMs = remember { prefs.getInt("pl_seek", 10) * 1000 }
    val skipSec = remember { prefs.getInt("pl_skip", 85) }
    val swipeMs = remember { prefs.getInt("pl_swipe", 90) * 1000f }
    val hideMs = remember { prefs.getInt("pl_hide", 4) * 1000L }
    val autoNext = remember { prefs.getBoolean("pl_autonext", true) }
    val resumeOn = remember { prefs.getBoolean("pl_resume", true) }
    val holdStart = remember { SPEED_STOPS.indexOf(prefs.getFloat("pl_hold", 2f)).let { if (it < 0) HOLD_START_INDEX else it } }
    val audio = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    var index by remember { mutableIntStateOf(startIndex.coerceIn(0, queue.lastIndex)) }
    val item = queue[index]
    // 0 = highest; remembered for the next video
    var wantedQuality by remember { mutableIntStateOf(prefs.getInt("pl_quality", 0)) }
    var switchAt by remember { mutableStateOf<Long?>(null) }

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
        if (prefs.getBoolean("keep_cache", false)) return
        repo.deleteFile(v.fileId)
        for (copy in v.variants) repo.deleteFile(copy.fileId)
    }

    // ---- state ---------------------------------------------------------
    var isPlaying by remember { mutableStateOf(true) }
    var positionMs by remember { mutableFloatStateOf(0f) }
    var durationMs by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var showRemaining by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(prefs.getFloat("pl_speed", 1f)) }
    var fastHold by remember { mutableStateOf(false) }
    var holdSpeed by remember { mutableFloatStateOf(2f) }
    var holdDragged by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var lockHint by remember { mutableStateOf(false) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var landscape by remember { mutableStateOf(true) }
    var dialog by remember { mutableStateOf<Int?>(null) }
    var tracksVersion by remember { mutableIntStateOf(0) }
    var hudText by remember { mutableStateOf<String?>(null) }
    var hudProgress by remember { mutableStateOf<Float?>(null) }
    var hudTick by remember { mutableIntStateOf(0) }
    var sideHud by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var sideTick by remember { mutableIntStateOf(0) }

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
    LaunchedEffect(index, wantedQuality) {
        val v = queue[index]
        val resumeAt = switchAt
        switchAt = null
        if (resumeAt == null) Stats.recordPlay(prefs, v)
        val file = v.variantFor(wantedQuality)
        val src = ProgressiveMediaSource.Factory(TdDataSource.Factory(repo))
            .createMediaSource(MediaItem.fromUri(Uri.parse("td:///${file.fileId}?size=${file.size}")))
        val saved = if (resumeOn) prefs.getLong(posKey(v), 0L) else 0L
        exo.setMediaSource(src, resumeAt ?: saved)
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
                    if (autoNext && index < queue.lastIndex) index++ else onClose()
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

    LaunchedEffect(hudTick) {
        if (hudText != null) {
            delay(900)
            hudText = null
            hudProgress = null
        }
    }
    LaunchedEffect(sideTick) {
        if (sideHud != null) {
            delay(700)
            sideHud = null
        }
    }
    // controls hide on their own while playing
    LaunchedEffect(showControls, isPlaying, dragging, dialog) {
        if (showControls && isPlaying && !dragging && dialog == null) {
            delay(hideMs)
            showControls = false
        }
    }
    LaunchedEffect(lockHint) {
        if (lockHint) {
            delay(2500)
            lockHint = false
        }
    }

    fun seekBy(ms: Long) {
        val target = (exo.currentPosition + ms).coerceAtLeast(0L)
        exo.seekTo(if (exo.duration > 0) target.coerceAtMost(exo.duration) else target)
        sideHud = (if (ms > 0) 1 else -1) to "${abs(ms) / 1000}"
        sideTick++
    }

    fun togglePlay() {
        if (exo.isPlaying) exo.pause() else exo.play()
    }

    fun setSpeed(s: Float) {
        speed = s
        exo.playbackParameters = PlaybackParameters(s)
    }

    fun goPrev() { savePosition(currentItem); if (index > 0) index-- }
    fun goNext() { savePosition(currentItem); if (index < queue.lastIndex) index++ }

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

        // dim the picture while controls are visible
        if (showControls && !locked) {
            Box(Modifier.fillMaxSize().background(Color(0x66000000)))
        }

        // Gesture layer
        Box(
            Modifier
                .fillMaxSize()
                .padding(
                    top = if (showControls && !locked) 64.dp else 0.dp,
                    bottom = if (showControls && !locked) 110.dp else 0.dp,
                )
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            if (locked) lockHint = !lockHint else showControls = !showControls
                        },
                        onDoubleTap = { o ->
                            if (!locked) {
                                val third = size.width / 3f
                                when {
                                    o.x < third -> seekBy(-seekMs.toLong())
                                    o.x > third * 2f -> seekBy(seekMs.toLong())
                                    else -> togglePlay()
                                }
                            }
                        },
                    )
                }
                .pointerInput(Unit) {
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (locked) return@awaitEachGesture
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
                            // press and hold: 2x; drag left/right to change speed
                            holdSpeed = SPEED_STOPS[holdStart]
                            holdDragged = false
                            fastHold = true
                            exo.playbackParameters = PlaybackParameters(SPEED_STOPS[holdStart])
                            val stepPx = 44.dp.toPx()
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                val dx = ch.position.x - down.position.x
                                val steps = (dx / stepPx).toInt()
                                val s = SPEED_STOPS[(holdStart + steps).coerceIn(0, SPEED_STOPS.lastIndex)]
                                if (abs(dx) > 12.dp.toPx()) holdDragged = true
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
                                val startPos = exo.currentPosition
                                val dur = exo.duration.coerceAtLeast(0L)
                                var dx = over.x
                                fun preview() {
                                    val delta = (dx / w * swipeMs).toLong()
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
                                val delta = (dx / w * swipeMs).toLong()
                                exo.seekTo((startPos + delta).coerceIn(0L, if (dur > 0) dur else Long.MAX_VALUE))
                            } else if (down.position.x < w / 2f) {
                                var b = currentBrightness()
                                fun adjust(delta: Float) {
                                    b = (b + delta).coerceIn(0.01f, 1f)
                                    activity?.window?.let {
                                        val lp = it.attributes
                                        lp.screenBrightness = b
                                        it.attributes = lp
                                    }
                                    showHud("Brightness ${(b * 100).roundToInt()}%", b)
                                }
                                adjust(-over.y / (h * 0.8f))
                                drag(down.id) { change ->
                                    adjust(-change.positionChange().y / (h * 0.8f))
                                    change.consume()
                                }
                            } else {
                                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                var v = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                                fun adjust(delta: Float) {
                                    v = (v + delta * max).coerceIn(0f, max.toFloat())
                                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, v.roundToInt(), 0)
                                    showHud("Volume ${(v / max * 100).roundToInt()}%", v / max)
                                }
                                adjust(-over.y / (h * 0.8f))
                                drag(down.id) { change ->
                                    adjust(-change.positionChange().y / (h * 0.8f))
                                    change.consume()
                                }
                            }
                        }
                    }
                },
        )

        // double-tap seek feedback on the left / right
        sideHud?.let { (side, text) ->
            Column(
                Modifier
                    .align(if (side < 0) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 56.dp)
                    .background(Panel, CircleShape)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(if (side < 0) "◀◀" else "▶▶", color = Color.White, fontSize = 18.sp)
                Text("$text sec", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // hold = speed
        if (fastHold) {
            Box(Modifier.align(Alignment.TopCenter).padding(top = 20.dp)) {
                if (holdDragged) {
                    SpeedPanel(holdSpeed)
                } else {
                    Text(
                        "▶▶ ${speedLabel(holdSpeed)}X",
                        color = Accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        modifier = Modifier
                            .background(Panel, RoundedCornerShape(10.dp))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }

        // brightness / volume / scrub hint
        hudText?.let { text ->
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 72.dp)
                    .background(Panel, RoundedCornerShape(10.dp))
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(text, color = Color.White, fontWeight = FontWeight.SemiBold)
                hudProgress?.let {
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { it },
                        modifier = Modifier.width(140.dp),
                        color = Accent,
                        trackColor = Color(0xFF5F6368),
                    )
                }
            }
        }

        playerError?.let {
            Text(it, color = Color.Red, modifier = Modifier.align(Alignment.Center).padding(24.dp))
        }

        // ---- locked: only an unlock button -----------------------------------
        if (locked) {
            if (lockHint) {
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 24.dp)
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(Panel)
                        .clickable { locked = false; lockHint = false; showControls = true },
                    contentAlignment = Alignment.Center,
                ) { Ic(R.drawable.ic_lock_open, 26.dp) }
            }
        }
        AnimatedVisibility(
            visible = !locked && showControls,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(220)),
        ) {
        Box(Modifier.fillMaxSize()) {
            // ---- top bar ------------------------------------------------------
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent)))
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { savePosition(currentItem); onClose() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        item.title,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        (if (queue.size > 1) "${index + 1}/${queue.size} · " else "") + item.series,
                        color = Color(0xB3FFFFFF),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconBtn(R.drawable.ic_audiotrack) { dialog = C.TRACK_TYPE_AUDIO }
                IconBtn(R.drawable.ic_subtitles) { dialog = C.TRACK_TYPE_TEXT }
            }

            // ---- centre: prev | play/pause | next ------------------------------
            Row(
                Modifier.align(Alignment.Center),
                horizontalArrangement = Arrangement.spacedBy(30.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(Glass)
                        .border(1.dp, GlassBorder, CircleShape)
                        .alpha(if (index > 0) 1f else 0.35f)
                        .clickable(enabled = index > 0) { goPrev() },
                    contentAlignment = Alignment.Center,
                ) { Ic(R.drawable.ic_skip_prev, 30.dp) }
                Box(
                    Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(Glass)
                        .border(1.5.dp, Color(0x66FFFFFF), CircleShape)
                        .clickable { togglePlay() },
                    contentAlignment = Alignment.Center,
                ) { Ic(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play, 48.dp) }
                Box(
                    Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(Glass)
                        .border(1.dp, GlassBorder, CircleShape)
                        .alpha(if (index < queue.lastIndex) 1f else 0.35f)
                        .clickable(enabled = index < queue.lastIndex) { goNext() },
                    contentAlignment = Alignment.Center,
                ) { Ic(R.drawable.ic_skip_next, 30.dp) }
            }

            // ---- bottom bar ----------------------------------------------------
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                    .padding(horizontal = 16.dp)
                    .padding(top = 8.dp, bottom = 4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(clockText(positionMs.toLong()), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
                    Text(
                        if (showRemaining) "-" + clockText((durationMs - positionMs).toLong().coerceAtLeast(0L))
                        else clockText(durationMs.toLong()),
                        color = Color.White,
                        fontSize = 13.sp,
                        modifier = Modifier.clickable { showRemaining = !showRemaining },
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBtn(R.drawable.ic_lock) { locked = true; lockHint = true }
                        IconBtn(R.drawable.ic_rotate) { landscape = !landscape }
                        IconBtn(R.drawable.ic_aspect) {
                            resizeMode = when (resizeMode) {
                                AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                            }
                            showHud(
                                when (resizeMode) {
                                    AspectRatioFrameLayout.RESIZE_MODE_FIT -> "Fit"
                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Zoom"
                                    else -> "Stretch"
                                },
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (item.variants.size > 1) {
                            Pill("${item.variantFor(wantedQuality).quality()}p") { dialog = DIALOG_QUALITY }
                        }
                        Pill("+$skipSec") { seekBy(skipSec * 1000L) }
                        Pill("${speedLabel(speed)}x") { dialog = DIALOG_SPEED }
                    }
                }
            }
        }
        }
    }

    // ---- dialogs ------------------------------------------------------------
    dialog?.let { type ->
        if (type == DIALOG_SPEED) {
            AlertDialog(
                onDismissRequest = { dialog = null },
                confirmButton = { TextButton(onClick = { dialog = null }) { Text("Close") } },
                title = { Text("Playback speed") },
                text = {
                    Column {
                        Text("${speedLabel(speed)}x", color = Accent, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Slider(
                            value = speed,
                            onValueChange = { setSpeed((it * 20f).roundToInt() / 20f) },
                            valueRange = 0.25f..4f,
                        )
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for (s in SPEED_STOPS) {
                                androidx.compose.material3.FilterChip(
                                    selected = speed == s,
                                    onClick = { setSpeed(s) },
                                    label = { Text("${speedLabel(s)}x") },
                                )
                            }
                        }
                    }
                },
            )
        } else if (type == DIALOG_QUALITY) {
            val playingNow = item.variantFor(wantedQuality).quality()
            AlertDialog(
                onDismissRequest = { dialog = null },
                confirmButton = { TextButton(onClick = { dialog = null }) { Text("Close") } },
                title = { Text("Quality") },
                text = {
                    Column {
                        for (copy in item.variants) {
                            val q = copy.quality()
                            Text(
                                (if (q == playingNow) "● " else "○ ") + "${q}p · %.0f MB".format(copy.size / 1048576.0),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        // picking the best one means "always highest"
                                        val next = if (copy == item.variants.first()) 0 else q
                                        if (next != wantedQuality) {
                                            switchAt = exo.currentPosition
                                            wantedQuality = next
                                            prefs.edit().putInt("pl_quality", next).apply()
                                        }
                                        dialog = null
                                    }
                                    .padding(vertical = 12.dp),
                            )
                        }
                    }
                },
            )
        } else {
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
}
