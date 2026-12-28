package com.streamseal.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class PlatformType(val displayNameZh: String, val displayNameEn: String, val domainHints: List<String>) {
    YOUTUBE("YouTube", "YouTube", listOf("youtube.com", "youtu.be", "music.youtube.com")),
    TWITTER("X / Twitter", "X / Twitter", listOf("x.com", "twitter.com", "fxtwitter.com", "vxtwitter.com", "t.co")),
    BILIBILI("哔哩哔哩", "Bilibili", listOf("bilibili.com", "b23.tv")),
    DOUYIN("抖音", "Douyin", listOf("douyin.com", "v.douyin.com", "iesdouyin.com")),
    TIKTOK("TikTok", "TikTok", listOf("tiktok.com", "vm.tiktok.com", "vt.tiktok.com")),
    INSTAGRAM("Instagram", "Instagram", listOf("instagram.com", "instagr.am")),
    FACEBOOK("Facebook", "Facebook", listOf("facebook.com", "fb.watch", "fb.com")),
    REDDIT("Reddit", "Reddit", listOf("reddit.com", "v.redd.it", "redd.it")),
    VIMEO("Vimeo", "Vimeo", listOf("vimeo.com", "player.vimeo.com")),
    DAILYMOTION("Dailymotion", "Dailymotion", listOf("dailymotion.com", "dai.ly")),
    DIRECT_MEDIA("直链媒体", "Direct Media", emptyList()),
    HLS_DASH("HLS / DASH 流", "HLS / DASH Stream", emptyList()),
    GENERIC("其他网站", "Other Website", emptyList())
}

@Serializable
enum class DownloadMode(val displayNameZh: String, val displayNameEn: String) {
    VIDEO("视频", "Video"),
    AUDIO("音频", "Audio")
}

@Serializable
enum class QualityPreference(val displayNameZh: String, val displayNameEn: String) {
    BEST_QUALITY("最高画质优先", "Highest Quality"),
    COMPATIBILITY("兼容性优先", "Best Compatibility"),
    SMALLEST_SIZE("最小体积优先", "Smallest Size"),
    ORIGINAL("原始格式优先", "Original Format"),
    CUSTOM("自定义格式", "Custom Format")
}

@Serializable
enum class VideoContainer(val extension: String, val label: String) {
    MP4("mp4", "MP4"),
    WEBM("webm", "WebM"),
    MKV("mkv", "MKV"),
    AUTO("", "自动 / Auto")
}

@Serializable
enum class AudioFormat(val extension: String, val label: String, val lossyWarning: Boolean = false) {
    M4A("m4a", "M4A"),
    MP3("mp3", "MP3"),
    AAC("aac", "AAC"),
    OPUS("opus", "OPUS"),
    FLAC("flac", "FLAC (仅封装/不提升有损源)", lossyWarning = true),
    WAV("wav", "WAV (仅解码/不提升有损源)", lossyWarning = true),
    ORIGINAL("", "原始音频 / Original")
}

@Serializable
enum class TaskStatus(val displayNameZh: String, val displayNameEn: String) {
    QUEUED("等待下载", "Queued"),
    PARSING("正在解析", "Parsing"),
    DOWNLOADING("正在下载", "Downloading"),
    MERGING("正在合并", "Merging"),
    PAUSED("已暂停", "Paused"),
    COMPLETED("已完成", "Completed"),
    FAILED("下载失败", "Failed"),
    CANCELED("已取消", "Canceled")
}

@Serializable
enum class ErrorCategory(val displayNameZh: String, val displayNameEn: String) {
    HTTP_403("HTTP 403 访问被拒绝", "HTTP 403 Forbidden"),
    HTTP_404("HTTP 404 资源不存在", "HTTP 404 Not Found"),
    HTTP_429("HTTP 429 请求过于频繁", "HTTP 429 Too Many Requests"),
    HTTP_5XX("服务器错误 (5xx)", "Server Error (5xx)"),
    LINK_EXPIRED("视频链接已失效", "Link Expired"),
    EXTRACTOR_OUTDATED("解析引擎版本过旧", "Extractor Outdated"),
    COOKIE_INVALID("Cookie 或登录凭证失效", "Cookie / Auth Invalid"),
    UNSUPPORTED_SITE("暂不支持该网站", "Unsupported Site"),
    DRM_PROTECTED("受 DRM 保护的内容", "DRM Protected"),
    NETWORK_TIMEOUT("网络连接超时", "Network Timeout"),
    DNS_ERROR("DNS 解析异常", "DNS Resolution Error"),
    TLS_ERROR("TLS / SSL 连接失败", "TLS / SSL Failure"),
    STORAGE_FULL("存储空间不足", "Storage Full"),
    FILE_WRITE_ERROR("文件写入失败", "File Write Failed"),
    MERGE_FAILED("音视频合并失败", "Mux/Merge Failed"),
    FFMPEG_FAILED("FFmpeg 处理失败", "FFmpeg Failed"),
    BACKGROUND_KILLED("后台任务被系统终止", "Killed by System"),
    USER_CANCELED("用户已取消", "Canceled by User"),
    UNKNOWN("未知错误", "Unknown Error")
}

@Serializable
data class MediaFormat(
    val formatId: String,
    val ext: String,
    val resolution: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val fps: Float? = null,
    val vcodec: String? = null,
    val acodec: String? = null,
    val tbrKbps: Float? = null,
    val abrKbps: Float? = null,
    val fileSizeBytes: Long? = null,
    val formatNote: String? = null,
    val protocol: String? = null
) {
    val isVideoOnly: Boolean
        get() = !vcodec.isNullOrBlank() && vcodec != "none" && (acodec.isNullOrBlank() || acodec == "none")

    val isAudioOnly: Boolean
        get() = !acodec.isNullOrBlank() && acodec != "none" && (vcodec.isNullOrBlank() || vcodec == "none")

    val hasBoth: Boolean
        get() = !vcodec.isNullOrBlank() && vcodec != "none" && !acodec.isNullOrBlank() && acodec != "none"

    val heightLabel: String
        get() = when {
            height != null && height > 0 -> "${height}P"
            !resolution.isNullOrBlank() && resolution != "audio only" -> resolution
            else -> formatNote ?: formatId
        }
}

@Serializable
data class MediaInfo(
    val id: String,
    val originalUrl: String,
    val sanitizedUrl: String,
    val title: String,
    val uploader: String? = null,
    val durationSeconds: Long? = null,
    val thumbnailUrl: String? = null,
    val webpageUrl: String? = null,
    val extractor: String? = null,
    val platform: PlatformType = PlatformType.GENERIC,
    val isPlaylist: Boolean = false,
    val playlistCount: Int = 0,
    val playlistEntries: List<PlaylistEntry> = emptyList(),
    val formats: List<MediaFormat> = emptyList(),
    val subtitles: List<SubtitleTrack> = emptyList(),
    val description: String? = null,
    val parserId: String = "yt-dlp",
    val fetchedAtMillis: Long = System.currentTimeMillis()
) {
    val availableHeights: List<Int>
        get() = formats
            .mapNotNull { it.height }
            .filter { it >= 144 }
            .distinct()
            .sortedDescending()
}

@Serializable
data class PlaylistEntry(
    val id: String,
    val url: String,
    val title: String,
    val durationSeconds: Long? = null,
    val uploader: String? = null,
    val thumbnailUrl: String? = null,
    val index: Int = 0
)

@Serializable
data class SubtitleTrack(
    val languageCode: String,
    val languageName: String,
    val isAutoGenerated: Boolean = false
)

@Serializable
data class DownloadRequest(
    val url: String,
    val sanitizedUrl: String,
    val title: String,
    val uploader: String? = null,
    val thumbnailUrl: String? = null,
    val durationSeconds: Long? = null,
    val platform: PlatformType = PlatformType.GENERIC,
    val mode: DownloadMode = DownloadMode.VIDEO,
    val qualityPreference: QualityPreference = QualityPreference.BEST_QUALITY,
    val targetHeight: Int? = null,
    val formatId: String? = null,
    val videoContainer: VideoContainer = VideoContainer.MP4,
    val audioFormat: AudioFormat = AudioFormat.M4A,
    val audioQualityKbps: Int = 192,
    val embedThumbnail: Boolean = true,
    val embedMetadata: Boolean = true,
    val downloadSubtitles: Boolean = false,
    val subtitleLanguage: String = "zh.*,en.*",
    val playlistIndex: Int? = null,
    val customArgs: String = ""
)

@Serializable
data class DiagnosisCause(
    val description: String,
    val isConfirmed: Boolean
)

@Serializable
data class DiagnosisResult(
    val category: ErrorCategory,
    val titleZh: String,
    val summaryZh: String,
    val causes: List<DiagnosisCause>,
    val suggestionsZh: List<String>,
    val isRetryable: Boolean,
    val shouldSuggestUpdate: Boolean = false,
    val shouldSuggestCookie: Boolean = false,
    val sanitizedLog: String = ""
)

@Serializable
data class DownloadTask(
    val id: String,
    val url: String,
    val title: String,
    val uploader: String? = null,
    val thumbnailUrl: String? = null,
    val platform: PlatformType = PlatformType.GENERIC,
    val mode: DownloadMode = DownloadMode.VIDEO,
    val formatLabel: String = "",
    val formatSelector: String = "",
    val outputContainer: String = "mp4",
    val status: TaskStatus = TaskStatus.QUEUED,
    val progress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long? = null,
    val filePath: String? = null,
    val contentUri: String? = null,
    val fileName: String? = null,
    val fileSizeBytes: Long = 0L,
    val errorCategory: ErrorCategory? = null,
    val errorMessageZh: String? = null,
    val errorLogSanitized: String? = null,
    val retryCount: Int = 0,
    val maxRetries: Int = 3,
    val requestJson: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val completedAtMillis: Long? = null
)

@Serializable
data class CookieSite(
    val id: String,
    val domain: String,
    val displayName: String,
    val entryCount: Int,
    val expiresAtEpochSec: Long? = null,
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun isExpired(nowEpochSec: Long = System.currentTimeMillis() / 1000L): Boolean {
        return expiresAtEpochSec != null && expiresAtEpochSec in 1 until nowEpochSec
    }
}

@Serializable
data class EngineInfo(
    val currentVersion: String = "unknown",
    val channel: EngineChannel = EngineChannel.STABLE,
    val latestStableVersion: String? = null,
    val latestNightlyVersion: String? = null,
    val previousVersion: String? = null,
    val changelog: String? = null,
    val lastCheckedMillis: Long = 0L,
    val isInitialized: Boolean = false,
    val ffmpegAvailable: Boolean = false
)

@Serializable
enum class EngineChannel(val displayNameZh: String, val displayNameEn: String) {
    STABLE("稳定版 (Stable)", "Stable"),
    NIGHTLY("测试版 (Nightly)", "Nightly")
}

@Serializable
enum class ThemeMode(val displayNameZh: String, val displayNameEn: String) {
    SYSTEM("跟随系统", "System"),
    LIGHT("浅色模式", "Light"),
    DARK("深色模式", "Dark")
}

@Serializable
enum class AppLanguage(val code: String, val label: String) {
    ZH("zh", "简体中文"),
    EN("en", "English")
}

@Serializable
data class AppSettings(
    val maxConcurrentDownloads: Int = 2,
    val wifiOnly: Boolean = false,
    val allowCellular: Boolean = true,
    val duplicateDetection: Boolean = true,
    val autoSaveToMediaStore: Boolean = true,
    val defaultDownloadMode: DownloadMode = DownloadMode.VIDEO,
    val defaultQualityPreference: QualityPreference = QualityPreference.BEST_QUALITY,
    val defaultVideoContainer: VideoContainer = VideoContainer.MP4,
    val defaultAudioFormat: AudioFormat = AudioFormat.M4A,
    val defaultAudioQualityKbps: Int = 192,
    val embedThumbnail: Boolean = true,
    val embedMetadata: Boolean = true,
    val downloadSubtitles: Boolean = false,
    val autoCheckEngineUpdate: Boolean = true,
    val engineChannel: EngineChannel = EngineChannel.STABLE,
    val proxyEnabled: Boolean = false,
    val proxyUrl: String = "",
    val customDownloadTreeUri: String? = null,
    val customDownloadDisplayPath: String? = null,
    val filenameTemplate: String = "%(title).120B [%(id)s].%(ext)s",
    val customYtdlpArgs: String = "",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val language: AppLanguage = AppLanguage.ZH
)

@Serializable
data class MediaItem(
    val id: String,
    val uriString: String,
    val filePath: String? = null,
    val displayName: String,
    val isVideo: Boolean,
    val mimeType: String,
    val sizeBytes: Long,
    val durationMillis: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val dateAddedMillis: Long,
    val folderName: String = "StreamSeal"
)

enum class MediaSortOrder(val displayNameZh: String, val displayNameEn: String) {
    DATE_DESC("下载时间 (新→旧)", "Newest First"),
    DATE_ASC("下载时间 (旧→新)", "Oldest First"),
    SIZE_DESC("文件大小 (大→小)", "Largest First"),
    SIZE_ASC("文件大小 (小→大)", "Smallest First"),
    NAME_ASC("名称 (A→Z)", "Name (A–Z)")
}

enum class CompatibilityStatus(val labelZh: String) {
    VERIFIED("已实测通过"),
    PARTIAL("部分支持"),
    AUTH_REQUIRED("需要用户授权"),
    FAILED("测试失败"),
    UNTESTED("尚未测试")
}
