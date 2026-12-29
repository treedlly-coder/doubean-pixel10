"""Instrument only the disposable no-internet build. Send edge gestures through Android."""
from pathlib import Path
import os, sys, runpy

if sys.argv[1] == 'prepare':
    assert os.environ.get('DOUBEAN_UI_FIXTURE')=='1'
    fixture=runpy.run_path('tools/ui_fixture.py')
    patch=fixture['patch']
    details=fixture['base']/'ui/DetailsScreen.kt'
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
