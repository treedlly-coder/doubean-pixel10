package com.github.bumblebee202111.doubean

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.memory.MemoryCache
import coil3.request.crossfade
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.github.bumblebee202111.doubean.data.Catalog
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers

class DoubeanApplication : Application(), SingletonImageLoader.Factory {
    @Volatile private var artworkCache: MemoryCache? = null

    // Do not initialize Coil, touch disk or clear account state when trimming public images.
    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        val cache = artworkCache ?: return
        when {
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND || level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> cache.clear()
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> cache.trimToSize(cache.maxSize / 3)
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> cache.trimToSize(cache.maxSize / 2)
        }
    }

    // Local artwork and a warm image cache need no HTTP stack on the first frame.
    private val mediaClient by lazy {
        Catalog.client.newBuilder()
            .callTimeout(15, TimeUnit.SECONDS)
            .addNetworkInterceptor { chain ->
                val request = chain.request()
                val host = request.url.host
                if (host.endsWith(".doubanio.com") || host.endsWith(".douban.com")) {
                    val site = if (request.url.encodedPath.contains("/book/")) "book" else "movie"
                    chain.proceed(request.newBuilder()
                        .header("Referer", "https://$site.douban.com/")
                        .header("Accept", "image/webp,image/jpeg,image/png,image/*;q=0.8")
                        .header("User-Agent", Catalog.userAgent)
                        .build())
                } else chain.proceed(request)
            }.build()
    }

    override fun newImageLoader(context: Context): ImageLoader =
        ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder().maxSizeBytes(minOf(48L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 7)).build()
                    .also { artworkCache = it }
            }
            // Bound decoder work independently of the network queue on fast flings.
            .decoderCoroutineContext(Dispatchers.Default.limitedParallelism(3))
            .crossfade(130)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { mediaClient })) }
            .build()
}
