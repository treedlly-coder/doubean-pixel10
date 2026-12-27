package com.github.bumblebee202111.doubean.core.network

import android.content.Context
import coil3.ImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.github.bumblebee202111.doubean.BuildConfig
import com.github.bumblebee202111.doubean.core.network.model.NetworkApiError
import com.github.bumblebee202111.doubean.core.network.model.NetworkSubject
import com.github.bumblebee202111.doubean.core.network.model.NetworkSubjectModule
import com.github.bumblebee202111.doubean.core.network.model.NetworkSubjectWithInterest
import com.github.bumblebee202111.doubean.core.network.model.NetworkSubjectWithRank
import com.github.bumblebee202111.doubean.core.network.model.NetworkSubjectWithRankAndInterest
import com.github.bumblebee202111.doubean.core.network.model.NetworkUnknownSubject
import com.github.bumblebee202111.doubean.core.network.model.NetworkUnknownSubjectWithInterest
import com.github.bumblebee202111.doubean.core.network.model.NetworkUnknownSubjectWithRank
import com.github.bumblebee202111.doubean.core.network.model.NetworkUnknownSubjectWithRankAndInterest
import com.github.bumblebee202111.doubean.core.network.model.common.NetworkFeedContent
import com.github.bumblebee202111.doubean.core.network.model.subject.elessar.NetworkElessarModule
import com.github.bumblebee202111.doubean.model.ApiError
import com.github.bumblebee202111.doubean.util.AppAndDeviceInfoProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.cookies.CookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.plus
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
class NetworkModule {

    @Singleton
    @Provides
    fun provideJson(): Json = createDoubeanJson()

    @Singleton
    @Provides
    fun provideCookieStorage(
        resettableCookiesStorage: ResettableCookiesStorage,
    ): CookiesStorage = resettableCookiesStorage

    @Singleton
    @Provides
    fun provideHttpClient(
        json: Json,
        cookiesStorage: CookiesStorage,
        authTokenStore: AuthTokenStore,
        appAndDeviceInfoProvider: AppAndDeviceInfoProvider,
    ): HttpClient {
        fun signRequest(original: Request, token: String?, udid: String): Request {
            val reqBuilder = original.newBuilder()
                .header("User-Agent", appAndDeviceInfoProvider.getFrodoUserAgent(udid))

            val isFrodoApi = original.url.host == FrodoApiConfig.FRODO_HOST &&
                original.url.encodedPath.startsWith("/api/v2/")

            if (isFrodoApi) {
                if (!token.isNullOrBlank()) {
                    reqBuilder.header("Authorization", "Bearer $token")
                } else {
                    reqBuilder.removeHeader("Authorization")
                }
                val ts = System.currentTimeMillis() / 1000L
                val sig = FrodoApiConfig.signRequest(
                    method = original.method,
                    encodedPath = original.url.encodedPath,
                    accessToken = token,
                    timestampSeconds = ts,
                )
                val signedUrl = original.url.newBuilder()
                    .setQueryParameter("apikey", FrodoApiConfig.API_KEY)
                    .setQueryParameter("udid", udid)
                    .setQueryParameter("os_rom", appAndDeviceInfoProvider.rom)
                    .setQueryParameter("channel", FrodoApiConfig.CHANNEL)
                    .setQueryParameter("_ts", ts.toString())
                    .setQueryParameter("_sig", sig)
                    .build()
                reqBuilder.url(signedUrl)
            }
            return reqBuilder.build()
        }

        val frodoInterceptor = Interceptor { chain ->
            val original = chain.request()
            val udid = appAndDeviceInfoProvider.getUdidBlocking()
            val tokenUsed = authTokenStore.accessToken
            val isFrodoApi = original.url.host == FrodoApiConfig.FRODO_HOST &&
                original.url.encodedPath.startsWith("/api/v2/")

            val initialResponse = chain.proceed(signRequest(original, tokenUsed, udid))
            if (!isFrodoApi || tokenUsed.isNullOrBlank() || initialResponse.code != 401) {
                return@Interceptor initialResponse
            }

            val shouldRefresh = runCatching {
                val peekText = initialResponse.peekBody(ERROR_BODY_PEEK_BYTES).string()
                val apiError = json.decodeFromString(NetworkApiError.serializer(), peekText)
                apiError.code in AUTH_REFRESH_ERROR_CODES
            }.getOrDefault(false)

            if (!shouldRefresh) {
                return@Interceptor initialResponse
            }

            val refreshedToken = runBlocking {
                authTokenStore.onUnauthorized?.invoke(tokenUsed)
            }
            if (refreshedToken.isNullOrBlank()) {
                return@Interceptor initialResponse
            }

            initialResponse.close()
            // Re-sign from the original unsigned request with fresh _ts and _sig incorporating new token
            chain.proceed(signRequest(original, refreshedToken, udid))
        }

        return HttpClient(OkHttp) {
            expectSuccess = true
            engine {
                config {
                    connectTimeout(15, TimeUnit.SECONDS)
                    readTimeout(25, TimeUnit.SECONDS)
                    writeTimeout(25, TimeUnit.SECONDS)
                    addInterceptor(frodoInterceptor)
                    if (BuildConfig.DEBUG) {
                        addInterceptor(
                            HttpLoggingInterceptor().apply {
                                level = HttpLoggingInterceptor.Level.BASIC
                                redactHeader("Authorization")
                                redactHeader("Cookie")
                            }
                        )
                    }
                }
            }
            install(ContentNegotiation) {
                json(json)
            }
            install(HttpCookies) {
                storage = cookiesStorage
            }
        }
    }

    @Provides
    @Singleton
    fun imageLoader(
        @ApplicationContext application: Context,
        appAndDeviceInfoProvider: AppAndDeviceInfoProvider,
    ): ImageLoader =
        ImageLoader.Builder(application)
            .components {
                add(
                    OkHttpNetworkFetcherFactory(
                        callFactory = {
                            OkHttpClient.Builder().addInterceptor { chain ->
                                return@addInterceptor chain.proceed(
                                    chain.request().newBuilder()
                                        .addHeader(
                                            "User-Agent",
                                            appAndDeviceInfoProvider.getImageUA()
                                        ).build()
                                )
                            }.build()
                        }
                    )
                )
            }
            .build()

    private fun AppAndDeviceInfoProvider.getImageUA(): String {
        val udid = getUdidBlocking()
        return "api-client/$apiClient com.douban.frodo/$doubanVersion Android/$android product/$product vendor/$vendor model/$model brand/$brand  rom/$rom  network/$network  udid/$udid  platform/$platform udid/$udid"
    }

    companion object {
        private const val ERROR_BODY_PEEK_BYTES = 4096L
        private val AUTH_REFRESH_ERROR_CODES = setOf(
            ApiError.INVALID_ACCESS_TOKEN,
            ApiError.ACCESS_TOKEN_HAS_EXPIRED,
        )

        fun createDoubeanJson(): Json =
            Json {
                ignoreUnknownKeys = true
                explicitNulls = false
                coerceInputValues = true
                serializersModule += SerializersModule {
                    polymorphicDefaultDeserializer(
                        NetworkFeedContent::class
                    ) {
                        NetworkFeedContent.Unknown.serializer()
                    }
                    polymorphicDefaultDeserializer(
                        NetworkSubject::class
                    ) {
                        NetworkUnknownSubject.serializer()
                    }
                    polymorphicDefaultDeserializer(
                        NetworkSubjectWithInterest::class
                    ) {
                        NetworkUnknownSubjectWithInterest.serializer()
                    }
                    polymorphicDefaultDeserializer(
                        NetworkSubjectWithRank::class
                    ) {
                        NetworkUnknownSubjectWithRank.serializer()
                    }
                    polymorphicDefaultDeserializer(
                        NetworkSubjectWithRankAndInterest::class
                    ) {
                        NetworkUnknownSubjectWithRankAndInterest.serializer()
                    }
                    polymorphicDefaultDeserializer(NetworkSubjectModule::class) {
                        NetworkSubjectModule.SubjectOtherModule.serializer()
                    }
                    polymorphicDefaultDeserializer(NetworkElessarModule::class) {
                        NetworkElessarModule.OtherModule.serializer()
                    }
                    polymorphicDefaultDeserializer(NetworkFeedContent.Subject.Subject::class) {
                        NetworkFeedContent.Subject.UnknownSubject.serializer()
                    }
                }
            }
    }
}