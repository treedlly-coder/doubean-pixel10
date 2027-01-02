package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.*
import com.github.bumblebee202111.doubean.ui.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.net.SocketTimeoutException

class Shelf100Test {
    private val book = Section.BOOK
    private val lane = book.channels.first()
    private fun row(i: Int, score: String="8.1") = Title("$i","书$i","https://img1.doubanio.com/$i.jpg","★ $score",
        book,"著者 / 2025", listOf("https://img1.doubanio.com/$i.webp"),score,1234,"2025")
    private fun feed() = ShelfFeed().apply { replace((1..36).map { row(it) },1,36) }
    private fun payload(start:Int, count:Int, total:Int) = JSONObject().apply {
        put("start", start); put("total",total)
        put("subject_collection_items",JSONArray().apply {
            repeat(count) { i -> put(JSONObject().put("id","$i").put("title",if (i==1) "" else "测试")) }
        })
    }.toString()

    @Test fun defaultCursorTracksRawSourceNotTheVisibleCount() {
        var c = ShelfCursor(0)
        val result = Catalog.page(book,lane,288,payload(288,36,400)) { c=it }
        assertEquals(35,result.size)
        assertEquals(ShelfCursor(324),c)
        assertTrue(Catalog.page(book,lane,324,payload(0,36,400)) { c=it }.isEmpty())
        assertEquals(Tail.STALLED,c.tail())
    }

    @Test fun preserveRankAndDistinguishShortPagesFromEnds() {
        var c = ShelfCursor(0)
        Catalog.page(book,book.channels.last(),216,payload(216,36,400)) { c=it }
        assertEquals(ShelfCursor(250,true),c)
        Catalog.page(book,lane,36,payload(36,8,80)) { c=it }
        assertEquals(ShelfCursor(44),c)
        Catalog.page(book,lane,44,payload(44,0,80)) { c=it }
        assertEquals(Tail.END,c.tail())
        assertEquals(Tail.RESTORE,ShelfCursor(0).tail())
        assertEquals(18,Section.entries.sumOf { it.channels.size })
    }

    @Test fun tenPagesOverlapHeroAndRoundTripArchive() = runBlocking {
        val feed=feed()
        feed.featured = listOf(row(1),row(350))
        repeat(9) {
            feed.loadMore(lane,false) { start, advance ->
                advance(ShelfCursor(start+36,start==324))
                (start..start+35).map { row(it) }
            }
        }
        assertEquals(360,feed.offset)
        val history = requireNotNull(feed.stream)
        assertEquals((2..359).filter { it!=350 }.map { "$it" },history.cards.map { it.id })
        assertEquals(Tail.END,feed.tail)
        history.keepNear(320,350)
        assertNull(history.cards.first().row)
        history.keepNear(0,24)
        assertEquals(row(2),history.cards.first().row)
        assertNull(history.cards.last().row)
        assertEquals(36,feed.titles.size)
    }

    @Test fun retriesSameOffsetAndBlocksBackgroundLoops() = runBlocking {
        val feed=feed()
        feed.loadMore(lane,false) { _,_ -> throw SocketTimeoutException() }
        assertEquals(Tail.RETRY,feed.tail)
        feed.loadMore(lane,false) { _,_ -> error("auto retry") }
        assertEquals(Tail.RETRY,feed.tail)
        feed.loadMore(lane,true) { at,_ -> assertEquals(36,at); throw CatalogHttp(429) }
        assertEquals(Tail.LIMITED,feed.tail)
        feed.loadMore(lane,true) { at,advance -> assertEquals(36,at); advance(ShelfCursor(37,true));listOf(row(37)) }
        assertEquals(37,feed.stream!!.cards.size)
        assertFalse(feed.paging)
    }

    @Test fun repeatedRowsStopWithNoFalseEnd() = runBlocking {
        val feed=feed()
        feed.loadMore(lane,false) { _,advance -> advance(ShelfCursor(72));feed.titles }
        assertEquals(Tail.STALLED,feed.tail)
        assertEquals(36,feed.offset)
        assertNull(feed.stream)
    }

    @Test fun filteredContinuationOnlyTwiceThenManual() = runBlocking {
        val high=book.channels.first { it.sort==SortOrder.HIGH }
        val feed=feed()
        var count=0
        feed.loadMore(high,false) { start,advance ->
            count++
            advance(ShelfCursor(start+1))
            listOf(row(start+1,"6.0"))
        }
        assertEquals(2,count)
        assertEquals(Tail.FILTERED,feed.tail)
        feed.loadMore(high,true) { start,advance ->
            assertEquals(38,start)
            advance(ShelfCursor(39))
            listOf(row(39,"9.9"))
        }
        assertEquals("39",feed.stream!!.cards.first().id)
    }

    @Test fun noConcurrentAppendOrStaleMerge() = runBlocking {
        val feed=feed()
        val blocked=CompletableDeferred<Unit>()
        val inFlight=launch(start=CoroutineStart.UNDISPATCHED) {
            feed.loadMore(lane,false) { _,advance -> blocked.await();advance(ShelfCursor(72));listOf(row(55)) }
        }
        var duplicates=0
        feed.loadMore(lane,true) { _,_ -> duplicates++;emptyList() }
        assertEquals(0,duplicates)
        feed.replace(listOf(row(100)),9,1)
        blocked.complete(Unit)
        inFlight.join()
        assertEquals("100",feed.titles.single().id)
        assertNull(feed.stream)
        assertFalse(feed.paging)
    }

    @Test fun cancelledRequestRetainsProgressAndReadyState() = runBlocking {
        val feed=feed()
        val job=launch(start=CoroutineStart.UNDISPATCHED) { feed.loadMore(lane,false) { _,_ -> awaitCancellation() } }
        job.cancelAndJoin()
        assertFalse(feed.paging)
        assertEquals(Tail.READY,feed.tail)
        assertEquals(36,feed.offset)
    }

    @Test fun twoRowTriggerIncludesHeaders() {
        assertTrue(nearTail(31,2,36))
        assertFalse(nearTail(30,2,36))
        assertTrue(nearTail(1,1,3))
        assertFalse(nearTail(-1,1,0))
    }

    @Test fun crossDayDoesNotMixNewPicksWithAnExistingGrid() = runBlocking {
        val feed=feed()
        feed.featured=listOf(row(1))
        feed.daily=DailyPicks(1,feed.featured,emptyMap())
        feed.loadMore(lane,false) { _, advance -> advance(ShelfCursor(72)); (37..72).map { row(it) } }
        val before=requireNotNull(feed.stream)
        feed.refreshDaily(book,2,false,{ error("no separate write") }) { error("no background mix") }
        assertEquals(listOf(row(1)),feed.featured)
        assertSame(before,feed.stream)
        assertTrue(feed.updatePending)
        feed.replace(feed.titles,2,36)
        assertFalse(feed.updatePending)
        assertNull(feed.stream)
    }

    @Test fun interruptedLegacyRepairResumesButDoesNotLoopOnFailure() = runBlocking {
        val feed=feed()
        feed.restore(ShelfSnapshot(feed.titles,1000L))
        assertTrue(feed.repairCursor)
        val job=launch(start=CoroutineStart.UNDISPATCHED) { feed.readFirstPage { awaitCancellation() } }
        job.cancelAndJoin()
        assertTrue(feed.repairCursor)
        feed.readFirstPage { throw SocketTimeoutException() }
        assertFalse(feed.repairCursor)
        assertEquals(Tail.RESTORE,feed.tail)
        assertNotNull(feed.error)
    }

    @Test fun htmlBackupCannotEraseLivePages() = runBlocking {
        val feed=feed()
        feed.loadMore(lane,false) { _, advance -> advance(ShelfCursor(72)); (37..72).map { row(it) } }
        val before=requireNotNull(feed.stream)
        val html=listOf(row(200))
        assertTrue(feed.readFirstPage({ ShelfCursor(0) }) { html }.isEmpty())
        assertNotNull(feed.error)
        assertSame(before,feed.stream)
        assertEquals(72,feed.offset)
        assertEquals(html,ShelfFeed().readFirstPage({ ShelfCursor(0) }) { html })
    }

    @Test fun resumeAfterRefreshErrorAndPauseWhenSortedAhead() = runBlocking {
        val feed=feed()
        val high=book.channels.first { it.sort == SortOrder.HIGH }
        feed.readFirstPage { throw SocketTimeoutException() }
        feed.loadMore(high,true) { at, advance ->
            advance(ShelfCursor(at+12))
            (37..48).map { row(it,"9.2") }
        }
        assertEquals(Tail.MANUAL,feed.tail)
        assertTrue(feed.resumePaging)
        assertEquals("36",feed.stream!!.cards.last().id)
        feed.loadMore(high,true) { at, advance ->
            advance(ShelfCursor(at+12))
            (49..60).map { row(it,"8.0") }
        }
        assertEquals(Tail.READY,feed.tail)
        assertEquals("60",feed.stream!!.cards.last().id)
        feed.replace(listOf(row(1)),1L,1)
        assertFalse(feed.resumePaging)
    }

    @Test fun boundedHistoryAcrossFilteredAndNormalBatches() {
        var run=ShelfStream()
        repeat(200) { batch ->
            run=run.append((1..36).map { row(batch*36+it) },lane)
        }
        assertTrue(run.trimmed)
        assertTrue(run.blocks.size <= 160)
        assertTrue(run.seen.size <= 6144)
        assertTrue(run.cards.all { it.id in run.seen })
        assertEquals("7200",run.cards.last().id)
        val high=book.channels.first { it.sort==SortOrder.HIGH }
        val empty=ShelfStream().append((1..6500).map { row(it,"4.2") },high)
        assertTrue(empty.cards.isEmpty())
        assertTrue(empty.seen.size <= 6144)
    }
}
