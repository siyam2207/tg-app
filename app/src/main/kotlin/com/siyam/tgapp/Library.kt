package com.siyam.tgapp

data class VideoItem(
    val chatId: Long,
    val messageId: Long,
    val fileId: Int,
    val size: Long,
    val title: String,
    val series: String,
    val episode: Int?,
    val durationSec: Int,
    val thumbFileId: Int = 0,
    /** Caption + file name, used to match categories. */
    val searchText: String = "",
    /** All quality copies of this video, best first. Empty when there is only one. Not cached. */
    val variants: List<VideoItem> = emptyList(),
)

private val EPISODE_RE = Regex(
    """^(.*?)[\s._\-:]*(?:S\d+\s*)?(?:E|Ep|Episode)[\s._\-]*0*(\d+)\b""",
    RegexOption.IGNORE_CASE,
)

/** Splits "Show Name - E05" / "Show.Name.S01E05" into ("Show Name", 5). Falls back to ("Other", null). */
fun parseSeries(label: String): Pair<String, Int?> {
    val m = EPISODE_RE.find(label)
    if (m != null) {
        val name = m.groupValues[1].replace('.', ' ').replace('_', ' ').trim().trimEnd('-', ':', ' ')
        val ep = m.groupValues[2].toIntOrNull()
        if (name.isNotBlank() && ep != null) return name to ep
    }
    return "Other" to null
}

fun groupBySeries(items: List<VideoItem>): Map<String, List<VideoItem>> =
    items.groupBy { it.series }
        .toSortedMap(String.CASE_INSENSITIVE_ORDER)
        .mapValues { (_, eps) -> eps.sortedWith(compareBy({ it.episode ?: Int.MAX_VALUE }, { it.title })) }

fun formatDuration(sec: Int): String {
    if (sec <= 0) return ""
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

fun encodeVideos(chat: Long, items: Collection<VideoItem>): String {
    val arr = org.json.JSONArray()
    for (v in items) {
        arr.put(
            org.json.JSONArray()
                .put(v.chatId).put(v.messageId).put(v.fileId).put(v.size).put(v.title).put(v.series)
                .put(v.episode ?: -1).put(v.durationSec).put(v.thumbFileId).put(v.searchText),
        )
    }
    return org.json.JSONObject().put("chat", chat).put("items", arr).toString()
}

fun decodeVideos(chat: Long, text: String): List<VideoItem> {
    val o = org.json.JSONObject(text)
    if (o.optLong("chat") != chat) return emptyList()
    val arr = o.getJSONArray("items")
    val out = ArrayList<VideoItem>(arr.length())
    for (i in 0 until arr.length()) {
        val a = arr.getJSONArray(i)
        out.add(
            VideoItem(
                chatId = a.getLong(0), messageId = a.getLong(1), fileId = a.getInt(2), size = a.getLong(3),
                title = a.getString(4), series = a.getString(5),
                episode = a.getInt(6).takeIf { it >= 0 }, durationSec = a.getInt(7),
                thumbFileId = a.getInt(8), searchText = a.getString(9),
            ),
        )
    }
    return out
}
