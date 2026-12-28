package com.github.bumblebee202111.doubean.ui

import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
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
import coil3.BitmapImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import com.github.bumblebee202111.doubean.data.Title

@Composable
internal fun PosterViewer(item: Title, close: () -> Unit) {
    val window = LocalActivity.current?.window
    val wide = LocalView.current.display?.isWideColorGamut == true
    DisposableEffect(window, wide) {
        val previous = window?.colorMode
        if (wide && window != null) window.colorMode = ActivityInfo.COLOR_MODE_WIDE_COLOR_GAMUT
        onDispose {
            if (wide && previous != null && window != null) window.colorMode = previous
        }
    }
    BackHandler(onBack = close)
    var scale by remember { mutableFloatStateOf(1f) }
    var shift by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()
        .pointerInput(item.page) {
            detectTransformGestures { _, pan, zoom, _ ->
                scale = (scale * zoom).coerceIn(1f, 4f)
                val dx = (scale - 1f) * size.width / 2f
                val dy = (scale - 1f) * size.height / 2f
                shift = Offset((shift.x + pan.x).coerceIn(-dx, dx), (shift.y + pan.y).coerceIn(-dy, dy))
            }
        }) {
        Artwork(item, contentDescription = item.title,
            contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = shift.x
                translationY = shift.y
            })
        IconButton(onClick = close, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
            Icon(Icons.Rounded.Close, "关闭大图", tint = Color.White)
        }
    }
}

internal val LocalPosterTint = compositionLocalOf<MutableState<Color?>?> { null }

@Composable
internal fun Artwork(item: Title, contentDescription: String?, modifier: Modifier, contentScale: ContentScale) {
    val sources = remember(item) { item.posters }
    var index by remember(sources) { mutableIntStateOf(0) }
    val url = sources.getOrNull(index) ?: return
    key(url) {
        val tint = LocalPosterTint.current
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        val model: Any = remember(url, tint) {
            if (tint == null) url else ImageRequest.Builder(context).data(url).allowHardware(false).build()
        }
        AsyncImage(model = model, contentDescription = contentDescription, modifier = modifier,
            onSuccess = { loaded ->
                val bitmap = (loaded.result.image as? BitmapImage)?.bitmap
                if (tint != null && bitmap != null && bitmap.config != android.graphics.Bitmap.Config.HARDWARE) {
                    scope.launch {
                        tint.value = withContext(Dispatchers.Default) {
                            var best = 0f
                            var accent: Color? = null
                            val hsv = FloatArray(3)
                            for (i in 1..8) for (j in 1..8) {
                                val px = bitmap.getPixel(bitmap.width * i / 9, bitmap.height * j / 9)
                                android.graphics.Color.colorToHSV(px,hsv)
                                val weight = hsv[1] * hsv[2]
                                if (weight > best) { best = weight; accent = Color(px) }
                            }
                            accent
                        }
                    }
                }
            },
            contentScale = contentScale, onError = {
                if (sources.getOrNull(index) == url) index++
            })
    }
}
