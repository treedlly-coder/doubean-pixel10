package com.github.bumblebee202111.doubean.ui

import android.content.Context
import androidx.compose.runtime.*
import com.github.bumblebee202111.doubean.data.*
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class ListKey(val section: Section, val lane: Int = 0)

internal class ShelfFeed {
    var titles by mutableStateOf(emptyList<Title>())
    var featured by mutableStateOf(emptyList<Title>())
    var error by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)
    var supplementing by mutableStateOf(false)
        private set
    var paging by mutableStateOf(false)
    var tail by mutableStateOf(Tail.RESTORE)
    var pageMessage by mutableStateOf<String?>(null)
    var stream by mutableStateOf<ShelfStream?>(null)
    var updatePending by mutableStateOf(false)
    var resumePaging by mutableStateOf(false)
        private set
    private var generation = 0L
    var pageError: Boolean
        get() = tail == Tail.RETRY || tail == Tail.LIMITED
        set(value) { tail = if (value) Tail.RETRY else Tail.READY }
    var offset by mutableIntStateOf(0)
    var restored = false
    var repairCursor = false
        private set
    var success: Long? = null
    var failed: Long? = null
    var daily: DailyPicks? = null

    fun replace(rows: List<Title>, time: Long, next: Int) = replace(rows,time,ShelfCursor(next))

    fun restore(snapshot: ShelfSnapshot) {
        replace(snapshot.rows,snapshot.time,snapshot.cursor)
        repairCursor = snapshot.cursor.next == 0
    }

    fun replace(rows: List<Title>, time: Long, cursor: ShelfCursor) {
        ++generation
        repairCursor = false
        stream = null
        updatePending = false
        resumePaging = false
        titles = rows
        offset = cursor.next
        success = time
        failed = null
        error = null
        tail = cursor.tail()
        pageMessage = null
    }

    // Single owner on the UI dispatcher. Cancellation, new refresh or account navigation
    // may invalidate a transfer while either I/O or the off-thread merge is suspended.
    suspend fun loadMore(lane: Channel, manual: Boolean,
                         read: suspend (Int, (ShelfCursor) -> Unit) -> List<Title>) {
        if (loading || supplementing || paging || titles.isEmpty() || offset <= 0) return
        if (tail != Tail.READY && !(manual && tail in setOf(Tail.RETRY,Tail.LIMITED,Tail.FILTERED,Tail.MANUAL))) return
        paging = true
        val batch = generation
        val hidden = featured.mapTo(hashSetOf()) { it.id }
        try {
            repeat(2) {
                val start = offset
                var cursor = ShelfCursor(start,stalled=true)
                val rows = read(start) { cursor = it }
                currentCoroutineContext().ensureActive()
                if (batch != generation) return
                if (cursor.stalled || (cursor.next <= start && !cursor.end)) {
                    tail = Tail.STALLED
                    return
                }
                val previous = stream
                val first = titles
                val (base,merged) = withContext(Dispatchers.Default) {
                    val base = previous ?: ShelfStream().append(first,lane,hidden)
                    base to base.append(rows,lane,hidden)
                }
                if (batch != generation) return
                if (rows.isNotEmpty() && rows.all { it.id in base.seen }) {
                    tail = Tail.STALLED
                    return
                }
                stream = merged
                offset = cursor.next
                pageMessage = null
                tail = cursor.tail()
                if (manual && error != null) resumePaging = true
                if (tail != Tail.READY) return
                if (merged.cards !== base.cards) {
                    // Re-sorting can place a whole batch above the reader, leaving the
                    // viewport at the bottom. Don't drain a source without another gesture.
                    if (base.cards.lastOrNull()?.id == merged.cards.lastOrNull()?.id ||
                        (merged.cards.size - base.cards.size in 1..6 && !merged.trimmed))
                        tail = Tail.MANUAL
                    return
                }
                // All rows were filtered. Never scan arbitrarily many pages from one gesture.
            }
            tail = Tail.FILTERED
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (e: Exception) {
            if (batch == generation) {
                tail = if (e.accessLimited()) Tail.LIMITED else Tail.RETRY
                pageMessage = e.readMessage()
            }
        } finally {
            paging = false
        }
    }

    suspend fun readFirstPage(cursor: (() -> ShelfCursor)? = null, read: suspend () -> List<Title>): List<Title> {
        var reason = "当前栏目暂无内容"
        val rows = try { read() }
        catch (cancel: CancellationException) { throw cancel }
        catch (e: Exception) {
            reason = e.readMessage()
            emptyList()
        }
        // A cancellation must not consume the one automatic repair of a pre-1.0 cache.
        currentCoroutineContext().ensureActive()
        repairCursor = false
        // The HTML backup is useful on an empty shelf, but cannot replace a working cursor.
        val fallback = rows.isNotEmpty() && offset > 0 && cursor?.invoke()?.next == 0
        if (rows.isEmpty() || fallback) {
            failed = System.currentTimeMillis()
            resumePaging = false
            error = if (fallback) "暂时无法更新，已保留原列表和翻页位置" else reason
            return emptyList()
        }
        return rows
    }

    // A user-triggered repair may retry a stale tab after a second timeout there.
    // Reuse fresh rows. Catalog still enforces site-wide and path-specific limits.
    fun needsSupplement(now: Long, explicitRetry: Boolean) =
        needsShelfRead(now,success,if (explicitRetry) null else failed,false)

    suspend fun refreshDaily(section: Section, day: Long, manual: Boolean,
                             save: suspend (DailyPicks) -> Unit, read: suspend (Channel) -> List<Title>) {
        // The grid already excludes the current hero IDs. Change both together, never
        // replace only the cards after midnight or after a failed primary refresh.
        if (stream != null) {
            if (daily?.day != day) updatePending = true
            return
        }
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
    private val continuation = Mutex()
    suspend fun append(key: ListKey, manual: Boolean) = continuation.withLock {
        val lane = key.section.channels[key.lane]
        page(key).loadMore(lane,manual) { at, advance -> Catalog.channel(key.section,lane,at,advance) }
    }

    private val pages = mutableMapOf<ListKey,ShelfFeed>()
    fun page(key: ListKey) = pages.getOrPut(key) { ShelfFeed() }

    suspend fun refresh(context: Context, key: ListKey, manual: Boolean, deep: () -> Boolean, report: (String) -> Unit) {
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
                    feed.restore(disk)
                    feed.featured = pickDaily(section,day,disk.rows,emptyList(),feed.daily).cards
                }
            }
            val legacyCursor = feed.repairCursor
            val due = legacyCursor || needsShelfRead(System.currentTimeMillis(),feed.success,feed.failed,manual)
            if (!manual && !legacyCursor && feed.titles.isNotEmpty() && deep()) {
                if (due || (main && feed.daily?.day != day)) feed.updatePending = true
                return
            }
            if (due) {
                var next = ShelfCursor(0)
                val rows = feed.readFirstPage({ next }) {
                    if (main) Catalog.landing(section) { next = it }
                    else Catalog.channel(section,lane,0) { next = it }
                }
                if (rows.isNotEmpty()) {
                    if (!manual && feed.titles.isNotEmpty() && deep()) {
                        if (legacyCursor && sameShelf(feed.titles,rows)) {
                            feed.replace(rows,System.currentTimeMillis(),next)
                            if (main) ShelfCache.put(context,section,rows,next)
                        } else feed.updatePending = true
                        return
                    }
                    val unchanged = sameShelf(feed.titles,rows)
                    feed.replace(rows,System.currentTimeMillis(),next)
                    if (main) {
                        feed.featured = pickDaily(section,day,rows,emptyList(),feed.daily).cards
                        ShelfCache.put(context,section,rows,next)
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
                var next = ShelfCursor(0)
                val rows = withTimeoutOrNull(3500) {
                    Catalog.channel(section,channel,0) { next = it }
                } ?: throw java.net.SocketTimeoutException()
                // Never overwrite a populated lane (including its paging cursor) for a hero refresh.
                if (rows.isNotEmpty()) {
                    if (other.titles.isEmpty() && !other.loading && !other.paging)
                        other.replace(rows,System.currentTimeMillis(),next)
                    return@refreshDaily rows
                }
            }
            other.titles
        }
    }
}
