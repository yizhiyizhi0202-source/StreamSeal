package com.streamseal.app.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.streamseal.app.di.AppContainer
import com.streamseal.core.common.CustomArgsValidator
import com.streamseal.core.common.ErrorDiagnosticsEngine
import com.streamseal.core.common.UrlSanitizer
import com.streamseal.core.model.AppSettings
import com.streamseal.core.model.AudioFormat
import com.streamseal.core.model.CookieSite
import com.streamseal.core.model.DiagnosisResult
import com.streamseal.core.model.DownloadMode
import com.streamseal.core.model.DownloadRequest
import com.streamseal.core.model.DownloadTask
import com.streamseal.core.model.EngineChannel
import com.streamseal.core.model.EngineInfo
import com.streamseal.core.model.MediaInfo
import com.streamseal.core.model.MediaItem
import com.streamseal.core.model.MediaSortOrder
import com.streamseal.core.model.QualityPreference
import com.streamseal.core.model.VideoContainer
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ParseUiState(
    val inputUrl: String = "",
    val isParsing: Boolean = false,
    val mediaInfo: MediaInfo? = null,
    val diagnosis: DiagnosisResult? = null
)

class MainViewModel(private val container: AppContainer) : ViewModel() {

    val settings: StateFlow<AppSettings> = container.settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val tasks: StateFlow<List<DownloadTask>> = container.downloadQueueManager.tasksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentCompleted: StateFlow<List<DownloadTask>> = container.downloadQueueManager.recentCompletedFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cookieSites: StateFlow<List<CookieSite>> = container.cookieVault.observeSites()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _parseState = MutableStateFlow(ParseUiState())
    val parseState: StateFlow<ParseUiState> = _parseState.asStateFlow()

    private val _engineInfo = MutableStateFlow(EngineInfo())
    val engineInfo: StateFlow<EngineInfo> = _engineInfo.asStateFlow()

    private val _isUpdatingEngine = MutableStateFlow(false)
    val isUpdatingEngine: StateFlow<Boolean> = _isUpdatingEngine.asStateFlow()

    private val _videoFiles = MutableStateFlow<List<MediaItem>>(emptyList())
    val videoFiles: StateFlow<List<MediaItem>> = _videoFiles.asStateFlow()

    private val _audioFiles = MutableStateFlow<List<MediaItem>>(emptyList())
    val audioFiles: StateFlow<List<MediaItem>> = _audioFiles.asStateFlow()

    private val _mediaSortOrder = MutableStateFlow(MediaSortOrder.DATE_DESC)
    val mediaSortOrder: StateFlow<MediaSortOrder> = _mediaSortOrder.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messages = _messages.asSharedFlow()

    private val _navigateToTab = MutableSharedFlow<Int>(extraBufferCapacity = 4)
    val navigateToTab = _navigateToTab.asSharedFlow()

    init {
        refreshEngineInfo()
        refreshMediaFiles()
    }

    fun updateInputUrl(text: String) {
        _parseState.value = _parseState.value.copy(inputUrl = text)
    }

    fun handleIncomingShareText(sharedText: String) {
        val extracted = UrlSanitizer.extractFirstUrl(sharedText) ?: sharedText.trim()
        _parseState.value = _parseState.value.copy(inputUrl = extracted, diagnosis = null)
        _navigateToTab.tryEmit(0)
        if (UrlSanitizer.isValidHttpUrl(extracted)) {
            parseCurrentUrl()
        }
    }

    fun clearParsedMedia() {
        _parseState.value = ParseUiState()
    }

    fun parseCurrentUrl(overrideUrl: String? = null) {
        val raw = overrideUrl ?: _parseState.value.inputUrl
        if (raw.isBlank()) {
            emitMessage("请先粘贴或输入视频链接。")
            return
        }
        viewModelScope.launch {
            _parseState.value = _parseState.value.copy(
                inputUrl = raw,
                isParsing = true,
                diagnosis = null
            )
            val currentSettings = settings.value
            val proxy = if (currentSettings.proxyEnabled) currentSettings.proxyUrl.ifBlank { null } else null
            val res = container.parserRegistry.parseUrl(raw, proxy)
            if (res.isSuccess) {
                _parseState.value = _parseState.value.copy(
                    isParsing = false,
                    mediaInfo = res.getOrThrow(),
                    diagnosis = null
                )
            } else {
                val err = res.exceptionOrNull()?.message ?: "解析失败"
                val diagnosis = ErrorDiagnosticsEngine.diagnose(err)
                _parseState.value = _parseState.value.copy(
                    isParsing = false,
                    mediaInfo = null,
                    diagnosis = diagnosis
                )
            }
        }
    }

    fun enqueueDownload(
        media: MediaInfo,
        mode: DownloadMode,
        qualityPreference: QualityPreference,
        targetHeight: Int?,
        formatId: String?,
        videoContainer: VideoContainer,
        audioFormat: AudioFormat,
        audioQualityKbps: Int,
        embedThumbnail: Boolean,
        embedMetadata: Boolean,
        downloadSubtitles: Boolean,
        playlistIndex: Int? = null,
        allowDuplicate: Boolean = false
    ) {
        viewModelScope.launch {
            val request = DownloadRequest(
                url = media.originalUrl,
                sanitizedUrl = media.sanitizedUrl,
                title = media.title,
                uploader = media.uploader,
                thumbnailUrl = media.thumbnailUrl,
                durationSeconds = media.durationSeconds,
                platform = media.platform,
                mode = mode,
                qualityPreference = qualityPreference,
                targetHeight = targetHeight,
                formatId = formatId,
                videoContainer = videoContainer,
                audioFormat = audioFormat,
                audioQualityKbps = audioQualityKbps,
                embedThumbnail = embedThumbnail,
                embedMetadata = embedMetadata,
                downloadSubtitles = downloadSubtitles,
                playlistIndex = playlistIndex
            )
            val result = container.downloadQueueManager.enqueue(request, allowDuplicate)
            emitMessage(result.messageZh)
            if (!result.isDuplicate) {
                _navigateToTab.tryEmit(1)
            }
        }
    }

    fun enqueuePlaylistSelection(
        media: MediaInfo,
        selectedIndices: List<Int>,
        mode: DownloadMode,
        qualityPreference: QualityPreference,
        videoContainer: VideoContainer,
        audioFormat: AudioFormat
    ) {
        viewModelScope.launch {
            var count = 0
            for (idx in selectedIndices) {
                val entry = media.playlistEntries.firstOrNull { it.index == idx } ?: continue
                val req = DownloadRequest(
                    url = entry.url,
                    sanitizedUrl = UrlSanitizer.sanitize(entry.url),
                    title = entry.title,
                    uploader = entry.uploader ?: media.uploader,
                    thumbnailUrl = entry.thumbnailUrl ?: media.thumbnailUrl,
                    durationSeconds = entry.durationSeconds,
                    platform = media.platform,
                    mode = mode,
                    qualityPreference = qualityPreference,
                    videoContainer = videoContainer,
                    audioFormat = audioFormat
                )
                container.downloadQueueManager.enqueue(req, allowDuplicate = false)
                count++
            }
            emitMessage("已将播放列表中的 $count 个条目加入下载队列。")
            _navigateToTab.tryEmit(1)
        }
    }

    fun enqueueBatchUrls(rawText: String, mode: DownloadMode) {
        val urls = UrlSanitizer.extractUrls(rawText)
        if (urls.isEmpty()) {
            emitMessage("未在输入中找到有效链接。")
            return
        }
        viewModelScope.launch {
            val s = settings.value
            for (u in urls) {
                val sanitized = UrlSanitizer.sanitize(u)
                val platform = UrlSanitizer.detectPlatform(sanitized)
                val req = DownloadRequest(
                    url = u,
                    sanitizedUrl = sanitized,
                    title = sanitized.substringAfterLast('/').ifBlank { platform.displayNameZh },
                    platform = platform,
                    mode = mode,
                    qualityPreference = s.defaultQualityPreference,
                    videoContainer = s.defaultVideoContainer,
                    audioFormat = s.defaultAudioFormat,
                    audioQualityKbps = s.defaultAudioQualityKbps,
                    embedThumbnail = s.embedThumbnail,
                    embedMetadata = s.embedMetadata
                )
                container.downloadQueueManager.enqueue(req, allowDuplicate = false)
            }
            emitMessage("已批量加入 ${urls.size} 个下载任务。")
            _navigateToTab.tryEmit(1)
        }
    }

    fun pauseTask(id: String) = viewModelScope.launch { container.downloadQueueManager.pauseTask(id) }
    fun resumeTask(id: String) = viewModelScope.launch { container.downloadQueueManager.resumeTask(id) }
    fun retryTask(id: String) = viewModelScope.launch { container.downloadQueueManager.retryTask(id) }
    fun cancelTask(id: String) = viewModelScope.launch { container.downloadQueueManager.cancelTask(id) }
    fun deleteTask(id: String) = viewModelScope.launch { container.downloadQueueManager.deleteTask(id) }
    fun clearFinishedTasks() = viewModelScope.launch {
        container.downloadQueueManager.clearFinished()
        emitMessage("已清理已完成/已取消/失败的任务记录。")
    }

    fun reparseFromTask(task: DownloadTask) {
        _navigateToTab.tryEmit(0)
        parseCurrentUrl(task.url)
    }

    // Engine update actions
    fun refreshEngineInfo() {
        viewModelScope.launch {
            val s = settings.first()
            _engineInfo.value = container.engineUpdateManager.getEngineInfo(s.engineChannel)
        }
    }

    fun checkEngineUpdates(channel: EngineChannel? = null) {
        viewModelScope.launch {
            val s = settings.value
            val targetChannel = channel ?: s.engineChannel
            val proxy = if (s.proxyEnabled) s.proxyUrl.ifBlank { null } else null
            _isUpdatingEngine.value = true
            val res = container.engineUpdateManager.checkLatestReleases(targetChannel, proxy)
            _isUpdatingEngine.value = false
            if (res.isSuccess) {
                _engineInfo.value = res.getOrThrow()
                val latest = if (targetChannel == EngineChannel.NIGHTLY) {
                    res.getOrThrow().latestNightlyVersion
                } else {
                    res.getOrThrow().latestStableVersion
                }
                emitMessage("检查完成，最新 ${targetChannel.displayNameZh}：${latest ?: "未知"}")
            } else {
                emitMessage("检查更新失败：${res.exceptionOrNull()?.message}")
            }
        }
    }

    fun updateEngine(channel: EngineChannel? = null) {
        viewModelScope.launch {
            val targetChannel = channel ?: settings.value.engineChannel
            _isUpdatingEngine.value = true
            val res = container.engineUpdateManager.updateEngine(targetChannel)
            _isUpdatingEngine.value = false
            if (res.isSuccess) {
                emitMessage(res.getOrThrow().messageZh)
                refreshEngineInfo()
            } else {
                emitMessage(res.exceptionOrNull()?.message ?: "引擎更新失败。")
            }
        }
    }

    fun rollbackEngine() {
        viewModelScope.launch {
            _isUpdatingEngine.value = true
            val res = container.engineUpdateManager.rollbackToPrevious()
            _isUpdatingEngine.value = false
            if (res.isSuccess) {
                emitMessage(res.getOrThrow().messageZh)
                refreshEngineInfo()
            } else {
                emitMessage(res.exceptionOrNull()?.message ?: "回退失败。")
            }
        }
    }

    // Cookies
    fun importCookiesContent(rawContent: String, displayNameHint: String? = null) {
        viewModelScope.launch {
            val res = container.cookieVault.importNetscapeCookies(rawContent, displayNameHint)
            if (res.isSuccess) {
                emitMessage("已加密导入 ${res.getOrThrow().size} 个站点的 Cookie。")
            } else {
                emitMessage("导入失败：${res.exceptionOrNull()?.message}")
            }
        }
    }

    fun deleteCookieSite(id: String) = viewModelScope.launch {
        container.cookieVault.deleteSite(id)
        emitMessage("已删除站点 Cookie。")
    }

    fun clearAllCookies() = viewModelScope.launch {
        container.cookieVault.clearAll()
        emitMessage("已清空所有本地 Cookie。")
    }

    // Settings
    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            container.settingsRepository.update(transform)
        }
    }

    fun validateCustomArgs(args: String): CustomArgsValidator.ValidationResult {
        return CustomArgsValidator.validate(args)
    }

    // Media file management
    fun refreshMediaFiles() {
        viewModelScope.launch {
            val customUri = settings.first().customDownloadTreeUri
            val videos = container.mediaFileManager.listMediaItems(isVideo = true, customTreeUriString = customUri)
            val audios = container.mediaFileManager.listMediaItems(isVideo = false, customTreeUriString = customUri)
            _videoFiles.value = sortItems(videos, _mediaSortOrder.value)
            _audioFiles.value = sortItems(audios, _mediaSortOrder.value)
        }
    }

    fun setSortOrder(order: MediaSortOrder) {
        _mediaSortOrder.value = order
        _videoFiles.value = sortItems(_videoFiles.value, order)
        _audioFiles.value = sortItems(_audioFiles.value, order)
    }

    fun renameMedia(item: MediaItem, newName: String) {
        viewModelScope.launch {
            val res = container.mediaFileManager.renameMedia(item, newName)
            emitMessage(if (res.isSuccess) "重命名成功。" else "重命名失败：${res.exceptionOrNull()?.message}")
            refreshMediaFiles()
        }
    }

    fun deleteMediaItems(items: List<MediaItem>) {
        viewModelScope.launch {
            var ok = 0
            for (item in items) {
                if (container.mediaFileManager.deleteMedia(item).isSuccess) ok++
            }
            emitMessage("已删除 $ok 个文件。")
            refreshMediaFiles()
        }
    }

    fun moveMediaToFolder(item: MediaItem, targetTreeUri: Uri) {
        viewModelScope.launch {
            val res = container.mediaFileManager.moveMediaToSafFolder(item, targetTreeUri)
            emitMessage(if (res.isSuccess) "文件已移动。" else "移动失败：${res.exceptionOrNull()?.message}")
            refreshMediaFiles()
        }
    }

    fun openWithSystemPlayer(item: MediaItem) = container.mediaFileManager.openWithSystemPlayer(item)
    fun shareMedia(items: List<MediaItem>) = container.mediaFileManager.shareMedia(items)

    fun emitMessage(msg: String) {
        _messages.tryEmit(msg)
    }

    private fun sortItems(items: List<MediaItem>, order: MediaSortOrder): List<MediaItem> = when (order) {
        MediaSortOrder.DATE_DESC -> items.sortedByDescending { it.dateAddedMillis }
        MediaSortOrder.DATE_ASC -> items.sortedBy { it.dateAddedMillis }
        MediaSortOrder.SIZE_DESC -> items.sortedByDescending { it.sizeBytes }
        MediaSortOrder.SIZE_ASC -> items.sortedBy { it.sizeBytes }
        MediaSortOrder.NAME_ASC -> items.sortedBy { it.displayName.lowercase() }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(container) as T
        }
    }
}
