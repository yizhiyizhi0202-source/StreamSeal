package com.streamseal.core.engine

import android.content.Context
import com.streamseal.core.model.EngineChannel
import com.streamseal.core.model.EngineInfo
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

data class EngineUpdateResult(
    val updated: Boolean,
    val messageZh: String,
    val newVersion: String? = null,
    val previousVersion: String? = null
)

/**
 * Decoupled yt-dlp update manager with:
 * - Official GitHub API version & changelog inspection (Stable / Nightly)
 * - Automatic backup before updating for safe rollback
 * - Automatic recovery if an update fails
 * - Never touches Room database, settings, or download queue
 */
class EngineUpdateManager(
    private val context: Context,
    private val engine: YtDlpEngine
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val backupDir = File(context.noBackupFilesDir, "ytdlp_backup").apply { mkdirs() }
    private val backupFile = File(backupDir, "yt-dlp.bak")
    private val backupVersionFile = File(backupDir, "version.txt")

    private fun ytdlpBinaryFile(): File {
        return File(context.noBackupFilesDir, "youtubedl-android/packages/yt-dlp/yt-dlp")
    }

    suspend fun getEngineInfo(channel: EngineChannel): EngineInfo = withContext(Dispatchers.IO) {
        val current = engine.getCurrentVersion()
        val prev = if (backupVersionFile.exists()) backupVersionFile.readText().trim().ifBlank { null } else null
        EngineInfo(
            currentVersion = current,
            channel = channel,
            previousVersion = prev,
            isInitialized = engine.isInitialized,
            ffmpegAvailable = engine.ffmpegAvailable
        )
    }

    suspend fun checkLatestReleases(channel: EngineChannel, proxyUrl: String? = null): Result<EngineInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val http = DirectMediaParser.buildClientWithProxy(client, proxyUrl)
                val stable = fetchReleaseInfo(http, "https://api.github.com/repos/yt-dlp/yt-dlp/releases/latest")
                val nightly = fetchReleaseInfo(http, "https://api.github.com/repos/yt-dlp/yt-dlp-nightly-builds/releases/latest")
                val selected = if (channel == EngineChannel.NIGHTLY) nightly else stable
                val prev = if (backupVersionFile.exists()) backupVersionFile.readText().trim().ifBlank { null } else null

                EngineInfo(
                    currentVersion = engine.getCurrentVersion(),
                    channel = channel,
                    latestStableVersion = stable?.first,
                    latestNightlyVersion = nightly?.first,
                    previousVersion = prev,
                    changelog = selected?.second?.take(1200),
                    lastCheckedMillis = System.currentTimeMillis(),
                    isInitialized = engine.isInitialized,
                    ffmpegAvailable = engine.ffmpegAvailable
                )
            }
        }

    suspend fun updateEngine(channel: EngineChannel): Result<EngineUpdateResult> = withContext(Dispatchers.IO) {
        val initRes = engine.ensureInitialized()
        if (initRes.isFailure) return@withContext Result.failure(initRes.exceptionOrNull()!!)

        val oldVersion = engine.getCurrentVersion()
        val binary = ytdlpBinaryFile()

        // Step 1: Backup current working binary before update
        val backupOk = runCatching {
            if (binary.exists()) {
                binary.copyTo(backupFile, overwrite = true)
                backupVersionFile.writeText(oldVersion)
                true
            } else {
                false
            }
        }.getOrDefault(false)

        return@withContext runCatching {
            val ytChannel = when (channel) {
                EngineChannel.STABLE -> YoutubeDL.UpdateChannel.STABLE
                EngineChannel.NIGHTLY -> YoutubeDL.UpdateChannel.NIGHTLY
            }
            val status = YoutubeDL.getInstance().updateYoutubeDL(context.applicationContext, ytChannel)
            val newVersion = engine.getCurrentVersion()

            when (status) {
                YoutubeDL.UpdateStatus.DONE -> EngineUpdateResult(
                    updated = true,
                    messageZh = "解析引擎已成功更新：$oldVersion → $newVersion",
                    newVersion = newVersion,
                    previousVersion = oldVersion
                )
                YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> EngineUpdateResult(
                    updated = false,
                    messageZh = "当前解析引擎已是最新版本 ($newVersion)。",
                    newVersion = newVersion,
                    previousVersion = oldVersion
                )
                else -> {
                    if (backupOk) restoreBackup()
                    EngineUpdateResult(
                        updated = false,
                        messageZh = "未执行更新，已保留原版本 ($oldVersion)。",
                        newVersion = oldVersion
                    )
                }
            }
        }.recoverCatching { err ->
            // Automatic recovery on failure
            if (backupOk) {
                restoreBackup()
            }
            throw RuntimeException("更新失败，已自动恢复原版本 ($oldVersion)：${err.message}", err)
        }
    }

    suspend fun rollbackToPrevious(): Result<EngineUpdateResult> = withContext(Dispatchers.IO) {
        if (!backupFile.exists()) {
            return@withContext Result.failure(IllegalStateException("没有找到可回退的历史版本备份。"))
        }
        runCatching {
            val targetVersion = if (backupVersionFile.exists()) backupVersionFile.readText().trim() else "备份版本"
            restoreBackup()
            EngineUpdateResult(
                updated = true,
                messageZh = "已成功回退至历史版本：$targetVersion",
                newVersion = targetVersion
            )
        }
    }

    private fun restoreBackup() {
        runCatching {
            val binary = ytdlpBinaryFile()
            if (backupFile.exists()) {
                binary.parentFile?.mkdirs()
                backupFile.copyTo(binary, overwrite = true)
            }
        }
    }

    private fun fetchReleaseInfo(http: OkHttpClient, apiUrl: String): Pair<String, String>? {
        return runCatching {
            val req = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "StreamSeal-Android/1.0")
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val obj = json.parseToJsonElement(body).jsonObject
                val tag = obj["tag_name"]?.jsonPrimitive?.content ?: return null
                val notes = obj["body"]?.jsonPrimitive?.content ?: ""
                tag to notes
            }
        }.getOrNull()
    }
}
