package com.siyam.tgapp

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.produceState
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

fun circleSize(level: Int): Dp = when (level) {
    0 -> 56.dp
    2 -> 84.dp
    else -> 68.dp
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(vm: AppVm, onOpen: (String) -> Unit, goSettings: () -> Unit) {
    val lib by vm.library.collectAsStateWithLifecycle()
    val chat by vm.mainChat.collectAsStateWithLifecycle()
    val title by vm.mainChatTitle.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val cats by vm.categories.collectAsStateWithLifecycle()
    val layout by vm.layout.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf<String?>(null) }
    var selectedCat by remember { mutableStateOf<String?>(null) }
    val tags by vm.tags.collectAsStateWithLifecycle()
    var selectedTag by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Category?>(null) }
    var adding by remember { mutableStateOf(false) }
    var showDisplay by remember { mutableStateOf(false) }

    val catCounts by produceState(emptyMap<String, Int>(), lib, cats) {
        value = withContext(Dispatchers.Default) {
            val all = lib.values.flatten()
            cats.associate { c -> c.id to all.count { c.matches(it) } }
        }
    }

    LaunchedEffect(chat) {
        if (chat != 0L) vm.ensureFresh()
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
                    IconButton(onClick = { showDisplay = true }) { Icon(Icons.Filled.MoreVert, "Display options") }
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

        // ---- category circles -------------------------------------------------
        if (layout.showCategories) {
            val size = circleSize(layout.catSize)
            val shape: Shape = if (layout.catShape == 1) RoundedCornerShape(size / 4) else CircleShape
            val counts = catCounts
            val visibleCats = if (layout.hideEmptyCats) cats.filter { (counts[it.id] ?: 0) > 0 } else cats
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (layout.showAllChip) {
                    item {
                        CategoryCircle(
                            "All", null, size, shape, layout.showCatLabels, selectedCat == null,
                            onClick = { selectedCat = null }, onLong = null,
                        )
                    }
                }
                items(visibleCats, key = { it.id }) { c ->
                    val label = if (layout.showCatCount) {
                        "${c.name} (${counts[c.id] ?: 0})"
                    } else {
                        c.name
                    }
                    CategoryCircle(
                        label, c.photo, size, shape, layout.showCatLabels, selectedCat == c.id,
                        onClick = { selectedCat = if (selectedCat == c.id) null else c.id },
                        onLong = { editing = c },
                    )
                }
                item { AddCircle(size, shape, layout.showCatLabels) { adding = true } }
            }
        }

        // ---- category chips (genre tags) ----------------------------------------
        if (tags.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(tags, key = { it.id }) { t ->
                    androidx.compose.material3.FilterChip(
                        selected = selectedTag == t.id,
                        onClick = { selectedTag = if (selectedTag == t.id) null else t.id },
                        label = { Text(t.name) },
                    )
                }
            }
        }

        // ---- series ------------------------------------------------------------
        val cat = cats.firstOrNull { it.id == selectedCat }
        val tag = tags.firstOrNull { it.id == selectedTag }
        val shown by produceState(emptyList<Pair<String, List<VideoItem>>>(), lib, cat, tag, q, layout.sort) {
            value = withContext(Dispatchers.Default) {
                sortSeries(
                    lib.entries.mapNotNull { (name, eps) ->
                        val e = eps.filter { (cat == null || cat.matches(it)) && (tag == null || tag.matches(it)) }
                        if (e.isEmpty() || !(q.isNullOrBlank() || name.contains(q, ignoreCase = true))) null else name to e
                    },
                    layout.sort,
                )
            }
        }

        if (shown.isEmpty() && !busy) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    when {
                        lib.isEmpty() -> "No videos found. Tap refresh."
                        cat != null -> "Nothing matches “${cat.name}”. Long-press its circle to edit the keywords."
                        else -> "No matches"
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(24.dp),
                )
            }
        } else if (layout.style == 2) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 4.dp)) {
                items(shown, key = { it.first }) { (name, eps) ->
                    SeriesListRow(vm.repo, name, eps, layout.showBadge) { onOpen(name) }
                }
            }
        } else {
            val cells = if (layout.columns == 0) {
                GridCells.Adaptive(if (layout.style == 1) 160.dp else 112.dp)
            } else {
                GridCells.Fixed(layout.columns)
            }
            val gap = when (layout.spacing) {
                0 -> 6.dp
                2 -> 16.dp
                else -> 10.dp
            }
            val radius = when (layout.cornerRadius) {
                0 -> 4.dp
                2 -> 20.dp
                else -> 10.dp
            }
            LazyVerticalGrid(
                columns = cells,
                contentPadding = PaddingValues(gap + 2.dp),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalArrangement = Arrangement.spacedBy(gap),
                modifier = Modifier.fillMaxSize(),
            ) {
                gridItems(shown, key = { it.first }) { (name, eps) ->
                    SeriesCard(
                        vm.repo, name, eps,
                        aspect = if (layout.style == 1) 16f / 9f else 2f / 3f,
                        showBadge = layout.showBadge,
                        radius = radius,
                        titleMode = layout.titleMode,
                    ) { onOpen(name) }
                }
            }
        }
    }

    // ---- dialogs -----------------------------------------------------------------
    if (adding) {
        CategoryDialog(
            initial = null,
            onDismiss = { adding = false },
            onSave = { vm.saveCategory(it); adding = false },
            onDelete = null,
            onMove = null,
            copyPhoto = { vm.copyPhoto(it) },
        )
    }
    editing?.let { c ->
        CategoryDialog(
            initial = c,
            onDismiss = { editing = null },
            onSave = { vm.saveCategory(it); editing = null },
            onDelete = {
                vm.deleteCategory(c.id)
                if (selectedCat == c.id) selectedCat = null
                editing = null
            },
            onMove = { delta -> vm.moveCategory(c.id, delta) },
            copyPhoto = { vm.copyPhoto(it) },
        )
    }
    if (showDisplay) {
        DisplayDialog(layout, onChange = { vm.setLayout(it) }, onDismiss = { showDisplay = false })
    }
}

// ---------------------------------------------------------------------------------

@Composable
fun CategoryCircle(
    name: String,
    photo: String?,
    size: Dp,
    shape: Shape,
    showLabel: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLong: (() -> Unit)?,
) {
    val click by rememberUpdatedState(onClick)
    val long by rememberUpdatedState(onLong)
    Column(
        Modifier
            .width(size + 8.dp)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { click() }, onLongPress = { long?.invoke() })
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(size)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            if (photo != null) {
                AsyncImage(
                    model = File(photo),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    name.take(1).uppercase(),
                    fontSize = (size.value / 2.4f).sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (showLabel) {
            Spacer(Modifier.height(4.dp))
            Text(
                name,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun AddCircle(size: Dp, shape: Shape, showLabel: Boolean, onClick: () -> Unit) {
    Column(Modifier.width(size + 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(size)
                .clip(shape)
                .border(1.5.dp, MaterialTheme.colorScheme.onSurfaceVariant, shape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Text("+", fontSize = (size.value / 2f).sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (showLabel) {
            Spacer(Modifier.height(4.dp))
            Text("Add", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CategoryDialog(
    initial: Category?,
    onDismiss: () -> Unit,
    onSave: (Category) -> Unit,
    onDelete: (() -> Unit)?,
    onMove: ((Int) -> Unit)?,
    copyPhoto: (Uri) -> String?,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var keywords by remember { mutableStateOf(initial?.keywords ?: "") }
    var photo by remember { mutableStateOf(initial?.photo) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) copyPhoto(uri)?.let { photo = it }
    }
    fun pick() = picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New channel" else "Edit channel") },
        confirmButton = {
            TextButton(onClick = {
                if (name.isNotBlank()) {
                    onSave(Category(initial?.id ?: UUID.randomUUID().toString(), name.trim(), keywords.trim(), photo))
                }
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                onDelete?.let { TextButton(onClick = it) { Text("Delete", color = MaterialTheme.colorScheme.error) } }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { pick() },
                        contentAlignment = Alignment.Center,
                    ) {
                        val p = photo
                        if (p != null) {
                            AsyncImage(File(p), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        } else {
                            Text("Photo", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    TextButton(onClick = { pick() }) { Text(if (photo == null) "Choose photo" else "Change photo") }
                }
                onMove?.let { move ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { move(-1) }) { Text("◀ Move left") }
                        TextButton(onClick = { move(1) }) { Text("Move right ▶") }
                    }
                }
                OutlinedTextField(
                    name, { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    keywords, { keywords = it },
                    label = { Text("Match words (comma separated)") },
                    supportingText = { Text("Looks in titles and captions. Leave empty to use the name.") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    )
}

@Composable
private fun <T> OptionRow(label: String, options: List<Pair<String, T>>, selected: T, onSelect: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((text, value) in options) {
                val on = value == selected
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        )
                        .clickable { onSelect(value) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(
                        text,
                        color = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Column {
        androidx.compose.material3.HorizontalDivider()
        Spacer(Modifier.height(10.dp))
        Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onChange)
    }
}

@Composable
private fun DisplayDialog(layout: LibraryLayout, onChange: (LibraryLayout) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Library display") },
        dismissButton = { TextButton(onClick = { onChange(LibraryLayout()) }) { Text("Reset") } },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SectionTitle("Grid")
                OptionRow("Style", listOf("Poster" to 0, "Wide" to 1, "List" to 2), layout.style) {
                    onChange(layout.copy(style = it))
                }
                if (layout.style != 2) {
                    OptionRow(
                        "Columns",
                        listOf("Auto" to 0, "2" to 2, "3" to 3, "4" to 4, "5" to 5),
                        layout.columns,
                    ) { onChange(layout.copy(columns = it)) }
                    OptionRow("Spacing", listOf("Compact" to 0, "Normal" to 1, "Roomy" to 2), layout.spacing) {
                        onChange(layout.copy(spacing = it))
                    }
                }
                OptionRow("Sort by", listOf("A–Z" to 0, "Most videos" to 1, "Newest" to 2), layout.sort) {
                    onChange(layout.copy(sort = it))
                }

                SectionTitle("Cards")
                if (layout.style != 2) {
                    OptionRow(
                        "Corners",
                        listOf("Sharp" to 0, "Rounded" to 1, "Very round" to 2),
                        layout.cornerRadius,
                    ) { onChange(layout.copy(cornerRadius = it)) }
                    OptionRow(
                        "Title",
                        listOf("On picture" to 0, "Below" to 1, "Hidden" to 2),
                        layout.titleMode,
                    ) { onChange(layout.copy(titleMode = it)) }
                }
                SwitchRow("Show video count badge", layout.showBadge) { onChange(layout.copy(showBadge = it)) }

                SectionTitle("Channels")
                SwitchRow("Show channel row", layout.showCategories) { onChange(layout.copy(showCategories = it)) }
                if (layout.showCategories) {
                    OptionRow("Size", listOf("Small" to 0, "Medium" to 1, "Large" to 2), layout.catSize) {
                        onChange(layout.copy(catSize = it))
                    }
                    OptionRow("Shape", listOf("Circle" to 0, "Rounded square" to 1), layout.catShape) {
                        onChange(layout.copy(catShape = it))
                    }
                    SwitchRow("Show names", layout.showCatLabels) { onChange(layout.copy(showCatLabels = it)) }
                    SwitchRow("Show video counts", layout.showCatCount) { onChange(layout.copy(showCatCount = it)) }
                    SwitchRow("Show “All” circle", layout.showAllChip) { onChange(layout.copy(showAllChip = it)) }
                    SwitchRow("Hide channels with no videos", layout.hideEmptyCats) {
                        onChange(layout.copy(hideEmptyCats = it))
                    }
                }

                SectionTitle("Episodes")
                OptionRow("Order", listOf("First on top" to 0, "Latest on top" to 1), layout.epOrder) {
                    onChange(layout.copy(epOrder = it))
                }
                SwitchRow("Show thumbnails", layout.epThumbs) { onChange(layout.copy(epThumbs = it)) }

                SectionTitle("Theme")
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Accent colour", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ACCENTS.forEachIndexed { i, a ->
                            Box(
                                Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(a.primary)
                                    .then(
                                        if (i == layout.accent) {
                                            Modifier.border(3.dp, Color.White, CircleShape)
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .clickable { onChange(layout.copy(accent = i)) },
                            )
                        }
                    }
                }
                SwitchRow("Pure black background (AMOLED)", layout.amoled) { onChange(layout.copy(amoled = it)) }
            }
        },
    )
}
