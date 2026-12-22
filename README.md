# 拾影 PicSort 1.0 · Android 16

拾影在本机整理照片和视频，支持三卡片切换、相册筛选、全屏预览、待删除标记、系统回收站和照片与视频压缩。整理记录、任务和偏好保存在设备本地。

## 整理、回收与压缩

- 首页的「授权访问相册」由系统管理。Android 14 及以上可只选择部分照片和视频。
- 整理页的「删除」添加待删除标记。待删除列表先显示汇总，再由 Android 系统确认。每批最多 200 项。仅已核验移入的项目会清除标记。
- 从整理页或全屏预览打开「压缩」。选好参数后，照片和视频先生成应用私有的暂存副本，可在「压缩任务」中查看、放弃或保存。
- 保存后的副本位于系统相册的 PicSort 文件夹，按类型存到 Pictures 或 Movies。默认保留原件。勾选「保存后将原件加入待删除」只在保存成功后添加标记。
- 相册页「批量压缩」可按相册和媒体类型多选，分别应用照片和视频预设。压缩在前台串行运行，切后台或强制结束会中断当前任务，回到任务页可手动重试。
- 输出支持 JPEG、WebP、PNG 和 MP4。视频编码可选 H.264 或 H.265，具体支持取决于设备。透明图需选择 WebP 或 PNG。动图、HDR、额外轨道等暂不处理。导出照片保留正确方向，GPS 等原始元数据可能省略。
- 空间统计区分系统回收站记录和压缩估算。保留两个文件会占用两份空间，实际释放以系统为准。

## Android Studio 构建

最低 API 30，目标和编译 SDK 为 36。验证环境为 Android Studio JBR 25、Gradle 9.6.0 和 Build Tools 36.0.0。依赖版本集中在 `gradle/libs.versions.toml`。

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

调试包输出在 `app/build/outputs/apk/debug/app-debug.apk`，可覆盖安装旧开发版。Windows 非 ASCII 用户路径上的 Gradle 测试子进程可能需要 ASCII 工程路径和 Gradle 缓存路径。发布到应用商店时请使用自己的发布签名。

## 工程

- `domain/` 定义媒体身份、整理、空间估算和压缩任务。
- `data/local/` 保存 Room 会话、回收记录、压缩任务和 DataStore 偏好。Room 结构和迁移在 `app/schemas/` 和 `ReviewDatabase.java`。
- `platform/` 处理相册授权、系统回收、照片编码、Media3 视频导出和新副本发布。
- `ui/compression/` 实现参数、批量选择、实际输出对比和队列。
- `docs/`、`design/`、`source/` 保存原始规范、视觉稿与手绘资料。

[Android MediaStore](https://developer.android.com/training/data-storage/shared/media) · [Media3 Transformer](https://developer.android.com/media/media3/transformer/transformations)
