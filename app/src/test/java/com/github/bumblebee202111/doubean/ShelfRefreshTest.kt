package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.*
import com.github.bumblebee202111.doubean.ui.ShelfFeed
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ShelfRefreshTest {
    private fun rows(start: Int, section: Section = Section.BOOK) =
        (start until start + 10).map { Title("$it","标题$it","https://img1.doubanio.com/$it.jpg","",section) }

    @Test fun emptyAfterTimeoutRestartsBackoffAndKeepsCache() = runBlocking {
        val feed = ShelfFeed()
        feed.replace(rows(1),1L,36)
        feed.readFirstPage { throw SocketTimeoutException() }
        assertEquals("网络超时，请检查连接",feed.error)
        val before = System.currentTimeMillis()
        feed.failed = before - 300_000L
        assertTrue(needsShelfRead(before,feed.success,feed.failed,false))
        feed.readFirstPage { emptyList() }
        val failed = requireNotNull(feed.failed)
        assertTrue(failed >= before)
        assertEquals("当前栏目暂无内容",feed.error)
        assertEquals(1L,feed.success)
        assertEquals(rows(1),feed.titles)
        assertFalse(needsShelfRead(failed + 299_999L,feed.success,failed,false))
        assertTrue(needsShelfRead(failed + 300_000L,feed.success,failed,false))
    }

    @Test fun replacingFirstPageClearsPagingFailureEvenWithoutManualFeedback() = runBlocking {
        val feed = ShelfFeed()
        feed.replace(rows(1),1L,72)
        feed.pageError = true
        feed.readFirstPage { throw CatalogHttp(403) }
        assertTrue(feed.pageError)
        assertEquals(72,feed.offset)
        feed.replace(rows(1),SHELF_FRESH_MS + 1L,36)
        assertFalse(feed.pageError)
        assertNull(feed.error)
        assertNull(feed.failed)
        assertEquals(36,feed.offset)
    }

    @Test fun freshOvernightCacheOnlyRetriesFailedBookSourceOnManualSuccess() = runBlocking {
        val section = Section.BOOK
        val feed = ShelfFeed()
        feed.replace(rows(1),100L,0)
        feed.daily = pickDaily(section,7L,feed.titles,emptyList(),null)
        assertFalse(needsShelfRead(101L,feed.success,feed.failed,false))
        var disk = ""
        val save: suspend (DailyPicks) -> Unit = { disk = it.encode() }
        val calls = mutableListOf<String>()
        feed.refreshDaily(section,8L,false,save) { lane ->
            calls.add(lane.shelf)
            if (lane.shelf == "book_fiction") throw UnknownHostException()
            rows(101)
        }
        assertEquals(listOf("book_hot","book_fiction"),calls)
        val restored = ShelfFeed()
        restored.replace(feed.titles,100L,0)
        restored.daily = DailyPicks.decode(section,disk)
        assertEquals("book_fiction",restored.daily?.retryShelf)
        restored.refreshDaily(section,8L,false,save) { fail("automatic retry"); emptyList() }
        restored.readFirstPage { throw SocketTimeoutException() }
        restored.refreshDaily(section,8L,true,save) { fail("primary failed"); emptyList() }
        restored.replace(rows(1),102L,0)
        restored.refreshDaily(section,8L,true,save) { lane ->
            assertNull(DailyPicks.decode(section,disk).retryShelf)
            calls.add(lane.shelf)
            rows(201)
        }
        assertEquals(listOf("book_hot","book_fiction","book_fiction"),calls)
        assertEquals(listOf("4","101","201"),restored.featured.map { it.id })
        assertEquals(listOf("1","2","3"),restored.daily?.previous?.get(7L))
        restored.refreshDaily(section,8L,true,save) { fail("second retry"); emptyList() }
        assertNull(DailyPicks.decode(section,disk).retryShelf)
    }

    @Test fun failedMovieRetryIsSpentAcrossRestartAndNextDayGetsNormalPass() = runBlocking {
        val section = Section.MOVIE
        val feed = ShelfFeed()
        feed.replace(rows(1,section),1L,0)
        var disk = ""
        val save: suspend (DailyPicks) -> Unit = { disk = it.encode() }
        var calls = 0
        repeat(4) { n ->
            feed.refreshDaily(section,8L,n > 0,save) { calls++; throw SocketTimeoutException() }
            feed.daily = DailyPicks.decode(section,disk)
        }
        assertEquals(2,calls)
        assertNull(feed.daily?.retryShelf)
        assertEquals(4,feed.featured.size)
        feed.refreshDaily(section,9L,false,save) { calls++; rows(201,section) }
        assertEquals(3,calls)
        assertTrue(feed.featured.any { it.id == "201" })
    }

    @Test fun explicitRepairOfTimedOutTabStillReusesARecentSuccess() {
        val other = ShelfFeed()
        val now = SHELF_FRESH_MS * 3
        other.success = now - SHELF_FRESH_MS
        other.failed = now - 50
        assertFalse(other.needsSupplement(now,false))
        assertTrue(other.needsSupplement(now,true))
        other.success = now - 100
        assertFalse(other.needsSupplement(now,true))
    }

    @Test fun rejectionAndCancellationNeverScheduleSupplementalRetry() {
        for (reason in listOf(CatalogHttp(403),CatalogHttp(429),SiteCheck(),CatalogHttp(500))) {
            val feed = ShelfFeed()
            feed.replace(rows(1),1L,0)
            var calls = 0
            runBlocking {
                for (manual in listOf(false,true)) {
                    feed.refreshDaily(Section.BOOK,8L,manual,{}) { calls++; throw reason }
                }
            }
            assertEquals(1,calls)
            assertNull(feed.daily?.retryShelf)
        }
        val feed = ShelfFeed()
        feed.replace(rows(1),1L,0)
        assertThrows(CancellationException::class.java) {
            runBlocking { feed.refreshDaily(Section.BOOK,8L,false,{}) { throw CancellationException() } }
        }
        assertNull(feed.daily?.retryShelf)
        runBlocking {
            feed.refreshDaily(Section.BOOK,8L,true,{}) { fail("cancelled pass restarted"); emptyList() }
        }
    }
}
