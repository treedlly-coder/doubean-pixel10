package com.github.bumblebee202111.doubean.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.bumblebee202111.doubean.data.*
import kotlinx.coroutines.CancellationException

internal class CommentFilters {
    val position=LazyListState()
    var order by mutableIntStateOf(0)
    var stars by mutableIntStateOf(0)
    fun filter(value:Int) {
        if (order==2) order=0
        stars=value
        position.requestScrollToItem(0)
    }
}

@Composable
internal fun rememberCommentList(
    subject: Title, selected: Boolean, details: Details?, filters:CommentFilters, detailsLoading:Boolean,
    onReview: (Review) -> Unit, original: () -> Unit
): @Composable () -> Unit {
    var rows by remember(subject) { mutableStateOf(emptyList<ShortComment>()) }
    var next by remember(subject) { mutableStateOf<Int?>(0) }
    var request by remember(subject) { mutableIntStateOf(0) }
    var problem by remember(subject) { mutableStateOf<String?>(null) }
    var busy by remember(subject) { mutableStateOf(false) }
    var started by remember(subject) { mutableStateOf(false) }
    val revealed=remember(subject) { mutableStateMapOf<String,Boolean>() }
    LaunchedEffect(selected,filters.order) { if (selected && filters.order!=2) started=true }
    LaunchedEffect(subject,started,request) {
        if (!started) return@LaunchedEffect
        val offset = next ?: return@LaunchedEffect
        busy = true
        problem = null
        try {
            val page = Comments.load(subject, offset)
            val merged = (rows + page.rows).distinctBy { it.id }
            next = if (merged.size > rows.size) page.next else null
            rows = merged
        } catch (cancel: CancellationException) { throw cancel }
          catch (e: Exception) { problem=e.readMessage() }
        finally { busy = false }
    }
    return {
        val order=filters.order
        val stars=filters.stars
        val filtered=remember(rows,order,stars) { Comments.filtered(rows,stars,order==1) }
        val reviews=details?.reviews.orEmpty()
        LazyColumn(state=filters.position,contentPadding=PaddingValues(16.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            item(key="filters") {
                Segments(listOf("热门短评","按时间","长评"),order) {
                    filters.order=it
                    filters.position.requestScrollToItem(0)
                }
                if (order!=2) {
                    LazyRow(horizontalArrangement=Arrangement.spacedBy(6.dp),modifier=Modifier.padding(top=6.dp)) {
                        items(listOf(0,5,4,3,2,1)) { n ->
                            FilterChip(stars==n,{filters.filter(n)},label={Text(if (n==0) "全部" else "$n 星")})
                        }
                    }
                    Text((if (order==1) "已加载短评按时间从新到旧" else "按豆瓣热门顺序")+
                        (if (stars>0) " · ${stars}星 ${filtered.size} 条" else " · ${rows.size} 条"),
                        style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (order==2) {
                if (reviews.isEmpty()) item {
                    if (detailsLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else Text("暂未获取到长评",style=MaterialTheme.typography.bodyMedium)
                }
                items(reviews,key={ "long-"+it.id }) { review ->
                    Surface(onClick={onReview(review)},color=MaterialTheme.colorScheme.surfaceContainerLow,
                        shape=MaterialTheme.shapes.large) {
                        Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                            Text(review.heading,style=MaterialTheme.typography.titleMedium)
                            val meta=listOfNotNull(review.author.takeIf { it.isNotBlank() },if (review.spoiler) "可能含剧透" else null).joinToString(" · ")
                            if (meta.isNotEmpty()) Text(meta,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            } else {
                items(filtered,key={ "short-"+it.id }) { comment ->
                    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text(comment.author,Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis,
                                style=MaterialTheme.typography.titleSmall)
                            if (comment.stars>0) Text("★".repeat(comment.stars)+"☆".repeat(5-comment.stars),
                                style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
                        }
                        if (comment.spoiler && revealed[comment.id]!=true) {
                            FilledTonalButton(onClick={revealed[comment.id]=true}) { Text("可能含剧透，点击查看") }
                        } else {
                            Text(comment.body,style=MaterialTheme.typography.bodyLarge,lineHeight=27.sp)
                            if (comment.spoiler) TextButton(onClick={revealed.remove(comment.id)}) { Text("收起剧透") }
                        }
                        Text(listOfNotNull(comment.date.takeIf { it.isNotBlank() },
                            "${comment.votes} 人觉得有用".takeIf { comment.votes>0 }).joinToString("  ·  "),
                            style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        HorizontalDivider(Modifier.padding(top=5.dp))
                    }
                }
                val preview=if (rows.isEmpty() && (problem!=null || next==null) && stars==0 && order==0)
                    details?.comments.orEmpty().filterNot(Comments::spoiler) else emptyList()
                items(preview) { Text(it,lineHeight=27.sp) }
                item(key="tail") {
                    when {
                        busy || !started -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        problem!=null -> {
                            Text(problem.orEmpty(),color=MaterialTheme.colorScheme.onSurfaceVariant)
                            Row {
                                TextButton(onClick={request++}) { Text("重试") }
                                TextButton(onClick=original) { Text("查看原页") }
                            }
                        }
                        next!=null -> FilledTonalButton(onClick={ request++ },modifier=Modifier.fillMaxWidth()) {
                            Text(if (filtered.isEmpty()) "本页无匹配，继续筛选" else "加载更多短评")
                        }
                        filtered.isEmpty() && preview.isEmpty() -> Text(if (stars>0) "已加载的短评中没有该星级" else "暂无短评")
                    }
                }
            }
        }
    }
}
