package com.siyam.tgapp

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

class AppVm(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("tgapp", 0)
    val repo = TdRepo(app)

    val auth get() = repo.authState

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

    fun refreshLibrary() {
        val id = _mainChat.value
        if (id == 0L) return
        run { _library.value = groupBySeries(repo.loadVideos(id)) }
    }
}
