"""Home exercise for the unmodified signed build on a disposable AVD only."""
from pathlib import Path
from xml.etree import ElementTree as ET
import io, json, time, re, subprocess, os, threading, statistics
from PIL import Image

APP = os.environ['APP']
CASE = os.environ['CASE']
PUBLIC = CASE == 'public'
OUT = Path('measurements')
out = (OUT/'trace.jsonl').open('w',encoding='utf8')
def adb(*a):
    return subprocess.check_output(['adb', *map(str,a)], timeout=28)
def sh(*a):
    return adb('shell', *a).decode(errors='replace').strip()
def emit(what, **fields):
    row=dict(event=what,t=round(time.monotonic()-start,2),**fields)
    txt=json.dumps(row,ensure_ascii=False)
    print('BENCH',txt, flush=True)
    print(txt,file=out,flush=True)
    return row
def sample(stage):
    current=sh('pidof',APP)
    assert current==pid,(current,pid)
    raw=sh('dumpsys','meminfo','-s',pid)
    pairs={k:int(v.replace(',','')) for k,v in re.findall(r'(TOTAL PSS|TOTAL RSS|TOTAL SWAP PSS|TOTAL SWAP|Java Heap|Native Heap|Graphics|Code|Private Other):\s*([0-9,]+)',raw)}
    if 'TOTAL PSS' not in pairs:
        print(raw[-1900:])
        raise RuntimeError('PSS unavailable')
    (OUT/'meminfo.txt').open('a').write(stage+'\n'+raw+'\n')
    return emit('mem',stage=stage,**pairs)
def grid():
    for _ in range(5):
        try:
            f='/data/local/tmp/bench100.xml'
            sh('rm','-f',f)
            sh('uiautomator','dump',f)
            tree=ET.fromstring(adb('exec-out','cat',f))
        except (ET.ParseError, subprocess.SubprocessError):
            time.sleep(.6)
            continue
        nodes=list(tree.iter('node'))
        if any(n.get('text') in ["Pixel Launcher isn't responding","System UI isn't responding","Process system isn't responding"] for n in nodes):
            btn=next((n for n in nodes if n.get('text')=="Wait"),None)
            if btn is not None:
                click(btn)
                time.sleep(1)
                continue
        active = [n for n in nodes if n.get('package')==APP]
        if active: return active
        time.sleep(1)
    print(sh('logcat','-d','-s','AndroidRuntime:E')[-800:])
    raise AssertionError('app not foreground')
def click(n):
    x,y,r,b=map(int,re.findall('[0-9]+',n.get('bounds')))
    sh('input','tap',(x+r)//2,(y+b)//2)
def change(label):
    n=next(n for n in grid() if n.get('text')==label)
    click(n)
    time.sleep(3 if not PUBLIC else 6)
def checkpoint(tag):
    nodes=grid()
    labels=[n.get(a,'') for n in nodes for a in ('text','content-desc') if n.get(a)]
    png=adb('exec-out','screencap','-p')
    (OUT/(tag+'.png')).write_bytes(png)
    img=Image.open(io.BytesIO(png))
    assert img.size==(1080,2424),img.size
    marker=0
    if not PUBLIC:
        marker=sum(n for n,rgb in (img.getcolors(3000000) or []) if all(abs(a-b)<=15 for a,b in zip(rgb,(234,40,118))))
    fails=sum(v in ('封面加载失败','暂无封面') for v in labels)
    sample_ids=sorted(set(int(x) for x in re.findall('样本([0-9]{2})',' '.join(labels))))
    blocked=any(x in v for v in labels for x in ('验证页','拒绝','受限','请求过于频繁','验证码'))
    scores=sum('分，热门短评' in v for v in labels)
    emit('screen',stage=tag,marker=marker,missing=fails,ids=sample_ids,blocked=blocked,scores=scores,
         visible=len(labels),sample=labels[:25] if not PUBLIC or len(labels)<22 else [])
    if not PUBLIC:
        assert sample_ids and marker>3000 and fails==0, 'missing fixture covers'
    return set(labels),blocked
def swipe(forward=True):
    y0,y1=(2010,690) if forward else (650,1920)
    sh('input','swipe',510,y0,510,y1,610)
    time.sleep(.55)
def profile(tag,seq):
    # No PSS reads or UI automation dumps inside measured frame windows.
    sh('dumpsys','gfxinfo',APP,'reset')
    for d in seq: swipe(d)
    time.sleep(.55)
    raw=sh('dumpsys','gfxinfo',APP,'framestats')
    (OUT/(tag+'-frames.txt')).write_text(raw)
    nums={}
    for key,pat in [('total','Total frames rendered:'),('jank','Janky frames:'),('p50','50th percentile:'),('p90','90th percentile:'),('p95','95th percentile:'),('p99','99th percentile:')]:
        m=re.search(pat+r'\s*(\d+)',raw)
        if m: nums[key]=int(m[1])
    frames=[]
    columns=[]
    for l in raw.splitlines():
        if l.startswith('Flags,'): columns=l.split(',')
        elif columns and re.match(r'^0,\d+,',l):
            row=dict(zip(columns,l.split(',')))
            finish=int(row.get('FrameCompleted','0'))
            begin=int(row['IntendedVsync'])
            if 0<finish-begin<10**10:frames.append(round((finish-begin)/1e6,3))
    if not nums: print(raw[:850])
    emit('gfx',stage=tag,valid=len(frames),over32=sum(t>32 for t in frames),**nums)
    assert sh('pidof',APP)==pid
def scan(tab):
    # A separate pass captures scrolling memory including in-flight image decoding.
    done=threading.Event()
    def loop():
        for _ in range(2):
            for d in (False,False,True,True): swipe(d)
        done.set()
    thread=threading.Thread(target=loop,daemon=True)
    thread.start()
    while thread.is_alive():
        sample(tab+'-active')
        done.wait(.65)
    thread.join()
    assert done.is_set()
    sample(tab+'-settled')
start=time.monotonic()
assert sh('getprop','ro.kernel.qemu')=='1'
print(sh('am','start','-W','-n',APP+'/com.github.bumblebee202111.doubean.MainActivity'))
pid=sh('pidof',APP)
assert pid.isdigit()
emit('start',case=CASE,pid=pid)
sample('launch')
time.sleep(7 if PUBLIC else 3)
valid=[]
for i,(tab,label) in enumerate([('book','图书'),('movie','电影'),('tv','电视剧')]):
    if i: change(label)
    sample(tab+'-top')
    before,blocked=checkpoint(tab+'-top')
    if blocked:
        print('Source restriction. Stopping the public run.')
        break
    profile(tab+'-down',[True]*4)
    sample(tab+'-end')
    after,blocked=checkpoint(tab+'-end')
    if blocked: break
    if before==after or len(after)<13:
        print('No verifiable scroll; ignoring',tab)
        continue
    valid.append(tab)
    profile(tab+'-warm',[False,False,True,True])
    sample(tab+'-warm')
    scan(tab)
    if not PUBLIC: checkpoint(tab+'-again')
if valid and not PUBLIC:
    change('图书')
    checkpoint('back-book')
    sample('back-book')
    for i in range(3):
        profile('repeat-'+str(i),[False,False,True,True])
        sample('repeat-'+str(i))
    checkpoint('book-last')
    time.sleep(10)
    sample('idle10')
    sh('input','keyevent',3)
    time.sleep(4)
    sample('background')
    sh('am','start','-W','-n',APP+'/com.github.bumblebee202111.doubean.MainActivity')
    time.sleep(3)
    sample('resume')
    checkpoint('resumed')
emit('finish',valid=valid,processes=sh('ps','-A').count(APP))
if not PUBLIC: assert len(valid)==3
