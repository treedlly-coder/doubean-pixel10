"""Instrument only the disposable no-internet build. Send edge gestures through Android."""
from pathlib import Path
import os, sys, runpy

if sys.argv[1] == 'prepare':
    assert os.environ.get('DOUBEAN_UI_FIXTURE')=='1'
    fixture=runpy.run_path('tools/ui_fixture.py')
    patch=fixture['patch']
    details=fixture['base']/'ui/DetailsScreen.kt'
    # Film and TV use the same canonical URL namespace. Give them distinct IDs
    # so the 429 case starts without an already cached short-comment page.
    patch(fixture['base']/'data/Catalog.kt','Title(i.toString(), section.title',
          'Title((if (section==Section.TV) i+500 else i).toString(), section.title')
    # The carousel owns items 1-4. Use the first visible grid row for the
    # combined rating denial and latest-comments denial.
    patch(fixture['base']/'data/Comments.kt','if (latest && title.id=="2")',
          'if (latest && title.id in setOf("2","5"))')
    # Exercise 403 for the web supplement and a global rate limit with the exact
    # production mapping. These probes exist only in this offline test checkout.
    patch(fixture['base']/'data/Details.kt','        if (item.id.isNotBlank()) return Details("8.6",',"""
        if (item.section==Section.MOVIE && item.id=="5") {
            return Details("8.0","已读取的简介",emptyList(),emptyList(),votes=3756,
                limit=CatalogHttp(403).detailLimit(DetailPart.RATING))
        }
        if ((item.section==Section.MOVIE && item.id=="1") || (item.section==Section.TV && item.id=="501")) {
            val error = if (item.section==Section.MOVIE) CatalogHttp(403) else CatalogHttp(429)
            val initial = Details("8.0","已读取的简介", emptyList(), emptyList(),votes=3756,
                distribution=listOf(0.007,0.048,0.210,0.384,0.351))
            partial(initial)
            if (item.section==Section.TV) {
                kotlinx.coroutines.delay(12000)
                android.util.Log.i("BackProbe","sending deferred 429")
            }
            return initial.copy(limit=error.detailLimit(DetailPart.WEB))
        }
        if (item.id.isNotBlank() && !(item.id=="6" && item.section==Section.MOVIE)) return Details("8.6",""")
    # Run the real mobile/rating/desktop scheduling and parsers for this sample.
    # Substitute only the I/O function, with a late rating and distinct request markers.
    patch(fixture['base']/'data/Details.kt','String = Catalog::get,','''String = { url, referer ->
            if (item.section!=Section.MOVIE || item.id!="6") Catalog.get(url,referer)
            else when {
                url.endsWith("/rating") -> {
                    android.util.Log.i("BackProbe","priority rating")
                    kotlinx.coroutines.delay(7000)
                    """{"stats":[0.007,0.048,0.210,0.384,0.351]}"""
                }
                url==item.page -> {
                    android.util.Log.i("BackProbe","extra requested")
                    """<div id="info">导演: 王宁</div><div class="review-item"><h2><a href="/review/456/">补充长评</a></h2></div>"""
                }
                else -> {
                    android.util.Log.i("BackProbe","priority subject")
                    """{"id":"6","intro":"简介","year":2000,"rating":{"value":8.0,"count":3756}}"""
                }
            }
        },''')
    # Start a real system back with a pending vertical offset, without needing
    # an emulator driver to inject two simultaneous edge and drag gestures.
    patch(fixture['base']/'ui/PosterViewer.kt','        dragEpoch++','''        drop = 138f
        manipulating = true
        dragEpoch++''')
    patch(fixture['base']/'ui/PosterViewer.kt','                back.animateTo(0f, spring(.86f, 500f))',
          '''                check(drop == 0f && !manipulating)
                android.util.Log.i("BackProbe","offset reset")
                back.animateTo(0f, spring(.86f, 500f))''')
    patch(fixture['base']/'ui/PosterViewer.kt','                back.snapTo(it.progress',
          '                android.util.Log.i("BackProbe","photo progress")\n                back.snapTo(it.progress')
    patch(fixture['base']/'ui/PosterViewer.kt','                back.animateTo(0f,',
          '                android.util.Log.i("BackProbe","photo cancel")\n                back.animateTo(0f,')
    patch(details,'                    readingBack.snapTo(event.progress',
          '                    android.util.Log.i("BackProbe","review progress")\n                    readingBack.snapTo(event.progress')
    patch(details, '    val canExit by rememberUpdatedState', """
    LaunchedEffect(pager.settledPage,finished) {
        if (subject.id=="501" && pager.settledPage==1 && !finished)
            android.util.Log.i("BackProbe","comments selected before 429")
    }
    val canExit by rememberUpdatedState""")
    for needle, event in [
        ('if (leaving) seek(event.progress)', 'progress'),
        ('if (leaving) seek(null)\n            throw cancel', 'cancel'),
        ('} else exit()', 'commit')
    ]:
        report='android.util.Log.i("BackProbe","'+event+' leaving="+leaving)'
        if event=='commit':
            patch(details,needle,'} else { '+report+'; exit() }')
        else:
            patch(details,needle,report+'\n'+('            ' if event=='cancel' else '                ')+needle)
    sys.exit(0)

assert sys.argv[1]=='verify'
exec(Path('tools/ui_smoke.py').read_text().split("\nfind('图书测试1')",1)[0])

def logs():
    return adb('logcat','-d','-s','BackProbe:I').decode()
def drag(x, duration):
    adb('shell','input','swipe',1,890,x,890,duration)
    time.sleep(1.3)

find('今日推荐')
mode=adb('shell','settings','get','secure','navigation_mode').decode().strip()
print('MEASURE Android navigation mode',mode,flush=True)
assert mode=='2', 'gesture navigation required'
find('图书测试1',True)
find('5星，占比48.2%')
time.sleep(1)
# A short monotonic swipe can still cross SystemUI's commit threshold. Drag back
# to the edge and explicitly cancel the pointer stream after progress was delivered.
events=[('DOWN',1),('MOVE',42),('MOVE',125),('MOVE',204),('MOVE',115),('MOVE',42),('MOVE',2),('CANCEL',2)]
adb('shell','set -e; '+'; sleep 0.12; '.join('input touchscreen motionevent '+op+' '+str(x)+' 890' for op,x in events))
time.sleep(1.4)
observed=logs()
print(observed[-740:],flush=True)
assert 'progress leaving=true' in observed and 'cancel leaving=true' in observed,observed[-480:]
assert 'commit leaving=true' not in observed
find('1星，占比1.4%')
screen('cancel-detail')
print('PASS reversed edge swipe progressed then cancelled, detail still interactive',flush=True)
find('查看大图',True)
find('关闭大图')
def reverse():
    # Wait for the destination to own input. Never retry or replay a failed swipe.
    time.sleep(1)
    focus=adb("shell","dumpsys","window").decode().splitlines()
    print("MEASURE focus before reversal",[line.strip() for line in focus if "mCurrentFocus=" in line or "mFocusedApp=" in line],flush=True)
    adb('shell','set -e; '+'; sleep 0.12; '.join('input touchscreen motionevent '+op+' '+str(x)+' 890' for op,x in events))
    time.sleep(1.4)
reverse()
if 'photo progress' not in logs() or 'photo cancel' not in logs():
    screen('reverse-failed')
    print(adb('logcat','-d','-s','BackNavigationController:I','EdgeBackGestureHandler:I','WindowOnBackDispatcher:W').decode()[-1400:])
    raise AssertionError(logs()[-900:])
assert 'offset reset' in logs()
print('PASS cancelled predictive back cleared seeded pending drag offset',flush=True)
find('关闭大图')
screen('cancel-photo')
print('PASS image edge gesture cancellation kept viewer open',flush=True)
drag(525,510)
find('5星，占比48.2%')
assert 'commit leaving=true' not in logs()
print('PASS full-screen image consumed a back without closing detail',flush=True)
find('5星，占比48.2%',True)
find('清除5星筛选')
drag(525,510)
find('5星，占比48.2%')
assert 'commit leaving=false' in logs() and 'commit leaving=true' not in logs(),logs()[-350:]
screen('return-from-comments')
find('评论', True)
find('长评', True)
find('测试长评', True)
find('第一段公开长评')
reverse()
assert 'review progress' in logs() and 'cancel leaving=false' in logs(), logs()[-520:]
find('第一段公开长评')
screen('cancel-reading')
drag(525,510)
find('测试长评')
drag(525,510)
find('5星，占比48.2%')
print('PASS review cancellation and return preserved the comments destination',flush=True)
drag(525,510)
find('今日推荐')
assert 'commit leaving=true' in logs()
print('PASS comments to selected chart to discovery, one destination per swipe',flush=True)
find('我的',True)
find('豆瓣头像')
find('设置',True)
find('清除图片缓存',True)
find('图片缓存已清除，登录状态已保留')
adb('shell','input','keyevent',4)
find('模拟用户')
def decodes():
    return adb('logcat','-d','-s','FixtureAvatar:I').count(b'decoded')
assert decodes()==1, decodes()
find('发现',True)
find('今日推荐')
find('我的',True)
find('模拟用户')
find('豆瓣头像')
assert decodes()==2, decodes()
print('PASS explicit cache clear did not redownload while shown, next visit fetched once',flush=True)

find('发现',True)
find('今日推荐')
adb('shell','input','swipe',405,580,405,1510,1150)
time.sleep(1.5)
ticks=adb('logcat','-d','-s','FixtureFeedback:I').count(b'Threshold')
assert ticks==1,ticks
print('PASS one pull threshold feedback dispatch',flush=True)
adb('shell','cmd','uimode','night','yes')
time.sleep(2)
find('电影',True)
find('电影测试1',True)
find('4星，占比38.4%')
screen('dark-movie')
def calls():
    return adb('logcat','-d','-s','FixtureComments:I').count(b'page id=')
before=calls()
find('评论',True)
find('模拟短评')
find('长评',True)
find('网页补充资料（长评和相关推荐等）未加载 · 访问被拒绝（403）。可在评论页单独查看短评。')
assert calls()==before+1,(before,calls())
screen('web-forbidden')
print('PASS 403 on web extras permits one separate short feed and identifies the missing resource',flush=True)
find('详情',True)
find('4星，占比38.4%')
adb('shell','input','keyevent',4)
find('电视剧',True)
find('电视剧测试1',True)
find('4星，占比38.4%')
find('评论',True)
find('网页补充资料（长评和相关推荐等）未加载 · 请求过于频繁（429）。已暂停获取本条目的其他公开资料。')
find('最新',True)
find('暂无已加载的短评，可稍后重新打开。')
screen('rate-limit')
assert calls()==before+1,(before,calls())
assert b'page id=501 ' not in adb('logcat','-d','-s','FixtureComments:I')
print('PASS 429 prevents both short comment requests; score distribution still visible',flush=True)

assert 0 <= logs().find("comments selected before 429") < logs().find("sending deferred 429"),logs()[-1000:]
print("PASS selected comments before delayed 429 and sent no short request",flush=True)
find("详情",True)
find("4星，占比38.4%")
adb("shell","input","keyevent",4)
find("电影",True)
find("电影测试5",True)
find("评论",True)
find("模拟短评")
find("最新",True)
find("豆瓣暂时拒绝访问，请稍后再试（403）")
find("长评",True)
find("评分分布未加载，未继续获取长评 · 访问被拒绝（403）。短评也暂时无法加载。")
assert calls()==before+3,(before,calls())
screen("double-denial")
print("PASS rating and second short feed both denied, long page explains missing reviews",flush=True)

find("详情",True)
find("我的标记")
adb("shell","input","keyevent",4)
find("电影测试6",True)
find("评论",True)
find("模拟短评")
assert calls()==before+4 and "extra requested" not in logs(),logs()[-500:]
screen("short-first")
app="com.github.bumblebee202111.doubean.pixel10.test"
adb("shell","input","keyevent",3)
time.sleep(1.9)
assert "extra requested" not in logs(), logs()[-500:]
adb("shell","am","start","-W","--activity-single-top","-n",app+"/com.github.bumblebee202111.doubean.MainActivity")
find("模拟短评")
assert calls()==before+4 and "extra requested" not in logs(),logs()[-500:]
assert logs().count("priority subject")==logs().count("priority rating")==1, logs()[-500:]
print("PASS resume retained checked rating and comments, background did not launch extra work",flush=True)
find("长评",True)
find("补充长评")
assert calls()==before+4 and logs().count("extra requested")==1,logs()[-500:]
print("PASS visible shorts loaded first, desktop held until long review, one read each",flush=True)
