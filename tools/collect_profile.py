"""Collect a release-compatible profile from the isolated .collect APK on Android 16+."""
from pathlib import Path
import subprocess
import os
import time
import sys
from tempfile import TemporaryDirectory

ROOT = Path(__file__).resolve().parents[1]
PACKAGE = "com.github.bumblebee202111.doubean.pixel10.collect"
RECEIVER = PACKAGE + "/androidx.profileinstaller.ProfileInstallReceiver"
TARGET = ROOT / "app/src/main/baseline-prof.txt"


def run(*args):
    print(">", *map(str, args), flush=True)
    return subprocess.run(list(map(str, args)), cwd=ROOT, text=True, check=True,
                          stdout=subprocess.PIPE, encoding="utf-8", errors="replace").stdout.strip()


def shell(*args):
    return run("adb", "shell", *args)


def broadcast(action, *extras):
    result = shell("am", "broadcast", "-a", "androidx.profileinstaller.action." + action,
                   *extras, "-n", RECEIVER)
    print(result)
    code = "10" if action == "SKIP_FILE" else "12"
    if "result=" + code not in result:
        raise SystemExit("ProfileInstaller did not acknowledge the request. No profile saved.")


def main():
    if TARGET.exists():
        sys.exit("Move the existing baseline-prof.txt out of the source tree before recapturing.")
    if int(shell("getprop", "ro.build.version.sdk")) < 36:
        sys.exit("Android 16 or newer is required.")
    wrapper = "gradlew.bat" if os.name == "nt" else "gradlew"
    subprocess.run([str(ROOT / wrapper), ":app:assembleCollect"], cwd=ROOT, check=True)
    apk, = (ROOT / "app/build/outputs/apk/collect").glob("*.apk")
    if "Success" not in run("adb", "install", "-r", apk):
        sys.exit("Installation failed. Existing data was not removed.")
    broadcast("SKIP_FILE", "--es", "EXTRA_SKIP_FILE_OPERATION", "WRITE_SKIP_FILE")
    shell("am", "force-stop", PACKAGE)
    if "Success" not in shell("cmd", "package", "compile", "-f", "-m", "verify", PACKAGE):
        sys.exit("Cannot prepare compilation state.")
    shell("pm", "art", "clear-app-profiles", PACKAGE)
    shell("am", "start", "-W", "-n", PACKAGE + "/com.github.bumblebee202111.doubean.MainActivity")
    input("在采集版中依次浏览三个分类、滚动、搜索、打开详情和长评并返回。保持应用前台，完成后回车。")
    time.sleep(6)
    broadcast("SAVE_PROFILE")
    time.sleep(2)
    shell("am", "force-stop", PACKAGE)
    shell("pm", "dump-profiles", "--dump-classes-and-methods", PACKAGE)
    with TemporaryDirectory() as tmp:
        profile = Path(tmp) / "baseline-prof.txt"
        run("adb", "pull", "/data/misc/profman/" + PACKAGE + "-primary.prof.txt", profile)
        data = profile.read_text(encoding="utf-8")
        if "Lcom/github/bumblebee202111/doubean/" not in data:
            sys.exit("No app-specific classes were found. No baseline written.")
        with TARGET.open("x", encoding="utf-8", newline="\n") as out:
            out.write(data)
        print("Generated", TARGET, len(data.splitlines()), "lines")


if __name__ == "__main__":
    main()
