# 拾影 PicSort · Android 16

拾影是使用 Kotlin、Jetpack Compose 和 Material 3 的本地媒体整理应用。本次交付 M2 相册只读版，包含真实相册浏览、三卡片整理、照片全屏预览和本地视频播放。M1 模拟样片可从首页单独进入。

## 安装与操作

1. 在 Android 16 手机或模拟器上安装 M2 APK。也可使用 `adb install -r PicSort-M2-debug.apk` 更新 M1。
2. 打开拾影，点「授权访问相册」。Android 14 及以上可以只选择部分照片和视频。首页的「重新选择」用于调整部分授权范围。
3. 点「开始整理」，查看已授权媒体。点「下一张」或左滑前进，点「上一张」或右滑回退。点主卡进入全屏预览。
4. M2 的「删除」仅记录本次会话的待删除标记。「撤销标记」可以恢复当前项目。真实回收站、压缩导出和进程重启持久化属于后续里程碑。

## 构建与验证

交付环境使用 Android Studio JBR 25、Gradle 9.6.0、Android SDK 36、Build Tools 36.0.0。最低 API 为 30，目标 API 为 36。版本集中在 `gradle/libs.versions.toml`。

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

调试包为 `app/build/outputs/apk/debug/app-debug.apk`。Windows 非 ASCII 用户路径上的 Gradle 测试进程可能报 GradleWorkerMain 类找不到。可以在 ASCII 路径下运行，也可以把工程目录和 Gradle 用户缓存映射为临时盘符。

`tools/gallery_smoke.py` 在专用 API 36 模拟器上验证授权和播放。该脚本需要在模拟器的 `Pictures/PicSortM2` 预置四个已经由系统索引的独立测试文件，三个以 `m2_` 开头的 JPEG 和一个 16 秒长的 `m2_clip.mp4`。脚本会重置这台测试模拟器中的拾影应用数据。

```powershell
python -X utf8 tools/gallery_smoke.py --device emulator-5554 --out qa
```

## 源码

- `domain/Review.kt` 管理筛选、排序、会话和待删除标记。
- `data/Gallery.kt` 按媒体类型和存储卷读取 MediaStore，分批构建本地目录快照。
- `platform/GalleryAccess.kt` 与 `platform/MediaChanges.kt` 分别管理授权范围和媒体库变化。
- `ui/components/MediaArtwork.kt` 通过 Coil 按可见尺寸加载本地图片和视频封面。
- `ui/preview/LocalVideo.kt` 通过 Media3 处理本地播放、进度和前后台生命周期。
- `ui/review/Review.kt` 以媒体 ID 驱动三卡片手势和动画。
- 原始规范、设计稿和手绘源稿保存在 `docs/`、`design/`、`source/`。
