package com.streamseal.core.common

import com.streamseal.core.model.PlatformType
import java.net.URI

object UrlSanitizer {
    private val URL_REGEX = Regex(
        """https?://[^\s<>"'\u3000\u3001\u3002\uff01\uff1f\uff0c\uff1a\uff1b\)\]\}\u3011\u300b]+""",
        RegexOption.IGNORE_CASE
    )

    private val TRACKING_PARAM_EXACT = setOf(
        "fbclid", "gclid", "dclid", "msclkid", "twclid",
        "igshid", "igsh", "si", "feature", "pp",
        "spm_id_from", "from_source", "vd_source", "share_source",
        "share_medium", "share_plat", "share_session_id", "share_tag",
        "share_times", "share_from", "is_from_webapp", "sender_device",
        "web_id", "bbid", "ts", "timestamp", "unique_k", "mid",
        "buvid", "from_spmid", "seid", "trackid", "plat_id",
        "s", "t" // Note: 't' on Twitter/X is tracking; on YouTube preserve 't' if needed via platform check
    )

    private val TRACKING_PARAM_PREFIXES = listOf("utm_", "mc_", "ga_", "_hs", "oly_", "vero_")

    private val PRESERVED_PARAMS = setOf(
        "v", "list", "index", "p", "bvid", "aid", "cid",
        "sig", "signature", "token", "access_token", "expires", "expire",
        "key", "auth", "policy", "x-amz-signature", "x-amz-credential",
        "x-amz-date", "x-amz-expires", "x-amz-security-token",
        "st", "e", "h", "id", "video_id", "modal_id"
    )

    private val DIRECT_MEDIA_EXTENSIONS = listOf(".mp4", ".webm", ".mkv", ".mov", ".avi", ".flv", ".mp3", ".m4a", ".aac", ".opus", ".flac", ".wav")
    private val STREAM_EXTENSIONS = listOf(".m3u8", ".mpd")

    fun extractUrls(rawInput: String): List<String> {
        return URL_REGEX.findAll(rawInput)
            .map { it.value.trimEnd('.', ',', ';', ')', ']', '}', '!', '?', '，', '。', '！', '？') }
            .distinct()
            .toList()
    }

    fun extractFirstUrl(rawInput: String): String? {
        return extractUrls(rawInput).firstOrNull()
    }

    fun sanitize(rawInput: String): String {
        val extracted = extractFirstUrl(rawInput) ?: return rawInput.trim()
        return runCatching {
            val uri = URI(extracted)
            val host = uri.host?.lowercase() ?: return@runCatching extracted
            val path = uri.rawPath ?: ""
            val query = uri.rawQuery

            val cleanedQuery = if (query.isNullOrBlank()) {
                null
            } else {
                val platform = detectPlatform(extracted)
                val pairs = query.split("&").mapNotNull { part ->
                    if (part.isBlank()) return@mapNotNull null
                    val idx = part.indexOf('=')
                    val key = if (idx >= 0) part.substring(0, idx) else part
                    val lowerKey = key.lowercase()

                    val shouldKeep = when {
                        lowerKey in PRESERVED_PARAMS -> true
                        lowerKey == "t" && platform == PlatformType.YOUTUBE -> true
                        lowerKey == "t" && platform == PlatformType.TWITTER -> false
                        lowerKey in TRACKING_PARAM_EXACT -> false
                        TRACKING_PARAM_PREFIXES.any { lowerKey.startsWith(it) } -> false
                        else -> true
                    }
                    if (shouldKeep) part else null
                }
                if (pairs.isEmpty()) null else pairs.joinToString("&")
            }

            // Normalize X/Twitter alternate share hosts only if needed? Keep user's host for safety
            val rebuilt = buildString {
                append(uri.scheme ?: "https")
                append("://")
                append(host)
                if (uri.port != -1 && uri.port != 80 && uri.port != 443) {
                    append(":").append(uri.port)
                }
                append(path)
                if (!cleanedQuery.isNullOrBlank()) {
                    append("?").append(cleanedQuery)
                }
            }
            rebuilt
        }.getOrDefault(extracted)
    }

    fun detectPlatform(url: String): PlatformType {
        val lower = url.lowercase()
        val pathOnly = runCatching { URI(url).path?.lowercase().orEmpty() }.getOrDefault(lower.substringBefore('?'))

        if (STREAM_EXTENSIONS.any { pathOnly.endsWith(it) }) {
            return PlatformType.HLS_DASH
        }
        if (DIRECT_MEDIA_EXTENSIONS.any { pathOnly.endsWith(it) }) {
            return PlatformType.DIRECT_MEDIA
        }

        val host = runCatching { URI(url).host?.lowercase().orEmpty() }.getOrDefault("")
        if (host.isNotBlank()) {
            for (platform in PlatformType.entries) {
                if (platform.domainHints.any { hint -> host == hint || host.endsWith(".$hint") }) {
                    return platform
                }
            }
        }
        return PlatformType.GENERIC
    }

    fun isDirectOrStreamUrl(url: String): Boolean {
        val platform = detectPlatform(url)
        return platform == PlatformType.DIRECT_MEDIA || platform == PlatformType.HLS_DASH
    }

    fun isValidHttpUrl(input: String): Boolean {
        val candidate = extractFirstUrl(input) ?: return false
        return runCatching {
            val uri = URI(candidate)
            val scheme = uri.scheme?.lowercase()
            (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
        }.getOrDefault(false)
    }
}
