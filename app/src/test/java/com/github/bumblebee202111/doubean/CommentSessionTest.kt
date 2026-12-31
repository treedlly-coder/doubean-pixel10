package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.*
import com.github.bumblebee202111.doubean.ui.*
import org.junit.Assert.*
import org.junit.Test

class CommentSessionTest {
    private val title = Title("16", "书", null, "", Section.BOOK)
    private val cache = PreviewCache<Pair<String,Boolean>, CommentPage>(2,90_000L)
    private fun row(n: Int) = ShortComment("row$n", "读者", "正文", "", n % 6, 0)

    @Test fun chipCountsReferOnlyToThisTabIncludingUnratedInAll() {
        val rows = (0..8).map { row(it) }
        val counts = Comments.counts(rows)
        assertEquals(9, counts[0])
        assertEquals(2, counts[Comments.GOOD])
        assertEquals(4, counts[Comments.POOR])
        for (filter in counts.indices)
            assertEquals(Comments.filtered(rows,filter,false).size, counts[filter])
        assertTrue(Comments.counts(emptyList()).all { it == 0 })
    }

    @Test fun retainingTheCurrentWorkKeepsLaterPagesAndAccessRestrictions() {
        val memory = CommentSessions()
        cache[title.page to false] = CommentPage((1..10).map { row(it) }, 10)
        val state = CommentFilters(title,null,cache)
        assertEquals(10,state.feeds[0].rows.size)
        state.tab = 1
        state.order = 1
        state.filter(Comments.POOR)
        state.feeds[1].rows = (1..40).map { row(it) }
        state.feeds[1].next = 40
        state.restriction = "429"
        memory.retain(state)
        memory.leaveUnless(title.page)
        val restored = requireNotNull(memory.existing(title))
        assertEquals(1,restored.tab)
        assertEquals(1,restored.order)
        assertEquals(Comments.POOR,restored.stars)
        assertEquals(40,restored.feeds[1].rows.size)
        assertEquals(40,restored.feeds[1].next)
        assertEquals("429",restored.restriction)
        assertNull(memory.existing(title.copy(id="other")))
        memory.leaveUnless(null)
        assertNull(memory.existing(title))
    }

    @Test fun separateAnchorsSurviveInlineControlsAndReordering() {
        val state = CommentFilters(title,null,cache)
        val rows = (0..9).map { row(it) }
        val hot = state.position(0,0)
        hot.key = "short-row6"
        hot.offset = 35
        assertNotSame(hot,state.position(1,0))
        assertNotSame(hot,state.position(0,5))
        assertEquals(6 to 35,hot.restore(false,emptyList(),rows))
        assertEquals(7 to 35,hot.restore(true,emptyList(),rows))
        assertEquals(3 to 35,hot.restore(false,emptyList(),rows.reversed()))
        assertEquals(0 to 0,hot.restore(false,emptyList(),rows.take(3)))
        val long = state.position(2,0)
        long.key = "long-41"
        assertSame(long,state.position(2,5))
        assertEquals(1 to 0,long.restore(true,listOf(Review("41","长评","")),rows))
        val denied = listOf(Review("40","前一条",""), Review("41","选中",""))
        assertEquals(3 to 0,long.restore(true,denied,rows,notice=true))
        assertEquals(2 to 0,long.restore(false,denied,rows,notice=true))
        assertEquals(6 to 35,hot.restore(false,emptyList(),rows,notice=true))
    }

    @Test fun openBodySurvivesRotationButClosingRetainsOnlyTheParagraphAnchor() {
        val memory = CommentSessions()
        val state = CommentFilters(title,null,cache)
        memory.retain(state)
        val review = Review("1","长评","作者",spoiler=true)
        val blocks = listOf(ReviewBlock("标题"),ReviewBlock("正文"))
        state.open(review)
        val article = requireNotNull(state.article)
        article.blocks = blocks
        article.spot.save(blocks,1,42)
        assertSame(article,memory.existing(title)?.article)
        state.article = null
        state.open(review.copy(id="2"))
        assertEquals(0 to 0,requireNotNull(state.article).spot.restore(blocks,2))
        state.article = null
        state.open(review)
        val reopened = requireNotNull(state.article)
        assertTrue(reopened.review.spoiler)
        assertNull(reopened.blocks)
        assertEquals(3 to 42,reopened.spot.restore(blocks,2))
    }

    @Test fun movedParagraphFollowsInsertionAndMissingParagraphFallsBackToStart() {
        val blocks = listOf(ReviewBlock("一"), ReviewBlock("二"), ReviewBlock("三"))
        val mark = ArticleSpot()
        mark.save(blocks,1,37)
        assertEquals(4 to 37,mark.restore(listOf(ReviewBlock("引言")) + blocks,2))
        assertEquals(0 to 0,mark.restore(listOf(ReviewBlock("改写")),2))
        mark.save(blocks,-1,22)
        assertEquals(0 to 0,mark.restore(blocks,1))
    }
}
