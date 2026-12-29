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
                    print('chip bounds',label,x,y,r,b,flush=True)
                    if r-x<46 or x<30 or r>780:
                        break
                if tap=='center':
                    x,y,r,b=map(int,re.findall('[0-9]+',node.get('bounds')))
                    assert r-x>=46 and x>=30 and r<=780, (label,x,r)
                    return (x+r)//2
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
            adb('shell','input','swipe',675,seek_row,390,seek_row,600)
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
find('最新',True)
find('最新测试短评')
find('全部',True)
find('差评',True)
find('差评测试')
find('中评',True)
find('中评测试')
find('好评',True)
find('最新测试短评')
screen('comments')
find('长评',True)
find('测试长评',True)
find('第一段公开长评')
find('大字',True)
find('第二段测试正文')
screen('article')
adb('shell','input','keyevent','4')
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
find('影人 · 模拟导演',True)
find('相关作品')
find('模拟人物简介')
find('按年份',True)
find('按评分',True)
screen('person')
find('关闭',True)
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
def scene_calls():
    return adb('logcat','-d','-s','FixtureScene:I').decode().count('movie lead')
assert scene_calls()==1, 'one failed movie still request expected'
find('刷新',True)
for _ in range(25):
    time.sleep(.25)
    if scene_calls()>=2: break
assert scene_calls()==2, 'movie lead should retry once on refresh'
print('UI OK movie still retry',flush=True)
find('电视剧',True)
find('热门剧集')
find('电视剧测试1')
screen('shows')
find('图书',True)
find('新书速递')
chip_y=find('新书速递','position')
find('文学',seek_row=chip_y)
chip_x=find('文学','center')
find('文学',True)
find('探索条目1')
assert abs(find('文学','center')-chip_x)<=8, 'chip jumped entering exploration'
screen('chip-position')
adb('shell','input','keyevent','4')
find('今日推荐')
assert abs(find('文学','center')-chip_x)<=8, 'chip jumped after back'
print('UI OK chip position retained',chip_x,flush=True)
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
    adb('shell','wm','user-rotation','lock','1')
    time.sleep(2)
    find('电影测试1')
    find('★ 8.6')
    screen('cinema-wide-large')
    find('图书',True)
    for i in (1,2,3):
        find('图书测试'+str(i))
    screen('books-wide-large')
    adb('shell','settings','put','system','font_scale','2.0')
    time.sleep(2)
    for i in (1,2,3):
        find('图书测试'+str(i))
    screen('books-wide-200')
    find('电影',True)
    find('电影测试1')
    find('★ 8.6')
    screen('cinema-wide-200')
finally:
    adb('shell','wm','user-rotation','free')
    adb('shell','settings','put','system','font_scale','1.0')
