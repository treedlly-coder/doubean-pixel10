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
    sys.exit(0)

assert sys.argv[1]=="verify"
exec(Path("tools/ui_smoke.py").read_text().split("\nfind('图书测试1')",1)[0])
def probe():
    return adb("logcat","-d","-s","ScreenProbe:I").decode()
def prepare_photo(name):
    adb("shell","run-as",package,"cp","cache/cup.png","cache/"+name+".png")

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
before=probe().count("account hint already ready=true")
for orientation in [1,0]:
    adb("shell","wm","user-rotation","lock",orientation)
    time.sleep(2)
    find("更新昵称")
    find("豆瓣头像")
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
