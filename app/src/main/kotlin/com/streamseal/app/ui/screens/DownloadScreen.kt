package com.streamseal.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.streamseal.app.ui.MainViewModel
import com.streamseal.app.ui.components.DiagnosisBottomSheet
import com.streamseal.core.common.FormatUtils
import com.streamseal.core.common.UrlSanitizer
import com.streamseal.core.model.AudioFormat
import com.streamseal.core.model.DownloadMode
import com.streamseal.core.model.MediaInfo
import com.streamseal.core.model.QualityPreference
import com.streamseal.core.model.VideoContainer

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DownloadScreen(
    viewModel: MainViewModel,
    onCheckEngineUpdate: () -> Unit
) {
    val parseState by viewModel.parseState.collectAsState()
    val recentCompleted by viewModel.recentCompleted.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val engineInfo by viewModel.engineInfo.collectAsState()
    val clipboard = LocalClipboardManager.current

    var showBatchDialog by remember { mutableStateOf(false) }
    var showDiagnosisSheet by remember { mutableStateOf(false) }

    val detectedPlatform = remember(parseState.inputUrl) {
        if (parseState.inputUrl.isNotBlank() && UrlSanitizer.isValidHttpUrl(parseState.inputUrl)) {
            UrlSanitizer.detectPlatform(UrlSanitizer.sanitize(parseState.inputUrl))
        } else null
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "StreamSeal",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "原生本地视频与音频下载器",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                AssistChip(
                    onClick = onCheckEngineUpdate,
                    label = { Text("yt-dlp ${engineInfo.currentVersion}") }
                )
            }
        }

        // URL Input Card
        item {
            ElevatedCard(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = parseState.inputUrl,
                        onValueChange = { viewModel.updateInputUrl(it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("粘贴视频链接或分享文本") },
                        placeholder = { Text("支持 YouTube、Bilibili、X、TikTok、直链 MP4/M3U8…") },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(16.dp),
                        trailingIcon = {
                            if (parseState.inputUrl.isNotEmpty()) {
                                IconButton(onClick = { viewModel.clearParsedMedia() }) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "清除")
                                }
                            }
                        }
                    )

                    if (detectedPlatform != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "已识别：${detectedPlatform.displayNameZh}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = "自动清理追踪参数",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val text = clipboard.getText()?.text.orEmpty()
                                if (text.isNotBlank()) {
                                    viewModel.updateInputUrl(text)
                                } else {
                                    viewModel.emitMessage("剪贴板为空。")
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("粘贴")
                        }

                        OutlinedButton(
                            onClick = { showBatchDialog = true },
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("批量")
                        }

                        Button(
                            onClick = { viewModel.parseCurrentUrl() },
                            enabled = !parseState.isParsing,
                            modifier = Modifier.weight(1.2f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            if (parseState.isParsing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("解析中…")
                            } else {
                                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("解析")
                            }
                        }
                    }
                }
            }
        }

        // Parse Error Summary Card
        parseState.diagnosis?.let { diagnosis ->
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = diagnosis.titleZh,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Text(
                            text = diagnosis.summaryZh,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { showDiagnosisSheet = true }) {
                                Text("查看智能诊断")
                            }
                            OutlinedButton(onClick = { viewModel.parseCurrentUrl() }) {
                                Text("重新解析")
                            }
                        }
                    }
                }
            }
        }

        // Parsed Media Configuration Card
        parseState.mediaInfo?.let { media ->
            item {
                ParsedMediaCard(
                    media = media,
                    defaultMode = settings.defaultDownloadMode,
                    defaultQuality = settings.defaultQualityPreference,
                    defaultVideoContainer = settings.defaultVideoContainer,
                    defaultAudioFormat = settings.defaultAudioFormat,
                    defaultAudioKbps = settings.defaultAudioQualityKbps,
                    defaultEmbedThumb = settings.embedThumbnail,
                    defaultEmbedMeta = settings.embedMetadata,
                    defaultSubtitles = settings.downloadSubtitles,
                    onDownload = { mode, pref, height, formatId, container, audioFmt, kbps, thumb, meta, subs ->
                        viewModel.enqueueDownload(
                            media = media,
                            mode = mode,
                            qualityPreference = pref,
                            targetHeight = height,
                            formatId = formatId,
                            videoContainer = container,
                            audioFormat = audioFmt,
                            audioQualityKbps = kbps,
                            embedThumbnail = thumb,
                            embedMetadata = meta,
                            downloadSubtitles = subs
                        )
                    },
                    onDownloadPlaylist = { indices, mode, pref, container, audioFmt ->
                        viewModel.enqueuePlaylistSelection(
                            media = media,
                            selectedIndices = indices,
                            mode = mode,
                            qualityPreference = pref,
                            videoContainer = container,
                            audioFormat = audioFmt
                        )
                    }
                )
            }
        }

        // Recent Completed Downloads
        if (recentCompleted.isNotEmpty()) {
            item {
                Text(
                    text = "最近下载",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            items(recentCompleted, key = { it.id }) { task ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (task.mode == DownloadMode.VIDEO) Icons.Rounded.VideoFile else Icons.Rounded.AudioFile,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${task.platform.displayNameZh} · ${FormatUtils.formatBytes(task.fileSizeBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showBatchDialog) {
        BatchDownloadDialog(
            onDismiss = { showBatchDialog = false },
            onConfirm = { text, mode ->
                showBatchDialog = false
                viewModel.enqueueBatchUrls(text, mode)
            }
        )
    }

    if (showDiagnosisSheet && parseState.diagnosis != null) {
        DiagnosisBottomSheet(
            diagnosis = parseState.diagnosis!!,
            onDismiss = { showDiagnosisSheet = false },
            onReparse = { viewModel.parseCurrentUrl() },
            onCheckEngineUpdate = onCheckEngineUpdate,
            onCopiedLog = { viewModel.emitMessage("已复制脱敏错误日志。") }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ParsedMediaCard(
    media: MediaInfo,
    defaultMode: DownloadMode,
    defaultQuality: QualityPreference,
    defaultVideoContainer: VideoContainer,
    defaultAudioFormat: AudioFormat,
    defaultAudioKbps: Int,
    defaultEmbedThumb: Boolean,
    defaultEmbedMeta: Boolean,
    defaultSubtitles: Boolean,
    onDownload: (DownloadMode, QualityPreference, Int?, String?, VideoContainer, AudioFormat, Int, Boolean, Boolean, Boolean) -> Unit,
    onDownloadPlaylist: (List<Int>, DownloadMode, QualityPreference, VideoContainer, AudioFormat) -> Unit
) {
    var mode by remember(media.id) { mutableStateOf(defaultMode) }
    var qualityPref by remember(media.id) { mutableStateOf(defaultQuality) }
    var selectedHeight by remember(media.id) { mutableStateOf<Int?>(null) }
    var videoContainer by remember(media.id) { mutableStateOf(defaultVideoContainer) }
    var audioFormat by remember(media.id) { mutableStateOf(defaultAudioFormat) }
    var audioKbps by remember(media.id) { mutableIntStateOf(defaultAudioKbps) }
    var embedThumb by remember(media.id) { mutableStateOf(defaultEmbedThumb) }
    var embedMeta by remember(media.id) { mutableStateOf(defaultEmbedMeta) }
    var downloadSubs by remember(media.id) { mutableStateOf(defaultSubtitles) }

    val selectedPlaylistIndices = remember(media.id) {
        mutableStateListOf<Int>().apply {
            if (media.isPlaylist) addAll(media.playlistEntries.map { it.index })
        }
    }

    val presetHeights = remember(media.availableHeights) {
        val standard = listOf(4320, 2160, 1440, 1080, 720, 480, 360)
        if (media.availableHeights.isNotEmpty()) {
            media.availableHeights.filter { it >= 360 }.ifEmpty { media.availableHeights }
        } else {
            standard
        }
    }

    ElevatedCard(
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!media.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = media.thumbnailUrl,
                    contentDescription = media.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(16.dp))
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = media.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = media.platform.displayNameZh,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (!media.uploader.isNullOrBlank()) {
                        Text(
                            text = "· ${media.uploader}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val dur = media.durationSeconds
                    if (dur != null && dur > 0) {
                        Text(
                            text = "· ${FormatUtils.formatDuration(dur)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Video / Audio Mode Switch
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                DownloadMode.entries.forEachIndexed { idx, item ->
                    SegmentedButton(
                        selected = mode == item,
                        onClick = { mode = item },
                        shape = SegmentedButtonDefaults.itemShape(idx, DownloadMode.entries.size)
                    ) {
                        Text(item.displayNameZh)
                    }
                }
            }

            AnimatedVisibility(visible = mode == DownloadMode.VIDEO) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("画质策略", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(
                            QualityPreference.BEST_QUALITY,
                            QualityPreference.COMPATIBILITY,
                            QualityPreference.SMALLEST_SIZE,
                            QualityPreference.ORIGINAL
                        ).forEach { pref ->
                            FilterChip(
                                selected = qualityPref == pref && selectedHeight == null,
                                onClick = {
                                    qualityPref = pref
                                    selectedHeight = null
                                },
                                label = { Text(pref.displayNameZh) }
                            )
                        }
                    }

                    Text("分辨率上限（不会放大伪造画质）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(
                            selected = selectedHeight == null,
                            onClick = { selectedHeight = null },
                            label = { Text("原始最高") }
                        )
                        presetHeights.forEach { h ->
                            FilterChip(
                                selected = selectedHeight == h,
                                onClick = {
                                    selectedHeight = h
                                    qualityPref = QualityPreference.BEST_QUALITY
                                },
                                label = { Text("${h}P") }
                            )
                        }
                    }

                    Text("视频容器", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VideoContainer.entries.forEach { c ->
                            FilterChip(
                                selected = videoContainer == c,
                                onClick = { videoContainer = c },
                                label = { Text(c.label) }
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = mode == DownloadMode.AUDIO) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("音频格式", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        AudioFormat.entries.forEach { af ->
                            FilterChip(
                                selected = audioFormat == af,
                                onClick = { audioFormat = af },
                                label = { Text(af.name) }
                            )
                        }
                    }
                    if (audioFormat.lossyWarning) {
                        Text(
                            text = "提示：将有损音频转为 FLAC/WAV 不会带来真正的无损音质提升。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    if (audioFormat in listOf(AudioFormat.MP3, AudioFormat.M4A, AudioFormat.AAC, AudioFormat.OPUS)) {
                        Text("目标音质", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(96, 128, 192, 256, 320).forEach { kbps ->
                                FilterChip(
                                    selected = audioKbps == kbps,
                                    onClick = { audioKbps = kbps },
                                    label = { Text("${kbps} kbps") }
                                )
                            }
                        }
                    }
                }
            }

            // Metadata / Thumbnail / Subtitles toggles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("嵌入标题/作者元数据", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = embedMeta, onCheckedChange = { embedMeta = it })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("嵌入封面缩略图", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = embedThumb, onCheckedChange = { embedThumb = it })
            }
            if (mode == DownloadMode.VIDEO) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("下载字幕（中/英优先）", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = downloadSubs, onCheckedChange = { downloadSubs = it })
                }
            }

            // Playlist Entries Selection
            if (media.isPlaylist) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "播放列表 (${selectedPlaylistIndices.size}/${media.playlistEntries.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            TextButton(onClick = {
                                if (selectedPlaylistIndices.size == media.playlistEntries.size) {
                                    selectedPlaylistIndices.clear()
                                } else {
                                    selectedPlaylistIndices.clear()
                                    selectedPlaylistIndices.addAll(media.playlistEntries.map { it.index })
                                }
                            }) {
                                Text(if (selectedPlaylistIndices.size == media.playlistEntries.size) "全不选" else "全选")
                            }
                        }
                        media.playlistEntries.take(20).forEach { entry ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Checkbox(
                                    checked = entry.index in selectedPlaylistIndices,
                                    onCheckedChange = { checked ->
                                        if (checked) selectedPlaylistIndices.add(entry.index)
                                        else selectedPlaylistIndices.remove(entry.index)
                                    }
                                )
                                Text(
                                    text = "${entry.index}. ${entry.title}",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    if (media.isPlaylist) {
                        if (selectedPlaylistIndices.isNotEmpty()) {
                            onDownloadPlaylist(selectedPlaylistIndices.toList(), mode, qualityPref, videoContainer, audioFormat)
                        }
                    } else {
                        onDownload(
                            mode,
                            qualityPref,
                            selectedHeight,
                            null,
                            videoContainer,
                            audioFormat,
                            audioKbps,
                            embedThumb,
                            embedMeta,
                            downloadSubs
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (media.isPlaylist) "下载选中项目 (${selectedPlaylistIndices.size})" else "开始下载",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun BatchDownloadDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, DownloadMode) -> Unit
) {
    var text by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(DownloadMode.VIDEO) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("批量链接下载") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "每行粘贴一个链接，或直接粘贴包含多个链接的文本：",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    minLines = 5,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("https://...\nhttps://...") }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == DownloadMode.VIDEO,
                        onClick = { mode = DownloadMode.VIDEO },
                        label = { Text("视频") }
                    )
                    FilterChip(
                        selected = mode == DownloadMode.AUDIO,
                        onClick = { mode = DownloadMode.AUDIO },
                        label = { Text("仅音频") }
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(text, mode) }) {
                Text("加入队列")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
