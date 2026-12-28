package com.streamseal.app.download

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.streamseal.app.service.DownloadForegroundService
import com.streamseal.app.worker.ScheduledDownloadWorker
import com.streamseal.core.common.ErrorDiagnosticsEngine
import com.streamseal.core.common.FormatSelector
import com.streamseal.core.common.RetryPolicy
import com.streamseal.core.database.TaskRepository
import com.streamseal.core.engine.YtDlpEngine
import com.streamseal.core.media.MediaFileManager
import com.streamseal.core.model.AppSettings
import com.streamseal.core.model.DownloadMode
import com.streamseal.core.model.DownloadRequest
import com.streamseal.core.model.DownloadTask
import com.streamseal.core.model.TaskStatus
import com.streamseal.core.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class EnqueueResult(
    val task: DownloadTask?,
    val isDuplicate: Boolean = false,
    val messageZh: String
)

class DownloadQueueManager(
    private val context: Context,
    private val taskRepository: TaskRepository,
    private val settingsRepository: SettingsRepository,
    private val ytDlpEngine: YtDlpEngine,
    private val mediaFileManager: MediaFileManager
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val scheduleMutex = Mutex()
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val userPausedIds = ConcurrentHashMap.newKeySet<String>()
    private val userCanceledIds = ConcurrentHashMap.newKeySet<String>()

    private val _activeSummary = MutableStateFlow<String?>(null)
    val activeSummary: StateFlow<String?> = _activeSummary.asStateFlow()

    val tasksFlow = taskRepository.observeAllTasks()
    val recentCompletedFlow = taskRepository.observeRecentCompleted(8)

    suspend fun enqueue(request: DownloadRequest, allowDuplicate: Boolean = false): EnqueueResult {
        val settings = settingsRepository.settingsFlow.first()
        if (settings.duplicateDetection && !allowDuplicate) {
            val dup = taskRepository.findDuplicate(request.sanitizedUrl, request.mode)
            if (dup != null) {
                return EnqueueResult(
                    task = dup,
                    isDuplicate = true,
                    messageZh = "检测到重复任务：「${dup.title}」（${dup.status.displayNameZh}）。"
                )
            }
        }

        val taskId = UUID.randomUUID().toString()
        val effectiveRequest = request.copy(
            customArgs = request.customArgs.ifBlank { settings.customYtdlpArgs }
        )
        val task = DownloadTask(
            id = taskId,
            url = effectiveRequest.sanitizedUrl,
            title = effectiveRequest.title.ifBlank { effectiveRequest.sanitizedUrl },
            uploader = effectiveRequest.uploader,
            thumbnailUrl = effectiveRequest.thumbnailUrl,
            platform = effectiveRequest.platform,
            mode = effectiveRequest.mode,
            formatLabel = FormatSelector.buildFormatLabel(effectiveRequest),
            formatSelector = FormatSelector.buildFormatExpression(effectiveRequest),
            outputContainer = FormatSelector.resolveOutputContainer(effectiveRequest),
            status = TaskStatus.QUEUED,
            requestJson = json.encodeToString(effectiveRequest)
        )
        taskRepository.upsert(task)

        if (isNetworkAllowed(settings)) {
            triggerQueueProcessing()
            return EnqueueResult(task = task, messageZh = "已加入下载队列：${task.title}")
        } else {
            scheduleDeferredWorker(settings.wifiOnly)
            val reason = if (settings.wifiOnly) "当前设置了仅 Wi-Fi 下载，已等待 Wi-Fi 连接。" else "当前移动网络下载已关闭，等待网络可用。"
            return EnqueueResult(task = task, messageZh = reason)
        }
    }

    suspend fun pauseTask(taskId: String) {
        userPausedIds.add(taskId)
        ytDlpEngine.cancelProcess(taskId)
        activeJobs.remove(taskId)?.cancel()
        val task = taskRepository.getTask(taskId) ?: return
        taskRepository.upsert(
            task.copy(
                status = TaskStatus.PAUSED,
                speedBytesPerSec = 0L,
                etaSeconds = null,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
        triggerQueueProcessing()
    }

    suspend fun resumeTask(taskId: String) {
        userPausedIds.remove(taskId)
        userCanceledIds.remove(taskId)
        val task = taskRepository.getTask(taskId) ?: return
        taskRepository.upsert(
            task.copy(
                status = TaskStatus.QUEUED,
                errorCategory = null,
                errorMessageZh = null,
                speedBytesPerSec = 0L,
                etaSeconds = null,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
        triggerQueueProcessing()
    }

    suspend fun retryTask(taskId: String) {
        userPausedIds.remove(taskId)
        userCanceledIds.remove(taskId)
        val task = taskRepository.getTask(taskId) ?: return
        taskRepository.upsert(
            task.copy(
                status = TaskStatus.QUEUED,
                progress = 0f,
                speedBytesPerSec = 0L,
                etaSeconds = null,
                errorCategory = null,
                errorMessageZh = null,
                errorLogSanitized = null,
                retryCount = 0,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
        triggerQueueProcessing()
    }

    suspend fun cancelTask(taskId: String) {
        userCanceledIds.add(taskId)
        ytDlpEngine.cancelProcess(taskId)
        activeJobs.remove(taskId)?.cancel()
        val task = taskRepository.getTask(taskId) ?: return
        taskRepository.upsert(
            task.copy(
                status = TaskStatus.CANCELED,
                speedBytesPerSec = 0L,
                etaSeconds = null,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
        // Clean task staging directory
        File(mediaFileManager.getStagingDir(), taskId).deleteRecursively()
        triggerQueueProcessing()
    }

    suspend fun deleteTask(taskId: String) {
        if (activeJobs.containsKey(taskId)) {
            cancelTask(taskId)
        }
        File(mediaFileManager.getStagingDir(), taskId).deleteRecursively()
        taskRepository.delete(taskId)
    }

    suspend fun clearFinished() {
        taskRepository.clearFinished()
    }

    fun triggerQueueProcessing() {
        scope.launch {
            scheduleNextIfPossible()
        }
    }

    private suspend fun scheduleNextIfPossible(): Unit = scheduleMutex.withLock {
        val settings = settingsRepository.settingsFlow.first()
        if (!isNetworkAllowed(settings)) {
            val all = tasksFlow.first()
            if (all.any { it.status == TaskStatus.QUEUED }) {
                scheduleDeferredWorker(settings.wifiOnly)
            }
            return
        }

        val maxConcurrent = settings.maxConcurrentDownloads.coerceIn(1, 5)
        val availableSlots = maxConcurrent - activeJobs.size
        if (availableSlots <= 0) return

        val queued = tasksFlow.first()
            .filter { it.status == TaskStatus.QUEUED && !activeJobs.containsKey(it.id) }
            .sortedBy { it.createdAtMillis }
            .take(availableSlots)

        if (queued.isNotEmpty()) {
            startForegroundService()
        }

        for (task in queued) {
            userPausedIds.remove(task.id)
            userCanceledIds.remove(task.id)
            val job: Job = scope.launch {
                runDownloadTask(task.id, settings)
            }
            activeJobs[task.id] = job
            job.invokeOnCompletion {
                activeJobs.remove(task.id)
                updateSummary()
                scope.launch {
                    if (activeJobs.isNotEmpty()) {
                        scheduleNextIfPossible()
                    } else {
                        val remaining = tasksFlow.first().any { it.status == TaskStatus.QUEUED }
                        if (remaining) {
                            scheduleNextIfPossible()
                        } else {
                            stopForegroundService()
                        }
                    }
                }
            }
        }
        updateSummary()
    }

    private suspend fun runDownloadTask(taskId: String, settings: AppSettings) {
        val initial = taskRepository.getTask(taskId) ?: return
        val request = runCatching {
            json.decodeFromString<DownloadRequest>(initial.requestJson)
        }.getOrElse {
            DownloadRequest(
                url = initial.url,
                sanitizedUrl = initial.url,
                title = initial.title,
                uploader = initial.uploader,
                thumbnailUrl = initial.thumbnailUrl,
                platform = initial.platform,
                mode = initial.mode
            )
        }

        val taskDir = File(mediaFileManager.getStagingDir(), taskId).apply { mkdirs() }
        var lastDbUpdate = 0L

        taskRepository.upsert(
            initial.copy(
                status = TaskStatus.DOWNLOADING,
                updatedAtMillis = System.currentTimeMillis()
            )
        )

        val proxyUrl = if (settings.proxyEnabled) settings.proxyUrl.trim().ifBlank { null } else null

        val result = ytDlpEngine.download(
            processId = taskId,
            request = request,
            outputDir = taskDir,
            filenameTemplate = settings.filenameTemplate,
            proxyUrl = proxyUrl,
            onProgress = { progress ->
                val now = System.currentTimeMillis()
                if (now - lastDbUpdate > 350L || progress.isMerging || progress.progress >= 0.99f) {
                    lastDbUpdate = now
                    scope.launch {
                        if (userPausedIds.contains(taskId) || userCanceledIds.contains(taskId)) return@launch
                        val latest = taskRepository.getTask(taskId) ?: return@launch
                        val newStatus = if (progress.isMerging) TaskStatus.MERGING else TaskStatus.DOWNLOADING
                        taskRepository.upsert(
                            latest.copy(
                                status = newStatus,
                                progress = progress.progress,
                                downloadedBytes = if (progress.downloadedBytes > 0L) progress.downloadedBytes else latest.downloadedBytes,
                                totalBytes = if (progress.totalBytes > 0L) progress.totalBytes else latest.totalBytes,
                                speedBytesPerSec = progress.speedBytesPerSec,
                                etaSeconds = progress.etaSeconds,
                                updatedAtMillis = now
                            )
                        )
                        val percent = (progress.progress * 100).toInt()
                        _activeSummary.value = "${latest.title} · $percent%"
                        DownloadForegroundService.updateNotification(
                            context = context,
                            title = if (progress.isMerging) "正在合并音视频" else "正在下载 (${activeJobs.size})",
                            content = "${latest.title} · $percent%",
                            progress = percent,
                            indeterminate = progress.isMerging || percent <= 0
                        )
                    }
                }
            }
        )

        if (userPausedIds.contains(taskId) || userCanceledIds.contains(taskId)) {
            return
        }

        if (result.isSuccess) {
            val execResult = result.getOrThrow()
            val saved = mediaFileManager.saveToPublicStorage(
                sourceFile = execResult.outputFile,
                isVideo = request.mode == DownloadMode.VIDEO,
                customTreeUriString = settings.customDownloadTreeUri
            )
            taskDir.deleteRecursively()

            val current = taskRepository.getTask(taskId) ?: initial
            if (saved.isSuccess) {
                val savedInfo = saved.getOrThrow()
                val now = System.currentTimeMillis()
                taskRepository.upsert(
                    current.copy(
                        status = TaskStatus.COMPLETED,
                        progress = 1f,
                        speedBytesPerSec = 0L,
                        etaSeconds = 0L,
                        fileName = savedInfo.fileName,
                        contentUri = savedInfo.contentUri,
                        filePath = savedInfo.filePath,
                        fileSizeBytes = savedInfo.sizeBytes,
                        totalBytes = savedInfo.sizeBytes,
                        downloadedBytes = savedInfo.sizeBytes,
                        errorCategory = null,
                        errorMessageZh = null,
                        completedAtMillis = now,
                        updatedAtMillis = now
                    )
                )
                DownloadForegroundService.postCompletionNotification(
                    context = context,
                    taskId = taskId.hashCode(),
                    title = "下载完成",
                    content = savedInfo.fileName
                )
            } else {
                val errMsg = saved.exceptionOrNull()?.message ?: "保存文件失败"
                val diagnosis = ErrorDiagnosticsEngine.diagnose(errMsg)
                taskRepository.upsert(
                    current.copy(
                        status = TaskStatus.FAILED,
                        speedBytesPerSec = 0L,
                        etaSeconds = null,
                        errorCategory = diagnosis.category,
                        errorMessageZh = diagnosis.summaryZh,
                        errorLogSanitized = diagnosis.sanitizedLog,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
            }
        } else {
            val rawError = result.exceptionOrNull()?.message ?: "未知下载错误"
            val diagnosis = ErrorDiagnosticsEngine.diagnose(rawError)
            val current = taskRepository.getTask(taskId) ?: initial

            if (RetryPolicy.shouldRetry(current.retryCount, current.maxRetries, diagnosis.isRetryable)) {
                val nextRetry = current.retryCount + 1
                val delayMs = RetryPolicy.computeDelayMillis(nextRetry)
                taskRepository.upsert(
                    current.copy(
                        status = TaskStatus.QUEUED,
                        retryCount = nextRetry,
                        speedBytesPerSec = 0L,
                        etaSeconds = null,
                        errorCategory = diagnosis.category,
                        errorMessageZh = "网络波动，将在 ${delayMs / 1000} 秒后自动第 $nextRetry 次重试…",
                        errorLogSanitized = diagnosis.sanitizedLog,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
                delay(delayMs)
            } else {
                taskRepository.upsert(
                    current.copy(
                        status = TaskStatus.FAILED,
                        speedBytesPerSec = 0L,
                        etaSeconds = null,
                        errorCategory = diagnosis.category,
                        errorMessageZh = diagnosis.summaryZh,
                        errorLogSanitized = diagnosis.sanitizedLog,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
                DownloadForegroundService.postCompletionNotification(
                    context = context,
                    taskId = taskId.hashCode(),
                    title = "下载失败：${diagnosis.category.displayNameZh}",
                    content = current.title
                )
            }
        }
    }

    private fun updateSummary() {
        if (activeJobs.isEmpty()) {
            _activeSummary.value = null
        }
    }

    private fun isNetworkAllowed(settings: AppSettings): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (!hasInternet) return false
        val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        if (settings.wifiOnly && !isWifi) return false
        val isCellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        if (!settings.allowCellular && isCellular) return false
        return true
    }

    private fun scheduleDeferredWorker(wifiOnly: Boolean) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        val work = OneTimeWorkRequestBuilder<ScheduledDownloadWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "streamseal_deferred_downloads",
            ExistingWorkPolicy.REPLACE,
            work
        )
    }

    private fun startForegroundService() {
        runCatching {
            val intent = Intent(context, DownloadForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.startService(intent)
            }
        }
    }

    private fun stopForegroundService() {
        runCatching {
            context.stopService(Intent(context, DownloadForegroundService::class.java))
        }
    }
}
