package com.streamseal.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import com.streamseal.app.BuildConfig
import com.streamseal.app.ui.MainViewModel
import com.streamseal.core.model.AppLanguage
import com.streamseal.core.model.EngineChannel
import com.streamseal.core.model.ThemeMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val engineInfo by viewModel.engineInfo.collectAsState()
    val isUpdatingEngine by viewModel.isUpdatingEngine.collectAsState()
    val cookieSites by viewModel.cookieSites.collectAsState()

    var showChangelogDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showCustomArgsDialog by remember { mutableStateOf(false) }
    var proxyInput by remember(settings.proxyUrl) { mutableStateOf(settings.proxyUrl) }
    var templateInput by remember(settings.filenameTemplate) { mutableStateOf(settings.filenameTemplate) }

    val cookieFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { content ->
                viewModel.importCookiesContent(content)
            } ?: viewModel.emitMessage("无法读取所选 cookies.txt 文件。")
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val display = DocumentFile.fromTreeUri(context, uri)?.name ?: uri.lastPathSegment ?: "自定义目录"
            viewModel.updateSettings {
                it.copy(customDownloadTreeUri = uri.toString(), customDownloadDisplayPath = display)
            }
            viewModel.emitMessage("已设置自定义下载目录：$display")
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "设置",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
        }

        // 1. Download Settings
        item {
            SettingsGroupCard(title = "下载设置", icon = Icons.Rounded.Download) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("最大同时下载任务数", style = MaterialTheme.typography.bodyMedium)
                        Text("${settings.maxConcurrentDownloads}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(
                        value = settings.maxConcurrentDownloads.toFloat(),
                        onValueChange = { v -> viewModel.updateSettings { it.copy(maxConcurrentDownloads = v.toInt().coerceIn(1, 5)) } },
                        valueRange = 1f..5f,
                        steps = 3
                    )
                    ToggleRow("仅 Wi-Fi 下载", settings.wifiOnly) { checked ->
                        viewModel.updateSettings { it.copy(wifiOnly = checked) }
                    }
                    ToggleRow("允许使用移动网络下载", settings.allowCellular) { checked ->
                        viewModel.updateSettings { it.copy(allowCellular = checked) }
                    }
                    ToggleRow("重复任务检测", settings.duplicateDetection) { checked ->
                        viewModel.updateSettings { it.copy(duplicateDetection = checked) }
                    }
                    ToggleRow("下载完成后自动保存至媒体库", settings.autoSaveToMediaStore) { checked ->
                        viewModel.updateSettings { it.copy(autoSaveToMediaStore = checked) }
                    }
                }
            }
        }

        // 2. Engine Update Management
        item {
            SettingsGroupCard(title = "解析引擎管理 (yt-dlp)", icon = Icons.Rounded.SystemUpdate) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "当前版本：${engineInfo.currentVersion}  ·  FFmpeg：${if (engineInfo.ffmpegAvailable) "可用" else "未初始化"}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    if (!engineInfo.latestStableVersion.isNullOrBlank() || !engineInfo.latestNightlyVersion.isNullOrBlank()) {
                        Text(
                            text = "最新稳定版：${engineInfo.latestStableVersion ?: "—"}  ·  Nightly：${engineInfo.latestNightlyVersion ?: "—"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "更新来源：yt-dlp 官方 GitHub 仓库（更新前自动备份，失败自动恢复，不影响下载记录与设置）。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EngineChannel.entries.forEach { ch ->
                            FilterChip(
                                selected = settings.engineChannel == ch,
                                onClick = { viewModel.updateSettings { it.copy(engineChannel = ch) } },
                                label = { Text(ch.displayNameZh) }
                            )
                        }
                    }
                    ToggleRow("自动检查引擎更新", settings.autoCheckEngineUpdate) { checked ->
                        viewModel.updateSettings { it.copy(autoCheckEngineUpdate = checked) }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.checkEngineUpdates() },
                            enabled = !isUpdatingEngine
                        ) {
                            Text("检查更新")
                        }
                        Button(
                            onClick = { viewModel.updateEngine() },
                            enabled = !isUpdatingEngine
                        ) {
                            if (isUpdatingEngine) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            Text("立即更新")
                        }
                        if (!engineInfo.previousVersion.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = { viewModel.rollbackEngine() },
                                enabled = !isUpdatingEngine
                            ) {
                                Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("回退 (${engineInfo.previousVersion})")
                            }
                        }
                        if (!engineInfo.changelog.isNullOrBlank()) {
                            TextButton(onClick = { showChangelogDialog = true }) {
                                Text("更新日志")
                            }
                        }
                    }
                }
            }
        }

        // 3. Cookie Management
        item {
            SettingsGroupCard(title = "Cookie 管理（本地加密）", icon = Icons.Rounded.Cookie) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "使用 Android Keystore AES-256-GCM 加密存储，不会读取其他应用登录信息，日志自动脱敏。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { cookieFilePicker.launch(arrayOf("text/*", "*/*")) }) {
                            Text("导入 cookies.txt")
                        }
                        if (cookieSites.isNotEmpty()) {
                            OutlinedButton(onClick = { viewModel.clearAllCookies() }) {
                                Text("清空全部")
                            }
                        }
                    }
                    if (cookieSites.isEmpty()) {
                        Text(
                            text = "尚未导入任何站点 Cookie。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        cookieSites.forEach { site ->
                            val expired = site.isExpired()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = site.domain,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "${site.entryCount} 条记录 · ${if (expired) "已过期，请重新导入" else "已加密保存"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (expired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { viewModel.deleteCookieSite(site.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除")
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Storage Path
        item {
            SettingsGroupCard(title = "存储路径", icon = Icons.Rounded.FolderOpen) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (settings.customDownloadDisplayPath != null) {
                            "当前自定义目录：${settings.customDownloadDisplayPath}"
                        } else {
                            "当前默认目录：Movies/StreamSeal 与 Music/StreamSeal (MediaStore)"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { folderPicker.launch(null) }) {
                            Text("选择自定义目录")
                        }
                        if (settings.customDownloadTreeUri != null) {
                            OutlinedButton(onClick = {
                                viewModel.updateSettings {
                                    it.copy(customDownloadTreeUri = null, customDownloadDisplayPath = null)
                                }
                                viewModel.emitMessage("已恢复默认 MediaStore 保存目录。")
                            }) {
                                Text("恢复默认")
                            }
                        }
                    }
                }
            }
        }

        // 5. Network Proxy
        item {
            SettingsGroupCard(title = "网络设置", icon = Icons.Rounded.NetworkCheck) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ToggleRow("启用自定义代理", settings.proxyEnabled) { checked ->
                        viewModel.updateSettings { it.copy(proxyEnabled = checked) }
                    }
                    OutlinedTextField(
                        value = proxyInput,
                        onValueChange = { proxyInput = it },
                        label = { Text("代理地址 (HTTP / SOCKS5)") },
                        placeholder = { Text("例如 http://127.0.0.1:7890") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(onClick = {
                        viewModel.updateSettings { it.copy(proxyUrl = proxyInput.trim()) }
                        viewModel.emitMessage("代理地址已保存。")
                    }) {
                        Text("保存代理设置")
                    }
                }
            }
        }

        // 6. Appearance & Language
        item {
            SettingsGroupCard(title = "外观与语言", icon = Icons.Rounded.Palette) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ToggleRow("Material You 动态主题色", settings.dynamicColor) { checked ->
                        viewModel.updateSettings { it.copy(dynamicColor = checked) }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { viewModel.updateSettings { it.copy(themeMode = mode) } },
                                label = { Text(mode.displayNameZh) }
                            )
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = settings.language == lang,
                                onClick = { viewModel.updateSettings { it.copy(language = lang) } },
                                label = { Text(lang.label) }
                            )
                        }
                    }
                }
            }
        }

        // 7. Advanced Parameters
        item {
            SettingsGroupCard(title = "高级参数", icon = Icons.Rounded.Terminal) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = templateInput,
                        onValueChange = { templateInput = it },
                        label = { Text("文件命名模板") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            viewModel.updateSettings { it.copy(filenameTemplate = templateInput.trim().ifBlank { "%(title).120B [%(id)s].%(ext)s" }) }
                            viewModel.emitMessage("命名模板已保存。")
                        }) {
                            Text("保存模板")
                        }
                        OutlinedButton(onClick = { showCustomArgsDialog = true }) {
                            Text("自定义 yt-dlp 参数")
                        }
                    }
                    if (settings.customYtdlpArgs.isNotBlank()) {
                        Text(
                            text = "当前附加参数：${settings.customYtdlpArgs}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }

        // 8. About & Open Source Licenses
        item {
            SettingsGroupCard(title = "关于与开源许可证", icon = Icons.Rounded.Info) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "StreamSeal v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "无广告 · 无追踪 · 纯本地运行 · GPL-3.0 开源许可\n仅用于下载您有权保存的公开或已授权内容，不实现 DRM 破解或权限绕过。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(onClick = { showLicensesDialog = true }) {
                        Text("查看第三方依赖与许可证")
                    }
                }
            }
        }

        item { Spacer(Modifier.height(20.dp)) }
    }

    if (showChangelogDialog) {
        AlertDialog(
            onDismissRequest = { showChangelogDialog = false },
            title = { Text("yt-dlp 更新日志") },
            text = {
                Text(
                    text = engineInfo.changelog.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.verticalScroll(rememberScrollState())
                )
            },
            confirmButton = {
                TextButton(onClick = { showChangelogDialog = false }) { Text("关闭") }
            }
        )
    }

    if (showCustomArgsDialog) {
        var argsText by remember { mutableStateOf(settings.customYtdlpArgs) }
        val validation = remember(argsText) { viewModel.validateCustomArgs(argsText) }
        AlertDialog(
            onDismissRequest = { showCustomArgsDialog = false },
            title = { Text("自定义 yt-dlp 参数") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "仅限高级用户使用。出于安全考虑，已禁止 --exec、--update、--cookies-from-browser 等危险参数。",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = argsText,
                        onValueChange = { argsText = it },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                        isError = !validation.isValid,
                        supportingText = {
                            if (!validation.isValid) Text(validation.errorZh ?: "参数无效")
                        }
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = validation.isValid,
                    onClick = {
                        viewModel.updateSettings { it.copy(customYtdlpArgs = argsText.trim()) }
                        viewModel.emitMessage("自定义参数已保存。")
                        showCustomArgsDialog = false
                    }
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomArgsDialog = false }) { Text("取消") }
            }
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text("开源许可证声明") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("StreamSeal 遵循 GNU GPL v3.0 许可证开源，并致敬与使用以下成熟开源项目：", style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                    LicenseEntry("Seal (主要架构与交互参考)", "JunkFood02/Seal · GPL-3.0")
                    LicenseEntry("YTDLnis (辅助架构参考)", "deniscerri/ytdlnis · GPL-3.0")
                    LicenseEntry("youtubedl-android", "JunkFood02/youtubedl-android · GPL-3.0")
                    LicenseEntry("yt-dlp", "yt-dlp/yt-dlp · Unlicense")
                    LicenseEntry("FFmpeg", "FFmpeg/FFmpeg · LGPL-2.1+ / GPL-2.0+")
                    LicenseEntry("AndroidX / Jetpack Compose / Room / Media3 / WorkManager / DataStore", "Apache-2.0")
                    LicenseEntry("OkHttp", "Square, Inc. · Apache-2.0")
                    LicenseEntry("Coil", "Coil Contributors · Apache-2.0")
                    LicenseEntry("Kotlin Coroutines & Serialization", "JetBrains · Apache-2.0")
                }
            },
            confirmButton = {
                TextButton(onClick = { showLicensesDialog = false }) { Text("关闭") }
            }
        )
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    ElevatedCard(
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun LicenseEntry(name: String, license: String) {
    Column {
        Text(name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        Text(license, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
