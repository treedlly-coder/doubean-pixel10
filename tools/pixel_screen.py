"""Check retries, photo identity and landscape placement with local files and no internet permission."""
import os
from pathlib import Path
import runpy
import sys

package="com.github.bumblebee202111.doubean.pixel10.test"
if sys.argv[1]=="prepare":
    assert os.environ.get("DOUBEAN_UI_FIXTURE")=="1"
    fixture=runpy.run_path("tools/ui_fixture.py")
    base=fixture["base"]
    patch=fixture["patch"]
    patch(base/"data/Catalog.kt",'        val art = "android.resource:',
          '        val art = if (section==Section.BOOK && i==1) "/data/user/0/'+package+'/cache/absent.png" else "android.resource:')
    patch(base/"ui/PosterViewer.kt",'                onLoaded()', '''                if (url.endsWith("/absent.png") && contentScale==ContentScale.Crop && refresh>0)
                    android.util.Log.i("ScreenProbe","underlying cover recovered")
                onLoaded()''')
    patch(base/"feature/login/AccountPage.kt",'        val titles = com.github.bumblebee202111.doubean.data.Catalog.samples(section)', '''
        if (section==Section.MOVIE && !profileOnly) {
            result(null, SessionProblem("denied"))
            return@LaunchedEffect
        }
        if (profileOnly && context.cacheDir.resolve("denied.png").isFile) {
            result(null, SessionProblem("limited"))
            return@LaunchedEffect
        }
        if (profileOnly) {
            onProfile(AccountProfile("123","更新昵称",simulatedPicture.replace("cup.png","updated.png")))
            kotlinx.coroutines.delay(800)
            result(RecordPage(emptyList(),0,owner="123"),null)
            return@LaunchedEffect
        }
        val titles = com.github.bumblebee202111.doubean.data.Catalog.samples(section)''')
    patch(base/"ui/Shelf.kt",'if (overview.avatarRefresh == avatarAtStart)', '''
                            android.util.Log.i("ScreenProbe","url invalidated="+(overview.avatarRefresh!=avatarAtStart))
                            if (overview.avatarRefresh == avatarAtStart)''')
    patch(base/"ui/Shelf.kt",'if (accountHintReady) return@LaunchedEffect', """
        android.util.Log.i("ScreenProbe","account hint already ready="+accountHintReady)
        if (accountHintReady) return@LaunchedEffect""")
    patch(base/"DoubeanApplication.kt","        val cache = artworkCache ?: return","""        val cache = artworkCache ?: return
        android.util.Log.i("ScreenProbe","memory level="+level+" size="+cache.size+" cap="+cache.maxSize)""")
    patch(base/"ui/Shelf.kt",'    val accountScroll = rememberScrollState()', '''    SideEffect {
        android.util.Log.i("ScreenProbe","verified=$sessionVerified movie="+recordState[Section.MOVIE]+" issue="+profileIssue)
    }
    val accountScroll = rememberScrollState()''')
    # Advance only the test feed's clock, without changing the device clock.
    patch(base/"ui/ShelfFeeds.kt",'        val day = LocalDate.now().toEpochDay()', '''
        val day = if (context.cacheDir.resolve("weak.png").isFile) 102L else if (context.cacheDir.resolve("tomorrow.png").isFile) 101L else 100L
        if (context.cacheDir.resolve("stale.png").delete()) feed.success = 1L''')
    patch(base/"ui/ShelfFeeds.kt",'                    if (main) Catalog.landing(section)', '''
                    if (main && section==Section.BOOK) {
                        android.util.Log.i("ScreenProbe","book read manual="+manual)
                        if (context.cacheDir.resolve("offline.png").delete()) throw java.net.SocketTimeoutException()
                    }
                    if (main && context.cacheDir.resolve("empty.png").delete()) emptyList()
                    else if (main) Catalog.landing(section)''')
    patch(base/"data/Channels.kt",'    if (offset==0) return samples(section).also { advance(ShelfCursor(it.size,true)) }', '''
    if (lane.ranked) {
        if (offset>0) throw java.net.SocketTimeoutException()
        val renewed = java.io.File("/data/user/0/com.github.bumblebee202111.doubean.pixel10.test/cache/renewed.png").exists()
        advance(ShelfCursor(3,renewed))
        return samples(section).take(3)
    }
    if (offset==0) {
        advance(ShelfCursor(18,true))
        android.util.Log.i("ScreenProbe","pool="+lane.shelf)
        if (lane.shelf=="book_hot" && java.io.File("/data/user/0/com.github.bumblebee202111.doubean.pixel10.test/cache/poolfail.png").delete()) {
            android.util.Log.i("ScreenProbe","auto extra started")
            kotlinx.coroutines.delay(3000)
            throw java.net.SocketTimeoutException()
        }
        if (lane.shelf=="book_hot" && java.io.File("/data/user/0/com.github.bumblebee202111.doubean.pixel10.test/cache/slow-extra.png").delete()) {
            android.util.Log.i("ScreenProbe","manual extra started")
            kotlinx.coroutines.delay(2400)
        }
        if (section == Section.BOOK) return samples(section).map {
            it.copy(id=(it.id.toInt()+section.channels.indexOf(lane)*100).toString(),title=lane.title+it.id)
        }
        return samples(section)
    }''')
    patch(base/"ui/Shelf.kt",'            android.widget.Toast.makeText(context,message,','''            android.util.Log.i("ScreenProbe","outcome="+message)
            android.widget.Toast.makeText(context,message,''')
    patch(base/"data/Catalog.kt",'        val raw = url?.trim()', '''        if (url?.endsWith("/absent.png")==true) return url
        val raw = url?.trim()''')
    sys.exit(0)

assert sys.argv[1]=="verify"
exec(Path("tools/ui_smoke.py").read_text().split("\nfind('图书测试1')",1)[0])
def probe():
    return adb("logcat","-d","-s","ScreenProbe:I").decode()
def prepare_photo(name):
    adb("shell","run-as",package,"cp","cache/cup.png","cache/"+name+".png")

find("图书测试1")
find("近期热门1")
find("虚构1")
find("62.5万人")
screen("daily-first")
component=package+"/com.github.bumblebee202111.doubean.MainActivity"
def resume():
    adb("shell","input","keyevent",3)
    time.sleep(1.8)
    adb("shell","am","start","-W","--activity-single-top","-n",component)
    find("今日推荐")
resume()
assert probe().count("book read manual=false")==1,probe()[-750:]
prepare_photo("stale")
resume()
assert probe().count("book read manual=false")==2,probe()[-750:]
assert probe().count("pool=book_")==2
find("刷新",True)
time.sleep(1.6)
assert "outcome=已刷新，内容暂无变化" in probe(),probe()[-750:]
prepare_photo("offline")
find("刷新",True)
find("正在使用缓存 · 网络超时，请检查连接")
find("图书测试1")
screen("daily-offline")
find("重试",True)
find("虚构1")
assert probe().count("book read manual=true")==3,probe()[-750:]
print("PASS fresh resume skipped network, stale resume refreshed once, manual unchanged and offline fallback",flush=True)

find("图书测试1",True)
find("查看大图",True)
find("图片加载失败，点击重试")
assert "underlying cover recovered" not in probe()
screen("missing")
prepare_photo("absent")
find("图片加载失败，点击重试",True)
for _ in range(24):
    if "underlying cover recovered" in probe(): break
    time.sleep(.35)
assert "underlying cover recovered" in probe(),probe()
find("关闭大图",True)
find("5星，占比48.2%")
screen("recovered")
print("PASS viewer retry repaired the previously failed detail cover", flush=True)
adb("shell","input","keyevent",4)
find("我的",True)
find("豆瓣头像")
find("设置",True)
prepare_photo("updated")
find("刷新账号资料",True)
find("更新昵称")
time.sleep(1.5)
find("豆瓣头像")
decoded=adb("logcat","-d","-s","FixtureAvatar:I").count(b"decoded")
assert "url invalidated=true" in probe() and decoded==2, (probe(),decoded)
screen("changed-avatar")
print("PASS exactly one decode on initial entry and one on changed avatar URL",flush=True)
# Inspect a real configuration change while the account panel is visible.
# No new startup hint or private profile request should be needed.
prepare_photo("denied")
find("设置",True)
find("刷新账号资料",True)
find("资料访问受限，稍后再试")
find("本次已验证")
before=probe().count("account hint already ready=true")
for orientation in [1,0]:
    adb("shell","wm","user-rotation","lock",orientation)
    time.sleep(2)
    find("更新昵称")
    find("豆瓣头像")
    find("本次已验证")
    find("资料访问受限，稍后再试")
    assert "verified=true movie=访问受限 403 issue=资料访问受限，稍后再试" in [line for line in probe().splitlines() if "verified=" in line][-1],probe()[-750:]
print("PASS badge and both account errors retained after each rotation",flush=True)
assert probe().count("account hint already ready=true")>=before+2,probe()
assert adb("logcat","-d","-s","FixtureAvatar:I").count(b"decoded")==2
print("PASS account hint, name and avatar survive two Activity recreations with no new decode",flush=True)
adb("shell","input","keyevent",4)
find("今日推荐")
find("电影",True)
find("电影测试1",True)
find("查看大图")
adb("shell","cmd","uimode","night","yes")
time.sleep(2)
overlays=adb("shell","cmd","overlay","list").decode()
cutout="com.android.internal.display.cutout.emulation.hole"
if cutout in overlays:
    adb("shell","cmd","overlay","enable","--user","0",cutout)
    print("MEASURE overlay", [l for l in adb("shell","cmd","overlay","list").decode().splitlines() if cutout in l])
for orientation in [1,3]:
    adb("shell","wm","user-rotation","lock",orientation)
    time.sleep(2)
    find("查看大图")
    a=find("返回","bounds")
    b=find("豆瓣原页","bounds")
    assert 0<=a[0]<a[2]<=b[0]<b[2]<=1800,(a,b)
    screen("landscape-"+str(orientation))
    print("MEASURE landscape",orientation,"edge action bounds",a,b,flush=True)
adb("shell","wm","user-rotation","lock",0)
time.sleep(2)
find("评论",True)
find("长评",True)
find("测试长评",True)
find("第一段公开长评")
screen("night-review")
adb("shell","input","swipe",405,1410,405,575,590)
time.sleep(1)
screen("night-reading")
adb("shell","input","keyevent",3)
time.sleep(2)
print(probe()[-600:])
print("PASS landscape controls and immersive long review in night mode",flush=True)

prepare_photo("tomorrow")
adb("shell","cmd","uimode","night","no")
adb("shell","am","force-stop",package)
adb("shell","am","start","-W","-n",component)
find("非虚构1")
find("近期热门2")
screen("daily-rotated")
assert probe().count("pool=book_nonfiction")==1,probe()[-750:]
print("PASS new local date and cold restart used previous IDs and alternated genre",flush=True)

# Day 102 starts with a fresh primary cache and an unavailable supplemental source.
# Neither returning to the page nor process death should spend the manual retry.
import json
def restart():
    adb("shell","am","force-stop",package)
    adb("shell","am","start","-W","-n",component)
    find("今日推荐")
def daily_json():
    return json.loads(adb("exec-out","run-as",package,"cat","cache/daily-BOOK.json"))
prepare_photo("weak")
prepare_photo("poolfail")
hot=probe().count("pool=book_hot")
rx,ry,rr,rb=find("刷新","bounds")
manualBefore=probe().count("book read manual=true")
restart()
for _ in range(30):
    if "auto extra started" in probe(): break
    time.sleep(.1)
assert "auto extra started" in probe()
adb("shell","input","tap",(rx+rr)//2,(ry+rb)//2)
for _ in range(30):
    if daily_json().get("retryShelf")=="book_hot": break
    time.sleep(.25)
assert daily_json().get("retryShelf")=="book_hot",probe()[-800:]
assert probe().count("book read manual=true")==manualBefore,probe()[-800:]
print("PASS initial automatic supplement survived a refresh tap",flush=True)
restart()
resume()
assert probe().count("pool=book_hot")==hot+1,probe()[-800:]
prepare_photo("slow-extra")
x,y,r,b=find("刷新","bounds")
reads=probe().count("book read manual=true")
adb("shell","input","tap",(x+r)//2,(y+b)//2)
for _ in range(30):
    if "manual extra started" in probe(): break
    time.sleep(.1)
assert "manual extra started" in probe()
adb("shell","input","tap",(x+r)//2,(y+b)//2)
for _ in range(30):
    if any(row["title"].startswith("近期热门") for row in daily_json()["subject_collection_items"]): break
    time.sleep(.25)
assert probe().count("book read manual=true")==reads+1,probe()[-1000:]
print("PASS repeated tap during slow manual recovery kept the original request",flush=True)
assert not daily_json().get("retryShelf")
assert any(row["title"].startswith("近期热门") for row in daily_json()["subject_collection_items"])
find("刷新",True)
time.sleep(1.8)
assert probe().count("pool=book_hot")==hot+2,probe()[-800:]
print("PASS one manual supplemental recovery after cold restart, no automatic retry",flush=True)
prepare_photo("offline")
find("刷新",True)
find("正在使用缓存 · 网络超时，请检查连接")
prepare_photo("empty")
find("重试",True)
find("正在使用缓存 · 当前栏目暂无内容")
find("重试",True)
find("高分",True)
find("下一页加载失败，重试")
prepare_photo("renewed")
prepare_photo("stale")
adb("shell","input","keyevent",3)
time.sleep(1.8)
adb("shell","am","start","-W","--activity-single-top","-n",component)
find("已看完本栏目")
screen("rank-refresh")
print("PASS empty retry replaced timeout and automatic ranked refresh cleared page error",flush=True)

# Reproduce the edge drag on the shorter search sheet as well as the discovery
# sheet covered by the full UI suite. Leave normal back navigation enabled.
find("搜索",True)
find("搜索历史")
adb("shell","input","text","Demo")
adb("shell","input","keyevent","66")
find("Demo图书测试1")
find("筛选",True)
start,_,_,above=find("豆瓣评分    0.0 – 10.0","bounds")
_,below,_,_=find("冷门佳作","bounds")
screen("search-rating-start")
width=int.from_bytes(adb("exec-out","screencap","-p")[16:20],"big")-2*start
y=(above+below)//2
print("MEASURE search track", start, width, y,flush=True)
adb("shell","input","swipe",start+round(width*.985),y,start+round(width*.65),y,650)
find("豆瓣评分    0.0 – 6.5")
screen("search-rating-end")
# An edge swipe away from the slider must still dismiss only this sheet.
assert adb("shell","settings","get","secure","navigation_mode").strip()==b"2"
adb("shell","input","swipe",1,above-45,530,above-45,460)
find("Demo图书测试1")
print("PASS search filter edge drag adjusted rating and system edge swipe dismissed just the sheet",flush=True)
