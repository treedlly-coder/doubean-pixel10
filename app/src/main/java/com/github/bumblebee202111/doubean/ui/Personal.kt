package com.github.bumblebee202111.doubean.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.bumblebee202111.doubean.data.*
import com.github.bumblebee202111.doubean.feature.login.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private fun label(book: Boolean, status: String) = when (status) {
    "wish" -> if (book) "想读" else "想看"
    "do" -> if (book) "在读" else "在看"
    "collect" -> if (book) "读过" else "看过"
    else -> "未标记"
}

@Composable
private fun AccountHelp(error: SessionProblem, site: String, url: String, open: (Page) -> Unit, retry: () -> Unit) {
    Text(error.hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    Row {
        TextButton(onClick = retry) { Text("刷新") }
        when (error.code) {
            "login" -> TextButton(onClick = { open(Page("登录豆瓣", WebPolicy.LOGIN, true)) }) { Text("去登录") }
            "site" -> TextButton(onClick = { open(Page("核验登录","https://$site.douban.com/mine/",true)) }) { Text("核验登录") }
            else -> TextButton(onClick = { open(Page("豆瓣原页",url)) }) { Text("查看原页") }
        }
    }
}

@Composable
internal fun PersonalShelf(
    section: Section, status: String, change: (String) -> Unit, back: () -> Unit,
    open: (Page) -> Unit, select: (Title) -> Unit, visible: Boolean, checked: (SessionProblem?) -> Unit
) {
    val book = section == Section.BOOK
    var desktop by remember(section) { mutableStateOf(false) }
    var start by remember(section,status) { mutableIntStateOf(0) }
    var refresh by remember { mutableIntStateOf(0) }
    var next by remember(section,status) { mutableIntStateOf(0) }
    var records by remember(section,status) { mutableStateOf<List<Record>>(emptyList()) }
    var error by remember(section,status) { mutableStateOf<SessionProblem?>(null) }
    var busy by remember(section,status) { mutableStateOf(true) }
    fun reload() {
        start = 0
        next = 0
        refresh++
        busy = true
        error = null
    }
    LaunchedEffect(visible) {
        if (!visible) { records = emptyList(); reload() }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回我的") }
            Text(if (book) "我的读书" else "我的影视", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            IconButton(enabled = !busy, onClick = { reload() }) { Icon(Icons.Rounded.Refresh,"刷新记录") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("wish","do","collect").forEach { code ->
                FilterChip(selected = status == code, onClick = { change(code) }, label = { Text(label(book,code)) })
            }
        }
        if (busy && visible) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            key(section,status,start,refresh) {
                ShelfReader(section,status,start,true,desktop) { page,issue ->
                    if (page != null) {
                        records = (if (start == 0) page.rows else records + page.rows).distinctBy { it.title.id }
                        next = page.next
                    } else if (issue?.code == "login") records = emptyList()
                    error = issue
                    busy = false
                    checked(issue)
                }
            }
        }
        if (!busy && error == null && records.isEmpty()) {
            Text("暂无「${label(book,status)}」记录", Modifier.padding(vertical = 32.dp))
        }
        error?.let { problem ->
            AccountHelp(problem,section.site,"https://${section.site}.douban.com/mine/",open) { reload() }
            if (problem.code in setOf("mobile","profile","redirect","destination","titles","shelf","links","paging","parse")) {
                FilledTonalButton(onClick = { desktop = !desktop; reload() }) {
                    Text(if (desktop) "通过移动站读取" else if (book) "通过读书站读取" else "通过电影站读取")
                }
            }
        }
        key(section,status) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                items(records,key = { it.title.id }) { record ->
                    val title = record.title
                    Row(Modifier.fillMaxWidth().clickable { select(title) }, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Poster(title, Modifier.width(74.dp).aspectRatio(.70f))
                        Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(title.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (record.stars > 0) Text("我评  " + "★".repeat(record.stars) + "☆".repeat(5-record.stars),
                                color = MaterialTheme.colorScheme.primary)
                            if (title.subtitle.isNotEmpty()) Text(title.subtitle, style = MaterialTheme.typography.bodySmall,
                                maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (next > 0 && !busy && error == null) item {
                    TextButton(onClick = { start = next; busy = true }, modifier = Modifier.fillMaxWidth()) { Text("加载更多") }
                }
            }
        }
    }
}

@Composable
internal fun rememberRatingPanel(
    subject: Title, data: Details?, active: Boolean, visible: Boolean, open: (Page) -> Unit, verified: () -> Unit
): @Composable () -> Unit {
    val book = subject.section == Section.BOOK
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var current by remember(subject) { mutableStateOf<PersonalRating?>(null) }
    var attempt by remember(subject) { mutableIntStateOf(0) }
    var proposed by remember(subject) { mutableIntStateOf(0) }
    var confirm by remember(subject) { mutableStateOf(false) }
    var saving by remember(subject) { mutableStateOf(false) }
    var loading by remember(subject) { mutableStateOf(false) }
    var saved by remember(subject) { mutableStateOf(false) }
    var error by remember(subject) { mutableStateOf<SessionProblem?>(null) }
    LaunchedEffect(subject,attempt,visible) {
        if (!visible) {
            proposed = 0
            current = null
            saved = false
            confirm = false
            return@LaunchedEffect
        }
        if ((!active && attempt == 0) || (active && current != null && attempt == 0)) return@LaunchedEffect
        error = null
        loading = true
        try {
            val fresh = AccountData.read(context,subject)
            current = fresh
            if (fresh.stars == proposed && proposed > 0 && fresh.status == "collect") {
                proposed = 0
                saved = true
            }
            verified()
        } catch (cancel: CancellationException) { throw cancel }
          catch (e: SessionProblem) { error = e; current = null; proposed = 0 }
        finally { loading = false }
    }
    val value = data?.score?.takeIf { it.isNotBlank() } ?: subject.score
    val count = data?.votes?.takeIf { it > 0 } ?: subject.votes
    val existing = current
    val stars = if (proposed > 0) proposed else existing?.stars ?: 0
    return {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("豆瓣评分", style = MaterialTheme.typography.titleMedium)
                    Text(value.ifBlank { if (data == null) "暂未获取" else "暂无评分" },
                        style = if (value.isBlank()) MaterialTheme.typography.titleSmall else MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    if (count > 0) Text("${count} 人评价", style = MaterialTheme.typography.labelMedium)
                }
                HorizontalDivider()
                val info = when {
                    saving -> "正在提交并核对结果…"
                    loading -> "正在读取我的评分…"
                    saved -> "已同步到豆瓣 · ${existing?.stars} 星"
                    error != null -> "待核对"
                    proposed > 0 -> "已选 $proposed 星 · 尚未提交"
                    existing != null -> label(book,existing.status) + if (existing.stars > 0) " · ${existing.stars} 星" else " · 未评分"
                    else -> "点选星级"
                }
                Text("我的评分    $info", style = MaterialTheme.typography.titleSmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    (1..5).forEach { star ->
                        IconButton(enabled = !saving && !loading, onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
                            saved = false
                            proposed = star
                            if (current == null && !loading) attempt++
                        }) {
                            Icon(if (stars >= star) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                "${star} 星", Modifier.size(32.dp),
                                tint = if (stars >= star) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                        }
                    }
                }
                error?.let { problem ->
                    Text(if (problem.code == "site") "请在豆瓣条目页完成安全验证，再返回核对评分。" else problem.hint,
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { saved = false; proposed = 0; attempt++ }) { Text("核对评分") }
                        if (problem.code == "login") {
                            FilledTonalButton(onClick = { open(Page("登录豆瓣",WebPolicy.LOGIN,true)) }) { Text("登录豆瓣") }
                        } else {
                            FilledTonalButton(onClick = {
                                open(Page(if (book) "豆瓣读书评分" else "豆瓣影视评分", subject.page, rating = true))
                            }) { Text("在豆瓣评分") }
                        }
                    }
                }
                if (proposed > 0 && existing != null) {
                    Button(onClick = { confirm = true },enabled = !saving && !loading && error == null,
                        modifier = Modifier.fillMaxWidth()) { Text("标记${label(book,"collect")}并评 $proposed 星") }
                } else if (existing == null && !loading && error == null) {
                    TextButton(onClick = { attempt++ }) { Text("读取我的豆瓣评分") }
                }
            }
        }
        if (confirm && existing != null) AlertDialog(
            onDismissRequest = { confirm = false }, title = { Text("提交到豆瓣？") },
            text = { Text("将《${subject.title}》标记为「${label(book,"collect")}」并评 $proposed 星。评分可能公开，已有评分会被更新。") },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("取消") } },
            confirmButton = { Button(enabled = !saving, onClick = {
                if (!saving) {
                    confirm = false
                    saving = true
                    val requested = proposed
                    scope.launch {
                        try {
                            current = AccountData.save(context,subject,existing,requested)
                            proposed = 0
                            saved = true
                            verified()
                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                        } catch (cancel: CancellationException) { throw cancel }
                          catch (e: SessionProblem) { error = e; current = null; proposed = 0 }
                        finally { saving = false }
                    }
                }
            }) { Text("确认提交") } })
    }
}
