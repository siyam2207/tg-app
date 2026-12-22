package com.siyam.tgapp

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class AppVm(app: Application) : AndroidViewModel(app) {

    val prefs = app.getSharedPreferences("tgapp", 0)
    val repo = TdRepo(app)

    val auth get() = repo.authState

    /** Lives here so an upload carries on while you use the other tabs. */
    val uploader = Uploader(app, repo, viewModelScope)

    private val _apiId = MutableStateFlow(prefs.getInt("api_id", 0))
    private val _apiHash = MutableStateFlow(prefs.getString("api_hash", "") ?: "")
    val apiId: StateFlow<Int> = _apiId
    val apiHash: StateFlow<String> = _apiHash

    private val _mainChat = MutableStateFlow(prefs.getLong("main_chat", 0L))
    val mainChat: StateFlow<Long> = _mainChat
    private val _mainChatTitle = MutableStateFlow(prefs.getString("main_chat_title", "") ?: "")
    val mainChatTitle: StateFlow<String> = _mainChatTitle

    private val _library = MutableStateFlow<Map<String, List<VideoItem>>>(emptyMap())
    val library: StateFlow<Map<String, List<VideoItem>>> = _library

    private val _chats = MutableStateFlow<List<Pair<Long, String>>>(emptyList())
    val chats: StateFlow<List<Pair<Long, String>>> = _chats

    private val _keepCache = MutableStateFlow(prefs.getBoolean("keep_cache", false))
    val keepCache: StateFlow<Boolean> = _keepCache

    fun setKeepCache(v: Boolean) {
        prefs.edit().putBoolean("keep_cache", v).apply()
        _keepCache.value = v
    }

    fun clearCache() = run { repo.clearCache() }

    /** Genre-style categories: a name plus keywords, no photo. Channels are the photo circles. */
    /** User-made series: videos carrying the series' #tag are grouped under its name. */
    private val _series = MutableStateFlow(decodeCategories(prefs.getString("custom_series", null)))
    val customSeries: StateFlow<List<Category>> = _series

    private var raw: List<VideoItem> = emptyList()

    private fun applySeries(list: List<VideoItem>): Map<String, List<VideoItem>> {
        val s = _series.value
        val l = if (s.isEmpty()) list else list.map { v -> s.firstOrNull { it.matches(v) }?.let { v.copy(series = it.name) } ?: v }
        return groupBySeries(mergeQualities(l))
    }

    private fun regroup() {
        viewModelScope.launch(Dispatchers.Default) { _library.value = applySeries(raw) }
    }

    fun addSeries(name: String, tags: String) {
        val n = name.trim()
        if (n.isEmpty()) return
        _series.value = _series.value + Category(java.util.UUID.randomUUID().toString(), n, tags.trim(), null)
        prefs.edit().putString("custom_series", encodeCategories(_series.value)).apply()
        regroup()
    }

    fun deleteSeries(id: String) {
        _series.value = _series.value.filter { it.id != id }
        prefs.edit().putString("custom_series", encodeCategories(_series.value)).apply()
        regroup()
    }

    private val _tags = MutableStateFlow(decodeCategories(prefs.getString("tags", null)))
    val tags: StateFlow<List<Category>> = _tags

    fun addTag(name: String, keywords: String) {
        val n = name.trim()
        if (n.isEmpty()) return
        _tags.value = _tags.value + Category(java.util.UUID.randomUUID().toString(), n, keywords.trim(), null)
        prefs.edit().putString("tags", encodeCategories(_tags.value)).apply()
    }

    fun deleteTag(id: String) {
        _tags.value = _tags.value.filter { it.id != id }
        prefs.edit().putString("tags", encodeCategories(_tags.value)).apply()
    }

    private val _categories = MutableStateFlow(decodeCategories(prefs.getString("categories", null)))
    val categories: StateFlow<List<Category>> = _categories

    private fun persistCategories() {
        prefs.edit().putString("categories", encodeCategories(_categories.value)).apply()
    }

    fun saveCategory(c: Category) {
        val old = _categories.value.firstOrNull { it.id == c.id }
        if (old?.photo != null && old.photo != c.photo) File(old.photo).delete()
        _categories.value = if (old == null) _categories.value + c else _categories.value.map { if (it.id == c.id) c else it }
        persistCategories()
    }

    fun moveCategory(id: String, delta: Int) {
        val l = _categories.value.toMutableList()
        val i = l.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j < 0 || j >= l.size) return
        l.add(j, l.removeAt(i))
        _categories.value = l
        persistCategories()
    }

    fun deleteCategory(id: String) {
        _categories.value.firstOrNull { it.id == id }?.photo?.let { File(it).delete() }
        _categories.value = _categories.value.filter { it.id != id }
        persistCategories()
    }

    /** Copies a picked image into private storage so it stays available after the picker permission ends. */
    fun copyPhoto(uri: android.net.Uri): String? = try {
        val app = getApplication<Application>()
        val f = File(app.filesDir, "cat_${System.currentTimeMillis()}.img")
        app.contentResolver.openInputStream(uri)?.use { input -> f.outputStream().use { out -> input.copyTo(out) } }
        f.absolutePath
    } catch (e: Exception) {
        null
    }

    private val _layout = MutableStateFlow(loadLayout(prefs))
    val layout: StateFlow<LibraryLayout> = _layout

    fun setLayout(l: LibraryLayout) {
        _layout.value = l
        saveLayout(prefs, l)
    }

    private fun loadParts(): List<BrowsePart> {
        val stored = decodeParts(prefs.getString("browse_parts", null))
        if (stored.isEmpty()) {
            prefs.edit().putBoolean("channels_part", true).apply()
            return defaultParts()
        }
        if (!prefs.getBoolean("channels_part", false)) {
            // one-time: the channel row moves from the top of Browse into a normal part
            val n = listOf(newPart(ShowKind.Categories).copy(title = "Channels", count = 30)) + stored
            prefs.edit().putBoolean("channels_part", true).putString("browse_parts", encodeParts(n)).apply()
            return n
        }
        return stored
    }

    private val _parts = MutableStateFlow(loadParts())
    val parts: StateFlow<List<BrowsePart>> = _parts

    private fun setParts(l: List<BrowsePart>) {
        _parts.value = l
        prefs.edit().putString("browse_parts", encodeParts(l)).apply()
    }

    fun addPart(p: BrowsePart) = setParts(_parts.value + p)
    fun updatePart(p: BrowsePart) = setParts(_parts.value.map { if (it.id == p.id) p else it })
    fun removePart(id: String) = setParts(_parts.value.filterNot { it.id == id })
    fun resetParts() = setParts(defaultParts())
    fun movePart(id: String, delta: Int) {
        val l = _parts.value.toMutableList()
        val i = l.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in l.indices) return
        val x = l.removeAt(i)
        l.add(j, x)
        setParts(l)
    }

    private val _favorites = MutableStateFlow(prefs.getStringSet("favs", emptySet()) ?: emptySet())
    val favorites: StateFlow<Set<String>> = _favorites

    fun toggleFavorite(name: String) {
        val n = _favorites.value.toMutableSet()
        if (!n.add(name)) n.remove(name)
        _favorites.value = n
        prefs.edit().putStringSet("favs", HashSet(n)).apply()
    }

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    val hasCreds: Boolean get() = _apiId.value != 0 && _apiHash.value.isNotBlank()

    init {
        if (hasCreds) repo.start(_apiId.value, _apiHash.value)
    }

    fun saveCreds(id: Int, hash: String) {
        prefs.edit().putInt("api_id", id).putString("api_hash", hash.trim()).apply()
        _apiId.value = id
        _apiHash.value = hash.trim()
        repo.start(id, hash.trim())
    }

    fun clearError() { _error.value = null }

    private fun run(block: suspend () -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            try {
                block()
            } catch (e: Exception) {
                _error.value = e.message ?: e.toString()
            } finally {
                _busy.value = false
            }
        }
    }

    fun sendPhone(p: String) = run { repo.sendPhone(p.trim()) }
    fun sendCode(c: String) = run { repo.sendCode(c.trim()) }
    fun sendPassword(p: String) = run { repo.sendPassword(p) }

    fun loadChatList() = run { _chats.value = repo.listChats() }

    fun pickChat(id: Long, title: String) {
        prefs.edit().putLong("main_chat", id).putString("main_chat_title", title).apply()
        _mainChat.value = id
        _mainChatTitle.value = title
        refreshLibrary()
    }

    private var refreshed = false

    /** Refreshes the library once per app start (the cached copy shows instantly meanwhile). */
    fun ensureFresh() {
        if (refreshed) return
        refreshed = true
        refreshLibrary()
    }

    private val cacheFile get() = File(getApplication<Application>().filesDir, "library.json")

    init {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val f = cacheFile
                val chat = _mainChat.value
                if (chat != 0L && f.exists() && _library.value.isEmpty()) {
                    val vids = decodeVideos(chat, f.readText())
                    if (_library.value.isEmpty()) {
                        raw = vids
                        _library.value = applySeries(vids)
                    }
                }
            } catch (e: Exception) {
                // a bad cache is simply ignored
            }
        }
    }

    fun refreshLibrary() {
        val id = _mainChat.value
        if (id == 0L) return
        refreshed = true
        run {
            val videos = repo.loadVideos(id)
            raw = videos
            val grouped = withContext(Dispatchers.Default) { applySeries(videos) }
            _library.value = grouped
            withContext(Dispatchers.IO) {
                try {
                    cacheFile.writeText(encodeVideos(id, videos))
                } catch (e: Exception) {
                    // cache is best effort
                }
            }
        }
    }
}
