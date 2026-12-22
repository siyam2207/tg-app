package com.siyam.tgapp

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.drinkless.tdlib.TdApi

@Composable
fun App(vm: AppVm) {
    val apiId by vm.apiId.collectAsStateWithLifecycle()
    val apiHash by vm.apiHash.collectAsStateWithLifecycle()
    val auth by vm.auth.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    var playing by remember { mutableStateOf<Pair<List<VideoItem>, Int>?>(null) }

    val nowPlaying = playing
    if (nowPlaying != null) {
        PlayerScreen(vm.repo, nowPlaying.first, nowPlaying.second) { playing = null }
        return
    }

    val state = auth
    if (apiId == 0 || apiHash.isBlank()) {
        CenteredForm("Welcome") { CredsForm(vm) }
    } else if (state == null) {
        CenteredForm("Starting Telegram…") {}
    } else if (state is TdApi.AuthorizationStateWaitPhoneNumber) {
        CenteredForm("Sign in") { LoginStep("Phone number (with country code)", "Send code", error, vm) { vm.sendPhone(it) } }
    } else if (state is TdApi.AuthorizationStateWaitCode) {
        CenteredForm("Enter code") { LoginStep("Code from Telegram", "Verify", error, vm) { vm.sendCode(it) } }
    } else if (state is TdApi.AuthorizationStateWaitPassword) {
        CenteredForm("Two-step password") { LoginStep("Password", "Verify", error, vm) { vm.sendPassword(it) } }
    } else if (state is TdApi.AuthorizationStateReady) {
        Home(vm) { list, i -> playing = list to i }
    } else {
        CenteredForm("Telegram: ${state.javaClass.simpleName}") {}
    }
}

@Composable
private fun CenteredForm(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(20.dp))
        content()
    }
}

@Composable
private fun CredsForm(vm: AppVm) {
    var id by remember { mutableStateOf("") }
    var hash by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Enter your Telegram API credentials from my.telegram.org (API development tools). They stay on this device.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(id, { id = it.filter(Char::isDigit) }, label = { Text("api_id") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(hash, { hash = it }, label = { Text("api_hash") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(onClick = { id.toIntOrNull()?.let { vm.saveCreds(it, hash) } }, modifier = Modifier.fillMaxWidth()) { Text("Continue") }
    }
}

@Composable
private fun LoginStep(label: String, button: String, error: String?, vm: AppVm, onSubmit: (String) -> Unit) {
    var value by remember(label) { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(value, { value = it }, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.clickable { vm.clearError() })
        }
        Button(onClick = { onSubmit(value) }, modifier = Modifier.fillMaxWidth()) { Text(button) }
    }
}

// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Home(vm: AppVm, onPlay: (List<VideoItem>, Int) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var openSeries by remember { mutableStateOf<String?>(null) }
    val lib by vm.library.collectAsStateWithLifecycle()

    val open = openSeries
    if (open != null && lib.containsKey(open)) {
        SeriesScreen(vm, open, lib.getValue(open), onBack = { openSeries = null }, onPlay = onPlay)
        return
    }

    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 0.dp) {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Icon(Icons.Filled.Home, null) }, label = { Text("Browse") })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Icon(Icons.AutoMirrored.Filled.List, null) }, label = { Text("Library") })
                NavigationBarItem(selected = tab == 3, onClick = { tab = 3 }, icon = { Icon(Icons.Filled.Add, null) }, label = { Text("Upload") })
                NavigationBarItem(selected = tab == 2, onClick = { tab = 2 }, icon = { Icon(Icons.Filled.Settings, null) }, label = { Text("Settings") })
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> BrowseScreen(vm, onOpen = { openSeries = it }, onPlay = onPlay, goSettings = { tab = 2 })
                1 -> LibraryScreen(vm, onOpen = { openSeries = it }, goSettings = { tab = 2 })
                3 -> UploadScreen(vm)
                else -> SettingsScreen(vm, done = { tab = 0 })
            }
        }
    }
}

@Composable
private fun SeriesScreen(
    vm: AppVm,
    name: String,
    eps: List<VideoItem>,
    onBack: () -> Unit,
    onPlay: (List<VideoItem>, Int) -> Unit,
) {
    BackHandler(onBack = onBack)
    val layout by vm.layout.collectAsStateWithLifecycle()
    val favs by vm.favorites.collectAsStateWithLifecycle()
    val prefs = vm.prefs
    val cover = seriesCover(eps)
    val isFav = name in favs

    // where to continue: the most recently watched episode of this series, if any
    val lastIdx = remember(eps) {
        val ids = Stats.history(prefs).map { it.msg }
        ids.firstNotNullOfOrNull { m -> eps.indexOfFirst { it.messageId == m }.takeIf { it >= 0 } }
    }
    val bg = MaterialTheme.colorScheme.background

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Box(Modifier.fillMaxWidth().height(330.dp)) {
                TdImage(
                    vm.repo, cover,
                    Modifier.fillMaxSize().graphicsLayer { scaleX = 1.3f; scaleY = 1.3f; alpha = 0.55f }.blur(28.dp),
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(listOf(Color(0x66000000), Color.Transparent, bg)),
                    ),
                )
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp)) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { vm.toggleFavorite(name) }) {
                        Icon(
                            if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            "Favorite",
                            tint = if (isFav) MaterialTheme.colorScheme.primary else Color.White,
                        )
                    }
                }
                Row(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
                    TdImage(
                        vm.repo, cover,
                        Modifier.width(118.dp).height(177.dp).shadow(12.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp)),
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f).padding(bottom = 6.dp)) {
                        Text(
                            name,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            lineHeight = 28.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(6.dp))
                        val totalMin = eps.sumOf { it.durationSec } / 60
                        Text(
                            "${eps.size} videos" + if (totalMin > 0) "  ·  ${totalMin / 60}h ${totalMin % 60}m" else "",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = { if (eps.isNotEmpty()) onPlay(eps, lastIdx ?: 0) },
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Filled.PlayArrow, null)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (lastIdx != null) "Continue" else "Start watching",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
                androidx.compose.material3.FilledTonalButton(
                    onClick = { if (eps.isNotEmpty()) onPlay(eps, eps.indices.random()) },
                    modifier = Modifier.height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                ) { Text("Random") }
            }
        }
        val shownEps = if (layout.epOrder == 1) eps.reversed() else eps
        items(shownEps, key = { it.messageId }) { ep ->
            val pos = prefs.getLong("pos_${ep.chatId}_${ep.messageId}", 0L)
            val progress = if (pos > 0 && ep.durationSec > 0) (pos / 1000f / ep.durationSec).coerceIn(0f, 1f) else 0f
            EpisodeRow(vm.repo, ep, layout.epThumbs, progress) { onPlay(eps, eps.indexOf(ep)) }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(vm: AppVm, done: () -> Unit) {
    val chats by vm.chats.collectAsStateWithLifecycle()
    val current by vm.mainChatTitle.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val keep by vm.keepCache.collectAsStateWithLifecycle()
    val layout by vm.layout.collectAsStateWithLifecycle()
    val prefs = vm.prefs

    var seek by remember { mutableIntStateOf(prefs.getInt("pl_seek", 10)) }
    var skip by remember { mutableIntStateOf(prefs.getInt("pl_skip", 85)) }
    var swipe by remember { mutableIntStateOf(prefs.getInt("pl_swipe", 90)) }
    var hide by remember { mutableIntStateOf(prefs.getInt("pl_hide", 4)) }
    var hold by remember { mutableStateOf(prefs.getFloat("pl_hold", 2f)) }
    var defSpeed by remember { mutableStateOf(prefs.getFloat("pl_speed", 1f)) }
    var autoNext by remember { mutableStateOf(prefs.getBoolean("pl_autonext", true)) }
    var resume by remember { mutableStateOf(prefs.getBoolean("pl_resume", true)) }
    var hex by remember { mutableStateOf(layout.accentHex) }
    val stops = listOf(0.25f, 0.5f, 1f, 1.5f, 2f, 2.5f, 3f, 3.5f, 4f)

    @Composable
    fun Head(text: String) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 6.dp),
        )
    }

    @Composable
    fun Toggle(label: String, sub: String?, on: Boolean, onChange: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label)
                if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = on, onCheckedChange = onChange)
        }
    }

    @Composable
    fun Pick(label: String, value: String, options: List<String>, selected: Int, onPick: (Int) -> Unit) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            Row {
                Text(label, Modifier.weight(1f))
                Text(value, color = MaterialTheme.colorScheme.primary, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            }
            Row(
                Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                options.forEachIndexed { i, o ->
                    androidx.compose.material3.FilterChip(selected = i == selected, onClick = { onPick(i) }, label = { Text(o) })
                }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Settings") })
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth()) else Spacer(Modifier.height(4.dp))
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Head("Main channel")
                Text(current.ifBlank { "Not set" }, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
                Button(onClick = { vm.loadChatList() }, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { Text("Choose from my chats") }
                if (chats.isNotEmpty()) Text("Tap a chat below to use it", modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(chats) { (id, name) ->
                Text(
                    name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { vm.pickChat(id, name); done() }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }
            item {
                Head("Appearance")
                Text("Accent colour", modifier = Modifier.padding(horizontal = 16.dp))
                Row(
                    Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ACCENTS.forEachIndexed { i, a ->
                        Box(
                            Modifier
                                .size(38.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(a.primary)
                                .then(
                                    if (i == layout.accent && layout.accentHex.isBlank()) {
                                        Modifier.border(3.dp, Color.White, androidx.compose.foundation.shape.CircleShape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable { hex = ""; vm.setLayout(layout.copy(accent = i, accentHex = "")) },
                        )
                    }
                }
                OutlinedTextField(
                    value = hex,
                    onValueChange = { hex = it; if (parseHex(it) != null || it.isBlank()) vm.setLayout(layout.copy(accentHex = it.trim())) },
                    label = { Text("Custom colour (e.g. #FF5722)") },
                    singleLine = true,
                    isError = hex.isNotBlank() && parseHex(hex) == null,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
                Toggle("Pure black background", "Saves battery on AMOLED screens", layout.amoled) { vm.setLayout(layout.copy(amoled = it)) }
                Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Row {
                        Text("Text size", Modifier.weight(1f))
                        Text("${(layout.fontScale * 100).toInt()}%", color = MaterialTheme.colorScheme.primary)
                    }
                    androidx.compose.material3.Slider(
                        value = layout.fontScale,
                        onValueChange = { vm.setLayout(layout.copy(fontScale = (it * 20).toInt() / 20f)) },
                        valueRange = 0.8f..1.4f,
                    )
                }

                Head("Player")
                Pick("Double-tap skip", "${seek}s", listOf("5s", "10s", "15s", "30s"), listOf(5, 10, 15, 30).indexOf(seek)) {
                    seek = listOf(5, 10, 15, 30)[it]; prefs.edit().putInt("pl_seek", seek).apply()
                }
                Pick("Skip button", "+${skip}s", listOf("+30", "+60", "+85", "+90", "+120"), listOf(30, 60, 85, 90, 120).indexOf(skip)) {
                    skip = listOf(30, 60, 85, 90, 120)[it]; prefs.edit().putInt("pl_skip", skip).apply()
                }
                Pick("Swipe-to-seek (per screen width)", "${swipe}s", listOf("30s", "60s", "90s", "120s", "180s"), listOf(30, 60, 90, 120, 180).indexOf(swipe)) {
                    swipe = listOf(30, 60, 90, 120, 180)[it]; prefs.edit().putInt("pl_swipe", swipe).apply()
                }
                Pick("Controls hide after", "${hide}s", listOf("2s", "3s", "4s", "6s", "10s"), listOf(2, 3, 4, 6, 10).indexOf(hide)) {
                    hide = listOf(2, 3, 4, 6, 10)[it]; prefs.edit().putInt("pl_hide", hide).apply()
                }
                Pick("Hold speed starts at", "${hold}x", stops.map { "${it}x" }, stops.indexOf(hold)) {
                    hold = stops[it]; prefs.edit().putFloat("pl_hold", hold).apply()
                }
                Pick("Default speed", "${defSpeed}x", stops.map { "${it}x" }, stops.indexOf(defSpeed)) {
                    defSpeed = stops[it]; prefs.edit().putFloat("pl_speed", defSpeed).apply()
                }
                Toggle("Play next episode automatically", null, autoNext) { autoNext = it; prefs.edit().putBoolean("pl_autonext", it).apply() }
                Toggle("Resume where you stopped", null, resume) { resume = it; prefs.edit().putBoolean("pl_resume", it).apply() }

                Head("Storage")
                Toggle("Keep videos after watching", "Off: each video is deleted from your phone when you leave it.", keep) { vm.setKeepCache(it) }
                TextButton(onClick = { vm.clearCache() }, modifier = Modifier.padding(horizontal = 8.dp)) { Text("Clear downloaded videos now") }
                TextButton(
                    onClick = { prefs.edit().remove("plays").remove("hist").apply() },
                    modifier = Modifier.padding(horizontal = 8.dp),
                ) { Text("Clear watch history and stats") }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
