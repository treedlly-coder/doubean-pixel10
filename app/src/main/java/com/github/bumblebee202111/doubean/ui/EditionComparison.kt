package com.github.bumblebee202111.doubean.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.github.bumblebee202111.doubean.core.theme.DoubeanTheme
import com.github.bumblebee202111.doubean.data.*
import kotlinx.coroutines.CancellationException

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun EditionComparison(
    current: Title, info: Details, selected: Title, official: Boolean,
    cache: PreviewCache<String, Details>, cachedDetails: PreviewCache<String, Details>,
    stop: String?, limit: (String) -> Unit, change: () -> Unit, open: () -> Unit
) = key(selected.page) {
    var other by remember { mutableStateOf(cachedDetails[selected.page] ?: cache[selected.page]) }
    var failure by remember { mutableStateOf<Exception?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(retry, stop) {
        if (other != null || stop != null) return@LaunchedEffect
        failure = null
        try {
            val result = BookEditions.load(current, selected)
            // Do not mark a comparison-only response as complete in the detail cache.
            cache[selected.page] = result
            other = result
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failure = e
            // A single edition returning 403 must not freeze the original book.
            if (e is SiteCheck || e is CatalogHttp && e.status == 429) limit(e.readMessage())
        }
    }

    val colors = MaterialTheme.colorScheme
    val reason = stop ?: failure?.readMessage()
    val pending = other == null && reason == null
    val relation = BookEditions.relation(official, info, other)
    val rows = remember(current, info, selected, other) { BookEditions.rows(current, info, selected, other) }
    val stacked = LocalDensity.current.fontScale > 1.3f
    val position = androidx.compose.foundation.lazy.rememberLazyListState()
    LazyColumn(
        Modifier.fillMaxWidth().heightIn(max = 680.dp).motionRate(position.isScrollInProgress),
        state = position,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = change) { Icon(Glyph.ArrowBack, "返回版本列表") }
                Text("版本对照", Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = open) { Text("查看对照版") }
            }
            Text(relation, Modifier.padding(start = 8.dp, bottom = 8.dp),
                style = MaterialTheme.typography.labelLarge,
                color = if (relation == "同一作品") colors.primary else colors.onSurfaceVariant)
            if (pending) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (reason != null) {
                Text(reason, Modifier.padding(8.dp), style = MaterialTheme.typography.bodyMedium,
                    color = colors.error)
                if (stop == null && failure?.accessLimited() == false) {
                    TextButton(onClick = { retry++ }) { Text("重新加载对照版") }
                }
            }
        }
        if (!stacked) stickyHeader {
            Surface(shape = MaterialTheme.shapes.medium, color = colors.secondaryContainer) {
                ComparisonLine("版本", "当前版本", "对照版本", emphasize = true)
            }
        }
        item { ComparisonLine("书名", current.title, selected.title, emphasize = true) }
        items(rows, key = { it.label }, contentType = { "edition" }) { row ->
            HorizontalDivider(color = colors.outlineVariant)
            val right = row.other.ifBlank {
                when {
                    pending -> "…"
                    other == null -> "未加载"
                    else -> "未提供"
                }
            }
            ComparisonLine(row.label, row.current.ifBlank { "未提供" }, right)
        }
        item {
            FilledTonalButton(onClick = change, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Text("更换对照版本")
            }
        }
    }
}

@Composable
private fun ComparisonLine(label: String, left: String, right: String, emphasize: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    if (LocalDensity.current.fontScale > 1.3f) {
        // Side-by-side ISBNs and translated titles become illegible at 200%.
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = colors.primary)
            Text("当前版本 · $left", style = MaterialTheme.typography.bodyMedium)
            Text("对照版本 · $right", style = MaterialTheme.typography.bodyMedium)
        }
        return
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, Modifier.width(60.dp), color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge)
        for (value in listOf(left, right)) {
            Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (emphasize) FontWeight.SemiBold else FontWeight.Normal,
                color = when {
                    value == "未提供" || value == "未加载" -> colors.onSurfaceVariant
                    label == "评分" -> DoubeanTheme.extendedColors.starInk
                    else -> colors.onSurface
                })
        }
    }
}
