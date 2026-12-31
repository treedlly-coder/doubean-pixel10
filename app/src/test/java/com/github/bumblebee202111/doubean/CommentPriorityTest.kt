package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.*
import com.github.bumblebee202111.doubean.ui.SupplementDemand
import com.github.bumblebee202111.doubean.ui.awaitSupplement
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test

class CommentPriorityTest {
    private val title = Title("310","测试",null,"",Section.MOVIE)
    private val primary = """{"id":"310","intro":"剧情","year":"1998","rating":{"value":8.0}}"""
    private val chart = """{"stats":[0.01,0.04,0.20,0.4,0.35]}"""
    private val desktop = """<div id="info">导演: 王宁</div><div class="review-item">
        <h2><a href="/review/25/">长评标题</a></h2></div>"""

    @Test(timeout=8000) fun shortsKeepPriorityPastIdleDeadlineThenResumeOneSupplement() = runBlocking {
        val state = MutableStateFlow(SupplementDemand.SHORTS)
        val ready = CompletableDeferred<Details>()
        val reads = AtomicInteger()
        val complete = async {
            DetailsSource.load(title, read={ url,_ ->
                reads.incrementAndGet()
                when {
                    url.endsWith("/rating") -> chart
                    url == title.page -> desktop
                    else -> primary
                }
            }, beforeSupplement = {
                ready.complete(it)
                awaitSupplement(state)
            }) {}
        }
        assertEquals(5,ready.await().distribution.size)
        delay(1_300L)
        assertEquals(2,reads.get())
        state.value = SupplementDemand.DETAILS
        assertEquals("长评标题",complete.await().reviews.single().heading)
        assertEquals(3,reads.get())
    }

    @Test(timeout=8000) fun leavingWhileQueuedDoesNotRequestDesktop() = runBlocking {
        val ready = CompletableDeferred<Unit>()
        val reads = AtomicInteger()
        val job = launch {
            DetailsSource.load(title, read={ url,_ ->
                reads.incrementAndGet()
                if (url.endsWith("/rating")) chart else primary
            }, beforeSupplement = {
                ready.complete(Unit)
                awaitSupplement(MutableStateFlow(SupplementDemand.SHORTS))
            }) {}
        }
        ready.await()
        job.cancelAndJoin()
        assertEquals(2,reads.get())
    }

    @Test(timeout=8000) fun fallbackAndRatingDenialNeverOpenTheShortsGate() = runBlocking {
        val fallback = DetailsSource.load(title, read={ url,_ ->
            if (url != title.page) throw IOException("offline")
            desktop
        }, beforeSupplement={ fail("Desktop is the primary source") }) {}
        assertEquals("长评标题",fallback.reviews.single().heading)
        for (error in listOf(CatalogHttp(403),CatalogHttp(429),SiteCheck())) {
            val denied = DetailsSource.load(title, read={ url,_ ->
                if (url.endsWith("/rating")) throw error
                primary
            }, beforeSupplement={ fail("Restricted rating must resolve first") }) {}
            assertEquals(DetailPart.RATING,denied.limit?.part)
            assertEquals((error as? CatalogHttp)?.status != 403,denied.limit?.blocksShort)
        }
    }

    @Test(timeout=8000) fun rotationWhileOnShortsReusesOnlyCompleteCheckedPublicData() = runBlocking {
        val reads = AtomicInteger()
        val staged = PreviewCache<Pair<Section,String>,Details>(2,60_000L)
        val key = title.section to title.id
        suspend fun read(url:String, referer:String):String {
            assertTrue(referer.isNotBlank())
            reads.incrementAndGet()
            return when {
                url.endsWith("/rating") -> chart
                url==title.page -> desktop
                else -> primary
            }
        }
        try {
            DetailsSource.load(title, read=::read, staged=staged, beforeSupplement={
                throw CancellationException("configuration change")
            }) {}
            fail("Cancelled supplement should not complete")
        } catch (_: CancellationException) {}
        assertEquals(2, reads.get())
        assertEquals(5, staged[key]?.distribution?.size)
        val detail = DetailsSource.load(title, read=::read, staged=staged) {}
        assertEquals(3, reads.get())
        assertEquals("长评标题", detail.reviews.single().heading)
        assertNull(staged[key])
        val denied = DetailsSource.load(title, read={ url, _ ->
            if (url.endsWith("/rating")) throw CatalogHttp(429)
            primary
        }, staged=staged) {}
        assertTrue(denied.limit?.blocksShort==true)
        assertNull(staged[key])
    }

    @Test(timeout=8000) fun idleDetailStillFillsWithoutRequiringUserInput() = runBlocking {
        awaitSupplement(MutableStateFlow(SupplementDemand.IDLE))
    }
}
