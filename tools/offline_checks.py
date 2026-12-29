"""Check the real account policy and its in-page marker without an Android SDK or network."""
import subprocess
import tempfile
from pathlib import Path
from xml.etree import ElementTree
import tomllib
import zipfile
import re

ROOT = Path(__file__).resolve().parents[1]
JAVA = Path('com/github/bumblebee202111/doubean')
LOGIN = ROOT / 'app/src/main/java' / JAVA / 'feature/login'
TEST = ROOT / 'app/src/test/java' / JAVA / 'PolicyChecks.java'


def main():
    for file in ROOT.glob('app/src/**/*.xml'):
        ElementTree.parse(file)
    with (ROOT / 'gradle/libs.versions.toml').open('rb') as f:
        versions = tomllib.load(f)['versions']
        assert (versions['minSdk'], versions['compileSdk'], versions['targetSdk']) == ('36', '37', '37')
    with zipfile.ZipFile(ROOT / 'gradle/wrapper/gradle-wrapper.jar') as jar:
        assert jar.testzip() is None
        assert 'org/gradle/wrapper/GradleWrapperMain.class' in jar.namelist()
    files = list(ROOT.glob('app/src/main/java/**/*.kt'))
    for file in files:
        code = file.read_text(encoding='utf-8')
        assert 'getCookie(' not in code and 'addJavascriptInterface' not in code
        if file.name != 'AccountPage.kt':
            assert 'WebView(' not in code, file
    icons = next(file for file in files if file.name == "Glyph.kt").read_text()
    declared=set(re.findall(r"val (\w+) by symbol",icons))
    references=set(re.findall(r"Glyph\.(\w+)", "\n".join(file.read_text() for file in files)))
    assert declared and declared == references, declared ^ references
    assert "material-icons-extended" not in (ROOT / "gradle/libs.versions.toml").read_text()
    print("Local vector symbols checked:", len(declared),flush=True)
    print('Resources, SDK levels, wrapper archive and WebView placement checked.', flush=True)
    with tempfile.TemporaryDirectory() as path:
        subprocess.run(['java', '-m', 'jdk.compiler/com.sun.tools.javac.Main', '-encoding', 'UTF-8',
                        '-d', path, *map(str, LOGIN.glob('*.java')), str(TEST)], check=True)
        subprocess.run(['java', '-cp', path, 'com.github.bumblebee202111.doubean.PolicyChecks'], check=True)
    code = (LOGIN / 'WebPolicy.java').read_text(encoding='utf-8')
    proof = re.search(r'PROOF = """(.*?)""";', code, flags=re.S).group(1).strip()
    subprocess.run(['node', str(ROOT / 'tools/markers.cjs')], input=proof, text=True, check=True)
    subprocess.run(["node", str(ROOT / "tools/account-tests.cjs")], cwd=ROOT, check=True)


if __name__ == '__main__':
    main()
