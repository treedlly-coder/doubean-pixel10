package com.github.bumblebee202111.doubean.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.bumblebee202111.doubean.data.*
import kotlinx.coroutines.CancellationException

@Composable
internal fun rememberCommentList(
    subject: Title, selected: Boolean, details: Details?, onReview: (Review) -> Unit, original: () -> Unit
): @Composable () -> Unit {
    val position = rememberLazyListState()
    var rows by remember(subject) { mutableStateOf(emptyList<ShortComment>()) }
    var next by remember(subject) { mutableStateOf<Int?>(0) }
    var request by remember(subject) { mutableIntStateOf(0) }
    var problem by remember(subject) { mutableStateOf<String?>(null) }
    var busy by remember(subject) { mutableStateOf(false) }
    var started by remember(subject) { mutableStateOf(false) }
    LaunchedEffect(selected) { if (selected) started = true }
    LaunchedEffect(subject, started, request) {
        if (!started) return@LaunchedEffect
        val offset = next ?: return@LaunchedEffect
        busy = true
        problem = null
        try {
            val page = Comments.load(subject, offset)
            val merged = (rows + page.rows).distinctBy { it.id }
            next = if (merged.size > rows.size) page.next else null
            rows = merged
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (e: Exception) {
            problem = when (e) {
                is SiteCheck -> "豆瓣要求验证，可到原页查看。"
                is CatalogHttp -> "暂时无法读取短评（HTTP ${e.status}）"
                else -> "短评加载失败，请重试。"
            }
        } finally { busy = false }
    }
    return {
        LazyColumn(state = position, contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                Text(subject.title, style = MaterialTheme.typography.headlineSmall, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
                Text("热门短评", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary)
            }
            items(rows, key = { "short-" + it.id }) { comment ->
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(comment.author, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleSmall)
                        if (comment.stars > 0) Text("★".repeat(comment.stars) + "☆".repeat(5 - comment.stars),
                            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(comment.body, style = MaterialTheme.typography.bodyLarge)
                    Text(listOfNotNull(comment.date.takeIf { it.isNotBlank() },
                        "${comment.votes} 人觉得有用".takeIf { comment.votes > 0 }).joinToString("  ·  "),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalDivider(Modifier.padding(top = 7.dp))
                }
            }
            val preview = if (rows.isEmpty() && (problem != null || next == null)) details?.comments.orEmpty() else emptyList()
            items(preview) { Text(it) }
            item {
                when {
                    busy || !started -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    problem != null -> {
                        Text(problem.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row {
                            TextButton(onClick = { request++ }) { Text("重试") }
                            TextButton(onClick = original) { Text("查看原页") }
                        }
                    }
                    next != null -> FilledTonalButton(onClick = { request++ }, modifier = Modifier.fillMaxWidth()) { Text("加载更多短评") }
                    rows.isEmpty() && preview.isEmpty() -> Text("暂无短评")
                }
            }
            val reviews = details?.reviews.orEmpty()
            if (reviews.isNotEmpty()) item { Text("长评", style = MaterialTheme.typography.titleLarge) }
            items(reviews, key = { "long-" + it.id }) { review ->
                Surface(onClick = { onReview(review) }, color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = MaterialTheme.shapes.large) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(review.heading, style = MaterialTheme.typography.titleMedium)
                        Text(review.author, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
