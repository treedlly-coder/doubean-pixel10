package com.github.bumblebee202111.doubean.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.github.bumblebee202111.doubean.data.*
import com.github.bumblebee202111.doubean.core.theme.DoubeanTheme
import kotlinx.coroutines.*

// Evaluate the actual tinted surface, including user-supplied dynamic colors.
internal fun readableInk(preferred: Color, surface: Color, minimum: Float = 4.5f): Color {
    val bg = surface.luminance() + .05f
    val fg = preferred.luminance() + .05f
    return when {
        maxOf(fg, bg) >= minimum * minOf(fg, bg) -> preferred
        bg * bg >= .0525f -> Color.Black
        else -> Color.White
    }
}

@Composable
private fun BookChoice(item:Title, slot:Int, modifier:Modifier, select:(Title)->Unit, compact:Boolean=false) {
    val colors=MaterialTheme.colorScheme
    val brand=DoubeanTheme.extendedColors
    val main=slot==0
    val base=when(slot) {
        0 -> colors.secondaryContainer
        1 -> colors.tertiaryContainer
        else -> colors.primaryContainer
    }
    val ink = when (slot) {
        0 -> colors.onSecondaryContainer
        1 -> colors.onTertiaryContainer
        else -> colors.onPrimaryContainer
    }
    val count=ratingCountText(item.votes)
    val scale=LocalDensity.current.fontScale
    val tint=remember(item.image) { mutableStateOf<Color?>(null) }
    val paint by animateColorAsState(lerp(base,tint.value ?: base,.055f),label="书封取色")
    val shape=if (main) RoundedCornerShape(28.dp,52.dp,28.dp,28.dp) else MaterialTheme.shapes.extraLargeIncreased
    Surface(onClick={ select(item) },modifier=modifier,shape=shape,color=paint,
        contentColor=readableInk(ink,paint)) {
        CompositionLocalProvider(LocalPosterTint provides tint) {
            if (main && !compact) Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().padding(horizontal=14.dp,vertical=12.dp),
                    verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text("今日推荐",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Black,
                        maxLines=1,overflow=TextOverflow.Ellipsis)
                    Box(Modifier.fillMaxWidth().weight(1f),contentAlignment=Alignment.Center) {
                        Poster(item,LocalTransition.current(item.page,Modifier.fillMaxHeight(.90f).aspectRatio(.69f)
                            .rotate(-6f).shadow(5.dp,RoundedCornerShape(10.dp))))
                    }
                    Text(item.title,LocalTransition.current(item.page+"#title",Modifier),style=MaterialTheme.typography.titleMedium,
                        fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
                    val author=item.subtitle.substringBefore('/').substringBefore('\n').trim()
                    if (author.isNotEmpty() || count.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                            horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                            if (author.isNotEmpty()) Text(author,Modifier.weight(1f),style=MaterialTheme.typography.bodySmall,
                                maxLines=1,overflow=TextOverflow.Ellipsis)
                            if (count.isNotEmpty() && (author.isEmpty() || scale<=1.3f)) {
                                Text(count,modifier=Modifier.scoreTap(item),style=MaterialTheme.typography.labelMedium,maxLines=1)
                            }
                        }
                        if (count.isNotEmpty() && author.isNotEmpty() && scale>1.3f) {
                            Text(count,modifier=Modifier.scoreTap(item),style=MaterialTheme.typography.labelMedium,maxLines=1)
                        }
                    }
                }
                if (item.score.isNotBlank()) Box(Modifier.align(Alignment.TopEnd).padding(top=30.dp,end=10.dp).scoreTap(item)) {
                    Rosette(brand.ratingBadge,46.dp) {
                        Text(item.score,color=brand.onRatingBadge,fontWeight=FontWeight.Bold,
                            fontSize=with(LocalDensity.current) { 16.dp.toSp() },maxLines=1)
                    }
                }
            } else Row(Modifier.fillMaxSize().padding(10.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Box(Modifier.fillMaxWidth(.39f).fillMaxHeight(),contentAlignment=Alignment.Center) {
                    Poster(item,LocalTransition.current(item.page,Modifier.widthIn(max=92.dp).aspectRatio(.68f)))
                }
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    Text(item.title,LocalTransition.current(item.page+"#title",Modifier),
                        style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
                    if (item.score.isNotBlank()) Column(Modifier.scoreTap(item), verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Icon(Glyph.Star,null,Modifier.size(17.dp),tint=readableInk(brand.ratingStar,paint,3f))
                            Text(" "+item.score,style=MaterialTheme.typography.labelLarge,maxLines=1)
                        }
                        if (count.isNotEmpty() && scale<=1.3f) {
                            Text(count,style=MaterialTheme.typography.labelMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                        }
                    } else if (count.isNotEmpty()) {
                        Text(count+"评价",style=MaterialTheme.typography.labelMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
internal fun heroHeight(book:Boolean):androidx.compose.ui.unit.Dp {
    val screen=LocalConfiguration.current
    val scale=LocalDensity.current.fontScale.coerceIn(1f,2f)
    return if (screen.screenHeightDp<520 && (!book || screen.screenWidthDp>=600))
        (128+96*(scale-1.55f).coerceAtLeast(0f)).dp
    else ((if (book) 264 else 220)*scale).dp
}

@Composable
internal fun BookShowcase(books:List<Title>,select:(Title)->Unit) {
    val window=LocalConfiguration.current
    if (window.screenHeightDp<520 && window.screenWidthDp>=600) {
        Row(Modifier.fillMaxWidth().height(heroHeight(true)),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            books.forEachIndexed { i,book ->
                BookChoice(book,i,Modifier.weight(1f).fillMaxHeight(),select,compact=true)
            }
        }
        return
    }
    Row(Modifier.fillMaxWidth().height(heroHeight(true)),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        BookChoice(books.first(),0,Modifier.weight(1.04f).fillMaxHeight(),select)
        if (books.size>1) Column(Modifier.weight(1f).fillMaxHeight(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            books.drop(1).forEachIndexed { i,book ->
                BookChoice(book,i+1,Modifier.weight(1f).fillMaxWidth(),select)
            }
        }
    }
}

@Composable
internal fun Featured(rows:List<Title>,state:PagerState,discovery:Discovery,ready:Boolean,refresh:Int,select:(Title)->Unit) {
    val colors=MaterialTheme.colorScheme
    val compact=LocalConfiguration.current.screenHeightDp<520
    Box(Modifier.fillMaxWidth().height(heroHeight(false)).clip(RoundedCornerShape(28.dp))
        .background(colors.primary)) {
        HorizontalPager(state,Modifier.fillMaxSize()) { index ->
            val item=rows.getOrNull(index) ?: return@HorizontalPager
            val accent=remember(item.image) { mutableStateOf<Color?>(null) }
            val tone by animateColorAsState(lerp(Color.Black,accent.value ?: colors.primary,.30f),label="剧照取色")
            // Only the lead tile can request a still. No carousel prefetch or polling.
            var scene by remember(item.page) { mutableStateOf(discovery.scenes[item.page]) }
            val leadVisible=index==0 && state.settledPage==0
            LaunchedEffect(item.page,leadVisible,ready,refresh) {
                if (!ready || !leadVisible || discovery.scenes.containsKey(item.page) || discovery.gate.blocked || discovery.lastAttempt==item.page) return@LaunchedEffect
                delay(750)
                if (discovery.gate.blocked) return@LaunchedEffect
                val photo=try { DetailsSource.featureStill(item) }
                    catch (cancel:CancellationException) { throw cancel }
                    catch (e:Exception) {
                        discovery.lastAttempt=item.page
                        discovery.gate.failed(e)
                        return@LaunchedEffect
                    }
                if (discovery.scenes.size>=8) discovery.scenes.remove(discovery.scenes.keys.first())
                discovery.scenes[item.page]=photo
                scene=photo
            }
            Box(Modifier.fillMaxSize().clickable { select(item) }) {
                // Do not keep a full-size poster behind an opaque still.
                var failed by remember(item.page,scene,refresh) { mutableStateOf(false) }
                if (scene==null || failed) Artwork(item,null,Modifier.fillMaxSize(),ContentScale.Crop)
                else AsyncImage(scene,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop,
                    onError={ failed=true })
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(tone,tone.copy(alpha=.85f),tone.copy(alpha=.32f)))))
                Row(Modifier.fillMaxSize().padding(start=18.dp,end=18.dp,top=if (compact) 6.dp else 14.dp,bottom=if (compact) 20.dp else 28.dp),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(if (compact) 2.dp else 8.dp)) {
                        if (!compact) Text("今日推荐",style=MaterialTheme.typography.labelLarge,color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis)
                        Text(item.title,LocalTransition.current(item.page+"#title",Modifier),
                            style=if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold,
                            maxLines=if (compact) 1 else 2,overflow=TextOverflow.Ellipsis,color=Color.White)
                        val line=listOfNotNull(item.score.takeIf { it.isNotBlank() }?.let { "★ "+it } ?: "暂无评分".takeIf { item.votes>0 },item.year.takeIf { it.isNotEmpty() }).joinToString("  ·  ")
                        if (line.isNotEmpty()) Column(Modifier.scoreTap(item), verticalArrangement=Arrangement.spacedBy(4.dp)) {
                            Text(line,color=Color(0xFFFFDF91),style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                            if (item.votes>0 && (!compact || LocalDensity.current.fontScale<=1.3f)) {
                                Text(remember(item.votes) { ratingCountText(item.votes) },color=Color.White,style=MaterialTheme.typography.labelMedium,maxLines=1)
                            }
                        }
                    }
                    CompositionLocalProvider(LocalPosterTint provides accent) {
                        Box(Modifier.fillMaxWidth(.34f).fillMaxHeight(),contentAlignment=Alignment.Center) {
                            Poster(item,LocalTransition.current(item.page,Modifier.widthIn(max=142.dp).aspectRatio(.68f)
                                .shadow(6.dp,RoundedCornerShape(12.dp))))
                        }
                    }
                }
            }
        }
        if (rows.size>1) Row(Modifier.align(Alignment.BottomCenter).padding(10.dp),
            horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            repeat(rows.size) { i ->
                val active=i==state.currentPage
                val width by animateDpAsState(if (active) 19.dp else 6.dp,label="海报位置")
                Box(Modifier.size(width,6.dp).background(if(active) Color(0xFFFFDF91) else Color.White.copy(alpha=.54f),RoundedCornerShape(50)))
            }
        }
    }
}
