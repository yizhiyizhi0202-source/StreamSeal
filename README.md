# StreamSeal

原生 Android 全平台视频与音频下载器（Kotlin + Jetpack Compose + Material 3 + yt-dlp + FFmpeg）。

以 [Seal](https://github.com/JunkFood02/Seal) 为主要参考、[YTDLnis](https://github.com/deniscerri/ytdlnis) 为辅助参考，聚焦**下载成功率与稳定性、智能错误诊断、解析引擎独立更新、隐私与安全以及现代流畅的 Material You 体验**。

## 核心特性

- **原生 Android 架构**：纯 Kotlin + Jetpack Compose + Material 3，无网页套壳。
- **模块化工程**：
  - `:core:model`：不可变领域模型
  - `:core:common`：URL 清洗与平台识别、日志脱敏、智能错误诊断、格式选择器、退避重试策略、自定义参数安全校验（含 JVM 单元测试）
  - `:core:database`：Room 持久化下载任务队列与站点 Cookie 元数据
  - `:core:settings`：DataStore 设置中心 + Android Keystore AES-256-GCM 加密 Cookie 库
  - `:core:engine`：统一 `MediaParser` 接口、`DirectMediaParser`、`YtDlpParser`、`YtDlpEngine`（基于 `youtubedl-android` 与 FFmpeg）、`EngineUpdateManager`
  - `:core:media`：MediaStore / SAF 文件保存、重命名、移动、分享、删除与系统播放器调用
  - `:app`：Material 3 Compose UI、Media3 ExoPlayer 内置播放、Android 14/15/16 `dataSync` 前台服务、WorkManager 延迟队列、系统分享菜单接入
- **核心下载能力**：
  - 真实调用 `yt-dlp` 与 `FFmpeg`，支持 360P–4320P / 原始最高画质、MP4/WebM/MKV 容器
  - 音频提取与格式选择（M4A / MP3 / AAC / OPUS / FLAC / WAV / 原始），明确提示有损转 FLAC/WAV 不提升音质
  - 多任务并发队列、暂停/继续/取消/重试、支持时断点续传、重复检测、批量链接与播放列表选择下载
- **智能错误诊断系统**：
  - 自动分类 18 类常见错误（HTTP 403/404/429/5xx、链接失效、解析器过旧、Cookie 失效、DRM、超时、DNS、TLS、空间不足、写入失败、合并失败、FFmpeg 失败、后台被杀等）
  - 明确区分**已确认原因**与**推测原因**
  - 一键重新解析、重新下载、检查解析引擎更新、查看脱敏日志、复制脱敏日志
- **解析引擎独立更新**：
  - 与 App 主体解耦，支持 Stable / Nightly 渠道、官方 GitHub 更新日志检查、更新前自动备份、失败自动恢复、历史版本回退
- **隐私与合规**：
  - 无广告、无强制登录、无追踪收集
  - 仅在用户主动导入 `cookies.txt` 时使用 Android Keystore AES-256-GCM 本地加密保存，日志自动脱敏
  - 不实现 DRM 破解或访问权限绕过

## 环境要求

- JDK 17+（本工程使用 OpenJDK 21 / Kotlin JVM toolchain 17）
- Android SDK 36 (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 24`)
- Gradle 8.9+（已内置 Gradle Wrapper）
- 目标架构：优先 `arm64-v8a`

## 快速编译

```bash
# 运行核心单元测试
./gradlew :core:common:test

# 构建 ARM64 Debug APK
./gradlew :app:assembleDebug

# 构建 ARM64 Release APK（需配置 keystore.properties，详见 SIGNING_AND_BUILD.md）
./gradlew :app:assembleRelease
```

## 开源许可

本项目遵循 **GNU GPL v3.0** 许可证。详见 [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md)。
