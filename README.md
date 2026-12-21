# 拾影 PicSort · Android 16

拾影是使用 Kotlin、Jetpack Compose 和 Material 3 的本地媒体整理应用。M3 延续真实相册只读浏览、三卡片整理、全屏照片预览和本地视频播放，并在手机上保存整理会话、待删除标记和外观偏好。

## 安装与操作

1. 在 Android 16 手机或模拟器上安装 M3 APK。也可使用 `adb install -r PicSort-M3-debug.apk` 更新 M2。
2. 打开拾影，点「授权访问相册」。Android 14 及以上可以只选择部分照片和视频。首页的「重新选择」用于调整部分授权范围。
3. 点「开始整理」，通过按钮或左右滑动切换媒体。点主卡进入全屏预览。再次打开应用时，点「继续整理」回到已保存的位置。
4. 「删除」会把媒体标到待删除列表。可在整理页撤销，或在列表中恢复。授权范围缩小时，已保存的标记仍在，当前无法浏览的项目会隐藏。真实相册仍为只读。
5. 首页「新建整理」可明确替换当前进度。新会话使用设置中的默认排序，已保存的待删除标记继续保留。模拟样片通过「体验模拟样片」进入，其会话与真实相册分开保存。

M3 使用 Room 事务保存有序快照、已查看项目、当前位置和标记顺序。媒体 ID 同时包含 MediaStore URI、存储卷版本和记录创建代次，用于区分重新使用的 URI。DataStore 保存主题、触觉反馈、默认排序和模拟压缩预设。系统回收站与真实压缩属于后续里程碑。

## 构建与验证

交付环境采用 Android Studio JBR 25、Gradle 9.6.0、Android SDK 36、Build Tools 36.0.0。最低 API 为 30，目标 API 为 36。版本集中在 `gradle/libs.versions.toml`。

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

调试包为 `app/build/outputs/apk/debug/app-debug.apk`。Windows 非 ASCII 用户路径上的 Gradle 测试进程可能报 GradleWorkerMain 类找不到。可以从 ASCII 路径运行，也可以把工程目录和 Gradle 用户缓存映射到临时盘符。

`tools/persistence_smoke.py` 仅用于专用 API 36 模拟器。它会重置这台测试模拟器中的拾影数据。运行前请在 `Pictures/PicSortM2` 预置三个以 `m2_` 开头的 JPEG 和一个 16 秒的 `m2_clip.mp4`，并在 `Pictures/PicSortM2Paging` 预置 161 张已索引的测试照片。

```powershell
python -X utf8 tools/persistence_smoke.py --device emulator-5554 --out qa-m3
```

## 源码

- `domain/Review.kt` 管理筛选、排序、会话和待删除标记。
- `data/Gallery.kt` 按媒体类型和存储卷读取 MediaStore，分批构建目录快照。
- `data/local/` 包含 Room 表、事务和 DataStore 偏好。Room 导出结构在 `app/schemas/`。
- `platform/` 检查授权范围，监听媒体库和存储卷变化。
- `ui/review/Review.kt` 以媒体 ID 驱动三卡片手势和动画。
- 原始规范、设计稿和手绘源稿保存在 `docs/`、`design/`、`source/`。
