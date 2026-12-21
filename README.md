# 拾影 PicSort · Android 16

拾影是使用 Kotlin、Jetpack Compose 和 Material 3 的本地媒体整理应用。M4 接入 Android 系统回收站。照片和视频可通过三卡片整理、全屏预览和待删除列表管理。整理会话、标记及设置保存在本机。

## 安装与操作

1. 在 Android 16 手机上安装 M4 APK。更新 M3 会自动迁移本地 Room 数据库并保留整理记录。最低支持 API 30，目标为 API 36。
2. 打开拾影并选择相册授权范围。点「开始整理」或「继续整理」，左右滑动切换媒体，点主卡进入预览。
3. 整理页的「删除」只加入待删除标记。可在待删除列表中恢复单项、所选项或全部标记。
4. 在待删除列表点「移入回收站」，核对批次数量和预计空间，再点「继续系统确认」。Android 会要求用户明确同意。每批最多处理 200 个可访问项目。
5. 整理结果会区分已核验移入、用户取消、待核验和失败。取消、处理中断和无法确认的标记继续保留。回收站里的媒体仍占用空间。

真实压缩导出属于下一里程碑。首页「体验模拟样片」可运行独立的演示流程。

## 构建和测试

使用 Android Studio JBR 25、Gradle 9.6.0、Android SDK 36、Build Tools 36.0.0。依赖版本在 `gradle/libs.versions.toml`。

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

调试包为 `app/build/outputs/apk/debug/app-debug.apk`。Windows 非 ASCII 用户目录上的 Gradle 测试子进程可能需要使用无非 ASCII 字符的工程和 Gradle 缓存路径。

M4 测试脚本只可用于专用 API 36 模拟器。脚本会清理该模拟器上的拾影本地状态，并对指定的三项样片执行真实系统回收站请求。请在该模拟器的 `Pictures/PicSortM4` 预置已索引的 `m4_coast.jpg`、`m4_mountain.jpg` 和 `m4_clip.mp4`。

```powershell
python -X utf8 tools/trash_smoke.py --device emulator-5554 --m3 PicSort-M3-debug.apk --m4 app/build/outputs/apk/debug/app-debug.apk --out qa-m4
```

## 源码

- `domain/` 包含会话、媒体身份及回收站结果模型。
- `data/local/` 保存 Room 会话、标记和操作结果，以及 DataStore 偏好。数据库结构与迁移在 `app/schemas/` 和 `ReviewDatabase.java` 下。
- `platform/TrashCoordinator.kt` 检查当前 URI 身份、构建 Android 授权请求并逐项核验返回结果。
- `ui/trash/Pending.kt` 包含待删除、应用内批次确认和结果页。
- 原始规范、设计稿和手绘源稿保存在 `docs/`、`design/`、`source/`。

[Android MediaStore 批量媒体操作](https://developer.android.com/training/data-storage/shared/media#manage-groups-media) · [Room 数据库迁移](https://developer.android.com/training/data-storage/room/migrating-db-versions)
