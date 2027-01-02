package com.github.bumblebee202111.doubean.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.bumblebee202111.doubean.core.theme.DoubeanTheme
import com.github.bumblebee202111.doubean.data.*
import com.github.bumblebee202111.doubean.feature.login.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal fun label(book: Boolean, status: String) = when (status) {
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

internal class PersonalState {
    val grid = LazyGridState()
    val desktop = mutableStateOf(false)
    val start = mutableIntStateOf(0)
    val refresh = mutableIntStateOf(0)
    val next = mutableIntStateOf(0)
    val records = mutableStateOf<List<Record>>(emptyList())
    val error = mutableStateOf<SessionProblem?>(null)
    val busy = mutableStateOf(true)
    val owner = mutableStateOf("")
    val compact = mutableStateOf(false)
    val filtering = mutableStateOf(false)
    val terms = mutableStateOf("")
    fun invalidate() {
        start.intValue = 0
        next.intValue = 0
        refresh.intValue++
        records.value = emptyList()
        error.value = null
        busy.value = true
    }
}

@Composable
internal fun PersonalShelf(state:PersonalState,overview:Overview,cover:@Composable (Title,Modifier)->Unit,
    section: Section, status: String, change: (String) -> Unit, back: () -> Unit,
    open: (Page) -> Unit, select: (Title) -> Unit, visible: Boolean, identityCheck: () -> Unit, checked: (RecordPage?, SessionProblem?) -> Unit
) {
    val book = section == Section.BOOK
    var desktop by state.desktop
    var start by state.start
    var refresh by state.refresh
    var next by state.next
    var records by state.records
    var error by state.error
    var busy by state.busy
    var owner by state.owner
    var compact by state.compact
    var filtering by state.filtering
    var terms by state.terms
    val matches = remember(terms,records) {
        val query = terms.trim()
        records.filter { it.title.title.contains(query,true) || it.title.subtitle.contains(query,true) }
    }
    fun reload() {
        start = 0
        next = 0
        refresh++
        busy = true
        error = null
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back) { Icon(Glyph.ArrowBack, "返回我的") }
            Text(if (book) "我的读书" else "我的影视", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            IconButton(onClick = { filtering = !filtering; terms = "" }) {
                Icon(if (filtering) Glyph.Close else Glyph.Search, if (filtering) "取消筛选" else "筛选记录")
            }
            IconButton(onClick = { compact = !compact }) {
                Icon(if (compact) Glyph.ViewList else Glyph.GridView, if (compact) "列表显示" else "网格显示")
            }
            IconButton(enabled = !busy, onClick = { reload() }) { Icon(Glyph.Refresh,"刷新记录") }
        }
        MarkNoticeBanner(overview)
        val shelfView = LocalView.current
        Segments(states.map { label(book,it) }, states.indexOf(status), Modifier.padding(vertical = 6.dp)) {
            if (status != states[it]) shelfView.feedback(Feedback.Selection)
            change(states[it])
        }
        if (filtering) OutlinedTextField(terms, { terms = it.take(120); state.grid.requestScrollToItem(0) }, singleLine = true,
            placeholder = { Text("在已加载的 " + records.size + " 条记录中筛选") }, modifier = Modifier.fillMaxWidth())
        if (busy && visible) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            key(section,status,start,refresh) {
                ShelfReader(section,status,start,true,desktop,verificationInset=capsuleClearance(),
                    verifyAlias = overview.pending.isNotEmpty() &&
                        (overview.profile?.markAlias == null || overview.profile?.owner?.startsWith("uid:") == true),
                    identityCheck={
                    records = emptyList()
                    owner = ""
                    next = 0
                    identityCheck()
                }) { page,issue ->
                    // The verification page can change the account while an offset is in flight.
                    // Let it finish first, discard that offset and request the new owner's first page.
                    if (page != null && start > 0 && !AccountData.canAppend(owner,page.owner)) {
                        records = emptyList()
                        owner = ""
                        identityCheck()
                        state.grid.requestScrollToItem(0)
                        reload()
                        return@ShelfReader
                    }
                    val fresh = page?.let { result ->
                        result.copy(rows = result.rows.map { it.copy(status = status) })
                    }
                    if (fresh != null) {
                        owner = fresh.owner
                        val old = if (start == 0) emptyList() else records
                        records = (old + fresh.rows).distinctBy { it.title.page }
                        next = if (owner.isNotBlank() && records.size > old.size && fresh.next > start) fresh.next else 0
                    } else if (issue?.code == "login") {
                        records = emptyList()
                        owner = ""
                        next = 0
                    }
                    error = issue
                    busy = false
                    checked(fresh,error)
                }
            }
        }
        if (!busy && error == null && records.isEmpty()) {
            Text("暂无「${label(book,status)}」记录", Modifier.padding(vertical = 32.dp))
        }
        error?.let { problem ->
            Column(Modifier.heightIn(max=168.dp).verticalScroll(rememberScrollState())) {
                AccountHelp(problem,section.site,"https://${section.site}.douban.com/mine/",open) { reload() }
                if (problem.code in setOf("mobile","profile","redirect","destination","titles","shelf","links","paging","parse")) {
                    FilledTonalButton(onClick = { desktop = !desktop; reload() }) {
                        Text(if (desktop) "通过移动站读取" else if (book) "通过读书站读取" else "通过电影站读取")
                    }
                }
            }
        }
        if (matches.isEmpty() && records.isNotEmpty() && !busy)
            Text("已加载的记录中没有匹配项", Modifier.padding(vertical = 12.dp))
        key(section,status,terms) {
            LazyVerticalGrid(GridCells.Fixed(if (compact) 3 else 1), Modifier.fillMaxSize().motionRate(state.grid.isScrollInProgress),state=state.grid,
                contentPadding = PaddingValues(top = 10.dp, bottom = capsuleClearance() + 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                items(matches,key = { it.title.page }) { record ->
                    val title = record.title
                    val tap = Modifier.fillMaxWidth().clickable { select(title) }
                    if (compact) {
                        Column(tap,verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            cover(title,Modifier.fillMaxWidth().aspectRatio(.70f))
                            PosterCaption(title.title,"", if (record.stars > 0) "我评 ★" + record.stars else "")
                        }
                    } else Row(tap,horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        cover(title, Modifier.width(74.dp).aspectRatio(.70f))
                        Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(title.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (record.stars > 0) Text("我评  " + "★".repeat(record.stars) + "☆".repeat(5-record.stars),
                                color = DoubeanTheme.extendedColors.starInk)
                            if (title.subtitle.isNotEmpty()) Text(title.subtitle, style = MaterialTheme.typography.bodySmall,
                                maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (visible && next > 0 && !busy && error == null) item(span = { GridItemSpan(maxLineSpan) }) {
                    if (!filtering) LaunchedEffect(next) { start = next; busy = true }
                    else TextButton(onClick = { start = next; busy = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("加载下一页并筛选")
                    }
                }
            }
        }
    }
}

@Composable
internal fun CompactMark(book:Boolean, mark:PersonalRating?, awaiting:Boolean=false, expand:()->Unit) {
    Surface(onClick=expand, shape=MaterialTheme.shapes.extraLarge, color=MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().heightIn(min=52.dp).padding(horizontal=16.dp,vertical=8.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Icon(Glyph.BookmarkBorder,null,tint=MaterialTheme.colorScheme.primary)
            Text("我的标记",Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
            Text(if (awaiting) "待核对" else mark?.let { label(book,it.status) + if (it.stars>0) " · ★ "+it.stars else "" } ?: "展开",
                style=MaterialTheme.typography.labelLarge,color=if (!awaiting && (mark?.stars ?: 0) > 0)
                    DoubeanTheme.extendedColors.starInk else MaterialTheme.colorScheme.primary)
            Icon(Glyph.ExpandMore,"展开我的标记")
        }
    }
}

internal fun SessionProblem.markHint(saveAttempt: Boolean, awaiting: Boolean): String = when (code) {
    "denied" -> "豆瓣拒绝读取标记（HTTP 403）。请先查看豆瓣原页，勿重复保存。"
    "network" -> when {
        awaiting -> "网络异常，暂时无法核对保存结果。请稍后重新核对。"
        saveAttempt -> "保存前网络中断，未提交。请检查网络后重新核对。"
        else -> "网络异常，暂时无法读取标记。"
    }
    "site" -> "请在豆瓣条目页完成安全验证后再核对。"
    else -> hint
}

@Composable
internal fun rememberRatingPanel(
    subject: Title, active: Boolean, visible: Boolean, open: (Page) -> Unit, verified: () -> Unit,
    saved: (PersonalRating) -> Unit, tint: State<Color?>, overview:Overview, collapse:(()->Unit)?=null, writing:(Boolean)->Unit = {}
): @Composable () -> Unit {
    val session = overview.markSession
    val book = subject.section == Section.BOOK
    val context = LocalContext.current
    var current by remember(subject,session) { mutableStateOf<PersonalRating?>(null) }
    var draft by remember(subject,session) { mutableStateOf<MarkDraft?>(null) }
    val scope = key(subject,session) { rememberCoroutineScope() }
    var attempt by remember(subject,session) { mutableIntStateOf(0) }
    var loading by remember(subject,session) { mutableStateOf(false) }
    var saving by remember(subject,session) { mutableStateOf(false) }
    var confirm by remember(subject,session) { mutableStateOf(false) }
    var feedback by remember(subject,session) { mutableStateOf<String?>(null) }
    var error by remember(subject,session) { mutableStateOf<SessionProblem?>(null) }
    var saveAttempt by remember(subject,session) { mutableStateOf(false) }
    val unresolved = overview.pending[subject.page]
    LaunchedEffect(subject,session,attempt,visible) {
        if (!visible) {
            current = null
            feedback = null
            confirm = false
            return@LaunchedEffect
        }
        if (!overview.mayReadMark(session) || saving || (!active && attempt == 0 && unresolved == null)) return@LaunchedEffect
        saveAttempt = false
        error = null
        feedback = null
        loading = true
        try {
            val fresh = AccountData.read(context,subject)
            if (!overview.acceptMarkRead(session,subject,unresolved,fresh.alias)) return@LaunchedEffect
            current = fresh
            if (unresolved != null) {
                // Only a fresh, successful read resolves an interrupted intent.
                // A mismatch requires a new explicit selection and confirmation.
                draft = null
                if (unresolved.matches(fresh)) {
                    saved(fresh)
                    feedback = "已核对，豆瓣已有相同记录"
                } else {
                    overview.observed(subject,fresh)
                    feedback = "上次选择「${unresolved.describe(book)}」与豆瓣当前记录不同。如需更改，请重新选择。"
                }
            } else {
                overview.observed(subject,fresh)
                if (draft?.matches(fresh) == true) {
                    draft = null
                    feedback = "豆瓣已有相同记录"
                }
            }
            verified()
        } catch (cancel: CancellationException) { throw cancel }
          catch (e: SessionProblem) {
              if (session != overview.markSession || overview.pending[subject.page] !== unresolved) return@LaunchedEffect
              if (e.code == "login" || e.code == "account-changed") {
                  overview.lostIdentity(session,e.code)
                  return@LaunchedEffect
              }
              error = e
              current = null
          }
        finally { loading = false }
    }
    val existing = current
    val pending = draft
    val chosen = pending?.status ?: existing?.status.orEmpty()
    val stars = if (pending == null) existing?.stars ?: 0 else pending.stars.takeIf { it > 0 }
        ?: existing?.stars?.takeIf { chosen == existing.status } ?: 0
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
                val dialogView = LocalView.current
                if (!saving) Button(onClick = {
                    if (!saving && confirm && overview.beginMark(session,subject,pending,existing.alias)) {
                        saving = true
                        saveAttempt = true
                        writing(true)
                        confirm = false
                        error = null
                        feedback = null
                        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                            val gate = MarkGate()
                            try {
                                val fresh = AccountData.commit(context,subject,existing,pending,gate)
                                if (!overview.finishMark(session,subject,pending)) return@launch
                                current = fresh
                                saved(fresh)
                                draft = null
                                feedback = "已同步到豆瓣"
                                verified()
                                dialogView.feedback(Feedback.Confirm)
                            } catch (cancel: CancellationException) {
                                overview.finishMark(session,subject,pending,gate.problem("cancelled"))
                                throw cancel
                            } catch (e: SessionProblem) {
                                  if (!overview.finishMark(session,subject,pending,e)) return@launch
                                  draft = null
                                  current = null
                                  error = e
                              }
                            finally { saving = false; writing(false) }
                        }
                    }
                }) { Text("确认保存") }
            }
        )
    }
    return {
        val view = LocalView.current
        fun select(next: MarkDraft?) {
            if (saving || confirm || unresolved != null) return
            if (next != null && next != pending)
                view.feedback(if (next.stars > 0) Feedback.Light else Feedback.Selection)
            draft = next
            if (next != null && current == null && !loading && error == null) attempt++
            feedback = null
        }
        val colors = MaterialTheme.colorScheme
        val base = lerp(colors.surface, colors.primaryContainer, .44f)
        val panel by androidx.compose.animation.animateColorAsState(tint.value?.let { lerp(base, it, .085f) } ?: base,
            label = "海报色")
        Surface(shape = MaterialTheme.shapes.extraLarge, color = panel, contentColor = colors.onSurface) {
            Column(Modifier.fillMaxWidth().padding(horizontal=14.dp, vertical=10.dp),verticalArrangement = Arrangement.spacedBy(5.dp)) {
                val notice = overview.markNotice
                if (notice != null) {
                    Text("我的标记", style = MaterialTheme.typography.titleMedium)
                    Text(notice.message, style = MaterialTheme.typography.bodyMedium, color = colors.error)
                    if (notice == MarkNotice.LOGIN) {
                        TextButton(onClick = { open(Page("登录豆瓣",WebPolicy.LOGIN,true)) }) { Text("登录豆瓣") }
                    }
                    Row {
                        TextButton(onClick = { overview.dismissNotice(session); attempt++ }) { Text("重新核对") }
                        TextButton(onClick = { overview.dismissNotice(session) }) { Text("知道了") }
                    }
                    return@Column
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("我的标记", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (collapse!=null && pending==null && !saving) {
                        IconButton(onClick=collapse) { Icon(Glyph.ExpandLess,"收起我的标记") }
                    }
                    Text(when {
                        saving -> "正在保存…"
                        loading -> "正在核对…"
                        unresolved != null -> "待核对"
                        error != null && pending != null -> "未发送 · ${pending.describe(book)}"
                        pending != null -> "待确认 · ${pending.describe(book)}"
                        existing != null -> label(book,existing.status) + if (existing.stars > 0) " · ${existing.stars} 星" else ""
                        error != null -> "未能核对"
                        else -> "请选择"
                    },style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                if (unresolved != null && !saving) {
                    Text("上次选择「${unresolved.describe(book)}」。将只核对豆瓣记录，不会重复提交。",
                        style=MaterialTheme.typography.bodyMedium)
                } else {
                    Segments(states.map { label(book,it) }, states.indexOf(chosen)) { index ->
                        val code = states[index]
                        select(if (pending?.status == code) null else MarkDraft(code))
                    }
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val compact=maxWidth>=320.dp && androidx.compose.ui.platform.LocalDensity.current.fontScale<=1.1f
                        val starsRow:@Composable (Modifier)->Unit={ modifier ->
                            Row(modifier,horizontalArrangement=Arrangement.SpaceEvenly) {
                                (1..5).forEach { star ->
                                    RatingStar(star, stars, "标记${label(book,"collect")}并评 $star 星") {
                                        select(MarkDraft("collect", if (pending?.stars==star) 0 else star))
                                    }
                                }
                            }
                        }
                        if (compact) Row(verticalAlignment=Alignment.CenterVertically) {
                            Text("我的评分",style=MaterialTheme.typography.titleMedium)
                            starsRow(Modifier.weight(1f))
                        } else Column {
                            Text("我的评分",style=MaterialTheme.typography.titleMedium)
                            starsRow(Modifier.fillMaxWidth())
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
                }
                feedback?.let { Text(it,style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.primary) }
                error?.let { problem ->
                    Text(problem.markHint(saveAttempt, unresolved != null),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    Row {
                        TextButton(onClick = { attempt++ }) { Text("重新核对") }
                        if (problem.code == "site") {
                            TextButton(onClick = { open(Page("豆瓣安全验证",subject.page)) }) { Text("前往验证") }
                        } else if (problem.code == "form-expired") {
                            TextButton(onClick = { open(Page("检查登录",WebPolicy.HOME,true)) }) { Text("检查登录") }
                        }
                    }
                }
                if (unresolved == null && pending == null && existing == null && !loading && error == null) {
                    TextButton(onClick = { attempt++ }) { Text("读取我的标记") }
                }
            }
        }
    }
}
