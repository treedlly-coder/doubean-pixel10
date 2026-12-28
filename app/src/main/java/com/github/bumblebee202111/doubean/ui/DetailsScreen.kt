package com.github.bumblebee202111.doubean.ui

import android.view.HapticFeedbackConstants
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.github.bumblebee202111.doubean.data.*
import com.github.bumblebee202111.doubean.feature.login.Page
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun DetailsScreen(
    subject: Title, details: MutableMap<String, Details>, visible: Boolean,
    active: Boolean, verified: () -> Unit,
    open: (Page) -> Unit, back: () -> Unit, cover: @Composable (Title, Modifier) -> Unit
) {
    var zoom by remember(subject) { mutableStateOf(false) }
    var review by remember(subject) { mutableStateOf<Review?>(null) }
    var result by remember(subject) { mutableStateOf(details[subject.page]) }
    var problem by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    val list = rememberLazyListState()
    val view = LocalView.current
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(pageCount = { 2 })
    val comments = rememberCommentList(subject, visible && pager.currentPage == 1, result, { review = it }) {
        open(Page("豆瓣短评", subject.page + "comments/"))
    }
    val exit: () -> Unit = {
        when {
            review != null -> review = null
            pager.currentPage == 1 -> { scope.launch { pager.animateScrollToPage(0) } }
            else -> back()
        }
    }
    PredictiveBackHandler(enabled = visible && !zoom) { events ->
        try {
            events.collect { event -> scale.snapTo(1f - event.progress * 0.075f) }
            exit()
        } catch (cancel: CancellationException) {
            throw cancel
        } finally {
            scope.launch { scale.animateTo(1f, spring()) }
        }
    }
    LaunchedEffect(subject, retry) {
        if (result != null) return@LaunchedEffect
        problem = null
        try {
            val detail = DetailsSource.load(subject) { result = it }
            if (details.size >= 12) details.remove(details.keys.first())
            details[subject.page] = detail
            result = detail
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (e: Exception) {
            problem = when (e) {
                is SiteCheck -> "豆瓣返回了验证页。可打开原页完成验证并查看。"
                is CatalogHttp -> "豆瓣暂未提供详情（HTTP ${e.status}）。"
                is java.net.UnknownHostException, is java.net.SocketTimeoutException -> "网络连接失败，请稍后重试。"
                else -> "未取得完整资料，可重试或在豆瓣原页查看。"
            }
        }
    }
    val displayed = remember(subject, result?.artwork) {
        val urls = (result?.artwork.orEmpty() + subject.posters).distinct()
        subject.copy(image = urls.firstOrNull(), alternatives = urls.drop(1))
    }
    val rating = rememberRatingPanel(subject, result, active, visible, open, verified)
    Surface(Modifier.fillMaxSize().graphicsLayer { scaleX = scale.value; scaleY = scale.value }) {
        Column(Modifier.safeDrawingPadding()) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                IconButton(onClick = exit) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回") }
                Text(if (review == null) subject.section.title else "长评", Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    open(Page(subject.title, subject.page))
                }) { Text("豆瓣原页") }
            }
            val article = review
            if (article != null) {
                Article(subject, article)
            } else {
                PrimaryTabRow(selectedTabIndex = pager.currentPage) {
                    listOf("详情","评论").forEachIndexed { index, title ->
                        Tab(selected = pager.currentPage == index, onClick = {
                            scope.launch { pager.animateScrollToPage(index) }
                        }, text = { Text(title) })
                    }
                }
                HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalAlignment = androidx.compose.ui.Alignment.Top) { index ->
                    if (index == 1) {
                        comments()
                    } else {
                        LazyColumn(state = list, contentPadding = PaddingValues(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                    cover(displayed, Modifier.fillMaxWidth(.35f).aspectRatio(.70f)
                                        .clickable(enabled = displayed.image != null, onClickLabel = "查看大图") { zoom = true })
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(subject.title, style = MaterialTheme.typography.headlineSmall)
                                        val line = subject.subtitle.ifBlank { subject.note.takeUnless { it.startsWith("★") }.orEmpty() }
                                        if (line.isNotBlank()) Text(line, maxLines = 5, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                            item(key = "ratings") { rating() }
                            val data = result
                            if (data == null) item {
                                if (problem != null) {
                                    Text(problem.orEmpty())
                                    Row {
                                        TextButton(onClick = { retry++ }) { Text("重试") }
                                        TextButton(onClick = { open(Page(subject.title, subject.page)) }) { Text("打开原页") }
                                    }
                                } else LinearProgressIndicator(Modifier.fillMaxWidth())
                            } else {
                                if (data.description.isNotEmpty()) item {
                                    Text("简介", style = MaterialTheme.typography.titleLarge)
                                    Spacer(Modifier.height(8.dp))
                                    Text(data.description, style = MaterialTheme.typography.bodyLarge)
                                }
                                if (data.facts.isNotEmpty()) item {
                                    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large) {
                                        Text(data.facts.joinToString("\n"), Modifier.fillMaxWidth().padding(16.dp),
                                            style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (zoom) PosterViewer(displayed) { zoom = false }
}

@Composable
private fun Article(subject: Title, review: Review) {
    var paragraphs by remember { mutableStateOf<List<String>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(review.id, reload) {
        failed = false
        try { paragraphs = DetailsSource.read(subject, review) }
        catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { failed = true }
    }
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { Text(review.heading, style = MaterialTheme.typography.headlineSmall) }
        item { Text(review.author, color = MaterialTheme.colorScheme.primary) }
        if (failed) item { TextButton(onClick = { reload++ }) { Text("长评加载失败，点此重试") } }
        else if (paragraphs == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        items(paragraphs.orEmpty()) { Text(it, style = MaterialTheme.typography.bodyLarge) }
    }
}
