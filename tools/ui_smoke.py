"""Android emulator smoke tests against tools/ui_fixture.py, never a real account."""
import subprocess, time, re
from pathlib import Path
from xml.etree import ElementTree as ET

def adb(*args):
    return subprocess.check_output(['adb', *map(str,args)],timeout=20)

def screen(name):
    Path('screens').mkdir(exist_ok=True)
    Path('screens', name+'.png').write_bytes(adb('exec-out','screencap','-p'))

def find(label, tap=False, seek_row=None):
    root=ET.Element('hierarchy')
    for _ in range(8):
        time.sleep(.53)
        # The accessibility service is briefly not ready during cold boot.
        # Never read a stale dump or treat a missing element as a pass.
        dest="/data/local/tmp/window.xml"
        adb("shell","rm","-f",dest)
        adb("shell","uiautomator","dump",dest)
        try:
            root=ET.fromstring(adb('exec-out','cat',dest))
        except ET.ParseError:
            continue
        # Cold boot on a small runner can briefly stall Android's launcher or
        # system process. Never dismiss a Doubean failure.
        if any(n.get('text') in {"Pixel Launcher isn't responding", "System UI isn't responding",
                                 "Process system isn't responding"} for n in root.iter('node')):
            wait = next(n for n in root.iter('node') if n.get('text') == 'Wait')
            x,y,r,b=map(int,re.findall('[0-9]+',wait.get('bounds')))
            adb('shell','input','tap',(x+r)//2,(y+b)//2)
            continue
        for node in root.iter('node'):
            if label in [(node.get(k) or '').strip() for k in ('text','content-desc')]:
                if seek_row is not None:
                    x,y,r,b=map(int,re.findall('[0-9]+',node.get('bounds')))
                    if r-x<46 or r>=770:
                        break
                if tap=='position':
                    x,y,r,b=map(int,re.findall('[0-9]+',node.get('bounds')))
                    return (y+b)//2
                if tap:
                    x,y,r,b=map(int,re.findall('[0-9]+',node.get('bounds')))
                    mid=((x+r)//2,(y+b)//2)
                    if tap=='hold': adb('shell','input','swipe',*mid,*mid,750)
                    else: adb('shell','input','tap',*mid)
                print('UI OK',label,flush=True)
                return
        # A single swipe covers different distances depending on emulator load.
        # Scroll only while searching for the far chip, never on the position assertions.
        if seek_row is not None:
            adb('shell','input','swipe',685,seek_row,218,seek_row,430)
    screen('failure')
    print([node.get('text') for node in root.iter('node')],flush=True)
    print(adb('logcat','-d','-s','AndroidRuntime:E').decode()[-3000:])
    raise AssertionError(label)

find('图书测试1')
find('新书速递')
find('今日推荐')
find('图书测试2')
find('图书测试3')
find('分类探索')
screen('discovery')
find('分类探索',True)
find('探索图书')
adb('shell','input','keyevent','4')
find('冷门佳作',True)
find('探索条目1')
find('新书速递',True)
find('今日推荐')
find('图书测试1',True)
find('5星，占比48.2%')
find('1星，占比1.4%')
screen('chart')
find('其他版本',True)
find('候选测试版本')
screen('editions')
adb('shell','input','keyevent','4')
find('5星，占比48.2%',True)
find('可能含剧透，点击查看',True)
find('模拟隐藏剧透')
screen('filtered')
find('按时间',True)
find('长评',True)
find('测试长评')
adb('shell','input','keyevent','4')
find('我的评分')
find('标记读过并评 4 星',True)
find('保存评分')
screen('detail')
adb('shell','input','swipe','685','723','101','724','340')
find('热门短评',True)
find('全部',True)
find('模拟短评')
adb('shell','input','keyevent','4')
find('我的评分')
adb('shell','input','keyevent','4')
find('分类筛选',True)
find('探索图书')
screen('filters')
find('历史',True)
find('查看作品',True)
find('探索条目1')
screen('explore')
find('年度榜单',True)
find('年度测试图书')
find('2024',True)
find('年度图书')
screen('annual')
find('新书速递',True)
find('搜索',True)
find('搜索历史')
adb('shell','input','text','Demo')
adb('shell','input','keyevent','66')
time.sleep(1)
find('Demo图书测试1')
find('影人 · 模拟导演')
find('筛选',True)
find('评分',True)
find('应用筛选',True)
find('Demo图书测试1','hold')
find('快速标记')
find('标记读过并评 4 星',True)
find('保存评分',True)
find('保存到豆瓣？')
screen('quick')
adb('shell','input','keyevent','4')
find('关闭快速标记',True)
find('电视剧',True)
find('Demo电视剧测试1')
find('加载更多',True)
find('影视 · 网络超时，请检查连接')
find('重试',True)
find('Demo电视剧测试3')
screen('search')
find('Demo电视剧测试1',True)
find('豆瓣评分')
screen('tv')
find('我的评分')
find('查看大图',True)
find('关闭大图')
screen('zoom')
adb('shell','input','swipe','360','450','362','1100','320')
find('我的评分')
adb('shell','input','keyevent','4')
find('Demo电视剧测试3')
find('清空输入',True)
find('Demo')
find('退出搜索',True)
find('电影',True)
find('正在热映')
find('电影测试1')
screen('cinema')
find('电视剧',True)
find('热门剧集')
find('电视剧测试1')
screen('shows')
find('图书',True)
find('新书速递')
chip_y=find('新书速递','position')
find('文学',True,seek_row=chip_y)
find('探索条目1')
find('文学')
screen('chip-position')
adb('shell','input','keyevent','4')
find('文学')
find('我的',True)
find('最近标记')
screen('library')
find('在读',True)
find('网格显示',True)
find('列表显示')
screen('books')
find('图书测试1',True)
find('我的评分')
adb('shell','input','keyevent','4')
find('列表显示')
adb('shell','input','keyevent','4')
find('设置',True)
find('跟随系统壁纸取色')
screen('settings')

# Capture a large-font pass in the isolated emulator after the normal flow.
adb('shell','settings','put','system','font_scale','1.55')
try:
    adb('shell','am','force-stop','com.github.bumblebee202111.doubean.pixel10.test')
    adb('shell','am','start','-W','-n','com.github.bumblebee202111.doubean.pixel10.test/com.github.bumblebee202111.doubean.MainActivity')
    find('今日推荐')
    screen('book-large')
    find('电影',True)
    find('电影测试1')
    screen('cinema-large')
finally:
    adb('shell','settings','put','system','font_scale','1.0')
