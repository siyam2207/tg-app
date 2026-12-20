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
