"""Run M3 persistence checks on a disposable Android 16 emulator."""
import argparse
from pathlib import Path
import re
import subprocess
import time
from xml.etree import ElementTree

parser = argparse.ArgumentParser()
parser.add_argument("--port", default="5037")
parser.add_argument("--device", required=True)
parser.add_argument("--out", required=True, type=Path)
args = parser.parse_args()
args.out.mkdir(parents=True, exist_ok=True)
package = "com.picsort.demo"
base = ["adb", "-P", args.port, "-s", args.device]

def adb(*command, binary=False):
    raw = subprocess.check_output([*base, *map(str, command)], timeout=35)
    return raw if binary else raw.decode("utf-8", errors="replace").strip()

def nodes():
    remote = "/data/local/tmp/picsort-persistence.xml"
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
    visible = nodes()
    missing = [label for label in labels if not any(matches(n, label) for n in visible)]
    assert not missing, (missing, [(n.get("text"), n.get("content-desc")) for n in visible
                                   if n.get("text") or n.get("content-desc")])
    return visible

def coords(node):
    x0, y0, x1, y1 = map(int, re.findall(r"\d+", node.get("bounds")))
    return (x0+x1)//2, (y0+y1)//2

def tap(label):
    node = next(n for n in reversed(check(label)) if matches(n, label))
    adb("shell", "input", "tap", *coords(node))
    time.sleep(.6)

def screen(name):
    (args.out / (name + ".png")).write_bytes(adb("exec-out", "screencap", "-p", binary=True))

def back():
    adb("shell", "input", "keyevent", "KEYCODE_BACK")
    time.sleep(.6)

def cold():
    adb("shell", "am", "force-stop", package)
    adb("shell", "am", "start", "-W", "-n", package + "/.MainActivity")
    time.sleep(.8)

def permission(action, name):
    adb("shell", "pm", action, package, "android.permission.READ_MEDIA_" + name)

def current():
    return next(n.get("content-desc") for n in nodes() if
                n.get("content-desc", "").startswith(("照片，", "视频，")))

def hashes():
    return adb("shell", "sha256sum /sdcard/Pictures/PicSortM2/m2_*")

assert adb("shell", "getprop", "ro.build.version.sdk") == "36"
assert "sdk_gphone" in adb("shell", "getprop", "ro.product.model")
original = hashes()
assert len(original.splitlines()) == 4
adb("shell", "pm", "clear", package)
permission("grant", "IMAGES")
permission("grant", "VIDEO")
cold()
check("可访问媒体 · 共 165 项")
tap("设置")
tap("外观模式")
tap("深色")
tap("默认排序")
tap("最早拍摄")
back()

tap("查看全部")
tap("PicSortM2")
check("已查看 1 / 4", "当前位置 1 / 4")
original_card = current()
tap("删除")
check("已查看 2 / 4", "待删除 1 项", "当前位置 1 / 3")
resumed = current()
assert original_card != resumed
cold()
check("继续整理", "已查看 2 / 4 项", "待删除 1 项")
screen("01_冷启动后恢复进度")
tap("继续整理")
assert current() == resumed
tap("撤销标记")
check("待删除 0 项", "当前位置 1 / 4")
assert current() == original_card
print("PASS one mark, viewed count, URI focus and undo survive forced process death", flush=True)
back()
tap("设置")
check("深色", "最早拍摄")
screen("02_重启后恢复偏好")
tap("默认排序")
tap("文件从大到小")
back()
tap("继续整理")
assert current() == original_card
back()
tap("新建整理")
check("新建整理？", "取消")
tap("取消")
check("继续整理", "已查看 2 / 4 项")
print("PASS DataStore restores preferences; changing sort leaves the saved snapshot until explicit replacement", flush=True)

tap("查看全部")
tap("PicSortM2Paging")
check("新建整理？")
tap("新建整理")
items = check("当前位置 1 / 161", "删除")
x, y = coords(next(n for n in items if matches(n, "删除")))
for _ in range(10):
    adb("shell", "input", "tap", x, y)
    time.sleep(.62)
check("待删除 10 项", "已查看 11 / 161", "当前位置 1 / 151")
after_ten = current()
cold()
check("继续整理", "已查看 11 / 161 项", "待删除 10 项")
tap("继续整理")
assert current() == after_ten
tap("待删除 10 项")
check("10 项待删除", "M3 只读模式")
screen("03_重启后保留十项标记")
back()
print("PASS ten marks and their active snapshot persist as a completed transaction", flush=True)

permission("revoke", "IMAGES")
cold()
check("仅授权视频", "待删除 10 项")
tap("待删除 10 项")
check("10 项当前不可访问 · 标记继续保留", "当前没有可访问的标记媒体")
screen("04_权限缩小后隐藏媒体并保留标记")
permission("grant", "IMAGES")
cold()
tap("继续整理")
assert current() == after_ten
tap("撤销标记")
check("待删除 9 项")
back()
tap("设置")
tap("重置整理记录")
check("确认重置", "取消")
tap("取消")
back()
check("继续整理", "待删除 9 项")
tap("设置")
tap("重置整理记录")
tap("确认重置")
back()
cold()
check("开始整理", "待删除 0 项")
assert original == hashes()
print("PASS revoke and regrant recover stored marks; confirmed reset persists; original hashes unchanged", flush=True)
