package com.github.bumblebee202111.doubean.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal enum class SortOrder { DEFAULT, HIGH, NEW }
internal data class Channel(val title: String, val shelf: String, val sort: SortOrder = SortOrder.DEFAULT) {
    val ranked get() = shelf.endsWith("_top250")
    val link get() = "https://m.douban.com/subject_collection/$shelf"
    fun yearOf(row: Title) = row.year.ifBlank { year.find(row.subtitle)?.value.orEmpty() }
    fun arrange(rows: List<Title>): List<Title> = when (sort) {
        SortOrder.DEFAULT -> rows
        SortOrder.HIGH -> rows.filter { (it.score.toDoubleOrNull() ?: 0.0) >= 8.0 }
            .sortedByDescending { it.score.toDoubleOrNull() ?: 0.0 }
        SortOrder.NEW -> rows.filter { it.year.isNotBlank() || year.containsMatchIn(it.subtitle) }
            .sortedByDescending { yearOf(it) }
    }
    private companion object { val year = Regex("""\b(?:19|20)\d\d\b""") }
}
internal val Section.channels: List<Channel> get() =
    listOf(Channel(label,listId)) + when (this) {
        Section.BOOK -> listOf(Channel("近期热门","book_hot"), Channel("虚构","book_fiction"),
            Channel("非虚构","book_nonfiction"), Channel("高分","book_top250",SortOrder.HIGH),
            Channel("Top250","book_top250"))
        Section.MOVIE -> listOf(Channel("近期热门","movie_hot_gaia"), Channel("高分","movie_top250",SortOrder.HIGH),
            Channel("Top250","movie_top250"), Channel("即将上映","movie_soon"))
        Section.TV -> listOf(Channel("近期新剧","tv_hot",SortOrder.NEW),Channel("高分","tv_hot",SortOrder.HIGH),
            Channel("国产剧","tv_domestic"), Channel("美剧","tv_american"),Channel("日剧","tv_japanese"),Channel("韩剧","tv_korean"))
    }

// next is an offset into the *source*, independent of invalid rows, filtering and hero cards.
internal data class ShelfCursor(val next: Int, val end: Boolean = false, val stalled: Boolean = false)

internal fun Catalog.page(section: Section, lane: Channel, offset: Int, raw: String,
                          advance: (ShelfCursor) -> Unit): List<Title> {
    val json = JSONObject(raw).apply { checkCatalogAccess() }
    val items = json.getJSONArray("subject_collection_items")
    val count = items.length()
    val start = json.optInt("start", offset)
    val total = json.optInt("total", -1)
    val limit = if (lane.ranked) 250 else Int.MAX_VALUE
    val next = minOf(offset.toLong() + count,limit.toLong()).toInt()
    val stalled = start != offset || (count > 0 && next <= offset)
    val end = !stalled && (count == 0 || next == limit || (total > 0 && next >= total))
    advance(ShelfCursor(if (stalled) offset else next,end,stalled))
    if (stalled) return emptyList()
    val range = if (count <= limit-offset) items else JSONArray().apply {
        for (i in 0 until limit-offset) put(items.opt(i))
    }
    return collection(section,range).distinctBy { it.id }
}

internal suspend fun Catalog.channel(section: Section, lane: Channel, offset: Int,
                                     advance: (ShelfCursor) -> Unit = {}): List<Title> {
    require(lane in section.channels && offset >= 0 && (!lane.ranked || offset < 250))
    val count = if (lane.ranked) minOf(36,250-offset) else 36
    val url = "https://m.douban.com/rexxar/api/v2/subject_collection/${lane.shelf}/items?start=$offset&count=$count"
    return withContext(Dispatchers.IO) {
        val raw = get(url,"https://m.douban.com/${section.name.lowercase()}/")
        page(section,lane,offset,raw,advance)
    }
}

internal suspend fun Catalog.related(subject: Title): List<Title> = withContext(Dispatchers.IO) {
    val type = subject.section.name.lowercase()
    val base = "https://m.douban.com"
    val raw = get("$base/rexxar/api/v2/$type/${subject.id}/recommendations?count=8", "$base/$type/subject/${subject.id}/")
    parseRelated(subject, JSONArray(raw))
}

internal fun Catalog.parseRelated(subject: Title, rows: JSONArray): List<Title> = buildList<Title> {
    for (i in 0 until minOf(12,rows.length())) {
        val obj = rows.optJSONObject(i) ?: continue
        val section = Section.entries.find { it.name.equals(obj.field("type"),true) } ?: continue
        if (section.site != subject.section.site || obj.optString("id") == subject.id) continue
        collectionTitle(section,obj)?.let { add(it) }
    }
}.distinctBy { it.page }

// Only remove titles that are actually displayed above the grid.
internal fun showcase(section:Section,rows:List<Title>):List<Title> {
    val available=rows.filter { it.image!=null }.distinctBy { it.page }
    return if (section==Section.BOOK) available.sortedByDescending { it.score.isNotEmpty() }.take(3)
        else available.take(4)
}
