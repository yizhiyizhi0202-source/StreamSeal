package com.streamseal.core.engine

import com.streamseal.core.model.MediaFormat
import com.streamseal.core.model.MediaInfo
import com.streamseal.core.model.PlatformType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * Lightweight parser for direct HTTP/HTTPS media files (.mp4, .webm, .mkv, .mp3, etc.)
 * and unencrypted HLS/DASH playlists (.m3u8, .mpd).
 */
class DirectMediaParser(
    private val baseClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) : MediaParser {
    override val id: String = "direct-media"
    override val priority: Int = 100

    override fun canHandle(url: String, platform: PlatformType): Boolean {
        return platform == PlatformType.DIRECT_MEDIA || platform == PlatformType.HLS_DASH
    }

    override suspend fun parse(
        url: String,
        sanitizedUrl: String,
        platform: PlatformType,
        proxyUrl: String?
    ): Result<MediaInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val client = buildClientWithProxy(baseClient, proxyUrl)
            val request = Request.Builder()
                .url(sanitizedUrl)
                .head()
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 16) StreamSeal/1.0")
                .build()

            val response = runCatching { client.newCall(request).execute() }.getOrNull()
            val contentLength = response?.header("Content-Length")?.toLongOrNull()
            val contentType = response?.header("Content-Type").orEmpty()
            response?.close()

            val uri = URI(sanitizedUrl)
            val pathName = uri.path?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "media_stream"
            val ext = pathName.substringAfterLast('.', "mp4").lowercase()
            val title = pathName.substringBeforeLast('.').ifBlank { pathName }

            val isAudio = contentType.startsWith("audio/") || ext in setOf("mp3", "m4a", "aac", "opus", "flac", "wav")
            val format = MediaFormat(
                formatId = "direct",
                ext = if (ext in setOf("m3u8", "mpd")) "mp4" else ext,
                resolution = if (isAudio) "audio only" else if (platform == PlatformType.HLS_DASH) "HLS/DASH" else "原始直链",
                vcodec = if (isAudio) "none" else "unknown",
                acodec = "unknown",
                fileSizeBytes = contentLength,
                formatNote = if (platform == PlatformType.HLS_DASH) "流媒体 ($ext)" else "直接媒体 ($ext)",
                protocol = uri.scheme ?: "https"
            )

            MediaInfo(
                id = pathName.hashCode().toUInt().toString(16),
                originalUrl = url,
                sanitizedUrl = sanitizedUrl,
                title = title,
                uploader = uri.host,
                platform = platform,
                extractor = if (platform == PlatformType.HLS_DASH) "direct-stream" else "direct-file",
                webpageUrl = sanitizedUrl,
                formats = listOf(format),
                parserId = id
            )
        }
    }

    companion object {
        fun buildClientWithProxy(base: OkHttpClient, proxyUrl: String?): OkHttpClient {
            if (proxyUrl.isNullOrBlank()) return base
            return runCatching {
                val uri = URI(proxyUrl.trim())
                val host = uri.host ?: return base
                val port = if (uri.port > 0) uri.port else when (uri.scheme?.lowercase()) {
                    "socks5", "socks5h", "socks4" -> 1080
                    else -> 8080
                }
                val type = if (uri.scheme?.lowercase()?.startsWith("socks") == true) {
                    Proxy.Type.SOCKS
                } else {
                    Proxy.Type.HTTP
                }
                base.newBuilder().proxy(Proxy(type, InetSocketAddress(host, port))).build()
            }.getOrDefault(base)
        }
    }
}
