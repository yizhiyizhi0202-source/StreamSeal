package com.streamseal.core.engine

import android.content.Context
import android.util.Log
import com.streamseal.core.common.CustomArgsValidator
import com.streamseal.core.common.FormatSelector
import com.streamseal.core.common.LogSanitizer
import com.streamseal.core.model.AudioFormat
import com.streamseal.core.model.DownloadMode
import com.streamseal.core.model.DownloadRequest
import com.streamseal.core.model.EngineChannel
import com.streamseal.core.model.MediaFormat
import com.streamseal.core.model.MediaInfo
import com.streamseal.core.model.PlatformType
import com.streamseal.core.model.PlaylistEntry
import com.streamseal.core.model.SubtitleTrack
import com.streamseal.core.model.VideoContainer
import com.streamseal.core.settings.CookieVault
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.YoutubeDLResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File

data class ProgressUpdate(
    val progress: Float,
    val etaSeconds: Long?,
    val line: String,
    val speedBytesPerSec: Long = 0L,
    val totalBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val isMerging: Boolean = false
)

class YtDlpEngine(
    private val context: Context,
    private val cookieVault: CookieVault
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    @Volatile
    var isInitialized: Boolean = false
        private set
    @Volatile
    var ffmpegAvailable: Boolean = false
        private set

    private val initLock = Any()

    fun ensureInitialized(): Result<Unit> = synchronized(initLock) {
        if (isInitialized) return Result.success(Unit)
        return runCatching {
            YoutubeDL.getInstance().init(context.applicationContext)
            isInitialized = true
            ffmpegAvailable = runCatching {
                FFmpeg.getInstance().init(context.applicationContext)
                true
            }.getOrElse { err ->
                Log.w("YtDlpEngine", "FFmpeg init warning: ${err.message}")
                false
            }
        }
    }

    fun getCurrentVersion(): String {
        return runCatching {
            ensureInitialized()
            YoutubeDL.getInstance().version(context.applicationContext) ?: "bundled"
        }.getOrDefault("unknown")
    }

    suspend fun fetchMediaInfo(
        url: String,
        sanitizedUrl: String,
        platform: PlatformType,
        proxyUrl: String? = null
    ): Result<MediaInfo> = withContext(Dispatchers.IO) {
        val initRes = ensureInitialized()
        if (initRes.isFailure) return@withContext Result.failure(initRes.exceptionOrNull()!!)

        val cookieFile = cookieVault.materializeCookieFileForUrl(sanitizedUrl)
        try {
            val request = YoutubeDLRequest(sanitizedUrl).apply {
                addOption("--dump-single-json")
                addOption("--no-warnings")
                addOption("--no-call-home")
                addOption("--flat-playlist")
                addOption("--socket-timeout", "20")
                if (!proxyUrl.isNullOrBlank()) {
                    addOption("--proxy", proxyUrl.trim())
                }
                if (cookieFile != null && cookieFile.exists()) {
                    addOption("--cookies", cookieFile.absolutePath)
                }
            }
            val response = YoutubeDL.getInstance().execute(request)
            if (response.exitCode != 0 || response.out.isBlank()) {
                val err = LogSanitizer.sanitize(response.err.ifBlank { "Exit code ${response.exitCode}" })
                return@withContext Result.failure(RuntimeException(err))
            }
            val parsed = parseSingleJson(url, sanitizedUrl, platform, response.out)
            Result.success(parsed)
        } catch (e: Throwable) {
            Result.failure(RuntimeException(LogSanitizer.sanitize(e.message ?: e.toString()), e))
        } finally {
            cookieVault.deleteTempCookieFile(cookieFile)
        }
    }

    suspend fun download(
        processId: String,
        request: DownloadRequest,
        outputDir: File,
        filenameTemplate: String,
        proxyUrl: String?,
        onProgress: (ProgressUpdate) -> Unit
    ): Result<DownloadExecutionResult> = withContext(Dispatchers.IO) {
        val initRes = ensureInitialized()
        if (initRes.isFailure) return@withContext Result.failure(initRes.exceptionOrNull()!!)

        if (!outputDir.exists()) outputDir.mkdirs()
        val cookieFile = cookieVault.materializeCookieFileForUrl(request.sanitizedUrl)
        val rawLogBuilder = StringBuilder()

        try {
            val ytRequest = YoutubeDLRequest(request.sanitizedUrl).apply {
                addOption("--no-mtime")
                addOption("--newline")
                addOption("--continue") // Enable resume when supported
                addOption("--part")
                addOption("--no-overwrites")
                addOption("--retries", "3")
                addOption("--fragment-retries", "5")
                addOption("--socket-timeout", "25")
                addOption("--concurrent-fragments", "4")
                addOption("--print", "after_move:filepath")
                addOption("-o", File(outputDir, filenameTemplate.ifBlank { "%(title).120B [%(id)s].%(ext)s" }).absolutePath)

                if (request.playlistIndex != null) {
                    addOption("--playlist-items", request.playlistIndex.toString())
                } else {
                    addOption("--no-playlist")
                }

                if (!proxyUrl.isNullOrBlank()) {
                    addOption("--proxy", proxyUrl.trim())
                }
                if (cookieFile != null && cookieFile.exists()) {
                    addOption("--cookies", cookieFile.absolutePath)
                }

                // Format selection
                val formatExpr = FormatSelector.buildFormatExpression(request)
                addOption("-f", formatExpr)

                if (request.mode == DownloadMode.AUDIO) {
                    addOption("-x")
                    if (request.audioFormat != AudioFormat.ORIGINAL) {
                        addOption("--audio-format", request.audioFormat.extension)
                    }
                    if (request.audioFormat in listOf(AudioFormat.MP3, AudioFormat.M4A, AudioFormat.AAC, AudioFormat.OPUS)) {
                        addOption("--audio-quality", "${request.audioQualityKbps}K")
                    }
                } else {
                    if (request.videoContainer != VideoContainer.AUTO) {
                        addOption("--merge-output-format", request.videoContainer.extension)
                    }
                }

                if (request.embedMetadata && ffmpegAvailable) {
                    addOption("--embed-metadata")
                }
                if (request.embedThumbnail && ffmpegAvailable && request.audioFormat != AudioFormat.WAV) {
                    addOption("--embed-thumbnail")
                }
                if (request.downloadSubtitles) {
                    addOption("--write-subs")
                    addOption("--write-auto-subs")
                    addOption("--sub-langs", request.subtitleLanguage.ifBlank { "zh.*,en.*" })
                    if (ffmpegAvailable && request.mode == DownloadMode.VIDEO && request.videoContainer != VideoContainer.WEBM) {
                        addOption("--embed-subs")
                    }
                }

                // Safe custom args validation
                if (request.customArgs.isNotBlank()) {
                    val validation = CustomArgsValidator.validate(request.customArgs)
                    if (validation.isValid) {
                        var i = 0
                        while (i < validation.parsedArgs.size) {
                            val token = validation.parsedArgs[i]
                            if (token.startsWith("-") && i + 1 < validation.parsedArgs.size && !validation.parsedArgs[i + 1].startsWith("-")) {
                                addOption(token, validation.parsedArgs[i + 1])
                                i += 2
                            } else {
                                addOption(token)
                                i++
                            }
                        }
                    }
                }
            }

            val response: YoutubeDLResponse = YoutubeDL.getInstance().execute(ytRequest, processId) { progress, eta, line ->
                if (line.isNotBlank()) {
                    if (rawLogBuilder.length < 16000) rawLogBuilder.appendLine(line)
                }
                val isMerging = line.contains("[Merger]", ignoreCase = true) ||
                    line.contains("[ExtractAudio]", ignoreCase = true) ||
                    line.contains("Merging formats", ignoreCase = true)
                val speed = parseSpeedBytesPerSec(line)
                val total = parseTotalBytes(line)
                val normalizedProgress = if (progress >= 0f) (progress / 100f).coerceIn(0f, 1f) else 0f
                val downloaded = if (total > 0L) (total * normalizedProgress).toLong() else 0L

                onProgress(
                    ProgressUpdate(
                        progress = normalizedProgress,
                        etaSeconds = if (eta >= 0L) eta else null,
                        line = line,
                        speedBytesPerSec = speed,
                        totalBytes = total,
                        downloadedBytes = downloaded,
                        isMerging = isMerging
                    )
                )
            }

            val printedPath = response.out.lineSequence()
                .map { it.trim() }
                .lastOrNull { it.isNotBlank() && File(it).exists() }

            val resolvedFile = printedPath?.let { File(it) } ?: findNewestFileInDir(outputDir)
                ?: return@withContext Result.failure(
                    RuntimeException("下载流程已结束，但未找到输出文件。\n${LogSanitizer.sanitize(response.err + "\n" + rawLogBuilder)}")
                )

            Result.success(
                DownloadExecutionResult(
                    outputFile = resolvedFile,
                    sanitizedLog = LogSanitizer.sanitize(rawLogBuilder.toString())
                )
            )
        } catch (e: Throwable) {
            val combined = buildString {
                appendLine(e.message ?: e.toString())
                if (rawLogBuilder.isNotEmpty()) appendLine(rawLogBuilder.toString())
            }
            Result.failure(RuntimeException(LogSanitizer.sanitize(combined), e))
        } finally {
            cookieVault.deleteTempCookieFile(cookieFile)
        }
    }

    fun cancelProcess(processId: String): Boolean {
        return runCatching {
            YoutubeDL.getInstance().destroyProcessById(processId)
        }.getOrDefault(false)
    }

    private fun findNewestFileInDir(dir: File): File? {
        return dir.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") && !it.name.endsWith(".temp") }
            ?.maxByOrNull { it.lastModified() }
    }

    private fun parseSingleJson(
        originalUrl: String,
        sanitizedUrl: String,
        platform: PlatformType,
        rawJson: String
    ): MediaInfo {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val type = root["_type"]?.jsonPrimitive?.content
        val isPlaylist = type == "playlist" || root.containsKey("entries")

        val title = root["title"]?.jsonPrimitive?.content ?: "未命名视频"
        val id = root["id"]?.jsonPrimitive?.content ?: sanitizedUrl.hashCode().toUInt().toString(16)
        val uploader = root["uploader"]?.jsonPrimitive?.content ?: root["channel"]?.jsonPrimitive?.content
        val duration = root["duration"]?.jsonPrimitive?.longOrNull
            ?: root["duration"]?.jsonPrimitive?.floatOrNull?.toLong()
        val thumbnail = root["thumbnail"]?.jsonPrimitive?.content
            ?: (root["thumbnails"] as? JsonArray)?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content
        val webpageUrl = root["webpage_url"]?.jsonPrimitive?.content ?: sanitizedUrl
        val extractor = root["extractor"]?.jsonPrimitive?.content ?: root["extractor_key"]?.jsonPrimitive?.content
        val description = root["description"]?.jsonPrimitive?.content?.take(600)

        val entries = if (isPlaylist) {
            (root["entries"] as? JsonArray)?.mapIndexedNotNull { idx, elem ->
                val obj = elem as? JsonObject ?: return@mapIndexedNotNull null
                val entryUrl = obj["url"]?.jsonPrimitive?.content
                    ?: obj["webpage_url"]?.jsonPrimitive?.content
                    ?: return@mapIndexedNotNull null
                PlaylistEntry(
                    id = obj["id"]?.jsonPrimitive?.content ?: "entry_$idx",
                    url = entryUrl,
                    title = obj["title"]?.jsonPrimitive?.content ?: "条目 ${idx + 1}",
                    durationSeconds = obj["duration"]?.jsonPrimitive?.longOrNull
                        ?: obj["duration"]?.jsonPrimitive?.floatOrNull?.toLong(),
                    uploader = obj["uploader"]?.jsonPrimitive?.content ?: uploader,
                    thumbnailUrl = obj["thumbnail"]?.jsonPrimitive?.content ?: thumbnail,
                    index = idx + 1
                )
            } ?: emptyList()
        } else {
            emptyList()
        }

        val formats = (root["formats"] as? JsonArray)?.mapNotNull { elem ->
            val f = elem as? JsonObject ?: return@mapNotNull null
            val formatId = f["format_id"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val ext = f["ext"]?.jsonPrimitive?.content ?: "mp4"
            val size = f["filesize"]?.jsonPrimitive?.longOrNull
                ?: f["filesize_approx"]?.jsonPrimitive?.longOrNull
            MediaFormat(
                formatId = formatId,
                ext = ext,
                resolution = f["resolution"]?.jsonPrimitive?.content,
                width = f["width"]?.jsonPrimitive?.intOrNull,
                height = f["height"]?.jsonPrimitive?.intOrNull,
                fps = f["fps"]?.jsonPrimitive?.floatOrNull,
                vcodec = f["vcodec"]?.jsonPrimitive?.content,
                acodec = f["acodec"]?.jsonPrimitive?.content,
                tbrKbps = f["tbr"]?.jsonPrimitive?.floatOrNull,
                abrKbps = f["abr"]?.jsonPrimitive?.floatOrNull,
                fileSizeBytes = size,
                formatNote = f["format_note"]?.jsonPrimitive?.content,
                protocol = f["protocol"]?.jsonPrimitive?.content
            )
        } ?: emptyList()

        val subs = mutableListOf<SubtitleTrack>()
        (root["subtitles"] as? JsonObject)?.keys?.forEach { lang ->
            subs.add(SubtitleTrack(languageCode = lang, languageName = lang, isAutoGenerated = false))
        }
        (root["automatic_captions"] as? JsonObject)?.keys?.take(10)?.forEach { lang ->
            if (subs.none { it.languageCode == lang }) {
                subs.add(SubtitleTrack(languageCode = lang, languageName = "$lang (自动)", isAutoGenerated = true))
            }
        }

        return MediaInfo(
            id = id,
            originalUrl = originalUrl,
            sanitizedUrl = sanitizedUrl,
            title = title,
            uploader = uploader,
            durationSeconds = duration,
            thumbnailUrl = thumbnail,
            webpageUrl = webpageUrl,
            extractor = extractor,
            platform = platform,
            isPlaylist = isPlaylist && entries.isNotEmpty(),
            playlistCount = entries.size,
            playlistEntries = entries,
            formats = formats,
            subtitles = subs,
            description = description,
            parserId = "yt-dlp"
        )
    }

    companion object {
        private val SPEED_REGEX = Regex("""at\s+([\d.]+)\s*([KMG]?i?B)/s""", RegexOption.IGNORE_CASE)
        private val SIZE_REGEX = Regex("""of\s+~?\s*([\d.]+)\s*([KMG]?i?B)""", RegexOption.IGNORE_CASE)

        fun parseSpeedBytesPerSec(line: String): Long {
            val match = SPEED_REGEX.find(line) ?: return 0L
            return toBytes(match.groupValues[1], match.groupValues[2])
        }

        fun parseTotalBytes(line: String): Long {
            val match = SIZE_REGEX.find(line) ?: return 0L
            return toBytes(match.groupValues[1], match.groupValues[2])
        }

        private fun toBytes(numStr: String, unit: String): Long {
            val v = numStr.toDoubleOrNull() ?: return 0L
            val multiplier = when (unit.uppercase()) {
                "B" -> 1.0
                "KB" -> 1000.0
                "KIB" -> 1024.0
                "MB" -> 1_000_000.0
                "MIB" -> 1024.0 * 1024.0
                "GB" -> 1_000_000_000.0
                "GIB" -> 1024.0 * 1024.0 * 1024.0
                else -> 1.0
            }
            return (v * multiplier).toLong()
        }
    }
}

data class DownloadExecutionResult(
    val outputFile: File,
    val sanitizedLog: String
)

class YtDlpParser(
    private val engine: YtDlpEngine
) : MediaParser {
    override val id: String = "yt-dlp"
    override val priority: Int = 50

    override fun canHandle(url: String, platform: PlatformType): Boolean = true

    override suspend fun parse(
        url: String,
        sanitizedUrl: String,
        platform: PlatformType,
        proxyUrl: String?
    ): Result<MediaInfo> {
        return engine.fetchMediaInfo(url, sanitizedUrl, platform, proxyUrl)
    }
}
