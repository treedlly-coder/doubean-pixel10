"""Android emulator smoke tests against tools/ui_fixture.py, never a real account."""
import subprocess, time, re
from pathlib import Path
from xml.etree import ElementTree as ET

def adb(*args):
    return subprocess.check_output(['adb', *map(str,args)],timeout=20)

def screen(name):
    Path('screens').mkdir(exist_ok=True)
    Path('screens', name+'.png').write_bytes(adb('exec-out','screencap','-p'))

def find(label, tap=False):
    for _ in range(7):
        time.sleep(.85)
        adb("shell","uiautomator","dump","/data/local/tmp/window.xml")
        root=ET.fromstring(adb('exec-out','cat','/data/local/tmp/window.xml'))
        # Cold boot on a small runner can briefly stall Android's launcher or
        # system process. Never dismiss a Doubean failure.
        if any(n.get('text') in {"Pixel Launcher isn't responding", "System UI isn't responding",
                                 "Process system isn't responding"} for n in root.iter('node')):
            wait = next(n for n in root.iter('node') if n.get('text') == 'Wait')
            x,y,r,b=map(int,re.findall('[0-9]+',wait.get('bounds')))
            adb('shell','input','tap',(x+r)//2,(y+b)//2)
            continue
        for node in root.iter('node'):
            if label in [node.get('text'),node.get('content-desc')]:
                if tap:
                    x,y,r,b=map(int,re.findall('[0-9]+',node.get('bounds')))
                    adb('shell','input','tap',(x+r)//2,(y+b)//2)
                print('UI OK',label,flush=True)
                return
    screen('failure')
    print([node.get('text') for node in root.iter('node')],flush=True)
    print(adb('logcat','-d','-s','AndroidRuntime:E').decode()[-3000:])
    raise AssertionError(label)

find('图书测试1')
find('新书速递')
screen('discovery')
find('搜索',True)
find('搜索历史')
adb('shell','input','text','Demo')
adb('shell','input','keyevent','66')
find('Demo图书测试1')
find('电视剧',True)
find('Demo电视剧测试1')
find('加载更多',True)
find('影视 · 网络超时，请检查连接')
find('重试',True)
find('Demo电视剧测试3')
screen('search')
find('Demo电视剧测试1',True)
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
find('电视剧',True)
find('热门剧集')
find('图书',True)
find('新书速递')
find('图书测试1',True)
find('5星，占比48.2%')
find('1星，占比1.4%')
screen('chart')
find('我的评分')
find('标记读过并评 4 星',True)
find('保存评分')
screen('detail')
adb('shell','input','swipe','685','723','101','724','340')
find('模拟短评')
adb('shell','input','keyevent','4')
find('我的评分')
adb('shell','input','keyevent','4')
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
