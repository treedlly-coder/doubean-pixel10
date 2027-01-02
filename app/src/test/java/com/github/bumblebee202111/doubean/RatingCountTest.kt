package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.*
import org.junit.Assert.*
import org.junit.Test

class RatingCountTest {
    @Test fun exactSmallSamplesAndCompactLargeSamples() {
        for ((count, display) in listOf(
            -1 to "", 0 to "", 1 to "1人", 128 to "128人", 1_000 to "1,000人", 9_999 to "9,999人",
            10_000 to "1万人", 10_499 to "1万人", 10_500 to "1.1万人",
            625_042 to "62.5万人", 999_500 to "100万人", 1_000_000 to "100万人",
            1_235_001 to "124万人", 99_994_999 to "9,999万人", 99_995_000 to "1亿人",
            Int.MAX_VALUE to "21.5亿人"
        )) assertEquals(count.toString(), display, ratingCountText(count))
    }

    @Test fun exactCountsAreConsistentAcrossDetailsAndComparison() {
        assertEquals("", exactRatingCount(0))
        assertEquals("", exactRatingCount(-1))
        assertEquals("123 人", exactRatingCount(123))
        assertEquals("1,000 人", exactRatingCount(1000))
        assertEquals("100,009 人", exactRatingCount(100009))
        assertEquals("2,147,483,647 人", exactRatingCount(Int.MAX_VALUE))
    }

    @Test fun cachedUnratedTitlesKeepKnownCountsWithoutInventingAScore() {
        for (kind in Section.entries) {
            val card = Title("7", "未出分", "https://img1.doubanio.com/7.jpg", "", kind, votes = 1008)
            val restored = Catalog.collection(kind, ShelfCache.encode(listOf(card))).single()
            assertEquals(1008, restored.votes)
            assertTrue(restored.score.isBlank())
            val picks = pickDaily(kind, 20, listOf(card), emptyList(), null)
            val daily = DailyPicks.decode(kind, picks.encode()).cards.single()
            assertEquals("1,008人", ratingCountText(daily.votes))
            assertTrue(daily.score.isBlank())
        }
    }

    @Test fun refreshComparesDisplayedCountsOnly() {
        fun card(n: Int, score: String = "8.6") =
            listOf(Title("7", "书", null, "", Section.BOOK, score = score, votes = n))
        assertFalse(sameShelf(card(0, ""), card(90, "")))
        assertTrue(sameShelf(card(625_042, ""), card(625_241, "")))
        assertFalse(sameShelf(card(0), card(90)))
        assertFalse(sameShelf(card(128), card(129)))
        assertTrue(sameShelf(card(625_042), card(625_241)))
        assertFalse(sameShelf(card(625_042), card(625_500)))
    }

    @Test fun compactPresentationPreservesRawCountsAcrossDiskAndDailyPicks() {
        for (kind in Section.entries) {
            val title = Title("1", "样书", "https://img1.doubanio.com/1.jpg", "★ 8.6", kind,
                score = "8.6", votes = 625_042)
            val rows = Catalog.collection(kind, ShelfCache.encode(listOf(title)))
            assertEquals(625_042, rows.single().votes)
            val daily = pickDaily(kind, 10, rows, emptyList(), null)
            val restored = DailyPicks.decode(kind, daily.encode())
            assertEquals(625_042, restored.cards.single().votes)
            val refreshed = pickDaily(kind, 10, listOf(title.copy(votes = 888)), emptyList(), restored)
            assertEquals(888, refreshed.cards.single().votes)
        }
    }

    @Test fun missingAndNonPositiveCountsRemainUnknownOnDiscovery() {
        val data = """{"subject_collection_items":[
            {"id":"1","title":"甲","rating":{"value":8.2}},
            {"id":"2","title":"乙","rating":{"value":7.3,"count":-12}},
            {"id":"3","title":"丙","rating":{"value":9.5,"count":null}}
        ]}"""
        val rows = Catalog.collection(Section.BOOK, data)
        assertEquals(3, rows.size)
        assertTrue(rows.all { it.score.isNotBlank() && ratingCountText(it.votes).isEmpty() })
    }
}
