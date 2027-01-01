package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.*
import com.github.bumblebee202111.doubean.ui.*
import java.net.SocketTimeoutException
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class Comment999Test {
    private val title = Title("7","图书",null,"",Section.BOOK)
    private val pages = PreviewCache<Pair<String,Boolean>,CommentPage>(2,90_000)
    private fun comment(id: Int) = ShortComment("$id","读者","正文$id","",5,0)

    @Test fun scoreShortcutSkipsMetadataAndBackSkipsUnvisitedDetails() {
        val session = CommentFilters(title,null,pages,directComments=true)
        assertEquals(1,session.tab)
        assertEquals(0,session.order)
        assertEquals(0,session.stars)
        assertFalse(session.needsDetails(session.tab))
        session.order = 1
        assertFalse(session.needsDetails(session.tab))
        assertTrue(session.exitsSubject(1))
        session.order = 2
        assertTrue(session.needsDetails(session.tab))
        assertTrue(session.exitsSubject(1))
        session.tab = 0
        session.fromChart(3)
        session.tab = 1
        assertEquals(3,session.stars)
        assertFalse(session.exitsSubject(1))
        assertTrue(session.exitsSubject(0))
        session.order = 1
        session.fromChart(0)
        assertEquals(0,session.order)
        assertEquals(0,session.stars)
        assertTrue(CommentFilters(title,null,pages).needsDetails(0))
    }

    @Test fun retryUsesSameOffsetAndKeepsPreviousPagesAndFilter() = runBlocking {
        pages[title.page to false] = CommentPage(listOf(comment(1)),20)
        val session = CommentFilters(title,null,pages,directComments=true)
        val feed = session.feeds.first()
        session.filter(5)
        val spot = session.position(0,5).apply { key="short-1"; offset=27 }
        val calls = mutableListOf<Int>()
        val denied: (String)->Unit = { fail(it) }
        feed.load(false,denied) { error("Cached page should not reload") }
        assertNull(feed.problem)
        feed.more()
        feed.load(false,denied) {
            assertTrue(session.readingShorts)
            calls.add(it)
            throw SocketTimeoutException()
        }
        assertTrue(feed.problem.orEmpty().contains("超时"))
        assertEquals(20,feed.next)
        assertEquals(listOf(comment(1)),feed.rows)
        feed.load(false,denied) { calls.add(it); error("No automatic retry") }
        feed.more()
        feed.more()
        feed.load(false,denied) {
            calls.add(it)
            CommentPage(listOf(comment(1),comment(2)),40)
        }
        feed.load(false,denied) { calls.add(it); error("No automatic next page") }
        assertNull(feed.problem)
        assertEquals(listOf(20,20),calls)
        assertEquals(listOf(comment(1),comment(2)),feed.rows)
        assertEquals(40,feed.next)
        assertEquals(5,session.stars)
        assertEquals(0 to 27,spot.restore(false,emptyList(),feed.rows))
    }

    @Test fun interruptedPageDoesNotResumeWithoutAnotherGesture() = runBlocking {
        val session = CommentFilters(title,null,pages)
        val feed = session.feeds.first()
        feed.load(false,{ fail(it) }) { CommentPage(listOf(comment(1)),20) }
        feed.more()
        val job = launch(start=CoroutineStart.UNDISPATCHED) {
            feed.load(false,{ fail(it) }) { awaitCancellation() }
        }
        assertTrue(feed.busy)
        job.cancelAndJoin()
        assertFalse(session.readingShorts)
        assertFalse(feed.requested)
        var reads = 0
        feed.load(false,{ fail(it) }) { reads++; CommentPage(emptyList(),null) }
        assertEquals(0,reads)
        assertEquals(20,feed.next)
        assertEquals(listOf(comment(1)),feed.rows)
    }

    @Test fun restrictionKeepsCommentsAndStopsAutomaticReads() = runBlocking {
        val feed = ThreadPage()
        var notice: String? = null
        val limit: (String)->Unit = { notice = it }
        feed.load(false,limit) { CommentPage(listOf(comment(2)),20) }
        feed.more()
        feed.load(false,limit) { throw CatalogHttp(429) }
        assertTrue(notice.orEmpty().contains("429"))
        feed.load(false,limit) { CommentPage(listOf(comment(3)),null) }
        assertEquals(listOf(comment(2)),feed.rows)
        assertEquals(20,feed.next)
    }

    @Test fun noticeOffsetsParagraphWithoutDroppingPixels() {
        val review = Review("21","长评","作者")
        val blocks = listOf(ReviewBlock("甲"),ReviewBlock("乙"),ReviewBlock("丙"))
        val spot = ArticleSpot()
        spot.save(blocks,1,31)
        assertEquals(3 to 31,spot.restore(blocks,review,notice=false))
        assertEquals(4 to 31,spot.restore(blocks,review,notice=true))
        assertEquals(3 to 31,spot.restore(blocks,review.copy(author=""),notice=true))
        assertEquals(5 to 31,spot.restore(listOf(ReviewBlock("前言"))+blocks,review,notice=true))
    }

    @Test fun openingOneSpoilerDoesNotRevealAnEditedComment() {
        val session = CommentFilters(title,null,pages)
        val row = comment(1).copy(spoiler=true)
        assertFalse(session.shown(row))
        session.toggleSpoiler(row)
        assertTrue(session.shown(row))
        assertFalse(session.shown(row.copy(body="改过的结局")))
        assertFalse(session.shown(row.copy(id="2")))
        session.toggleSpoiler(row)
        assertFalse(session.shown(row))
    }

    @Test fun unratedDetailsKeepKnownCountsOnly() {
        assertEquals("暂无评分 · 500 人评价",unratedLabel(500))
        assertEquals("暂无评分 · 125,678 人评价",unratedLabel(125678))
        assertEquals("暂无评分",unratedLabel(0))
        assertEquals("暂无评分",unratedLabel(-1))
    }
}
