package com.siyam.tgapp

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** Tiny local watch statistics (play counts per series + recently watched episodes). */
object Stats {
    class Hist(val chat: Long, val msg: Long, val ts: Long)

    fun allPlays(p: SharedPreferences): Map<String, Int> {
        val o = try {
            JSONObject(p.getString("plays", "{}") ?: "{}")
        } catch (e: Exception) {
            JSONObject()
        }
        return o.keys().asSequence().associateWith { o.optInt(it, 0) }
    }

    fun history(p: SharedPreferences): List<Hist> {
        return try {
            val arr = JSONArray(p.getString("hist", "[]") ?: "[]")
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Hist(o.getLong("c"), o.getLong("m"), o.getLong("t"))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun recordPlay(p: SharedPreferences, v: VideoItem) {
        val plays = try {
            JSONObject(p.getString("plays", "{}") ?: "{}")
        } catch (e: Exception) {
            JSONObject()
        }
        plays.put(v.series, plays.optInt(v.series, 0) + 1)

        val list = history(p).filterNot { it.chat == v.chatId && it.msg == v.messageId }.toMutableList()
        list.add(0, Hist(v.chatId, v.messageId, System.currentTimeMillis()))
        val arr = JSONArray()
        for (h in list.take(200)) arr.put(JSONObject().put("c", h.chat).put("m", h.msg).put("t", h.ts))

        p.edit().putString("plays", plays.toString()).putString("hist", arr.toString()).apply()
    }
}
