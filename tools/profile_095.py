"""Measure a bounded journey on disposable Android 17. Never sign or upload the fixture APK."""
import os
from pathlib import Path
import runpy
import sys
from collect_profile import PACKAGE, broadcast, run, shell

if sys.argv[1] == "prepare":
    assert os.environ.get("DOUBEAN_UI_FIXTURE") == "1"
    fixture = runpy.run_path("tools/ui_fixture.py")
    fixture["patch"](fixture["base"] / "data/Catalog.kt", ".pixel10.test/", ".pixel10.collect/")
    assert "android.permission.INTERNET" not in Path("app/src/main/AndroidManifest.xml").read_text()
    Path("app/src/main/baseline-prof.txt").unlink(missing_ok=True)
    sys.exit(0)

assert sys.argv[1] == "sample"
exec(Path("tools/ui_smoke.py").read_text().split("\nfind('图书测试1')", 1)[0])
broadcast("SKIP_FILE", "--es", "EXTRA_SKIP_FILE_OPERATION", "WRITE_SKIP_FILE")
shell("am", "force-stop", PACKAGE)
assert "Success" in shell("cmd", "package", "compile", "-f", "-m", "verify", PACKAGE)
shell("pm", "art", "clear-app-profiles", PACKAGE)
print(shell("am", "start", "-W", "-n", PACKAGE + "/com.github.bumblebee202111.doubean.MainActivity"))
find("今日推荐")
find("我的", True)
find("模拟用户")
find("最近标记")
find("发现", True)
find("分类筛选",True)
find("探索图书")
find("历史",True)
find("查看作品",True)
find("探索条目1")
find("年度榜单",True)
find("年度测试图书")
find("新书速递",True)
find("今日推荐")
print("PASS ART journey account, filter, explore and annual list",flush=True)
find("电影", True)
find("电影测试1")
find("电视剧", True)
find("电视剧测试1")
find("图书", True)
find("图书测试1")
for start,end in [(1440,525),(430,1510),(430,1510)]:
    adb("shell","input","swipe",410,start,410,end,610)
    time.sleep(1)
find("图书测试1", True)
find("5星，占比48.2%")
find("查看大图",True)
find("关闭大图")
adb("shell","input","keyevent",4)
find("5星，占比48.2%")
print("PASS ART journey full-screen poster",flush=True)
find("评论", True)
find("模拟短评")
find("长评", True)
find("测试长评", True)
find("第一段公开长评")
adb("shell","input","swipe",410,1450,410,525,530)
time.sleep(1)
for target in ["测试长评", "详情", "今日推荐"]:
    adb("shell","input","keyevent",4)
    find(target)
find("搜索", True)
find("搜索历史")
adb("shell","input","text","Demo")
adb("shell","input","keyevent","66")
find("Demo图书测试1")
time.sleep(6)
broadcast("SAVE_PROFILE")
time.sleep(3)
shell("am", "force-stop", PACKAGE)
print(shell("pm", "dump-profiles", "--dump-classes-and-methods", PACKAGE))
out = Path("sample")
out.mkdir(exist_ok=True)
raw = out / "raw.txt"
run("adb", "pull", "/data/misc/profman/" + PACKAGE + "-primary.prof.txt", raw)
lines = raw.read_text().splitlines()
# Keep only visited, stable app classes and methods. Drop fixture data sources,
# inline-cache type observations and generated synthetic lambda classes.
rules = set()
for entry in lines:
    rule = entry.split("+", 1)[0]
    match = re.fullmatch(r"[HSP]*Lcom/github/bumblebee202111/doubean/([\w/]+);(?:->(.+))?", rule)
    if not match or not (match[1].startswith(("ui/", "core/theme/")) or
                         match[1] in ("MainActivity", "DoubeanApplication")):
        continue
    if match[2] and ("$" in match[2] or "lambda" in match[2].lower()):
        continue
    rules.add(rule)
for name in ("MainActivity","ui/ShelfKt","ui/DetailsScreenKt","ui/ArticleKt","ui/SearchResultsKt"):
    assert any("/"+name+";" in rule for rule in rules), name
assert len(rules) >= 50
(out / "baseline-prof.txt").write_text("\n".join(sorted(rules)) + "\n")
print("PASS Android 17 ART entries", len(lines), "production rules", len(rules),
      "classes", sum("->" not in x for x in rules), "methods", sum("->" in x for x in rules))
