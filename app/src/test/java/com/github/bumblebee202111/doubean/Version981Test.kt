package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.*
import com.github.bumblebee202111.doubean.ui.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class Version981Test {
    private fun books(start: Int, size: Int, section: Section=Section.BOOK) =
        (start until start+size).map { Title("$it","标题$it","https://img1.doubanio.com/$it.jpg","",section) }

    @Test fun freshnessUsesOnlySuccessAndManualBypassesAge() {
        val two = 7200000L
        assertTrue(needsShelfRead(1,null,null,false))
        assertFalse(needsShelfRead(two-1,0,null,false))
        assertTrue(needsShelfRead(two,0,null,false))
        assertTrue(needsShelfRead(1,2,null,false))
        assertFalse(needsShelfRead(two+1,0,two,false))
        assertTrue(needsShelfRead(two+300000,0,two,false))
        assertTrue(needsShelfRead(two, two, two, true))
    }

    @Test fun mixKeepsGridOrderedWithNoDuplicate() {
        val rows=books(1,20)
        val copy=rows.toList()
        val picked=pickDaily(Section.BOOK,10,rows,listOf(books(101,10),books(201,10)),null)
        assertEquals(listOf("1","101","201"),picked.cards.map { it.id })
        assertEquals(copy,rows)
        val keys=picked.cards.map { it.page }
        assertEquals(copy.drop(1),rows.filterNot { it.page in keys })
        assertEquals(setOf("101","201"),picked.secondary)
        assertEquals(picked,DailyPicks.decode(Section.BOOK,picked.encode()))
    }

    @Test fun survivesRestartAndDoesNotShowPreviousThreeDays() {
        val rows=books(1,18)
        var old: DailyPicks? = null
        val memory = mutableListOf<List<String>>()
        for (day in 1L..12L) {
            val set=pickDaily(Section.BOOK,day,rows,emptyList(),old)
            val ids=set.cards.map { it.id }
            assertEquals(3,ids.distinct().size)
            assertTrue(ids.none { it in memory.takeLast(3).flatten() })
            assertTrue(set.previous.size<=3)
            val restored=DailyPicks.decode(Section.BOOK,set.encode())
            assertEquals(set,pickDaily(Section.BOOK,day,rows.reversed(),emptyList(),restored))
            old=restored
            memory.add(ids)
        }
        val future=pickDaily(Section.BOOK,18L,rows,emptyList(),old)
        assertTrue(future.previous.isEmpty())
        assertTrue(pickDaily(Section.BOOK,6L,rows,emptyList(),old).previous.isEmpty())
    }

    @Test fun missingCoversSmallPoolsAndChangedData() {
        val rows=books(1,3)
        val first=pickDaily(Section.BOOK,77,rows+rows,emptyList(),null)
        val next=pickDaily(Section.BOOK,78,rows+rows.map { it.copy(image=null) },listOf(books(2,3)),first)
        assertEquals(listOf("4","1","2"),next.cards.map { it.id })
        val replace=pickDaily(Section.BOOK,78,books(5,4),emptyList(),next)
        assertEquals(listOf("4","5","6"),replace.cards.map { it.id })
        val empty=pickDaily(Section.BOOK,78,rows.map { it.copy(image=null) },emptyList(),null)
        assertTrue(empty.cards.isEmpty())
    }

    @Test fun scoredBooksAndDifferentDailySources() {
        val rows=books(1,4).map { if(it.id=="4") it.copy(score="9.1") else it }
        assertEquals("4",pickDaily(Section.BOOK,5,rows,emptyList(),null).cards.first().id)
        assertEquals(listOf("book_hot","book_fiction"),Section.BOOK.dailyChannels(2).map { it.shelf })
        assertEquals(listOf("book_hot","book_nonfiction"),Section.BOOK.dailyChannels(3).map { it.shelf })
        assertEquals("movie_hot_gaia",Section.MOVIE.dailyChannels(2).single().shelf)
    }

    @Test fun tvReusesResponseAndMovieMixUsesFourCards() = runBlocking {
        val shows = books(1,10,Section.TV).map { it.copy(year=(2010+it.id.toInt()).toString()) }
        val newer = dailyPools(Section.TV,3,shows) { error("duplicate TV request") }
        assertEquals("10",newer.single().first().id)
        val picks=pickDaily(Section.TV,3,shows,newer,null)
        assertEquals(listOf("1","10","2","9"),picks.cards.map { it.id })
        val movies=pickDaily(Section.MOVIE,3,books(1,8,Section.MOVIE),listOf(books(101,8,Section.MOVIE)),null)
        assertEquals(listOf("1","101","2","102"),movies.cards.map { it.id })
    }

    @Test fun stopsAdditionalReadsOnRejectionAndPropagatesCancellation() {
        for (failure in listOf(CatalogHttp(403), CatalogHttp(429), SiteCheck(),java.net.SocketTimeoutException())) {
            var called=0
            val extras=runBlocking { dailyPools(Section.BOOK,2,books(1,20)) { called++; throw failure } }
            assertTrue(extras.isEmpty())
            assertEquals(1,called)
        }
        assertThrows(CancellationException::class.java) {
            runBlocking { dailyPools(Section.BOOK,3,emptyList()) { throw CancellationException() } }
        }
    }

    @Test fun visibleChangesAndIndependentAges() {
        val cache=ShelfFeeds()
        val lane=cache.page(ListKey(Section.BOOK))
        val rows=books(1,10)
        lane.replace(rows,42,0)
        assertEquals(42L,cache.page(ListKey(Section.BOOK)).success)
        assertNull(cache.page(ListKey(Section.BOOK,1)).success)
        assertNull(cache.page(ListKey(Section.TV)).success)
        assertFalse(sameShelf(rows,rows.map { it.copy(votes=900) }))
        assertFalse(sameShelf(rows,rows.map { it.copy(score="8.0") }))
        assertFalse(sameShelf(rows,rows.reversed()))
    }

    @Test fun searchAndFacetsScopeDenialButNotPagination() {
        val pause=ReadCooldown { 1L }
        val one=SubjectSearch.url(false,"Blade Runner",0)
        pause.record(one,CatalogHttp(403))
        assertThrows(CatalogHttp::class.java) { pause.check(SubjectSearch.url(false,"Blade Runner",15)) }
        pause.check(SubjectSearch.url(false,"Blade Runner 2049",0))
        pause.check(SubjectSearch.url(true,"Blade Runner",0))
        val filters=Facets(topic="历史",region="中国")
        pause.record(Explore.url(Section.TV,filters,0),CatalogHttp(403))
        assertThrows(CatalogHttp::class.java) { pause.check(Explore.url(Section.TV,filters,24)) }
        pause.check(Explore.url(Section.TV,filters.copy(min=7.0f),24))
        pause.check(Explore.url(Section.TV,filters.copy(topic="科幻"),0))
        pause.check(Explore.url(Section.TV,filters.copy(order=Order.NEWEST),0))
        pause.record(one,CatalogHttp(429))
        assertThrows(CatalogHttp::class.java) { pause.check(SubjectSearch.url(true,"另一项",0)) }
    }

    @Test fun detectsBomBeforeJsonAndVerification() {
        for (status in listOf(403,429)) {
            val ex=assertThrows(CatalogHttp::class.java) { Catalog.checkedBody(" \uFEFF\n {\"code\":$status}") }
            assertEquals(status,ex.status)
        }
        assertThrows(SiteCheck::class.java) { Catalog.checkedBody("\uFEFF{\"banned\":true}") }
        assertThrows(SiteCheck::class.java) { Catalog.checkedBody("\uFEFF <title>安全验证</title>") }
        assertEquals("{}",Catalog.checkedBody("\uFEFF{}"))
    }

    @Test fun numericOriginalAndAliasOutrankYearHeuristic() {
        for (field in listOf("original_title","aka")) {
            val hit=SubjectSearch.parse(false,"""{"subjects":{"items":[
                {"type":"movie","id":"1","title":"银翼杀手","original_title":"Blade Runner","year":"2049"},
                {"type":"movie","id":"2","title":"银翼杀手续集","$field":"Blade Runner 2049","year":"2017"}]}}""",0)
            assertEquals("2",Hints.prioritize(hit.rows,"Blade Runner 2049",emptyList()).first().id)
            assertEquals("1",Hints.prioritize(hit.rows,"Blade Runner (2049)",emptyList()).first().id)
            val hint=Hint("续集","Blade Runner 2049",false,false,"2")
            assertEquals("2",Hints.prioritize(hit.rows.map { it.copy(searchNames=emptyList()) },
                "Blade Runner 2049",listOf(hint)).first().id)
        }
    }
}
