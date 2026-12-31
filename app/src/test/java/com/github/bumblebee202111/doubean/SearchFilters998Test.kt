package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SearchFilters998Test {
    private val book=Title("1","书",null,"",Section.BOOK,score="8.5",votes=888,year="2023")

    @Test fun thresholdUsesActualVotesForBothSearchAndExplore() {
        assertEquals(listOf(100,500,1000,5000,10000,50000,100000),voteThresholds)
        assertTrue(Facets().accepts(book.copy(votes=0)))
        for (at in voteThresholds) {
            val filter=Facets().withVotes(at)
            val match=book.copy(id="2",votes=at)
            val candidates=listOf(book.copy(votes=at-1),match,book.copy(id="3",votes=0))
            for (local in listOf(true,false)) assertEquals(listOf(match),filter.applyTo(candidates,local))
            assertTrue(ratingCountText(at) in filter.label)
            assertEquals(Explore.url(Section.BOOK,Facets(),0),Explore.url(Section.BOOK,filter,0))
        }
        // A rounded display count cannot promote a title across the threshold.
        assertEquals("5万人",ratingCountText(49_999))
        assertFalse(Facets(minVotes=50_000).accepts(book.copy(votes=49_999)))
    }

    @Test fun rareAndVoteInteractionFollowsTheLastExplicitChoice() {
        val rare=Facets(max=6.5f).withVotes(500).withRare(true)
        assertEquals(8f,rare.max,0f)
        assertEquals(500,rare.minVotes)
        assertTrue(rare.accepts(book.copy(score="8.0")))
        assertFalse(rare.accepts(book.copy(score="8.0",votes=499)))
        assertFalse(rare.accepts(book.copy(score="8.0",votes=10_000)))
        val popular=rare.withVotes(10_000)
        assertFalse(popular.rare)
        assertTrue(popular.accepts(book.copy(score="8.0",votes=10_000)))
        assertEquals(0,popular.withRare(true).minVotes)
        assertTrue(rare.withVotes(0).rare)
    }

    @Test fun countFilterDoesNotSilentlyChasePages() = runBlocking {
        for (rare in listOf(true,false)) {
            val filter=Facets(rare=rare,minVotes=1000)
            var calls=0
            val feed=Explore.batch(filter,SearchFeed()) { start ->
                calls++
                SearchBatch(listOf(book),start+24)
            }
            assertEquals(1,calls)
            assertEquals(24,feed.next)
            assertTrue(filter.applyTo(feed.rows,false).isEmpty())
            assertEquals(listOf(book),filter.withVotes(500).applyTo(feed.rows,false))
        }
    }

    @Test fun periodsRolloverWithoutRemovingEarlierYears() {
        val next=filterPeriods(2027,false)
        assertEquals("2027",next.first())
        assertEquals(filterPeriods(2026,false),next.drop(1))
        assertTrue("2020" in next)
        assertTrue("1970年代" in next)
        assertFalse("1960年代" in next)
        assertTrue("1930年代" in filterPeriods(2027,true))
        assertTrue("2030年代" in filterPeriods(2030,false))
        assertFalse("2030年代" in next)
    }

    @Test fun sameNameBookEditionsUseOnlyReturnedCreditsAndDates() {
        val titles=SubjectSearch.parse(true,"""{"subjects":{"items":[
            {"type":"book","id":"1","title":"书","authors":[{"name":"甲"}],"press":"出版社甲",
                "pubdate":"2003-08","card_subtitle":"甲 / 出版社甲 / 2003"},
            {"type":"book","id":"2","title":"书","publisher":"出版社乙","year":2020},
            {"type":"book","id":"3","title":"书"}]}}""",0).rows
        assertEquals("甲 · 出版社甲",titles[0].searchMetadata())
        assertEquals("出版社乙",titles[1].searchMetadata())
        assertTrue(titles[2].searchMetadata().isEmpty())
        assertEquals(listOf(2003,2020,null),titles.map { it.releaseYear })
        assertEquals(listOf(titles[0]),Facets(period="2003").applyTo(titles,true))
    }

    @Test fun televisionUsesExplicitSeasonNotTheNumberOfSeasons() {
        val rows=SubjectSearch.parse(false,"""{"subjects":{"items":[
            {"type":"movie","id":"1","title":"回声","countries":["英国"],"directors":[{"name":"甲"}],
                "card_subtitle":"1998 / 英国 / 剧情 / 甲","season":7},
            {"type":"tv","id":"2","title":"回声","season_number":2,"release_date":"2024-02-18"},
            {"type":"tv","id":"3","title":"回声 第二季","season":2,"year":2024},
            {"type":"tv","id":"4","title":"回声","seasons_count":8}]}}""",0).rows
        assertEquals("英国 · 导演：甲 · 剧情",rows[0].searchMetadata())
        assertEquals("第2季",rows[1].searchMetadata())
        assertEquals(2024,rows[1].releaseYear)
        assertTrue(rows[2].searchMetadata().isEmpty())
        assertTrue(rows[3].searchMetadata().isEmpty())
    }
}
