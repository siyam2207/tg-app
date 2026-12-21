package com.siyam.tgapp

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** A user-made library category (e.g. a studio / channel) shown as a round photo at the top of the library. */
data class Category(
    val id: String,
    val name: String,
    /** Comma-separated words matched against a video's title, caption, file name and series. Empty = use [name]. */
    val keywords: String,
    /** Absolute path of the chosen photo inside the app's private storage, or null. */
    val photo: String?,
)

private val TAG_CHAR = Regex("[\\p{L}\\p{N}_]")

/** True when [hay] contains the whole hashtag [tag] (like "#solo"), not just the start of a longer one. */
private fun hasHashtag(hay: String, tag: String): Boolean {
    var from = 0
    while (true) {
        val i = hay.indexOf(tag, from, ignoreCase = true)
        if (i < 0) return false
        val end = i + tag.length
        if (end >= hay.length || !TAG_CHAR.matches(hay[end].toString())) return true
        from = i + 1
    }
}

/**
 * Matches by #hashtag (whole tag) or plain words. With nothing typed it uses "#name" (spaces removed) and the name itself.
 */
private val keyCache = java.util.concurrent.ConcurrentHashMap<String, List<String>>()
private val WS = Regex("\\s+")

private fun Category.keys(): List<String> = keyCache.getOrPut(name + "\u0000" + keywords) {
    keywords.split(',', ';')
        .flatMap { p -> if ('#' in p) p.trim().split(WS) else listOf(p.trim()) }
        .filter { it.isNotEmpty() }
        .let { if (it.isEmpty()) listOf("#" + name.replace(" ", ""), name) else it }
}

fun Category.matches(v: VideoItem): Boolean {
    val hay = v.title + " " + v.series + " " + v.searchText
    return keys().any { k -> if (k.startsWith("#")) hasHashtag(hay, k) else hay.contains(k, ignoreCase = true) }
}
}

fun encodeCategories(list: List<Category>): String {
    val arr = JSONArray()
    for (c in list) {
        arr.put(
            JSONObject()
                .put("id", c.id)
                .put("name", c.name)
                .put("keywords", c.keywords)
                .put("photo", c.photo ?: JSONObject.NULL),
        )
    }
    return arr.toString()
}

fun decodeCategories(s: String?): List<Category> {
    if (s.isNullOrBlank()) return emptyList()
    return try {
        val arr = JSONArray(s)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Category(
                id = o.getString("id"),
                name = o.getString("name"),
                keywords = o.optString("keywords", ""),
                photo = if (o.isNull("photo")) null else o.getString("photo"),
            )
        }
    } catch (e: Exception) {
        emptyList()
    }
}

/** How the library is drawn. Everything here is user-adjustable from the Display dialog. */
data class LibraryLayout(
    // grid
    /** 0 = automatic, otherwise a fixed number of columns. */
    val columns: Int = 0,
    /** 0 = poster (tall), 1 = wide (16:9), 2 = list. */
    val style: Int = 0,
    /** 0 = A-Z, 1 = most videos, 2 = newest. */
    val sort: Int = 0,
    /** 0 = compact, 1 = normal, 2 = roomy. */
    val spacing: Int = 1,
    // cards
    /** 0 = sharp, 1 = rounded, 2 = very round. */
    val cornerRadius: Int = 1,
    /** 0 = on the picture, 1 = below the picture, 2 = hidden. */
    val titleMode: Int = 0,
    val showBadge: Boolean = true,
    // categories
    val showCategories: Boolean = true,
    /** 0 = small, 1 = medium, 2 = large. */
    val catSize: Int = 1,
    /** 0 = circle, 1 = rounded square. */
    val catShape: Int = 0,
    val showCatLabels: Boolean = true,
    val showCatCount: Boolean = false,
    val showAllChip: Boolean = true,
    val hideEmptyCats: Boolean = false,
    // episodes
    /** 0 = first episode on top, 1 = latest on top. */
    val epOrder: Int = 0,
    val epThumbs: Boolean = true,
    // theme
    val accent: Int = 0,
    val amoled: Boolean = false,
    /** Custom accent as #RRGGBB; empty = use the preset. */
    val accentHex: String = "",
    val fontScale: Float = 1f,
)

fun loadLayout(p: SharedPreferences): LibraryLayout {
    val d = LibraryLayout()
    return LibraryLayout(
        columns = p.getInt("lay_columns", d.columns),
        style = p.getInt("lay_style", d.style),
        sort = p.getInt("lay_sort", d.sort),
        spacing = p.getInt("lay_spacing", d.spacing),
        cornerRadius = p.getInt("lay_radius", d.cornerRadius),
        titleMode = p.getInt("lay_titlemode", d.titleMode),
        showBadge = p.getBoolean("lay_badge", d.showBadge),
        showCategories = p.getBoolean("lay_showcats", d.showCategories),
        catSize = p.getInt("lay_catsize", d.catSize),
        catShape = p.getInt("lay_catshape", d.catShape),
        showCatLabels = p.getBoolean("lay_catlabels", d.showCatLabels),
        showCatCount = p.getBoolean("lay_catcount", d.showCatCount),
        showAllChip = p.getBoolean("lay_allchip", d.showAllChip),
        hideEmptyCats = p.getBoolean("lay_hideempty", d.hideEmptyCats),
        epOrder = p.getInt("lay_eporder", d.epOrder),
        epThumbs = p.getBoolean("lay_epthumbs", d.epThumbs),
        accent = p.getInt("lay_accent", d.accent),
        amoled = p.getBoolean("lay_amoled", d.amoled),
        accentHex = p.getString("lay_accenthex", d.accentHex) ?: "",
        fontScale = p.getFloat("lay_fontscale", d.fontScale),
    )
}

fun saveLayout(p: SharedPreferences, l: LibraryLayout) {
    p.edit()
        .putInt("lay_columns", l.columns)
        .putInt("lay_style", l.style)
        .putInt("lay_sort", l.sort)
        .putInt("lay_spacing", l.spacing)
        .putInt("lay_radius", l.cornerRadius)
        .putInt("lay_titlemode", l.titleMode)
        .putBoolean("lay_badge", l.showBadge)
        .putBoolean("lay_showcats", l.showCategories)
        .putInt("lay_catsize", l.catSize)
        .putInt("lay_catshape", l.catShape)
        .putBoolean("lay_catlabels", l.showCatLabels)
        .putBoolean("lay_catcount", l.showCatCount)
        .putBoolean("lay_allchip", l.showAllChip)
        .putBoolean("lay_hideempty", l.hideEmptyCats)
        .putInt("lay_eporder", l.epOrder)
        .putBoolean("lay_epthumbs", l.epThumbs)
        .putInt("lay_accent", l.accent)
        .putBoolean("lay_amoled", l.amoled)
        .putString("lay_accenthex", l.accentHex)
        .putFloat("lay_fontscale", l.fontScale)
        .apply()
}

fun sortSeries(list: List<Pair<String, List<VideoItem>>>, sort: Int): List<Pair<String, List<VideoItem>>> =
    when (sort) {
        1 -> list.sortedByDescending { it.second.size }
        2 -> list.sortedByDescending { p -> p.second.maxOf { it.messageId } }
        else -> list.sortedBy { it.first.lowercase() }
    }
