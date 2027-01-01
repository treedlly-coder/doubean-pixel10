package com.github.bumblebee202111.doubean.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import android.content.Intent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.LocalActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.github.bumblebee202111.doubean.core.theme.DoubeanTheme
import com.github.bumblebee202111.doubean.data.*
import com.github.bumblebee202111.doubean.feature.login.Page
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// Keep the jump target and the order of leading list slots in one place.
private enum class DetailSlot { Hero, Switch, Score, Mark }

internal enum class SupplementDemand { IDLE, SHORTS, DETAILS }

// Give a reader who is still at the top a brief opportunity to switch to
// comments. The deadline only applies to idleness, never to a short feed.
internal suspend fun awaitSupplement(demand: Flow<SupplementDemand>) {
    withTimeoutOrNull(1_200L) { demand.first { it != SupplementDemand.IDLE } }
    demand.first { it != SupplementDemand.SHORTS }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DetailsScreen(
    subject: Title, details: PreviewCache<String, Details>, staged: PreviewCache<Pair<Section,String>,Details>,
    firstPages: PreviewCache<Pair<String,Boolean>,CommentPage>, visible: Boolean,
    active: Boolean, verified: () -> Unit, saved: (com.github.bumblebee202111.doubean.feature.login.PersonalRating) -> Unit,
    related: (Title) -> Unit,
    open: (Page) -> Unit, back: () -> Unit, cover: @Composable (Title, Modifier) -> Unit, overview:Overview,
    reading:CommentSessions, directComments: Boolean = false, seek:suspend (Float?)->Unit
) {
    val lifecycle = (LocalActivity.current as LifecycleOwner).lifecycle
    val phase by lifecycle.currentStateFlow.collectAsState()
    val foreground = visible && phase == Lifecycle.State.RESUMED
    var zoom by remember(subject) { mutableStateOf(false) }
    val filters = remember(subject) {
        reading.existing(subject) ?: CommentFilters(subject, details[subject.page], firstPages, directComments)
    }
    // An outgoing shared-element transition can still compose its old screen.
    SideEffect { if (visible) reading.retain(filters) }
    var review by filters::article
    var result by filters::result
    var finished by filters::finished
    var supplementQueued by remember(subject) { mutableStateOf(false) }
    var problem by filters::detailProblem
    var retry by remember { mutableIntStateOf(0) }
    fun retryDetails() {
        if (filters.restriction != null || (!finished && problem == null)) return
        problem = null
        finished = false
        retry++
    }
    val list = rememberLazyListState()
    val view = LocalView.current
    val scale = remember { Animatable(1f) }
    val readingBack = remember(review?.id) { Animatable(0f) }
    var edge by remember { mutableFloatStateOf(1f) }
    var imageRetry by remember(subject) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(initialPage = filters.tab, pageCount = { 2 })
    SideEffect { if (visible) filters.tab = pager.settledPage }
    val chartGrowth=remember(subject) { Animatable(0f) }
    var person by remember(subject) { mutableStateOf<PersonRef?>(null) }
    var sheet by remember(subject) { mutableStateOf<Boolean?>(null) }
    var restriction by filters::restriction
    var source by filters::source
    fun stop(part: String, reason: String) {
        staged.remove(subject.section to subject.id)
        source = part
        restriction = reason
    }
    val detailsNeeded = filters.needsDetails(pager.settledPage)
    val commentsWaiting = detailsNeeded && !finished && problem==null && (!supplementQueued || filters.order==2)
    val comments = rememberCommentList(subject, firstPages, restriction, { stop("短评",it) },
        foreground && review==null && pager.settledPage == 1, result, filters, commentsWaiting,
        problem, ::retryDetails, filters::open) {
        open(Page("豆瓣短评", subject.page + "comments/"))
    }
    val canExit by rememberUpdatedState(visible && !zoom && person==null && sheet==null)
    val exit: () -> Unit = exit@{
        if (!canExit) return@exit
        when {
            review != null -> review = null
            // Start immediately so a second back sees the destination even before the midpoint.
            !filters.exitsSubject(pager.targetPage) -> {
                scope.launch(start = CoroutineStart.UNDISPATCHED) { pager.animateScrollToPage(0) }
            }
            else -> back()
        }
    }
    PredictiveBackHandler(enabled = canExit) { events ->
        val reading = review
        val leaving = reading == null && filters.exitsSubject(pager.targetPage)
        try {
            events.collect { event ->
                if (leaving) seek(event.progress)
                else if (reading != null) {
                    edge = if (event.swipeEdge == androidx.activity.BackEventCompat.EDGE_RIGHT) -1f else 1f
                    readingBack.snapTo(event.progress.coerceIn(0f, 1f))
                } else scale.snapTo(1f - event.progress * .055f)
            }
            if (!canExit || reading != review || leaving != (review == null && filters.exitsSubject(pager.targetPage))) {
                if (leaving) seek(null)
            } else exit()
        } catch (cancel: CancellationException) {
            if (leaving) seek(null)
            throw cancel
        } finally {
            if (reading != null && reading == review && readingBack.value != 0f) {
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    readingBack.animateTo(0f, spring(.86f, 500f))
                }
            }
            if (!leaving && scale.value != 1f) scope.launch(start = CoroutineStart.UNDISPATCHED) {
                scale.animateTo(1f, spring())
            }
        }
    }
    LaunchedEffect(subject, retry, foreground, restriction, detailsNeeded) {
        if (!foreground || !detailsNeeded || finished || problem != null) return@LaunchedEffect
        if (restriction != null) {
            problem="$source · $restriction"
            return@LaunchedEffect
        }
        try {
            val detail = DetailsSource.load(subject, staged = staged, beforeSupplement = { primary ->
                val incomplete = primary.description.isBlank() || primary.facts.isEmpty() ||
                    primary.score.isBlank() || primary.distribution.size != 5
                supplementQueued = true
                try {
                    awaitSupplement(snapshotFlow {
                        when {
                            filters.readingShorts || pager.isScrollInProgress ||
                                (pager.settledPage == 1 && filters.order != 2) -> SupplementDemand.SHORTS
                            pager.settledPage == 1 || incomplete || list.canScrollBackward ||
                                sheet != null || person != null -> SupplementDemand.DETAILS
                            else -> SupplementDemand.IDLE
                        }
                    })
                    // A denied comment request may have unblocked the flow just
                    // before recomposition cancels this effect. Do not race it.
                    if (restriction != null || lifecycle.currentState != Lifecycle.State.RESUMED)
                        throw CancellationException("Public reads paused")
                } finally {
                    supplementQueued = false
                }
            }) { result = it }
            if (detail.limit != null || detail.retryAfter > 0L) {
                // A partial success is visible on this screen only. Reopening can try again.
                details.remove(subject.page)
            } else {
                details[subject.page] = detail
            }
            result = detail
            finished = true
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (e: Exception) {
            problem = "条目资料 · " + e.readMessage()
            if (e.accessLimited()) stop("条目资料",e.readMessage())
        }
    }
    val displayed = remember(subject, result?.artwork) {
        val urls = (result?.artwork.orEmpty() + subject.posters).distinct()
        subject.copy(image = urls.firstOrNull(), alternatives = urls.drop(1))
    }
    val tint = remember(displayed.image) { mutableStateOf<Color?>(null) }
    val book=subject.section==Section.BOOK
    val colors=MaterialTheme.colorScheme
    val dark = com.github.bumblebee202111.doubean.core.theme.DoubeanTheme.isDark
    val tone = tint.value?.let { lerp(colors.primaryContainer,it,if (dark) .42f else .68f) }
        ?: colors.primaryContainer
    val background by animateColorAsState(lerp(colors.surface,tone,
        if (book) .12f else if (dark) .22f else .28f),label="封面色")
    val context=LocalContext.current
    val collapseAt=with(androidx.compose.ui.platform.LocalDensity.current) { (if (book) 90.dp else 220.dp).roundToPx() }
    val collapsed by remember(list,collapseAt) {
        derivedStateOf { list.firstVisibleItemIndex>0 || list.firstVisibleItemScrollOffset>collapseAt }
    }
    val current=result
    val paused = restriction ?: current?.limit?.message
    val publicScore = current?.score?.takeIf { it.isNotBlank() } ?: subject.score
    val compactScore = remember(publicScore) {
        publicScore.toDoubleOrNull()?.takeIf { it > 0 && it <= 10 }?.let { "★ %.1f".format(java.util.Locale.ROOT,it) }
    }
    if (visible) person?.let { PersonSheet(it,paused,{stop("人物资料",it)},{person=null}) { row -> person=null;related(row) } }
    if (sheet!=null && current!=null && visible) CompanionSheet(subject,current,sheet==true,paused,
        {stop("关联资料",it)},{sheet=null},related, awaitingDetails = !finished && problem == null, cachedDetails = details)
    fun tab(index:Int) {
        if (index!=pager.targetPage) {
            view.feedback(Feedback.Selection)
            scope.launch { pager.animateScrollToPage(index) }
        }
    }
    var markExpanded by remember(subject) { mutableStateOf(false) }
    var showCopy by remember(subject) { mutableStateOf(false) }
    var toolsVisible by remember(review?.id) { mutableStateOf(true) }
    val rating = if (markExpanded) rememberRatingPanel(subject,active,visible,open,verified,saved,tint,overview,
        collapse={markExpanded=false}) else null
    if (showCopy && visible) WorkCopySheet(displayed,current) { showCopy=false }
    var expanded by androidx.compose.runtime.saveable.rememberSaveable(subject.page) { mutableStateOf(false) }
    var overflow by remember(subject) { mutableStateOf(false) }
    val commentPage: @Composable () -> Unit = {
        Row(Modifier.padding(horizontal=16.dp,vertical=6.dp),
            verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { DetailSwitch(pager,::tab) }
            if (filters.order!=2 && filters.stars>0) {
                val tag=when(val stars=filters.stars) {
                    Comments.GOOD -> "好评"
                    Comments.POOR -> "差评"
                    else -> "${stars}星"
                }
                Surface(onClick={
                    view.feedback(Feedback.Light)
                    filters.filter(0)
                },shape=CircleShape,color=colors.primaryContainer,
                    modifier=Modifier.semantics { contentDescription="清除${tag}筛选" }) {
                    Row(Modifier.heightIn(min=48.dp).padding(horizontal=12.dp),
                        verticalAlignment=Alignment.CenterVertically) {
                        Text(tag,maxLines=1,style=MaterialTheme.typography.labelLarge)
                        Icon(Glyph.Close,null,Modifier.padding(start=4.dp).size(16.dp))
                    }
                }
            }
        }
        comments()
    }
    val preview by remember(readingBack) { derivedStateOf { readingBack.value > 0f } }
    val shield = if (!preview) Modifier else Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }
    Surface(Modifier.fillMaxSize().then(shield).graphicsLayer { scaleX = scale.value; scaleY = scale.value }) {
        val barColor=if (!collapsed && pager.currentPage==0 && review==null) background else colors.surface
        val sides=WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
        Column(Modifier.background(barColor).statusBarsPadding().background(colors.surface).navigationBarsPadding()) {
            androidx.compose.animation.AnimatedVisibility(visible=review==null || toolsVisible) {
                Row(Modifier.fillMaxWidth().background(barColor).windowInsetsPadding(sides).padding(horizontal=4.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    IconButton(onClick=exit) { Icon(Glyph.ArrowBack,"返回") }
                    val label=when {
                        review!=null -> "长评"
                        collapsed || pager.currentPage==1 -> subject.title
                        else -> subject.section.title
                    }
                    Crossfade(label,modifier=Modifier.weight(1f),label="收起标题") {
                        Text(it,modifier=if (it==subject.title) Modifier.combinedClickable(
                            onLongClickLabel="复制作品信息",onLongClick={showCopy=true},onClick={showCopy=true}) else Modifier,
                            style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                    androidx.compose.animation.AnimatedVisibility(compactScore!=null &&
                        (collapsed || pager.currentPage==1 || review!=null)) {
                        Text(compactScore.orEmpty(), maxLines=1, color=DoubeanTheme.extendedColors.starInk, fontWeight=FontWeight.Bold,
                            style=MaterialTheme.typography.labelLarge, modifier=Modifier.padding(horizontal=4.dp))
                    }
                    if (review==null) IconButton(onClick={
                        markExpanded=true
                        scope.launch {
                            pager.scrollToPage(0)
                            list.requestScrollToItem(DetailSlot.Mark.ordinal,-(64*view.resources.displayMetrics.density).toInt())
                        }
                    }) { Icon(Glyph.BookmarkBorder,"跳到我的标记") }
                    IconButton(onClick={
                        val send=Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT,"《"+subject.title+"》 "+subject.page)
                        try { context.startActivity(Intent.createChooser(send,null)) }
                        catch (_:android.content.ActivityNotFoundException) {
                            android.widget.Toast.makeText(context,"未找到可分享的应用",android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }) { Icon(Glyph.Share,"分享条目") }
                    IconButton(onClick={open(Page(subject.title,subject.page))}) {
                        Icon(Glyph.OpenInNew,"豆瓣原页")
                    }
                }
            }
            val article = review
            if (article != null) {
                Box(Modifier.weight(1f).fillMaxWidth().windowInsetsPadding(sides).motionRate(preview)) {
                    // Mount the previous local list only during the gesture. Its network effect
                    // remains disabled and its nodes are not exposed to accessibility services.
                    if (preview) Column(Modifier.matchParentSize().clearAndSetSemantics {}) {
                        commentPage()
                    }
                    Surface(Modifier.matchParentSize().graphicsLayer {
                        val progress = readingBack.value.coerceIn(0f,1f)
                        translationX = edge * size.width * .36f * progress
                        scaleX = 1f - progress * .055f
                        scaleY = scaleX
                        alpha = 1f - progress * .2f
                    }) {
                        Column(horizontalAlignment=Alignment.CenterHorizontally) {
                            Article(subject,article,foreground,restriction,toolsVisible,{toolsVisible=it},{stop("长评正文",it)}) {
                                open(Page("豆瓣长评","https://"+subject.section.site+".douban.com/review/"+article.id+"/"))
                            }
                        }
                    }
                }
            } else {
                HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth().motionRate(pager.isScrollInProgress),
                    verticalAlignment = androidx.compose.ui.Alignment.Top) { index ->
                    if (index == 1) {
                        Column(Modifier.fillMaxSize().windowInsetsPadding(sides)) {
                            commentPage()
                        }
                    } else {
                        LazyColumn(state=list,modifier=Modifier.motionRate(list.isScrollInProgress),contentPadding=PaddingValues(bottom=26.dp),
                            verticalArrangement=Arrangement.spacedBy(10.dp)) {
                            for (slot in DetailSlot.entries) when (slot) {
                                DetailSlot.Hero -> item(key=slot) {
                                    CompositionLocalProvider(LocalImageRetry provides imageRetry) {
                                        SubjectHeader(displayed,result,tint,background,cover,{zoom=true},{sheet=true},{showCopy=true}) { author ->
                                            person=PersonRef(author,"作者",origin=subject,
                                                intro=result?.authorIntro.orEmpty().takeIf {
                                                    Companions.names(result?.fact("作者").orEmpty()).size==1
                                                }.orEmpty())
                                        }
                                    }
                                }
                                DetailSlot.Switch -> stickyHeader(key=slot) {
                                    Box(Modifier.fillMaxWidth().background(colors.surface).windowInsetsPadding(sides)
                                        .padding(horizontal=16.dp,vertical=5.dp)) { DetailSwitch(pager,::tab) }
                                }
                                DetailSlot.Score -> item(key=slot) {
                                    Column(Modifier.windowInsetsPadding(sides).padding(horizontal=16.dp)) {
                                        RatingSummary(publicScore,
                                            result?.votes?.takeIf { it>0 } ?: subject.votes,result?.distribution.orEmpty(),chartGrowth,filters.stars) { star ->
                                            filters.fromChart(star)
                                            tab(1)
                                        }
                                        if (current?.limit?.part == DetailPart.RATING) {
                                            AccessNotice(current.limit.notice(restriction!=null))
                                        }
                                    }
                                }
                                DetailSlot.Mark -> item(key=slot) {
                                    Box(Modifier.windowInsetsPadding(sides).padding(horizontal=16.dp)) {
                                        if (rating!=null) rating()
                                        else CompactMark(book, overview.marks[subject.page], awaiting = overview.pending.containsKey(subject.page)) { markExpanded=true }
                                    }
                                }
                            }
                            val data = result
                            if (data != null && data.retryAfter > 0L && paused==null) panel(key="retryDetails") {
                                SupplementRetry(data.retryAfter,finished || problem!=null,::retryDetails)
                            }
                            if (data == null) panel(key="loading") {
                                if (problem != null) {
                                    Text(problem.orEmpty())
                                    Row {
                                        if (restriction == null) TextButton(onClick = ::retryDetails) { Text("重试") }
                                        TextButton(onClick = { open(Page(subject.title, subject.page)) }) { Text("打开原页") }
                                    }
                                } else ReadingPlaceholder()
                            } else {
                                if (data.description.isNotEmpty()) panel(key="description") {
                                    Row(verticalAlignment=Alignment.CenterVertically) {
                                        Text(if (book) "内容简介" else "剧情简介",Modifier.weight(1f),
                                            style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                                        if (expanded || overflow) FilledTonalIconButton(onClick={expanded=!expanded},
                                            modifier=Modifier.size(48.dp)) {
                                            Icon(if (expanded) Glyph.ExpandLess else Glyph.ExpandMore,
                                                if (expanded) "收起" else "展开")
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    SelectionContainer {
                                        Text(data.description,Modifier.animateContentSize(),
                                            style=MaterialTheme.typography.bodyLarge,lineHeight=28.sp,
                                            maxLines=if (expanded) Int.MAX_VALUE else 4,overflow=TextOverflow.Ellipsis,
                                            onTextLayout={ if (!expanded) overflow=it.hasVisualOverflow })
                                    }
                                }
                                if (Companions.creator(subject,data).isNotBlank()) panel(key="creator") {
                                    val role=if (book) "作者" else "导演"
                                    val names=Companions.names(data.fact(role))
                                    LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                        items(names) { name ->
                                            val photo=data.cast.firstOrNull { it.name==name }?.avatar
                                            AssistChip(onClick={
                                                person=PersonRef(name,role,photo,origin=subject,
                                                    intro=if (book && names.size==1) data.authorIntro else "")
                                            },label={Text("$role · $name")},leadingIcon={
                                                Icon(Glyph.Person,null,Modifier.size(19.dp))
                                            })
                                        }
                                    }
                                }
                                if (subject.section == Section.BOOK) {
                                    if (data.contents.isNotBlank()) panel(key = "contents") {
                                        ExtraText("目录",data.contents)
                                    }
                                    if (data.authorIntro.isNotBlank()) panel(key = "author") {
                                        ExtraText("作者介绍",data.authorIntro)
                                    }
                                }
                                if (data.cast.isNotEmpty()) panel(key="cast") {
                                    val showPerson:(PersonRef)->Unit={person=it}
                                    Text("演职员", style = MaterialTheme.typography.titleLarge)
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        contentPadding = PaddingValues(vertical = 10.dp)) {
                                        items(data.cast) { person ->
                                            Column(Modifier.width(80.dp).clip(MaterialTheme.shapes.medium).clickable {
                                                val role=when {
                                                    person.role.contains("导演") -> "导演"
                                                    person.role.contains("演员") || "饰" in person.role -> "演员"
                                                    else -> "影人"
                                                }
                                                showPerson(PersonRef(person.name,role,person.avatar,origin=subject))
                                            }, horizontalAlignment = Alignment.CenterHorizontally) {
                                                val accent = if ("导演" in person.role) colors.tertiaryContainer else colors.secondaryContainer
                                                Box(Modifier.size(62.dp).clip(CircleShape).background(
                                                    androidx.compose.ui.graphics.Brush.linearGradient(listOf(
                                                        lerp(colors.surface,accent,.78f), colors.surfaceContainerHigh))),
                                                    contentAlignment = Alignment.Center) {
                                                    Text(person.name.take(1), Modifier.clearAndSetSemantics {},
                                                        style=MaterialTheme.typography.titleLarge,color=colors.onSurfaceVariant)
                                                    if (person.avatar != null) AsyncImage(person.avatar, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                                }
                                                Text(person.name, Modifier.padding(top = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                                    style = MaterialTheme.typography.labelMedium)
                                                Text(person.role, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                                val facts = data.facts.distinct().filterNot { fact ->
                                    data.cast.isNotEmpty() && (fact.startsWith("导演  ") || fact.startsWith("主演  ")) &&
                                        fact.substringAfter("  ").split(" / ").all { name -> data.cast.any { it.name == name } }
                                }
                                if (facts.isNotEmpty()) panel(key="facts") {
                                    ExtraText(if (book) "出版信息" else "详细资料",facts.joinToString("\n"))
                                }
                                if (data.limit?.part == DetailPart.WEB) panel(key="webNotice") {
                                    AccessNotice(data.limit.notice(restriction!=null))
                                }
                                restriction?.let { reason ->
                                    panel(key="pausedDetails") { AccessNotice("$source · $reason") }
                                }
                                if (finished && paused == null) panel(key = "more") {
                                    RelatedTitles(subject, data, details, foreground && pager.settledPage == 0,
                                        {stop("相关推荐",it)}, related)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (zoom && visible) PosterViewer(displayed, onLoaded={ imageRetry++ }) { zoom = false }
}

@Composable
private fun ExtraText(heading: String, body: String) {
    var expanded by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    Surface(color=MaterialTheme.colorScheme.surfaceContainerLow,shape=MaterialTheme.shapes.large) {
        Column(Modifier.animateContentSize()) {
            Row(Modifier.fillMaxWidth().clickable { expanded=!expanded }.padding(15.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Icon(when (heading) {
                    "作者介绍" -> Glyph.Person
                    "目录" -> Glyph.List
                    else -> Glyph.Info
                },null,tint=MaterialTheme.colorScheme.primary)
                Text(heading,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                Icon(if (expanded) Glyph.ExpandLess else Glyph.ExpandMore,
                    if (expanded) "收起" else "展开")
            }
            if (expanded) Text(body,Modifier.padding(start=16.dp,end=16.dp,bottom=18.dp),
                style=MaterialTheme.typography.bodyLarge,lineHeight=28.sp)
        }
    }
}

@Composable
private fun AccessNotice(message: String) {
    val colors = MaterialTheme.colorScheme
    Surface(shape=MaterialTheme.shapes.medium, color=colors.surfaceContainerLow,
        modifier=Modifier.fillMaxWidth().padding(top=6.dp)) {
        Text(message, Modifier.padding(horizontal=14.dp, vertical=10.dp),
            color=colors.onSurfaceVariant, style=MaterialTheme.typography.bodyMedium)
    }
}

private fun LazyListScope.panel(key:String?=null,content:@Composable ()->Unit) {
    item(key=key) {
        Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(horizontal=18.dp)) { content() }
    }
}

@Composable
private fun RelatedTitles(subject: Title, data: Details, cache: PreviewCache<String,Details>, visible:Boolean, limit:(String)->Unit, select: (Title) -> Unit) {
    var rows by remember(subject) { mutableStateOf(data.related) }
    LaunchedEffect(subject, data, visible) {
        if (!visible) return@LaunchedEffect
        if (data.related.isNotEmpty()) { rows = data.related; return@LaunchedEffect }
        if (rows.isNotEmpty() || cache[subject.page] == null) return@LaunchedEffect
        try {
            rows = Catalog.related(subject)
            cache[subject.page]?.let { cache[subject.page] = it.copy(related = rows) }
        } catch (cancel: CancellationException) { throw cancel }
          catch (e: Exception) { if (e.accessLimited()) limit(e.readMessage()) }
    }
    if (rows.isEmpty()) return
    Column {
        Text(if (subject.section == Section.BOOK) "相关图书" else "相关影视", style = MaterialTheme.typography.titleLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
            items(rows, key = { it.page }) { row ->
                Column(Modifier.width(106.dp).clickable { select(row) }) {
                    Poster(row,LocalTransition.current(row.page,Modifier.fillMaxWidth().aspectRatio(.68f)))
                    PosterCaption(row.title,row.score,row.note)
                }
            }
        }
    }
}
