"""Boot the fixture process afresh for each first-tap check. Never retry an input."""
from pathlib import Path
exec(Path("tools/ui_smoke.py").read_text().split("\nfind('图书测试1')",1)[0])
package="com.github.bumblebee202111.doubean.pixel10.test"
component=package+"/com.github.bumblebee202111.doubean.MainActivity"
# Full-density portrait, first click after thirty independent cold starts. No tap replay.
adb("shell","am","force-stop",package)
adb("shell","wm","size","1080x2424")
adb("shell","wm","density","420")
for index in range(30):
    adb("shell","am","force-stop",package)
    adb("shell","am","start","-W","-n",component)
    find("分类筛选",True)
    find("探索图书")
    print("PASS cold tap",index+1,flush=True)
    if index in (0,14,29):
        screen("cold-"+str(index+1))
        adb("shell","input","keyevent",4)
        find("62.5万人")
        screen("portrait-"+str(index))
print("PASS first filter tap on 30 cold launches at 1080x2424 / 420 dpi",flush=True)
