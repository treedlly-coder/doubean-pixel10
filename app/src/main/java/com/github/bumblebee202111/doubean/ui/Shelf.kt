package com.github.bumblebee202111.doubean.ui

import android.view.HapticFeedbackConstants
import androidx.compose.ui.res.stringResource
import com.github.bumblebee202111.doubean.R
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.bumblebee202111.doubean.data.*
import com.github.bumblebee202111.doubean.feature.login.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

internal data class ListKey(val section: Section, val lane: Int = 0)
private data class Feed(val titles: List<Title> = emptyList(), val loading: Boolean = false,
    val error: String? = null)

internal class ShelfModel : androidx.lifecycle.ViewModel() {
    private val sceneGate = SceneGate()
    val discovery = Section.entries.map { Discovery(it,sceneGate) }
    val boards = mutableStateMapOf<Int,List<AnnualList>>()
    val parents = mutableStateListOf<Title>()
    var selected by mutableStateOf<Title?>(null)
    var session: SearchSession? = null
    val details = linkedMapOf<String, Details>()
    val overview = Overview()
    val cache = mutableStateMapOf<ListKey,List<Title>>()
    val offsets = mutableMapOf<ListKey,Int>()
}

internal val LocalTransition = staticCompositionLocalOf<@Composable (String,Modifier)->Modifier> { { _,m -> m } }

@Composable
private fun NavSymbol(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, chosen: Boolean) {
    val size = animateFloatAsState(if (chosen) 1.12f else .95f,spring(.58f,480f),label="导航回弹")
    Icon(icon,label,Modifier.graphicsLayer { scaleX = size.value; scaleY = size.value })
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Shelf(model:ShelfModel, dynamic: Boolean, palette: (Boolean) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var section by rememberSaveable { mutableStateOf(Section.BOOK) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var searchFilter by rememberSaveable { mutableIntStateOf(0) }
    var focusOnEntry by remember { mutableStateOf(false) }
    val parents = model.parents
    var terms by rememberSaveable { mutableStateOf("") }
    var selected by model::selected
    var library by rememberSaveable { mutableStateOf<Section?>(null) }
    var status by rememberSaveable { mutableStateOf("collect") }
    val details = model.details
    var page by remember { mutableStateOf<Page?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("account_state", 0) }
    var account by remember {
        mutableStateOf(if (prefs.getBoolean("verified", false)) AccountState.ACTIVE else AccountState.UNKNOWN)
    }
    val recordState = remember { mutableStateMapOf<Section, String>() }
    val overview = model.overview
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
        if (tab != 1 || library != null || selected != null || page != null) {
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
    val cache = model.cache
    val history = remember { lazy { SearchHistory(context.applicationContext) } }
    val lanes = Section.entries.map { rememberSaveable { mutableIntStateOf(0) } }
    val sections = rememberPagerState(initialPage = section.ordinal) { Section.entries.size }
    val slides = Section.entries.map { kind -> rememberPagerState { cache[ListKey(kind)]?.count { t -> t.image != null }?.coerceIn(0,4) ?: 0 } }
    val scope = rememberCoroutineScope()
    val grids = Section.entries.map { rememberLazyGridState() }
    val landing = model.discovery[sections.currentPage]
    val homeGrid = grids[sections.currentPage]
    val hideBar by remember(landing,homeGrid) {
        derivedStateOf {
            when (landing.mode) {
                Mode.YEAR -> landing.list.firstVisibleItemIndex>0 && landing.list.lastScrolledForward
                else -> {
                    val layout=if (landing.mode==Mode.HOME) homeGrid else landing.grid
                    layout.firstVisibleItemIndex>0 && layout.lastScrolledForward
                }
            }
        }
    }
    val query = remember(terms) { SubjectSearch.normalize(terms) }
    val session = remember(query) {
        if (query.isBlank()) null else model.session?.takeIf { it.query == query } ?: SearchSession(query,searchFilter)
    }
    SideEffect { model.session = session }
    if (session != null) key(session) { session.Load() }
    val labels = listOf("发现", "我的")
    val icons = listOf(Icons.Rounded.Explore, Icons.Rounded.Person)
    val focus = LocalFocusManager.current
    fun exitSearch() {
        focus.clearFocus()
        searching = false
        searchFilter = 0
        focusOnEntry = false
        terms = ""

    }
    BackHandler(enabled = page == null && selected == null && (searching || tab != 0 || landing.mode!=Mode.HOME)) {
        when {
            searching -> exitSearch()
            library != null -> library = null
            tab==0 -> landing.mode=Mode.HOME
            else -> tab = 0
        }
    }
    Surface(Modifier.fillMaxSize()) {
        SharedTransitionLayout {
            val shared = this
            val seek = remember { SeekableTransitionState(selected) }
            val transition = rememberTransition(seek,label="海报与详情")
            LaunchedEffect(selected) {
                if (seek.currentState != selected || seek.targetState != selected) seek.animateTo(selected)
            }
            transition.AnimatedContent(
                transitionSpec = { fadeIn() togetherWith fadeOut() }) { item ->
                val animation = this
                val transform: @Composable (String, Modifier) -> Modifier = { id, m ->
                    with(shared) { m.sharedElement(rememberSharedContentState(id),animation) }
                }
                val cover: @Composable (Title, Modifier) -> Unit = { row, m -> Poster(row,transform(row.page,m)) }
                CompositionLocalProvider(LocalTransition provides transform) {
                    if (item != null) {
                        DetailsScreen(item, details, page == null && selected == item,
                            account == AccountState.ACTIVE, { updateAccount(AccountState.ACTIVE) },
                            { overview.saved(item,it); recordState.clear() },
                            { next ->
                                if (selected == item && item.page != next.page) {
                                    if (parents.size >= 12) parents.removeAt(0)
                                    parents.add(item)
                                    selected = next
                                }
                            }, open, back = {
                                selected = if (parents.isEmpty()) null else parents.removeAt(parents.lastIndex)
                            }, cover = cover, overview = overview, seek = { progress ->
                                if (progress == null) {
                                    scope.launch { if (selected == item) seek.animateTo(item) }
                                } else if (selected == item && seek.currentState == item) {
                                    seek.seekTo(progress.coerceIn(0f,.999f),parents.lastOrNull())
                                }
                            })
                    } else {
                        Scaffold(bottomBar = {
                            if (!searching) NavigationBar(containerColor = lerp(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.primaryContainer, .33f)) {
                                labels.forEachIndexed { i, title ->
                                    NavigationBarItem(selected = tab == i, onClick = {
                                        if (i != tab) {
                                            view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
                                            focus.clearFocus()
                                            library = null
                                            tab = i
                                        }
                                    }, icon = { NavSymbol(icons[i],title,tab == i) },
                                        colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.secondaryContainer))
                                }
                            }
                        }) { padding ->
                            Column(Modifier.padding(padding).fillMaxSize().imePadding()) {
                                val currentShelf = library
                                if (tab == 1 && currentShelf != null) {
                                    val recordKey = currentShelf to status
                                    val personal = overview.personal.getOrPut(recordKey) { PersonalState() }
                                    PersonalShelf(personal,cover,currentShelf, status, { status = it }, { library = null }, open,
                                        { selected = it }, page == null && selected == null, identityCheck = {
                                            recordState.clear()
                                            sessionVerified = false
                                            overview.clear()
                                            overview.personal[recordKey] = personal
                                        }) { result, issue ->
                                        result?.let { overview.accept(currentShelf, it) }
                                        recordResult(currentShelf,issue)
                                        // Keep the completed reader even if anonymous data or a sign-in
                                        // failure invalidated older sessions. Never restart it in a loop.
                                        if (issue?.code == "login") personal.records.value = emptyList()
                                        if (page == null && selected == null && recordKey == (library to status)) {
                                            overview.personal[recordKey] = personal
                                        }
                                    }
                                } else if (tab == 1) {
                                    AccountPanel(account, sessionVerified, recordState, verifyRecords, open,
                                        { type, code -> status = code; library = type }, overview,
                                        { selected = it }, cover, dynamic, palette,
                                        { overview.clear(); overview.requested = true; recordState.clear()
                                            checkType = Section.BOOK; verifyRecords = true }) {
                                        history.value.replace(emptyList())
                                        updateAccount(AccountState.SIGNED_OUT)
                                    }
                                } else {
                                    androidx.compose.animation.AnimatedVisibility(visible=searching || !hideBar,
                                        enter=androidx.compose.animation.expandVertically(expandFrom=Alignment.Top)+fadeIn(),
                                        exit=androidx.compose.animation.shrinkVertically(shrinkTowards=Alignment.Top)+fadeOut()) {
                                    FindBar(searching, terms, { terms = it }, focusOnEntry, { focusOnEntry = false },
                                        { if (searching) exitSearch() else { searching = true; focusOnEntry = true } },
                                        { history.value.store(terms) },{ landing.editing=true })
                                    }
                                    if (!searching && landing.editing) FilterSheet(landing.kind,
                                        if (landing.mode==Mode.EXPLORE) landing.options else Facets(),
                                        { landing.editing=false }) { landing.editing=false;landing.begin(it) }
                                    if (!searching) LaunchedEffect(sections) {
                                        sections.scrollToPage(section.ordinal)
                                        snapshotFlow { sections.currentPage }.collect { section = Section.entries[it] }
                                    }
                                    if (!searching) Segments(Section.entries.map { it.title }, sections.currentPage,
                                        Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { i ->
                                        if (section.ordinal != i) {
                                            view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
                                            scope.launch { sections.animateScrollToPage(i) }
                                        }
                                    }
                                    val pick: (Title) -> Unit = { row ->
                                        if (searching) history.value.store(terms)
                                        focus.clearFocus()
                                        selected = row
                                    }
                                    if (searching) {
                                        if (session == null) HistoryList(history.value) {
                                            terms = it
                                            focus.clearFocus()
                                            history.value.store(it)
                                        } else SearchResults(session,pick,overview,cover,
                                            account==AccountState.ACTIVE,open,{updateAccount(AccountState.ACTIVE)},
                                            { item,mark -> overview.saved(item,mark);recordState.clear() },
                                            { label,target -> searchFilter=target;terms=label;history.value.store(label) }
                                        ) { searchFilter = it }
                                    } else HorizontalPager(sections, Modifier.fillMaxSize(), verticalAlignment = Alignment.Top) { index ->
                                        val type = Section.entries[index]
                                        val channels = remember(type) { type.channels }
                                        val lane = lanes[index].intValue
                                        Column {
                                            val discovery=model.discovery[index]
                                            val changeLane:(Int)->Unit = { n ->
                                                if (n != lane) {
                                                    grids[index].requestScrollToItem(0)
                                                    lanes[index].intValue=n
                                                }
                                            }
                                            if (discovery.mode!=Mode.HOME) DiscoveryBar(discovery,channels,lane,changeLane)
                                            when (discovery.mode) {
                                                Mode.HOME -> Browse(ListKey(type,lane), grids[index], cache, model.offsets, open, pick, cover, overview,
                                                    if (lane == 0) slides[index] else null,discovery,changeLane,page==null && selected==null && !sections.isScrollInProgress && sections.settledPage==index)
                                                Mode.EXPLORE -> ExploreGrid(discovery,overview,pick,cover)
                                                Mode.YEAR -> YearBoard(discovery,model.boards,pick) { title ->
                                                    searchFilter=index+1
                                                    searching=true
                                                    focusOnEntry=false
                                                    terms=title
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (verifyRecords && page == null && selected == null && tab == 1 && library == null) {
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
                    if (showing.verify && state == AccountState.ACTIVE && tab == 1 && library == null) {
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
    key: ListKey, grid: LazyGridState, cache: MutableMap<ListKey, List<Title>>, offsets:MutableMap<ListKey,Int>,
    open: (Page) -> Unit, select: (Title) -> Unit, cover: @Composable (Title, Modifier) -> Unit, overview: Overview, slides: PagerState?,
    discovery:Discovery,changeLane:(Int)->Unit,active:Boolean
) {
    val section = key.section
    var refresh by remember(key) { mutableIntStateOf(0) }
    var feed by remember(key) {
        mutableStateOf(Feed(cache[key].orEmpty(), loading = true))
    }
    fun reload() {
        discovery.lastAttempt=null
        refresh++
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val lane = remember(key) { section.channels[key.lane] }
    val heading = when (lane.sort) {
        SortOrder.HIGH -> if (section == Section.TV) "热门剧集 · 8 分以上" else "Top250 · 8 分以上"
        SortOrder.NEW -> "热门剧集 · 按年份"
        else -> lane.title
    }
    val target = if (key.lane == 0) section.browse else lane.link
    var paging by remember(key) { mutableStateOf(false) }
    var end by remember(key) { mutableStateOf(offsets[key] == 250) }
    var pageError by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key, refresh) {
        if (refresh == 0 && feed.titles.isNotEmpty()) {
            feed = feed.copy(loading = false)
            return@LaunchedEffect
        }
        feed = feed.copy(loading = true, error = null)
        if (key.lane == 0 && refresh == 0) {
            val disk = ShelfCache.read(context,section)
            if (disk.isNotEmpty()) {
                cache[key] = disk
                feed = feed.copy(titles = disk)
            }
        }
        try {
            val rows = when {
                key.lane == 0 -> Catalog.landing(section)
                else -> Catalog.channel(section,lane,0) { offsets[key] = it }
            }
            if (rows.isNotEmpty()) {
                cache[key] = rows
            }
            feed = if (rows.isEmpty()) feed.copy(loading = false, error = "当前栏目暂无内容") else Feed(rows)
            end = rows.isEmpty()
            pageError = false
            if (key.lane == 0 && rows.isNotEmpty()) ShelfCache.put(context,section,rows)
        } catch (cancel: CancellationException) { throw cancel }
          catch (e: Exception) { feed = feed.copy(loading = false, error = e.readMessage()) }
    }
    LaunchedEffect(key,paging) {
        if (!paging) return@LaunchedEffect
        try {
            val before = feed.titles
            val offset = offsets[key] ?: before.size
            val page = Catalog.channel(section,lane,offset) { offsets[key] = it }
            val combined = (before + page).distinctBy { it.id }.take(250)
            end = combined.size == before.size || offsets[key] == 250
            if (end) offsets[key] = 250
            cache[key] = combined
            feed = Feed(combined)
        } catch (cancel: CancellationException) { throw cancel }
          catch (_: Exception) { pageError = true }
        finally { paging = false }
    }
    val featured = remember(key,feed.titles) { if (key.lane==0) showcase(section,feed.titles) else emptyList() }
    val entries = remember(feed.titles, key) {
        if (key.lane != 0) lane.arrange(feed.titles) else feed.titles.filterNot { it in featured }
    }
    PullToRefreshBox(isRefreshing = feed.loading && refresh > 0, onRefresh = { if (!feed.loading && !paging) reload() },
        modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(columns = GridCells.Fixed(3), state = grid,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Keep the first grid key stable while the network request completes. Inserting
            // a new key above the visible heading makes LazyGrid scroll past the banner.
            if (slides != null) item(key = "精选", span = { GridItemSpan(maxLineSpan) }) {
                when {
                    featured.isNotEmpty() && section==Section.BOOK -> BookShowcase(featured,select)
                    featured.isNotEmpty() -> Featured(featured,slides,discovery,active && !feed.loading && feed.error==null,refresh,select)
                    feed.loading -> Box(Modifier.fillMaxWidth().height(heroHeight(section==Section.BOOK))
                        .clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center) { LoadingIndicator() }
                    else -> Spacer(Modifier.height(1.dp))
                }
            }
            item(key = "栏目", span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    DiscoveryBar(discovery,section.channels,key.lane,changeLane)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (key.lane==0) when(section) {
                            Section.BOOK -> "新书上架"
                            Section.MOVIE -> "热映电影"
                            Section.TV -> "热播剧集"
                        } else heading, Modifier.weight(1f),style=MaterialTheme.typography.titleLarge,maxLines=1,overflow=TextOverflow.Ellipsis)
                        IconButton(enabled = !feed.loading && !paging, onClick = ::reload) { Icon(Icons.Rounded.Refresh, "刷新") }
                        IconButton(onClick = { open(Page(heading, target)) }) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, "栏目原页")
                        }
                    }
                    feed.error?.let { message ->
                        Text(message)
                        TextButton(onClick = ::reload) { Text("重试") }
                    }
                }
            }
            items(entries, key = { it.id }) { row ->
                PosterTile(row,overview,select,cover)
            }
            if (key.lane != 0 && entries.isEmpty() && feed.titles.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Text("当前没有符合条件的条目")
            }
            if (lane.ranked && !end && !feed.loading && feed.error == null && feed.titles.size < 250) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    if (paging) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else TextButton(onClick = { pageError = false; paging = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (pageError) "加载失败，重试" else "加载更多")
                    }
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
    val viewContext=androidx.compose.ui.platform.LocalContext.current.applicationContext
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
            Text("$appName  0.27.0", Modifier.padding(bottom = 24.dp), style = MaterialTheme.typography.labelMedium,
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
                val manager = CookieManager.getInstance()
                // Finish logout even if the user has navigated away during disk I/O.
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main.immediate).launch {
                    try {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { manager.flush() }
                    } catch (_:RuntimeException) {
                        android.widget.Toast.makeText(viewContext,"清除状态未能写入磁盘，请重启核对",android.widget.Toast.LENGTH_LONG).show()
                    } finally {
                        clearing = false
                        onCleared()
                    }
                }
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
