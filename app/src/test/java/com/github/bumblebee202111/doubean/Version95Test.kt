package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class Version95Test {
    private val title = Title("120","模拟影片",null,"",Section.MOVIE)
    private val subject = """{"id":"120","intro":"剧情","rating":{"value":8.0}}"""
    private val chart = """{"stats":[0.007,0.048,0.21,0.384,0.351]}"""

    @Test fun webDenialRetainsChartAndAllowsIndependentShorts() = runBlocking {
        val frames = mutableListOf<Details>()
        val requests = mutableListOf<String>()
        val result = DetailsSource.load(title, read={ url,_ ->
            requests.add(url)
            when {
                url == title.page -> throw CatalogHttp(403)
                url.endsWith("/rating") -> chart
                else -> subject
            }
        }) { frames.add(it) }
        assertEquals(3, requests.size)
        assertEquals(2, frames.size)
        assertEquals("剧情", result.description)
        assertEquals("8.0", result.score)
        assertEquals(0.384, result.distribution[3], 0.00001)
        assertEquals(frames.last(), result.copy(limit=null))
        val limit = requireNotNull(result.limit)
        assertEquals(DetailPart.WEB, limit.part)
        assertFalse(limit.blocksShort)
        assertTrue(limit.message.contains("403"))
        assertEquals(0L, result.retryAfter)
    }

    @Test fun ratingChallengeDoesNotStartDesktopOrRetry() = runBlocking {
        for (error in listOf(SiteCheck(),CatalogHttp(429),CatalogHttp(403))) {
            var calls = 0
            val result = DetailsSource.load(title, read={ url,_ ->
                calls++
                if (url.endsWith("/rating")) throw error
                subject
            }) {}
            assertEquals(2, calls)
            assertEquals("剧情", result.description)
            assertEquals(DetailPart.RATING, result.limit?.part)
            assertEquals((error as? CatalogHttp)?.status != 403, result.limit?.blocksShort)
            assertEquals(0L, result.retryAfter)
        }
    }

    @Test fun desktopVerificationAndThrottlingStopAdditionalCalls() = runBlocking {
        for (error in listOf(SiteCheck(),CatalogHttp(429))) {
            val result = DetailsSource.load(title, read={url,_ ->
                if (url == title.page) throw error
                if (url.endsWith("/rating")) chart else subject
            }) {}
            val limit = requireNotNull(result.limit)
            assertTrue(limit.blocksShort)
            assertTrue(limit.message.contains(if (error is SiteCheck) "验证" else "429"))
            assertEquals(5,result.distribution.size)
        }
    }

    @Test fun primaryDenialStopsAtSource() = runBlocking {
        for (error in listOf(SiteCheck(),CatalogHttp(429),CatalogHttp(403))) {
            var count=0
            try {
                DetailsSource.load(title, read={_,_ -> count++; throw error }) { fail() }
                fail()
            } catch (caught: IOException) {
                // Coroutine stack recovery may re-create the exception on the caller thread.
                assertEquals(error.javaClass,caught.javaClass)
                assertEquals((error as? CatalogHttp)?.status, (caught as? CatalogHttp)?.status)
                assertTrue(caught.accessLimited())
            }
            assertEquals(1,count)
        }
    }

    @Test fun ordinaryFailuresAreNotRestrictions() {
        assertNull(CatalogHttp(502).detailLimit(DetailPart.WEB))
        assertNull(IOException("timeout").detailLimit(DetailPart.RATING))
    }
}
