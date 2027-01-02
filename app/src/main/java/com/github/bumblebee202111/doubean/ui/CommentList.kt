package com.github.bumblebee202111.doubean.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.github.bumblebee202111.doubean.core.theme.DoubeanTheme
import com.github.bumblebee202111.doubean.data.*

private val chips = listOf(Comments.GOOD to "好评", 3 to "中评", Comments.POOR to "差评",
    5 to "5 星", 4 to "4 星", 2 to "2 星", 1 to "1 星")

@Composable
internal fun rememberCommentList(
    subject: Title, firstPages: PreviewCache<Pair<String,Boolean>,CommentPage>,
    restricted: String?, limit: (String)->Unit, selected: Boolean, details: Details?,
    filters:CommentFilters, detailsLoading:Boolean, detailProblem:String?, retryDetails:()->Unit,
    onReview: (Review) -> Unit, original: () -> Unit
): @Composable () -> Unit {
    val view = androidx.compose.ui.platform.LocalView.current
    val feeds = filters.feeds
    var pending by remember(subject) { mutableStateOf<Review?>(null) }
    pending?.let { entry ->
        AlertDialog(onDismissRequest={pending=null},title={Text("这篇长评可能含剧透")},
            text={Text("是否继续阅读正文？")},
            confirmButton={TextButton(enabled=restricted==null && details?.limit == null,onClick={pending=null;onReview(entry)}) {Text("继续阅读")}},
            dismissButton={TextButton(onClick={pending=null}) {Text("取消")}})
    }
    val order=filters.order
    val feed=feeds[if (order==1) 1 else 0]
    val blocked = details?.limit?.blocksShort == true
    LaunchedEffect(subject,selected,order,feed.requested,blocked,restricted,detailsLoading) {
        if (!selected || order==2 || blocked || restricted!=null || detailsLoading) return@LaunchedEffect
        feed.load(order==1, limit) { offset ->
            val page = Comments.load(subject,offset,order==1)
            if (offset==0 && page.rows.isNotEmpty() && page.rows.size<=20) {
                firstPages[subject.page to (order==1)] = page
            }
            page
        }
    }
    return {
        val stars=filters.stars
        val localOnly=(restricted!=null || blocked) && feeds[1].rows.isEmpty() && feeds[0].rows.isNotEmpty()
        val source=if (order==1 && localOnly) feeds[0].rows else feed.rows
        val sorted = remember(source, order, localOnly, feed.chronological) {
            Comments.filtered(source, 0, order == 1 && (localOnly || !feed.chronological))
        }
        val filtered = remember(sorted, stars) { Comments.filtered(sorted, stars, false) }
        val reviews=details?.reviews.orEmpty()
        val spot = remember(filters, order, stars) { filters.position(order, stars) }
        val counts = remember(source) { Comments.counts(source) }
        val colors=MaterialTheme.colorScheme
        val stop = if (order==2 && details?.limit!=null)
            details.limit.notice(shortUnavailable=restricted!=null, longPage=true)
        else restricted ?: details?.limit?.takeIf { it.blocksShort }?.message
        fun chooseStars(value: Int) {
            if (value != stars) view.feedback(Feedback.Light)
            filters.filter(value)
        }
        val controls: @Composable () -> Unit = {
            Column(verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Segments(listOf("热门短评",if (!localOnly && feeds[1].chronological) "最新" else "按时间","长评"),order) {
                    if (order != it) view.feedback(Feedback.Selection)
                    filters.order=it
                }
                if (order!=2) {
                    val index=chips.indexOfFirst { it.first==stars }.coerceAtLeast(0)
                    val strip=rememberLazyListState()
                    LaunchedEffect(stars, counts, LocalDensity.current.fontScale) {
                        if (stars == 0) strip.scrollToItem(0) else if (strip.layoutInfo.visibleItemsInfo.none { it.index==index &&
                                it.offset>=0 && it.offset+it.size<=strip.layoutInfo.viewportEndOffset })
                            strip.scrollToItem(index.coerceAtLeast(0))
                    }
                    Row(horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                        FilterChip(stars==0,{chooseStars(0)},label={Text("全部")})
                        LazyRow(state=strip,modifier=Modifier.motionRate(strip.isScrollInProgress),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                            items(chips, key={ it.first }) { (n,label) ->
                                FilterChip(stars==n,{chooseStars(if (stars==n) 0 else n)},label={
                                    Text(if (source.isEmpty()) label else "$label ${counts[n]}",maxLines=1)
                                })
                            }
                        }
                    }
                    val mode=when {
                        stop!=null && source.isEmpty() -> "暂停加载"
                        feed.problem!=null && !localOnly -> "加载未完成"
                        order==0 -> "热门"
                        localOnly -> "最新受限，仅按已加载时间排序"
                        feed.chronological -> "最新"
                        else -> "仅按已加载时间排序"
                    }
                    val tag=when(stars) {
                        0 -> "全部"
                        Comments.GOOD -> "4–5 星"
                        Comments.POOR -> "1–2 星"
                        else -> "$stars 星"
                    }
                    if (stop!=null && source.isNotEmpty()) Text(stop,style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
                    Text("$mode · $tag · ${filtered.size} 条 / 已加载 ${source.size} 条",style=MaterialTheme.typography.labelMedium,
                        color=colors.onSurfaceVariant)
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment=Alignment.TopCenter) {
            // In landscape or with large fonts let all controls scroll out with the list.
            val inline = maxHeight < 360.dp || LocalDensity.current.fontScale > 1.35f
            val position = remember(spot, inline) {
                val (index, offset) = spot.restore(inline, reviews, filtered, notice = stop != null)
                LazyListState(index, offset)
            }
            DisposableEffect(position) {
                onDispose {
                    val index = position.firstVisibleItemIndex
                    val offset = position.firstVisibleItemScrollOffset
                    val first = position.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                    if (first != null) {
                        // At the very top keep filters visible when the layout becomes compact.
                        spot.key = if (index == 0 && offset == 0) null else first.key as? String
                        spot.offset = offset
                    }
                }
            }
            val threshold = with(LocalDensity.current) { 16.dp.toPx() }
            var hidden by remember(position, stars, inline) { mutableStateOf(false) }
            val motion = remember(position, stars, threshold, inline) {
                object : NestedScrollConnection {
                    private var distance = 0f
                    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                        if (inline || source != NestedScrollSource.UserInput) return Offset.Zero
                        if (distance * consumed.y < 0) distance = 0f
                        distance += consumed.y
                        if (kotlin.math.abs(distance) >= threshold) {
                            // If hiding the controls makes the entire list fit they immediately
                            // pop back. Keep them up for a list with only a few dp of overflow.
                            val layout = position.layoutInfo
                            val beyond = (layout.visibleItemsInfo.lastOrNull()?.index ?: -1) < layout.totalItemsCount - 2
                            val enough = beyond || position.firstVisibleItemIndex > 0 ||
                                position.firstVisibleItemScrollOffset > threshold * 10
                            hidden = distance < 0 && (hidden || enough)
                            distance = 0f
                        }
                        return Offset.Zero
                    }
                }
            }
            Column(Modifier.widthIn(max=640.dp).fillMaxSize().padding(horizontal=16.dp)) {
                if (!inline) AnimatedVisibility(
                    visible = !hidden || !position.canScrollBackward,
                    enter = expandVertically(), exit = shrinkVertically()
                ) { Box(Modifier.padding(top=4.dp,bottom=6.dp)) { controls() } }
                LazyColumn(state=position,modifier=Modifier.weight(1f).motionRate(position.isScrollInProgress).nestedScroll(motion),
                    contentPadding=PaddingValues(vertical=8.dp),
                    verticalArrangement=Arrangement.spacedBy(16.dp)) {
                    if (inline) item(key="filters") { controls() }
                    if (order==2) {
                        if (reviews.isEmpty()) item {
                            if (stop!=null) Text(stop,color=colors.onSurfaceVariant)
                            else if (detailsLoading) ReadingPlaceholder()
                            else if (detailProblem!=null) {
                                Text(detailProblem,color=colors.onSurfaceVariant)
                                TextButton(onClick=retryDetails) { Text("重试") }
                            } else if (details!=null && details.retryAfter>0L) {
                                Text("长评暂时无法加载",color=colors.onSurfaceVariant)
                                SupplementRetry(details.retryAfter,true,retryDetails)
                            }
                            else Text("暂未获取到公开长评",style=MaterialTheme.typography.bodyMedium)
                        }
                        if (stop!=null && reviews.isNotEmpty()) item { Text(stop,color=colors.onSurfaceVariant) }
                        items(reviews,key={ "long-"+it.id },contentType={"review"}) { review ->
                            Surface(enabled=stop==null,onClick={if (review.spoiler) pending=review else onReview(review)},
                                color=colors.surfaceContainerLow,shape=MaterialTheme.shapes.large) {
                                Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                    Text(if (review.spoiler) "可能含剧透 · 点击确认后阅读" else review.heading,
                                        style=MaterialTheme.typography.titleMedium)
                                    if (review.author.isNotBlank()) Text(review.author,style=MaterialTheme.typography.bodyMedium,color=colors.primary)
                                }
                            }
                        }
                    } else {
                        items(filtered,key={ "short-"+it.id },contentType={"comment"}) { c ->
                            val shown = filters.shown(c)
                            CommentCard(c,shown) {
                                view.feedback(Feedback.Light)
                                filters.toggleSpoiler(c)
                            }
                        }
                        // The loading/empty state must not anchor the viewport to the footer
                        // when comments replace it. Only real comments keep a stable ID.
                        item {
                            when {
                                stop == null && source.isEmpty() && (feed.busy || detailsLoading ||
                                    feed.problem == null && feed.next == 0) -> ReadingPlaceholder()
                                feed.busy -> LinearProgressIndicator(Modifier.fillMaxWidth())
                                stop!=null -> {
                                    if (source.isEmpty()) {
                                        Text(stop,color=colors.onSurfaceVariant)
                                        Text("暂无已加载的短评，可稍后重新打开。",style=MaterialTheme.typography.bodyMedium)
                                    } else if (filtered.isEmpty()) {
                                        Text("已加载的短评中没有匹配项")
                                        TextButton(onClick={chooseStars(0)}) { Text("查看全部已加载短评") }
                                    }
                                    TextButton(onClick=original) { Text("查看原页") }
                                }
                                feed.problem!=null -> {
                                    Surface(modifier = Modifier.fillMaxWidth(), color = colors.surfaceContainerLow,
                                        shape = MaterialTheme.shapes.large) {
                                        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (source.isNotEmpty()) Text("下一页加载失败，已保留 ${source.size} 条短评",
                                                style = MaterialTheme.typography.titleSmall)
                                            Text(feed.problem.orEmpty(), style = MaterialTheme.typography.bodyMedium,
                                                color = colors.onSurfaceVariant)
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                FilledTonalButton(onClick = { feed.more() }) { Text("重试") }
                                                TextButton(onClick = original) { Text("查看原页") }
                                            }
                                        }
                                    }
                                }
                                feed.next!=null && feed.next!=0 -> {
                                    if (filtered.isEmpty()) Text("已加载的短评中没有匹配项，还有下一页。",
                                        style=MaterialTheme.typography.bodyMedium,color=colors.onSurfaceVariant)
                                    FilledTonalButton(onClick={feed.more()},modifier=Modifier.fillMaxWidth()) {
                                        Text(if (filtered.isEmpty()) "加载下一页并筛选" else "加载更多短评")
                                    }
                                }
                                feed.limited -> Text("豆瓣返回了重复内容，已停止翻页")
                                feed.next==null && filtered.isEmpty() && stars>0 -> {
                                    Text("已到最后一页，没有匹配的短评。")
                                    TextButton(onClick={chooseStars(0)}) { Text("查看全部已加载短评") }
                                }
                                feed.next==null && filtered.isEmpty() -> Text("暂无短评")
                            }
                        }
                    }
                }
            }
            // Fetch at most once per forward gesture. Never chase a sparse filter or retry an error.
            LaunchedEffect(position,selected,stars,stop,detailsLoading) {
                if (order==2 || !selected || stars!=0 || stop!=null || detailsLoading) return@LaunchedEffect
                var requested=false
                snapshotFlow {
                    val layout=position.layoutInfo
                    val last=layout.visibleItemsInfo.lastOrNull()?.index ?: -1
                    position.isScrollInProgress to (position.lastScrolledForward && last>=layout.totalItemsCount-4)
                }.collect { (moving,nearEnd) ->
                    if (!moving) requested=false
                    else if (nearEnd && !requested && feed.rows.size>=8 &&
                        feed.problem==null && feed.next!=null && !feed.busy) {
                        requested=true
                        feed.more()
                    }
                }
            }
        }
    }
}

@Composable
internal fun SupplementRetry(retryAfter: Long, enabled: Boolean, retry: ()->Unit) {
    var ready by remember(retryAfter) { mutableStateOf(false) }
    LaunchedEffect(retryAfter) {
        kotlinx.coroutines.delay((retryAfter-android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0))
        ready = true
    }
    TextButton(enabled=ready && enabled,onClick=retry) {
        Text(if (ready) "重新加载缺失资料" else "部分资料暂不可用，请稍后重试")
    }
}

@Composable
internal fun ReadingPlaceholder() {
    val ink=MaterialTheme.colorScheme.surfaceContainerHighest
    Column(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "正在加载内容" }
        .padding(vertical=12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        repeat(3) { row ->
            Spacer(Modifier.fillMaxWidth(if (row==2) .62f else 1f).height(12.dp).background(ink,CircleShape))
        }
    }
}

@Composable
private fun CommentCard(c:ShortComment,shown:Boolean,toggle:()->Unit) {
    val colors=MaterialTheme.colorScheme
    Column(if (c.spoiler) Modifier.animateContentSize() else Modifier,
        verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(colors.secondaryContainer),contentAlignment=Alignment.Center) {
                Text(c.author.take(1),style=MaterialTheme.typography.titleSmall,color=colors.onSecondaryContainer)
                if (c.avatar!=null) AsyncImage(c.avatar,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
            }
            Column(Modifier.weight(1f)) {
                Text(c.author,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.titleSmall,
                    fontWeight=androidx.compose.ui.text.font.FontWeight.SemiBold,color=colors.onSurface)
                if (c.date.isNotBlank()) Text(c.date,style=MaterialTheme.typography.labelSmall,color=colors.onSurfaceVariant)
            }
            if (c.stars in 1..5) Text(
                if (LocalDensity.current.fontScale>1.35f) "★ ${c.stars}" else "★".repeat(c.stars)+"☆".repeat(5-c.stars),
                modifier=Modifier.clearAndSetSemantics { contentDescription="${c.stars} 星" },
                style=MaterialTheme.typography.labelLarge,color=DoubeanTheme.extendedColors.starInk)
        }
        if (c.spoiler && !shown) {
            FilledTonalButton(onClick=toggle) { Text("可能含剧透，点击查看") }
        } else {
            val paragraphs = remember(c.body) { c.body.split("\n\n") }
            SelectionContainer {
                Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    for (paragraph in paragraphs) Text(paragraph,style=MaterialTheme.typography.bodyLarge,
                        lineHeight=27.sp,color=colors.onSurface)
                }
            }
        }
        if (c.votes > 0 || c.spoiler && shown) Row(verticalAlignment=Alignment.CenterVertically) {
            if (c.votes>0) Text(remember(c.votes) { "${groupedCount(c.votes)} 人觉得有用" },style=MaterialTheme.typography.labelMedium,color=colors.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            if (c.spoiler && shown) TextButton(onClick=toggle) { Text("收起剧透") }
        }
        HorizontalDivider(color=colors.outlineVariant.copy(alpha=.55f))
    }
}
