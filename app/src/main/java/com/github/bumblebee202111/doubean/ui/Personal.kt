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
    var current by remember(subject) { mutableStateOf<PersonalRating?>(null) }
    var draft by remember(subject) { mutableStateOf<MarkDraft?>(null) }
    val scope = rememberCoroutineScope()
    var attempt by remember(subject) { mutableIntStateOf(0) }
    var loading by remember(subject) { mutableStateOf(false) }
    var saving by remember(subject) { mutableStateOf(false) }
    var confirm by remember(subject) { mutableStateOf(false) }
    var feedback by remember(subject) { mutableStateOf<String?>(null) }
    var error by remember(subject) { mutableStateOf<SessionProblem?>(null) }
    LaunchedEffect(subject,attempt,visible) {
        if (!visible) {
            current = null
            feedback = null
            confirm = false
            return@LaunchedEffect
        }
        if (!active && attempt == 0) return@LaunchedEffect
        error = null
        feedback = null
        loading = true
        try {
            val fresh = AccountData.read(context,subject)
            current = fresh
            verified()
            if (draft?.matches(fresh) == true) {
                draft = null
                feedback = "豆瓣已有相同记录"
            }
        } catch (cancel: CancellationException) { throw cancel }
          catch (e: SessionProblem) { error = e; current = null }
        finally { loading = false }
    }
    val value = data?.score?.takeIf { it.isNotBlank() } ?: subject.score
    val count = data?.votes?.takeIf { it > 0 } ?: subject.votes
    val existing = current
    val pending = draft
    val chosen = pending?.status ?: existing?.status.orEmpty()
    val stars = if (pending == null) existing?.stars ?: 0 else pending.stars.takeIf { it > 0 }
        ?: existing?.stars?.takeIf { chosen == existing.status } ?: 0
    fun select(next: MarkDraft?) {
        view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
        draft = next
        if (next != null && current == null && !loading && error == null) attempt++
        feedback = null
    }
    if (visible && pending != null && existing != null && (confirm || saving)) {
        AlertDialog(
            onDismissRequest = { if (!saving) confirm = false },
            title = { Text(if (saving) "正在保存并核对…" else "保存到豆瓣？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("《${subject.title}》",style = MaterialTheme.typography.titleMedium)
                    Text(pending.describe(book),style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary)
                    if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else Text(if (existing.stars > 0 && pending.status != existing.status)
                        "变更标记可能影响原有评分，保存结果可能公开。"
                        else "将更新你的豆瓣记录。标记和评分可能公开。")
                }
            },
            dismissButton = { if (!saving) TextButton(onClick = { confirm = false }) { Text("取消") } },
            confirmButton = {
                if (!saving) Button(onClick = {
                    if (!saving && confirm) {
                        saving = true
                        confirm = false
                        error = null
                        feedback = null
                        scope.launch {
                            try {
                                current = AccountData.commit(context,subject,existing,pending)
                                draft = null
                                feedback = "已同步到豆瓣"
                                verified()
                                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            } catch (cancel: CancellationException) { throw cancel }
                              catch (e: SessionProblem) {
                                  current = null
                                  error = e
                              }
                            finally { saving = false }
                        }
                    }
                }) { Text("确认保存") }
            }
        )
    }
    return {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("豆瓣评分", style = MaterialTheme.typography.titleMedium)
                    Text(value.ifBlank { if (data == null) "暂未获取" else "暂无评分" },
                        style = if (value.isBlank()) MaterialTheme.typography.titleSmall else MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    if (count > 0) Text("${count} 人评价", style = MaterialTheme.typography.labelMedium)
                }
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("我的标记", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text(when {
                        saving -> "正在保存…"
                        loading -> "正在核对…"
                        error != null && pending != null -> "待核对 · ${pending.describe(book)}"
                        pending != null -> "待确认 · ${pending.describe(book)}"
                        existing != null -> label(book,existing.status) + if (existing.stars > 0) " · ${existing.stars} 星" else ""
                        error != null -> "未能核对"
                        else -> "请选择"
                    },style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("wish","do","collect").forEach { code ->
                        FilterChip(selected = chosen == code, modifier = Modifier.weight(1f),
                            onClick = { select(if (pending?.status == code) null else MarkDraft(code)) },
                            label = { Text(label(book,code), Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center) })
                    }
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceEvenly) {
                    (1..5).forEach { star ->
                        IconButton(onClick = {
                            select(MarkDraft("collect", if (pending?.stars == star) 0 else star))
                        }) {
                            Icon(if (stars >= star) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                "标记${label(book,"collect")}并评 $star 星", Modifier.size(30.dp),
                                tint = if (stars >= star) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                        }
                    }
                }
                if (pending != null) {
                    val same = existing != null && pending.matches(existing)
                    Text(when {
                        same -> "豆瓣已有相同记录，无需再次保存。"
                        error != null -> "保留了你的选择，重新核对后才能保存。"
                        else -> "仅更改标记可以不选星。"
                    },style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp),verticalAlignment = Alignment.CenterVertically) {
                        TextButton(enabled = !saving, onClick = { select(null) }) { Text("取消") }
                        if (!same && error == null) {
                            Button(enabled = !loading && visible && !saving && existing != null,
                                modifier = Modifier.weight(1f), onClick = { confirm = true }) {
                                Text(if (pending.stars > 0) "保存评分" else "保存标记")
                            }
                        }
                    }
                }
                feedback?.let { Text(it,style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.primary) }
                error?.let { problem ->
                    Text(when (problem.code) {
                        "denied" -> "豆瓣拒绝读取标记（HTTP 403）。请先查看豆瓣原页，勿重复保存。"
                        "site" -> "请在豆瓣条目页完成安全验证后再核对。"
                        else -> problem.hint
                    }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    Row {
                        TextButton(onClick = { attempt++ }) { Text("重新核对") }
                        if (problem.code == "login") {
                            TextButton(onClick = { open(Page("登录豆瓣",WebPolicy.LOGIN,true)) }) { Text("登录豆瓣") }
                        } else if (problem.code == "site") {
                            TextButton(onClick = { open(Page("豆瓣安全验证",subject.page)) }) { Text("前往验证") }
                        } else if (problem.code == "form-expired") {
                            TextButton(onClick = { open(Page("检查登录",WebPolicy.HOME,true)) }) { Text("检查登录") }
                        }
                    }
                }
                if (pending == null && existing == null && !loading && error == null) {
                    TextButton(onClick = { attempt++ }) { Text("读取我的标记") }
                }
            }
        }
    }
}
