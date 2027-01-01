"""Check one KEYCODE_BACK per poster opening using the offline ART sampling variant."""
from pathlib import Path
from collect_profile import PACKAGE, broadcast, shell

exec(Path("tools/ui_smoke.py").read_text().split("\nfind('图书测试1')", 1)[0])
broadcast("SKIP_FILE", "--es", "EXTRA_SKIP_FILE_OPERATION", "WRITE_SKIP_FILE")
shell("am", "force-stop", PACKAGE)
assert "Success" in shell("cmd", "package", "compile", "-f", "-m", "verify", PACKAGE)
shell("pm", "art", "clear-app-profiles", PACKAGE)
print(shell("am", "start", "-W", "-n", PACKAGE + "/com.github.bumblebee202111.doubean.MainActivity"))
find("图书测试1", True)
find("5星，占比48.2%")
for n in range(30):
    find("查看大图", True)
    find("关闭大图")
    focus = [s.strip() for s in shell("dumpsys", "window").splitlines() if "mCurrentFocus=" in s or "mFocusedApp=" in s]
    print("MEASURE before poster back", n+1, focus, flush=True)
    adb("shell", "input", "keyevent", 4)
    try:
        find("5星，占比48.2%")
    except Exception:
        print(adb("logcat","-d","-s","BackNavigationController:I","InputDispatcher:W",
                  "WindowOnBackDispatcher:W","ActivityTaskManager:W","ActivityManager:W").decode()[-2800:])
        raise
    if n in (0,29):
        screen("poster-return-"+str(n+1))
    print("PASS single poster back", n+1, flush=True)
