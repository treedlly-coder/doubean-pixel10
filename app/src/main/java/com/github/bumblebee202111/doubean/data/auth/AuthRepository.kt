package com.github.bumblebee202111.doubean.data.auth

import android.util.Log
import com.github.bumblebee202111.doubean.BuildConfig
import com.github.bumblebee202111.doubean.core.network.AuthTokenStore
import com.github.bumblebee202111.doubean.core.network.ResettableCookiesStorage
import com.github.bumblebee202111.doubean.core.network.api.AuthApiService
import com.github.bumblebee202111.doubean.core.network.util.makeApiCall
import com.github.bumblebee202111.doubean.coroutines.AppDispatchers
import com.github.bumblebee202111.doubean.coroutines.ApplicationScope
import com.github.bumblebee202111.doubean.coroutines.Dispatcher
import com.github.bumblebee202111.doubean.data.prefs.PreferenceStorage
import com.github.bumblebee202111.doubean.model.ApiError
import com.github.bumblebee202111.doubean.model.AppResult
import com.github.bumblebee202111.doubean.model.auth.AuthSession
import com.github.bumblebee202111.doubean.model.auth.AuthSessionEvent
import com.github.bumblebee202111.doubean.model.auth.CaptchaSolution
import com.github.bumblebee202111.doubean.model.auth.JCaptcha
import com.github.bumblebee202111.doubean.model.auth.RequestPhoneCodeResult
import com.github.bumblebee202111.doubean.model.auth.VerifyPhoneCodeResult
import com.github.bumblebee202111.doubean.util.AppAndDeviceInfoProvider
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepository @Inject constructor(
    private val preferenceStorage: PreferenceStorage,
    private val authApiService: AuthApiService,
    private val authTokenStore: AuthTokenStore,
    private val resettableCookiesStorage: ResettableCookiesStorage,
    private val appAndDeviceInfoProvider: AppAndDeviceInfoProvider,
    private val json: Json,
    @ApplicationScope private val appScope: CoroutineScope,
    @Dispatcher(AppDispatchers.IO) private val ioDispatcher: CoroutineDispatcher,
) {
    private val _authSession = MutableStateFlow<AuthSession?>(null)
    val authSession: StateFlow<AuthSession?> = _authSession.asStateFlow()

    val loggedInUserId: Flow<String?> = authSession
        .map { it?.userId }
        .distinctUntilChanged()

    private val _sessionEvents = MutableSharedFlow<AuthSessionEvent>(extraBufferCapacity = 8)
    val sessionEvents: SharedFlow<AuthSessionEvent> = _sessionEvents.asSharedFlow()

    private val startupMutex = Mutex()
    private val refreshMutex = Mutex()
    private var initialized = false

    init {
        authTokenStore.onUnauthorized = ::refreshOnUnauthorized

        appScope.launch(ioDispatcher) {
            appAndDeviceInfoProvider.getUdid()
        }

        appScope.launch {
            preferenceStorage.authSession.collect { session ->
                val previousUserId = _authSession.value?.userId
                _authSession.value = session
                authTokenStore.updateToken(session?.accessToken)
                if (previousUserId != null && session != null && previousUserId != session.userId) {
                    _sessionEvents.tryEmit(AuthSessionEvent.AccountChanged(session.userId))
                }
            }
        }
    }

    fun isLoggedIn(): Flow<Boolean> = authSession
        .map { it != null }
        .distinctUntilChanged()

    suspend fun initializeSessionOnStartup() {
        startupMutex.withLock {
            if (initialized) return
            initialized = true

            preferenceStorage.migrateLegacyPlaintextSessionIfNeeded()

            val storedSession = preferenceStorage.authSession.first()
            _authSession.value = storedSession
            authTokenStore.updateToken(storedSession?.accessToken)

            if (preferenceStorage.preferToAutoImportSessionAtStartup.first()) {
                syncSessionFromDoubanPrefs()
            }

            val current = _authSession.value ?: return
            val expiresAt = current.expiresAtEpochSeconds
            val nowSeconds = Instant.now().epochSecond
            if (expiresAt != null && expiresAt - nowSeconds < TOKEN_REFRESH_LEAD_SECONDS) {
                refreshSessionLocked(expectedAccessToken = current.accessToken)
            }
        }
    }

    suspend fun login(phoneNumber: String, password: String): AppResult<AuthSession> {
        val result = makeApiCall(
            apiCall = { authApiService.loginWithPassword(phoneNumber, password) },
            mapSuccess = { AuthSessionValidator.fromLoginResponse(it) }
        )
        if (result is AppResult.Success) {
            persistSession(result.data)
        }
        return result
    }

    suspend fun logout() {
        authTokenStore.updateToken(null)
        _authSession.value = null
        preferenceStorage.clearSession()
        resettableCookiesStorage.clear()
        _sessionEvents.emit(AuthSessionEvent.SessionCleared)
    }

    suspend fun syncSessionFromDoubanPrefs(): Boolean = withContext(ioDispatcher) {
        try {
            val result = Shell.cmd("cat $DOUBAN_PREFS_PATH").exec()
            if (!result.isSuccess) return@withContext false
            val xmlContent = result.out.joinToString("\n")
            loginWithDoubanSessionPref(xmlContent)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.w(TAG, "Failed to auto-import Douban session via root", e)
            }
            false
        }
    }

    suspend fun loginWithDoubanSessionPref(sessionPref: String): Boolean {
        val parsed = parseDoubanSessionPref(sessionPref) ?: return false
        persistSession(parsed)
        return true
    }

    suspend fun requestPhoneCode(
        userId: String,
        captchaSolution: CaptchaSolution?,
    ): AppResult<RequestPhoneCodeResult> = makeApiCall(
        apiCall = { authApiService.requestPhoneCode(userId, captchaSolution) },
        mapSuccess = { response ->
            if (response.status.equals("success", ignoreCase = true)) {
                RequestPhoneCodeResult.Success
            } else {
                val tcAppId = response.payload?.tcAppId
                val touchCapUrl = response.payload?.touchCapUrl
                val captcha = if (!tcAppId.isNullOrBlank() && !touchCapUrl.isNullOrBlank()) {
                    JCaptcha(touchCapUrl = touchCapUrl, tcAppId = tcAppId)
                } else {
                    null
                }
                RequestPhoneCodeResult.Failed(
                    description = response.effectiveDescription.ifBlank { "请求验证码失败" },
                    jCaptcha = captcha,
                )
            }
        }
    )

    suspend fun verifyPhoneCode(
        userId: String,
        phoneCode: String,
        captchaSolution: CaptchaSolution?,
    ): AppResult<VerifyPhoneCodeResult> = makeApiCall(
        apiCall = { authApiService.verifyPhoneCode(userId, phoneCode, captchaSolution) },
        mapSuccess = { response ->
            val desc = response.effectiveDescription
            if (response.status.equals("success", ignoreCase = true)) {
                VerifyPhoneCodeResult.Success(desc.ifBlank { "验证成功" })
            } else {
                VerifyPhoneCodeResult.Failed(desc.ifBlank { "验证失败" })
            }
        }
    )

    private suspend fun refreshOnUnauthorized(failedToken: String): String? =
        refreshSessionLocked(expectedAccessToken = failedToken)

    private suspend fun refreshSessionLocked(expectedAccessToken: String): String? =
        refreshMutex.withLock {
            val current = _authSession.value ?: preferenceStorage.authSession.first() ?: return null
            if (current.accessToken != expectedAccessToken) {
                // Another concurrent request already refreshed the token; share the new token.
                return current.accessToken
            }

            when (val result = makeApiCall(
                apiCall = { authApiService.refreshToken(current.refreshToken) },
                mapSuccess = { AuthSessionValidator.fromRefreshResponse(it, current) }
            )) {
                is AppResult.Success -> {
                    persistSession(result.data)
                    result.data.accessToken
                }

                is AppResult.Error -> {
                    val error = result.error
                    if (error is ApiError && (error.code in EXPIRED_TOKEN_CODES || error.status in setOf(400, 401))) {
                        authTokenStore.updateToken(null)
                        _authSession.value = null
                        preferenceStorage.clearSession()
                        resettableCookiesStorage.clear()
                        _sessionEvents.emit(AuthSessionEvent.SessionExpired(error))
                    }
                    null
                }
            }
        }

    private suspend fun persistSession(session: AuthSession) {
        val previousUserId = _authSession.value?.userId
        authTokenStore.updateToken(session.accessToken)
        _authSession.value = session
        preferenceStorage.saveSession(session)
        if (previousUserId != null && previousUserId != session.userId) {
            _sessionEvents.emit(AuthSessionEvent.AccountChanged(session.userId))
        }
    }

    private fun parseDoubanSessionPref(rawInput: String): AuthSession? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        val extracted = ACCOUNT_INFO_XML_REGEX.find(trimmed)?.groupValues?.get(1) ?: trimmed
        val unescaped = extracted
            .replace("&quot;", "\"")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .trim()

        val jsonStart = unescaped.indexOf('{')
        val jsonEnd = unescaped.lastIndexOf('}')
        if (jsonStart < 0 || jsonEnd <= jsonStart) return null

        val jsonSlice = unescaped.substring(jsonStart, jsonEnd + 1)
        val obj = runCatching { json.parseToJsonElement(jsonSlice) as? JsonObject }.getOrNull()
            ?: return null

        val accessToken = obj.firstNonBlank("access_token", "auth_token", "token") ?: return null
        val refreshToken = obj.firstNonBlank("refresh_token") ?: accessToken
        val userId = obj.firstNonBlank("douban_user_id", "user_id", "uid", "id") ?: return null
        val userName = obj.firstNonBlank("douban_user_name", "user_name", "name")
        val nowSeconds = Instant.now().epochSecond
        val expiresAt = obj["expires_at"]?.jsonPrimitive?.longOrNull
            ?: obj["expires_in"]?.jsonPrimitive?.longOrNull?.let { nowSeconds + it }

        return AuthSession(
            userId = userId,
            accessToken = accessToken,
            refreshToken = refreshToken,
            userName = userName,
            expiresAtEpochSeconds = expiresAt,
            lastRefreshTimeSeconds = nowSeconds,
        )
    }

    private fun JsonObject.firstNonBlank(vararg keys: String): String? {
        for (key in keys) {
            val value = this[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            if (value != null) return value
        }
        return null
    }

    companion object {
        private const val TAG = "AuthRepository"
        private const val DOUBAN_PREFS_PATH =
            "/data/data/com.douban.frodo/shared_prefs/com.douban.frodo_preferences.xml"
        private const val TOKEN_REFRESH_LEAD_SECONDS = 3600L
        private val ACCOUNT_INFO_XML_REGEX =
            Regex("""<string\s+name="key_current_account_info"[^>]*>([\s\S]*?)</string>""")
        private val EXPIRED_TOKEN_CODES = setOf(
            ApiError.INVALID_ACCESS_TOKEN,
            ApiError.ACCESS_TOKEN_HAS_EXPIRED,
            ApiError.ACCESS_TOKEN_HAS_EXPIRED_SINCE_PASSWORD_CHANGED,
            ApiError.INVALID_REFRESH_TOKEN,
        )
    }
}
