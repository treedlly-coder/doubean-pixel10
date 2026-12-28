package com.github.bumblebee202111.doubean.feature.login

import android.annotation.SuppressLint
import android.graphics.Bitmap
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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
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
        Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = close) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "关闭") }
            Column(Modifier.weight(1f)) {
                Text(page.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                Text(host, maxLines = 1, style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { view.stopLoading(); view.loadUrl(page.url) }) {
                Icon(Icons.Rounded.Refresh, "重新打开")
            }
            if (page.verify) {
                TextButton(enabled = !busy, onClick = { view.loadUrl(WebPolicy.HOME) }) { Text("核验登录") }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        notice?.let { message ->
            Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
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
            modifier = Modifier.weight(1f).fillMaxWidth(),
            onRelease = {
                it.stopLoading()
                it.webViewClient = WebViewClient()
                it.webChromeClient = null
                it.destroy()
            }
        )
    }
}

// A short-lived client for the current first-party session. No native cookie copy or JS bridge.
@SuppressLint("SetJavaScriptEnabled")
internal suspend fun accountRequest(
    context: android.content.Context, site: String, script: String, args: org.json.JSONObject
): org.json.JSONObject = withContext(Dispatchers.Main.immediate) {
    require(site == "movie" || site == "book")
    val host = "$site.douban.com"
    val listing = args.optString("op") == "list"
    val home = "www.douban.com"
    var ready = kotlinx.coroutines.CompletableDeferred<String>()
    val browser = WebView(context)
    val path = "/j/subject/" + args.optString("id","") + "/interest"
    val saving = args.optString("op") == "save"
    fun accepted(h: String?) = h == host || (listing && h == home)
    try {
        browser.settings.apply {
            javaScriptEnabled = true
            blockNetworkImage = true
            allowFileAccess = false
            allowContentAccess = false
            javaScriptCanOpenWindowsAutomatically = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_NO_CACHE
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(browser, false)
        browser.webViewClient = object : WebViewClient() {
            private fun reject(url: String?) {
                val reason = if (WebPolicy.parse(url)?.host == "accounts.douban.com") "login" else "site"
                ready.completeExceptionally(SessionProblem(reason))
            }
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                if (!req.isForMainFrame) return true
                if (accepted(WebPolicy.parse(req.url.toString())?.host)) return false
                reject(req.url.toString())
                return true
            }
            override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse? {
                val uri = WebPolicy.parse(req.url.toString())
                if (req.isForMainFrame && req.method == "GET" && accepted(uri?.host)) return null
                if (!listing && uri?.host == host && uri.path == path &&
                    (req.method == "GET" || (saving && req.method == "POST"))) return null
                return WebResourceResponse("text/plain", "UTF-8", java.io.ByteArrayInputStream(byteArrayOf()))
            }
            override fun onReceivedError(v: WebView, req: WebResourceRequest, err: WebResourceError) {
                if (req.isForMainFrame) ready.completeExceptionally(SessionProblem("network"))
            }
            override fun onReceivedHttpError(v: WebView, req: WebResourceRequest, res: WebResourceResponse) {
                if (req.isForMainFrame) ready.completeExceptionally(SessionProblem(if (res.statusCode == 401) "login" else "site"))
            }
            override fun onPageFinished(v: WebView, url: String) {
                if (v.url != url) return
                val uri = WebPolicy.parse(url)
                if (accepted(uri?.host) && WebPolicy.proofPage(url)) ready.complete(url) else reject(url)
            }
        }
        suspend fun navigate(target: String): String {
            ready = kotlinx.coroutines.CompletableDeferred()
            browser.loadUrl(target)
            return ready.await()
        }
        var page = navigate("https://$host/mine/")
        suspend fun evaluate(code: String): String = suspendCancellableCoroutine { c ->
            if (browser.url != page) c.resume("""{"error":"site"}""")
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
        if (!listing) return@withContext extract()
        // Load the actual collection as a first-party document. Redirects, verification pages
        // and HTML are handled as navigations rather than as opaque failures of fetch().
        args.put("stage", "home")
        var resolved = extract()
        if (resolved.optString("error") == "profile" && WebPolicy.parse(page)?.host != home) {
            page = navigate("https://$home/mine/")
            resolved = extract()
        }
        if (resolved.has("error")) return@withContext resolved
        val route = resolved.optString("route")
        val target = WebPolicy.shelfUrl(site, route, args.optString("status"), args.optInt("start",-1))
            ?: throw SessionProblem("profile")
        args.put("stage","records").put("route",route)
        page = navigate(target)
        extract()
    } finally {
        browser.stopLoading()
        browser.webViewClient = WebViewClient()
        browser.destroy()
    }
}
