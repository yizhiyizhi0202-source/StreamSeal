package com.streamseal.core.common

import com.streamseal.core.model.DiagnosisCause
import com.streamseal.core.model.DiagnosisResult
import com.streamseal.core.model.ErrorCategory

object ErrorDiagnosticsEngine {

    fun diagnose(rawError: String, exitCode: Int? = null): DiagnosisResult {
        val sanitized = LogSanitizer.sanitize(rawError)
        val lower = rawError.lowercase()

        return when {
            lower.contains("drm") || lower.contains("widevine") || lower.contains("fairplay") ||
                lower.contains("playready") || lower.contains("this video is drm protected") -> DiagnosisResult(
                category = ErrorCategory.DRM_PROTECTED,
                titleZh = "受 DRM 版权保护的内容",
                summaryZh = "该媒体流受到数字版权管理 (DRM) 加密保护。基于合法合规原则，StreamSeal 不支持破解 DRM 或绕过访问权限。",
                causes = listOf(
                    DiagnosisCause("日志明确提示内容受 DRM 加密保护", isConfirmed = true)
                ),
                suggestionsZh = listOf(
                    "请使用官方客户端离线缓存观看。",
                    "StreamSeal 仅用于下载您有权保存的公开或已授权无加密内容。"
                ),
                isRetryable = false,
                sanitizedLog = sanitized
            )

            lower.contains("http error 403") || lower.contains("403 forbidden") ||
                lower.contains("status code 403") -> DiagnosisResult(
                category = ErrorCategory.HTTP_403,
                titleZh = "访问被服务器拒绝 (HTTP 403)",
                summaryZh = "目标网站拒绝了当前的解析或下载请求，常见于临时签名失效、需要登录凭证或地区/网络限制。",
                causes = listOf(
                    DiagnosisCause("目标服务器返回了 HTTP 403 Forbidden 状态码", isConfirmed = true),
                    DiagnosisCause("该视频可能需要登录后的 Cookie 授权访问", isConfirmed = false),
                    DiagnosisCause("当前 yt-dlp 解析规则可能已过旧，无法生成有效请求签名", isConfirmed = false),
                    DiagnosisCause("当前网络 IP 或代理可能被目标站点限制", isConfirmed = false)
                ),
                suggestionsZh = listOf(
                    "点击“重新解析”获取最新临时媒体地址。",
                    "点击“检查解析引擎更新”，升级 yt-dlp 到最新版本。",
                    "若该视频需要登录查看，可在设置中导入您本人合法持有的 cookies.txt。",
                    "尝试切换网络环境或检查代理设置。"
                ),
                isRetryable = false,
                shouldSuggestUpdate = true,
                shouldSuggestCookie = true,
                sanitizedLog = sanitized
            )

            lower.contains("http error 404") || lower.contains("404 not found") ||
                lower.contains("video unavailable") || lower.contains("has been removed") ||
                lower.contains("not available") && lower.contains("video") -> DiagnosisResult(
                category = ErrorCategory.HTTP_404,
                titleZh = "视频不存在或已被删除 (HTTP 404)",
                summaryZh = "无法在目标地址找到该视频资源，可能已被作者删除、设为私密或链接输入有误。",
                causes = listOf(
                    DiagnosisCause("服务器返回 404 或明确提示视频不可用", isConfirmed = true),
                    DiagnosisCause("视频可能已转为私密、仅好友可见或存在地区限制", isConfirmed = false)
                ),
                suggestionsZh = listOf(
                    "在浏览器中打开原链接确认视频是否仍可正常观看。",
                    "检查链接是否被截断或包含多余字符。",
                    "若为私密或地区限制内容，请确认您具备合法访问权限。"
                ),
                isRetryable = false,
                sanitizedLog = sanitized
            )

            lower.contains("http error 429") || lower.contains("429 too many requests") ||
                lower.contains("rate limit") -> DiagnosisResult(
                category = ErrorCategory.HTTP_429,
                titleZh = "请求过于频繁 (HTTP 429)",
                summaryZh = "短时间内向目标站点发送了过多请求，服务器已暂时限流。",
                causes = listOf(
                    DiagnosisCause("服务器返回 HTTP 429 或速率限制提示", isConfirmed = true),
                    DiagnosisCause("同时下载任务数过多，或当前出口 IP 被多人共享", isConfirmed = false)
                ),
                suggestionsZh = listOf(
                    "请等待几分钟后再重试。",
                    "在“设置”中将最大同时下载任务数调低为 1。",
                    "避免在短时间内批量解析大量同站链接。"
                ),
                isRetryable = true,
                sanitizedLog = sanitized
            )

            lower.contains("http error 500") || lower.contains("http error 502") ||
                lower.contains("http error 503") || lower.contains("http error 504") ||
                lower.contains("502 bad gateway") || lower.contains("503 service unavailable") -> DiagnosisResult(
                category = ErrorCategory.HTTP_5XX,
                titleZh = "目标服务器临时异常 (HTTP 5xx)",
                summaryZh = "目标网站或 CDN 节点当前发生内部错误或过载，并非本应用故障。",
                causes = listOf(
                    DiagnosisCause("目标服务器返回了 5xx 状态码", isConfirmed = true),
                    DiagnosisCause("源站正在维护或暂时负载过高", isConfirmed = false)
                ),
                suggestionsZh = listOf(
                    "稍后点击“重新下载”，系统也将自动尝试有限次数退避重试。",
                    "如果持续失败，可重新解析尝试切换到其他线路。"
                ),
                isRetryable = true,
                sanitizedLog = sanitized
            )

            lower.contains("sign in to confirm") || lower.contains("login required") ||
                lower.contains("cookies are no longer valid") || lower.contains("cookie") && lower.contains("invalid") ||
                lower.contains("use --cookies") || lower.contains("unauthorized") ||
                lower.contains("http error 401") -> DiagnosisResult(
                category = ErrorCategory.COOKIE_INVALID,
                titleZh = "需要登录凭证或 Cookie 已失效",
                summaryZh = "目标平台要求有效的账号授权才能访问该资源，或当前导入的 Cookie 已过期。",
                causes = listOf(
                    DiagnosisCause("日志明确提示需要登录验证或 Cookie 无效/过期", isConfirmed = true)
                ),
                suggestionsZh = listOf(
                    "在“设置 → Cookie 管理”中重新导入您本人合法持有的最新 cookies.txt。",
                    "删除已失效的站点 Cookie 后重试公开资源。",
                    "注意：StreamSeal 不会读取其他应用的登录信息，也不进行任何权限绕过。"
                ),
                isRetryable = false,
                shouldSuggestCookie = true,
                sanitizedLog = sanitized
            )

            lower.contains("unsupported url") || lower.contains("no suitable extractor") -> DiagnosisResult(
                category = ErrorCategory.UNSUPPORTED_SITE,
                titleZh = "暂不支持该网站或链接格式",
                summaryZh = "当前解析引擎未找到匹配该 URL 的解析器。",
                causes = listOf(
                    DiagnosisCause("yt-dlp 返回 Unsupported URL", isConfirmed = true),
                    DiagnosisCause("该网站可能是新站点或页面地址格式发生变化", isConfirmed = false)
                ),
                suggestionsZh = listOf(
                    "尝试在浏览器中打开并复制视频播放页的标准链接。",
                    "点击“检查解析引擎更新”以获取最新网站适配规则。",
                    "如果该链接指向直链视频 (MP4/M3U8)，请确认 URL 以正确扩展名结尾。"
                ),
                isRetryable = false,
                shouldSuggestUpdate = true,
                sanitizedLog = sanitized
            )

            lower.contains("unable to extract") || lower.contains("extractorerror") ||
                lower.contains("signature extraction failed") || lower.contains("nsig extraction failed") ||
                lower.contains("outdated") -> DiagnosisResult(
                category = ErrorCategory.EXTRACTOR_OUTDATED,
                titleZh = "解析规则可能已过旧",
                summaryZh = "网站前端结构或播放参数已变更，导致当前版本的 yt-dlp 无法正确提取视频信息。",
                causes = listOf(
                    DiagnosisCause("解析器提取字段或签名时抛出异常", isConfirmed = true),
                    DiagnosisCause("目标网站最近更新了页面结构或接口", isConfirmed = false)
                ),
                suggestionsZh = listOf(
                    "前往“设置 → 解析引擎管理”更新 yt-dlp（可尝试 Stable 或 Nightly 渠道）。",
                    "更新完成后点击“重新解析”。"
                ),
                isRetryable = false,
                shouldSuggestUpdate = true,
                sanitizedLog = sanitized
            )

            lower.contains("enospc") || lower.contains("no space left") ||
                lower.contains("not enough space") || lower.contains("disk full") -> DiagnosisResult(
                category = ErrorCategory.STORAGE_FULL,
                titleZh = "设备存储空间不足",
                summaryZh = "目标存储目录剩余空间不足以保存或合并该媒体文件。",
                causes = listOf(
                    DiagnosisCause("系统报告存储空间已满 (ENOSPC)", isConfirmed = true)
                ),
                suggestionsZh = listOf(
                    "清理手机存储空间，注意音视频合并过程通常需要额外约 1 倍文件大小的临时空间。",
                    "尝试选择较低清晰度或“最小体积优先”模式。"
                ),
                isRetryable = false,
                sanitizedLog = sanitized
            )

            lower.contains("permission denied") || lower.contains("eacces") ||
                lower.contains("read-only file system") || lower.contains("could not create") && lower.contains("file") -> DiagnosisResult(
                category = ErrorCategory.FILE_WRITE_ERROR,
                titleZh = "文件写入失败",
                summaryZh = "应用没有权限写入所选下载目录，或目标目录已被移除。",
                causes = listOf(
                    DiagnosisCause("系统返回文件写入权限错误或路径不可写", isConfirmed = true)
                ),
                suggestionsZh = listOf(
                    "前往“设置 → 存储路径”重新授权自定义目录或切回默认系统媒体目录 (Movies/StreamSeal)。",
                    "检查 SD 卡或外部存储是否正常挂载。"
                ),
                isRetryable = false,
                sanitizedLog = sanitized
            )

            lower.contains("unable to resolve host") || lower.contains("unknownhostexception") ||
                lower.contains("name or service not known") || lower.contains("temporary failure in name resolution") ||
                lower.contains("dns") -> DiagnosisResult(
                category = ErrorCategory.DNS_ERROR,
                titleZh = "DNS 域名解析失败",
                summaryZh = "无法将目标域名解析为 IP 地址，请检查设备网络连接或 DNS 设置。",
                causes = listOf(
                    DiagnosisCause("系统返回域名解析失败错误", isConfirmed = true),
                    DiagnosisCause("当前网络可能断开、受限，或代理服务器地址无法解析", isConfirmed = false)
                ),
                suggestionsZh = listOf(
                    "检查 Wi-Fi / 移动数据连接是否正常。",
                    "若开启了自定义代理，请确认代理主机地址和端口填写正确。",
                    "尝试切换至公共 DNS 或更换网络后重试。"
                ),
                isRetryable = true,
                sanitizedLog = sanitized
            )

            lower.contains("ssl") || lower.contains("tls") || lower.contains("certificate") ||
                lower.contains("handshake") -> DiagnosisResult(
                category = ErrorCategory.TLS_ERROR,
                titleZh = "TLS / SSL 安全连接失败",
                summaryZh = "与目标服务器建立 HTTPS 加密连接失败。",
                causes = listOf(
                    DiagnosisCause("日志包含 TLS/SSL 握手或证书校验异常", isConfirmed = true),
                    DiagnosisCause("设备系统时间可能不准确，或网络存在证书劫持/代理干扰", isConfirmed = false)
                ),
                suggestionsZh = listOf(
                    "检查设备日期与时间是否设置为自动同步。",
                    "检查当前 Wi-Fi 是否需要网页认证或代理是否配置正确。",
                    "稍后重试或切换网络环境。"
                ),
                isRetryable = true,
                sanitizedLog = sanitized
            )

            lower.contains("timed out") || lower.contains("timeout") ||
                lower.contains("connection reset") || lower.contains("broken pipe") ||
                lower.contains("network is unreachable") || lower.contains("read timed out") -> DiagnosisResult(
                category = ErrorCategory.NETWORK_TIMEOUT,
                titleZh = "网络连接超时或中断",
                summaryZh = "下载过程中与服务器的数据连接中断或响应超时。",
                causes = listOf(
                    DiagnosisCause("网络连接超时、重置或不可达", isConfirmed = true),
                    DiagnosisCause("当前网络波动较大，或服务器响应缓慢", isConfirmed = false)
                ),
                suggestionsZh = listOf(
                    "点击“重新下载”，支持断点续传的资源将从中断处继续。",
                    "检查网络稳定性或切换至 Wi-Fi 后重试。"
                ),
                isRetryable = true,
                sanitizedLog = sanitized
            )

            lower.contains("expired") || lower.contains("token") && lower.contains("expire") -> DiagnosisResult(
                category = ErrorCategory.LINK_EXPIRED,
                titleZh = "视频临时地址已失效",
                summaryZh = "解析得到的媒体直链具有时效性，当前链接可能已超过有效期。",
                causes = listOf(
                    DiagnosisCause("错误日志显示链接或令牌已过期", isConfirmed = true)
                ),
                suggestionsZh = listOf(
                    "点击“重新解析”获取新的有效下载地址后再继续下载。"
                ),
                isRetryable = false,
                sanitizedLog = sanitized
            )

            lower.contains("merging") && (lower.contains("error") || lower.contains("failed")) ||
                lower.contains("mux") && lower.contains("failed") -> DiagnosisResult(
                category = ErrorCategory.MERGE_FAILED,
                titleZh = "音视频合并失败",
                summaryZh = "视频流与音频流已下载，但在使用 FFmpeg 封装合并时发生错误。",
                causes = listOf(
                    DiagnosisCause("合并阶段返回异常", isConfirmed = true),
                    DiagnosisCause("目标容器格式与源音视频编码可能不兼容，或剩余存储空间不足", isConfirmed = false)
                ),
                suggestionsZh = listOf(
                    "将输出容器改为 MKV（兼容性最强）或切换至“兼容性优先”重试。",
                    "确认设备有足够的可用存储空间。"
                ),
                isRetryable = false,
                sanitizedLog = sanitized
            )

            lower.contains("ffmpeg") && (lower.contains("error") || lower.contains("not found") || lower.contains("failed")) -> DiagnosisResult(
                category = ErrorCategory.FFMPEG_FAILED,
                titleZh = "FFmpeg 媒体处理失败",
                summaryZh = "音频提取、转码或封面/元数据嵌入过程中 FFmpeg 执行失败。",
                causes = listOf(
                    DiagnosisCause("FFmpeg 子进程返回错误", isConfirmed = true),
                    DiagnosisCause("输入流可能损坏，或目标编码转换不受支持", isConfirmed = false)
                ),
                suggestionsZh = listOf(
                    "尝试选择“原始格式优先”或关闭封面嵌入后重试。",
                    "查看脱敏详细日志以定位 FFmpeg 具体报错行。"
                ),
                isRetryable = false,
                sanitizedLog = sanitized
            )

            lower.contains("killed") || lower.contains("sigkill") || lower.contains("process terminated") -> DiagnosisResult(
                category = ErrorCategory.BACKGROUND_KILLED,
                titleZh = "后台任务被系统终止",
                summaryZh = "下载进程在后台运行时被 Android 系统省电策略或内存回收机制终止。",
                causes = listOf(
                    DiagnosisCause("进程收到终止信号 (SIGKILL / killed)", isConfirmed = true),
                    DiagnosisCause("可能是手机厂商的电池优化策略限制了后台运行", isConfirmed = false)
                ),
                suggestionsZh = listOf(
                    "在系统设置中将 StreamSeal 的电池优化设为“无限制”。",
                    "点击“重新下载”尝试从断点继续。"
                ),
                isRetryable = true,
                sanitizedLog = sanitized
            )

            lower.contains("canceled") || lower.contains("cancelled") -> DiagnosisResult(
                category = ErrorCategory.USER_CANCELED,
                titleZh = "任务已取消",
                summaryZh = "该下载任务已被用户手动取消。",
                causes = listOf(
                    DiagnosisCause("任务收到取消指令", isConfirmed = true)
                ),
                suggestionsZh = listOf(
                    "如需继续下载，可点击“重新下载”。"
                ),
                isRetryable = false,
                sanitizedLog = sanitized
            )

            else -> DiagnosisResult(
                category = ErrorCategory.UNKNOWN,
                titleZh = if (exitCode != null) "下载失败 (退出码 $exitCode)" else "下载失败",
                summaryZh = "发生了未归类的错误，请查看下方脱敏日志了解详情。",
                causes = listOf(
                    DiagnosisCause("底层下载引擎返回异常，未能自动匹配已知错误模式", isConfirmed = true),
                    DiagnosisCause("可能是目标网站临时改动或网络异常导致", isConfirmed = false)
                ),
                suggestionsZh = listOf(
                    "尝试“重新解析”或“重新下载”。",
                    "检查解析引擎是否有可用更新。",
                    "复制脱敏错误日志以便排查问题。"
                ),
                isRetryable = false,
                shouldSuggestUpdate = true,
                sanitizedLog = sanitized
            )
        }
    }
}
