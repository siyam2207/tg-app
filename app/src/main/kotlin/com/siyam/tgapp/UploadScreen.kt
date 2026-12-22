package com.siyam.tgapp

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun UploadScreen(vm: AppVm) {
    val state by vm.uploader.state.collectAsStateWithLifecycle()
    val chat by vm.mainChat.collectAsStateWithLifecycle()
    val chatTitle by vm.mainChatTitle.collectAsStateWithLifecycle()
    val picked = state.picked
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.uploader.pick(uri)
    }
    var title by rememberSaveable(picked?.name) { mutableStateOf(picked?.name ?: "") }
    var tags by rememberSaveable { mutableStateOf("") }
    var off by remember { mutableStateOf(emptySet<Int>()) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Upload", style = MaterialTheme.typography.headlineSmall)
        if (chat == 0L) {
            Text("Choose your main channel in Settings first.")
            return@Column
        }
        Text("To: $chatTitle", color = MaterialTheme.colorScheme.onSurfaceVariant)

        OutlinedButton(onClick = { picker.launch(arrayOf("video/*")) }, enabled = !state.running) {
            Text(if (picked == null) "Choose a video" else "Choose another video")
        }

        if (picked != null) {
            val source = picked.info.quality
            val choices = UPLOAD_QUALITIES.filter { it < source }
            OutlinedTextField(title, { title = it }, label = { Text("Title") }, enabled = !state.running, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(tags, { tags = it }, label = { Text("Hashtags (optional)") }, enabled = !state.running, modifier = Modifier.fillMaxWidth())
            Text("Original: ${source}p")
            for (q in choices) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(q !in off, { off = if (it) off - q else off + q }, enabled = !state.running)
                    Text("${q}p copy")
                }
            }
            if (!state.running) {
                Button(
                    onClick = {
                        vm.uploader.upload(chat, title, tags, choices.filter { it !in off }) { vm.refreshLibrary() }
                    },
                    enabled = title.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Upload") }
            }
        }

        if (state.running) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            OutlinedButton(onClick = { vm.uploader.cancel() }) { Text("Cancel") }
            Text("Keep the app open until this finishes.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (state.status.isNotBlank()) Text(state.status)
    }
}
