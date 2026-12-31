package com.github.bumblebee202111.doubean.ui

import androidx.compose.runtime.*
import com.github.bumblebee202111.doubean.data.*

/** Owned by ShelfModel. Keep only the current work, without retaining a View,
 *  activity, LazyListState or coroutine across configuration changes. */
internal class CommentSessions {
    private var active: CommentFilters? = null

    fun existing(subject: Title) = active?.takeIf { it.page == subject.page && it.section == subject.section }
    fun retain(filters: CommentFilters) { active = filters }
    fun leaveUnless(page: String?) {
        if (active?.page != page) active = null
    }
}

internal class CommentFilters(
    subject: Title, cached: Details?, firstPages: PreviewCache<Pair<String,Boolean>,CommentPage>
) {
    val page = subject.page
    val section = subject.section
    val feeds = List(2) { index ->
        ThreadPage().apply {
            firstPages[subject.page to (index == 1)]?.let { cachedPage ->
                rows = cachedPage.rows
                next = cachedPage.next
                chronological = index == 0 || Comments.newestFirst(rows)
            }
        }
    }
    // A partial result and any denial must stay together, and only on this screen.
    var result by mutableStateOf(cached)
    var finished by mutableStateOf(cached != null)
    var restriction by mutableStateOf<String?>(null)
    var source by mutableStateOf("条目资料")
    var tab = 0
    var order by mutableIntStateOf(0)
    var stars by mutableIntStateOf(0)
    var readingShorts by mutableStateOf(false)
    var article by mutableStateOf<OpenArticle?>(null)
    val revealed = mutableStateMapOf<String,Boolean>()
    private val positions = mutableMapOf<Pair<Int,Int>, CommentSpot>()
    private val reading = mutableMapOf<String, ArticleSpot>()

    fun position(order: Int, stars: Int) =
        positions.getOrPut(order to (if (order == 2) 0 else stars)) { CommentSpot() }

    fun open(entry: Review) {
        article = OpenArticle(entry, reading.getOrPut(entry.id) { ArticleSpot() })
    }

    fun filter(value: Int) {
        if (order == 2) order = 0
        stars = value
    }
}

/** Match by stable row ID, since narrow windows add a scrolling controls row. */
internal class CommentSpot {
    var key: String? = null
    var offset = 0
    fun restore(inline: Boolean, reviews: List<Review>, rows: List<ShortComment>, notice: Boolean = false): Pair<Int,Int> {
        val target = key ?: return 0 to 0
        val index = when {
            target.startsWith("long-") -> reviews.indexOfFirst { it.id == target.removePrefix("long-") }
            target.startsWith("short-") -> rows.indexOfFirst { it.id == target.removePrefix("short-") }
            else -> -1
        }
        val headers = (if (inline) 1 else 0) + (if (notice && target.startsWith("long-")) 1 else 0)
        return if (index < 0) 0 to 0 else (index + headers) to offset
    }
}

// Only an open article owns the public body. Closing it drops the text and keeps a
// small paragraph anchor in memory. Reopening still requires the spoiler prompt.
internal class OpenArticle(val review: Review, val spot: ArticleSpot) {
    val id get() = review.id
    var blocks by mutableStateOf<List<ReviewBlock>?>(null)
    var error by mutableStateOf<String?>(null)
}

internal class ArticleSpot {
    private var index = -1
    private var offset = 0
    private var fingerprint = 0

    fun save(blocks: List<ReviewBlock>, paragraph: Int, pixels: Int) {
        index = paragraph
        offset = pixels
        fingerprint = blocks.getOrNull(paragraph)?.hashCode() ?: 0
    }

    fun restore(blocks: List<ReviewBlock>, headers: Int): Pair<Int,Int> {
        if (index < 0) return 0 to 0
        // A new paragraph may have been inserted since the previous read.
        val match = if (blocks.getOrNull(index)?.hashCode() == fingerprint) index
            else blocks.indices.filter { blocks[it].hashCode() == fingerprint }.minByOrNull { kotlin.math.abs(it - index) }
        return if (match == null) 0 to 0 else (match + headers) to offset
    }
}
