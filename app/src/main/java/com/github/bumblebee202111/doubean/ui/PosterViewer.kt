package com.github.bumblebee202111.doubean.ui

import android.content.pm.ActivityInfo
import androidx.activity.compose.PredictiveBackHandler
import coil3.request.crossfade
import kotlinx.coroutines.flow.first
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.*
import androidx.compose.animation.core.*
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.rememberConstraintsSizeResolver
import coil3.BitmapImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import com.github.bumblebee202111.doubean.data.Title

@Composable
internal fun PosterViewer(item: Title, onLoaded: () -> Unit = {}, close: () -> Unit) {
    val window = LocalActivity.current?.window
    val wide = LocalView.current.display?.isWideColorGamut == true
    DisposableEffect(window, wide) {
        val previous = window?.colorMode
        if (wide && window != null) window.colorMode = ActivityInfo.COLOR_MODE_WIDE_COLOR_GAMUT
        onDispose {
            if (wide && previous != null) window.colorMode = previous
        }
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var shift by remember { mutableStateOf(Offset.Zero) }
    val scope = rememberCoroutineScope()
    var drop by remember { mutableFloatStateOf(0f) }
    var motion by remember { mutableStateOf<Job?>(null) }
    val entrance = remember { Animatable(.88f) }
    val back = remember { Animatable(0f) }
    var direction by remember { mutableFloatStateOf(1f) }
    var returning by remember { mutableStateOf(false) }
    var manipulating by remember { mutableStateOf(false) }
    var animating by remember { mutableStateOf(false) }
    fun animateImage(block: suspend () -> Unit) {
        motion?.cancel()
        motion = scope.launch(start=CoroutineStart.UNDISPATCHED) {
            animating = true
            try { block() } finally { animating = false }
        }
    }
    // Back can cancel a pointer stream before its up event, including during snap-back.
    var dragEpoch by remember { mutableIntStateOf(0) }
    PredictiveBackHandler { events ->
        returning = true
        dragEpoch++
        motion?.cancel()
        manipulating = false
        drop = 0f
        try {
            events.collect {
                direction = if (it.swipeEdge == androidx.activity.BackEventCompat.EDGE_RIGHT) -1f else 1f
                back.snapTo(it.progress.coerceIn(0f, 1f))
            }
            close()
        } catch (e: CancellationException) {
            scope.launch(start=CoroutineStart.UNDISPATCHED) {
                back.animateTo(0f, spring(.86f, 500f))
            }
            throw e
        } finally {
            returning = false
        }
    }
    LaunchedEffect(Unit) { entrance.animateTo(1f,spring(.82f,500f)) }
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()
        .motionRate(returning || back.isRunning || entrance.isRunning || manipulating || animating || drop > 0f)
        .graphicsLayer {
        val t = back.value.coerceIn(0f, 1f)
        alpha = (1f - drop/size.height.coerceAtLeast(1f)).coerceIn(.25f,1f) * (1f - .6f*t)
        scaleX = 1f - .23f*t
        scaleY = scaleX
        translationX = direction * size.width * .1f * t
    }.background(Color.Black).safeDrawingPadding()
        .pointerInput(item.page) {
            detectTapGestures(onDoubleTap = { pos ->
                if (returning || back.value>0f) return@detectTapGestures
                val start = scale
                val origin = shift
                val target = if (start > 1f) 1f else 2.5f
                val focus = pos - Offset(size.width*.5f,size.height*.5f)
                val end = focus * (1f-target)
                animateImage {
                    animate(0f,1f,animationSpec=tween(210)) { t,_ ->
                        scale = start + (target-start)*t
                        shift = origin + (end-origin)*t
                        drop = 0f
                    }
                }
            })
        }
        .pointerInput(item.page) {
            awaitEachGesture {
                val first = awaitFirstDown(requireUnconsumed=false)
                if (returning || back.value>0f) return@awaitEachGesture
                motion?.cancel()
                val epoch = dragEpoch
                val speed = VelocityTracker()
                speed.addPosition(first.uptimeMillis,first.position)
                var multi = false
                var moved = false
                var released = false
                try {
                    do {
                        val event = awaitPointerEvent()
                        if (epoch != dragEpoch || returning || back.value>0f) return@awaitEachGesture
                        val touch = event.changes.first()
                        speed.addPosition(touch.uptimeMillis,touch.position)
                        multi = multi || event.changes.size > 1
                        if (multi || (touch.position-first.position).getDistance() > viewConfiguration.touchSlop) moved = true
                        if (moved) {
                            manipulating = true
                            val pan = event.calculatePan()
                            val old = scale
                            scale = (old * event.calculateZoom()).coerceIn(1f,5f)
                            if (!multi && scale == 1f) {
                                drop = (drop+pan.y).coerceAtLeast(0f)
                            } else {
                                drop = 0f
                                val center = event.calculateCentroid(useCurrent=false)
                                if (center != Offset.Unspecified) {
                                    val focus = center - Offset(size.width*.5f,size.height*.5f)
                                    val proposed = (shift-focus)*(scale/old)+focus+pan
                                    val dx = (scale-1f)*size.width/2f
                                    val dy = (scale-1f)*size.height/2f
                                    shift = Offset(proposed.x.coerceIn(-dx,dx),proposed.y.coerceIn(-dy,dy))
                                }
                            }
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                    released = true
                } finally {
                    manipulating = false
                    if (!released) drop = 0f
                }
                if (!multi && (drop > size.height*.20f || drop > 32.dp.toPx() && speed.calculateVelocity().y > 1100.dp.toPx())) {
                    close()
                } else if (drop>0f) animateImage {
                    animate(drop,0f,animationSpec=spring(.84f,440f)) { v,_ -> drop=v.coerceAtLeast(0f) }
                }
            }
        }) {
        Artwork(item, contentDescription = item.title, onLoaded = onLoaded,
            contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale * entrance.value
                scaleY = scaleX
                translationX = shift.x
                translationY = shift.y + drop
            })
        IconButton(onClick = close, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
            Icon(Glyph.Close, "关闭大图", tint = Color.White)
        }
    }
}

private val posterAccents = android.util.LruCache<String,Color>(32)
// Retain only Coil keys for recent public posters, never a second set of bitmaps.
// Detail and zoom can immediately reuse the same URL while decoding at the new size.
private val posterKeys = android.util.LruCache<String,coil3.memory.MemoryCache.Key>(48)

internal fun clearPosterAccents() {
    posterAccents.evictAll()
    posterKeys.evictAll()
}
internal val LocalImageRetry = compositionLocalOf { 0 }
internal val LocalFeedMovement = compositionLocalOf<State<Boolean>?> { null }

internal val LocalPosterTint = compositionLocalOf<MutableState<Color?>?> { null }

@Composable
internal fun Artwork(item: Title, contentDescription: String?, modifier: Modifier, contentScale: ContentScale,
                     unavailable: @Composable (Boolean) -> Unit = {}, onLoaded: () -> Unit = {}) {
    val sources = remember(item.image,item.alternatives) { item.posters }
    // Adding an alternative while the detail fills in must not restart a failed primary.
    val refresh = LocalImageRetry.current
    var index by remember(item.page,item.image) { mutableIntStateOf(0) }
    var lastRefresh by remember(item.page,item.image) { mutableIntStateOf(refresh) }
    if (refresh != lastRefresh) SideEffect {
        lastRefresh = refresh
        if (index >= sources.size) index = 0
    }
    val url = sources.getOrNull(index)
    if (url == null) {
        // Grid cards keep their existing tap target. Only the full-screen viewer owns retry.
        if (contentScale == ContentScale.Fit) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (sources.isEmpty()) Text("暂无图片", color=Color.White)
                else FilledTonalButton(onClick = { index = 0 }) { Text("图片加载失败，点击重试") }
            }
        } else unavailable(sources.isNotEmpty())
        return
    }
    key(url) {
        val tint = LocalPosterTint.current
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        val size = rememberConstraintsSizeResolver()
        val cached = remember(url,tint) { if (tint != null) posterAccents.get(url) else null }
        val moving = LocalFeedMovement.current
        // Snapshot once per decode. Starting or ending a fling must not restart a request.
        val model = remember(context, url, tint, size, cached, contentScale) {
            ImageRequest.Builder(context).data(url).size(size)
                .apply {
                    if (moving?.value == true) crossfade(false)
                    if (tint != null || contentScale == ContentScale.Fit) {
                        posterKeys.get(url)?.let { placeholderMemoryCacheKey(it) }
                    }
                }
                .allowHardware(tint == null || cached != null)
                .build()
        }
        AsyncImage(model = model, contentDescription = contentDescription, modifier = modifier.then(size),
            onSuccess = { loaded ->
                loaded.result.memoryCacheKey?.let { posterKeys.put(url,it) }
                onLoaded()
                val bitmap = (loaded.result.image as? BitmapImage)?.bitmap
                if (tint != null && cached != null) tint.value = cached
                else if (tint != null && bitmap != null && bitmap.config != android.graphics.Bitmap.Config.HARDWARE) {
                    scope.launch {
                        if (moving != null) snapshotFlow { moving.value }.first { !it }
                        tint.value = withContext(Dispatchers.Default) {
                            posterAccents.get(url)?.let { return@withContext it }
                            if (bitmap.isRecycled) return@withContext null
                            var best = 0f
                            var accent: Color? = null
                            val hsv = FloatArray(3)
                            for (i in 1..8) for (j in 1..8) {
                                val px = bitmap.getPixel(bitmap.width * i / 9, bitmap.height * j / 9)
                                android.graphics.Color.colorToHSV(px,hsv)
                                // Ignore transparent edges and very bright highlights.
                                if (android.graphics.Color.alpha(px)<200) continue
                                val weight = hsv[1] * (1f-kotlin.math.abs(hsv[2]-.68f))
                                if (weight > best) { best = weight; accent = Color(px) }
                            }
                            accent?.also { posterAccents.put(url,it) }
                        }
                    }
                }
            },
            contentScale = contentScale, onError = {
                if (sources.getOrNull(index) == url) index++
            })
    }
}
