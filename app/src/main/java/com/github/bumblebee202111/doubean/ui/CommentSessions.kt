package com.github.bumblebee202111.doubean.ui

import androidx.compose.runtime.*
import com.github.bumblebee202111.doubean.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
    subject: Title, cached: Details?, firstPages: PreviewCache<Pair<String,Boolean>,CommentPage>,
    directComments: Boolean = false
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
    var detailProblem by mutableStateOf<String?>(null)
    var restriction by mutableStateOf<String?>(null)
    var source by mutableStateOf("条目资料")
    // A score opens an independent short feed. Only after visiting the detail
    // tab should Back from a star filter land on its chart.
    private var shortcut = directComments
    private var metadataRequested = !directComments
    var tab = if (directComments) 1 else 0
        set(page) {
            field = page
            if (page == 0) shortcut = false
            if (page == 0 || order == 2) metadataRequested = true
        }
    fun needsDetails(page: Int) = metadataRequested || page == 0 || order == 2
    fun exitsSubject(targetPage: Int) = shortcut || targetPage == 0

    var order by mutableIntStateOf(0)
    var stars by mutableIntStateOf(0)
    val readingShorts get() = feeds.any { it.busy }
    var article by mutableStateOf<OpenArticle?>(null)
    private val revealed = mutableStateMapOf<String,String>()
    private val positions = mutableMapOf<Pair<Int,Int>, CommentSpot>()
    private val reading = mutableMapOf<String, ArticleSpot>()

    fun position(order: Int, stars: Int) =
        positions.getOrPut(order to (if (order == 2) 0 else stars)) { CommentSpot() }

    fun open(entry: Review) {
        article = OpenArticle(entry, reading.getOrPut(entry.id) { ArticleSpot() })
    }

    fun shown(comment: ShortComment) = comment.spoiler && revealed[comment.id] == comment.body

    fun toggleSpoiler(comment: ShortComment) {
        if (!comment.spoiler) return
        if (shown(comment)) revealed.remove(comment.id) else revealed[comment.id] = comment.body
    }

    fun filter(value: Int) {
        if (order == 2) order = 0
        stars = value
    }

    fun fromChart(star: Int) {
        if (star == 0) order = 0
        filter(star)
    }
}

internal class ThreadPage {
    var rows by mutableStateOf(emptyList<ShortComment>())
    var next by mutableStateOf<Int?>(0)
    var requested by mutableStateOf(false)
        private set
    var problem by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var limited by mutableStateOf(false)
        private set
    var chronological by mutableStateOf(true)

    fun more() {
        if (busy || requested || next == null) return
        problem = null
        requested = true
    }

    // First pages run once when selected. Later pages and failed reads must
    // have a new user request. Never discard previous rows on failure.
    suspend fun load(latest: Boolean, limit: (String)->Unit, read: suspend (Int)->CommentPage) {
        val offset = next ?: return
        if (busy || problem != null || (offset != 0 && !requested)) return
        busy = true
        try {
            val page = read(offset)
            val before = rows
            // The parser already de-duplicates the first page on the IO dispatcher.
            // Move larger merges and ordering checks off the UI thread.
            val (merged, ordered) = if (before.isEmpty()) {
                page.rows to (!latest || Comments.newestFirst(page.rows))
            } else withContext(Dispatchers.Default) {
                val combined = Comments.merge(before, page.rows)
                combined to (!latest || Comments.newestFirst(combined))
            }
            limited = merged.size == before.size && page.rows.isNotEmpty()
            next = page.next?.takeIf { it > offset && !limited }
            rows = merged
            chronological = ordered
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (e: Exception) {
            problem = e.readMessage()
            if (e.accessLimited()) limit(e.readMessage())
        } finally {
            requested = false
            busy = false
        }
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

    fun restore(blocks: List<ReviewBlock>, review: Review, notice: Boolean): Pair<Int,Int> {
        val headers = (if (review.author.isBlank()) 1 else 2) + (if (notice) 1 else 0)
        return restore(blocks, headers)
    }
}
