"""Offline comparison against 0.30.0. Use the native login navigation and delay only the summary response."""
import os, runpy
from pathlib import Path
assert os.environ.get('DOUBEAN_UI_FIXTURE')=='1'
root=Path('app/src/main/java/com/github/bumblebee202111/doubean')
account=root/'feature/login/AccountPage.kt'
original=account.read_text()
manifest=Path('app/src/main/AndroidManifest.xml')
permissions=manifest.read_text()
runpy.run_path('tools/ui_fixture.py')
assert 'android.permission.INTERNET' not in manifest.read_text()
# A WebView URL navigation must be allowed locally. The emulator has its
# network interfaces switched off and every login request is served in memory.
manifest.write_text(permissions)
shelf=root/'ui/Shelf.kt'
s=shelf.read_text()
assert s.count('if (true) AccountState.ACTIVE')==1
s=s.replace('if (true) AccountState.ACTIVE','if (prefs.getBoolean("verified", false)) AccountState.ACTIVE')
anchor='    var tab by rememberSaveable { mutableIntStateOf(0) }'
assert s.count(anchor)==1
shelf.write_text(s.replace(anchor,anchor+'''
    LaunchedEffect(tab) { android.util.Log.i("CapsuleTest","tab="+tab) }'''))
# Load only a synthetic profile in the app's own WebView, exercising the normal
# proof, callback and close path without any login, cookies or remote page.
anchor='if (WebPolicy.parse(page.url) != null) loadUrl(page.url)'
assert original.count(anchor)==1
s=original.replace(anchor,'if (WebPolicy.parse(page.url) != null) post { loadUrl(WebPolicy.HOME) }')
anchor='                private var check: Job? = null'
assert s.count(anchor)==1
s=s.replace(anchor,anchor+'''
                override fun shouldInterceptRequest(v: WebView, req: WebResourceRequest): WebResourceResponse {
                    val html = if (req.isForMainFrame && req.url.toString()==WebPolicy.HOME)
                        "<html><body><div id='db-global-nav'><a href='/accounts/logout'>Test</a></div></body></html>"
                        else ""
                    return WebResourceResponse("text/html","UTF-8",html.byteInputStream())
                }
''')
anchor='state = WebPolicy.verdict(url, marker)'
assert s.count(anchor)==1
s=s.replace(anchor,anchor+'\n                            android.util.Log.i("CapsuleTest","proof="+state)')
anchor='    LaunchedEffect(browser) {'
assert s.count(anchor)==1
s=s.replace(anchor,anchor+'''
        if (summary) {
            browser.loadDataWithBaseURL("https://m.douban.com/mine/", "<html><body>Local</body></html>", "text/html","UTF-8",null)
            browser.setOnTouchListener { _, event ->
                if (event.action == 0) android.util.Log.i("CapsuleTest","reader intercepted touch")
                false
            }
            try {
                delay(900)
                android.util.Log.i("CapsuleTest","pending "+section+" attached="+browser.isAttachedToWindow+
                    " width="+browser.width+" height="+browser.height)
                delay(16000)
                android.util.Log.i("CapsuleTest","reply")
                respond(null,SessionProblem("network"))
            } finally {
                android.util.Log.i("CapsuleTest","disposed")
            }
            return@LaunchedEffect
        }''')
account.write_text(s)
