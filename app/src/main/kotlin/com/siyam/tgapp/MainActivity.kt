package com.siyam.tgapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.drinkless.tdlib.TdApi

class MainActivity : ComponentActivity() {
    private val vm: AppVm by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) { App(vm) }
            }
        }
    }
}

private enum class Tab { Library, Settings }

@Composable
fun App(vm: AppVm) {
    val apiId by vm.apiId.collectAsStateWithLifecycle()
    val apiHash by vm.apiHash.collectAsStateWithLifecycle()
    val auth by vm.auth.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    var playing by remember { mutableStateOf<VideoItem?>(null) }

    val nowPlaying = playing
    if (nowPlaying != null) {
        PlayerScreen(vm.repo, nowPlaying) { playing = null }
        return
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.clickable { vm.clearError() })
        }
        when {
            apiId == 0 || apiHash.isBlank() -> CredsScreen(vm)
            auth == null -> Text("Starting Telegram…")
            auth is TdApi.AuthorizationStateWaitPhoneNumber -> LoginStep("Phone number (with country code)", "Send") { vm.sendPhone(it) }
            auth is TdApi.AuthorizationStateWaitCode -> LoginStep("Login code from Telegram", "Verify") { vm.sendCode(it) }
            auth is TdApi.AuthorizationStateWaitPassword -> LoginStep("Two-step password", "Verify") { vm.sendPassword(it) }
            auth is TdApi.AuthorizationStateReady -> MainTabs(vm) { playing = it }
            else -> Text("Telegram state: ${auth?.javaClass?.simpleName}")
        }
    }
}

@Composable
private fun CredsScreen(vm: AppVm) {
    var id by remember { mutableStateOf("") }
    var hash by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Telegram API credentials", style = MaterialTheme.typography.titleLarge)
        Text("Get them at my.telegram.org → API development tools. They stay on this device.")
        OutlinedTextField(id, { id = it.filter(Char::isDigit) }, label = { Text("api_id") }, singleLine = true)
        OutlinedTextField(hash, { hash = it }, label = { Text("api_hash") }, singleLine = true)
        Button(onClick = { id.toIntOrNull()?.let { vm.saveCreds(it, hash) } }) { Text("Save") }
    }
}

@Composable
private fun LoginStep(label: String, button: String, onSubmit: (String) -> Unit) {
    var value by remember(label) { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Sign in to Telegram", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(value, { value = it }, label = { Text(label) }, singleLine = true)
        Button(onClick = { onSubmit(value) }) { Text(button) }
    }
}

@Composable
private fun MainTabs(vm: AppVm, onPlay: (VideoItem) -> Unit) {
    var tab by remember { mutableStateOf(Tab.Library) }
    val busy by vm.busy.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton({ tab = Tab.Library }) { Text("Library") }
            TextButton({ tab = Tab.Settings }) { Text("Settings") }
            if (busy) Text("Loading…")
        }
        when (tab) {
            Tab.Library -> LibraryScreen(vm, onPlay) { tab = Tab.Settings }
            Tab.Settings -> SettingsScreen(vm) { tab = Tab.Library }
        }
    }
}

@Composable
private fun LibraryScreen(vm: AppVm, onPlay: (VideoItem) -> Unit, goSettings: () -> Unit) {
    val lib by vm.library.collectAsStateWithLifecycle()
    val chat by vm.mainChat.collectAsStateWithLifecycle()
    val title by vm.mainChatTitle.collectAsStateWithLifecycle()
    var series by remember { mutableStateOf<String?>(null) }

    if (chat == 0L) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Choose your main channel first.")
            Button(onClick = goSettings) { Text("Open Settings") }
        }
        return
    }

    val current = series
    if (current != null && lib.containsKey(current)) {
        BackHandler { series = null }
        Text(current, style = MaterialTheme.typography.titleLarge)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(lib.getValue(current)) { v ->
                Column(Modifier.fillMaxWidth().clickable { onPlay(v) }.padding(vertical = 8.dp)) {
                    Text(v.title)
                    Text(formatDuration(v.durationSec), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton({ vm.refreshLibrary() }) { Text("Refresh") }
        }
        if (lib.isEmpty()) Text("No videos loaded yet. Tap Refresh.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(lib.keys.toList()) { name ->
                Column(Modifier.fillMaxWidth().clickable { series = name }.padding(vertical = 10.dp)) {
                    Text(name, style = MaterialTheme.typography.titleMedium)
                    Text("${lib.getValue(name).size} videos", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(vm: AppVm, done: () -> Unit) {
    val chats by vm.chats.collectAsStateWithLifecycle()
    val current by vm.mainChatTitle.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Main channel: ${current.ifBlank { "not set" }}", style = MaterialTheme.typography.titleMedium)
        Button(onClick = { vm.loadChatList() }) { Text("Pick from my chats") }
        LazyColumn {
            items(chats) { (id, name) ->
                Text(
                    name,
                    modifier = Modifier.fillMaxWidth().clickable { vm.pickChat(id, name); done() }.padding(vertical = 10.dp),
                )
            }
        }
    }
}
