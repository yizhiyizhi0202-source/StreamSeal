# 已知问题与技术限制清单

1. **真机运行时验证待完成**
   - 当前 CI/开发容器为 x86_64 Linux，无 Android 16 ARM64 真机或硬件加速模拟器，因此无法在容器内直接执行 APK 安装、真实音视频下载、ExoPlayer 播放与厂商后台保活测试。
   - APK 已针对 `compileSdk = 36`、`targetSdk = 36`、`arm64-v8a` 完成构建准备与静态配置。

2. **独立引擎更新的 Android 系统限制**
   - Android 应用不可在任意目录执行未授权 ELF 可执行文件；StreamSeal 通过 `youtubedl-android` 官方支持的私有目录更新机制升级 Python 版 `yt-dlp` zip 包，并设置 `useLegacyPackaging = true` 确保原生二进制库解压到 `nativeLibraryDir`。
   - 若 Google Play 等商店政策限制动态下载脚本/可执行代码，此独立更新功能仅适用于开源侧载/GitHub/F-Droid 分发渠道。

3. **APK 体积较大**
   - 由于内置 `python`、`yt-dlp`、`ffmpeg` 的 `arm64-v8a` 原生运行时，单架构 APK 体积通常在 50–100 MB 左右，这是纯本地离线运行的正常代价。

4. **断点续传与平台限制**
   - 依赖 `--continue` 与 `.part` 文件；部分平台生成的临时签名直链过期后无法直接续传，需使用诊断页中的“重新解析”获取新链接。

5. **厂商后台省电策略**
   - 尽管已采用符合 Android 14/15/16 的 `dataSync` 前台服务，部分深度定制 ROM（如 HyperOS/ColorOS/OriginOS）仍可能杀后台，需用户在系统设置中将电池优化设为“无限制”。

6. **合规限制**
   - 不支持 DRM 加密流下载、不绕过付费墙或登录限制、不读取其他应用 Cookie。
