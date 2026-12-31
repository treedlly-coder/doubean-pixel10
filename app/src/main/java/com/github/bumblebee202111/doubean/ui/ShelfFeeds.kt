package com.github.bumblebee202111.doubean.ui

import android.content.Context
import androidx.compose.runtime.*
import com.github.bumblebee202111.doubean.data.*
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

internal data class ListKey(val section: Section, val lane: Int = 0)

internal class ShelfFeed {
    var titles by mutableStateOf(emptyList<Title>())
    var featured by mutableStateOf(emptyList<Title>())
    var error by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)
    var supplementing by mutableStateOf(false)
        private set
    var paging by mutableStateOf(false)
    var pageError by mutableStateOf(false)
    var offset by mutableIntStateOf(0)
    var restored = false
    var success: Long? = null
    var failed: Long? = null
    var daily: DailyPicks? = null

    fun replace(rows: List<Title>, time: Long, next: Int) {
        titles = rows
        offset = next
        success = time
        failed = null
        error = null
        pageError = false
    }

    suspend fun readFirstPage(read: suspend () -> List<Title>): List<Title> {
        var reason = "当前栏目暂无内容"
        val rows = try { read() }
        catch (cancel: CancellationException) { throw cancel }
        catch (e: Exception) {
            reason = e.readMessage()
            emptyList()
        }
        if (rows.isEmpty()) {
            failed = System.currentTimeMillis()
            error = reason
        }
        return rows
    }

    // A user-triggered repair may retry a stale tab after a second timeout there.
    // Reuse fresh rows. Catalog still enforces site-wide and path-specific limits.
    fun needsSupplement(now: Long, explicitRetry: Boolean) =
        needsShelfRead(now,success,if (explicitRetry) null else failed,false)

    suspend fun refreshDaily(section: Section, day: Long, manual: Boolean,
                             save: suspend (DailyPicks) -> Unit, read: suspend (Channel) -> List<Title>) {
        // Protect both the initial pass and a manual repair from the first
        // suspended save onwards. Do not block navigation or show a full-page spinner.
        if (supplementing) return
        supplementing = true
        try {
            mixDaily(section,day,manual,save,read)
        } finally {
            supplementing = false
        }
    }

    private suspend fun mixDaily(section: Section, day: Long, manual: Boolean,
                                 save: suspend (DailyPicks) -> Unit, read: suspend (Channel) -> List<Title>) {
        val last = daily
        val firstToday = last?.day != day
        val local = pickDaily(section,day,titles,emptyList(),last)
        featured = local.cards
        if (error != null) return

        suspend fun store(picks: DailyPicks) {
            if (daily == picks) return
            daily = picks
            featured = picks.cards
            save(picks)
        }
        // Consume the one manual retry before I/O. Navigating away cannot restart a pass.
        val retry = local.retryShelf.takeIf { manual }
        val staged = if (retry == null) local else local.copy(retryShelf = null)
        store(staged)
        if (!firstToday && retry == null) return
        var pending: String? = null
        val extras = dailyPools(section,day,titles,only = retry, onNetworkFailure = {
            if (firstToday) pending = it.shelf
        }, read = read)
        val mixed = when {
            extras.none { it.isNotEmpty() } -> staged
            firstToday -> pickDaily(section,day,titles,extras,last)
            else -> {
                // A full set of fallback cards would hide the recovered source. Keep
                // the earlier supplemental picks and the same three-day history.
                val kept = staged.cards.filter { it.id in staged.secondary }
                pickDaily(section,day,titles,listOf(kept) + extras,staged.copy(cards = emptyList()))
            }
        }
        store(mixed.copy(retryShelf = pending))
    }
}

// The ViewModel owns data, never an Activity or a background polling job.
// The visible panel owns the coroutine. Losing foreground cancels its reads.
internal class ShelfFeeds {
    private val pages = mutableMapOf<ListKey,ShelfFeed>()
    fun page(key: ListKey) = pages.getOrPut(key) { ShelfFeed() }

    suspend fun refresh(context: Context, key: ListKey, manual: Boolean, report: (String) -> Unit) {
        val feed = page(key)
        if (feed.paging || feed.loading || feed.supplementing) return
        val section = key.section
        val main = key.lane == 0
        val lane = section.channels[key.lane]
        val day = LocalDate.now().toEpochDay()
        feed.loading = true
        try {
            if (main && !feed.restored) {
                val disk = ShelfCache.read(context,section)
                feed.daily = ShelfCache.daily(context,section)
                feed.restored = true
                if (disk != null) {
                    feed.replace(disk.rows,disk.time,0)
                    feed.featured = pickDaily(section,day,disk.rows,emptyList(),feed.daily).cards
                }
            }
            if (needsShelfRead(System.currentTimeMillis(),feed.success,feed.failed,manual)) {
                var next = 0
                val rows = feed.readFirstPage {
                    if (main) Catalog.landing(section)
                    else Catalog.channel(section,lane,0) { next = it }
                }
                if (rows.isNotEmpty()) {
                    val unchanged = sameShelf(feed.titles,rows)
                    feed.replace(rows,System.currentTimeMillis(),next)
                    if (main) {
                        feed.featured = pickDaily(section,day,rows,emptyList(),feed.daily).cards
                        ShelfCache.put(context,section,rows)
                    }
                    if (manual) report(when {
                        !unchanged -> "刷新成功"
                        feed.daily?.takeIf { it.day == day }?.retryShelf != null -> "主列表已刷新"
                        else -> "已刷新，内容暂无变化"
                    })
                }
            }
        } finally {
            feed.loading = false
        }
        if (!main || feed.titles.isEmpty()) return

        val retry = feed.daily?.takeIf { manual && it.day == day }?.retryShelf
        feed.refreshDaily(section,day,manual,{ ShelfCache.saveDaily(context,section,it) }) { channel ->
            val other = page(ListKey(section,section.channels.indexOf(channel)))
            if (other.needsSupplement(System.currentTimeMillis(),retry == channel.shelf)) {
                delay(550)
                var next = 0
                val rows = withTimeoutOrNull(3500) {
                    Catalog.channel(section,channel,0) { next = it }
                } ?: throw java.net.SocketTimeoutException()
                if (rows.isNotEmpty()) other.replace(rows,System.currentTimeMillis(),next)
            }
            other.titles
        }
    }
}
