package com.github.bumblebee202111.doubean.ui

import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.github.bumblebee202111.doubean.core.theme.DoubeanTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.bumblebee202111.doubean.data.*
import kotlinx.coroutines.CancellationException

@Composable
internal fun Article(subject:Title, article:OpenArticle, foreground:Boolean, restriction:String?,
                     toolsVisible:Boolean, showTools:(Boolean)->Unit,
                     limit:(String)->Unit, original:()->Unit) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val prefs = remember(context) { context.getSharedPreferences("appearance",0) }
    var size by remember { mutableIntStateOf(prefs.getInt("article_size",1).coerceIn(0,3)) }
    var airy by remember { mutableStateOf(prefs.getBoolean("article_airy",false)) }
    fun resize(n:Int) {
        view.feedback(Feedback.Light)
        size=n.coerceIn(0,3)
        prefs.edit().putInt("article_size",size).apply()
    }
    val review = article.review
    val paragraphs = article.blocks
    val failure = article.error ?: restriction
    // Do not mount a restored list against the temporary header/placeholder rows.
    val list = remember(article, paragraphs) {
        val (index, offset) = paragraphs?.let {
            article.spot.restore(it, review, notice = failure != null)
        } ?: (0 to 0)
        LazyListState(index, offset)
    }
    if (paragraphs != null) DisposableEffect(list) {
        onDispose {
            // Read the actual layout key, not a header count captured before
            // a late access notice inserted another row above the text.
            list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == list.firstVisibleItemIndex }?.let {
                article.spot.save(paragraphs, it.key as? Int ?: -1, list.firstVisibleItemScrollOffset)
            }
        }
    }
    var reload by remember(article) { mutableIntStateOf(0) }
    LaunchedEffect(article, foreground, restriction, reload) {
        if (!foreground || restriction != null || article.blocks != null || article.error != null)
            return@LaunchedEffect
        try { article.blocks = DetailsSource.read(subject, review) }
        catch (cancel: CancellationException) { throw cancel }
        catch (e: Exception) {
            article.error = e.readMessage()
            if (e.accessLimited()) limit(e.readMessage())
        }
    }
    val visible by rememberUpdatedState(toolsVisible)
    val toggle by rememberUpdatedState(showTools)
    val threshold = with(LocalDensity.current) { 24.dp.toPx() }
    val motion = remember(list,threshold) {
        object : NestedScrollConnection {
            var traveled=0f
            override fun onPostScroll(consumed:Offset, available:Offset, source:NestedScrollSource):Offset {
                if (source!=NestedScrollSource.UserInput) return Offset.Zero
                if (consumed.y*traveled<0f) traveled=0f
                traveled+=consumed.y
                if (!list.canScrollBackward || traveled>threshold) toggle(true)
                else if (traveled < -threshold) toggle(false)
                return Offset.Zero
            }
        }
    }
    val ink=MaterialTheme.colorScheme
    val bodyInk = if (DoubeanTheme.isDark) lerp(ink.onSurface, Color(0xFFC9BDAE), .38f) else ink.onSurface
    LinearProgressIndicator(progress={
        val count=list.layoutInfo.totalItemsCount
        if (count==0 || paragraphs==null) 0f else if (!list.canScrollForward) 1f
        else list.firstVisibleItemIndex.toFloat()/count
    },modifier=Modifier.fillMaxWidth())
    androidx.compose.animation.AnimatedVisibility(visible=toolsVisible) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=12.dp), horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            TextButton(enabled=size>0,onClick={resize(size-1)}) { Text("小字") }
            TextButton(enabled=size<3,onClick={resize(size+1)}) { Text("大字") }
            TextButton(onClick={
                view.feedback(Feedback.Light)
                airy=!airy
                prefs.edit().putBoolean("article_airy",airy).apply()
            }) { Text(if (airy) "行距宽松" else "行距适中") }
            TextButton(onClick=original) { Text("原文") }
        }
    }
    LazyColumn(state=list, modifier=Modifier.widthIn(max=640.dp).fillMaxSize().motionRate(list.isScrollInProgress).nestedScroll(motion)
        .pointerInput(review.id) {
            // Observe short, unconsumed taps. Text selection and flings keep priority.
            awaitEachGesture {
                val down=awaitFirstDown(requireUnconsumed=true)
                val up=waitForUpOrCancellation()
                if (up!=null && up.uptimeMillis-down.uptimeMillis < viewConfiguration.longPressTimeoutMillis &&
                    (up.position-down.position).getDistance() < viewConfiguration.touchSlop) toggle(!visible)
            }
        },contentPadding=PaddingValues(horizontal=20.dp,vertical=16.dp),
        verticalArrangement=Arrangement.spacedBy(if (airy) 20.dp else 14.dp)) {
        item(key="heading") {
            Text(review.heading,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold,
                lineHeight=34.sp)
        }
        if (review.author.isNotBlank()) item(key="author") { Text(review.author,color=ink.primary,style=MaterialTheme.typography.titleSmall) }
        if (failure != null) item(key="notice") {
            Text(failure,color=ink.onSurfaceVariant)
            if (restriction == null && paragraphs == null) TextButton(onClick={article.error=null; reload++}) { Text("重试") }
        } else if (paragraphs==null) item { ReadingPlaceholder() }
        itemsIndexed(paragraphs.orEmpty(), key={ index,_ -> index }, contentType={ _,block -> block.kind }) { _,block ->
            val body = (15+size*2).sp
            val height = (26+size*3+if (airy) 5 else 0).sp
            SelectionContainer {
                when (block.kind) {
                    BlockKind.HEADING -> Text(block.text,Modifier.padding(top=8.dp),
                        fontSize=(18+size*2).sp,lineHeight=height,fontWeight=FontWeight.Bold)
                    BlockKind.QUOTE -> Surface(shape=RoundedCornerShape(16.dp),color=ink.surfaceContainer) {
                        Text(block.text,Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=13.dp),
                            fontSize=body,lineHeight=height,color=ink.onSurfaceVariant)
                    }
                    BlockKind.TEXT -> Text(block.text,color=bodyInk,style=MaterialTheme.typography.bodyLarge,fontSize=body,lineHeight=height)
                }
            }
        }
    }
}
