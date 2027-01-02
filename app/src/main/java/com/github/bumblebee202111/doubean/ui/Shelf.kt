package com.github.bumblebee202111.doubean.ui

import androidx.compose.ui.res.stringResource
import com.github.bumblebee202111.doubean.R
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.core.*
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.LocalActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.pager.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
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
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first

internal class ShelfModel : androidx.lifecycle.ViewModel() {
    private val sceneGate = SceneGate()
    val discovery = Section.entries.map { Discovery(it,sceneGate) }
    val boards = mutableStateMapOf<Int,List<AnnualList>>()
    val parents = mutableStateListOf<Title>()
    var selected by mutableStateOf<Title?>(null)
    // Keep the entry intent across rotation. A normal open always starts on details.
    var commentsEntry by mutableStateOf<String?>(null)
        private set

    fun openRoot(row: Title, viaScore: Boolean = false) {
        if (selected != null) return
        commentsEntry = if (viaScore) row.page else null
        selected = row
    }

    fun leaveShortcut() { commentsEntry = null }

    var session: SearchSession? = null
    // Briefly hold public metadata across rotation while a reader is on short comments.
    val staged = PreviewCache<Pair<Section,String>,Details>(2,60_000L)
    val details = PreviewCache<String, Details>(12, 5 * 60_000L)
    var account by mutableStateOf(AccountState.UNKNOWN)
    var accountHintReady by mutableStateOf(false)
    val reading = CommentSessions()
    val firstPages = PreviewCache<Pair<String,Boolean>,CommentPage>(6,90_000)
    val overview = Overview()
    // Tied to this verified in-memory identity, never to saved state or the startup hint.
    val recordState = mutableStateMapOf<Section, String>()
    var profileIssue by mutableStateOf<String?>(null)
    var sessionVerified by mutableStateOf(false)
    val feeds = ShelfFeeds()
    override fun onCleared() {
        overview.clear()
        super.onCleared()
    }
}

internal val LocalTransition = staticCompositionLocalOf<@Composable (String,Modifier)->Modifier> { { _,m -> m } }

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Shelf(model:ShelfModel, dynamic: Boolean, palette: (Boolean) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var searchFilter by rememberSaveable { mutableIntStateOf(0) }
    var focusOnEntry by remember { mutableStateOf(false) }
    val parents = model.parents
    var terms by rememberSaveable { mutableStateOf("") }
    var selected by model::selected
    SideEffect { model.reading.leaveUnless(model.selected?.page) }
    var library by rememberSaveable { mutableStateOf<Section?>(null) }
    var status by rememberSaveable { mutableStateOf("collect") }
    val details = model.details
    var page by remember { mutableStateOf<Page?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("account_state", 0) }
    var account by model::account
    var accountHintReady by model::accountHintReady
    LaunchedEffect(prefs) {
        if (accountHintReady) return@LaunchedEffect
        val hint = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            if (prefs.getBoolean("verified", false)) AccountState.ACTIVE else AccountState.UNKNOWN
        }
        // A completed sign-in or logout takes precedence over the startup hint.
        if (account == AccountState.UNKNOWN) account = hint
        accountHintReady = true
    }
    val recordState = model.recordState
    val overview = model.overview
    var verifyRecords by remember { mutableStateOf(false) }
    var profileOnly by remember { mutableStateOf(false) }
    var profileIssue by model::profileIssue
    var sessionVerified by model::sessionVerified
    val updateAccount: (AccountState) -> Unit = { state ->
        if (state != AccountState.UNKNOWN) {
            account = state
            sessionVerified = state == AccountState.ACTIVE
            if (!sessionVerified) {
                verifyRecords = false
                profileIssue = null
                recordState.clear()
                overview.clear()
            }
            prefs.edit().putBoolean("verified", state == AccountState.ACTIVE).apply()
        }
    }
    fun beforeIdentity(next: String) {
        val previous = overview.profile?.owner
        if (previous == next) return
        sessionVerified = false
        recordState.clear()
        profileIssue = null
        if (previous != null && previous.startsWith("uid:") != next.startsWith("uid:")) {
            // A desktop alias and a mobile ID are not evidence of the same person.
            for (kind in overview.shelves.keys) recordState[kind] = "请单独读取"
        }
    }
    fun recordResult(type: Section, issue: SessionProblem?) {
        if (issue == null) updateAccount(AccountState.ACTIVE)
        if (issue?.code in setOf("login","destination","site")) {
            // One subdomain asking for login is not proof the entire session ended.
            sessionVerified = false
            profileIssue = null
            overview.clear()
            overview.requested = true
            recordState.clear()
        }
        recordState[type] = when (issue?.code) {
            null -> "已读取"
            "login" -> "需要登录"
            "site" -> "需要验证"
            "destination" -> "请核对账号"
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
            verifyRecords = false
            profileOnly = false
        } else if (account == AccountState.ACTIVE && !overview.requested && !verifyRecords) {
            checkType = Section.BOOK
            verifyRecords = true
        }
    }
    val view = LocalView.current
    val open: (Page) -> Unit = { next ->
        if (WebPolicy.parse(next.url) != null) {
            verifyRecords = false
            // A user can change accounts on a first-party page.
            profileIssue = null
            sessionVerified = false
            recordState.clear()
            overview.clear()
            page = next
        }
    }
    val history = remember { lazy { SearchHistory(context.applicationContext) } }
    val lanes = Section.entries.map { rememberSaveable { mutableIntStateOf(0) } }
    // Use the restored pager as the only source of truth, even on the first frame.
    val sections = rememberPagerState { Section.entries.size }
    val section = Section.entries[sections.currentPage]
    val slides = Section.entries.map { kind ->
        val feed = model.feeds.page(ListKey(kind))
        rememberPagerState { feed.featured.size }
    }
    val scope = rememberCoroutineScope()
    // Keep a separate saveable position for every subchannel as well as the main tabs.
    val positions = Section.entries.map { kind ->
        remember(kind) { kind.channels }.map { rememberLazyGridState() }
    }
    val grids = positions.mapIndexed { i, states -> states[lanes[i].intValue] }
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
    if (searching && selected==null && page==null && session!=null) key(session) { session.Load() }
    val focus = LocalFocusManager.current
    fun exitSearch() {
        focus.clearFocus()
        searching = false
        searchFilter = 0
        focusOnEntry = false
        terms = ""

    }
    val homeBack = remember { Animatable(0f) }
    val canGoBack = page == null && selected == null && (searching || tab != 0 || landing.mode!=Mode.HOME)
    val destination = if (canGoBack) listOf(searching, tab, library, landing.mode, section) else null
    val currentRoute by rememberUpdatedState(destination)
    val navigateBack by rememberUpdatedState<() -> Unit> {
        when {
            searching -> exitSearch()
            library != null -> library = null
            tab==0 -> landing.mode=Mode.HOME
            else -> { verifyRecords = false; tab = 0 }
        }
    }
    PredictiveBackHandler(enabled=canGoBack) { events ->
        val start = currentRoute
        try {
            events.collect { homeBack.snapTo(it.progress.coerceIn(0f,1f)) }
            if (start!=null && start==currentRoute) navigateBack()
        } finally {
            if (homeBack.value!=0f) scope.launch(start=kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                homeBack.animateTo(0f,spring(.9f,600f))
            }
        }
    }
    val returning by remember { derivedStateOf { homeBack.value>0f } }
    Surface(Modifier.fillMaxSize().motionRate(returning).graphicsLayer {
        scaleX=1f-.04f*homeBack.value
        scaleY=scaleX
    }) {
        SharedTransitionLayout {
            val shared = this
            // Critical damping keeps the artwork inside its target even on a fast back reversal.
            val posterMotion = remember {
                BoundsTransform { _, _ -> spring(dampingRatio = 1f, stiffness = 520f) }
            }
            val seek = remember { SeekableTransitionState(selected) }
            val transition = rememberTransition(seek,label="海报与详情")
            LaunchedEffect(selected) {
                if (seek.currentState != selected || seek.targetState != selected) seek.animateTo(selected)
            }
            transition.AnimatedContent(
                modifier=Modifier.motionRate(transition.isRunning || shared.isTransitionActive),
                transitionSpec = { fadeIn() togetherWith fadeOut() }) { item ->
                val animation = this
                val transform: @Composable (String, Modifier) -> Modifier = { id, m ->
                    with(shared) { m.sharedElement(rememberSharedContentState(id), animation, boundsTransform = posterMotion) }
                }
                val cover: @Composable (Title, Modifier) -> Unit = { row, m -> Poster(row,transform(row.page,m)) }
                CompositionLocalProvider(LocalTransition provides transform) {
                    if (item != null) {
                        DetailsScreen(item, details, model.staged, model.firstPages, page == null && selected == item,
                            account == AccountState.ACTIVE, { updateAccount(AccountState.ACTIVE) },
                            { overview.saved(item,it); recordState.clear() },
                            { next ->
                                if (selected == item && item.page != next.page) {
                                    // Returning from a related edition restores the detail page, not a new shortcut.
                                    model.leaveShortcut()
                                    if (parents.size >= 12) parents.removeAt(0)
                                    parents.add(item)
                                    selected = next
                                }
                            }, open, back = {
                                // Ignore a delayed callback from an outgoing detail or a covered page.
                                if (page == null && selected == item)
                                    selected = if (parents.isEmpty()) null else parents.removeAt(parents.lastIndex)
                            }, cover = cover, overview = overview, reading = model.reading,
                                directComments = model.commentsEntry == item.page, seek = { progress ->
                                if (progress == null) {
                                    scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                                        if (selected == item) seek.animateTo(item)
                                    }
                                } else if (page == null && selected == item && seek.currentState == item) {
                                    seek.seekTo(progress.coerceIn(0f,.999f),parents.lastOrNull())
                                }
                            })
                    } else {
                        NavigationFrame(tab, searching, { index ->
                            focus.clearFocus()
                            verifyRecords = false
                            library = null
                            tab = index
                        }) {
                            val currentShelf = library
                            if (tab == 1 && currentShelf != null) {
                                val recordKey = currentShelf to status
                                val personal = overview.personal.getOrPut(recordKey) { PersonalState() }
                                fun currentReader() = page == null && selected == null && tab == 1 &&
                                    recordKey == (library to status) && overview.personal[recordKey] === personal
                                PersonalShelf(personal,overview,cover,currentShelf, status, { status = it }, { library = null }, open,
                                    { model.openRoot(it) }, page == null && selected == null, identityCheck = verify@{
                                        if (!currentReader()) return@verify
                                        recordState.clear()
                                        sessionVerified = false
                                        profileIssue = null
                                        overview.clear()
                                        overview.personal[recordKey] = personal
                                    }) checked@{ result, issue ->
                                    if (!currentReader()) return@checked
                                    result?.let {
                                        beforeIdentity(it.owner)
                                        overview.accept(currentShelf, it)
                                    }
                                    recordResult(currentShelf,issue)
                                    // Keep the completed reader even if anonymous data or a sign-in
                                    // failure invalidated older sessions. Never restart it in a loop.
                                    if (issue?.code in setOf("login","destination","site")) {
                                        personal.records.value = emptyList()
                                        personal.owner.value = ""
                                        personal.next.intValue = 0
                                    }
                                    if (page == null && selected == null && recordKey == (library to status)) {
                                        overview.personal[recordKey] = personal
                                    }
                                }
                            } else if (tab == 1) {
                                if (!accountHintReady && account == AccountState.UNKNOWN) {
                                    Box(Modifier.fillMaxSize().padding(20.dp)) { ReadingPlaceholder() }
                                } else AccountPanel(account, sessionVerified, recordState, verifyRecords, open,
                                    { type, code -> status = code; library = type }, overview,
                                    { model.openRoot(it) }, cover, dynamic, palette,
                                    profileIssue, { justProfile ->
                                        if (!justProfile) {
                                            overview.clear()
                                            sessionVerified = false
                                            recordState.clear()
                                        }
                                        profileOnly = justProfile
                                        profileIssue = null
                                        checkType = Section.BOOK
                                        verifyRecords = true
                                    }) {
                                    history.value.replace(emptyList())
                                    updateAccount(AccountState.SIGNED_OUT)
                                }
                            } else {
                                androidx.compose.animation.AnimatedVisibility(visible=searching || !hideBar,
                                    enter=androidx.compose.animation.expandVertically(expandFrom=Alignment.Top)+fadeIn(),
                                    exit=androidx.compose.animation.shrinkVertically(shrinkTowards=Alignment.Top)+fadeOut()) {
                                FindBar(searching, terms, { terms = it }, focusOnEntry, { focusOnEntry = false },
                                    { if (searching) exitSearch() else { searching = true; focusOnEntry = true } },
                                    { history.value.store(terms) },{
                                        // Resolve against the pager at the tap, including the last frame of a swipe.
                                        model.discovery[sections.currentPage].editing = true
                                    })
                                }
                                if (!searching && landing.editing) FilterSheet(landing.kind,
                                    if (landing.mode==Mode.EXPLORE) landing.options else Facets(),
                                    { landing.editing=false }) { landing.editing=false;landing.begin(it) }
                                if (!searching) Segments(Section.entries.map { it.title }, sections.currentPage,
                                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { i ->
                                    if (sections.currentPage != i) {
                                        view.feedback(Feedback.Selection)
                                        scope.launch { sections.animateScrollToPage(i) }
                                    }
                                }
                                val pick: (Title) -> Unit = { row ->
                                    if (searching) history.value.store(terms)
                                    focus.clearFocus()
                                    model.openRoot(row)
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
                                } else HorizontalPager(sections, Modifier.fillMaxSize().motionRate(sections.isScrollInProgress), verticalAlignment = Alignment.Top) { index ->
                                    val type = Section.entries[index]
                                    val channels = remember(type) { type.channels }
                                    val lane = lanes[index].intValue
                                    Column {
                                        val discovery=model.discovery[index]
                                        val changeLane:(Int)->Unit = { n ->
                                            if (n != lane) {
                                                lanes[index].intValue=n
                                            }
                                        }
                                        if (discovery.mode!=Mode.HOME) DiscoveryBar(discovery,channels,lane,changeLane)
                                        val openComments: (Title) -> Unit = { row ->
                                            if (page == null && tab == 0 && !searching && sections.currentPage == index) {
                                                focus.clearFocus()
                                                model.openRoot(row, viaScore = true)
                                            }
                                        }
                                        CompositionLocalProvider(LocalScoreTap provides openComments) {
                                            when (discovery.mode) {
                                                Mode.HOME -> Browse(ListKey(type,lane), grids[index], model.feeds, open, pick, cover, overview,
                                                    if (lane == 0) slides[index] else null, discovery, changeLane,
                                                    active = page == null && selected == null && tab == 0 &&
                                                        !searching && sections.settledPage == index,
                                                    pagerIdle = !sections.isScrollInProgress)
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
            // Let the first tab frame draw and avoid creating a WebView on a quick round trip.
            var ready by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                delay(180)
                ready = true
            }
            if (ready) key(checking,profileOnly) {
                val justProfile = profileOnly
                val avatarAtStart = remember { overview.avatarRefresh }
                fun stillHere() = verifyRecords && checking == checkType && tab == 1 &&
                    page == null && selected == null && library == null && justProfile == profileOnly
                ShelfReader(checking, "collect", 0, false, summary = true, profileOnly=justProfile,
                    onProfile={ identity ->
                        if (stillHere()) {
                            beforeIdentity(identity.owner)
                            overview.identify(identity)
                            profileIssue = null
                        }
                    }) { result, issue ->
                    if (!stillHere()) return@ShelfReader
                    if (justProfile) {
                        if (issue?.code in setOf("login","destination","site")) recordResult(checking,issue)
                        if (issue == null) {
                            updateAccount(AccountState.ACTIVE)
                            // identify() already invalidates the old image on URL or owner change.
                            if (overview.avatarRefresh == avatarAtStart) overview.retryAvatar()
                        }
                        profileIssue = when (issue?.code) {
                            "denied","limited" -> "资料访问受限，稍后再试"
                            "login","site","destination" -> "请先核验登录"
                            null -> overview.missingNameHint
                            else -> "资料更新失败，稍后再试"
                        }
                        verifyRecords = false
                        profileOnly = false
                        return@ShelfReader
                    }
                    result?.let {
                        beforeIdentity(it.owner)
                        overview.accept(checking,it)
                    }
                    recordResult(checking,issue)
                    if (checking == Section.BOOK && issue == null) {
                        checkType = Section.MOVIE
                    } else {
                        // Only a completed attempt is remembered. A cancelled reader can
                        // be restarted when the user returns or the activity is recreated.
                        overview.requested = true
                        verifyRecords = false
                    }
                }
            }
        }
        page?.let { showing ->
            Surface(Modifier.fillMaxSize()) {
                AccountPage(showing, onState@{ state ->
                    if (page !== showing) return@onState
                    updateAccount(state)
                    if (showing.verify && state == AccountState.ACTIVE && tab == 1 && library == null) {
                        checkType = Section.BOOK
                        verifyRecords = true
                    }
                }, { if (page === showing) page = null })
            }
        }
    }
}

@Composable
internal fun Poster(row: Title, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.clip(MaterialTheme.shapes.medium).background(colors.surfaceContainer),
        contentAlignment = Alignment.Center) {
        Icon(if (row.section == Section.BOOK) Glyph.MenuBook else Glyph.Movie, null,
            modifier = Modifier.size(24.dp), tint = colors.outlineVariant)
        Artwork(row, contentDescription = null,
            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
            unavailable = { failed ->
                Box(Modifier.fillMaxSize().background(colors.surfaceContainer), contentAlignment = Alignment.Center) {
                    Icon(if (failed) Glyph.Info else if (row.section == Section.BOOK) Glyph.MenuBook else Glyph.Movie,
                        if (failed) "封面加载失败" else "暂无封面",
                        modifier = Modifier.size(24.dp), tint = colors.onSurfaceVariant)
                }
            })
    }
}

@Composable
private fun Browse(
    key: ListKey, grid: LazyGridState, feeds: ShelfFeeds,
    open: (Page) -> Unit, select: (Title) -> Unit, cover: @Composable (Title, Modifier) -> Unit, overview: Overview, slides: PagerState?,
    discovery:Discovery,changeLane:(Int)->Unit,active:Boolean,pagerIdle:Boolean
) {
    val section = key.section
    var refresh by remember(key) { mutableIntStateOf(0) }
    val feed = remember(feeds,key) { feeds.page(key) }
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val lifecycle = (LocalActivity.current as LifecycleOwner).lifecycle
    val phase by lifecycle.currentStateFlow.collectAsState()
    // A vertical fling can briefly start a nested pager scroll without changing the
    // settled page. Gate new requests on idle, but only cancel when the owner leaves.
    val visible = active && phase == Lifecycle.State.RESUMED
    val canBegin by rememberUpdatedState(pagerIdle)
    var handled by remember(key) { mutableIntStateOf(0) }
    var manualRefresh by remember(key) { mutableStateOf(false) }
    fun reload() {
        if (!visible || feed.supplementing || feed.loading || feed.paging || refresh != handled) return
        discovery.lastAttempt = null
        refresh++
    }
    val lane = remember(key) { section.channels[key.lane] }
    val heading = when (lane.sort) {
        SortOrder.HIGH -> if (section == Section.TV) "热门剧集 · 8 分以上" else "Top250 · 8 分以上"
        SortOrder.NEW -> "热门剧集 · 按年份"
        else -> lane.title
    }
    val target = if (key.lane == 0) section.browse else lane.link
    val paging = feed.paging
    val headers = if (slides == null) 1 else 2
    var request by remember(key) { mutableIntStateOf(0) }
    var consumed by remember(key) { mutableIntStateOf(0) }
    LaunchedEffect(key,visible,refresh) {
        if (!visible) return@LaunchedEffect
        snapshotFlow { canBegin }.first { it }
        val manual = refresh != handled
        handled = refresh
        manualRefresh = manual
        feeds.refresh(context,key,manual,{ grid.firstVisibleItemIndex >= headers }) { message ->
            android.widget.Toast.makeText(context,message,android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val featured = feed.featured
    val stream = feed.stream
    val first = remember(feed.titles, featured, key) {
        if (key.lane != 0) lane.arrange(feed.titles) else {
            val shown = featured.mapTo(hashSetOf()) { it.id }
            feed.titles.filterNot { it.id in shown }
        }
    }
    val size = stream?.cards?.size ?: first.size
    val firstCount = remember(feed,lane) {
        derivedStateOf {
            if (key.lane != 0) lane.arrange(feed.titles).size
            else feed.titles.count { row -> feed.featured.none { it.id == row.id } }
        }
    }
    // Only near-tail transitions restart the read. Scrolling must never cancel an in-flight page.
    LaunchedEffect(key,visible,grid,refresh) {
        if (!visible) return@LaunchedEffect
        snapshotFlow {
            val count = feed.stream?.cards?.size ?: firstCount.value
            val last = grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            when {
                !canBegin || feed.loading || feed.supplementing || feed.paging || refresh != handled -> null
                request != consumed -> Pair(request, true)
                feed.tail == Tail.READY && (feed.error == null || feed.resumePaging) &&
                    grid.layoutInfo.totalItemsCount == headers + count + 1 && nearTail(last,headers,count) ->
                    Pair(feed.offset,false)
                else -> null
            }
        }.collect { trigger ->
            if (trigger != null) {
                if (trigger.second) consumed = trigger.first
                feeds.append(key,trigger.second)
            }
        }
    }
    LaunchedEffect(stream,visible,grid) {
        if (stream == null) return@LaunchedEffect
        if (!visible) {
            // Keep only the local return window when leaving a long shelf.
            val at = (grid.firstVisibleItemIndex-headers).coerceAtLeast(0)
            stream.keepNear(at,at+12)
            return@LaunchedEffect
        }
        snapshotFlow { grid.firstVisibleItemIndex / 9 }.collectLatest { band ->
            val start = (band*9-headers).coerceAtLeast(0)
            stream.keepNear(start,start+30)
        }
    }
    val moving = remember(grid) { derivedStateOf { grid.isScrollInProgress } }
    val pull = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    val canPull by rememberUpdatedState(visible && !feed.supplementing && !feed.loading && !paging)
    val view = LocalView.current
    LaunchedEffect(pull, view) {
        var ticked = false
        snapshotFlow { pull.distanceFraction to pull.isAnimating }.collect { (distance, animating) ->
            if (distance <= 0f) ticked = false
            if (distance >= 1f && !ticked) {
                ticked = true
                if (!animating && canPull) view.feedback(Feedback.Threshold)
            }
        }
    }
    CompositionLocalProvider(LocalImageRetry provides refresh, LocalFeedMovement provides moving) {
        PullToRefreshBox(state = pull, isRefreshing = feed.loading && refresh > 0 && manualRefresh, onRefresh = ::reload,
            modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(columns = GridCells.Fixed(3), state = grid,
            modifier = Modifier.motionRate(active && (moving.value || pull.isAnimating)),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = capsuleClearance() + 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Keep the first grid key stable while the network request completes. Inserting
            // a new key above the visible heading makes LazyGrid scroll past the banner.
            if (slides != null) item(key = "精选", span = { GridItemSpan(maxLineSpan) }) {
                when {
                    featured.isNotEmpty() && section==Section.BOOK -> BookShowcase(featured,select)
                    featured.isNotEmpty() -> Featured(featured,slides,discovery,visible && pagerIdle && !moving.value && !feed.loading && feed.error==null,refresh,select)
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
                        IconButton(enabled = !feed.supplementing && !feed.loading && !paging, onClick = ::reload) { Icon(Glyph.Refresh, "刷新") }
                        IconButton(onClick = { open(Page(heading, target)) }) {
                            Icon(Glyph.OpenInNew, "栏目原页")
                        }
                    }
                    if (feed.updatePending) Text("当前列表已保留，下拉刷新查看更新",
                        style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary)
                    if (stream?.trimmed == true) Text("较早的内容已释放，下拉刷新可从头查看",
                        style=MaterialTheme.typography.bodySmall)
                    feed.error?.let { message ->
                        Text(if (feed.titles.isEmpty()) message else "正在使用缓存 · $message")
                        TextButton(onClick = ::reload) { Text("重试") }
                    }
                }
            }
            items(count=size, key={ i -> stream?.cards?.get(i)?.id ?: first[i].id },
                contentType={ "poster" }) { i ->
                val row = if (stream != null) stream.cards[i].row else first[i]
                if (row != null) PosterTile(row,overview,select,cover)
                else Column {
                    Spacer(Modifier.fillMaxWidth().aspectRatio(.68f)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh,RoundedCornerShape(12.dp)))
                    Spacer(Modifier.height(48.dp))
                }
            }
            if (feed.titles.isNotEmpty()) item(key="翻页状态",span={ GridItemSpan(maxLineSpan) }) {
                Column(Modifier.fillMaxWidth().padding(vertical=8.dp),
                    horizontalAlignment=Alignment.CenterHorizontally,
                    verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    val muted = MaterialTheme.colorScheme.onSurfaceVariant
                    if (size == 0 && feed.tail != Tail.READY)
                        Text("当前没有符合条件的条目",color=muted)
                    when {
                        paging -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        feed.loading -> Unit
                        feed.tail == Tail.END -> {
                            Text("已看完本栏目",style=MaterialTheme.typography.bodyMedium,color=muted)
                            // Explicit navigation only. Don't silently merge another source into this list.
                            val nextLane = when (lane.shelf) {
                                "book_latest", "movie_soon" -> 1
                                "tv_japanese", "tv_korean" -> 0
                                else -> null
                            }
                            if (nextLane != null) TextButton(onClick={ changeLane(nextLane) },enabled=visible) {
                                Text("转到" + section.channels[nextLane].title)
                            }
                        }
                        feed.tail == Tail.STALLED -> Text("来源未返回新内容，已暂停加载",color=muted)
                        feed.tail == Tail.RESTORE -> TextButton(onClick=::reload,enabled=visible) {
                            Text("刷新首批内容后继续")
                        }
                        feed.pageError || feed.tail == Tail.FILTERED || feed.tail == Tail.MANUAL ||
                            (feed.error != null && !feed.resumePaging) -> {
                            feed.pageMessage?.let { Text(it,color=muted,style=MaterialTheme.typography.bodySmall) }
                            TextButton(onClick={ if (request == consumed) request++ },
                                enabled=visible && !feed.supplementing && request==consumed) {
                                Text(when (feed.tail) {
                                    Tail.LIMITED -> "稍后重试"
                                    Tail.RETRY -> "下一页加载失败，重试"
                                    Tail.FILTERED -> "继续查找"
                                    else -> "继续浏览"
                                })
                            }
                        }
                        else -> Unit
                    }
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
                         dynamic: Boolean, palette: (Boolean) -> Unit, profileIssue: String?,
                         refresh: (Boolean) -> Unit, onCleared: () -> Unit) {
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
    val accountScroll = rememberScrollState()
    Column(Modifier.fillMaxSize().motionRate(accountScroll.isScrollInProgress).verticalScroll(accountScroll)
        .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = capsuleClearance() + 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("我的", Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
            IconButton(onClick = { settings = true }) { Icon(Glyph.Settings, "设置") }
        }
        val profile = overview.profile.takeIf { active && !clearing }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            ProfileIcon(profile,overview)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (active) profile?.name.orEmpty().ifBlank {
                    if (checking) "正在读取资料…" else "豆瓣账号"
                } else "登录豆瓣",
                    maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.headlineSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (active && sessionVerified && profile!=null) Icon(Glyph.Verified, "本次已验证", Modifier.size(19.dp).padding(end = 3.dp), tint = colors.primary)
                    Text(when {
                        clearing -> "正在退出…"
                        profile!=null -> "豆瓣 ID  "+profile.displayId
                        checking -> "正在核对账号"
                        active -> "暂未取得个人资料"
                        else -> "登录后查看片单、书架和个人评分"
                    }, maxLines=2, overflow=TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                if (active && !checking && !clearing && (profile==null || profile.name.isBlank() || profile.avatar==null || overview.failedAvatar==profile.avatar || profileIssue!=null)) {
                    profileIssue?.let { Text(it, style=MaterialTheme.typography.bodySmall,color=colors.error) }
                    TextButton(onClick={ refresh(true) }) { Text("重新读取资料") }
                }
            }
            if (active) {
                if (checking) LoadingIndicator(Modifier.size(36.dp))
                else IconButton(enabled = enabled, onClick = { refresh(false) }) { Icon(Glyph.Refresh, "刷新收藏", tint = colors.primary) }
            }
        }
        if (active && recordState.values.any { it in setOf("需要登录","需要验证","请核对账号") }) {
            FilledTonalButton(enabled = enabled, onClick = check) { Text("检查登录") }
        }
        if (!active) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(enabled = enabled, onClick = login, modifier = Modifier.weight(1f)) { Text("去登录") }
            FilledTonalButton(enabled = enabled, onClick = check, modifier = Modifier.weight(1f)) { Text("检查登录") }
        }
        LibraryCards(overview, recordState, !clearing, show, select, cover)
        TextButton(enabled = !clearing, onClick = { open(Page("我的豆列","https://www.douban.com/mine/doulists")) }) {
            Icon(Glyph.OpenInNew, null, Modifier.size(18.dp))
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
            if (active) TextButton(enabled=enabled,onClick={settings=false; refresh(true)}) { Text("刷新账号资料") }
            TextButton(enabled = enabled, onClick = { settings = false; check() }) { Text("检查登录") }
            TextButton(enabled = enabled, onClick = { settings = false; login() }) { Text(if (active) "重新登录" else "登录豆瓣") }
            TextButton(enabled = enabled, onClick = { settings = false; confirm = true }) {
                Text("清除本机登录状态", color = colors.error)
            }
            HorizontalDivider()
            TextButton(enabled = enabled && !clearingImages, onClick = {
                clearingImages = true
                cacheMessage = ""
                scope.launch {
                    try {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            val loader = coil3.SingletonImageLoader.get(context)
                            loader.memoryCache?.clear()
                            loader.diskCache?.clear()
                        }
                        overview.evictAvatar()
                        clearPosterAccents()
                        cacheMessage = "图片缓存已清除，登录状态已保留"
                    } catch (cancel: CancellationException) { throw cancel }
                      catch (_: Exception) { cacheMessage = "图片缓存未能完全清除" }
                    finally { clearingImages = false }
                }
            }) { Text(if (clearingImages) "正在清理…" else "清除图片缓存") }
            if (cacheMessage.isNotBlank()) Text(cacheMessage, style = MaterialTheme.typography.bodySmall)
            DisplayInfo()
            AboutLicenses()
            Text("$appName  ${com.github.bumblebee202111.doubean.BuildConfig.VERSION_NAME}", Modifier.padding(bottom = 24.dp), style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant)
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("退出本机账号？") },
        text = { Text(stringResource(R.string.clear_session_message, appName)) },
        confirmButton = { TextButton(onClick = {
            confirm = false
            clearing = true
            onCleared()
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
