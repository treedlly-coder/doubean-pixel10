package com.github.bumblebee202111.doubean.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.bumblebee202111.doubean.data.*
import kotlinx.coroutines.*

internal class SearchSession(val query:String, filter:Int) {
    val feeds = mutableStateMapOf<Boolean,SearchFeed>()
    val tasks = mutableStateMapOf<Boolean,Int>()
    val positions = List(4) { LazyListState() }
    var category by mutableIntStateOf(if (SubjectSearch.isIsbn(query)) 1 else filter)
    val sources get() = when(category) {
        0 -> listOf(true,false)
        1 -> listOf(true)
        else -> listOf(false)
    }
    fun request(book:Boolean) {
        val offset = feeds[book]?.next ?: return
        if (book !in tasks.keys) tasks[book] = offset
    }

    @Composable
    fun Load() {
        LaunchedEffect(category) {
            sources.forEach { if (it !in feeds.keys) tasks[it] = 0 }
        }
        for (books in listOf(true,false)) key(books) {
            val offset = tasks[books]
            LaunchedEffect(offset) {
                if (offset == null) return@LaunchedEffect
                val current = feeds[books] ?: SearchFeed()
                try {
                    if (offset == 0 && current.failure == null) delay(500)
                    if (!books && category == 0 && current.failure == null) delay(150)
                    val data = SubjectSearch.page(books,query,offset)
                    ensureActive()
                    feeds[books] = current.append(data)
                } catch (cancel: CancellationException) { throw cancel }
                  catch (e: Exception) { ensureActive(); feeds[books] = current.copy(failure=e.readMessage()) }
                tasks.remove(books)
            }
        }
    }
}

@Composable
internal fun SearchResults(session:SearchSession, pick:(Title)->Unit, overview:Overview,
    cover:@Composable (Title,Modifier)->Unit, selected:(Int)->Unit) = with(session) {
    val labels = listOf("全部","图书","电影","电视剧")
    val view = LocalView.current
    val focus = LocalFocusManager.current
    val tab = category
    Segments(labels,tab,Modifier.padding(horizontal=16.dp,vertical=6.dp)) { i ->
        if (tab != i) {
            focus.clearFocus()
            view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
            category = i
            selected(i)
        }
    }
    val books = feeds[true]?.rows.orEmpty()
    val films = feeds[false]?.rows.orEmpty()
    val rows = remember(tab,books,films,query) {
        when (tab) {
            0 -> SubjectSearch.ranked(feeds[true]?.term ?: feeds[false]?.term ?: query,books,films)
            1 -> books
            else -> films.filter { it.section == Section.entries[tab-1] }
        }
    }
    val groups = sources
    val fetching = groups.any { it in tasks.keys || it !in feeds.keys }
    val failures = groups.filter { feeds[it]?.failure != null && it !in tasks.keys }
    val more = groups.filter { feeds[it]?.next != null && feeds[it]?.failure == null }
    val limited = groups.any { feeds[it]?.limited == true }
    val state = positions[tab]
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }.collect { if (it) focus.clearFocus() }
    }
    if (fetching && rows.isNotEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
    LazyColumn(state = state, modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal=16.dp,vertical=8.dp),
        verticalArrangement=Arrangement.spacedBy(10.dp)) {
        if (limited) item { Text("仅获取到部分结果，试试完整名称或原名",style=MaterialTheme.typography.bodyMedium) }
        items(rows,key={ it.page },contentType={ "title" }) { row ->
            Surface(onClick={ pick(row) },shape=MaterialTheme.shapes.large,
                color=MaterialTheme.colorScheme.surfaceContainerLow) {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement=Arrangement.spacedBy(14.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Box {
                        cover(row,Modifier.width(82.dp).aspectRatio(.7f))
                        overview.marks[row.page]?.let { MarkBadge(row,it,Modifier.align(Alignment.TopEnd).padding(4.dp)) }
                    }
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        Text(row.title, LocalTransition.current(row.page+"#title",Modifier),
                            style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            Surface(shape=MaterialTheme.shapes.small,color=MaterialTheme.colorScheme.secondaryContainer) {
                                Text(row.section.title, Modifier.padding(horizontal=7.dp,vertical=3.dp),style=MaterialTheme.typography.labelMedium)
                            }
                            if (row.score.isNotBlank()) Text("★ "+row.score,color=MaterialTheme.colorScheme.primary,
                                style=MaterialTheme.typography.titleSmall)
                            if (row.votes>0) Text("${row.votes} 人",style=MaterialTheme.typography.labelSmall)
                        }
                        if (row.subtitle.isNotBlank()) Text(row.subtitle,style=MaterialTheme.typography.bodySmall,
                            color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=3,overflow=TextOverflow.Ellipsis)
                    }
                }
            }
        }
        for (group in failures) item(key="error$group") {
            val prefix = if (group) "图书" else "影视"
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(prefix + " · " + feeds[group]?.failure.orEmpty(), Modifier.weight(1f),
                    color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodyMedium)
                TextButton(onClick={ request(group) }) { Text("重试") }
            }
        }
        item(key="tail") {
            Box(Modifier.fillMaxWidth().padding(vertical=12.dp),contentAlignment=Alignment.Center) {
                when {
                    fetching -> LoadingIndicator()
                    more.isNotEmpty() -> {
                        // Only auto-advance on a user scroll. Sparse TV pages stay reachable manually.
                        val scrolling = state.isScrollInProgress
                        if (scrolling && rows.size >= 6) LaunchedEffect(rows.size) { more.forEach { request(it) } }
                        FilledTonalButton(onClick={ more.forEach { request(it) } }) {
                            Text(if (rows.isEmpty()) "本页无匹配，继续查找" else "加载更多")
                        }
                    }
                    rows.isEmpty() && failures.isEmpty() && !limited ->
                        Text("未找到相关条目，试试原名、作者或其他分类")
                    rows.isNotEmpty() && failures.isEmpty() && !limited ->
                        Text("共 ${rows.size} 条", style=MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
