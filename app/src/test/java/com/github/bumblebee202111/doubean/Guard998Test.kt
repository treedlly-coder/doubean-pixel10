package com.github.bumblebee202111.doubean

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.github.bumblebee202111.doubean.data.*
import com.github.bumblebee202111.doubean.ui.ShelfFeed
import com.github.bumblebee202111.doubean.ui.readableInk
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class Guard998Test {
    private fun ready() = ShelfFeed().apply {
        titles = (1..10).map { Title("$it","书$it","https://img1.doubanio.com/$it.jpg","",Section.BOOK) }
    }

    @Test fun firstAutomaticMixSurvivesSecondTapDuringSaveAndDuringRead() = runBlocking {
        val feed = ready()
        val began = CompletableDeferred<Unit>()
        val unblock = CompletableDeferred<Unit>()
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            feed.refreshDaily(Section.BOOK,8,false,{
                assertTrue(feed.supplementing)
            }) {
                began.complete(Unit)
                unblock.await()
                feed.titles.map { row -> row.copy(id="9"+row.id) }
            }
        }
        withTimeout(2000) { began.await() }
        assertTrue(feed.supplementing)
        feed.refreshDaily(Section.BOOK,9,true,{ fail("concurrent save") }) { error("duplicate read") }
        assertEquals(8L,feed.daily?.day)
        unblock.complete(Unit)
        job.join()
        assertFalse(feed.supplementing)
        assertTrue(feed.daily!!.secondary.isNotEmpty())
    }

    @Test fun cancellationAtFirstSaveReleasesGuard() = runBlocking {
        val feed = ready()
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            feed.refreshDaily(Section.BOOK,9,false,{ awaitCancellation() }) { error("unexpected read") }
        }
        assertTrue(feed.supplementing)
        job.cancelAndJoin()
        assertFalse(feed.supplementing)
    }

    @Test fun lowContrastWallpaperAndTintUseReadableRole() {
        val colors = listOf(Color(0xFFF9C84B),Color(0xFFB87100),Color(0xFF007618),Color.Black,Color.White)
        for (i in 0..255) for (ink in colors) {
            val surface = Color(i,255-i,i)
            val actual = readableInk(ink,surface)
            fun ratio(color:Color): Float {
                val a = surface.luminance()+.05f
                val b = color.luminance()+.05f
                return maxOf(a,b)/minOf(a,b)
            }
            assertTrue(ratio(actual)>=4.5f)
            if (ratio(ink)>=4.5f) assertEquals(ink,actual)
        }
    }
}
