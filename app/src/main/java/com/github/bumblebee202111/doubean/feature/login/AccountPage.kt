package com.github.bumblebee202111.doubean.feature.login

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

data class Page(val label: String, val url: String, val verify: Boolean = false, val mark: MarkDraft? = null) {
    val rating get() = mark != null
}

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
    var prepared by remember(page) { mutableStateOf(false) }
    var editorDenied by remember(page) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val currentResult by rememberUpdatedState(onResult)
    val currentClose by rememberUpdatedState(close)
    val view = remember(page) {
        WebView(context).apply {
            settings.apply {
                if (page.rating) ratingLayout()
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
                    val target = WebPolicy.parse(page.url)
                    if (page.rating && target != null && req.url.host == target.host &&
                        req.url.path == "/j" + target.path.trimEnd('/') + "/interest") {
                        editorDenied = true
                        check?.cancel()
                        notice = when {
                            response.statusCode == 429 -> "豆瓣要求降低访问频率，请稍后再核对。"
                            req.method == "POST" -> "豆瓣未接受保存（HTTP ${response.statusCode}）。请保留当前页面提示，勿重复提交。"
                            else -> "豆瓣未能打开标记表单（HTTP ${response.statusCode}）。请稍后再试。"
                        }
                        return
                    }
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
                    val draft = page.mark
                    if (draft != null) {
                        val target = WebPolicy.parse(page.url) ?: return
                        val id = target.path.trimEnd('/').substringAfterLast('/')
                        val site = target.host.substringBefore('.')
                        if (RatingRoute.destination(url,site,id,false) != "ready") {
                            notice = when (host) {
                                "sec.douban.com" -> "请完成豆瓣安全验证。"
                                "accounts.douban.com" -> "请先登录豆瓣，再回到条目确认。"
                                else -> "请在豆瓣页面核对标记，保存后点「返回核对」。"
                            }
                            return
                        }
                        if (prepared || editorDenied) return
                        prepared = true
                        val step = generation
                        val goal = draft.describe(site == "book")
                        notice = "已选 $goal。请核对可见范围和星级，在豆瓣表单中保存。"
                        check = scope.launch {
                            val js = withContext(Dispatchers.IO) {
                                context.assets.open("mark.js").bufferedReader().use { it.readText() }
                            }
                            val args = org.json.JSONObject().put("site",site).put("id",id)
                                .put("status",draft.status).put("stars",draft.stars)
                            var located = false
                            repeat(32) {
                                if (generation != step || !v.isAttachedToWindow || v.url != url || editorDenied) return@launch
                                args.put("open", !located).put("locate", !located)
                                val reply = suspendCancellableCoroutine<String?> { pending ->
                                    v.evaluateJavascript("(function(){ $js\n return prepareMark($args) })()") {
                                        if (pending.isActive) pending.resume(it)
                                    }
                                }?.trim('"')
                                if (generation != step || editorDenied) return@launch
                                when (reply) {
                                    "ready" -> {
                                        notice = "已选 $goal，请核对后点豆瓣表单里的「保存」。"
                                        return@launch
                                    }
                                    "locate", "opening" -> {
                                        located = true
                                        notice = "请点「${draft.describe(site == "book").substringBefore(" · ")}」或「修改」，确认后保存。"
                                    }
                                    "wait" -> Unit
                                    "stars" -> {
                                        notice = "请在表单里点选 ${draft.stars} 星，核对可见范围后保存。"
                                        return@launch
                                    }
                                    else -> {
                                        notice = "请手动选择 $goal 并保存，然后点「返回核对」。"
                                        return@launch
                                    }
                                }
                                delay(350)
                            }
                            notice = "请在条目页选择 $goal 并保存，然后点「返回核对」。"
                        }
                        return
                    }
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
        if (!page.verify && !page.rating && history && view.canGoBack()) view.goBack() else close()
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 6.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = close) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "关闭") }
            Column(Modifier.weight(1f)) {
                Text(page.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Rounded.Lock, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(host, maxLines = 1, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            IconButton(onClick = { view.stopLoading(); view.loadUrl(page.url) }) {
                Icon(Icons.Rounded.Refresh, "重新打开")
            }
            if (page.verify && host != "sec.douban.com" && (alternate || notice != null || host == "accounts.douban.com")) {
                FilledTonalButton(enabled = !busy, onClick = { view.loadUrl(WebPolicy.HOME) }) { Text("核验登录") }
            } else if (page.rating) {
                FilledTonalButton(onClick = close) { Text("返回核对") }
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
    require(args.optString("op") == "read")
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
                        req.method == "GET") return null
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
            return runAccountScript(browser, page, script, args.put("viaMine", viaMine))
        } finally {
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

// Both automatic checks and user-opened shelves use the same WebView configuration.
// A challenge stays in this view while the user completes it. Never submit a rating here.
private data class Loaded(val url: String, val status: Int = 200, val generation: Int = 0)

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun ShelfReader(
    section: Section, status: String, start: Int, interactive: Boolean, desktopFirst: Boolean = false,
    result: (RecordPage?, SessionProblem?) -> Unit
) {
    val context = LocalContext.current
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
    // The view stays attached while switching between the native progress state and the verification page.
    Column(if (prompt != null) Modifier.fillMaxSize().imePadding() else Modifier.fillMaxWidth().height(1.dp)) {
        prompt?.let { issue ->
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
        AndroidView(factory = { browser },modifier = Modifier.fillMaxWidth().weight(1f)
            .graphicsLayer { alpha = if (prompt == null) 0f else 1f },
            onRelease = {
                it.webViewClient = WebViewClient()
                it.webChromeClient = null
                it.stopLoading()
                it.destroy()
            })
    }
    LaunchedEffect(browser) {
        var generation = 0
        var response = 200
        var route: String? = null
        var desktopTried = desktopFirst
        var mainTried = false
        var redirects = 0
        val site = section.site
        val desktop = "https://$site.douban.com/mine/"
        val args = org.json.JSONObject().put("op","list").put("site",site).put("status",status).put("start",start)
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
            prompt = problem
            pending = false
        }
        try {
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
                if (route != null && step == ShelfFlow.Step.HOME) {
                    if (prompt == null) throw SessionProblem("destination")
                    prompt = null
                    navigate(target)
                    continue
                }
                val stage = when (step) {
                    ShelfFlow.Step.MOBILE -> "mobile"
                    ShelfFlow.Step.LIST -> "records"
                    else -> "home"
                }
                args.put("stage",stage)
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
                    route = path
                    args.put("route",path)
                    desktopTried = true
                    prompt = null
                    navigate(url)
                    continue
                }
                val records = AccountData.rows(data,section,start)
                respond(records,null)
                break
            }
        } catch (cancel: CancellationException) { throw cancel }
          catch (e: SessionProblem) { respond(null,e) }
          catch (_: Exception) { respond(null,SessionProblem("parse")) }
    }
}
