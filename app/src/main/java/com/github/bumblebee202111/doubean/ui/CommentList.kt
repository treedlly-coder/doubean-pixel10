package com.github.bumblebee202111.doubean.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.github.bumblebee202111.doubean.data.*
import kotlinx.coroutines.CancellationException

private class ThreadPage {
    var rows by mutableStateOf(emptyList<ShortComment>())
    var next by mutableStateOf<Int?>(0)
    var request by mutableIntStateOf(0)
    var problem by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    var limited by mutableStateOf(false)
    var chronological by mutableStateOf(true)
    fun more() {
        if (!busy && next!=null) { problem=null; request++ }
    }
}

internal class CommentFilters {
    val positions=List(3) { LazyListState() }
    var order by mutableIntStateOf(0)
    var stars by mutableIntStateOf(0)
    fun filter(value:Int) {
        if (order==2) order=0
        stars=value
        positions.take(2).forEach { it.requestScrollToItem(0) }
    }
}

@Composable
internal fun rememberCommentList(
    subject: Title, selected: Boolean, details: Details?, filters:CommentFilters, detailsLoading:Boolean,
    onReview: (Review) -> Unit, original: () -> Unit
): @Composable () -> Unit {
    val feeds=remember(subject) { List(2) { ThreadPage() } }
    val revealed=remember(subject) { mutableStateMapOf<String,Boolean>() }
    var restricted by remember(subject) { mutableStateOf<String?>(null) }
    var pending by remember(subject) { mutableStateOf<Review?>(null) }
    pending?.let { entry ->
        AlertDialog(onDismissRequest={pending=null},title={Text("这篇长评可能含剧透")},
            text={Text("是否继续阅读正文？")},
            confirmButton={TextButton(onClick={pending=null;onReview(entry)}) {Text("继续阅读")}},
            dismissButton={TextButton(onClick={pending=null}) {Text("取消")}})
    }
    val order=filters.order
    val feed=feeds[if (order==1) 1 else 0]
    val blocked=details?.mobileRestricted==true
    LaunchedEffect(subject,selected,order,feed.request,blocked) {
        if (!selected || order==2 || feed.problem!=null || blocked || restricted!=null) return@LaunchedEffect
        if (feed.next!=0 && feed.request==0) return@LaunchedEffect
        val offset=feed.next ?: return@LaunchedEffect
        feed.busy=true
        try {
            val page=Comments.load(subject,offset,order==1)
            val merged=(feed.rows+page.rows).distinctBy { it.id }
            feed.limited=merged.size==feed.rows.size && page.rows.isNotEmpty()
            feed.next=page.next?.takeIf { it>offset && !feed.limited }
            feed.rows=merged
            feed.chronological=order!=1 || Comments.newestFirst(merged)
            feed.request=0
        } catch (cancel:CancellationException) { throw cancel }
          catch (e:Exception) {
            feed.problem=e.readMessage()
            if (e is SiteCheck || e is CatalogHttp && e.status in listOf(403,429)) restricted=feed.problem
        } finally { feed.busy=false }
    }
    return {
        val stars=filters.stars
        val localOnly=(restricted!=null || blocked) && feeds[1].rows.isEmpty()
        val source=if (order==1 && localOnly) feeds[0].rows else feed.rows
        val filtered=remember(source,order,stars) { Comments.filtered(source,stars,order==1) }
        val reviews=details?.reviews.orEmpty()
        val position=filters.positions[order]
        val colors=MaterialTheme.colorScheme
        val stop=restricted ?: if (blocked) "豆瓣暂时限制了访问，已暂停加载" else null
        LazyColumn(state=position,contentPadding=PaddingValues(horizontal=16.dp,vertical=10.dp),
            verticalArrangement=Arrangement.spacedBy(14.dp)) {
            item(key="filters") {
                Column(verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    Segments(listOf("热门短评",if (!localOnly && feeds[1].chronological) "最新" else "按时间","长评"),order) { filters.order=it }
                    if (order!=2) {
                        val chips=listOf(Comments.GOOD to "好评",3 to "中评",Comments.POOR to "差评",
                            5 to "5 星",4 to "4 星",2 to "2 星",1 to "1 星")
                        val index=chips.indexOfFirst { it.first==stars }.coerceAtLeast(0)
                        val strip=rememberLazyListState()
                        LaunchedEffect(stars) {
                            if (stars in listOf(0,Comments.GOOD,3,Comments.POOR)) strip.scrollToItem(0) else if (strip.layoutInfo.visibleItemsInfo.none { it.index==index &&
                                    it.offset>=0 && it.offset+it.size<=strip.layoutInfo.viewportEndOffset })
                                strip.scrollToItem(index.coerceAtLeast(0))
                        }
                        Row(horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                            FilterChip(stars==0,{filters.filter(0)},label={Text("全部")})
                            LazyRow(state=strip,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                                items(chips) { (n,label) ->
                                    FilterChip(stars==n,{filters.filter(n)},label={Text(label)})
                                }
                            }
                        }
                        val mode=when {
                            order==0 -> "热门"
                            feed.problem!=null && !localOnly -> "加载未完成"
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
                        if (stop!=null && filtered.isNotEmpty()) Text(stop,style=MaterialTheme.typography.bodySmall,color=colors.error)
                        Text("$mode · $tag · 已加载 ${filtered.size} 条",style=MaterialTheme.typography.labelMedium,
                            color=colors.onSurfaceVariant)
                    }
                }
            }
            if (order==2) {
                if (reviews.isEmpty()) item {
                    if (detailsLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else Text("暂未获取到公开长评",style=MaterialTheme.typography.bodyMedium)
                }
                items(reviews,key={ "long-"+it.id }) { review ->
                    Surface(onClick={if (review.spoiler) pending=review else onReview(review)},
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
                    CommentCard(c,revealed[c.id]==true) {
                        if (revealed.remove(c.id)==null) revealed[c.id]=true
                    }
                }
                item(key="tail") {
                    when {
                        feed.busy -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        stop!=null -> {
                            if (filtered.isEmpty()) Text(stop,color=colors.onSurfaceVariant)
                            TextButton(onClick=original) { Text("查看原页") }
                        }
                        feed.problem!=null -> {
                            Text(feed.problem.orEmpty(),color=colors.onSurfaceVariant)
                            Row {
                                TextButton(onClick={feed.more()}) { Text("重试") }
                                TextButton(onClick=original) { Text("查看原页") }
                            }
                        }
                        feed.next!=null && feed.next!=0 -> {
                            FilledTonalButton(onClick={feed.more()},modifier=Modifier.fillMaxWidth()) {
                                Text(if (filtered.isEmpty()) "本页无匹配，继续筛选" else "加载更多短评")
                            }
                        }
                        feed.limited -> Text("豆瓣返回了重复内容，已停止翻页")
                        feed.next==null && filtered.isEmpty() -> Text(if (stars>0) "已加载的短评中没有匹配项" else "暂无短评")
                    }
                }
            }
        }
        // Load once per scroll towards the end. Never chase missing filtered matches.
        LaunchedEffect(position,selected,stars,stop) {
            if (order==2 || !selected || stars!=0 || stop!=null) return@LaunchedEffect
            var scrolled=false
            snapshotFlow { position.isScrollInProgress }.collect { moving ->
                if (moving) scrolled=true
                if (scrolled && !moving && position.lastScrolledForward && feed.rows.size>=8 &&
                    feed.problem==null && feed.next!=null && !feed.busy &&
                    (position.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0)>=feed.rows.size-1)
                    feed.more()
                if (!moving) scrolled=false
            }
        }
    }
}

@Composable
private fun CommentCard(c:ShortComment,shown:Boolean,toggle:()->Unit) {
    val colors=MaterialTheme.colorScheme
    Column(verticalArrangement=Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(colors.secondaryContainer),contentAlignment=Alignment.Center) {
                Text(c.author.take(1),style=MaterialTheme.typography.titleSmall,color=colors.onSecondaryContainer)
                if (c.avatar!=null) AsyncImage(c.avatar,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
            }
            Column(Modifier.weight(1f)) {
                Text(c.author,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.titleSmall)
                if (c.date.isNotBlank()) Text(c.date,style=MaterialTheme.typography.labelSmall,color=colors.onSurfaceVariant)
            }
            if (c.stars>0) Text("★".repeat(c.stars)+"☆".repeat(5-c.stars),
                style=MaterialTheme.typography.labelLarge,color=colors.primary)
        }
        if (c.spoiler && !shown) {
            FilledTonalButton(onClick=toggle) { Text("可能含剧透，点击查看") }
        } else Text(c.body,style=MaterialTheme.typography.bodyLarge,lineHeight=27.sp)
        Row(verticalAlignment=Alignment.CenterVertically) {
            if (c.votes>0) Text("${c.votes} 人觉得有用",style=MaterialTheme.typography.labelMedium,color=colors.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            if (c.spoiler && shown) TextButton(onClick=toggle) { Text("收起剧透") }
        }
        HorizontalDivider(color=colors.outlineVariant.copy(alpha=.55f))
    }
}
