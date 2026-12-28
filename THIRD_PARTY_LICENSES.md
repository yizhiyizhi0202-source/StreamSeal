# 第三方依赖与开源许可证清单

StreamSeal 自身以 **GNU GPL v3.0** 许可发布，与下列上游开源组件保持许可证兼容。

| 组件 / 项目 | 用途 | 许可证 | 项目地址 |
|---|---|---|---|
| Seal | 主要架构、交互与 `youtubedl-android` 实践参考 | GPL-3.0 | https://github.com/JunkFood02/Seal |
| YTDLnis | 队列与参数管理思路参考 | GPL-3.0 | https://github.com/deniscerri/ytdlnis |
| youtubedl-android (`library`, `ffmpeg`) | Android 端 Python + yt-dlp + FFmpeg 封装 | GPL-3.0 | https://github.com/JunkFood02/youtubedl-android |
| yt-dlp | 核心视频解析与下载引擎 | Unlicense | https://github.com/yt-dlp/yt-dlp |
| FFmpeg | 音视频合并、提取与转码后处理 | LGPL-2.1+ / GPL-2.0+ | https://github.com/FFmpeg/FFmpeg |
| AndroidX Core / AppCompat / Lifecycle / DocumentFile | Android 基础组件 | Apache-2.0 | https://developer.android.com/jetpack |
| Jetpack Compose / Material 3 / Navigation | 原生声明式 UI 与 Material You 设计 | Apache-2.0 | https://developer.android.com/compose |
| Room | 本地下载记录与 Cookie 元数据数据库 | Apache-2.0 | https://developer.android.com/training/data-storage/room |
| DataStore Preferences | 应用设置持久化 | Apache-2.0 | https://developer.android.com/topic/libraries/architecture/datastore |
| WorkManager | 延迟后台队列调度 | Apache-2.0 | https://developer.android.com/topic/libraries/architecture/workmanager |
| Media3 ExoPlayer & UI | 内置本地音视频播放 | Apache-2.0 | https://developer.android.com/media/media3 |
| OkHttp | 辅助直链探测与引擎更新检查 | Apache-2.0 | https://square.github.io/okhttp/ |
| Coil | 视频封面与缩略图加载 | Apache-2.0 | https://coil-kt.github.io/coil/ |
| Kotlin Coroutines / Serialization | 异步状态管理与 JSON 解析 | Apache-2.0 | https://github.com/Kotlin |
| JUnit 4 | JVM 单元测试 | EPL-1.0 | https://junit.org/junit4/ |

## 许可证义务说明

- 由于引用了 GPL-3.0 的 `youtubedl-android`，StreamSeal 以 GPL-3.0 发布并在分发二进制 APK 时保留对应源代码获取义务说明及应用内“开源许可证”声明页。
- FFmpeg 与 yt-dlp 均通过 `youtubedl-android` 官方发布包集成，未篡改原始版权声明。
