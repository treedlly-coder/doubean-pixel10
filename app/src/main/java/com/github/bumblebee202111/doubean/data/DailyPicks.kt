package com.github.bumblebee202111.doubean.data

import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

internal const val SHELF_FRESH_MS = 2 * 60 * 60 * 1000L

// A manual action always goes through Catalog's normal access checks. No automatic timer.
internal fun needsShelfRead(now: Long, success: Long?, failed: Long?, manual: Boolean): Boolean {
    if (manual) return true
    if (failed != null && now - failed in 0L until 5 * 60_000L) return false
    return success == null || now - success !in 0L until SHELF_FRESH_MS
}

internal fun sameShelf(a: List<Title>, b: List<Title>) =
    a.size == b.size && a.indices.all { i ->
        val x = a[i]
        val y = b[i]
        // Only a visible change to the compact count should affect refresh feedback.
        x.page == y.page && x.title == y.title && x.score == y.score &&
            (x.score.isBlank() || x.votes == y.votes || ratingCountText(x.votes) == ratingCountText(y.votes)) &&
            x.image == y.image && x.subtitle == y.subtitle && x.year == y.year
    }

internal fun Section.dailyChannels(day: Long): List<Channel> {
    val lanes = channels
    return when (this) {
        Section.BOOK -> listOf(lanes[1], lanes[if (day % 2L == 0L) 2 else 3])
        Section.MOVIE -> listOf(lanes[1])
        // Recent TV is a different ordering of tv_hot, not a second network request.
        Section.TV -> listOf(lanes[1])
    }
}

// Public cards, three days of IDs and at most one pending supplemental source.
internal data class DailyPicks(
    val day: Long,
    val cards: List<Title>,
    val previous: Map<Long, List<String>>,
    val secondary: Set<String> = emptySet(),
    val retryShelf: String? = null
) {
    fun encode(): String {
        val days = JSONObject()
        previous.forEach { (date, ids) -> days.put(date.toString(), JSONArray(ids)) }
        return JSONObject(ShelfCache.encode(cards)).put("day", day)
            .put("previous", days).put("secondary", JSONArray(secondary))
            .put("retryShelf", retryShelf).toString()
    }

    companion object {
        fun decode(section: Section, raw: String): DailyPicks {
            val json = JSONObject(raw)
            val day = json.getLong("day")
            val days = json.getJSONObject("previous")
            fun ids(values: JSONArray) = List(minOf(values.length(),4)) { values.getString(it) }
            val history = buildMap {
                for (date in (day-3) until day) days.optJSONArray(date.toString())?.let { put(date,ids(it)) }
            }
            val retry = json.optString("retryShelf").takeIf { id ->
                id != section.listId && section.dailyChannels(day).any { it.shelf == id }
            }
            return DailyPicks(day, Catalog.collection(section,raw).filter { it.image != null }.take(4),
                history, ids(json.getJSONArray("secondary")).toSet(), retry)
        }
    }
}

internal fun pickDaily(section: Section, day: Long, primary: List<Title>, extras: List<List<Title>>,
                       last: DailyPicks?): DailyPicks {
    val count = if (section == Section.BOOK) 3 else 4
    val history = last?.previous.orEmpty().toMutableMap()
    if (last != null && last.day != day) history[last.day] = last.cards.map { it.id }
    history.keys.retainAll { it in (day-3) until day }
    val lastShown = mutableMapOf<String, Long>()
    for ((date,ids) in history) for (id in ids) lastShown[id] = maxOf(lastShown[id] ?: Long.MIN_VALUE,date)
    val current = primary.associateBy { it.id }
    val picks = linkedMapOf<String,Title>()
    // Refresh data for unchanged cards, but replace any title removed from the primary list.
    if (last?.day == day) for (card in last.cards) {
        val row = current[card.id] ?: card.takeIf { it.id in last.secondary }
        if (row?.image != null) picks[row.id] = row
    }
    val main = if (section == Section.BOOK) primary.sortedByDescending { it.score.isNotEmpty() } else primary
    val pools = (listOf(main) + extras).map { group ->
        group.filter { it.section == section && it.image != null }.distinctBy { it.id }
    }
    // One per source per pass. Exhaust fresh titles across all sources before recycling.
    for (seen in listOf<Long?>(null) + history.keys.sorted()) {
        do {
            val before = picks.size
            for (pool in pools) {
                if (picks.size >= count) break
                val row = pool.firstOrNull { it.id !in picks && lastShown[it.id] == seen } ?: continue
                picks[row.id] = row
            }
        } while (picks.size > before && picks.size < count)
        if (picks.size >= count) break
    }
    val cards = picks.values.take(count)
    return DailyPicks(day,cards,history,cards.map { it.id }.filterNot { it in current }.toSet(),
        last?.takeIf { it.day == day }?.retryShelf)
}

// One optional pass after the first paint. A rejected source stops the pass.
internal suspend fun dailyPools(section: Section, day: Long, primary: List<Title>,
                               only: String? = null, onNetworkFailure: (Channel) -> Unit = {},
                               read: suspend (Channel) -> List<Title>): List<List<Title>> {
    val result = mutableListOf<List<Title>>()
    for (lane in section.dailyChannels(day)) {
        if (only != null && lane.shelf != only) continue
        try {
            val rows = if (lane.shelf == section.listId) primary else read(lane)
            result.add(lane.arrange(rows))
        } catch (cancel: CancellationException) { throw cancel }
        catch (e: Exception) {
            if (e is java.io.IOException && e !is CatalogHttp && !e.accessLimited()) onNetworkFailure(lane)
            break
        }
    }
    return result
}
