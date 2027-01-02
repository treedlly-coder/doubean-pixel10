package com.github.bumblebee202111.doubean.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import com.github.bumblebee202111.doubean.core.theme.DoubeanTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil3.compose.AsyncImage
import com.github.bumblebee202111.doubean.data.*
import kotlinx.coroutines.CancellationException

private fun String.cleanPages()=if (toIntOrNull()!=null) "${this} 页" else this
private fun List<String>.line()=filter(String::isNotBlank).distinct().joinToString(" · ")

@Composable
internal fun SubjectHeader(item:Title,info:Details?,tint:MutableState<Color?>,background:Color,
    cover:@Composable (Title,Modifier)->Unit,zoom:()->Unit,versions:()->Unit,copyInfo:()->Unit,author:(String)->Unit) {
    val colors=MaterialTheme.colorScheme
    val book=item.section==Section.BOOK
    val titleStyle=MaterialTheme.typography.headlineSmall.copy(fontWeight=FontWeight.Bold)
    val titleModifier = LocalTransition.current(item.page+"#title",Modifier)
        .combinedClickable(onClick=copyInfo,onLongClickLabel="复制作品信息",onLongClick=copyInfo)
    val poster:@Composable (Dp)->Unit = { size ->
        CompositionLocalProvider(LocalPosterTint provides tint) {
            cover(item,Modifier.width(size).aspectRatio(.70f).shadow(6.dp,RoundedCornerShape(12.dp))
                .semantics { contentDescription="查看大图" }
                .clickable(enabled=item.image!=null,onClickLabel="查看大图",onClick=zoom))
        }
    }
    fun fact(name:String)=info?.fact(name).orEmpty()
    val fallback=item.subtitle.ifBlank { item.note.takeUnless { it.startsWith("★") }.orEmpty() }
    if (book) {
        Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(background,colors.surface)))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(horizontal=18.dp,vertical=12.dp),horizontalArrangement=Arrangement.spacedBy(18.dp),
            verticalAlignment=Alignment.CenterVertically) {
            poster(116.dp)
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Text(item.title,titleModifier,style=titleStyle)
                val by=fact("作者")
                val date=listOf(fact("出版时间"),fact("页数").cleanPages()).line()
                if (by.isNotEmpty()) {
                    val names=Companions.names(by)
                    Text(by,Modifier.clickable(enabled=names.size==1,onClickLabel="查看作者及作品") { author(names.first()) },
                        color=if (names.size==1) colors.primary else colors.onSurface,style=MaterialTheme.typography.bodyLarge,
                        maxLines=2,overflow=TextOverflow.Ellipsis)
                    if (fact("出版社").isNotBlank()) Text(fact("出版社"),style=MaterialTheme.typography.bodyMedium,
                        color=colors.onSurfaceVariant,maxLines=2,overflow=TextOverflow.Ellipsis)
                    if (date.isNotEmpty()) Text(date,style=MaterialTheme.typography.bodyMedium,color=colors.onSurfaceVariant)
                } else if (fallback.isNotEmpty()) Text(fallback,maxLines=4,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodyMedium)
                if (by.isNotBlank() || info?.work!=null) FilledTonalButton(onClick=versions,
                    contentPadding=PaddingValues(horizontal=14.dp,vertical=6.dp)) {
                    Text("其他版本")
                    Icon(Glyph.ChevronRight,null,Modifier.size(18.dp))
                }
            }
        }
    } else {
        Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(background,colors.surface)))) {
            val scene=info?.backdrop
            var failed by remember(scene) { mutableStateOf(false) }
            if (scene!=null && !failed) AsyncImage(scene,null,Modifier.fillMaxWidth().height(246.dp),
                contentScale=ContentScale.Crop,onError={failed=true})
            else if (item.image!=null) Artwork(item,null,Modifier.fillMaxWidth().height(246.dp).alpha(.30f),ContentScale.Crop)
            Box(Modifier.fillMaxWidth().height(246.dp).background(Brush.verticalGradient(
                listOf(background.copy(alpha=.65f),background.copy(alpha=.22f),colors.surface))))
            Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(horizontal=20.dp,vertical=10.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(7.dp)) {
                poster(138.dp)
                Text(item.title,titleModifier,style=titleStyle,
                    textAlign=TextAlign.Center)
                val details=listOf(fact("上映").take(4).takeIf { it.toIntOrNull()!=null } ?: item.year,
                    fact("导演").takeIf { it.isNotBlank() }?.let { "导演 "+it }.orEmpty(),
                    fact("地区").replace(" / "," "),fact("类型").replace(" / "," "),
                    fact("集数").let { if (it.toIntOrNull()!=null) "$it 集" else it }).line().ifBlank { fallback }
                if (details.isNotBlank()) Text(details,style=MaterialTheme.typography.bodyMedium,
                    color=colors.onSurfaceVariant,textAlign=TextAlign.Center,maxLines=3,overflow=TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun DetailSwitch(pager:PagerState,choose:(Int)->Unit) {
    val colors=MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
        .background(colors.secondaryContainer).selectableGroup()) {
        val width=maxWidth/2
        val selected=pager.currentPage
        Box(Modifier.matchParentSize().offset {
            val progress=(pager.currentPage+pager.currentPageOffsetFraction).coerceIn(0f,1f)
            IntOffset((width.toPx()*progress).toInt(),0)
        }.fillMaxWidth().wrapContentWidth(Alignment.Start)) {
            Box(Modifier.width(width).fillMaxHeight().clip(RoundedCornerShape(28.dp)).background(colors.primary))
        }
        Row {
            listOf("详情","评论").forEachIndexed { i,label ->
                Box(Modifier.weight(1f).heightIn(min=48.dp).clip(RoundedCornerShape(28.dp))
                    .selectable(selected==i,role=androidx.compose.ui.semantics.Role.Tab,onClick={choose(i)}),
                    contentAlignment=Alignment.Center) {
                    Text(label,style=MaterialTheme.typography.titleMedium,
                        color=if (selected==i) colors.onPrimary else colors.onSecondaryContainer)
                }
            }
        }
    }
}

@Composable
internal fun CompanionSheet(item:Title,info:Details,versions:Boolean,stop:String?,limit:(String)->Unit,
                            close:()->Unit,pick:(Title)->Unit,awaitingDetails:Boolean,
                            cachedDetails:PreviewCache<String,Details>) = key(item.page, versions) {
    var selected by remember { mutableStateOf<Title?>(null) }
    val comparisons = remember { PreviewCache<String,Details>(4, 120_000L) }
    val position = rememberLazyListState()
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var official by remember { mutableStateOf(false) }
    var matches by remember { mutableStateOf(emptyList<Title>()) }
    LaunchedEffect(retry,stop,awaitingDetails) {
        if (stop!=null) { loading=false; return@LaunchedEffect }
        loading=true
        // Wait for the original book's work ID before considering name-based matches.
        if (awaitingDetails) return@LaunchedEffect
        error=null
        try {
            val result=Companions.load(item,info,versions)
            official=result.first
            matches=result.second
        } catch (cancel:CancellationException) { throw cancel }
          catch (e:Exception) {
              if (e.accessLimited()) limit(e.readMessage()) else error=e.readMessage()
          }
        finally { loading=false }
    }
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberFullSheetState()) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max=620.dp),state=position,
            contentPadding=PaddingValues(start=18.dp,end=18.dp,bottom=24.dp),
            verticalArrangement=Arrangement.spacedBy(10.dp)) {
            item {
                Text(if (versions) "其他版本" else Companions.creator(item,info)+"的作品",
                    style=MaterialTheme.typography.headlineSmall)
                Text(when {
                    stop!=null -> "仅显示已获取的资料"
                    loading -> "正在查找…"
                    error!=null && versions && Companions.creator(item,info).isBlank() ->
                        "版本页读取失败，缺少作者信息，无法搜索候选版本"
                    error!=null -> "暂时无法取得列表"
                    official -> "豆瓣同一作品下的其他版本"
                    versions -> "按书名和作者匹配，请核对出版社和译者"
                    else -> "按豆瓣返回的署名匹配，可能包含同名作者或导演"
                },style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (versions) item {
                Surface(shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.secondaryContainer) {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Text("当前版本 · "+item.title,style=MaterialTheme.typography.titleMedium)
                        Text(listOf(info.fact("译者").takeIf { it.isNotEmpty() }?.plus(" 译").orEmpty(),
                            info.fact("出版社"),info.fact("出版时间"),info.fact("页数").cleanPages(),
                            info.fact("定价"),info.fact("ISBN")).line(),style=MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (stop!=null) item { Text(stop,color=MaterialTheme.colorScheme.error) }
            else if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            else if (error!=null) item { TextButton(onClick={retry++}) { Text(error.orEmpty()+" · 重试") } }
            else if (matches.isEmpty()) item { Text("当前未找到可核对的条目",Modifier.padding(vertical=14.dp)) }
            items(matches,key={it.page}) { row ->
                Surface(onClick={close();pick(row)},shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                        Poster(row,Modifier.width(62.dp).aspectRatio(.70f))
                        Column(Modifier.weight(1f)) {
                            if (versions && !official) Text("可能相关",style=MaterialTheme.typography.labelMedium,
                                color=MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(row.title,style=MaterialTheme.typography.titleMedium)
                            if (row.subtitle.isNotBlank()) Text(row.subtitle,style=MaterialTheme.typography.bodyMedium)
                            if (row.score.isNotBlank()) Text("★ "+row.score,color=DoubeanTheme.extendedColors.starInk)
                        }
                        if (versions) FilledTonalButton(onClick={ selected=row },
                            contentPadding=PaddingValues(horizontal=14.dp,vertical=8.dp)) {
                            Text("对照")
                        } else Icon(Glyph.ArrowForward,null,Modifier.size(18.dp))
                    }
                }
            }
        }
    }
    // Give the comparison its own back destination. The list stays mounted,
    // preserving scroll and fetched data during predictive back and cancellation.
    selected?.let { other ->
        val showList: () -> Unit = { selected = null }
        ModalBottomSheet(onDismissRequest = showList, sheetState = rememberFullSheetState()) {
            EditionComparison(item, info, other, official, comparisons, cachedDetails, stop, limit,
                change = showList, open = { close(); pick(other) })
        }
    }
}
