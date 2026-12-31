package com.github.bumblebee202111.doubean.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import com.github.bumblebee202111.doubean.core.theme.DoubeanTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.github.bumblebee202111.doubean.data.*
import kotlinx.coroutines.CancellationException

@Composable
internal fun PersonSheet(who:PersonRef,stop:String?,limit:(String)->Unit,close:()->Unit,pick:(Title)->Unit) = key(who) {
    var profile by remember { mutableStateOf<Biography?>(null) }
    var feed by remember { mutableStateOf(SearchFeed()) }
    var busy by remember { mutableStateOf(true) }
    var problem by remember { mutableStateOf<String?>(null) }
    var request by remember { mutableIntStateOf(0) }
    var expanded by remember { mutableStateOf(false) }
    var order by remember { mutableIntStateOf(0) }
    var candidates by remember { mutableStateOf(false) }
    val position=rememberLazyListState()
    LaunchedEffect(request,stop) {
        if (stop!=null) { busy=false; return@LaunchedEffect }
        busy=true
        problem=null
        try {
            if (profile==null) profile=try { People.biography(who) }
            catch (e:CancellationException) { throw e }
            catch (e:Exception) {
                if (e.accessLimited()) throw e
                Biography()
            }
            val offset=feed.next ?: return@LaunchedEffect
            feed=feed.append(SubjectSearch.page(who.book,who.name,offset))
        } catch (e:CancellationException) { throw e }
          catch (e:Exception) {
              if (e.accessLimited()) limit(e.readMessage()) else problem=e.readMessage()
          }
        finally { busy=false }
    }
    val bio=profile
    val intro=bio?.bio.orEmpty().ifBlank { who.intro }
    val photo=who.avatar ?: bio?.portrait
    val colors=MaterialTheme.colorScheme
    val (matches,others)=remember(feed,bio,order) {
        val names=listOf(who.name,bio?.alias.orEmpty())
        val list=feed.rows.filter { it.page!=who.origin?.page }
        val sorted=when (order) {
            1 -> list.sortedByDescending { it.releaseYear ?: 0 }
            2 -> list.sortedByDescending { it.score.toDoubleOrNull() ?: 0.0 }
            else -> list
        }
        sorted.partition { Companions.creditMatch(it,names,who.role) }
    }
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberFullSheetState()) {
        LazyColumn(Modifier.fillMaxWidth().fillMaxHeight(.93f),state=position,
            contentPadding=PaddingValues(start=20.dp,end=20.dp,bottom=30.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            item("identity") {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)) {
                    Box(Modifier.size(78.dp).clip(CircleShape).background(colors.secondaryContainer),contentAlignment=Alignment.Center) {
                        Text(who.name.take(1),style=MaterialTheme.typography.headlineMedium,color=colors.onSecondaryContainer)
                        if (stop==null && photo!=null) AsyncImage(photo,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(who.role,color=colors.primary,style=MaterialTheme.typography.labelLarge)
                        Text(who.name,style=MaterialTheme.typography.headlineSmall)
                        val alias=bio?.alias.orEmpty().ifBlank { who.hint?.alias.orEmpty() }
                        if (alias.isNotBlank() && alias!=who.name) Text(alias,color=colors.onSurfaceVariant)
                    }
                    TextButton(onClick=close) { Text("关闭") }
                }
            }
            who.origin?.let { item("origin"){Text("来自《${it.title}》",style=MaterialTheme.typography.labelLarge,color=colors.primary)} }
            if (!bio?.info.isNullOrBlank()) item("facts") { Text(bio.info,style=MaterialTheme.typography.bodyMedium) }
            if (intro.isNotBlank()) item("bio") {
                Surface(shape=MaterialTheme.shapes.large,color=colors.surfaceContainerHigh,
                    onClick={expanded=!expanded}) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(intro,maxLines=if (expanded) Int.MAX_VALUE else 4,overflow=TextOverflow.Ellipsis,lineHeight=25.sp)
                        Text(if (expanded) "收起简介" else "展开简介",color=colors.primary,style=MaterialTheme.typography.labelLarge)
                    }
                }
            }
            if (stop!=null) item("restriction") { Text(stop,color=colors.error) }
            item("works") {
                Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text("相关作品",style=MaterialTheme.typography.titleLarge)
                    val sortView = androidx.compose.ui.platform.LocalView.current
                    Segments(listOf("相关度","按年份","按评分"),order) {
                        if (order != it) sortView.feedback(Feedback.Selection)
                        order=it
                    }
                    Text("按已加载的署名匹配 · ${matches.size} 部，可能有同名或遗漏",color=colors.onSurfaceVariant,
                        style=MaterialTheme.typography.labelMedium)
                }
            }
            items(matches,key={ it.page }) { PersonWork(it,pick) }
            if (others.isNotEmpty()) {
                item("uncertain") {
                    TextButton(onClick={candidates=!candidates}) {
                        Text(if (candidates) "收起候选" else "查看署名未确认的候选（${others.size}）")
                    }
                }
                if (candidates) items(others,key={ it.page }) { PersonWork(it,pick) }
            }
            if (stop==null) item("tail") {
                when {
                    busy -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    problem!=null -> TextButton(onClick={request++}) { Text(problem.orEmpty()+" · 重试") }
                    feed.next!=null -> FilledTonalButton(onClick={request++}) { Text("继续查找作品") }
                    feed.rows.isEmpty() -> Text("暂无可显示的作品")
                    feed.limited -> Text("只取得部分结果")
                }
            }
        }
    }
}

@Composable
private fun PersonWork(work:Title,pick:(Title)->Unit) {
    Surface(onClick={ pick(work) },shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.fillMaxWidth().padding(10.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Poster(work,Modifier.width(60.dp).aspectRatio(.68f))
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text(work.title,style=MaterialTheme.typography.titleMedium)
                Text(listOfNotNull(work.section.title,work.releaseYear?.toString()).joinToString("  ·  "),
                    style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
                if (work.score.isNotBlank()) Text("★ "+work.score,style=MaterialTheme.typography.labelLarge,
                    color=DoubeanTheme.extendedColors.starInk)
                Text(work.subtitle,maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall)
            }
        }
    }
}
