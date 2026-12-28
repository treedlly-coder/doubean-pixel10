package com.github.bumblebee202111.doubean.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal enum class SortOrder { DEFAULT, HIGH, NEW }
internal data class Channel(val title: String, val shelf: String, val sort: SortOrder = SortOrder.DEFAULT) {
    val ranked get() = shelf.endsWith("_top250")
    val link get() = "https://m.douban.com/subject_collection/$shelf"
    fun arrange(rows: List<Title>): List<Title> = when (sort) {
        SortOrder.DEFAULT -> rows
        SortOrder.HIGH -> rows.filter { (it.score.toDoubleOrNull() ?: 0.0) >= 8.0 }
            .sortedByDescending { it.score.toDoubleOrNull() ?: 0.0 }
        SortOrder.NEW -> rows.filter { it.year.isNotBlank() || year.containsMatchIn(it.subtitle) }
            .sortedByDescending { it.year.ifBlank { year.find(it.subtitle)?.value.orEmpty() } }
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

internal suspend fun Catalog.channel(section: Section, lane: Channel, offset: Int, advance: (Int)->Unit = {}): List<Title> {
    require(lane in section.channels && offset in 0..249)
    if (lane.shelf == section.listId && offset == 0) return landing(section)
    val url = "https://m.douban.com/rexxar/api/v2/subject_collection/${lane.shelf}/items?start=$offset&count=${minOf(36,250-offset)}"
    val (rows,n) = withContext(Dispatchers.IO) {
        val raw = get(url,"https://m.douban.com/${section.name.lowercase()}/")
        val array = JSONObject(raw).apply { checkCatalogAccess() }.getJSONArray("subject_collection_items")
        collection(section,array).distinctBy { it.id } to array.length()
    }
    if (rows.isNotEmpty()) advance((offset+n).coerceAtMost(250))
    return rows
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
