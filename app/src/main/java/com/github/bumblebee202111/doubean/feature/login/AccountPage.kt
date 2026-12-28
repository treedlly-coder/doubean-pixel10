package com.github.bumblebee202111.doubean.feature.login

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.HapticFeedbackConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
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
                override fun shouldOverrideUrlLoading(v: WebView, req: WebResourceRequest): Boolean {
                    if (!req.isForMainFrame) return req.url.scheme != "https" && req.url.scheme != "about"
                    if (WebPolicy.parse(req.url.toString()) != null) return false
                    notice = "已阻止外部跳转。请留在豆瓣页面完成操作。"
                    return true
                }

                override fun onPageStarted(v: WebView, url: String, icon: Bitmap?) {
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
                    if (failed || !page.verify || !WebPolicy.proofPage(url)) return
                    val step = generation
                    v.evaluateJavascript(WebPolicy.PROOF) { mark ->
                        if (step != generation || !v.isAttachedToWindow || v.url != url || failed)
                            return@evaluateJavascript
                        val state = WebPolicy.verdict(url, mark)
                        if (state != AccountState.ACTIVE) currentResult(state)
                        when (state) {
                            AccountState.ACTIVE -> {
                                val manager = CookieManager.getInstance()
                                scope.launch {
                                    try {
                                        withContext(Dispatchers.IO) { manager.flush() }
                                    } catch (cancel: CancellationException) {
                                        throw cancel
                                    } catch (_: RuntimeException) {
                                        notice = "无法确认会话已保存，请稍后再试。"
                                        return@launch
                                    }
                                    if (step == generation && v.isAttachedToWindow && v.url == url && !failed) {
                                        currentResult(AccountState.ACTIVE)
                                        v.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                        currentClose()
                                    }
                                }
                            }
                            AccountState.SIGNED_OUT -> notice = "豆瓣仍显示未登录，请完成登录后再核验。"
                            AccountState.UNKNOWN -> notice = "未能确认账号状态，可稍后重新核验。"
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
                TextButton(onClick = { view.loadUrl(WebPolicy.HOME) }) { Text("核验登录") }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        notice?.let { message ->
            Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    if (page.verify) TextButton(onClick = { view.loadUrl(WebPolicy.LOGIN) }) { Text("去登录") }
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
