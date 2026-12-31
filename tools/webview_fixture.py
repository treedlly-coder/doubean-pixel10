"""Prepare a disposable, unsigned-by-release-key test checkout only. Never commit the generated app."""
import os
from pathlib import Path
assert os.environ.get("SHELF_EMULATOR_FIXTURE") == "1"
root = Path("app/src/main/java/com/github/bumblebee202111/doubean")
gradle = Path("app/build.gradle.kts")
gradle.write_text(gradle.read_text().replace('abiFilters += listOf("arm64-v8a")', 'abiFilters += listOf("x86_64")'))
main = root / "MainActivity.kt"
main.write_text("""package com.github.bumblebee202111.doubean

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import com.github.bumblebee202111.doubean.feature.login.*
import com.github.bumblebee202111.doubean.data.Section

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var case by remember { mutableIntStateOf(0) }
            if (case < 3) key(case) {
                val expected = case
                val section = if (case == 1) Section.BOOK else Section.MOVIE
                ShelfReader(section,"collect",0,true,desktopFirst = case == 1) { records, error ->
                    val ok = when (expected) {
                        0 -> records?.rows?.singleOrNull()?.title?.title == "Film" && Fixture.promptSeen
                        1 -> records?.rows?.singleOrNull()?.title?.title == "Book" && records.owner == "uid:123" && !com.github.bumblebee202111.doubean.feature.login.AccountData.canAppend("uid:another",records.owner)
                        else -> error?.code == "denied"
                    }
                    android.util.Log.i("ShelfTest","case=$expected ok=$ok issue=${error?.code}")
                    if (ok) {
                        case++
                        Fixture.scenario = case

                    } else case = 12
                }
            } else if (case == 11) {
                ShelfReader(Section.BOOK,"collect",0,false,summary=true,onProfile={ info ->
                    check(info.owner=="123" && info.name=="Reader" && info.avatar=="https://img1.doubanio.com/test.jpg")
                    check(Fixture.summaryPages==0)
                    Fixture.profileFirst=true
                }) { records, error ->
                    val ok = records?.rows?.singleOrNull()?.title?.title == "Summary" &&
                        records.counts == mapOf("wish" to 0,"do" to 0,"collect" to 1) &&
                        Fixture.profileFirst && Fixture.summaryPages == 3 && Fixture.posts == 0 && error == null
                    android.util.Log.i("ShelfTest","silent summary ok=$ok reads="+Fixture.summaryPages+" issue="+error?.code)
                    if (ok) android.util.Log.i("ShelfTest","ALL_OK")
                    case = 12
                }
            } else if (case in 3..10) {
                val activity = this@MainActivity
                LaunchedEffect(case) {
                    val section = when (case) {
                        3, 5 -> Section.BOOK
                        6 -> Section.MOVIE
                        else -> Section.TV
                    }
                    val item = com.github.bumblebee202111.doubean.data.Title("987","Test",null,"",section)
                    Fixture.posts = 0
                    Fixture.reads = 0
                    Fixture.homes = 0
                    try {
                        val read = AccountData.read(activity,item)
                        val target = when(case) {
                            8 -> MarkDraft("do")
                            9 -> MarkDraft("collect")
                            else -> MarkDraft("collect",4)
                        }
                        check(Fixture.posts == 0 && read.status == "wish" && read.stars == 0)
                        val verified = try {
                            val after = AccountData.commit(activity,item,read,target)
                            case != 10 && target.matches(after)
                        } catch (e:SessionProblem) {
                            if (case != 10 || e.code != "write-denied") throw e
                            true
                        }
                        val ok = verified && Fixture.posts == 1 && Fixture.reads == (if (case == 10) 2 else 3) &&
                            Fixture.homes == (if (case in 5..7) 2 else 0)
                        android.util.Log.i("ShelfTest","rating=$case ok=$ok posts=${Fixture.posts} reads=${Fixture.reads} homes=${Fixture.homes}")
                        if (ok) {
                            case++
                            Fixture.scenario = case
                            if (case == 11) Fixture.posts = 0
                        }
                    } catch (e:SessionProblem) {
                        android.util.Log.i("ShelfTest","rating=$case ok=false issue=${e.code}")
                    }
                }
            }
        }
    }
}
""")
page = root / "feature/login/AccountPage.kt"
src = page.read_text()
head, tail = src.split('internal fun ShelfReader(', 1)
hook = "browser.webViewClient = object : WebViewClient() {"
assert tail.count(hook) == 1
# Keep the production URL and one-shot guards. Fulfill only permitted requests with fixtures.
start = head.index("                override fun shouldInterceptRequest(view: WebView")
end = head.index("                override fun onReceivedError",start)
assert head[start:end].count("return null") == 2
head = head[:start] + head[start:end].replace("return null", "return Fixture.response(req)") + head[end:]
tail = tail.replace(hook,hook+"""
            override fun shouldInterceptRequest(v:WebView,req:WebResourceRequest) = Fixture.response(req)
""")
tail = tail.replace('prompt?.let { issue ->','prompt?.let { issue ->\n            SideEffect { if (issue.code == "site") Fixture.promptSeen = true }')
page.write_text(head+'internal fun ShelfReader('+tail)
(root / "feature/login/Fixture.kt").write_text("""package com.github.bumblebee202111.doubean.feature.login

import android.webkit.*
internal object Fixture {
    @Volatile var scenario = 0
    var promptSeen = false
    @Volatile var posts = 0
    @Volatile var summaryPages = 0
    @Volatile var profileFirst = false
    @Volatile var reads = 0
    @Volatile var homes = 0
    fun response(req: WebResourceRequest): WebResourceResponse {
        val path = req.url.path
        val status = if (scenario == 2 || (scenario == 10 && req.method == "POST")) 403 else 200
        if (req.method == "POST") {
            check(req.url.getQueryParameter("ck") == "fixture")
            posts++
        }
        val text = when {
            status == 403 -> "Access denied"
            scenario == 11 && path == "/mine/" ->
                "<div class='user-info'><a href='/people/123/'>Profile</a></div>"
            scenario == 11 && path == "/rexxar/api/v2/user/123" -> {
                check(req.method=="GET")
                org.json.JSONObject().put("id","123").put("name","Reader").put("avatar","https://img1.doubanio.com/test.jpg").toString()
            }
            scenario == 11 && path == "/rexxar/api/v2/user/123/interests" -> {
                check(req.method=="GET" && req.url.getQueryParameter("count")=="3")
                summaryPages++
                if (req.url.getQueryParameter("status")=="done")
                    \"\"\"{"total":1,"start":0,"interests":[{"status":"done","subject":{"id":"88","title":"Summary","type":"book"}}]}\"\"\"
                else \"\"\"{"total":0,"start":0,"interests":[]}\"\"\"
            }
            scenario == 4 && path == "/subject/987/" ->
                "<html><body><script>document.cookie='ck=fixture; Path=/; Secure; SameSite=Lax'</script>Fixture</body></html>"
            scenario in 5..7 && path == "/subject/987/" -> {
                val kind = when (scenario) { 5 -> "book"; 6 -> "movie"; else -> "tv" }
                "<html><head><script>location.replace('https://m.douban.com/$kind/subject/987/?source=test')</script></head></html>"
            }
            scenario in 5..7 && path == "/mine/" -> {
                homes++
                "<html><body><div id='db-global-nav'><div class='nav-user-account'>Profile</div></div></body></html>"
            }
            scenario >= 3 && path == "/subject/987/" -> "<html><body><div id='db-global-nav'>Profile</div></body></html>"
            scenario >= 3 && path == "/j/subject/987/interest" && req.method == "POST" -> {
                org.json.JSONObject().put("r",0).toString()
            }
            scenario >= 3 && path == "/j/subject/987/interest" -> {
                reads++
                val saved = posts == 1
                val stars = if (saved && scenario !in 8..9) 4 else 0
                val status = if (!saved) "wish" else if (scenario == 8) "doing" else "done"
                val token = if (scenario == 4) "" else "<input type='hidden' name='ck' value='fixture'>"
                val html = "<form method='post' action='/j/subject/987/interest'>$token" +
                    "<input name='interest' type='radio' value='wish'><input name='interest' type='radio' value='do'>" +
                    "<input name='interest' type='radio' value='collect'><span id='n_rating' rating='$stars'></span></form>"
                org.json.JSONObject().put("html", html).put("interest_status",status).toString()
            }
            req.method != "GET" -> "Unsupported"
            scenario == 0 && path == "/mine/" ->
                \"\"\"<html><body><form id="captcha-form">Test challenge</form>
                 <script>setTimeout(()=>location.replace('/people/123/'),3500)</script></body></html>\"\"\"
            scenario == 0 && path == "/people/123/" -> "<html><body>Profile</body></html>"
            scenario == 0 && path == "/rexxar/api/v2/user/123/interests" ->
                \"\"\"{"total":1,"start":0,"interests":[{"status":"done","subject":{"id":"12","title":"Film","type":"movie"}}]}\"\"\"
            scenario == 1 && path == "/mine/" ->
                \"\"\"<div id="db-usr-profile"><a href="/people/123/">Profile</a></div>\"\"\"
            scenario == 1 && path == "/people/123/collect" ->
                \"\"\"<ul class="subject-list"><li class="subject-item"><a href="/subject/34/"><img></a><h2><a href="/subject/34/">Book</a></h2></li></ul>\"\"\"
            else -> "No fixture"
        }
        val type = if (text.startsWith("{")) "application/json" else "text/html"
        return WebResourceResponse(type,"UTF-8",status,if (status==403) "Forbidden" else "OK",
            mapOf("Cache-Control" to "no-store"),text.byteInputStream())
    }
}
""")
