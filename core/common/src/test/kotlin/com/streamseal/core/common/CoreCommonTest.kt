package com.streamseal.core.common

import com.streamseal.core.model.AudioFormat
import com.streamseal.core.model.DownloadMode
import com.streamseal.core.model.DownloadRequest
import com.streamseal.core.model.ErrorCategory
import com.streamseal.core.model.PlatformType
import com.streamseal.core.model.QualityPreference
import com.streamseal.core.model.VideoContainer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreCommonTest {

    @Test
    fun urlSanitizer_extractsFromMessyShareText() {
        val share = "快来看看这个精彩视频 https://v.douyin.com/iAbCdEf/ 复制此链接打开抖音"
        val extracted = UrlSanitizer.extractFirstUrl(share)
        assertEquals("https://v.douyin.com/iAbCdEf/", extracted)
        assertEquals(PlatformType.DOUYIN, UrlSanitizer.detectPlatform(extracted!!))
    }

    @Test
    fun urlSanitizer_stripsTrackingButPreservesAuthAndIdParams() {
        val raw = "https://www.youtube.com/watch?v=dQw4w9WgXcQ&si=abc123&utm_source=share&t=42&token=keep_me"
        val clean = UrlSanitizer.sanitize(raw)
        assertTrue(clean.contains("v=dQw4w9WgXcQ"))
        assertTrue(clean.contains("t=42"))
        assertTrue(clean.contains("token=keep_me"))
        assertFalse(clean.contains("si=abc123"))
        assertFalse(clean.contains("utm_source"))
    }

    @Test
    fun urlSanitizer_detectsPlatformsAndStreams() {
        assertEquals(PlatformType.YOUTUBE, UrlSanitizer.detectPlatform("https://youtu.be/abc"))
        assertEquals(PlatformType.BILIBILI, UrlSanitizer.detectPlatform("https://b23.tv/xyz"))
        assertEquals(PlatformType.TWITTER, UrlSanitizer.detectPlatform("https://x.com/user/status/12345"))
        assertEquals(PlatformType.TIKTOK, UrlSanitizer.detectPlatform("https://vm.tiktok.com/ZM123/"))
        assertEquals(PlatformType.INSTAGRAM, UrlSanitizer.detectPlatform("https://www.instagram.com/reel/abc/"))
        assertEquals(PlatformType.FACEBOOK, UrlSanitizer.detectPlatform("https://fb.watch/abc/"))
        assertEquals(PlatformType.REDDIT, UrlSanitizer.detectPlatform("https://v.redd.it/abc"))
        assertEquals(PlatformType.VIMEO, UrlSanitizer.detectPlatform("https://vimeo.com/123456"))
        assertEquals(PlatformType.DAILYMOTION, UrlSanitizer.detectPlatform("https://www.dailymotion.com/video/x123"))
        assertEquals(PlatformType.HLS_DASH, UrlSanitizer.detectPlatform("https://cdn.example.com/live/master.m3u8?sig=1"))
        assertEquals(PlatformType.DIRECT_MEDIA, UrlSanitizer.detectPlatform("https://cdn.example.com/video/sample.mp4?token=ok"))
    }

    @Test
    fun logSanitizer_redactsSensitiveSecrets() {
        val raw = """
            Cookie: SESSDATA=supersecret123; bili_jct=abc
            Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.abcdef123456
            proxy: http://alice:hunter2@127.0.0.1:7890
            url: https://example.com/v?token=xyz987&id=1
            .example.com	TRUE	/	TRUE	1800000000	sessionid	secretval
            --cookies /data/user/0/app/cookie.txt
        """.trimIndent()
        val clean = LogSanitizer.sanitize(raw)
        assertFalse(clean.contains("supersecret123"))
        assertFalse(clean.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(clean.contains("hunter2"))
        assertFalse(clean.contains("xyz987"))
        assertFalse(clean.contains("secretval"))
        assertFalse(clean.contains("/data/user/0/app/cookie.txt"))
        assertTrue(clean.contains("[REDACTED]"))
        assertTrue(clean.contains("COOKIE_LINE_REDACTED"))
    }

    @Test
    fun diagnostics_classifiesAndDistinguishesConfirmedCauses() {
        val d403 = ErrorDiagnosticsEngine.diagnose("ERROR: HTTP Error 403: Forbidden")
        assertEquals(ErrorCategory.HTTP_403, d403.category)
        assertTrue(d403.causes.any { it.isConfirmed })
        assertTrue(d403.causes.any { !it.isConfirmed })
        assertTrue(d403.shouldSuggestUpdate)
        assertFalse(d403.isRetryable)

        val d429 = ErrorDiagnosticsEngine.diagnose("HTTP Error 429: Too Many Requests")
        assertEquals(ErrorCategory.HTTP_429, d429.category)
        assertTrue(d429.isRetryable)

        val dDrm = ErrorDiagnosticsEngine.diagnose("ERROR: This video is DRM protected")
        assertEquals(ErrorCategory.DRM_PROTECTED, dDrm.category)
        assertFalse(dDrm.isRetryable)

        val dDns = ErrorDiagnosticsEngine.diagnose("Unable to resolve host: example.com")
        assertEquals(ErrorCategory.DNS_ERROR, dDns.category)
        assertTrue(dDns.isRetryable)

        val dSpace = ErrorDiagnosticsEngine.diagnose("OSError: [Errno 28] No space left on device")
        assertEquals(ErrorCategory.STORAGE_FULL, dSpace.category)
        assertFalse(dSpace.isRetryable)

        val dCookie = ErrorDiagnosticsEngine.diagnose("Sign in to confirm you're not a bot. Use --cookies")
        assertEquals(ErrorCategory.COOKIE_INVALID, dCookie.category)
        assertTrue(dCookie.shouldSuggestCookie)
    }

    @Test
    fun customArgsValidator_blocksDangerousFlags() {
        assertTrue(CustomArgsValidator.validate("--limit-rate 2M --geo-bypass").isValid)
        assertFalse(CustomArgsValidator.validate("--exec 'rm -rf /'").isValid)
        assertFalse(CustomArgsValidator.validate("--update").isValid)
        assertFalse(CustomArgsValidator.validate("--cookies-from-browser chrome").isValid)
        assertFalse(CustomArgsValidator.validate("--referer \"https://example.com").isValid)
    }

    @Test
    fun retryPolicy_exponentialBackoffAndBounds() {
        assertEquals(2000L, RetryPolicy.computeDelayMillis(1))
        assertEquals(4000L, RetryPolicy.computeDelayMillis(2))
        assertEquals(8000L, RetryPolicy.computeDelayMillis(3))
        assertTrue(RetryPolicy.computeDelayMillis(10) <= 30_000L)
        assertTrue(RetryPolicy.shouldRetry(0, 3, isRetryable = true))
        assertFalse(RetryPolicy.shouldRetry(3, 3, isRetryable = true))
        assertFalse(RetryPolicy.shouldRetry(0, 3, isRetryable = false))
    }

    @Test
    fun formatSelector_buildsExpectedExpressions() {
        val videoReq = DownloadRequest(
            url = "https://example.com/v",
            sanitizedUrl = "https://example.com/v",
            title = "Test",
            mode = DownloadMode.VIDEO,
            qualityPreference = QualityPreference.BEST_QUALITY,
            targetHeight = 1080,
            videoContainer = VideoContainer.MP4
        )
        assertEquals("bestvideo[height<=1080]+bestaudio/best[height<=1080]/best", FormatSelector.buildFormatExpression(videoReq))

        val audioReq = videoReq.copy(mode = DownloadMode.AUDIO, audioFormat = AudioFormat.MP3, audioQualityKbps = 320)
        assertEquals("bestaudio/best", FormatSelector.buildFormatExpression(audioReq))
        assertEquals("mp3", FormatSelector.resolveOutputContainer(audioReq))
    }
}
