"""Use the same physical taps on the previous and fixed app via the Android input service."""
import sys
from pathlib import Path
# Reuse the exact same view dump/tap helpers on both builds.
exec(Path('tools/ui_smoke.py').read_text().split("\nfind('图书测试1')",1)[0])
previous=sys.argv[1]=='previous'
def logs():
    return adb('logcat','-d','-s','CapsuleTest:I').decode()
def until(test,seconds=8):
    end=time.monotonic()+seconds
    while time.monotonic()<end:
        if test(logs()): return True
        time.sleep(.2)
    return False
def tap(bounds):
    x,y,r,b=bounds
    adb('shell','input','tap',(x+r)//2,(y+b)//2)
def at_home():
    return until(lambda log:'tab=0' in log.split('pending BOOK')[-1],5)
def dump():
    xml='/data/local/tmp/nav.xml'
    # Android may briefly report a null accessibility root during cold start.
    # Retry only fresh tree reads. Never repeat the gesture under test.
    for _ in range(5):
        adb('shell','rm','-f',xml)
        adb('shell','uiautomator','dump',xml)
        raw=adb('exec-out','cat',xml)
        if raw.strip().startswith(b'<'):
            return ET.fromstring(raw)
        time.sleep(.5)
    raise AssertionError('no fresh UI tree from accessibility service')
def close_stalled_launcher(tree):
    # Android 17 can show the launcher's cold-boot ANR repeatedly after "Wait".
    # Close only that launcher on this disposable AVD, never an app under test.
    nodes=list(tree.iter('node'))
    if not any(n.get('text')=="Pixel Launcher isn't responding" for n in nodes): return False
    assert not any("isn't responding" in (n.get('text') or '') and n.get('text')!="Pixel Launcher isn't responding" for n in nodes)
    button=next(n for n in nodes if n.get('text')=='Close app')
    tap(tuple(map(int,re.findall(r'\d+',button.get('bounds')))))
    print('MEASURE dismissed stalled Pixel Launcher on the AVD',flush=True)
    time.sleep(2)
    return True
def prepare():
    for _ in range(4):
        tree=dump()
        if close_stalled_launcher(tree): continue
        if any(n.get('text')=='今日推荐' for n in tree.iter('node')):
            return
        time.sleep(1)
    screen('cold-boot')
    raise AssertionError('launcher did not yield to the application')
def enter_account(right):
    # Only before any login or reader activity, allow the emulator launcher
    # to settle. Never dismiss a Doubean ANR. Never retry the tap being tested.
    for attempt in range(3):
        if 'tab=1' in logs(): break
        tree=dump()
        prompts={n.get('text','') for n in tree.iter('node')}
        if close_stalled_launcher(tree): continue
        if prompts & {"System UI isn't responding","Process system isn't responding"}:
            print("MEASURE system dialog before login",flush=True)
            wait=next(n for n in tree.iter('node') if n.get('text')=='Wait')
            tap(tuple(map(int,re.findall(r'\d+',wait.get('bounds')))))
            time.sleep(1.5)
            continue
        assert not any("isn't responding" in (label or '') for label in prompts)
        assert '今日推荐' in prompts
        assert 'pending BOOK' not in logs()
        if 'tab=1' in logs(): break
        tap(right)
        if until(lambda s:'tab=1' in s,3): break
        screen('setup-'+str(attempt))
        print('MEASURE setup still on discovery before login',flush=True)
    assert 'tab=1' in logs(), 'initial navigation to account'
    find('去登录',True)
def viewport():
    rects=[tuple(map(int,re.findall(r'\d+',n.get('bounds')))) for n in dump().iter('node')
           if n.get('scrollable')=='true' and n.get('package','').endswith('.pixel10.test')]
    return max((b for x,y,r,b in rects if b-y>700),default=0)
def verify_live_read():
    # The normal WebView and account.js load books, then await a delayed movie
    # fetch. All checks below happen before the pending fetch can return.
    prepare()
    find('今日推荐')
    enter_account(find('我的','bounds'))
    assert until(lambda s:'GET MOVIE done' in s,30), 'book response must be processed before movie read'
    assert 'proof=ACTIVE' in logs() and 'complete=BOOK error=null' in logs()
    assert logs().count('GET BOOK ')==3
    if not previous:
        assert logs().count('PROFILE ')==1
        assert logs().index('PROFILE BOOK')<logs().index('GET BOOK done')
    time.sleep(.5)
    screen('pending-movie')
    adb('shell','input','swipe',545,981,545,319,570)
    moved=until(lambda s:'scrolled=true' in s,2)
    screen('pending-scroll')
    mode=adb('shell','settings','get','secure','navigation_mode').decode().strip()
    if mode=='2':
        # Use the same edge distance and duration as the API 37 detail-back probe.
        adb('shell','input','swipe',1,688,525,688,510)
    else:
        adb('shell','input','keyevent','4')
    returned=until(lambda s:'tab=0' in s.split('GET MOVIE done')[-1],4)
    screen('pending-back')
    print('MEASURE movie pending scroll',moved,'navigation mode',mode,'returned',returned,flush=True)
    if not previous:
        assert moved and returned and 'complete=MOVIE' not in logs()
        assert logs().count('GET MOVIE ')==1
        find('今日推荐')
        print('PASS native account scroll and system back while account.js is awaiting a film response',flush=True)
if len(sys.argv)>2 and sys.argv[2]=='slow':
    try:
        verify_live_read()
    finally:
        screen('slow-end')
        print(logs(),flush=True)
        print(adb('logcat','-d','-s','BackNavigationController:I','EdgeBackGestureHandler:I','WindowOnBackDispatcher:W').decode()[-900:])
        print(adb('logcat','-d','-s','AndroidRuntime:E').decode()[-1000:])
    sys.exit(0)
try:
    prepare()
    find('今日推荐')
    left, right=find('发现','bounds'),find('我的','bounds')
    lower=viewport()
    print('MEASURE list bottom',lower,'tab bounds',left,right,flush=True)
    screen('discovery')
    enter_account(right)
    assert until(lambda s:'pending BOOK' in s,24), 'waiting for verified fixture login'
    assert 'proof=ACTIVE' in logs()
    screen('during')
    assert 'reply' not in logs()
    tap(left)
    changed=at_home()
    print('MEASURE discovered during read',changed,flush=True)
    screen('tap')
    if not previous:
        assert changed and 'reply' not in logs() and until(lambda s:'disposed' in s), 'tab must interrupt the pending read'
        assert 'attached=false' in logs() and 'intercepted touch' not in logs()
        find('今日推荐')
        tap(right)
        assert until(lambda s:s.count('pending BOOK')==2,12)
        adb('shell','input','keyevent','4')
        assert until(lambda s:s.count('disposed')==2 and s.count('tab=0')>=3)
        assert 'reply' not in logs()
        find('今日推荐')
        print('PASS login return and second read can leave by tab and by back before reply',flush=True)
        assert lower>=1798, 'the viewport must extend to the screen bottom'
        x=left[0]//2
        y=(left[1]+left[3])//2
        before=find('图书测试4','bounds')
        adb('shell','input','swipe',x,y,x,y-460,760)
        time.sleep(1)
        now=[n for n in dump().iter('node') if n.get('text')=='图书测试4']
        assert not now or int(re.findall(r'\d+',now[0].get('bounds'))[1])<before[1]-60
        screen('through')
        # Fling distance varies with the AVD. Require a settled end from the
        # actual grid, independently of the measured label and tab positions.
        def at_grid_end(log):
            return log.rsplit('gridEnd=',1)[-1].startswith('true ')
        for _ in range(8):
            adb('shell','input','swipe',660,1420,660,320,360)
            if until(at_grid_end,1.6): break
        assert at_grid_end(logs()), 'book grid did not settle at the end'
        last=find('图书测试18','bounds')
        middle=find('图书测试17','bounds')
        ratings=[tuple(map(int,re.findall(r'\d+',n.get('bounds'))))
                 for n in dump().iter('node') if (n.get('text') or '').strip()=='8.6']
        counts=[tuple(map(int,re.findall(r'\d+',n.get('bounds'))))
                for n in dump().iter('node') if (n.get('text') or '').strip()=='62.5万人']
        assert counts and middle[3]<=max(b[3] for b in counts)<left[1], (counts,left)
        print('PASS vote count and last title clear the gesture capsule',counts[-1],left,flush=True)
        screen('last')
        assert last[3]<left[1],(last,left)
        assert middle[3]<left[1] and at_grid_end(logs()),(middle,left)
        assert ratings and middle[3]<=max(b[3] for b in ratings)<left[1], (ratings,left)
        print('MEASURE last center title and rating bottom',middle,max(b[3] for b in ratings),flush=True)
        print('PASS swipe from side of capsule, last row visible above capsule',last,flush=True)
finally:
    screen('end')
    print(logs(),flush=True)
    print(adb('logcat','-d','-s','AndroidRuntime:E').decode()[-1000:])
