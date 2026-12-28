package com.streamseal.core.common

import kotlin.math.min
import kotlin.math.pow

object RetryPolicy {
    const val DEFAULT_MAX_RETRIES = 3

    /**
     * Returns delay in milliseconds for exponential backoff (e.g., 2s, 4s, 8s, capped at 30s).
     */
    fun computeDelayMillis(retryAttempt: Int, baseDelayMillis: Long = 2000L, maxDelayMillis: Long = 30_000L): Long {
        if (retryAttempt <= 0) return baseDelayMillis
        val exponent = (retryAttempt - 1).coerceAtMost(6)
        val computed = (baseDelayMillis * 2.0.pow(exponent)).toLong()
        return min(computed, maxDelayMillis)
    }

    fun shouldRetry(retryCount: Int, maxRetries: Int, isRetryable: Boolean): Boolean {
        return isRetryable && retryCount < maxRetries
    }
}

object FormatUtils {
    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var index = 0
        while (value >= 1024.0 && index < units.lastIndex) {
            value /= 1024.0
            index++
        }
        return if (index == 0) "$bytes B" else String.format("%.1f %s", value, units[index])
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "—"
        return "${formatBytes(bytesPerSec)}/s"
    }

    fun formatDuration(seconds: Long?): String {
        if (seconds == null || seconds <= 0L) return "--:--"
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) {
            String.format("%d:%02d:%02d", h, m, s)
        } else {
            String.format("%02d:%02d", m, s)
        }
    }

    fun formatEta(seconds: Long?): String {
        if (seconds == null || seconds < 0L) return "—"
        if (seconds == 0L) return "即将完成"
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return when {
            h > 0 -> String.format("%d时%02d分", h, m)
            m > 0 -> String.format("%d分%02d秒", m, s)
            else -> "${s}秒"
        }
    }

    fun sanitizeFileName(name: String, maxLen: Int = 120): String {
        return name
            .replace(Regex("""[\\/:*?"<>|\x00-\x1f]"""), "_")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('.')
            .take(maxLen)
            .ifBlank { "streamseal_media" }
    }
}
