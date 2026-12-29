"""Offline comparison against 0.30.0. Use the native login navigation and delay only the summary response."""
import os, runpy
from pathlib import Path
assert os.environ.get('DOUBEAN_UI_FIXTURE')=='1'
root=Path('app/src/main/java/com/github/bumblebee202111/doubean')
account=root/'feature/login/AccountPage.kt'
original=account.read_text()
runpy.run_path('tools/ui_fixture.py')
assert 'android.permission.INTERNET' not in Path('app/src/main/AndroidManifest.xml').read_text()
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
s=original.replace(anchor,'''if (WebPolicy.parse(page.url) != null) post {
                    loadDataWithBaseURL(WebPolicy.HOME, "<html><body><div id='db-global-nav'><a href='/accounts/logout'>Test</a></div></body></html>", "text/html","UTF-8",null)
                }''')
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
