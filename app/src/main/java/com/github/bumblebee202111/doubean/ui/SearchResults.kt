package com.github.bumblebee202111.doubean.ui

import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.github.bumblebee202111.doubean.feature.login.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.bumblebee202111.doubean.data.*
import com.github.bumblebee202111.doubean.core.theme.DoubeanTheme
import kotlinx.coroutines.*

internal class SearchSession(val query:String, filter:Int) {
    var restriction by mutableStateOf<String?>(null)
    val hints=mutableStateMapOf<Boolean,List<Hint>>()
    val filters=List(4) { mutableStateOf(Facets()) }
    var people by mutableStateOf(false)
    var person by mutableStateOf<PersonRef?>(null)
    var quick by mutableStateOf<Title?>(null)
    val feeds = mutableStateMapOf<Boolean,SearchFeed>()
    val tasks = mutableStateMapOf<Boolean,Int>()
    val positions = List(4) { LazyListState() }
    var category by mutableIntStateOf(if (SubjectSearch.isIsbn(query)) 1 else filter)
    val sources get() = when(category) {
        0 -> listOf(true,false)
        1 -> listOf(true)
        else -> listOf(false)
    }
    fun request(book:Boolean) {
        val offset = feeds[book]?.next ?: return
        if (restriction == null && book !in tasks.keys) tasks[book] = offset
    }

    @Composable
    fun Load() {
        if (restriction != null) return
        LaunchedEffect(category) {
            sources.forEach { if (it !in feeds.keys) tasks[it] = 0 }
        }
        for (books in listOf(true,false)) key(books) {
            val wantHints = !SubjectSearch.isIsbn(query) && (people || query.length>=2) &&
                (people || category==0 || books==(category==1))
            LaunchedEffect(wantHints) {
                if (!wantHints || hints.containsKey(books)) return@LaunchedEffect
                delay(if (!books && (people || category==0)) 420L else 285L)
                if (restriction != null) return@LaunchedEffect
                try { hints[books]=Hints.load(books,Hints.keyword(query)) }
                catch (e:CancellationException) { throw e }
                catch (e:Exception) {
                    ensureActive()
                    if (e.accessLimited()) restriction = e.readMessage()
                    hints[books]=emptyList()
                }
            }
            val offset = tasks[books]
            LaunchedEffect(offset) {
                if (offset == null) return@LaunchedEffect
                val current = feeds[books] ?: SearchFeed()
                try {
                    if (offset == 0 && current.failure == null) delay(350)
                    if (!books && category == 0 && current.failure == null) delay(95)
                    if (restriction != null) return@LaunchedEffect
                    val data = SubjectSearch.page(books,Hints.keyword(query),offset)
                    ensureActive()
                    feeds[books] = current.append(data)
                } catch (cancel: CancellationException) { throw cancel }
                  catch (e: Exception) {
                    ensureActive()
                    if (e.accessLimited()) restriction = e.readMessage()
                    else feeds[books] = current.copy(failure=e.readMessage())
                }
                tasks.remove(books)
            }
        }
    }
}

@Composable
internal fun SearchResults(session:SearchSession, pick:(Title)->Unit, overview:Overview,
    cover:@Composable (Title,Modifier)->Unit, active:Boolean,open:(Page)->Unit,verified:()->Unit,
    saved:(Title,PersonalRating)->Unit, refine:(String,Int)->Unit, selected:(Int)->Unit) = with(session) {
    val labels = listOf("全部","图书","电影","电视剧")
    val view = LocalView.current
    val focus = LocalFocusManager.current
    val tab = category
    Segments(labels,tab,Modifier.padding(horizontal=16.dp,vertical=6.dp)) { i ->
        if (tab != i) {
            focus.clearFocus()
            view.feedback(Feedback.Selection)
            category = i
            selected(i)
        }
    }
    val books = feeds[true]?.rows.orEmpty()
    val films = feeds[false]?.rows.orEmpty()
    val options=filters[tab].value
    var sheet by remember(session) { mutableStateOf(false) }
    val tips = if (tab==0) {
        val a=hints[true].orEmpty()
        val b=hints[false].orEmpty()
        buildList {
            for (i in 0 until maxOf(a.size,b.size)) {
                a.getOrNull(i)?.let { add(it) }
                b.getOrNull(i)?.let { add(it) }
            }
        }
    } else hints[tab==1].orEmpty()
    val effective=Hints.effective(query, feeds[tab==1]?.term ?: feeds[tab!=1]?.term)
    val ranked = remember(tab,books,films,effective,tips) {
        when (tab) {
            0 -> SubjectSearch.ranked(effective,books,films,tips)
            1 -> Hints.prioritize(books,effective,tips)
            else -> Hints.prioritize(films.filter { it.section == Section.entries[tab-1] },effective,tips)
        }
    }
    val rows = remember(ranked,options) { options.applyTo(ranked,true) }
    val groups = sources
    val fetching = restriction == null && groups.any { it in tasks.keys || it !in feeds.keys }
    val failures = groups.filter { feeds[it]?.failure != null && it !in tasks.keys }
    val more = groups.filter { feeds[it]?.next != null && feeds[it]?.failure == null }
    val limited = groups.any { feeds[it]?.limited == true }
    val state = positions[tab]
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }.collect { if (it) focus.clearFocus() }
    }
    if (sheet) FilterSheet(null,options,{sheet=false}) {
        filters[tab].value=it
        state.requestScrollToItem(0)
        sheet=false
    }
    person?.let { who ->
        PersonSheet(who,restriction,{restriction=it},{person=null}) { row -> person=null; pick(row) }
    }
    quick?.let { item ->
        QuickMark(item,active,overview,{quick=null},open,verified,{ saved(item,it) })
    }
    Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
        if (!SubjectSearch.isIsbn(query)) FilterChip(people,{ view.feedback(Feedback.Light);focus.clearFocus();people=!people;state.requestScrollToItem(0) },
            label={Text("人物")},leadingIcon={Icon(Glyph.Person,null,Modifier.size(16.dp))})
        Text(options.label.ifBlank { "长按条目快速标记" }.let { if (options==Facets()) it else "已匹配 ${rows.size}/${ranked.size} · $it" },Modifier.weight(1f).padding(horizontal=9.dp),
            style=MaterialTheme.typography.labelMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
        TextButton(onClick={focus.clearFocus();sheet=true}) {
            Icon(Glyph.Tune,null,Modifier.size(18.dp));Spacer(Modifier.width(4.dp));Text("筛选")
        }
    }
    if (fetching && rows.isNotEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
    LazyColumn(state = state, modifier = Modifier.fillMaxSize().motionRate(state.isScrollInProgress),
        contentPadding = PaddingValues(horizontal=16.dp,vertical=8.dp),
        verticalArrangement=Arrangement.spacedBy(10.dp)) {
        val suggestions=if (people) (hints[true].orEmpty()+hints[false].orEmpty()).filter { it.person } else tips.take(6)
        // Preserve the top anchor if one source or its suggestions finish before the other.
        item(key="suggestions") {
            if (suggestions.isNotEmpty()) {
                LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    items(suggestions,key={ it.book.toString()+":"+it.person+":"+it.id }) { h ->
                        val prefix=if (!h.person) "" else if (h.book) "作者 · " else "影人 · "
                        SuggestionChip(onClick={
                            focus.clearFocus()
                            people=false
                            if (h.person) {
                                person=PersonRef(h.label,if (h.book) "作者" else "影人",h.portrait,h)
                                return@SuggestionChip
                            }
                            val target=h.targetTab
                            category=target
                            filters[target].value=Facets()
                            positions[target].requestScrollToItem(0)
                            refine(h.label,target)
                        },label={ Text(prefix+h.label+if (h.alias.isBlank()) "" else " · "+h.alias,maxLines=1,overflow=TextOverflow.Ellipsis) })
                    }
                }
            } else if (people && hints.size==2) {
                Text("未找到人物建议，下方保留作品结果",style=MaterialTheme.typography.labelMedium)
            } else Spacer(Modifier.height(1.dp))
            if (limited) Text("仅获取到部分结果，试试完整名称或原名",style=MaterialTheme.typography.bodyMedium)
        }
        items(rows,key={ it.page },contentType={ "title" }) { row ->
            val year = remember(row) { row.releaseYear?.toString() }
            Surface(modifier=Modifier.clip(MaterialTheme.shapes.large).combinedClickable(
                onClick={ pick(row) },onLongClickLabel="快速标记",onLongClick={
                    focus.clearFocus()
                    // combinedClickable already delivers the native long-press feedback.
                    quick=row
                }),shape=MaterialTheme.shapes.large,
                color=MaterialTheme.colorScheme.surfaceContainerLow) {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement=Arrangement.spacedBy(14.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Box {
                        cover(row,Modifier.width(82.dp).aspectRatio(.7f))
                        overview.marks[row.page]?.let { MarkBadge(row,it,Modifier.align(Alignment.TopEnd).padding(4.dp)) }
                    }
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        Text(row.title, LocalTransition.current(row.page+"#title",Modifier),
                            style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                        FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),
                            verticalArrangement=Arrangement.spacedBy(4.dp)) {
                            val colors=MaterialTheme.colorScheme
                            Surface(modifier=Modifier.align(Alignment.CenterVertically),shape=MaterialTheme.shapes.small,
                                color=colors.secondaryContainer,contentColor=colors.onSecondaryContainer) {
                                Text(listOfNotNull(row.section.title,year).joinToString(" · "), Modifier.padding(horizontal=7.dp,vertical=3.dp),style=MaterialTheme.typography.labelMedium)
                            }
                            if (row.score.isNotBlank()) {
                                Row(Modifier.align(Alignment.CenterVertically),verticalAlignment=Alignment.CenterVertically) {
                                    Icon(Glyph.Star,null,Modifier.size(16.dp),tint=DoubeanTheme.extendedColors.ratingStar)
                                    Text(" "+row.score,style=MaterialTheme.typography.titleSmall)
                                }
                                if (row.votes>0) Text(remember(row.votes) { ratingCountText(row.votes) },
                                    Modifier.align(Alignment.CenterVertically),color=colors.onSurfaceVariant,
                                    style=MaterialTheme.typography.labelMedium)
                            }
                        }
                        val meta=remember(row) { row.searchMetadata() }
                        if (meta.isNotBlank()) Text(meta,style=MaterialTheme.typography.bodySmall,
                            color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=3,overflow=TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (restriction == null) for (group in failures) item(key="error$group") {
            val prefix = if (group) "图书" else "影视"
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(prefix + " · " + feeds[group]?.failure.orEmpty(), Modifier.weight(1f),
                    color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodyMedium)
                TextButton(onClick={ request(group) }) { Text("重试") }
            }
        }
        item(key="tail") {
            Box(Modifier.fillMaxWidth().padding(vertical=12.dp),contentAlignment=Alignment.Center) {
                when {
                    restriction != null -> Text(restriction.orEmpty(), color=MaterialTheme.colorScheme.error)
                    fetching -> LoadingIndicator()
                    more.isNotEmpty() -> {
                        // Only auto-advance on a user scroll. Sparse TV pages stay reachable manually.
                        val scrolling = state.isScrollInProgress
                        if (scrolling && rows.size >= 6 && options==Facets()) LaunchedEffect(rows.size) { more.forEach { request(it) } }
                        FilledTonalButton(onClick={ more.forEach { request(it) } }) {
                            Text(if (rows.isEmpty()) "本页无匹配，继续查找" else "加载更多")
                        }
                    }
                    rows.isEmpty() && failures.isEmpty() && !limited ->
                        if (ranked.isNotEmpty() && options!=Facets())
                            TextButton(onClick={ filters[tab].value=Facets(); state.requestScrollToItem(0) }) {
                                Text("已加载条目中无匹配，清除筛选")
                            }
                        else Text("未找到相关条目，试试原名、作者或其他分类")
                    rows.isNotEmpty() && failures.isEmpty() && !limited ->
                        Text("共 ${rows.size} 条", style=MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun QuickMark(item:Title,active:Boolean,overview:Overview,close:()->Unit,open:(Page)->Unit,
    verified:()->Unit,saved:(PersonalRating)->Unit) {
    var writing by remember { mutableStateOf(false) }
    val sheet=rememberFullSheetState { !writing || it!=SheetValue.Hidden }
    val tint=remember { mutableStateOf<Color?>(null) }
    val panel=rememberRatingPanel(item,active,true,{ close();open(it) },verified,saved,tint,overview) { writing=it }
    ModalBottomSheet(sheetState=sheet,onDismissRequest={ if (!writing) close() }) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=20.dp,vertical=14.dp),
            verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("快速标记",style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
                    Text(item.title,style=MaterialTheme.typography.titleLarge,maxLines=2,overflow=TextOverflow.Ellipsis)
                    Text(item.subtitle,style=MaterialTheme.typography.bodySmall,maxLines=2,overflow=TextOverflow.Ellipsis)
                }
                IconButton(enabled=!writing,onClick=close) { Icon(Glyph.Close,"关闭快速标记") }
            }
            panel()
        }
    }
}
