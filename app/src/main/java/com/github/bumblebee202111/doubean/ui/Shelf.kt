package com.github.bumblebee202111.doubean.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.bumblebee202111.doubean.data.*
import com.github.bumblebee202111.doubean.feature.login.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private data class ListKey(val section: Section, val query: String)
private data class Feed(val titles: List<Title> = emptyList(), val loading: Boolean = false,
    val error: Boolean = false)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Shelf() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var section by rememberSaveable { mutableStateOf(Section.MOVIE) }
    var terms by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf<Title?>(null) }
    var library by rememberSaveable { mutableStateOf<Section?>(null) }
    var status by rememberSaveable { mutableStateOf("collect") }
    val details = remember { linkedMapOf<String, Details>() }
    var page by remember { mutableStateOf<Page?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("account_state", 0) }
    var account by remember {
        mutableStateOf(if (prefs.getBoolean("verified", false)) AccountState.ACTIVE else AccountState.UNKNOWN)
    }
    val recordState = remember { mutableStateMapOf<Section, String>() }
    var verifyRecords by remember { mutableStateOf(false) }
    var sessionVerified by remember { mutableStateOf(false) }
    val updateAccount: (AccountState) -> Unit = { state ->
        if (state != AccountState.UNKNOWN) {
            account = state
            sessionVerified = state == AccountState.ACTIVE
            if (!sessionVerified) {
                verifyRecords = false
                recordState.clear()
            }
            prefs.edit().putBoolean("verified", state == AccountState.ACTIVE).apply()
        }
    }
    fun recordResult(type: Section, issue: SessionProblem?) {
        if (issue == null) updateAccount(AccountState.ACTIVE)
        recordState[type] = when (issue?.code) {
            null -> "已读取"
            "login" -> "需要登录"
            "site" -> "需要验证"
            "denied" -> "访问受限 403"
            "limited" -> "请求过多 429"
            "mobile" -> "移动页异常"
            "redirect" -> "页面跳转异常"
            else -> "读取失败"
        }
    }
    var checkType by remember { mutableStateOf(Section.BOOK) }
    LaunchedEffect(tab,library) {
        if (tab != 2 || library != null) verifyRecords = false
    }
    val view = LocalView.current
    val open: (Page) -> Unit = { next ->
        if (WebPolicy.parse(next.url) != null) {
            verifyRecords = false
            if (next.verify) recordState.clear()
            page = next
        }
    }
    val cache = remember { linkedMapOf<ListKey, List<Title>>() }
    val grids = Section.entries.map { rememberLazyGridState() }
    val searchGrid = rememberLazyGridState()
    val labels = listOf("发现", "搜索", "我的")
    val icons = listOf(Icons.Rounded.Explore, Icons.Rounded.Search, Icons.Rounded.Person)
    val focus = LocalFocusManager.current
    BackHandler(enabled = page == null && selected == null && tab != 0) { if (library != null) library = null else tab = 0 }
    Surface(Modifier.fillMaxSize()) {
        SharedTransitionLayout {
            val shared = this
            AnimatedContent(targetState = selected,
                transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "海报与详情") { item ->
                val animation = this
                val cover: @Composable (Title, Modifier) -> Unit = { row, modifier ->
                    with(shared) {
                        Poster(row, modifier.sharedElement(
                            rememberSharedContentState(key = row.page),
                            animatedVisibilityScope = animation
                        ))
                    }
                }
                if (item != null) {
                    DetailsScreen(item, details, page == null && selected == item,
                        account == AccountState.ACTIVE, { updateAccount(AccountState.ACTIVE) }, open,
                        back = { selected = null }, cover = cover)
                } else {
                    Scaffold(bottomBar = {
                        NavigationBar {
                            labels.forEachIndexed { i, title ->
                                NavigationBarItem(selected = tab == i, onClick = {
                                    if (i != tab) {
                                        view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
                                        focus.clearFocus()
                                        library = null
                                        tab = i
                                    }
                                }, icon = { Icon(icons[i], title) })
                            }
                        }
                    }) { padding ->
                        Column(Modifier.padding(padding).fillMaxSize().imePadding()) {
                            val currentShelf = library
                            if (tab == 2 && currentShelf != null) {
                                PersonalShelf(currentShelf, status, { status = it }, { library = null }, open,
                                    { selected = it }, page == null && selected == null) { recordResult(currentShelf,it) }
                            } else if (tab == 2) {
                                AccountPanel(account, sessionVerified, recordState, verifyRecords, open, { status = "collect"; library = it }) { updateAccount(AccountState.SIGNED_OUT) }
                            } else {
                                val search = tab == 1
                                if (search) {
                                    OutlinedTextField(
                                        value = terms, onValueChange = { terms = it.take(120) },
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                        shape = RoundedCornerShape(28.dp), singleLine = true,
                                        placeholder = { Text(if (section == Section.BOOK) "书名、作者或 ISBN" else "电影或电视剧") },
                                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                                        trailingIcon = {
                                            if (terms.isNotEmpty()) IconButton(onClick = { terms = "" }) {
                                                Icon(Icons.Rounded.Close, "清除搜索")
                                            }
                                        },
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() })
                                    )
                                } else {
                                    Text("发现", Modifier.padding(start = 20.dp, top = 16.dp, bottom = 8.dp),
                                        style = MaterialTheme.typography.headlineLarge)
                                }
                                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Section.entries.forEach { item ->
                                        FilterChip(selected = section == item, onClick = {
                                            if (section != item) {
                                                view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
                                                section = item
                                            }
                                        }, label = { Text(item.title) })
                                    }
                                }
                                val query = if (search) terms.trim() else ""
                                if (search && query.isEmpty()) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text("输入关键词开始搜索", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                } else {
                                    val key = ListKey(section, query)
                                    Browse(key, if (search) searchGrid else grids[section.ordinal], cache, open,
                                        select = { row -> focus.clearFocus(); selected = row }, cover = cover)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (verifyRecords && page == null && tab == 2 && library == null) {
            val checking = checkType
            key(checking) {
                ShelfReader(checking, "collect", 0, false) { _, issue ->
                    recordResult(checking,issue)
                    if (checking == Section.BOOK && issue?.code !in setOf("limited","denied")) {
                        checkType = Section.MOVIE
                    } else verifyRecords = false
                }
            }
        }
        page?.let { showing ->
            Surface(Modifier.fillMaxSize()) {
                AccountPage(showing, { state ->
                    updateAccount(state)
                    if (showing.verify && state == AccountState.ACTIVE && tab == 2 && library == null) {
                        checkType = Section.BOOK
                        verifyRecords = true
                    }
                }, { page = null })
            }
        }
    }
}

@Composable
internal fun Poster(row: Title, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center) {
        Icon(if (row.section == Section.BOOK) Icons.Rounded.MenuBook else Icons.Rounded.Movie, null,
            tint = MaterialTheme.colorScheme.outline)
        Artwork(row, contentDescription = null,
            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun Browse(
    key: ListKey, grid: LazyGridState, cache: MutableMap<ListKey, List<Title>>,
    open: (Page) -> Unit, select: (Title) -> Unit, cover: @Composable (Title, Modifier) -> Unit
) {
    val (section, query) = key
    val search = query.isNotEmpty()
    var refresh by remember(key) { mutableIntStateOf(0) }
    var feed by remember(key) {
        mutableStateOf(Feed(cache[key].orEmpty(), loading = true))
    }
    val heading = if (search) {
        if (section == Section.BOOK) "图书匹配" else "影视匹配"
    } else section.label
    val target = if (search) section.searchPage(query) else section.browse
    LaunchedEffect(key, refresh) {
        if (refresh == 0 && feed.titles.isNotEmpty()) {
            feed = feed.copy(loading = false)
            return@LaunchedEffect
        }
        if (search) {
            delay(350)
            grid.scrollToItem(0)
        }
        feed = feed.copy(loading = true, error = false)
        try {
            val rows = Catalog.fetch(section, query)
            if (rows.isNotEmpty()) {
                if (search) cache.keys.removeAll { it.query.isNotEmpty() }
                cache[key] = rows
            }
            feed = if (!search && rows.isEmpty()) feed.copy(loading = false, error = true)
                   else Feed(rows)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            feed = feed.copy(loading = false, error = true)
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(heading, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = { open(Page(heading, target)) }) { Text(if (search) "完整结果" else "更多") }
        IconButton(enabled = !feed.loading, onClick = { refresh++ }) { Icon(Icons.Rounded.Refresh, "刷新") }
    }
    if (feed.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (feed.error || (!feed.loading && feed.titles.isEmpty())) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(when {
                feed.error && feed.titles.isNotEmpty() -> "刷新失败，已保留上次的结果。"
                feed.error -> "暂时无法获取内容，请重试或打开豆瓣原页。"
                else -> "没有匹配的建议，可以查看完整结果。"
            })
            FilledTonalButton(onClick = { open(Page(heading, target)) }) { Text("打开豆瓣原页") }
        }
    }
    LazyVerticalGrid(columns = GridCells.Adaptive(100.dp), state = grid,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        items(feed.titles, key = { it.id }) { row ->
            Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable { select(row) }) {
                cover(row, Modifier.fillMaxWidth().aspectRatio(.70f))
                Text(row.title, Modifier.padding(top = 7.dp), maxLines = 2,
                    style = MaterialTheme.typography.titleSmall, overflow = TextOverflow.Ellipsis)
                if (row.note.isNotBlank()) Text(row.note, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun AccountPanel(account: AccountState, sessionVerified: Boolean, recordState: Map<Section, String>,
                         checking: Boolean, open: (Page) -> Unit, show: (Section) -> Unit, onCleared: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    val active = account == AccountState.ACTIVE
    val enabled = !clearing && !checking
    val colors = MaterialTheme.colorScheme
    val login = { open(Page("登录豆瓣", WebPolicy.LOGIN, true)) }
    val check = { open(Page("检查账号", WebPolicy.HOME, true)) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("我的", Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
            FilledTonalIconButton(onClick = { settings = true }) { Icon(Icons.Rounded.Settings, "设置") }
        }
        Surface(shape = RoundedCornerShape(28.dp), color = colors.surfaceContainerLow) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Surface(shape = androidx.compose.foundation.shape.CircleShape, color = colors.primaryContainer) {
                        Icon(if (active && sessionVerified) Icons.Rounded.VerifiedUser else Icons.Rounded.Person, null,
                            Modifier.size(60.dp).padding(15.dp), tint = colors.onPrimaryContainer)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (active) "豆瓣账号" else "登录豆瓣", style = MaterialTheme.typography.titleLarge)
                        Text(when {
                            clearing -> "正在退出…"
                            checking -> "正在检查个人记录…"
                            active && sessionVerified -> "已登录"
                            active -> "已保留上次登录"
                            else -> "登录后查看片单、书架和个人评分"
                        }, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    }
                    if (active) IconButton(enabled = enabled, onClick = check) {
                        Icon(Icons.Rounded.Refresh, "检查登录", tint = colors.primary)
                    }
                }
                if (checking) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (!active) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(enabled = enabled, onClick = login, modifier = Modifier.weight(1f)) { Text("去登录") }
                    OutlinedButton(enabled = enabled, onClick = check, modifier = Modifier.weight(1f)) { Text("检查登录") }
                }
            }
        }
        Text("个人记录", style = MaterialTheme.typography.titleMedium, color = colors.primary)
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            listOf(Section.MOVIE, Section.BOOK).forEach { type ->
                val book = type == Section.BOOK
                val state = recordState[type]
                val top = if (book) 6.dp else 24.dp
                val bottom = if (book) 24.dp else 6.dp
                Surface(onClick = { show(type) }, enabled = !clearing,
                    shape = RoundedCornerShape(top, top, bottom, bottom), color = colors.surfaceContainer) {
                    Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (book) Icons.Rounded.MenuBook else Icons.Rounded.Movie, null, tint = colors.primary)
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Text(if (book) "我的读书" else "我的影视", style = MaterialTheme.typography.titleMedium)
                            Text(if (book) "想读 · 在读 · 读过" else "想看 · 在看 · 看过",
                                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                        if (state == "已读取") Icon(Icons.Rounded.Check, "已读取", tint = colors.primary)
                        else if (state != null) Text(state, style = MaterialTheme.typography.labelSmall, color = colors.error)
                        Icon(Icons.Rounded.ChevronRight, null)
                    }
                }
            }
        }
        TextButton(enabled = !clearing, onClick = { open(Page("我的豆列","https://www.douban.com/mine/doulists")) }) {
            Icon(Icons.Rounded.OpenInNew, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("我的豆列")
        }
    }
    if (settings) ModalBottomSheet(onDismissRequest = { settings = false }) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("账号与设置", style = MaterialTheme.typography.headlineSmall)
            TextButton(enabled = enabled, onClick = { settings = false; login() }) { Text(if (active) "重新登录" else "登录豆瓣") }
            TextButton(enabled = enabled, onClick = { settings = false; confirm = true }) {
                Text("清除本机登录状态", color = colors.error)
            }
            HorizontalDivider()
            DisplayInfo()
            Text("Doubean  0.20.6", Modifier.padding(bottom = 24.dp), style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant)
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("退出本机账号？") },
        text = { Text("清除 Doubean 内的网页会话，不会删除豆瓣上的记录。") },
        confirmButton = { TextButton(onClick = {
            confirm = false
            clearing = true
            WebStorage.getInstance().deleteAllData()
            CookieManager.getInstance().removeAllCookies {
                clearing = false
                onCleared()
            }
        }) { Text("清除") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("取消") } })
}

@Composable
private fun DisplayInfo() {
    val view = LocalView.current
    var summary by remember { mutableStateOf("") }
    TextButton(onClick = {
        view.display?.let { display ->
            fun flag(supported: Boolean) = if (supported) "支持" else "未报告支持"
            summary = "系统刷新率  " + display.refreshRate.toInt() + " Hz\n" +
                "自适应刷新率  " + flag(display.hasArrSupport()) + "\n" +
                "宽色域  " + flag(display.isWideColorGamut) + "     HDR  " + flag(display.isHdr)
        }
    }) { Text("检查屏幕能力") }
    if (summary.isNotEmpty()) Text(summary, style = MaterialTheme.typography.bodyMedium)
}
