package com.github.bumblebee202111.doubean.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.bumblebee202111.doubean.data.*
import com.github.bumblebee202111.doubean.core.theme.DoubeanTheme
import kotlinx.coroutines.*

internal enum class Mode { HOME, EXPLORE, YEAR }
internal class SceneGate {
    var blocked=false
        private set
    fun failed(e:Exception) {
        if (e is SiteCheck || e is CatalogHttp && e.status in listOf(403,429)) blocked=true
    }
}

internal class Discovery(val kind:Section, val gate:SceneGate=SceneGate()) {
    val chips=LazyListState()
    val scenes=linkedMapOf<String,String?>()
    var lastAttempt:String?=null
    var editing by mutableStateOf(false)
    var mode by mutableStateOf(Mode.HOME)
    var options by mutableStateOf(Facets())
    var year by mutableIntStateOf(Annual.years.first())
    val grid=LazyGridState()
    val list=LazyListState()
    var raw by mutableStateOf(SearchFeed())
    var loading by mutableStateOf(false)
    var revision by mutableIntStateOf(0)
        private set

    fun begin(input:Facets) {
        grid.requestScrollToItem(0)
        // A vote threshold changes no server fields. Keep the loaded pages,
        // pending request and any denial when the user adjusts just this chip.
        if (mode==Mode.EXPLORE && options.minVotes!=input.minVotes &&
            input.copy(minVotes=options.minVotes)==options) {
            options=input
            return
        }
        revision++
        options=input
        raw=SearchFeed()
        mode=Mode.EXPLORE
        loading=true
    }
}

@Composable
internal fun DiscoveryBar(state:Discovery,channels:List<Channel>,lane:Int,choose:(Int)->Unit) = with(state) {
    val view=LocalView.current
    fun tick() { view.feedback(Feedback.Selection) }
    val colors=MaterialTheme.colorScheme
    val home=mode==Mode.HOME
    Column(Modifier.fillMaxWidth().padding(horizontal=if(home) 0.dp else 16.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            FilledTonalButton(onClick={
                tick()
                if (mode==Mode.YEAR) mode=Mode.HOME else mode=Mode.YEAR
            },modifier=Modifier.weight(1f),contentPadding=PaddingValues(8.dp),
                colors=ButtonDefaults.filledTonalButtonColors(containerColor=colors.tertiaryContainer,
                    contentColor=colors.onTertiaryContainer)) {
                Icon(Glyph.EmojiEvents,null,Modifier.size(19.dp))
                Text(if (mode==Mode.YEAR) "  返回发现" else "  年度榜单",maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            FilledTonalButton(onClick={ tick(); editing=true },modifier=Modifier.weight(1f),
                contentPadding=PaddingValues(8.dp)) {
                Icon(Glyph.GridView,null,Modifier.size(19.dp))
                Text("  分类探索",maxLines=1,overflow=TextOverflow.Ellipsis)
            }
        }
        val high=channels.indexOfFirst { it.sort==SortOrder.HIGH }
        val order=remember(channels) {
            (listOf(0,1,high).filter { it in channels.indices }+listOf(-1)+channels.indices).distinct()
        }
        val chipColors=FilterChipDefaults.filterChipColors(containerColor=colors.surfaceContainerHigh,
            selectedContainerColor=colors.primary,selectedLabelColor=colors.onPrimary)
        LazyRow(state=chips,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            items(order,key={ it }) { n ->
                val rare=n<0
                val active=if (rare) mode==Mode.EXPLORE && options.rare else home && lane==n
                val label=if (rare) "冷门佳作" else channels[n].title
                FilterChip(active,{
                    if (!active) tick()
                    if (rare) begin(Facets(rare=true,order=Order.SCORE))
                    else { mode=Mode.HOME; choose(n) }
                },label={Text(label)},shape=RoundedCornerShape(50),border=null,
                    colors=chipColors)
            }
            if (kind==Section.BOOK) items(listOf("历史","考古","文学")) { tag ->
                FilterChip(mode==Mode.EXPLORE && options.topic==tag && !options.rare,
                    { tick(); begin(Facets(topic=tag)) },label={ Text(tag) },shape=RoundedCornerShape(50),border=null,colors=chipColors)
            }
            if (kind==Section.TV) item {
                FilterChip(mode==Mode.EXPLORE && options.region=="英国" && !options.rare,
                    { tick(); begin(Facets(region="英国",order=Order.POPULAR)) },label={ Text("英剧") },shape=RoundedCornerShape(50),border=null,colors=chipColors)
            }
        }
    }
}

@Composable
internal fun PosterTile(row:Title,overview:Overview,select:(Title)->Unit,cover:@Composable (Title,Modifier)->Unit) {
    val source=remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale=animateFloatAsState(if (pressed) .95f else 1f,spring(.65f,620f),label="封面按压")
    Column(Modifier.graphicsLayer { scaleX=scale.value;scaleY=scale.value }.clip(RoundedCornerShape(12.dp))
        .clickable(interactionSource=source,indication=LocalIndication.current) { select(row) }) {
        Box {
            cover(row,Modifier.fillMaxWidth().aspectRatio(.68f))
            overview.marks[row.page]?.let { MarkBadge(row,it,Modifier.align(Alignment.TopEnd).padding(5.dp)) }
        }
        PosterCaption(row.title,row.score,row.note,row.votes,
            Modifier.fillMaxWidth().scoreTap(row).padding(vertical = 4.dp))
    }
}

@Composable
internal fun ExploreGrid(state:Discovery, overview:Overview,select:(Title)->Unit,cover:@Composable (Title,Modifier)->Unit) = with(state) {
    LaunchedEffect(revision,loading) {
        if (!loading) return@LaunchedEffect
        val filter=options
        val updated=Explore.batch(filter,raw) { offset -> Explore.page(kind,filter,offset) }
        ensureActive()
        raw=updated
        loading=false
    }
    val rows=remember(options,raw.rows) { options.applyTo(raw.rows,false) }
    LazyVerticalGrid(GridCells.Fixed(3),state=grid,modifier=Modifier.motionRate(grid.isScrollInProgress),
        contentPadding=PaddingValues(start=16.dp, end=16.dp, top=16.dp, bottom=capsuleClearance()+10.dp),
        horizontalArrangement=Arrangement.spacedBy(10.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item(span={ GridItemSpan(maxLineSpan) }) {
            Surface(onClick={editing=true},shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.secondaryContainer) {
                Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(options.label.ifBlank { "全部"+kind.title },style=MaterialTheme.typography.titleMedium)
                        val summary=if (options.minVotes>0) "已加载 ${raw.rows.size} 条，匹配 ${rows.size} 条"
                            else "已匹配 ${rows.size} 部作品"
                        Text("$summary · 点击调整",style=MaterialTheme.typography.labelMedium)
                    }
                    Icon(Glyph.Tune,"调整筛选")
                }
            }
        }
        items(rows,key={it.page}) { row -> PosterTile(row,overview,select,cover) }
        item(span={GridItemSpan(maxLineSpan)}) {
            Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally) {
                when {
                    loading -> LoadingIndicator()
                    raw.failure != null -> {
                        Text(raw.failure.orEmpty(),color=MaterialTheme.colorScheme.error)
                        TextButton(onClick={ loading=true }) { Text("重试") }
                    }
                    raw.next != null -> FilledTonalButton(onClick={loading=true}) {
                        Text(if (rows.isEmpty()) "本页无匹配，继续筛选" else "加载更多")
                    }
                    raw.limited -> Text("后续内容重复，已停在本页")
                    rows.isEmpty() -> Text("没有匹配项，试试放宽条件")
                    else -> Text("已显示全部匹配项",style=MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
internal fun YearBoard(state:Discovery,cache:MutableMap<Int,List<AnnualList>>,pick:(Title)->Unit,search:(String)->Unit) = with(state) {
    var retry by remember { mutableIntStateOf(0) }
    var error by remember(year) { mutableStateOf<String?>(null) }
    val selectedYear=year
    LaunchedEffect(selectedYear,retry) {
        if (cache[selectedYear]!=null) return@LaunchedEffect
        error=null
        try { cache[selectedYear]=Annual.fetch(selectedYear) }
        catch (cancel:CancellationException) { throw cancel }
        catch (e:Exception) { error=e.readMessage() }
    }
    LazyRow(contentPadding=PaddingValues(horizontal=16.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        items(Annual.years) { value ->
            FilterChip(selectedYear==value,{ year=value;list.requestScrollToItem(0) },label={ Text(value.toString()) })
        }
    }
    val loaded=cache[selectedYear]
    if (loaded==null) {
        Box(Modifier.fillMaxWidth().padding(24.dp),contentAlignment=Alignment.Center) {
            if (error==null) LoadingIndicator() else TextButton(onClick={ retry++ }) { Text(error.orEmpty()+" · 重试") }
        }
    } else LazyColumn(state=list,modifier=Modifier.motionRate(list.isScrollInProgress),
        contentPadding=PaddingValues(start=16.dp, end=16.dp, top=10.dp, bottom=capsuleClearance()+10.dp),
        verticalArrangement=Arrangement.spacedBy(8.dp)) {
        item { Text("豆瓣年度榜单 · 榜单发布时评分",style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary) }
        for (group in loaded.filter { it.section==kind }) {
            item { Text(group.name,Modifier.padding(vertical=6.dp),style=MaterialTheme.typography.titleLarge) }
            items(group.prizes) { prize ->
                Surface(onClick={ if (prize.item!=null) pick(prize.item) else search(prize.title) },
                    shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surfaceContainerLow) {
                    Row(Modifier.padding(horizontal=12.dp,vertical=14.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        Text(prize.rank.toString().padStart(2,'0'),color=MaterialTheme.colorScheme.primary,
                            style=MaterialTheme.typography.titleLarge)
                        Column(Modifier.weight(1f)) {
                            Text(prize.title,style=MaterialTheme.typography.titleMedium)
                            Text(prize.credit,style=MaterialTheme.typography.bodySmall,maxLines=2,overflow=TextOverflow.Ellipsis)
                        }
                        if (prize.score.isNotBlank()) Text("★ "+prize.score,
                            modifier = prize.item?.let { Modifier.scoreTap(it, prize.score).padding(6.dp) } ?: Modifier,
                            color=DoubeanTheme.extendedColors.starInk)
                        if (prize.item==null) Icon(Glyph.Search,"在应用内搜索",Modifier.size(18.dp))
                        else Icon(Glyph.ChevronRight,"查看详情",Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
