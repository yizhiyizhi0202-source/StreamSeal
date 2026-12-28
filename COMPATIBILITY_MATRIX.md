# 平台兼容性测试矩阵

> 说明：本表严格区分“已实测通过”与“尚未测试 / 待真机验证”。**当前开发机为无 Android 模拟器 / 真机的 Linux 构建环境**，因此所有依赖 Android ARM64 真机执行 yt-dlp / FFmpeg 的平台下载项均诚实标记为“尚未测试（待真机验证）”，URL 识别与清洗逻辑已通过 JVM 单元测试。

| 平台 / 类型 | URL 识别与参数清洗 (JVM 单测) | 真实解析与下载 (Android 16 ARM64 真机) | 备注 |
|---|---|---|---|
| YouTube | 已实测通过 | 尚未测试（待真机验证） | 部分内容可能需要用户登录 Cookie |
| X / Twitter | 已实测通过 | 尚未测试（待真机验证） | 支持 x.com / twitter.com / t.co |
| 哔哩哔哩 (Bilibili) | 已实测通过 | 尚未测试（待真机验证） | 高画质通常需要用户授权 Cookie |
| 抖音 (Douyin) | 已实测通过 | 尚未测试（待真机验证） | 支持分享文本提取与短链 |
| TikTok | 已实测通过 | 尚未测试（待真机验证） | 依赖最新 yt-dlp 规则与网络环境 |
| Instagram | 已实测通过 | 尚未测试（待真机验证） | 多为需要用户授权访问 |
| Facebook | 已实测通过 | 尚未测试（待真机验证） | 公开视频无需 Cookie |
| Reddit | 已实测通过 | 尚未测试（待真机验证） | 音视频分离流需 FFmpeg 合并 |
| Vimeo | 已实测通过 | 尚未测试（待真机验证） | 公开无 DRM 视频 |
| Dailymotion | 已实测通过 | 尚未测试（待真机验证） | 公开视频 |
| 直接媒体链接 (MP4/MP3等) | 已实测通过 | 尚未测试（待真机验证） | 由 `DirectMediaParser` + 引擎处理 |
| 非加密 HLS / DASH (.m3u8/.mpd) | 已实测通过 | 尚未测试（待真机验证） | 加密/DRM 流将被诊断拒绝 |

## 核心逻辑单元测试覆盖

- `UrlSanitizer`（提取分享文本、去除追踪参数、保留签名/鉴权参数、平台识别）：**已实测通过**
- `LogSanitizer`（Cookie / Bearer / 代理凭证 / Netscape Cookie 行脱敏）：**已实测通过**
- `ErrorDiagnosticsEngine`（分类 + 区分已确认与推测原因 + 建议）：**已实测通过**
- `CustomArgsValidator`（危险参数拦截 + 引号校验）：**已实测通过**
- `RetryPolicy`（指数退避边界与非可重试拦截）：**已实测通过**
- `FormatSelector`（画质/容器/音频表达式生成）：**已实测通过**
