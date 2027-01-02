"""Disposable Android 17 .collect exercise. Data and covers are local, no account or private data."""
import json
import os
import re
import subprocess
import sys
import time
from io import BytesIO
from pathlib import Path
from xml.etree import ElementTree
from PIL import Image, ImageDraw

APP = "com.github.bumblebee202111.doubean.pixel10.collect"
OUT = Path("results")


def prepare():
    assert os.environ.get("DOUBEAN_UI_FIXTURE") == "1"

    def patch(path, needle, replacement):
        source = path.read_text()
        assert source.count(needle) == 1, needle
        path.write_text(source.replace(needle, replacement))

    main = Path("app/src/main")
    # Dependencies can merge this permission back into the disposable collect manifest.
    manifest = main / "AndroidManifest.xml"
    patch(manifest, '<manifest xmlns:android=', '<manifest xmlns:tools="http://schemas.android.com/tools" xmlns:android=')
    patch(manifest, '<uses-permission android:name="android.permission.INTERNET" />',
          '<uses-permission android:name="android.permission.INTERNET" tools:node="remove" />')
    patch(Path("app/build.gradle.kts"), 'listOf("arm64-v8a")', 'listOf("x86_64")')
    drawables = Path("app/src/collect/res/drawable-nodpi")
    drawables.mkdir(parents=True, exist_ok=True)
    names = []
    for i in range(1, 352):
        name = f"shelfbook{i:03}"
        im = Image.new("RGB", (600, 900), (42+i*27 % 138, 75+i*33 % 135, 60+i*47 % 145))
        draw = ImageDraw.Draw(im)
        draw.ellipse((72, 90, 528, 546), fill=(233, 237, 209))
        draw.rectangle((60, 653, 540, 760), fill=(234, 40, 118))
        draw.text((300, 307), f"{i:03}", fill=(41, 80, 70), anchor="mm", font_size=170)
        im.save(drawables / (name + ".jpg"), quality=85)
        names.append("com.github.bumblebee202111.doubean.R.drawable." + name)

    # Feed the normal request coalescing, JSON parser, deduplication and grid with synthetic
    # transport responses. Each successive page starts with the previous page's last row.
    catalog = main / "java/com/github/bumblebee202111/doubean/data/Catalog.kt"
    patch(catalog, '            fetch(url,referer)', '            fixtureResponse(url)')
    patch(catalog, '        val raw = url?.trim()', '''        if (url?.startsWith("android.resource://")==true) return url
        val raw = url?.trim()''')
    patch(catalog, "object Catalog {", """object Catalog {
    private val posters = intArrayOf(""" + ",\n".join(names) + """)
    private val fail = java.util.concurrent.atomic.AtomicBoolean(true)
    private suspend fun fixtureResponse(address: String): String {
        val uri = checkNotNull(address.toHttpUrlOrNull())
        if (uri.encodedPath.endsWith("/interests")) {
            val entry = JSONObject().put("id","10001").put("comment","分页验证短评")
            return JSONObject().put("total",1).put("interests",JSONArray().put(entry)).toString()
        }
        if (!uri.encodedPath.contains("/subject_collection/")) throw IOException("Offline fixture")
        val source = uri.encodedPath.substringAfter("subject_collection/").substringBefore("/")
        val start = checkNotNull(uri.queryParameter("start")).toInt()
        val count = checkNotNull(uri.queryParameter("count")).toInt()
        check(count in 1..36)
        val primary = source == "book_latest"
        val total = if (primary) 360 else 36
        kotlinx.coroutines.delay(160)
        if (primary && start == 72 && fail.getAndSet(false)) {
            android.util.Log.i("ShelfFixture", "timeout at 72")
            throw java.net.SocketTimeoutException()
        }
        val rows = JSONArray()
        for (n in start until minOf(start+count,total)) {
            val i = n + 1 - n/36
            val poster = posters[i-1]
            rows.put(JSONObject().put("id",i.toString()).put("title","试读卷"+i)
                .put("year","2026").put("rating",JSONObject().put("value",8.6).put("count",1234))
                .put("img","android.resource://com.github.bumblebee202111.doubean.pixel10.collect/"+poster))
        }
        if (primary) android.util.Log.i("ShelfFixture", "page start="+start+" received="+rows.length())
        return JSONObject().put("start",start).put("total",total).put("count",count)
            .put("subject_collection_items",rows).toString()
    }
""")


def adb(*args):
    return subprocess.check_output(["adb", *map(str,args)], timeout=35)


def sh(*args):
    return adb("shell", *args).decode(errors="replace").strip()


def emit(event, **fields):
    row = dict(event=event, elapsed=round(time.monotonic()-started,2), **fields)
    print("SHELF", json.dumps(row,ensure_ascii=False), flush=True)
    with (OUT/"trace.jsonl").open("a",encoding="utf8") as f:
        print(json.dumps(row,ensure_ascii=False), file=f)


def mem(stage):
    assert sh("pidof", APP)==pid
    data = sh("dumpsys","meminfo","-s",pid)
    fields = {k:int(v.replace(",","")) for k,v in re.findall(
        r"(TOTAL PSS|TOTAL RSS|Native Heap|Java Heap|Graphics|Code):\s*([0-9,]+)", data)}
    with (OUT/"meminfo.txt").open("a") as f:
        print(stage,data,file=f)
    pss.append(round(fields["TOTAL PSS"]*.001024,3))
    emit("memory",stage=stage,pss_MB=pss[-1],rss_MB=round(fields["TOTAL RSS"]*.001024,3))


def bounds(node):
    return tuple(map(int,re.findall("[0-9]+",node.get("bounds"))))


def tap(node):
    x,y,r,b = bounds(node)
    sh("input","tap",(x+r)//2,(y+b)//2)


def nodes():
    dest = "/data/local/tmp/fixture-100.xml"
    for _ in range(6):
        time.sleep(.7)
        sh("rm","-f",dest)
        try:
            sh("uiautomator","dump",dest)
            root = ElementTree.fromstring(adb("exec-out","cat",dest))
        except (ElementTree.ParseError, subprocess.SubprocessError):
            continue
        if any(n.get("text") in ("Pixel Launcher isn't responding","System UI isn't responding",
                                 "Process system isn't responding") for n in root.iter("node")):
            wait = next((n for n in root.iter("node") if n.get("text")=="Wait"),None)
            if wait is not None:
                tap(wait)
            continue
        result = {n.get(k):n for n in root.iter("node") for k in ("text","content-desc")
                  if n.get("package")==APP and n.get(k)}
        if result:
            return result
    raise AssertionError("No foreground shelf")


def snap(tag):
    grid=nodes()
    ids=sorted({int(n) for n in re.findall("试读卷([0-9]+)", " ".join(grid))})
    data=adb("exec-out","screencap","-p")
    (OUT/(tag+".png")).write_bytes(data)
    im=Image.open(BytesIO(data)).convert("RGB")
    assert im.size==(1080,2424)
    # Marker pixel count is a visual sanity check, independent of text accessibility.
    tiny=im.resize((270,606))
    count=sum(n for n,rgb in tiny.getcolors(200000) if all(abs(a-b)<19 for a,b in zip(rgb,(234,40,118))))
    emit("screen",stage=tag,ids=ids,marker=count)
    assert ids and count>200 and not {"封面加载失败","暂无封面"}.intersection(grid), list(grid)[:35]
    return grid


def swipe(forward=True):
    y,z=(1990,590) if forward else (610,1980)
    sh("input","swipe",510,y,510,z,510)
    time.sleep(.57)


def profile(tag,forward):
    # No dumpsys meminfo, screenshots or UI dumps inside frame windows.
    sh("dumpsys","gfxinfo",APP,"reset")
    for _ in range(4):
        swipe(forward)
    time.sleep(.7)
    data=sh("dumpsys","gfxinfo",APP,"framestats")
    (OUT/(tag+"-frames.txt")).write_text(data)
    keys=("Total frames rendered","Janky frames","50th percentile","95th percentile","99th percentile")
    stats={k:int(re.search(k+r":\s*(\d+)",data)[1]) for k in keys}
    assert stats["Total frames rendered"]>0
    emit("frames",stage=tag,**stats)


def logs():
    return sh("logcat","-d","-s","ShelfFixture:I")


def advance(marker):
    for i in range(120):
        current=logs()
        if marker in current:
            return
        swipe()
        if i%2==0:
            mem("down-"+str(i))
    raise AssertionError(("shelf stopped advancing",current[-850:],list(nodes())[:40]))


def run():
    global pid
    assert sh("getprop","ro.kernel.qemu")=="1" and sh("getprop","ro.build.version.sdk")=="37"
    sh("logcat","-c")
    sh("am","start","-W","-n",APP+"/com.github.bumblebee202111.doubean.MainActivity")
    pid=sh("pidof",APP)
    assert pid.isdigit()
    time.sleep(6)
    mem("launch")
    snap("book")
    profile("first",True)
    advance("timeout at 72")
    for _ in range(3):
        swipe()
    failed=snap("failed")
    assert logs().count("timeout at 72")==1 and "page start=72 " not in logs()
    retry=next(n for label,n in failed.items() if "重试" in label and "失败" in label)
    tap(retry)
    time.sleep(2)
    assert "page start=72 received=36" in logs()
    advance("page start=324 received=36")
    for _ in range(11):
        swipe()
        mem("last-page")
    grid=snap("end")
    assert "已看完本栏目" in grid and "试读卷351" in grid, list(grid)[:35]
    offsets=[int(s) for s in re.findall(r"page start=(\d+) received=36",logs())]
    assert offsets==list(range(0,360,36)), offsets
    emit("complete",offsets=offsets,fixtureDistinct=351,timeoutRetry=1)
    label,score=next((k,n) for k,n in grid.items() if "热门短评" in k and "试读卷" in k and
                     bounds(n)[1]>480 and bounds(n)[3]<1900)
    anchor=bounds(score)
    tap(score)
    time.sleep(1)
    for _ in range(6):
        comments = nodes()
        if "分页验证短评" in comments:
            break
    assert "分页验证短评" in comments, list(comments)[:31]
    sh("input","keyevent",4)
    time.sleep(2)
    restored=snap("restored")
    assert label in restored and abs(anchor[1]-bounds(restored[label])[1])<12
    emit("restored",label=label,before=anchor,after=bounds(restored[label]))
    profile("reverse",False)
    reverse=snap("reverse")
    assert "试读卷351" not in reverse
    mem("reverse")
    profile("warm",True)
    mem("warm")
    time.sleep(10)
    mem("idle")
    assert "FATAL EXCEPTION" not in sh("logcat","-d","--pid",pid,"-s","AndroidRuntime:E")
    emit("finish",pss_samples=len(pss),peak_pss_MB=max(pss),idle_pss_MB=pss[-1],
         target_MB=260,source="API 37 offline collect fixture, not Pixel hardware")


if __name__=="__main__":
    if sys.argv[1]=="prepare":
        prepare()
    else:
        assert sys.argv[1]=="measure"
        started=time.monotonic()
        pss=[]
        try:
            run()
        except Exception:
            print(logs()[-1200:])
            print(sh("logcat","-d","-s","AndroidRuntime:E")[-1800:])
            (OUT/"failure.png").write_bytes(adb("exec-out","screencap","-p"))
            raise
