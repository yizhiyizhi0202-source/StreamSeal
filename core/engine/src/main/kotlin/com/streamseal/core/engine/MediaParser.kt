package com.streamseal.core.engine

import com.streamseal.core.common.UrlSanitizer
import com.streamseal.core.model.MediaInfo
import com.streamseal.core.model.PlatformType

/**
 * Unified parser interface allowing future independent platform parsers to be plugged in
 * alongside the primary yt-dlp parser and direct media parser.
 */
interface MediaParser {
    val id: String
    val priority: Int
    fun canHandle(url: String, platform: PlatformType): Boolean
    suspend fun parse(
        url: String,
        sanitizedUrl: String,
        platform: PlatformType,
        proxyUrl: String? = null
    ): Result<MediaInfo>
}

class ParserRegistry(parsers: List<MediaParser>) {
    private val orderedParsers = parsers.sortedByDescending { it.priority }

    suspend fun parseUrl(
        rawInput: String,
        proxyUrl: String? = null
    ): Result<MediaInfo> {
        val extracted = UrlSanitizer.extractFirstUrl(rawInput)
            ?: return Result.failure(IllegalArgumentException("未检测到有效的 http/https 视频链接，请检查输入内容。"))
        val sanitized = UrlSanitizer.sanitize(extracted)
        val platform = UrlSanitizer.detectPlatform(sanitized)

        val candidates = orderedParsers.filter { it.canHandle(sanitized, platform) }
        if (candidates.isEmpty()) {
            return Result.failure(IllegalStateException("没有可用的解析器处理该链接。"))
        }

        var lastError: Throwable? = null
        for (parser in candidates) {
            val result = parser.parse(extracted, sanitized, platform, proxyUrl)
            if (result.isSuccess) return result
            lastError = result.exceptionOrNull()
        }
        return Result.failure(lastError ?: IllegalStateException("视频解析失败。"))
    }
}
