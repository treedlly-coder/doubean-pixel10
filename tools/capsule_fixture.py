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
main=root/'MainActivity.kt'
hook="        super.onCreate(savedInstanceState)"
assert main.read_text().count(hook)==1
main.write_text(main.read_text().replace(hook,hook+'\n        slowCinema=intent.getBooleanExtra("slowCinema",false)') + '\ninternal var slowCinema = false\n')
shelf=root/'ui/Shelf.kt'
s=shelf.read_text()
assert s.count('if (true) AccountState.ACTIVE')==1
s=s.replace('if (true) AccountState.ACTIVE','if (prefs.getBoolean("verified", false)) AccountState.ACTIVE')
tab_anchor='    var tab by rememberSaveable { mutableIntStateOf(0) }'
assert s.count(tab_anchor)==1
# Observe native scroll state without adding a pointer handler.
grid_anchor='        LazyVerticalGrid(columns = GridCells.Fixed(3), state = grid,'
assert s.count(grid_anchor)==1
s=s.replace(grid_anchor,"""
        if (active && section == Section.BOOK && key.lane == 0) {
            LaunchedEffect(grid) {
                snapshotFlow {
                    !grid.isScrollInProgress && grid.canScrollBackward && !grid.canScrollForward
                }.collect { atEnd ->
                    val info = grid.layoutInfo
                    android.util.Log.i("CapsuleTest","gridEnd="+atEnd+" items="+info.totalItemsCount+
                        " lastIndex="+info.visibleItemsInfo.lastOrNull()?.index)
                }
            }
        }
"""+grid_anchor)
panel='    val accountScroll = rememberScrollState()'
assert s.count(panel)==1
s=s.replace(panel,panel+"""
    LaunchedEffect(accountScroll) {
        snapshotFlow { accountScroll.value > 60 }.collect { moved ->
            android.util.Log.i("CapsuleTest","scrolled="+moved+" max="+accountScroll.maxValue)
        }
    }""")
anchor="            if (start!=null && start==currentRoute) navigateBack()"
assert s.count(anchor)==1
s=s.replace(anchor,'            android.util.Log.i("CapsuleTest","back stable="+(start==currentRoute))\n'+anchor)
anchor="                    recordResult(checking,issue)"
assert s.count(anchor)==1
s=s.replace(anchor,anchor+'\n                    android.util.Log.i("CapsuleTest","complete="+checking+" error="+issue?.code)')
shelf.write_text(s.replace(tab_anchor,tab_anchor+'''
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
        if (summary && !com.github.bumblebee202111.doubean.slowCinema) {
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
# Second scenario runs the production reader and JS until a delayed film
# response, after a populated book response has made the account scrollable.
head,tail=s.split("internal fun ShelfReader(",1)
anchor="        browser.webViewClient = object : WebViewClient() {"
assert tail.count(anchor)==1
tail=tail.replace(anchor,anchor+"""
            override fun shouldInterceptRequest(v:WebView,req:WebResourceRequest): WebResourceResponse {
                val uri=req.url
                val body=when (uri.path) {
                    "/mine/" -> {
                        val wait=if (section==Section.MOVIE)
                            "<script>const getLocal=fetch.bind(window); window.fetch=async(...a)=>{const r=await getLocal(...a); await new Promise(ok=>setTimeout(ok,12000));return r}</script>"
                            else ""
                        "<html><body><div class='user-info'><a href='/people/123/'>Fixture</a></div>"+wait+"</body></html>"
                    }
                    "/rexxar/api/v2/user/123" -> {
                        check(req.method=="GET")
                        android.util.Log.i("CapsuleTest","PROFILE "+section)
                        org.json.JSONObject().put("id","123").put("name","Example").toString()
                    }
                    "/rexxar/api/v2/user/123/interests" -> {
                        check(req.method=="GET" && uri.getQueryParameter("count")=="3")
                        val state=uri.getQueryParameter("status")
                        android.util.Log.i("CapsuleTest","GET "+section+" "+state)
                        val item=org.json.JSONObject().put("id",when(state){"done"->"902"; "doing"->"903";else->"904"})
                            .put("type",section.site).put("title","Fixture")
                        val row=org.json.JSONObject().put("status",state).put("subject",item)
                        org.json.JSONObject().put("total",1).put("start",0)
                            .put("interests",org.json.JSONArray().put(row)).toString()
                    }
                    else -> ""
                }
                return WebResourceResponse(if(req.isForMainFrame) "text/html" else "application/json","UTF-8",body.byteInputStream())
            }
""")
account.write_text(head+"internal fun ShelfReader("+tail)
