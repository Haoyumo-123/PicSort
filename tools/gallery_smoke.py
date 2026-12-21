"""API 36 permission and playback smoke test for the dedicated PicSort emulator."""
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
parser.add_argument("--permissions-only", action="store_true")
args = parser.parse_args()
args.out.mkdir(parents=True, exist_ok=True)
pkg = "com.picsort.demo"
base = ["adb", "-P", args.port, "-s", args.device]
tree_file = "/data/local/tmp/picsort-gallery.xml"
directory = "/sdcard/Pictures/PicSortM2"

def adb(*args, binary=False):
    data = subprocess.check_output([*base, *map(str, args)], timeout=30)
    return data if binary else data.decode("utf-8", errors="replace").strip()

def nodes():
    for attempt in range(3):
        try:
            output = adb("shell", "uiautomator", "dump", tree_file)
            if "dumped to" not in output:
                raise RuntimeError(output)
            return list(ElementTree.fromstring(adb("shell", "cat", tree_file)).iter("node"))
        except (subprocess.SubprocessError, RuntimeError, ElementTree.ParseError):
            if attempt == 2:
                raise
            time.sleep(.5)

def match(node, label):
    return (label in (node.get("text"), node.get("content-desc")) or
            node.get("resource-id", "").endswith("/" + label))

def check(*labels):
    visible = nodes()
    missing = [label for label in labels if not any(match(node, label) for node in visible)]
    if missing:
        raise AssertionError((missing, [(n.get("text"), n.get("content-desc")) for n in visible
                                        if n.get("text") or n.get("content-desc")]))
    return visible

def tap_node(node):
    x0, y0, x1, y1 = map(int, re.findall(r"\d+", node.get("bounds")))
    adb("shell", "input", "tap", (x0+x1)//2, (y0+y1)//2)
    time.sleep(.45)

def tap(label):
    tap_node(next(node for node in reversed(check(label)) if match(node, label)))

def described(prefix):
    return next(node for node in nodes() if node.get("content-desc", "").startswith(prefix))

def screenshot(name):
    (args.out / (name + ".png")).write_bytes(adb("exec-out", "screencap", "-p", binary=True))

def launch():
    adb("shell", "am", "start", "-W", "-n", pkg + "/.MainActivity")
    time.sleep(.6)

def back():
    adb("shell", "input", "keyevent", "KEYCODE_BACK")
    time.sleep(.45)

def permission(operation, *names):
    for name in names:
        adb("shell", "pm", operation, pkg, "android.permission." + name)

def hashes():
    return adb("shell", f"sha256sum {directory}/m2_*.jpg {directory}/m2_clip.mp4")

assert adb("shell", "getprop", "ro.build.version.sdk") == "36"
assert "sdk_gphone" in adb("shell", "getprop", "ro.product.model")
before = hashes()
assert len(before.splitlines()) == 4


def permission_matrix():
    permission("revoke", "READ_MEDIA_VISUAL_USER_SELECTED", "READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO")
    adb("shell", "am", "force-stop", pkg)
    launch()
    check("浏览手机相册")
    permission("grant", "READ_MEDIA_IMAGES")
    adb("shell", "am", "force-stop", pkg)
    launch()
    check("仅授权照片", "3 张", "0 个")
    permission("revoke", "READ_MEDIA_IMAGES")
    permission("grant", "READ_MEDIA_VIDEO")
    adb("shell", "am", "force-stop", pkg)
    launch()
    check("仅授权视频", "0 张", "1 个")
    permission("grant", "READ_MEDIA_IMAGES")
    adb("shell", "am", "force-stop", pkg)
    launch()
    check("手机相册 · 只读", "3 张", "1 个")
    screenshot("06_完整授权相册")
    assert before == hashes()
    print("PASS revoked, photo-only, video-only and full access; all four fixture hashes unchanged", flush=True)


def smoke_checks():
    adb("shell", "pm", "clear", pkg)
    launch()
    check("浏览手机相册", "授权访问相册")
    screenshot("01_相册授权")

    tap("授权访问相册")
    tap("permission_deny_button")
    check("浏览手机相册", "授权访问相册")
    print("PASS permission denial keeps the gallery inaccessible", flush=True)

    tap("授权访问相册")
    tap("permission_allow_selected_button")
    tap_node(described("Photo taken"))
    tap("Done")
    check("仅整理已授权媒体", "可访问媒体 · 共 1 项", "1 张", "0 个")
    screenshot("02_仅授权照片")
    tap("重新选择")
    tap_node(described("Video taken"))
    tap("Done")
    check("仅整理已授权媒体", "可访问媒体 · 共 2 项", "1 张", "1 个")
    screenshot("03_重新选择后")
    print("PASS Android partial permission and re-selection restrict the app catalogue", flush=True)

    tap("查看全部")
    check("相册", "PicSortM2", "1 个相册 · 2 项")
    tap("照片")
    check("1 个相册 · 1 项")
    tap("PicSortM2")
    check("当前位置 1 / 1")
    tap_node(described("照片，m2_"))
    check("照片预览", "标记删除")
    screenshot("04_真实照片预览")
    tap("标记删除")
    check("没有可整理的媒体", "待删除 1 项")
    tap("待删除 1 项")
    check("1 项待删除", "M2 只读模式")
    nodes_in_pending = check("移入回收站")
    assert not any(node.get("clickable") == "true" and node.get("enabled") == "true" and
                   match(node, "移入回收站") for node in nodes_in_pending)
    back()
    tap("撤销标记")
    check("当前位置 1 / 1", "待删除 0 项")
    back()
    back()
    print("PASS real album, image preview, in-memory mark, undo and blocked trash action", flush=True)

    tap("视频")
    tap_node(described("视频，m2_clip.mp4"))
    check("视频预览", "播放", "00:00 / 00:16")
    tap("播放")
    time.sleep(1.2)
    visible = check("暂停")
    timestamp = next(n.get("text") for n in visible if " / 00:16" in n.get("text", ""))
    assert timestamp != "00:00 / 00:16"
    screenshot("05_真实视频播放")
    tap("暂停")
    tap("静音")
    check("取消静音")
    slider = next(n for n in nodes() if n.get("class") == "android.widget.SeekBar")
    x0, y0, x1, y1 = map(int, re.findall(r"\d+", slider.get("bounds")))
    adb("shell", "input", "tap", x0 + (x1-x0) * 3//4, (y0+y1)//2)
    time.sleep(.4)
    assert any(re.fullmatch(r"00:(?:1[0-5]) / 00:16", n.get("text", "")) for n in nodes())
    tap("播放")
    adb("shell", "input", "keyevent", "KEYCODE_HOME")
    launch()
    check("视频预览", "播放")
    back()
    check("当前位置 1 / 1")
    back()
    print("PASS decoded local video, play/pause, seek, mute, background pause and return", flush=True)



if not args.permissions_only:
    smoke_checks()
permission_matrix()
