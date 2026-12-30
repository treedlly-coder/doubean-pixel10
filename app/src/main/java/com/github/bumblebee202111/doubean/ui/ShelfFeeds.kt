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
    var paging by mutableStateOf(false)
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
    }
}

// The ViewModel owns data, never an Activity or a background polling job.
// The visible panel owns the coroutine. Losing foreground cancels its reads.
internal class ShelfFeeds {
    private val pages = mutableMapOf<ListKey,ShelfFeed>()
    fun page(key: ListKey) = pages.getOrPut(key) { ShelfFeed() }

    suspend fun refresh(context: Context, key: ListKey, manual: Boolean, report: (String) -> Unit) {
        val feed = page(key)
        if (feed.paging || feed.loading) return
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
                val rows = try {
                    if (main) Catalog.landing(section)
                    else Catalog.channel(section,lane,0) { next = it }
                } catch (cancel: CancellationException) { throw cancel }
                catch (e: Exception) {
                    feed.failed = System.currentTimeMillis()
                    feed.error = e.readMessage()
                    emptyList()
                }
                if (rows.isNotEmpty()) {
                    val unchanged = sameShelf(feed.titles,rows)
                    feed.replace(rows,System.currentTimeMillis(),next)
                    if (main) {
                        feed.featured = pickDaily(section,day,rows,emptyList(),feed.daily).cards
                        ShelfCache.put(context,section,rows)
                    }
                    if (manual) report(if (unchanged) "已刷新，内容暂无变化" else "刷新成功")
                } else if (feed.error == null) {
                    feed.failed = System.currentTimeMillis()
                    feed.error = "当前栏目暂无内容"
                }
            }
        } finally {
            feed.loading = false
        }
        if (!main || feed.titles.isEmpty()) return

        val last = feed.daily
        val firstToday = last?.day != day
        // Show the local selection immediately. No extra requests on an offline/error path.
        val local = pickDaily(section,day,feed.titles,emptyList(),last)
        feed.featured = local.cards
        if (feed.error != null) return
        if (!firstToday && last == local) return
        feed.daily = local
        ShelfCache.saveDaily(context,section,local)
        if (!firstToday) return
        // Limit speculative reads to one daily pass, after successful primary data.
        // Mark the day first so repeated navigation cannot restart a cancelled pass.
        val extras = dailyPools(section,day,feed.titles) { channel ->
            val other = page(ListKey(section,section.channels.indexOf(channel)))
            if (needsShelfRead(System.currentTimeMillis(),other.success,other.failed,false)) {
                delay(550)
                var next = 0
                val rows = withTimeoutOrNull(3500) {
                    Catalog.channel(section,channel,0) { next = it }
                } ?: throw java.net.SocketTimeoutException()
                if (rows.isNotEmpty()) other.replace(rows,System.currentTimeMillis(),next)
            }
            other.titles
        }
        if (extras.none { it.isNotEmpty() }) return
        val mixed = pickDaily(section,day,feed.titles,extras,last)
        if (mixed != local) {
            feed.daily = mixed
            feed.featured = mixed.cards
            ShelfCache.saveDaily(context,section,mixed)
        }
    }
}
