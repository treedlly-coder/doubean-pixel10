package com.github.bumblebee202111.doubean.ui

import android.view.HapticFeedbackConstants
import androidx.compose.ui.res.stringResource
import com.github.bumblebee202111.doubean.R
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
import androidx.compose.foundation.pager.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.graphics.lerp
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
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
fun Shelf(dynamic: Boolean, palette: (Boolean) -> Unit) {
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
    val overview = remember { Overview() }
    var verifyRecords by remember { mutableStateOf(false) }
    var sessionVerified by remember { mutableStateOf(false) }
    val updateAccount: (AccountState) -> Unit = { state ->
        if (state != AccountState.UNKNOWN) {
            account = state
            sessionVerified = state == AccountState.ACTIVE
            if (!sessionVerified) {
                verifyRecords = false
                recordState.clear()
                overview.clear()
            }
            prefs.edit().putBoolean("verified", state == AccountState.ACTIVE).apply()
        }
    }
    fun recordResult(type: Section, issue: SessionProblem?) {
        if (issue == null) updateAccount(AccountState.ACTIVE)
        if (issue?.code == "login") {
            // One subdomain asking for login is not proof the entire session ended.
            sessionVerified = false
            overview.clear()
            overview.requested = true
        }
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
    LaunchedEffect(tab, library, selected, page, account) {
        if (tab != 2 || library != null || selected != null || page != null) {
            if (verifyRecords) overview.requested = false
            verifyRecords = false
        } else if (account == AccountState.ACTIVE && !overview.requested) {
            overview.requested = true
            checkType = Section.BOOK
            verifyRecords = true
        }
    }
    val view = LocalView.current
    val open: (Page) -> Unit = { next ->
        if (WebPolicy.parse(next.url) != null) {
            verifyRecords = false
            // A user can change accounts on a first-party page.
            recordState.clear()
            overview.clear()
            page = next
        }
    }
    val cache = remember { mutableStateMapOf<ListKey, List<Title>>() }
    val sections = rememberPagerState(initialPage = section.ordinal) { Section.entries.size }
    val slides = Section.entries.map { kind -> rememberPagerState { cache[ListKey(kind, "")]?.count { t -> t.image != null }?.coerceIn(0,4) ?: 0 } }
    val scope = rememberCoroutineScope()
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
                        account == AccountState.ACTIVE, { updateAccount(AccountState.ACTIVE) },
                        { overview.clear(); recordState.clear() }, open,
                        back = { selected = null }, cover = cover)
                } else {
                    Scaffold(bottomBar = {
                        NavigationBar(containerColor = lerp(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.primaryContainer, .33f)) {
                            labels.forEachIndexed { i, title ->
                                NavigationBarItem(selected = tab == i, onClick = {
                                    if (i != tab) {
                                        view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
                                        focus.clearFocus()
                                        library = null
                                        tab = i
                                    }
                                }, icon = { Icon(icons[i], title) },
                                    colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.secondaryContainer))
                            }
                        }
                    }) { padding ->
                        Column(Modifier.padding(padding).fillMaxSize().imePadding()) {
                            val currentShelf = library
                            if (tab == 2 && currentShelf != null) {
                                PersonalShelf(currentShelf, status, { status = it }, { library = null }, open,
                                    { selected = it }, page == null && selected == null) { result, issue ->
                                    result?.let { overview.accept(currentShelf, it) }
                                    recordResult(currentShelf,issue)
                                }
                            } else if (tab == 2) {
                                AccountPanel(account, sessionVerified, recordState, verifyRecords, open,
                                    { type, code -> status = code; library = type }, overview,
                                    { selected = it }, cover, dynamic, palette,
                                    { overview.clear(); overview.requested = true; recordState.clear()
                                        checkType = Section.BOOK; verifyRecords = true }) {
                                    updateAccount(AccountState.SIGNED_OUT)
                                }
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
                                if (!search) LaunchedEffect(sections) {
                                    sections.scrollToPage(section.ordinal)
                                    snapshotFlow { sections.currentPage }.collect { section = Section.entries[it] }
                                }
                                Segments(Section.entries.map { it.title }, if (search) section.ordinal else sections.currentPage,
                                    Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) { i ->
                                    if (section.ordinal != i) {
                                        view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
                                        if (search) {
                                            section = Section.entries[i]
                                        } else scope.launch { sections.animateScrollToPage(i) }
                                    }
                                }
                                val query = if (search) terms.trim() else ""
                                if (search && query.isEmpty()) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text("输入关键词开始搜索", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                } else {
                                    val pick: (Title) -> Unit = { row -> focus.clearFocus(); selected = row }
                                    if (search) Browse(ListKey(section, query), searchGrid, cache, open, pick, cover)
                                    else HorizontalPager(sections, Modifier.fillMaxSize(),
                                        verticalAlignment = Alignment.Top) { index ->
                                        Browse(ListKey(Section.entries[index], ""), grids[index], cache, open, pick, cover, slides[index])
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (verifyRecords && page == null && selected == null && tab == 2 && library == null) {
            val checking = checkType
            key(checking) {
                ShelfReader(checking, "collect", 0, false, summary = true) { result, issue ->
                    result?.let { overview.accept(checking,it) }
                    recordResult(checking,issue)
                    if (checking == Section.BOOK && issue == null) {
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
                        overview.requested = true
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
        Icon(if (row.section == Section.BOOK) Icons.AutoMirrored.Rounded.MenuBook else Icons.Rounded.Movie, null,
            tint = MaterialTheme.colorScheme.outline)
        Artwork(row, contentDescription = null,
            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun Browse(
    key: ListKey, grid: LazyGridState, cache: MutableMap<ListKey, List<Title>>,
    open: (Page) -> Unit, select: (Title) -> Unit, cover: @Composable (Title, Modifier) -> Unit, slides: PagerState? = null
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
                if (search) cache.keys.filter { it.query.isNotEmpty() }.forEach { cache.remove(it) }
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
    val featured = remember(feed.titles) { feed.titles.filter { it.image != null }.take(4) }
    val entries = remember(feed.titles, search) {
        if (search || feed.titles.size < 8) feed.titles else feed.titles.filterNot { it in featured } + featured
    }
    PullToRefreshBox(isRefreshing = feed.loading && refresh > 0, onRefresh = { if (!feed.loading) refresh++ },
        modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(columns = GridCells.Fixed(3), state = grid,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Keep the first grid key stable while the network request completes. Inserting
            // a new key above the visible heading makes LazyGrid scroll past the banner.
            if (slides != null) item(key = "精选", span = { GridItemSpan(maxLineSpan) }) {
                when {
                    featured.isNotEmpty() -> Featured(featured, slides, select)
                    feed.loading -> Box(Modifier.fillMaxWidth().heightIn(max = 230.dp).aspectRatio(1.94f)
                        .clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center) { LoadingIndicator() }
                    else -> Spacer(Modifier.height(1.dp))
                }
            }
            item(key = "栏目", span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(heading, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        IconButton(enabled = !feed.loading, onClick = { refresh++ }) { Icon(Icons.Rounded.Refresh, "刷新") }
                        IconButton(onClick = { open(Page(heading, target)) }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, if (search) "完整结果" else "更多")
                        }
                    }
                    if (search && feed.loading && refresh == 0) Box(Modifier.fillMaxWidth().padding(16.dp),
                        contentAlignment = Alignment.Center) { LoadingIndicator() }
                    if (feed.error || (!feed.loading && feed.titles.isEmpty())) {
                        Text(when {
                            feed.error && feed.titles.isNotEmpty() -> "刷新失败，已保留上次的结果。"
                            feed.error -> "暂时无法获取内容，请重试或打开豆瓣原页。"
                            else -> "没有匹配的建议，可以查看完整结果。"
                        })
                        FilledTonalButton(onClick = { open(Page(heading, target)) }) { Text("打开豆瓣原页") }
                    }
                }
            }
            items(entries, key = { it.id }) { row ->
                Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable { select(row) }) {
                    cover(row, Modifier.fillMaxWidth().aspectRatio(.68f))
                    PosterCaption(row.title, row.score, row.note)
                }
            }
        }
    }
}

@Composable
private fun AccountPanel(account: AccountState, sessionVerified: Boolean, recordState: Map<Section, String>,
                         checking: Boolean, open: (Page) -> Unit, show: (Section,String) -> Unit,
                         overview: Overview, select: (Title) -> Unit, cover: @Composable (Title,Modifier) -> Unit,
                         dynamic: Boolean, palette: (Boolean) -> Unit, refresh: () -> Unit, onCleared: () -> Unit) {
    val appName = stringResource(R.string.app_name)
    var confirm by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    val active = account == AccountState.ACTIVE
    val enabled = !clearing && !checking
    val colors = MaterialTheme.colorScheme
    val login = { open(Page("登录豆瓣", WebPolicy.LOGIN, true)) }
    val check = { open(Page("检查账号", WebPolicy.HOME, true)) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("我的", Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
            IconButton(onClick = { settings = true }) { Icon(Icons.Rounded.Settings, "设置") }
        }
        val profile = overview.shelves.values.firstOrNull { it.name.isNotBlank() || it.avatar != null }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            ProfileIcon(profile)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (active) profile?.name.orEmpty().ifBlank { "豆瓣账号" } else "登录豆瓣",
                    maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.headlineSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (active && sessionVerified) Icon(Icons.Rounded.Verified, null, Modifier.size(19.dp).padding(end = 3.dp), tint = colors.primary)
                    Text(when {
                        clearing -> "正在退出…"
                        checking -> "正在更新收藏…"
                        active && sessionVerified -> "已登录"
                        active -> "已保留上次登录"
                        else -> "登录后查看片单、书架和个人评分"
                    }, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
            if (active) {
                if (checking) LoadingIndicator(Modifier.size(36.dp))
                else IconButton(enabled = enabled, onClick = refresh) { Icon(Icons.Rounded.Refresh, "刷新收藏", tint = colors.primary) }
            }
        }
        if (active && recordState.containsValue("需要登录")) {
            FilledTonalButton(enabled = enabled, onClick = check) { Text("检查登录") }
        }
        if (!active) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(enabled = enabled, onClick = login, modifier = Modifier.weight(1f)) { Text("去登录") }
            FilledTonalButton(enabled = enabled, onClick = check, modifier = Modifier.weight(1f)) { Text("检查登录") }
        }
        LibraryCards(overview, recordState, !clearing, show, select, cover)
        TextButton(enabled = !clearing, onClick = { open(Page("我的豆列","https://www.douban.com/mine/doulists")) }) {
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("我的豆列")
        }
    }
    if (settings) ModalBottomSheet(onDismissRequest = { settings = false }) {
        val scope = rememberCoroutineScope()
        val context = androidx.compose.ui.platform.LocalContext.current
        var clearingImages by remember { mutableStateOf(false) }
        var cacheMessage by remember { mutableStateOf("") }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("账号与设置", style = MaterialTheme.typography.headlineSmall)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("跟随系统壁纸取色", Modifier.weight(1f))
                Switch(checked = dynamic, onCheckedChange = palette)
            }
            HorizontalDivider()
            TextButton(enabled = enabled, onClick = { settings = false; check() }) { Text("检查登录") }
            TextButton(enabled = enabled, onClick = { settings = false; login() }) { Text(if (active) "重新登录" else "登录豆瓣") }
            TextButton(enabled = enabled, onClick = { settings = false; confirm = true }) {
                Text("清除本机登录状态", color = colors.error)
            }
            HorizontalDivider()
            TextButton(enabled = !clearingImages, onClick = {
                clearingImages = true
                cacheMessage = ""
                scope.launch {
                    try {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            val loader = coil3.SingletonImageLoader.get(context)
                            loader.memoryCache?.clear()
                            loader.diskCache?.clear()
                        }
                        cacheMessage = "图片缓存已清除，登录状态已保留"
                    } catch (cancel: CancellationException) { throw cancel }
                      catch (_: Exception) { cacheMessage = "图片缓存未能完全清除" }
                    finally { clearingImages = false }
                }
            }) { Text(if (clearingImages) "正在清理…" else "清除图片缓存") }
            if (cacheMessage.isNotBlank()) Text(cacheMessage, style = MaterialTheme.typography.bodySmall)
            DisplayInfo()
            Text("$appName  0.21.0", Modifier.padding(bottom = 24.dp), style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant)
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("退出本机账号？") },
        text = { Text(stringResource(R.string.clear_session_message, appName)) },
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
