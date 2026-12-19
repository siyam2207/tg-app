package com.siyam.tgapp

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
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
            NavigationBar {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Icon(Icons.Filled.Home, null) }, label = { Text("Library") })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Icon(Icons.Filled.Settings, null) }, label = { Text("Settings") })
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            if (tab == 0) LibraryScreen(vm, onOpen = { openSeries = it }, goSettings = { tab = 1 })
            else SettingsScreen(vm, done = { tab = 0 })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryScreen(vm: AppVm, onOpen: (String) -> Unit, goSettings: () -> Unit) {
    val lib by vm.library.collectAsStateWithLifecycle()
    val chat by vm.mainChat.collectAsStateWithLifecycle()
    val title by vm.mainChatTitle.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf<String?>(null) }

    // Load the library once when we first have a channel and nothing is loaded.
    androidx.compose.runtime.LaunchedEffect(chat) {
        if (chat != 0L && lib.isEmpty()) vm.refreshLibrary()
    }

    val q = query
    BackHandler(enabled = q != null) { query = null }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                if (q == null) {
                    Text(title.ifBlank { "Library" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else {
                    TextField(
                        value = q,
                        onValueChange = { query = it },
                        placeholder = { Text("Search") },
                        singleLine = true,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                    )
                }
            },
            actions = {
                if (q == null) {
                    IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Search, "Search") }
                    IconButton(onClick = { vm.refreshLibrary() }) { Icon(Icons.Filled.Refresh, "Refresh") }
                } else {
                    IconButton(onClick = { query = null }) { Icon(Icons.Filled.Close, "Close search") }
                }
            },
        )
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth()) else Spacer(Modifier.height(4.dp))

        if (chat == 0L) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("No channel selected yet", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                Button(onClick = goSettings) { Text("Choose your main channel") }
            }
            return@Column
        }

        val shown = lib.entries
            .filter { q.isNullOrBlank() || it.key.contains(q, ignoreCase = true) }
            .map { it.key to it.value }

        if (shown.isEmpty() && !busy) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    if (lib.isEmpty()) "No videos found. Pull the refresh button." else "No matches",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(112.dp),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                gridItems(shown, key = { it.first }) { (name, eps) ->
                    SeriesCard(vm.repo, name, eps) { onOpen(name) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SeriesScreen(
    vm: AppVm,
    name: String,
    eps: List<VideoItem>,
    onBack: () -> Unit,
    onPlay: (List<VideoItem>, Int) -> Unit,
) {
    BackHandler(onBack = onBack)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item {
                Row(Modifier.padding(16.dp)) {
                    TdImage(
                        vm.repo,
                        seriesCover(eps),
                        Modifier.width(110.dp).height(165.dp).clip(RoundedCornerShape(10.dp)),
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${eps.size} episodes",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { if (eps.isNotEmpty()) onPlay(eps, 0) }) {
                            Icon(Icons.Filled.PlayArrow, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Start watching")
                        }
                    }
                }
                HorizontalDivider()
            }
            items(eps.indices.toList(), key = { eps[it].messageId }) { i ->
                EpisodeRow(vm.repo, eps[i]) { onPlay(eps, i) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(vm: AppVm, done: () -> Unit) {
    val chats by vm.chats.collectAsStateWithLifecycle()
    val current by vm.mainChatTitle.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val keep by vm.keepCache.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Settings") })
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth()) else Spacer(Modifier.height(4.dp))
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Main channel", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(current.ifBlank { "Not set" }, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Button(onClick = { vm.loadChatList() }) { Text("Choose from my chats") }
            Spacer(Modifier.height(16.dp))
            Text("Storage", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Keep videos after watching")
                    Text(
                        "Off: each video is deleted from your phone when you leave it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = keep, onCheckedChange = { vm.setKeepCache(it) })
            }
            TextButton(onClick = { vm.clearCache() }) { Text("Clear downloaded videos now") }
        }
        HorizontalDivider()
        LazyColumn(Modifier.fillMaxSize()) {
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
        }
    }
}
