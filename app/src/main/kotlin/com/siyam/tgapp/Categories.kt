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

fun Category.matches(v: VideoItem): Boolean {
    val keys = keywords.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf(name) }
    val hay = v.title + " " + v.series + " " + v.searchText
    return keys.any { hay.contains(it, ignoreCase = true) }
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
    /** 0 = automatic, otherwise a fixed number of columns. */
    val columns: Int = 0,
    /** 0 = poster (tall), 1 = wide (16:9), 2 = list. */
    val style: Int = 0,
    /** 0 = A-Z, 1 = most videos, 2 = newest. */
    val sort: Int = 0,
    /** 0 = small, 1 = medium, 2 = large category circles. */
    val catSize: Int = 1,
    val showCategories: Boolean = true,
    val showBadge: Boolean = true,
)

fun loadLayout(p: SharedPreferences) = LibraryLayout(
    columns = p.getInt("lay_columns", 0),
    style = p.getInt("lay_style", 0),
    sort = p.getInt("lay_sort", 0),
    catSize = p.getInt("lay_catsize", 1),
    showCategories = p.getBoolean("lay_showcats", true),
    showBadge = p.getBoolean("lay_badge", true),
)

fun saveLayout(p: SharedPreferences, l: LibraryLayout) {
    p.edit()
        .putInt("lay_columns", l.columns)
        .putInt("lay_style", l.style)
        .putInt("lay_sort", l.sort)
        .putInt("lay_catsize", l.catSize)
        .putBoolean("lay_showcats", l.showCategories)
        .putBoolean("lay_badge", l.showBadge)
        .apply()
}

fun sortSeries(list: List<Pair<String, List<VideoItem>>>, sort: Int): List<Pair<String, List<VideoItem>>> =
    when (sort) {
        1 -> list.sortedByDescending { it.second.size }
        2 -> list.sortedByDescending { p -> p.second.maxOf { it.messageId } }
        else -> list.sortedBy { it.first.lowercase() }
    }
