"""Three CI runners, one clean offline API 37 .collect process per runner."""
import json
import os
import re
import statistics
import time
import shelf_100 as bench

COMPONENT = bench.APP + "/com.github.bumblebee202111.doubean.MainActivity"
DURATION = 600
observations = []
gestures = 0


def elapsed():
    return time.monotonic() - bench.started


def sample(stage):
    bench.mem(stage)
    observations.append((elapsed(), bench.pss[-1]))


def visible(stage, save=False):
    for attempt in range(3):
        grid = bench.snap(stage) if save else bench.nodes()
        ids = sorted({int(i) for i in re.findall("试读卷([0-9]+)", " ".join(grid))})
        if ids:
            bench.emit("position", stage=stage, first=min(ids), last=max(ids))
            return grid, min(ids), max(ids)
        time.sleep(1)
    raise AssertionError(("no visible covers", stage, list(grid)[:15]))


def moves(forward, count, stage, gentle=False):
    global gestures
    for _ in range(count):
        if elapsed() >= DURATION:
            break
        if gentle:
            # Slow near the top to avoid a pull-to-refresh after a long fling.
            bench.sh("input", "swipe", 510, 650, 510, 1290, 730)
            time.sleep(.55)
        else:
            bench.swipe(forward)
        gestures += 1
        if gestures % 2 == 0:
            sample(stage)


def frames(tag, forward):
    global gestures
    bench.profile(tag, forward)
    gestures += 4


def first_pass():
    frames("first",True)
    for i in range(15):
        if "timeout at 72" in bench.logs():
            break
        moves(True,2,"first-down")
        if i in (7,12):
            visible("initial-progress")
    assert "timeout at 72" in bench.logs(), "third-page failure never reached"
    for _ in range(4):
        moves(True,2,"failure")
        grid=bench.nodes()
        retry=next((n for label,n in grid.items() if "重试" in label and "失败" in label),None)
        if retry is not None:
            break
    assert retry is not None, "missing retry button"
    assert "page start=72 " not in bench.logs(), "unexpected automatic retry"
    bench.tap(retry)
    for _ in range(10):
        time.sleep(.8)
        if "page start=72 received=36" in bench.logs():
            break
    assert "page start=72 received=36" in bench.logs(), "retry did not deliver page 3"
    bench.emit("retry", offset=72)
    for i in range(19):
        moves(True,7,"first-down")
        if "page start=324 received=36" in bench.logs():
            break
        if i%3==1:
            visible("advancing")
    offsets=[int(i) for i in re.findall(r"page start=(\d+) received=36",bench.logs())]
    assert offsets==list(range(0,360,36)), offsets
    for _ in range(4):
        moves(True,4,"bottom")
        grid,_,last=visible("bottom")
        if last==351 and "已看完本栏目" in grid:
            break
    assert last==351 and "已看完本栏目" in grid, "incomplete bottom"
    visible("ten-pages", True)
    bench.emit("ten-pages", offsets=offsets, distinct=351)
    frames("reverse", False)


def run():
    assert bench.sh("getprop","ro.kernel.qemu")=="1" and bench.sh("getprop","ro.build.version.sdk")=="37"
    bench.sh("logcat","-c")
    bench.sh("am","start","-W","-n",COMPONENT)
    bench.pid=bench.sh("pidof",bench.APP)
    assert bench.pid.isdigit()
    time.sleep(6)
    visible("cold", True)
    # Do not count AVD boot, app startup or first UI dump towards the soak.
    bench.started=time.monotonic()
    bench.emit("begin",round=int(os.environ["SOAK_ROUND"]),pid=bench.pid,duration=DURATION)
    sample("start")
    first_pass()
    down=False
    returns=0
    bottoms=1
    resumed=False
    previous=None
    stalled=0
    while elapsed()<DURATION:
        grid,lo,hi=visible("cycle")
        current=(lo,hi,down)
        stalled=stalled+1 if current==previous else 0
        assert stalled<4, ("no movement",current)
        previous=current
        if not down and lo<=6:
            # A restored old block must contain both text and decoded image markers.
            visible("first-block-"+str(returns), True)
            sample("first-block")
            returns+=1
            down=True
            if elapsed()<DURATION-12:
                frames("warm-"+str(returns),True)
            continue
        if down and hi==351:
            bottoms+=1
            sample("last-block")
            down=False
            if elapsed()<DURATION-12:
                frames("back-"+str(bottoms),False)
            continue
        if not resumed and 270<elapsed()<DURATION-35 and 40<lo<295:
            bench.sh("input","keyevent",3)
            time.sleep(3)
            sample("background")
            bench.sh("am","start","-W","--activity-single-top","-n",COMPONENT)
            time.sleep(3)
            _,a,b=visible("resumed",True)
            sample("resumed")
            assert max(lo,a)<=min(hi,b), ("position lost after resume",lo,hi,a,b)
            resumed=True
        if not down and lo<25:
            moves(False, 1 if lo<12 else 2,"reverse-near-top",gentle=True)
        else:
            distance=351-hi if down else lo-1
            moves(down, min(9,max(1,distance//10)), "down" if down else "up")
    sample("finish")
    seconds=elapsed()
    assert returns>=1 and seconds>=DURATION, ("missing full reverse",returns,seconds)
    assert "FATAL EXCEPTION" not in bench.sh("logcat","-d","--pid",bench.pid,"-s","AndroidRuntime:E")
    # First and last two minutes are comparable windows, not a leak test.
    early=[v for t,v in observations if t<=120]
    late=[v for t,v in observations if t>=DURATION-120]
    assert early and late
    time.sleep(10)
    bench.mem("idle10")
    rows=[json.loads(line) for line in (bench.OUT/"trace.jsonl").read_text().splitlines()]
    windows=[r for r in rows if r["event"]=="frames"]
    bench.emit("summary",round=int(os.environ["SOAK_ROUND"]),seconds=round(seconds,2),swipes=gestures,
               fullReturns=returns,bottoms=bottoms,resumed=resumed,pssSamples=len(observations),
               peak_MB=max(v for _,v in observations),earlyMedian_MB=round(statistics.median(early),3),
               lateMedian_MB=round(statistics.median(late),3),idle10_MB=bench.pss[-1],
               above260=sum(v>260 for _,v in observations),
               windows=len(windows),frames=sum(w["Total frames rendered"] for w in windows),
               jank=sum(w["Janky frames"] for w in windows),source="Android 17 emulator, offline collect build")


if __name__=="__main__":
    bench.started=time.monotonic()
    bench.pss=[]
    try:
        run()
    except Exception as exc:
        bench.emit("failed", reason=type(exc).__name__,swipes=gestures)
        print(bench.logs()[-1100:])
        print(bench.sh("logcat","-d","-s","AndroidRuntime:E")[-1600:])
        (bench.OUT/"failure.png").write_bytes(bench.adb("exec-out","screencap","-p"))
        raise
