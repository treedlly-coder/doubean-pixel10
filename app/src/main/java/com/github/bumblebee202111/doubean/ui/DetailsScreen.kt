package com.github.bumblebee202111.doubean.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.semantics.*
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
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
    active: Boolean, verified: () -> Unit, saved: (com.github.bumblebee202111.doubean.feature.login.PersonalRating) -> Unit,
    related: (Title) -> Unit,
    open: (Page) -> Unit, back: () -> Unit, cover: @Composable (Title, Modifier) -> Unit, overview:Overview, seek:suspend (Float?)->Unit
) {
    var zoom by remember(subject) { mutableStateOf(false) }
    var review by remember(subject) { mutableStateOf<Review?>(null) }
    var result by remember(subject) { mutableStateOf(details[subject.page]) }
    var finished by remember(subject) { mutableStateOf(result != null) }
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
        val leaving = review == null && pager.currentPage == 0
        try {
            events.collect { event ->
                if (leaving) seek(event.progress) else scale.snapTo(1f - event.progress * .055f)
            }
            exit()
        } catch (cancel: CancellationException) {
            if (leaving) seek(null)
            throw cancel
        } finally {
            scope.launch { scale.animateTo(1f, spring()) }
        }
    }
    LaunchedEffect(subject, retry, visible) {
        if (!visible || finished) return@LaunchedEffect
        problem = null
        try {
            val detail = DetailsSource.load(subject) { result = it }
            if (details.size >= 12) details.remove(details.keys.first())
            details[subject.page] = detail
            result = detail
            finished = true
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
    val tint = remember(displayed.image) { mutableStateOf<Color?>(null) }
    val rating = rememberRatingPanel(subject, active, visible, open, verified, saved, tint, overview)
    var expanded by remember(subject) { mutableStateOf(false) }
    var overflow by remember(subject) { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize().graphicsLayer { scaleX = scale.value; scaleY = scale.value }) {
        Column(Modifier.safeDrawingPadding()) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                IconButton(onClick = exit) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回") }
                if (review == null) {
                    PrimaryTabRow(selectedTabIndex = pager.currentPage, modifier = Modifier.weight(1f), divider = {}) {
                        listOf("详情","评论").forEachIndexed { index, title ->
                            Tab(selected = pager.currentPage == index, onClick = {
                                scope.launch { pager.animateScrollToPage(index) }
                            }, text = { Text(title, style = MaterialTheme.typography.titleMedium) })
                        }
                    }
                } else Text("长评", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    open(Page(subject.title, subject.page))
                }) { Icon(Icons.AutoMirrored.Rounded.OpenInNew, "豆瓣原页") }
            }
            val article = review
            if (article != null) {
                Article(subject, article)
            } else {
                HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalAlignment = androidx.compose.ui.Alignment.Top) { index ->
                    if (index == 1) {
                        comments()
                    } else {
                        LazyColumn(state = list, contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                    CompositionLocalProvider(LocalPosterTint provides tint) {
                                        cover(displayed, Modifier.fillMaxWidth(.39f).aspectRatio(.7f)
                                            .semantics { contentDescription = "查看大图" }.clickable(enabled = displayed.image != null, onClickLabel = "查看大图") { zoom = true })
                                    }
                                    Column(Modifier.weight(1f).align(Alignment.CenterVertically),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(subject.title, LocalTransition.current(subject.page+"#title",Modifier), style = MaterialTheme.typography.headlineSmall)
                                        val line = subject.subtitle.ifBlank { subject.note.takeUnless { it.startsWith("★") }.orEmpty() }
                                        if (line.isNotBlank()) Text(line, maxLines = 3, overflow = TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                                        Score(result?.score?.takeIf { it.isNotBlank() } ?: subject.score,
                                            result?.votes?.takeIf { it > 0 } ?: subject.votes)
                                    }
                                }
                            }
                            val parts = result?.distribution.orEmpty()
                            if (parts.size == 5) item(key = "distribution") { StarChart(parts) }
                            item(key = "ratings") { rating() }
                            val data = result
                            if (data != null && data.retryAfter > 0L) item(key="retryDetails") {
                                var ready by remember(data.retryAfter) { mutableStateOf(false) }
                                LaunchedEffect(data.retryAfter) {
                                    kotlinx.coroutines.delay((data.retryAfter-android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0))
                                    ready = true
                                }
                                TextButton(enabled=ready && (finished || problem!=null),onClick={ finished=false; retry++ }) {
                                    Text(if (ready) "重新加载缺失资料" else "部分资料暂不可用，请稍后重试")
                                }
                            }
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
                                    Text(data.description, Modifier.animateContentSize(), style = MaterialTheme.typography.bodyLarge,
                                        maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                                        onTextLayout = { if (!expanded) overflow = it.hasVisualOverflow })
                                    if (expanded || overflow) TextButton(onClick = { expanded = !expanded }) {
                                        Text(if (expanded) "收起" else "展开")
                                    }
                                }
                                if (subject.section == Section.BOOK) {
                                    if (data.authorIntro.isNotBlank()) item(key = "author") {
                                        ExtraText("作者简介",data.authorIntro)
                                    }
                                    if (data.contents.isNotBlank()) item(key = "contents") {
                                        ExtraText("目录",data.contents)
                                    }
                                }
                                if (data.cast.isNotEmpty()) item {
                                    Text("演职员", style = MaterialTheme.typography.titleLarge)
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        contentPadding = PaddingValues(vertical = 10.dp)) {
                                        items(data.cast) { person ->
                                            Column(Modifier.width(80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                                Box(Modifier.size(66.dp).clip(CircleShape).background(MaterialTheme.colorScheme.tertiaryContainer),
                                                    contentAlignment = Alignment.Center) {
                                                    Text(person.name.take(1), style = MaterialTheme.typography.titleLarge,
                                                        color = MaterialTheme.colorScheme.onTertiaryContainer)
                                                    if (person.avatar != null) AsyncImage(person.avatar, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                                }
                                                Text(person.name, Modifier.padding(top = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                                    style = MaterialTheme.typography.labelMedium)
                                                Text(person.role, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                                val facts = data.facts.distinct().filterNot { fact ->
                                    data.cast.isNotEmpty() && (fact.startsWith("导演  ") || fact.startsWith("主演  ")) &&
                                        fact.substringAfter("  ").split(" / ").all { name -> data.cast.any { it.name == name } }
                                }
                                if (facts.isNotEmpty()) item {
                                    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large) {
                                        Text(facts.joinToString("\n"), Modifier.fillMaxWidth().padding(16.dp),
                                            style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                                if (finished && !data.mobileRestricted) item(key = "more") {
                                    RelatedTitles(subject, data, details, visible, related)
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

@Composable
private fun ExtraText(heading: String, body: String) {
    var expanded by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    Column(Modifier.animateContentSize()) {
        Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(heading, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Text(if (expanded) "收起" else "展开", color = MaterialTheme.colorScheme.primary)
        }
        if (expanded) Text(body, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun RelatedTitles(subject: Title, data: Details, cache: MutableMap<String,Details>, visible:Boolean, select: (Title) -> Unit) {
    var rows by remember(subject) { mutableStateOf(data.related) }
    LaunchedEffect(subject, data, visible) {
        if (!visible) return@LaunchedEffect
        if (data.related.isNotEmpty()) { rows = data.related; return@LaunchedEffect }
        if (rows.isNotEmpty() || cache[subject.page] == null) return@LaunchedEffect
        try {
            rows = Catalog.related(subject)
            cache[subject.page]?.let { cache[subject.page] = it.copy(related = rows) }
        } catch (cancel: CancellationException) { throw cancel }
          catch (_: Exception) { /* Optional recommendations should never block the main page. */ }
    }
    if (rows.isEmpty()) return
    Column {
        Text(if (subject.section == Section.BOOK) "相关图书" else "相关影视", style = MaterialTheme.typography.titleLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
            items(rows, key = { it.page }) { row ->
                Column(Modifier.width(106.dp).clickable { select(row) }) {
                    Poster(row,LocalTransition.current(row.page,Modifier.fillMaxWidth().aspectRatio(.68f)))
                    PosterCaption(row.title,row.score,row.note)
                }
            }
        }
    }
}
