package com.siyam.tgapp

import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.random.Random

// ======================================================================================
// Model
// ======================================================================================

enum class ShowKind(val label: String) {
    Popular("Popular"),
    Latest("Latest"),
    ForYou("For you"),
    SearchWord("Search word"),
    Continue("Continue watching"),
    AddedLately("Added lately"),
    NotWatched("Not watched yet"),
    Favorites("Favorites"),
    Categories("Channels"),
    Category("A channel or category"),
}

enum class PartSort(val label: String) {
    Default("Default order"),
    Newest("Newest first"),
    Oldest("Oldest first"),
    AZ("A to Z"),
    ZA("Z to A"),
    Biggest("Most videos"),
    Random("Random"),
}

enum class PartStyle(val label: String) {
    Spotlight("Spotlight"),
    Showcase("Showcase (thumbnail)"),
    Chart("Chart"),
    List("List"),
    Row("Row"),
    Grid("Grid"),
}

/** One block ("part") of the Browse page. The user can add, reorder, hide, remove and configure these. */
data class BrowsePart(
    val id: String,
    val kind: ShowKind,
    /** "strip" = whatever is picked in the category strip, "all" = everything, otherwise a category id. */
    val source: String = "strip",
    val style: PartStyle = PartStyle.Row,
    val title: String = "",
    val count: Int = 15,
    val underline: Boolean = true,
    val sourceNames: Boolean = true,
    val visible: Boolean = true,
    /** Only used by [ShowKind.SearchWord]. */
    val word: String = "",
    /** Use wide (16:9) posters instead of tall ones. */
    val wide: Boolean = false,
    val sort: PartSort = PartSort.Default,
    /** 0 small, 1 medium, 2 large. */
    val size: Int = 1,
    /** Columns for the Grid style (2 to 4). */
    val columns: Int = 3,
    /** Corner radius of covers in dp. */
    val radius: Int = 10,
    val showTitles: Boolean = true,
    /** Video count / duration chip on covers. */
    val badge: Boolean = true,
    /** 0 small, 1 medium, 2 large heading. */
    val titleSize: Int = 1,
    /** Line under the title runs the full width. */
    val lineFull: Boolean = false,
    /** Cards sit on a tinted panel. */
    val cardBg: Boolean = false,
)

fun newPart(kind: ShowKind, style: PartStyle = PartStyle.Row) = BrowsePart(UUID.randomUUID().toString(), kind, style = style)

fun defaultParts(): List<BrowsePart> = listOf(
    newPart(ShowKind.Categories).copy(title = "Channels", count = 30),
    newPart(ShowKind.Continue),
    newPart(ShowKind.Popular, PartStyle.Chart).copy(count = 5),
    newPart(ShowKind.Latest),
    newPart(ShowKind.ForYou),
    newPart(ShowKind.Favorites),
)

fun encodeParts(list: List<BrowsePart>): String {
    val arr = JSONArray()
    for (p in list) {
        arr.put(
            JSONObject()
                .put("id", p.id).put("kind", p.kind.name).put("source", p.source).put("style", p.style.name)
                .put("title", p.title).put("count", p.count).put("underline", p.underline)
                .put("sourceNames", p.sourceNames).put("visible", p.visible).put("word", p.word).put("wide", p.wide)
                .put("sort", p.sort.name).put("size", p.size).put("columns", p.columns).put("radius", p.radius)
                .put("showTitles", p.showTitles).put("badge", p.badge).put("titleSize", p.titleSize)
                .put("lineFull", p.lineFull).put("cardBg", p.cardBg),
        )
    }
    return arr.toString()
}

fun decodeParts(s: String?): List<BrowsePart> {
    if (s.isNullOrBlank()) return emptyList()
    return try {
        val arr = JSONArray(s)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val kind = runCatching { ShowKind.valueOf(o.getString("kind")) }.getOrNull() ?: return@mapNotNull null
            BrowsePart(
                id = o.getString("id"),
                kind = kind,
                source = o.optString("source", "strip"),
                style = runCatching { PartStyle.valueOf(o.getString("style")) }.getOrDefault(PartStyle.Row),
                title = o.optString("title", ""),
                count = o.optInt("count", 15),
                underline = o.optBoolean("underline", true),
                sourceNames = o.optBoolean("sourceNames", true),
                visible = o.optBoolean("visible", true),
                word = o.optString("word", ""),
                wide = o.optBoolean("wide", false),
                sort = runCatching { PartSort.valueOf(o.getString("sort")) }.getOrDefault(PartSort.Default),
                size = o.optInt("size", 1),
                columns = o.optInt("columns", 3),
                radius = o.optInt("radius", 10),
                showTitles = o.optBoolean("showTitles", true),
                badge = o.optBoolean("badge", true),
                titleSize = o.optInt("titleSize", 1),
                lineFull = o.optBoolean("lineFull", false),
                cardBg = o.optBoolean("cardBg", false),
            )
        }
    } catch (e: Exception) {
        emptyList()
    }
}

/** One thing shown inside a part: either a series (opens it) or an episode (plays it). */
class BrowseItem(
    val key: String,
    val title: String,
    val subtitle: String,
    val cover: Int,
    val progress: Float,
    val series: String,
    val play: Pair<List<VideoItem>, Int>?,
    val wide: Boolean,
    val stamp: Long = 0,
    val count: Int = 0,
    val badge: String = "",
)

// ======================================================================================
// Engine: turns a part + the library into items
// ======================================================================================

fun buildItems(
    part: BrowsePart,
    lib: Map<String, List<VideoItem>>,
    cats: List<Category>,
    stripCat: String?,
    favs: Set<String>,
    prefs: SharedPreferences,
): List<BrowseItem> {
    if (part.sort == PartSort.Default) return buildItemsRaw(part, lib, cats, stripCat, favs, prefs)
    val all = buildItemsRaw(part.copy(count = 500), lib, cats, stripCat, favs, prefs)
    val sorted = when (part.sort) {
        PartSort.Newest -> all.sortedByDescending { it.stamp }
        PartSort.Oldest -> all.sortedBy { it.stamp }
        PartSort.AZ -> all.sortedBy { it.title.lowercase() }
        PartSort.ZA -> all.sortedByDescending { it.title.lowercase() }
        PartSort.Biggest -> all.sortedByDescending { it.count }
        PartSort.Random -> all.shuffled(Random(System.currentTimeMillis() / 3_600_000L))
        PartSort.Default -> all
    }
    return sorted.take(part.count.coerceAtLeast(1))
}

private fun buildItemsRaw(
    part: BrowsePart,
    lib: Map<String, List<VideoItem>>,
    cats: List<Category>,
    stripCat: String?,
    favs: Set<String>,
    prefs: SharedPreferences,
): List<BrowseItem> {
    val catId = when (part.source) {
        "strip" -> stripCat
        "all" -> null
        else -> part.source
    }
    val cat = cats.firstOrNull { it.id == catId }
    if (catId != null && cat == null) return emptyList()

    val series: List<Pair<String, List<VideoItem>>> = lib.entries.mapNotNull { (n, eps) ->
        val e = if (cat == null) eps else eps.filter { cat.matches(it) }
        if (e.isEmpty()) null else n to e
    }
    val plays = Stats.allPlays(prefs)
    val n = part.count.coerceAtLeast(1)

    fun seriesItem(p: Pair<String, List<VideoItem>>) = BrowseItem(
        key = p.first, title = p.first, subtitle = "${p.second.size} videos",
        cover = seriesCover(p.second), progress = 0f, series = p.first, play = null, wide = false,
        stamp = p.second.maxOf { it.messageId }, count = p.second.size, badge = "${p.second.size}",
    )

    fun episodeItem(v: VideoItem, progress: Float): BrowseItem? {
        val eps = lib[v.series] ?: return null
        val idx = eps.indexOfFirst { it.messageId == v.messageId }
        if (idx < 0) return null
        return BrowseItem(
            key = "ep_${v.messageId}", title = v.title, subtitle = v.series,
            cover = if (v.thumbFileId != 0) v.thumbFileId else seriesCover(eps),
            progress = progress, series = v.series, play = eps to idx, wide = true,
            stamp = v.messageId, count = 1, badge = if (v.durationSec > 0) formatDuration(v.durationSec) else "",
        )
    }

    fun latest(p: Pair<String, List<VideoItem>>) = p.second.maxOf { it.messageId }

    return when (part.kind) {
        ShowKind.Popular -> series
            .sortedWith(compareByDescending<Pair<String, List<VideoItem>>> { plays[it.first] ?: 0 }.thenByDescending { it.second.size })
            .take(n).map { seriesItem(it) }

        ShowKind.Latest -> series.sortedByDescending { latest(it) }.take(n).map { seriesItem(it) }

        ShowKind.ForYou -> {
            val byMsg = lib.values.flatten().associateBy { it.messageId }
            val recent = Stats.history(prefs).take(8).mapNotNull { byMsg[it.msg]?.series }.distinct()
            val prefCats = cats.filter { c -> recent.any { s -> lib[s]?.any { c.matches(it) } == true } }
            val pool = series.filter { it.first !in recent }
            val liked = if (prefCats.isEmpty()) pool else pool.filter { (_, e) -> prefCats.any { c -> e.any { c.matches(it) } } }.ifEmpty { pool }
            val seed = System.currentTimeMillis() / 86_400_000L
            liked.shuffled(Random(seed)).take(n).map { seriesItem(it) }
        }

        ShowKind.SearchWord -> {
            val w = part.word.trim()
            if (w.isEmpty()) emptyList()
            else series
                .filter { (name, e) -> name.contains(w, true) || e.any { it.searchText.contains(w, true) || it.title.contains(w, true) } }
                .sortedByDescending { latest(it) }.take(n).map { seriesItem(it) }
        }

        ShowKind.Continue -> {
            val byMsg = lib.values.flatten().associateBy { it.messageId }
            val out = mutableListOf<BrowseItem>()
            for (h in Stats.history(prefs)) {
                val v = byMsg[h.msg] ?: continue
                val key = "pos_${v.chatId}_${v.messageId}"
                if (!prefs.contains(key)) continue
                if (cat != null && !cat.matches(v)) continue
                val pos = prefs.getLong(key, 0L)
                val progress = if (v.durationSec > 0) (pos / 1000f / v.durationSec).coerceIn(0f, 1f) else 0f
                episodeItem(v, progress)?.let { out.add(it) }
                if (out.size >= n) break
            }
            out
        }

        ShowKind.AddedLately -> series
            .flatMap { (name, e) -> e.map { name to it } }
            .sortedByDescending { it.second.messageId }
            .take(n).mapNotNull { episodeItem(it.second, 0f) }

        ShowKind.NotWatched -> series
            .filter { (plays[it.first] ?: 0) == 0 }
            .sortedByDescending { latest(it) }.take(n).map { seriesItem(it) }

        ShowKind.Categories -> emptyList()

        ShowKind.Category -> series.sortedByDescending { latest(it) }.take(n).map { seriesItem(it) }

        ShowKind.Favorites -> series
            .filter { it.first in favs }
            .sortedBy { it.first.lowercase() }.take(n).map { seriesItem(it) }
    }
}

// ======================================================================================
// Screen
// ======================================================================================

val LocalRepo = androidx.compose.runtime.staticCompositionLocalOf<TdRepo> { error("no repo") }

@Composable
fun BrowseScreen(vm: AppVm, onOpen: (String) -> Unit, onPlay: (List<VideoItem>, Int) -> Unit, goSettings: () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(LocalRepo provides vm.repo) { BrowseBody(vm, onOpen, onPlay, goSettings) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrowseBody(
    vm: AppVm,
    onOpen: (String) -> Unit,
    onPlay: (List<VideoItem>, Int) -> Unit,
    goSettings: () -> Unit,
) {
    val lib by vm.library.collectAsStateWithLifecycle()
    val chat by vm.mainChat.collectAsStateWithLifecycle()
    val chatTitle by vm.mainChatTitle.collectAsStateWithLifecycle()
    val cats by vm.categories.collectAsStateWithLifecycle()
    val tags by vm.tags.collectAsStateWithLifecycle()
    val allSources = remember(cats, tags) { cats + tags }
    val layout by vm.layout.collectAsStateWithLifecycle()
    val parts by vm.parts.collectAsStateWithLifecycle()
    val favs by vm.favorites.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()

    var editing by remember { mutableStateOf(false) }
    var stripCat by remember { mutableStateOf<String?>(null) }
    var sheetFor by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var pageDialog by remember { mutableStateOf(false) }
    var createType by remember { mutableStateOf<Int?>(null) }
    val series by vm.customSeries.collectAsStateWithLifecycle()
    val hashtags by produceState(emptyList<Pair<String, Int>>(), lib) {
        value = withContext(Dispatchers.Default) {
            val re = Regex("#[\\p{L}\\p{N}_]+")
            val m = HashMap<String, Int>()
            for (v in lib.values.flatten()) re.findAll(v.searchText).map { it.value.lowercase() }.distinct().forEach { m.merge(it, 1, Int::plus) }
            m.entries.sortedByDescending { it.value }.take(40).map { it.key to it.value }
        }
    }
    var topMenu by remember { mutableStateOf(false) }
    var hideEmpty by remember { mutableStateOf(vm.prefs.getBoolean("browse_hide_empty", true)) }
    var gap by remember { mutableStateOf(vm.prefs.getInt("browse_gap", 14)) }

    val computed by produceState<Map<String, List<BrowseItem>>?>(null, parts, lib, allSources, stripCat, favs) {
        value = withContext(Dispatchers.Default) {
            parts.associate { it.id to buildItems(it, lib, allSources, stripCat, favs, vm.prefs) }
        }
    }

    LaunchedEffect(chat) {
        if (chat != 0L) vm.ensureFresh()
    }
    BackHandler(enabled = editing) { editing = false }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(if (editing) "Edit Browse" else "Browse") },
            actions = {
                if (editing) {
                    IconButton(onClick = { adding = true }) { Icon(Icons.Filled.Add, "Add a part") }
                    Box {
                        IconButton(onClick = { moreMenu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                        DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                            DropdownMenuItem(text = { Text("Add channel") }, onClick = { createType = 0; moreMenu = false })
                            DropdownMenuItem(text = { Text("Add category") }, onClick = { createType = 1; moreMenu = false })
                            DropdownMenuItem(text = { Text("Add series") }, onClick = { createType = 2; moreMenu = false })
                            DropdownMenuItem(text = { Text("Page settings") }, onClick = { pageDialog = true; moreMenu = false })
                            DropdownMenuItem(text = { Text("Reset to default") }, onClick = { vm.resetParts(); moreMenu = false })
                        }
                    }
                    TextButton(onClick = { editing = false }) { Text("Done") }
                } else {
                    IconButton(onClick = { vm.refreshLibrary() }) { Icon(Icons.Filled.Refresh, "Refresh") }
                    IconButton(onClick = { editing = true }) { Icon(Icons.Filled.Edit, "Edit Browse") }
                    Box {
                        IconButton(onClick = { topMenu = true }) { Icon(Icons.Filled.MoreVert, "Menu") }
                        DropdownMenu(expanded = topMenu, onDismissRequest = { topMenu = false }) {
                            DropdownMenuItem(text = { Text("Add channel") }, onClick = { createType = 0; topMenu = false })
                            DropdownMenuItem(text = { Text("Add category") }, onClick = { createType = 1; topMenu = false })
                            DropdownMenuItem(text = { Text("Add series") }, onClick = { createType = 2; topMenu = false })
                            DropdownMenuItem(text = { Text("Edit Browse") }, onClick = { editing = true; topMenu = false })
                            DropdownMenuItem(text = { Text("Refresh") }, onClick = { vm.refreshLibrary(); topMenu = false })
                        }
                    }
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

        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            itemsIndexed(parts, key = { _, p -> p.id }, contentType = { _, _ -> "part" }) { index, part ->
                val items = computed?.get(part.id) ?: emptyList()
                if (computed != null && (editing || (part.visible && (!hideEmpty || items.isNotEmpty() || (part.kind == ShowKind.Categories && cats.isNotEmpty()))))) {
                    val sourceName = when (part.source) {
                        "strip" -> allSources.firstOrNull { it.id == stripCat }?.name ?: chatTitle
                        "all" -> chatTitle
                        else -> allSources.firstOrNull { it.id == part.source }?.name ?: "Missing channel or category"
                    }
                    Column(Modifier.padding(bottom = gap.dp)) {
                        if (editing) {
                            PartControlBar(
                                part = part,
                                canUp = index > 0,
                                canDown = index < parts.lastIndex,
                                onUp = { vm.movePart(part.id, -1) },
                                onDown = { vm.movePart(part.id, 1) },
                                onTune = { sheetFor = part.id },
                                onToggle = { vm.updatePart(part.copy(visible = !part.visible)) },
                                onDelete = { vm.removePart(part.id) },
                            )
                        }
                        Column(Modifier.alpha(if (part.visible) 1f else 0.4f)) {
                            PartContent(part, items, sourceName, cats, layout, stripCat, { stripCat = it }, onOpen, onPlay)
                        }
                    }
                }
            }

            if (editing) {
                item {
                    OutlinedButton(
                        onClick = { adding = true },
                        modifier = Modifier.fillMaxWidth().padding(16.dp).height(56.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Filled.Add, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Add a part")
                    }
                }
            }
        }
    }

    createType?.let { t ->
        CreateDialog(
            startType = t,
            channels = cats,
            categories = tags,
            series = series,
            hashtags = hashtags,
            copyPhoto = { vm.copyPhoto(it) },
            onCreate = { type, name, words, photo ->
                when (type) {
                    0 -> vm.saveCategory(Category(UUID.randomUUID().toString(), name, words, photo))
                    1 -> vm.addTag(name, words)
                    else -> vm.addSeries(name, words)
                }
            },
            onDelete = { type, id ->
                when (type) {
                    0 -> vm.deleteCategory(id)
                    1 -> vm.deleteTag(id)
                    else -> vm.deleteSeries(id)
                }
            },
            onClose = { createType = null },
        )
    }

    if (pageDialog) {
        AlertDialog(
            onDismissRequest = { pageDialog = false },
            title = { Text("Page settings") },
            confirmButton = { TextButton(onClick = { pageDialog = false }) { Text("Done") } },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Hide parts with nothing in them", Modifier.weight(1f))
                        Switch(hideEmpty, { hideEmpty = it; vm.prefs.edit().putBoolean("browse_hide_empty", it).apply() })
                    }
                    Text("Space between parts: $gap")
                    Slider(
                        value = gap.toFloat(),
                        onValueChange = { gap = it.toInt(); vm.prefs.edit().putInt("browse_gap", gap).apply() },
                        valueRange = 0f..40f,
                    )
                }
            },
        )
    }

    if (adding) {
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Add a part") },
            confirmButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    val opts: List<Pair<String, BrowsePart>> =
                        ShowKind.entries.filter { it != ShowKind.Category }.map { it.label to newPart(it) } +
                            cats.map { "Channel: ${it.name}" to newPart(ShowKind.Category).copy(source = it.id) } +
                            tags.map { "Category: ${it.name}" to newPart(ShowKind.Category).copy(source = it.id) }
                    for ((label, np) in opts) {
                        Text(
                            label,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.addPart(np)
                                    adding = false
                                    sheetFor = np.id
                                }
                                .padding(vertical = 14.dp),
                        )
                    }
                }
            },
        )
    }

    parts.firstOrNull { it.id == sheetFor }?.let { part ->
        PartSheet(
            part = part,
            cats = cats,
            tags = tags,
            onChange = { vm.updatePart(it) },
            onRemove = { vm.removePart(part.id); sheetFor = null },
            onDuplicate = { val d = part.copy(id = UUID.randomUUID().toString()); vm.addPart(d); sheetFor = d.id },
            onClose = { sheetFor = null },
        )
    }
}

// ======================================================================================
// Editing widgets
// ======================================================================================

@Composable
private fun PartControlBar(
    part: BrowsePart,
    canUp: Boolean,
    canDown: Boolean,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onTune: () -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        Modifier
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(38.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Text(part.kind.label.take(1), fontWeight = FontWeight.Bold) }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(if (part.kind == ShowKind.Category) "Collection" else part.kind.label, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(part.style.label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onUp, enabled = canUp) { Icon(Icons.Filled.KeyboardArrowUp, "Move up") }
        IconButton(onClick = onDown, enabled = canDown) { Icon(Icons.Filled.KeyboardArrowDown, "Move down") }
        IconButton(onClick = onTune) { Icon(painterResource(R.drawable.ic_tune), "Settings") }
        IconButton(onClick = onToggle) {
            Icon(painterResource(if (part.visible) R.drawable.ic_visibility else R.drawable.ic_visibility_off), "Show or hide")
        }
        IconButton(onClick = onDelete) { Icon(painterResource(R.drawable.ic_delete), "Remove") }
    }
}

@Composable
private fun <T> DropdownField(current: String, options: List<Pair<String, T>>, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { open = true }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(current, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(8.dp))
            Text("⇅", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for ((label, value) in options) {
                DropdownMenuItem(text = { Text(label) }, onClick = { onPick(value); open = false })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PartSheet(
    part: BrowsePart,
    cats: List<Category>,
    tags: List<Category>,
    onChange: (BrowsePart) -> Unit,
    onRemove: () -> Unit,
    onDuplicate: () -> Unit,
    onClose: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember(part.id) { mutableStateOf(part.title) }
    var word by remember(part.id) { mutableStateOf(part.word) }
    val sources = listOf("The one picked in the channel row" to "strip", "Everything" to "all") +
        cats.map { "Channel: ${it.name}" to it.id } + tags.map { "Category: ${it.name}" to it.id }
    val sourceLabel = sources.firstOrNull { it.second == part.source }?.first ?: "Missing category"

    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheetState) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(part.kind.label, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = onClose) { Text("Done") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Shows", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                val showsOptions = ShowKind.entries.filter { it != ShowKind.Category }.map { it.label to it.name } +
                    cats.map { "Channel: ${it.name}" to "cat:${it.id}" } + tags.map { "Category: ${it.name}" to "cat:${it.id}" }
                val showsLabel = if (part.kind == ShowKind.Category) {
                    ((cats + tags).firstOrNull { it.id == part.source }?.let { (if (it in cats) "Channel: " else "Category: ") + it.name } ?: "pick in Source")
                } else part.kind.label
                DropdownField(showsLabel, showsOptions) { v ->
                    if (v.startsWith("cat:")) onChange(part.copy(kind = ShowKind.Category, source = v.removePrefix("cat:")))
                    else onChange(part.copy(kind = ShowKind.valueOf(v), source = if (part.kind == ShowKind.Category) "strip" else part.source))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Source", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                DropdownField(sourceLabel, sources) { onChange(part.copy(source = it)) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Style", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                DropdownField(part.style.label, PartStyle.entries.map { it.label to it }) { onChange(part.copy(style = it)) }
            }
            if (part.kind == ShowKind.SearchWord) {
                OutlinedTextField(
                    word, { word = it; onChange(part.copy(word = it)) },
                    label = { Text("Word to search for") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
            }
            OutlinedTextField(
                title, { title = it; onChange(part.copy(title = it)) },
                label = { Text("Title") },
                placeholder = { Text(part.kind.label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("How many", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${part.count}",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f), RoundedCornerShape(50))
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
                Slider(
                    value = part.count.toFloat(),
                    onValueChange = { onChange(part.copy(count = it.toInt().coerceIn(1, 30))) },
                    valueRange = 1f..30f,
                    steps = 28,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Sort", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                DropdownField(part.sort.label, PartSort.entries.map { it.label to it }) { onChange(part.copy(sort = it)) }
            }
            ChipRow("Card size", listOf("Small", "Medium", "Large"), part.size) { onChange(part.copy(size = it)) }
            ChipRow("Heading size", listOf("Small", "Medium", "Large"), part.titleSize) { onChange(part.copy(titleSize = it)) }
            if (part.style == PartStyle.Grid) {
                ChipRow("Grid columns", listOf("2", "3", "4"), part.columns - 2) { onChange(part.copy(columns = it + 2)) }
            }
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Corner radius", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text("${part.radius}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = part.radius.toFloat(),
                    onValueChange = { onChange(part.copy(radius = it.toInt().coerceIn(0, 28))) },
                    valueRange = 0f..28f,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Show titles", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(part.showTitles, { onChange(part.copy(showTitles = it)) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Count and duration chips", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(part.badge, { onChange(part.copy(badge = it)) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Panel behind cards", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(part.cardBg, { onChange(part.copy(cardBg = it)) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Full-width line", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(part.lineFull, { onChange(part.copy(lineFull = it)) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Wide posters", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(part.wide, { onChange(part.copy(wide = it)) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Line under the title", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(part.underline, { onChange(part.copy(underline = it)) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Source names", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(part.sourceNames, { onChange(part.copy(sourceNames = it)) })
            }
            OutlinedButton(onClick = onDuplicate, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Duplicate") }
            Button(
                onClick = onRemove,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.error,
                ),
            ) {
                Icon(painterResource(R.drawable.ic_delete), null)
                Spacer(Modifier.width(8.dp))
                Text("Remove")
            }
        }
    }
}

// ======================================================================================
// Rendering of a part
// ======================================================================================

@Composable
private fun PartContent(
    part: BrowsePart,
    items: List<BrowseItem>,
    sourceName: String,
    cats: List<Category>,
    layout: LibraryLayout,
    stripCat: String?,
    onPickCat: (String?) -> Unit,
    onOpen: (String) -> Unit,
    onPlay: (List<VideoItem>, Int) -> Unit,
) {
    val click: (BrowseItem) -> Unit = { it.play?.let { (list, idx) -> onPlay(list, idx) } ?: onOpen(it.series) }
    val snapState = androidx.compose.foundation.lazy.rememberLazyListState()
    val label = part.title.ifBlank { if (part.kind == ShowKind.Category) sourceName else part.kind.label }

    Column(Modifier.padding(horizontal = 16.dp)) {
        Text(
            if (part.style == PartStyle.Spotlight && part.title.isBlank()) "$label on $sourceName" else label,
            fontSize = when (part.titleSize) { 0 -> 18.sp; 2 -> 30.sp; else -> 24.sp },
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (part.sourceNames) {
            Text(sourceName, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (part.underline) {
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier.then(if (part.lineFull) Modifier.fillMaxWidth() else Modifier.width(56.dp))
                    .height(3.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.primary),
            )
        }
        Spacer(Modifier.height(10.dp))
    }

    if (part.kind == ShowKind.Categories) {
        val size = circleSize(layout.catSize)
        val shape = if (layout.catShape == 1) RoundedCornerShape(size / 4) else CircleShape
        val shown = if (part.source == "strip" || part.source == "all") cats else cats.filter { it.id == part.source }
        if (shown.isEmpty()) {
            Text("Nothing here yet", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        } else {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(shown.take(part.count), key = { it.id }) { c ->
                    CategoryCircle(c.name, c.photo, size, shape, true, stripCat == c.id, { onPickCat(if (stripCat == c.id) null else c.id) }, null)
                }
            }
        }
        return
    }

    if (items.isEmpty()) {
        Text(
            "Nothing here yet",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        return
    }

    when (part.style) {
        PartStyle.Showcase -> LazyRow(
            state = snapState,
            flingBehavior = rememberSnapFlingBehavior(snapState),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(items, key = { _, it -> it.key }) { i, it -> ShowcaseCard(i + 1, it, part) { click(it) } }
        }

        PartStyle.Spotlight -> LazyRow(
            state = snapState,
            flingBehavior = rememberSnapFlingBehavior(snapState),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(items, key = { _, it -> it.key }) { i, it -> SpotlightCard(i + 1, part.kind.label, it, part) { click(it) } }
        }

        PartStyle.Chart -> Column {
            items.forEachIndexed { i, it ->
                Row(
                    Modifier.fillMaxWidth().clickable { click(it) }.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "%02d".format(i + 1),
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.width(60.dp),
                    )
                    CoverImage(it, modifier = Modifier.width(if (part.wide) 96.dp else 52.dp).aspectRatio(if (part.wide) 16f / 9f else 2f / 3f).clip(RoundedCornerShape(part.radius.dp)))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(it.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(it.subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }

        PartStyle.List -> Column {
            for (it in items) {
                Row(
                    Modifier.fillMaxWidth().clickable { click(it) }.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoverImage(
                        it,
                        modifier = Modifier.width(if (it.wide || part.wide) 110.dp else 56.dp).aspectRatio(if (it.wide || part.wide) 16f / 9f else 2f / 3f)
                            .clip(RoundedCornerShape(part.radius.dp)),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(it.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(it.subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        if (it.progress > 0f) {
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(progress = { it.progress }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }

        PartStyle.Row -> LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(items, key = { it.key }) { it ->
                val w = it.wide || part.wide
                val width = if (w) listOf(140, 176, 230)[part.size.coerceIn(0, 2)] else listOf(92, 116, 150)[part.size.coerceIn(0, 2)]
                ItemCard(it, part, w, Modifier.width(width.dp)) { click(it) }
            }
        }

        PartStyle.Grid -> Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val cols = part.columns.coerceIn(2, 4)
            for (chunk in items.chunked(cols)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (it in chunk) Box(Modifier.weight(1f)) { ItemCard(it, part, it.wide || part.wide, Modifier.fillMaxWidth()) { click(it) } }
                    repeat(cols - chunk.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun CoverImage(item: BrowseItem, modifier: Modifier, badge: Boolean = false, playIcon: Boolean = false) {
    val repo = LocalRepo.current
    Box(modifier) {
        TdImage(repo, item.cover, Modifier.fillMaxSize())
        if (playIcon && item.play != null) {
            Box(
                Modifier.align(Alignment.Center).size(34.dp).clip(CircleShape).background(Color(0x99000000)),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(R.drawable.ic_play), null, tint = Color.White, modifier = Modifier.size(22.dp)) }
        }
        if (badge && item.badge.isNotBlank()) {
            Text(
                item.badge,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(if (item.play != null) Alignment.BottomEnd else Alignment.TopEnd)
                    .padding(6.dp)
                    .background(Color(0xB3000000), RoundedCornerShape(50))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
        if (item.progress > 0f) {
            LinearProgressIndicator(
                progress = { item.progress },
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ItemCard(item: BrowseItem, part: BrowsePart, wide: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(part.radius.dp)
    Column(
        modifier
            .clip(shape)
            .then(if (part.cardBg) Modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)) else Modifier)
            .clickable(onClick = onClick),
    ) {
        CoverImage(
            item,
            modifier = Modifier.fillMaxWidth().aspectRatio(if (wide) 16f / 9f else 2f / 3f).clip(shape),
            badge = part.badge,
            playIcon = true,
        )
        if (part.showTitles) {
            Text(
                item.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp, bottom = if (item.wide) 0.dp else 4.dp),
            )
            if (item.wide) {
                Text(
                    item.subtitle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun SpotlightCard(rank: Int, kindLabel: String, item: BrowseItem, part: BrowsePart, onClick: () -> Unit) {
    val wide = part.wide
    val scale = listOf(0.85f, 1f, 1.15f)[part.size.coerceIn(0, 2)]
    Row(
        Modifier
            .width((if (wide) 400.dp else 340.dp) * scale)
            .height(190.dp)
            .clip(RoundedCornerShape((part.radius + 16).dp))
            .background(Color(0xFF15161B))
            .clickable(onClick = onClick),
    ) {
        Column(Modifier.weight(1f).fillMaxHeight().padding(18.dp), verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) { Text("$rank", fontWeight = FontWeight.Bold) }
                Spacer(Modifier.width(10.dp))
                Text(kindLabel, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.sp)
            }
            Spacer(Modifier.height(12.dp))
            Text(item.title, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text(
                item.subtitle,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            Modifier
                .padding(14.dp)
                .width(if (wide) 160.dp else 104.dp)
                .fillMaxHeight()
                .graphicsLayer { rotationZ = 4f }
                .clip(RoundedCornerShape(part.radius.dp + 6.dp)),
        ) { CoverImage(item, Modifier.fillMaxSize(), badge = part.badge) }
    }
}

@Composable
private fun ShowcaseCard(rank: Int, item: BrowseItem, part: BrowsePart, onClick: () -> Unit) {
    Box(
        Modifier
            .width(listOf(260, 320, 380)[part.size.coerceIn(0, 2)].dp)
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape((part.radius + 14).dp))
            .background(Color(0xFF15161B))
            .clickable(onClick = onClick),
    ) {
        CoverImage(item, Modifier.fillMaxSize(), playIcon = false)
        Box(
            Modifier.fillMaxSize().background(
                androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))),
            ),
        )
        Box(
            Modifier.padding(12.dp).size(32.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Text("$rank", fontWeight = FontWeight.Bold) }
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            if (part.showTitles) Text(item.title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (part.showTitles) Text(item.subtitle, fontSize = 12.sp, color = Color(0xFFDDDDDD), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ChipRow(label: String, options: List<String>, selected: Int, onPick: (Int) -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEachIndexed { i, o ->
                androidx.compose.material3.FilterChip(selected = i == selected, onClick = { onPick(i) }, label = { Text(o) })
            }
        }
    }
}

@Composable
private fun CreateDialog(
    startType: Int,
    channels: List<Category>,
    categories: List<Category>,
    series: List<Category>,
    hashtags: List<Pair<String, Int>>,
    copyPhoto: (android.net.Uri) -> String?,
    onCreate: (Int, String, String, String?) -> Unit,
    onDelete: (Int, String) -> Unit,
    onClose: () -> Unit,
) {
    var type by remember { mutableStateOf(startType) }
    var name by remember { mutableStateOf("") }
    var words by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<String?>(null) }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri -> if (uri != null) copyPhoto(uri)?.let { photo = it } }

    val typeNames = listOf("Channel", "Category", "Series")
    val hint = when (type) {
        0 -> "A channel is a studio or source shown as a photo circle."
        1 -> "A category groups videos by genre, like Solo or Group."
        else -> "A series gathers any videos with its tags under one name."
    }
    val existing = when (type) { 0 -> channels; 1 -> categories; else -> series }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Add ${typeNames[type].lowercase()}") },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onCreate(type, name.trim(), words.trim(), if (type == 0) photo else null); name = ""; words = ""; photo = null },
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Done") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    typeNames.forEachIndexed { i, n ->
                        androidx.compose.material3.FilterChip(selected = type == i, onClick = { type = i }, label = { Text(n) })
                    }
                }
                Text(hint, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (type == 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable {
                                    picker.launch(
                                        androidx.activity.result.PickVisualMediaRequest(
                                            androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly,
                                        ),
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            val p = photo
                            if (p != null) {
                                coil.compose.AsyncImage(java.io.File(p), null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            } else {
                                Text("Photo", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Text("Tap the circle to choose a photo", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    words, { words = it },
                    label = { Text("Tags, like #teamskeet #solo") },
                    placeholder = { Text("empty = #name") },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (hashtags.isNotEmpty()) {
                    Text("Tags found in your videos (tap to add)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for ((tag, n) in hashtags) {
                            androidx.compose.material3.AssistChip(
                                onClick = { words = if (words.isBlank()) tag else "$words $tag" },
                                label = { Text("$tag  $n") },
                            )
                        }
                    }
                }
                if (existing.isNotEmpty()) {
                    Text("Your ${typeNames[type].lowercase()}s", fontWeight = FontWeight.SemiBold)
                    for (t in existing) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(t.name)
                                if (t.keywords.isNotBlank()) Text(t.keywords, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onDelete(type, t.id) }) { Icon(painterResource(R.drawable.ic_delete), "Delete") }
                        }
                    }
                }
            }
        },
    )
}
