"""Exercise real Android trash requests with three dedicated emulator fixtures."""
import argparse
from pathlib import Path
import re
import shlex
import subprocess
import time
from xml.etree import ElementTree

parser = argparse.ArgumentParser()
parser.add_argument("--port", default="5037")
parser.add_argument("--device", required=True)
parser.add_argument("--m3", required=True, type=Path)
parser.add_argument("--m4", required=True, type=Path)
parser.add_argument("--out", required=True, type=Path)
args = parser.parse_args()
args.out.mkdir(parents=True, exist_ok=True)
package = "com.picsort.demo"
directory = "/sdcard/Pictures/PicSortM4"
base = ["adb", "-P", args.port, "-s", args.device]
names = ("m4_coast.jpg", "m4_mountain.jpg", "m4_clip.mp4")

def adb(*command, binary=False):
    raw = subprocess.check_output([*base, *map(str, command)], timeout=50)
    return raw if binary else raw.decode("utf-8", errors="replace").strip()

def nodes():
    remote = "/data/local/tmp/picsort-m4-smoke.xml"
    for attempt in range(3):
        try:
            assert "dumped to" in adb("shell", "uiautomator", "dump", remote)
            return list(ElementTree.fromstring(adb("shell", "cat", remote)).iter("node"))
        except (AssertionError, subprocess.SubprocessError, ElementTree.ParseError):
            if attempt == 2:
                raise
            time.sleep(.6)

def matches(node, label):
    return label in (node.get("text"), node.get("content-desc"))

def check(*labels):
    result = nodes()
    missing = [label for label in labels if not any(matches(n, label) for n in result)]
    assert not missing, (missing, [(n.get("text"), n.get("content-desc")) for n in result
                                   if n.get("text") or n.get("content-desc")])
    return result

def click(node):
    x0, y0, x1, y1 = map(int, re.findall(r"\d+", node.get("bounds")))
    adb("shell", "input", "tap", (x0+x1)//2, (y0+y1)//2)
    time.sleep(.65)

def tap(label):
    click(next(n for n in reversed(check(label)) if matches(n, label)))

def back():
    adb("shell", "input", "keyevent", "KEYCODE_BACK")
    time.sleep(.65)

def cold():
    adb("shell", "am", "force-stop", package)
    adb("shell", "am", "start", "-W", "-n", package + "/.MainActivity")
    time.sleep(.8)

def screen(name):
    (args.out / (name + ".png")).write_bytes(adb("exec-out", "screencap", "-p", binary=True))

def scoped_hashes(expect_trashed):
    files = adb("shell", "ls", "-a", directory).splitlines()
    result = {}
    for name in names:
        matches_here = [file for file in files if file == name or
                        (file.startswith(".trashed-") and file.endswith("-" + name))]
        assert len(matches_here) == 1, (name, files)
        resolved = matches_here[0]
        assert (resolved != name) == expect_trashed, (name, resolved)
        result[name] = adb("shell", "sha256sum " + shlex.quote(directory + "/" + resolved)).split()[0]
    return result

def open_consent():
    tap("移入回收站")
    check("移入系统回收站？", "继续系统确认")
    tap("继续系统确认")
    visible = nodes()
    english = [n.get("text", "").strip() for n in visible if (n.get("text") or "").strip()]
    assert any("trash" in title.lower() or "回收站" in title for title in english), english
    assert any(n.get("package") != package and n.get("text") for n in visible), english
    return visible

def system_button(labels):
    visible = nodes()
    for n in reversed(visible):
        if n.get("package") != package and (n.get("text") or "").casefold() in labels:
            click(n)
            return
    raise AssertionError([(n.get("text"), n.get("resource-id")) for n in visible if n.get("text")])

assert adb("shell", "getprop", "ro.build.version.sdk") == "36"
assert "sdk_gphone" in adb("shell", "getprop", "ro.product.model")
original = scoped_hashes(expect_trashed=False)
if any(matches(n, "Deny") for n in nodes()):
    system_button({"deny"})
adb("shell", "pm", "clear", package)
assert "Success" in adb("install", "-r", "-d", args.m3)
for permission in ("READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO"):
    adb("shell", "pm", "grant", package, "android.permission." + permission)
cold()
tap("查看全部")
tap("PicSortM4")
check("当前位置 1 / 3")
for total in range(1, 4):
    tap("删除")
    check(f"待删除 {total} 项")
assert "Success" in adb("install", "-r", args.m4)
cold()
check("继续整理", "已查看 3 / 3 项")
tap("继续整理")
tap("待删除 3 项")
check("3 项待删除", "全部 (3)", "照片 (2)", "视频 (1)")
screen("01_M3升级后保留标记")
print("PASS Room v1 to v2 upgrade retains the M3 session and three marks", flush=True)

tap("移入回收站")
check("移入系统回收站？", "继续系统确认")
screen("02_应用内汇总确认")
tap("取消")
check("3 项待删除")
assert scoped_hashes(expect_trashed=False) == original

open_consent()
screen("03_Android系统确认")
system_button({"cancel", "don't allow", "don’t allow", "取消", "deny"})
check("整理结果", "已取消 · 标记保留", "3 项")
assert scoped_hashes(expect_trashed=False) == original
back()
check("3 项待删除")
print("PASS cancelling both confirmation layers keeps marks and original fixture files intact", flush=True)

open_consent()
adb("shell", "am", "force-stop", package)
cold()
# The OS can keep its existing consent window on the task after the app process dies.
# Explicitly dismiss that window before verifying that the app hasn't opened another.
if any(matches(n, "Deny") for n in nodes()):
    system_button({"deny"})
    cold()
tap("继续整理")
tap("待删除 3 项")
check("3 项待删除", "上次回收确认中断 · 可在此重新检查标记")
assert scoped_hashes(expect_trashed=False) == original
screen("04_中断保留标记")
print("PASS process death leaves markers pending and never replays the interrupted request", flush=True)

open_consent()
system_button({"move to trash", "trash", "allow", "move", "ok", "移入回收站", "允许", "确定"})
check("整理结果", "已核验移入", "3 项")
screen("05_三项逐一核验")
assert scoped_hashes(expect_trashed=True) == original
back()
check("0 项待删除")
cold()
tap("继续整理")
tap("整理结果")
check("已核验移入", "3 项", "全部待删除", "0 项")
print("PASS Android moved two photos and one video to trash, verified each item and retained their bytes", flush=True)
back()
back()
tap("设置")
tap("重置整理记录")
tap("确认重置")
back()
tap("待删除 0 项")
check("0 项待删除")
assert scoped_hashes(expect_trashed=True) == original
print("PASS resetting app records leaves the verified fixtures in Android's trash", flush=True)
