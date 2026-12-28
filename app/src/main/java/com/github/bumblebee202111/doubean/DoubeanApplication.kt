package com.github.bumblebee202111.doubean

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class DoubeanApplication : Application(), SingletonImageLoader.Factory {
    override fun newImageLoader(context: Context): ImageLoader {
        val client = OkHttpClient.Builder()
            .callTimeout(15, TimeUnit.SECONDS)
            .addNetworkInterceptor { chain ->
                val request = chain.request()
                val host = request.url.host
                if (host.endsWith(".doubanio.com") || host.endsWith(".douban.com")) {
                    val site = if (request.url.encodedPath.contains("/book/")) "book" else "movie"
                    chain.proceed(request.newBuilder()
                        .header("Referer", "https://$site.douban.com/")
                        .header("Accept", "image/webp,image/jpeg,image/png,image/*;q=0.8")
                        .header("User-Agent", "Doubean/0.22.0 (Android; public catalog)")
                        .build())
                } else chain.proceed(request)
            }.build()
        return ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { client })) }
            .build()
    }
}
