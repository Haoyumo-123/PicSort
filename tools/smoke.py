"""Run the PicSort prototype checks on a dedicated API 36 emulator."""
import argparse
from pathlib import Path
import re
import subprocess
import time
from xml.etree import ElementTree

parser = argparse.ArgumentParser()
parser.add_argument("--port", default="5037")
parser.add_argument("--device", required=True)
parser.add_argument("--out", type=Path, required=True)
parser.add_argument("--layout-only", action="store_true")
args = parser.parse_args()
args.out.mkdir(parents=True, exist_ok=True)

PACKAGE = "com.picsort.demo"
REMOTE_TREE = "/data/local/tmp/picsort-smoke.xml"
BASE = ["adb", "-P", args.port, "-s", args.device]

def adb(*args, binary=False):
    result = subprocess.check_output([*BASE, *map(str, args)], timeout=30)
    return result if binary else result.decode("utf-8", errors="replace").strip()

def tree():
    adb("shell", "uiautomator", "dump", REMOTE_TREE)
    return list(ElementTree.fromstring(adb("shell", "cat", REMOTE_TREE)).iter("node"))

def query(label, nodes):
    return [node for node in nodes if label in (node.get("text"), node.get("content-desc"))]

def assert_labels(*labels):
    nodes = tree()
    missing = [label for label in labels if not query(label, nodes)]
    if missing:
        visible = [(n.get("text"), n.get("content-desc")) for n in nodes if n.get("text") or n.get("content-desc")]
        raise AssertionError(f"missing {missing}; visible {visible}")
    return nodes

def tap_node(node):
    left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
    adb("shell", "input", "tap", (left + right) // 2, (top + bottom) // 2)
    time.sleep(.4)

def tap(label, choice=-1):
    nodes = assert_labels(label)
    tap_node(query(label, nodes)[choice])

def back():
    adb("shell", "input", "keyevent", "KEYCODE_BACK")
    time.sleep(.5)

def capture(name):
    (args.out / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", binary=True))

def passed(message):
    print("PASS " + message, flush=True)

def enter_demo():
    if not query("体验模拟样片", tree()):
        dimensions = adb("shell", "wm", "size")
        width, height = map(int, re.findall(r"(\d+)x(\d+)", dimensions)[-1])
        adb("shell", "input", "swipe", width//2, int(height*.86), width//2, int(height*.24), "400")
        time.sleep(.4)
    tap("体验模拟样片")


def layout_checks():
    assert adb("shell", "getprop", "ro.build.version.sdk") == "36"
    font = adb("shell", "settings", "get", "system", "font_scale")
    duration = adb("shell", "settings", "get", "global", "animator_duration_scale")
    rotation = adb("shell", "wm", "user-rotation")
    screen = adb("shell", "wm", "size")
    try:
        adb("shell", "settings", "put", "system", "font_scale", "1.30")
        adb("shell", "settings", "put", "global", "animator_duration_scale", "0")
        adb("shell", "wm", "size", "864x1920")
        adb("shell", "wm", "user-rotation", "lock", "0")
        adb("shell", "am", "force-stop", PACKAGE)
        adb("shell", "am", "start", "-W", "-n", PACKAGE + "/.MainActivity")
        enter_demo()
        if query("新建整理", tree()):
            tap("新建整理")
            tap("新建整理")
        else:
            tap("开始整理")
        tap("下一张")
        assert_labels("当前位置 2 / 15", "上一张", "删除", "下一张")
        capture("13_窄屏大字体")
        passed("narrow portrait at font scale 1.30, animations disabled")
        adb("shell", "wm", "user-rotation", "lock", "1")
        time.sleep(1.5)
        root = tree()[0]
        left, top, right, bottom = map(int, re.findall(r"\d+", root.get("bounds")))
        assert right-left > bottom-top, root.get("bounds")
        adb("shell", "input", "swipe", (left+right)//2, int(bottom*.8), (left+right)//2, int(bottom*.25), "430")
        time.sleep(.5)
        assert_labels("上一张", "删除", "下一张")
        tap("下一张")
        assert_labels("当前位置 3 / 15")
        capture("14_横屏大字体")
        passed("landscape at font scale 1.30, review state retained and controls reachable")
        adb("shell", "wm", "user-rotation", "lock", "0")
        adb("shell", "wm", "size", "reset")
        back()
        tap("查看全部")
        tap("视频")
        tap("其他")
        if query("新建整理？", tree()):
            tap("新建整理")
        assert_labels("当前位置 1 / 1")
        tap("下一张")
        assert_labels("当前位置 1 / 1")
        tap("删除")
        assert_labels("没有可整理的媒体", "待删除 1 项", "撤销标记")
        tap("撤销标记")
        assert_labels("当前位置 1 / 1", "待删除 0 项")
        passed("single item boundary, all marked empty state, undo with animations disabled")
    finally:
        for table, name, value in (("system", "font_scale", font), ("global", "animator_duration_scale", duration)):
            if value == "null":
                adb("shell", "settings", "delete", table, name)
            else:
                adb("shell", "settings", "put", table, name, value)
        override = re.search(r"Override size: (\d+x\d+)", screen)
        adb("shell", "wm", "size", override.group(1) if override else "reset")
        if rotation == "free":
            adb("shell", "wm", "user-rotation", "free")
        else:
            adb("shell", "wm", "user-rotation", "lock", rotation.split()[-1])


def smoke_checks():
    assert adb("shell", "getprop", "ro.build.version.sdk") == "36"
    adb("shell", "am", "force-stop", PACKAGE)
    adb("shell", "am", "start", "-W", "-n", PACKAGE + "/.MainActivity")
    enter_demo()
    assert_labels("拾影", "模拟媒体 · 共 15 项", "全部媒体", "待删除 0 项")
    capture("01_首页")
    tap("开始整理")
    assert_labels("当前位置 1 / 15", "已查看 1 / 15", "上一张", "下一张")
    tap("上一张")
    assert_labels("当前位置 1 / 15")
    tap("下一张")
    assert_labels("当前位置 2 / 15", "已查看 2 / 15")
    capture("02_三卡片")
    passed("API 36 launch, Home, start and first boundary")

    size = adb("shell", "wm", "size")
    width, height = map(int, re.findall(r"(\d+)x(\d+)", size)[-1])
    def swipe(x0, x1, duration=350):
        adb("shell", "input", "swipe", int(width*x0), int(height*.42), int(width*x1), int(height*.42), duration)
        time.sleep(.45)

    swipe(.54, .49, 430)
    assert_labels("当前位置 2 / 15", "待删除 0 项")
    swipe(.65, .30)
    assert_labels("当前位置 3 / 15", "已查看 3 / 15", "待删除 0 项")
    swipe(.32, .69)
    assert_labels("当前位置 2 / 15", "已查看 3 / 15", "待删除 0 项")
    nodes = assert_labels("下一张")
    left, top, right, bottom = map(int, re.findall(r"\d+", query("下一张", nodes)[0].get("bounds")))
    x, y = (left + right)//2, (top + bottom)//2
    adb("shell", f"input tap {x} {y}; input tap {x} {y}")
    time.sleep(.55)
    nodes = tree()
    position = next(n.get("text") for n in nodes if n.get("text", "").startswith("当前位置"))
    assert position in ("当前位置 3 / 15", "当前位置 4 / 15")
    if position.startswith("当前位置 4"):
        tap("上一张")
    tap("上一张")
    assert_labels("当前位置 2 / 15")
    passed("short drag returns, left/right change only index, rapid navigation stays consistent")

    tap("删除")
    assert_labels("当前位置 2 / 14", "撤销标记", "待删除 1 项")
    tap("撤销标记")
    assert_labels("当前位置 2 / 15", "待删除 0 项")
    tap("删除")
    tap("待删除 1 项")
    assert_labels("1 项待删除", "全部 (1)", "照片 (1)", "视频 (0)")
    capture("03_待删除")
    tap("移入回收站")
    assert_labels("移入系统回收站 · 演示")
    tap("取消")
    assert_labels("1 项待删除")
    tap("恢复 晴日海岸.jpg")
    assert_labels("暂无待删除媒体")
    back()
    assert_labels("当前位置 3 / 15", "待删除 0 项")
    passed("mark, auto-advance, undo, pending counts, confirmation cancellation, restore")

    item = next(n for n in tree() if n.get("content-desc", "").startswith("照片，"))
    tap_node(item)
    assert_labels("照片预览", "压缩", "标记删除")
    capture("04_照片预览")
    tap("压缩")
    assert_labels("照片压缩", "均衡", "开始压缩演示")
    capture("05_压缩参数")
    tap("自定义")
    assert_labels("最长边（16–8192 px）", "目标尺寸")
    tap("开始压缩演示")
    assert_labels("压缩对比", "原图样片", "低清样片")
    capture("06_压缩对比")
    tap("放弃演示")
    assert_labels("照片预览")
    back()
    tap("整理结果")
    assert_labels("本次整理结果", "已移入系统回收站", "0 项 · 模拟")
    capture("07_整理结果")
    tap("返回首页")
    assert_labels("拾影", "继续整理")
    passed("photo preview, compression options, comparison, report and resume")

    tap("查看全部")
    assert_labels("相册", "相机", "截图", "录屏")
    capture("08_相册")
    tap("视频")
    assert_labels("录屏", "视频")
    tap("录屏")
    assert_labels("当前位置 1 / 2")
    item = next(n for n in tree() if n.get("content-desc", "").startswith("视频，"))
    tap_node(item)
    assert_labels("视频预览", "播放演示", "静音", "模拟视频 · 封面与播放控制演示")
    tap("播放演示")
    assert_labels("暂停演示")
    capture("09_视频预览")
    tap("暂停演示")
    tap("静音")
    assert_labels("取消静音")
    tap("压缩")
    assert_labels("视频压缩", "保留音频", "编码", "帧率上限")
    back()
    back()
    back()
    back()
    passed("album filter, video preview controls, video compression settings")

    tap("设置")
    assert_labels("设置", "外观模式", "触觉反馈", "相册访问权限")
    capture("10_设置")
    tap("外观模式")
    tap("深色")
    assert_labels("深色")
    back()
    tap("继续整理")
    assert_labels("媒体整理", "下一张")
    capture("11_深色整理")
    back()
    adb("shell", "input", "swipe", width//2, int(height*.85), width//2, int(height*.36), 370)
    time.sleep(.5)
    tap("压缩任务")
    assert_labels("压缩任务", "取消等待任务", "详情")
    capture("12_压缩任务")
    tap("详情")
    assert_labels("模拟失败详情")
    tap("关闭")
    tap("取消等待任务")
    assert_labels("暂无等待任务", "已取消")
    passed("settings and dark mode, task details and cancellation")
    print("API 36 smoke test complete", flush=True)



if __name__ == '__main__':
    if args.layout_only:
        layout_checks()
    else:
        smoke_checks()
