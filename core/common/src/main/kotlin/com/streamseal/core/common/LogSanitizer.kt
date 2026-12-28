package com.streamseal.core.common

object LogSanitizer {
    private val RULES = listOf(
        // HTTP Authorization / Cookie headers
        Regex("""(?i)(authorization|cookie|set-cookie|x-auth-token|proxy-authorization)\s*[:=]\s*[^\r\n]+""") to "$1: [REDACTED]",
        // Proxy credentials in URLs like http://user:pass@host:port
        Regex("""(https?|socks5h?|socks4)://([^:/\s@]+):([^@/\s]+)@""") to "$1://[REDACTED]:[REDACTED]@",
        // Sensitive query parameters
        Regex("""(?i)([?&](?:token|access_token|auth|sig|signature|cookie|session|sessionid|sessdata|bili_jct|key|apikey|api_key|password|passwd|secret|x-amz-signature|x-amz-security-token)=)[^&\s"'<>]+""") to "$1[REDACTED]",
        // Bearer tokens
        Regex("""(?i)(bearer\s+)[A-Za-z0-9._\-+/=]{8,}""") to "$1[REDACTED]",
        // Netscape cookie lines (tab-separated 7 fields)
        Regex("""^[^\s#]+\t(?:TRUE|FALSE)\t[^\t]*\t(?:TRUE|FALSE)\t\d+\t([^\t]+)\t.+$""", RegexOption.MULTILINE) to "[COOKIE_LINE_REDACTED name=$1]",
        // Raw cookie file paths containing private user names
        Regex("""--cookies\s+["']?([^\s"']+)["']?""") to "--cookies [REDACTED_PATH]"
    )

    fun sanitize(rawLog: String, maxLength: Int = 8000): String {
        if (rawLog.isBlank()) return ""
        var result = rawLog
        for ((regex, replacement) in RULES) {
            result = regex.replace(result, replacement)
        }
        return if (result.length > maxLength) {
            result.take(maxLength) + "\n...[日志已截断 / truncated]..."
        } else {
            result
        }
    }
}
