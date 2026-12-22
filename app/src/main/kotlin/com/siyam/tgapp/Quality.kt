package com.siyam.tgapp

/** Qualities the uploader can make, by the short side of the picture. */
val UPLOAD_QUALITIES = listOf(720, 480, 360, 240)

private val QUALITY_TAG = Regex("#(\\d{3,4})p(?![\\p{L}\\p{N}_])", RegexOption.IGNORE_CASE)
private val ANY_TAG = Regex("#[\\p{L}\\p{N}_]+")

/** The number in a "#720p" caption tag, or 0 when the video has none. */
fun VideoItem.quality(): Int = QUALITY_TAG.find(searchText)?.groupValues?.get(1)?.toIntOrNull() ?: 0

/** Copies of one video share the title and every hashtag except the quality one. */
private fun VideoItem.copyKey(): String {
    val tags = ANY_TAG.findAll(QUALITY_TAG.replace(searchText, ""))
        .map { it.value.lowercase() }.toSortedSet()
    return "$chatId|${title.trim().lowercase()}|$tags"
}

/** Folds the quality copies of a video into one entry. Videos without a quality tag stay as they are. */
fun mergeQualities(items: List<VideoItem>): List<VideoItem> {
    val (tagged, plain) = items.partition { it.quality() > 0 }
    val merged = tagged.groupBy { it.copyKey() }.values.map { copies ->
        val best = copies.groupBy { it.quality() }
            .map { (_, same) -> same.maxByOrNull { it.messageId }!! }
            .sortedByDescending { it.quality() }
        best.first().copy(variants = best)
    }
    return plain + merged
}

/** The copy to play: the best one not above [wanted] (0 = highest), else the smallest. */
fun VideoItem.variantFor(wanted: Int): VideoItem {
    if (variants.isEmpty()) return this
    if (wanted <= 0) return variants.first()
    return variants.firstOrNull { it.quality() <= wanted } ?: variants.last()
}
