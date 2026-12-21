# 拾影 PicSort · M0 / M1

拾影是面向 Android 16（API 36）的原生媒体整理原型。内置 15 项模拟媒体，支持按类型和相册浏览、三卡片整理、全屏预览、待删除标记、压缩演示、整理结果和深浅外观。

## 安装与验收

1. 将交付的 debug APK 安装到 Android 16 手机或模拟器。也可使用 `adb install -r PicSort-M1-debug.apk`。
2. 首页点「开始整理」，点「下一张」到第 2 项，即可看到完整三卡片。左滑下一张，右滑上一张，轻拖回弹。
3. 点「删除」查看标记后自动前进。通过「撤销标记」回到原媒体，或打开「待删除」恢复单项、多选或全部。
4. 点主卡进入预览。「压缩」可打开参数、拖动对比分割线并查看任务演示。设置页可切换深色模式。

应用仅使用内置媒体和内存会话。视频使用静态样片和进度控件演示。压缩对比使用同一帧预先生成的低清样片。队列恢复和回收站确认使用模拟状态。真实相册读取、视频解码、进程重启恢复、系统回收站与编码导出属于后续里程碑。

## 构建

使用支持 AGP 9.5 的 Android Studio 或可运行 Gradle 9.6 的 JDK。交付环境为 Android Studio JBR 25、Android SDK 36 和 Build Tools 36.0.0；最低 API 30，目标 API 36。版本集中在 `gradle/libs.versions.toml`。Coil、Room、DataStore、Media3 的坐标和版本已固定，后续里程碑启用。

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

构建输出在 `app/build/outputs/apk/debug/app-debug.apk`。Windows 的 Gradle 测试进程对部分非 ASCII 用户路径兼容性有限。遇到 GradleWorkerMain 类找不到时，可在无非 ASCII 字符的路径运行，也可把工程和 Gradle 用户目录映射到临时盘符。APK 构建和真机运行设置无需修改。

使用专用模拟器进行交互检查：

```powershell
python -X utf8 tools/smoke.py --device emulator-5554 --out qa
```

## 源代码与设计

- `domain/Review.kt` 管理媒体筛选、排序和整理状态。
- `data/Samples.kt` 定义内置模拟媒体和相册。
- `navigation/PicSortModel.kt` 管理单向状态流、页面导航与模拟任务。
- `ui/review/Review.kt` 根据媒体 ID 插值三卡片的位置、缩放、角度和透明度。
- `ui/` 含主页、相册、预览、待删除、整理结果、设置、压缩参数、对比和任务。
- `platform/` 读取 Android 系统动效偏好。
- `docs/`、`design/`、`source/` 保存输入的规范、设计稿和手绘原稿。

样片取自交付设计稿中的独立照片区域，UI 由 Compose 组件实现。桌面图标用原生自适应及单色矢量资源实现。

