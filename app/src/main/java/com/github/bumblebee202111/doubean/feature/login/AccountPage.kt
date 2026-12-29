package com.github.bumblebee202111.doubean.feature.login

import com.github.bumblebee202111.doubean.ui.Glyph
import android.annotation.SuppressLint
import android.graphics.Bitmap
import androidx.compose.ui.graphics.graphicsLayer
import com.github.bumblebee202111.doubean.data.Section
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import android.view.HapticFeedbackConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlinx.coroutines.withContext
import android.webkit.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

data class Page(val label: String, val url: String, val verify: Boolean = false)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AccountPage(
    page: Page,
    onResult: (AccountState) -> Unit,
    close: () -> Unit
) {
    val context = LocalContext.current
    var host by remember { mutableStateOf(WebPolicy.parse(page.url)?.host.orEmpty()) }
    var notice by remember { mutableStateOf<String?>(null) }
    var alternate by remember(page) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(true) }
    var history by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val currentResult by rememberUpdatedState(onResult)
    val currentClose by rememberUpdatedState(close)
    val view = remember(page) {
        WebView(context).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
                builtInZoomControls = true
                displayZoomControls = false
                useWideViewPort = true
                loadWithOverviewMode = true
                safeBrowsingEnabled = true
                cacheMode = WebSettings.LOAD_NO_CACHE
            }
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                private var generation = 0
                private var failed = false
                private var check: Job? = null
                override fun shouldOverrideUrlLoading(v: WebView, req: WebResourceRequest): Boolean {
                    if (!req.isForMainFrame) return req.url.scheme != "https" && req.url.scheme != "about"
                    if (WebPolicy.parse(req.url.toString()) != null) return false
                    notice = "已阻止外部跳转。请留在豆瓣页面完成操作。"
                    return true
                }

                override fun onPageStarted(v: WebView, url: String, icon: Bitmap?) {
                    check?.cancel()
                    generation++
                    failed = false
                    val destination = WebPolicy.parse(url)
                    if (destination == null) {
                        v.stopLoading()
                        failed = true
                        busy = false
                        notice = "此页面不在支持范围内"
                        return
                    }
                    host = destination.host
                    busy = true
                    notice = null
                    alternate = false
                    val step = generation
                    v.postDelayed({
                        if (step == generation && busy && v.isAttachedToWindow) {
                            notice = "加载较慢，可继续等待或重新打开。"
                        }
                    }, 18000)
                }
                override fun onReceivedError(v: WebView, req: WebResourceRequest, error: WebResourceError) {
                    if (req.isForMainFrame) {
                        failed = true
                        busy = false
                        notice = "页面未能加载，请检查网络后重试。"
                    }
                }
                override fun onReceivedHttpError(v: WebView, req: WebResourceRequest, response: WebResourceResponse) {
                    if (req.isForMainFrame) {
                        failed = true
                        busy = false
                        notice = "豆瓣暂时未能打开此页（${response.statusCode}），请稍后重试。"
                    }
                }
                override fun onPageFinished(v: WebView, url: String) {
                    if (v.url != url || !v.isAttachedToWindow) return
                    busy = false
                    history = v.canGoBack()
                    if (failed) return
                    if (!WebPolicy.proofPage(url)) {
                        if (page.verify && host == "m.douban.com") alternate = true
                        if (page.verify && host == "sec.douban.com")
                            notice = "请先完成豆瓣安全验证，返回后再核验登录。"
                        else if (page.verify && host == "m.douban.com")
                            notice = "已进入豆瓣移动页。完成验证后请点「核验登录」。"
                        return
                    }
                    val step = generation
                    fun valid() = step == generation && v.isAttachedToWindow && v.url == url && !failed
                    check?.cancel()
                    check = scope.launch {
                        var state = AccountState.UNKNOWN
                        var guests = 0
                        for (pause in listOf(0L, 350L, 750L, 1400L, 2400L)) {
                            delay(pause)
                            if (!valid()) return@launch
                            val marker = suspendCancellableCoroutine<String?> { pending ->
                                v.evaluateJavascript(if (page.verify) WebPolicy.VERIFY else WebPolicy.PROOF) {
                                    if (pending.isActive) pending.resume(it)
                                }
                            }
                            if (!valid()) return@launch
                            state = WebPolicy.verdict(url, marker)
                            if (state == AccountState.ACTIVE) break
                            guests = if (state == AccountState.SIGNED_OUT) guests + 1 else 0
                        }
                        if (!valid()) return@launch
                        if (state == AccountState.ACTIVE) {
                            val manager = CookieManager.getInstance()
                            try {
                                withContext(Dispatchers.IO) { manager.flush() }
                            } catch (cancel: CancellationException) {
                                throw cancel
                            } catch (_: RuntimeException) {
                                notice = "会话暂时无法保存，请重新核验。"
                                return@launch
                            }
                            if (!valid()) return@launch
                            currentResult(AccountState.ACTIVE)
                            if (page.verify) {
                                v.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                currentClose()
                            }
                        } else if (guests >= 2) {
                            currentResult(AccountState.SIGNED_OUT)
                            if (page.verify) notice = "豆瓣仍显示登录入口，请在本应用内完成登录。"
                        } else if (page.verify) {
                            alternate = true
                            notice = "此页未能确认登录。可以换个站点核验，或直接查看个人记录。"
                        }
                    }
                }
            }
        }
    }
    BackHandler {
        if (!page.verify && history && view.canGoBack()) view.goBack() else close()
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 6.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = close) { Icon(Glyph.ArrowBack, "关闭") }
            Column(Modifier.weight(1f)) {
                Text(page.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Glyph.Lock, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(host, maxLines = 1, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            IconButton(onClick = { view.stopLoading(); view.loadUrl(page.url) }) {
                Icon(Glyph.Refresh, "重新打开")
            }
            if (page.verify && host != "sec.douban.com" && (alternate || notice != null || host == "accounts.douban.com")) {
                FilledTonalButton(enabled = !busy, onClick = { view.loadUrl(WebPolicy.HOME) }) { Text("核验登录") }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        notice?.let { message ->
            Surface(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    if (page.verify && alternate) {
                        val useBook = host != "book.douban.com"
                        TextButton(onClick = { view.loadUrl(if (useBook) WebPolicy.BOOK_HOME else WebPolicy.HOME) }) {
                            Text(if (useBook) "读书核验" else "影视核验")
                        }
                    } else if (page.verify && host != "sec.douban.com") {
                        TextButton(onClick = { view.loadUrl(WebPolicy.LOGIN) }) { Text("去登录") }
                    }
                }
            }
        }
        AndroidView(
            factory = { view.apply { if (WebPolicy.parse(page.url) != null) loadUrl(page.url) } },
            modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)),
            onRelease = {
                it.stopLoading()
                it.webViewClient = WebViewClient()
                it.webChromeClient = null
                it.destroy()
            }
        )
    }
}

// Request the full layout for the desktop rating form. Keep the installed engine version.
// Do not change the login, shelf or public catalog clients.
private fun WebSettings.ratingLayout() {
    userAgentString = userAgentString
        .replace(Regex("[(][^)]*Android[^)]*[)]"), "(Linux; aarch64)")
        .replace(" Mobile ", " ")
    useWideViewPort = true
    loadWithOverviewMode = true
}

// Only a preflight navigation may switch entry points. Never replay the rating script.
@SuppressLint("SetJavaScriptEnabled")
internal suspend fun accountRequest(
    context: android.content.Context, site: String, script: String, args: org.json.JSONObject
): org.json.JSONObject = withContext(Dispatchers.Main.immediate) {
    require(site == "movie" || site == "book")
    val host = "$site.douban.com"
    val commit = args.optString("op") == "commit"
    require(commit || args.optString("op") == "read")
    val allowedWrite = java.util.concurrent.atomic.AtomicBoolean(false)
    val id = args.getString("id")
    require(id.matches(Regex("[0-9]{1,16}")))
    val subjectPath = "/subject/$id"
    val path = "/j$subjectPath/interest"

    suspend fun loadRating(viaMine: Boolean): org.json.JSONObject? {
        val ready = kotlinx.coroutines.CompletableDeferred<String?>()
        val browser = WebView(context)
        try {
            browser.settings.apply {
                if (!viaMine) ratingLayout()
                javaScriptEnabled = true
                blockNetworkImage = true
                allowFileAccess = false
                allowContentAccess = false
                safeBrowsingEnabled = true
                javaScriptCanOpenWindowsAutomatically = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                cacheMode = WebSettings.LOAD_NO_CACHE
            }
            CookieManager.getInstance().setAcceptThirdPartyCookies(browser, false)
            browser.webViewClient = object : WebViewClient() {
                private fun allowed(url: String): Boolean {
                    val route = RatingRoute.destination(url, site, id, viaMine)
                    if (route == "ready") return true
                    if (route == "use-mine") ready.complete(null)
                    else ready.completeExceptionally(SessionProblem(route))
                    return false
                }
                override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                    if (!req.isForMainFrame || req.method != "GET") return true
                    return !allowed(req.url.toString())
                }
                override fun onPageStarted(v: WebView, url: String, icon: Bitmap?) {
                    if (!allowed(url)) v.stopLoading()
                }
                override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse? {
                    val uri = WebPolicy.parse(req.url.toString())
                    if (req.isForMainFrame && req.method == "GET" &&
                        RatingRoute.destination(req.url.toString(),site,id,viaMine) == "ready") return null
                    if (!req.isForMainFrame && uri?.host == host && uri.rawPath == path &&
                        (req.method == "GET" || (req.method == "POST" &&
                            uri.rawQuery?.matches(Regex("ck=[A-Za-z0-9_-]{1,128}")) == true &&
                            allowedWrite.compareAndSet(true,false)))) return null
                    return WebResourceResponse("text/plain", "UTF-8", java.io.ByteArrayInputStream(byteArrayOf()))
                }
                override fun onReceivedError(v: WebView, req: WebResourceRequest, err: WebResourceError) {
                    if (req.isForMainFrame) ready.completeExceptionally(SessionProblem("network"))
                }
                override fun onReceivedHttpError(v: WebView, req: WebResourceRequest, res: WebResourceResponse) {
                    if (!req.isForMainFrame) return
                    val step = ShelfFlow.classify(req.url.toString(), res.statusCode, site, null)
                    ready.completeExceptionally(SessionProblem(ShelfFlow.issue(step, res.statusCode)))
                }
                override fun onPageFinished(v: WebView, url: String) {
                    if (v.url == url && allowed(url)) ready.complete(url)
                }
            }
            browser.loadUrl(if (viaMine) "https://$host/mine/" else "https://$host$subjectPath/")
            val page = ready.await() ?: return null
            allowedWrite.set(commit)
            return runAccountScript(browser, page, script, args.put("viaMine", viaMine))
        } finally {
            allowedWrite.set(false)
            browser.stopLoading()
            browser.webViewClient = WebViewClient()
            browser.destroy()
        }
    }

    loadRating(false) ?: loadRating(true) ?: throw SessionProblem("rating-route")
}

private suspend fun runAccountScript(
    browser: WebView, page: String, script: String, args: org.json.JSONObject
): org.json.JSONObject {
    suspend fun evaluate(code: String): String = suspendCancellableCoroutine { c ->
        if (browser.url != page) c.resume("""{"error":"redirect"}""")
        else browser.evaluateJavascript(code) { if (c.isActive) c.resume(it ?: "null") }
    }
    suspend fun extract(): org.json.JSONObject {
        evaluate("""
          (function(){
            $script
            window.__doubeanReply = null;
            accountRequest($args).then(r => { window.__doubeanReply = r })
              .catch(() => { window.__doubeanReply = {error:'parse'} });
          })()
        """.trimIndent())
        var result: String
        do {
            delay(120)
            result = evaluate("window.__doubeanReply")
        } while (result == "null" || result == "undefined")
        return org.json.JSONObject(result)
    }
    return extract()
}

private fun releaseReader(view: WebView) {
    view.webViewClient = WebViewClient()
    view.webChromeClient = null
    view.stopLoading()
    view.destroy()
}

// Both automatic checks and user-opened shelves use the same WebView configuration.
// A challenge stays in this view while the user completes it. Never submit a rating here.
private data class Loaded(val url: String, val status: Int = 200, val generation: Int = 0)

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun ShelfReader(
    section: Section, status: String, start: Int, interactive: Boolean, desktopFirst: Boolean = false, summary: Boolean = false,
    verificationInset: Dp = 0.dp, identityCheck: () -> Unit = {},
    profileOnly: Boolean = false, onProfile: (AccountProfile) -> Unit = {},
    result: (RecordPage?, SessionProblem?) -> Unit
) {
    val context = LocalContext.current
    val deliverProfile by rememberUpdatedState(onProfile)
    val resetIdentity by rememberUpdatedState(identityCheck)
    val respond by rememberUpdatedState(result)
    val events = remember { Channel<Loaded>(Channel.CONFLATED) }
    var prompt by remember { mutableStateOf<SessionProblem?>(null) }
    var domain by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf(if (desktopFirst) "https://${section.site}.douban.com/mine/" else "https://m.douban.com/mine/") }
    val browser = remember {
        WebView(context).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                javaScriptCanOpenWindowsAutomatically = false
                cacheMode = WebSettings.LOAD_NO_CACHE
                if (!interactive) blockNetworkImage = true
                safeBrowsingEnabled = true
                useWideViewPort = true
                loadWithOverviewMode = true
                builtInZoomControls = true
                displayZoomControls = false
            }
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
            webChromeClient = WebChromeClient()
        }
    }
    if (!interactive) {
        // This read has no UI. Never attach a transparent AndroidView on top of
        // the root Surface: minimum constraints can turn it into a full-screen touch target.
        DisposableEffect(browser) {
            onDispose { releaseReader(browser) }
        }
    } else {
        // Keep the same page alive if a user-opened list needs verification.
        Column(if (prompt != null) Modifier.fillMaxSize().imePadding().padding(bottom = verificationInset) else Modifier.fillMaxWidth().height(1.dp)) {
            prompt?.let { issue ->
                Column(Modifier.heightIn(max=148.dp).verticalScroll(rememberScrollState())) {
                    Text(issue.hint, style = MaterialTheme.typography.bodyMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(domain, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                        if (issue.code == "login" && !desktopFirst && target == "https://m.douban.com/mine/") {
                            TextButton(enabled = !pending, onClick = {
                                pending = true
                                target = "https://${section.site}.douban.com/mine/"
                                browser.loadUrl(target)
                            }) { Text(if (section.site == "movie") "电影站" else "读书站") }
                        }
                        TextButton(enabled = !pending, onClick = {
                            pending = true
                            browser.loadUrl(target)
                        }) { Text("继续读取") }
                    }
                }
            }
            AndroidView(factory = { browser },modifier = Modifier.fillMaxWidth().weight(1f)
                .graphicsLayer { alpha = if (prompt == null) 0f else 1f },
                onRelease = { releaseReader(it) })
        }
    }
    LaunchedEffect(browser) {
        var generation = 0
        var response = 200
        var route: String? = null
        var desktopProfile: AccountProfile? = null
        var desktopTried = desktopFirst
        var mainTried = false
        var redirects = 0
        val site = section.site
        val desktop = "https://$site.douban.com/mine/"
        val args = org.json.JSONObject().put("op","list").put("site",site).put("status",status).put("start",start).put("summary",summary)
        val js = withContext(Dispatchers.IO) {
            context.assets.open("account.js").bufferedReader().use { it.readText() }
        }
        browser.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, req: WebResourceRequest): Boolean {
                if (!req.isForMainFrame) return req.url.scheme !in setOf("https","about")
                if (WebPolicy.parse(req.url.toString()) != null) return false
                // Ignore optional app-launch links without treating them as an account challenge.
                if (req.url.scheme == "https") events.trySend(Loaded("",0,generation))
                return true
            }
            override fun onPageStarted(v: WebView,url: String,icon: Bitmap?) {
                generation++
                response = 200
                val uri = WebPolicy.parse(url)
                if (uri == null) {
                    v.stopLoading()
                    events.trySend(Loaded("",0,generation))
                    return
                }
                pending = true
                domain = uri.host
            }
            override fun onReceivedHttpError(v: WebView,req: WebResourceRequest,res: WebResourceResponse) {
                if (req.isForMainFrame) response = res.statusCode
            }
            override fun onReceivedError(v: WebView,req: WebResourceRequest,err: WebResourceError) {
                if (req.isForMainFrame) {
                    response = -1
                    events.trySend(Loaded(req.url.toString(),-1,generation))
                }
            }
            override fun onPageFinished(v: WebView,url: String) {
                if (v.url == url) events.trySend(Loaded(url,response,generation))
            }
        }
        fun navigate(url: String) {
            if (++redirects > 6) throw SessionProblem("redirect")
            target = url
            pending = true
            browser.loadUrl(url)
        }
        fun show(reason: String) {
            val problem = SessionProblem(reason)
            if (!interactive) throw problem
            if (reason == "login" || reason == "site") {
                resetIdentity()
                if (route != null) target = desktop
            }
            prompt = problem
            pending = false
        }
        suspend fun readRecords(): RecordPage {
            navigate(target)
            var processed = -1
            while (true) {
                val page = if (prompt != null && !pending) events.receive()
                    else withTimeoutOrNull(22000L) { events.receive() } ?: throw SessionProblem("timeout")
                if (page.generation != generation || page.generation == processed) continue
                processed = page.generation
                pending = false
                if (page.status < 0) throw SessionProblem("network")
                val step = ShelfFlow.classify(page.url,page.status,site,route)
                when (step) {
                    ShelfFlow.Step.LOGIN, ShelfFlow.Step.VERIFY -> {
                        show(ShelfFlow.issue(step,page.status))
                        continue
                    }
                    ShelfFlow.Step.DENIED, ShelfFlow.Step.LIMITED, ShelfFlow.Step.BLOCKED ->
                        throw SessionProblem(ShelfFlow.issue(step,page.status))
                    ShelfFlow.Step.HTTP -> {
                        if (page.status == 404 && !desktopTried && domain == "m.douban.com") {
                            desktopTried = true
                            navigate(desktop)
                            continue
                        }
                        throw SessionProblem("http-${page.status}")
                    }
                    ShelfFlow.Step.REDIRECT -> {
                        if (prompt != null) { show("resume"); continue }
                        throw SessionProblem("redirect")
                    }
                    else -> Unit
                }
                if (page.url != browser.url) continue
                if (route != null && prompt != null) {
                    // A challenge can switch the signed-in account. Resolve /mine/ again,
                    // even when the browser redirects back to the previous profile.
                    route = null
                    desktopProfile = null
                    args.remove("route")
                    prompt = null
                    navigate(desktop)
                    continue
                }
                if (route != null && step == ShelfFlow.Step.HOME) throw SessionProblem("destination")
                val stage = when (step) {
                    ShelfFlow.Step.MOBILE -> "mobile"
                    ShelfFlow.Step.LIST -> "records"
                    else -> "home"
                }
                args.put("stage",stage)
                args.remove("boundAlias")
                args.remove("boundId")
                if (stage == "mobile" && summary && section == Section.BOOK) {
                    val query = org.json.JSONObject(args.toString()).put("profileOnly",true)
                    val identity = withTimeoutOrNull(6500L) {
                        runAccountScript(browser,page.url,js,query)
                    } ?: throw SessionProblem("timeout")
                    if (generation != page.generation || browser.url != page.url) continue
                    val issue = identity.optString("error","")
                    if (issue == "mobile" && !desktopTried) {
                        desktopTried = true
                        navigate(desktop)
                        continue
                    }
                    if (issue.isNotBlank()) throw SessionProblem(issue)
                    val profile = AccountData.profile(identity) ?: throw SessionProblem("destination")
                    deliverProfile(profile)
                    if (profileOnly) return RecordPage(emptyList(),0,owner=profile.owner,name=profile.name,avatar=profile.avatar)
                    args.put("boundAlias",identity.optString("alias","")).put("boundId",profile.owner)
                }
                val data = withTimeoutOrNull(14000L) {
                    runAccountScript(browser, page.url, js, args)
                } ?: throw SessionProblem("timeout")
                if (generation != page.generation || page.url != browser.url) continue
                val error = data.optString("error","")
                if (error == "site" || error == "login") { show(error); continue }
                if (stage == "mobile" && error == "mobile" && !desktopTried && route == null) {
                    desktopTried = true
                    prompt = null
                    navigate(desktop)
                    continue
                }
                if (stage == "home" && error == "profile" && !mainTried && domain != "www.douban.com") {
                    mainTried = true
                    navigate("https://www.douban.com/mine/")
                    continue
                }
                if (error.isNotEmpty()) throw SessionProblem(error)
                if (stage == "home") {
                    val path = data.optString("route")
                    val url = WebPolicy.shelfUrl(site,path,status,start) ?: throw SessionProblem("profile")
                    val id = AccountData.desktopOwner(site,path,status,start)
                    val profile = AccountData.profile(data,id) ?: throw SessionProblem("profile")
                    desktopProfile = profile
                    deliverProfile(profile)
                    if (profileOnly) return RecordPage(emptyList(),0,owner=id,name=profile.name,avatar=profile.avatar)
                    route = path
                    args.put("route",path)
                    desktopTried = true
                    prompt = null
                    navigate(url)
                    continue
                }
                val records = AccountData.rows(data,section,start)
                val bound = if (stage == "records") records.copy(
                    owner = AccountData.desktopOwner(site,route,status,start),
                    name = desktopProfile?.name.orEmpty(), avatar = desktopProfile?.avatar
                ) else records
                return bound
            }
        }
        try {
            // Per-navigation timeouts alone can restart after a redirect. Bound the
            // silent check as a whole, without cutting short a user verification.
            val records = if (interactive) readRecords()
                else withTimeoutOrNull(25_000L) { readRecords() } ?: throw SessionProblem("timeout")
            respond(records, null)
        } catch (cancel: CancellationException) { throw cancel }
          catch (e: SessionProblem) { respond(null,e) }
          catch (_: Exception) { respond(null,SessionProblem("parse")) }
    }
}
