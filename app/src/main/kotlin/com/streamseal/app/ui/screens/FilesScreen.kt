package com.streamseal.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.streamseal.app.ui.MainViewModel
import com.streamseal.core.common.FormatUtils
import com.streamseal.core.model.MediaItem
import com.streamseal.core.model.MediaSortOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@kotlin.OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilesScreen(viewModel: MainViewModel) {
    val videoFiles by viewModel.videoFiles.collectAsState()
    val audioFiles by viewModel.audioFiles.collectAsState()
    val sortOrder by viewModel.mediaSortOrder.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var showSortMenu by remember { mutableStateOf(false) }

    val selectedIds = remember { mutableStateListOf<String>() }
    var playingItem by remember { mutableStateOf<MediaItem?>(null) }
    var renamingItem by remember { mutableStateOf<MediaItem?>(null) }
    var infoItem by remember { mutableStateOf<MediaItem?>(null) }
    var movingItem by remember { mutableStateOf<MediaItem?>(null) }

    val moveFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        val item = movingItem
        movingItem = null
        if (uri != null && item != null) {
            viewModel.moveMediaToFolder(item, uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshMediaFiles()
    }

    val rawList = if (selectedTab == 0) videoFiles else audioFiles
    val filteredList = remember(rawList, searchQuery) {
        if (searchQuery.isBlank()) rawList
        else rawList.filter { it.displayName.contains(searchQuery, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(8.dp))

        if (selectedIds.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { selectedIds.clear() }) {
                        Icon(Icons.Rounded.Close, contentDescription = "退出多选")
                    }
                    Text(
                        text = "已选 ${selectedIds.size} 项",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        val items = rawList.filter { it.id in selectedIds }
                        viewModel.shareMedia(items)
                        selectedIds.clear()
                    }) {
                        Icon(Icons.Rounded.Share, contentDescription = "批量分享")
                    }
                    IconButton(onClick = {
                        val items = rawList.filter { it.id in selectedIds }
                        viewModel.deleteMediaItems(items)
                        selectedIds.clear()
                    }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "批量删除")
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "媒体文件",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Row {
                    IconButton(onClick = { viewModel.refreshMediaFiles() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "刷新")
                    }
                    IconButton(onClick = { showSortMenu = true }) {
                        Icon(Icons.Rounded.Sort, contentDescription = "排序")
                    }
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        MediaSortOrder.entries.forEach { order ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (order == sortOrder) "✓ ${order.displayNameZh}" else order.displayNameZh,
                                        fontWeight = if (order == sortOrder) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    viewModel.setSortOrder(order)
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            listOf("视频 (${videoFiles.size})", "音频 (${audioFiles.size})").forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = selectedTab == idx,
                    onClick = {
                        selectedTab = idx
                        selectedIds.clear()
                    },
                    shape = SegmentedButtonDefaults.itemShape(idx, 2)
                ) {
                    Text(label)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("搜索文件名…") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "清除")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp)
        )

        Spacer(Modifier.height(12.dp))

        if (filteredList.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 80.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (selectedTab == 0) "暂无已下载视频" else "暂无已下载音频",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "默认保存目录：${if (selectedTab == 0) "Movies/StreamSeal" else "Music/StreamSeal"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredList, key = { it.id }) { item ->
                    val isSelected = item.id in selectedIds
                    var menuOpen by remember { mutableStateOf(false) }

                    ElevatedCard(
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {
                                    if (selectedIds.isNotEmpty()) {
                                        if (isSelected) selectedIds.remove(item.id) else selectedIds.add(item.id)
                                    } else {
                                        playingItem = item
                                    }
                                },
                                onLongClick = {
                                    if (isSelected) selectedIds.remove(item.id) else selectedIds.add(item.id)
                                }
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (selectedIds.isNotEmpty()) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { checked ->
                                        if (checked) selectedIds.add(item.id) else selectedIds.remove(item.id)
                                    }
                                )
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = if (item.isVideo) Icons.Rounded.VideoFile else Icons.Rounded.AudioFile,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                val durationStr = if (item.durationMillis > 0) " · ${FormatUtils.formatDuration(item.durationMillis / 1000)}" else ""
                                Text(
                                    text = "${FormatUtils.formatBytes(item.sizeBytes)}$durationStr",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { playingItem = item }) {
                                Icon(Icons.Rounded.PlayCircle, contentDescription = "播放", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "更多")
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("内置播放") },
                                    leadingIcon = { Icon(Icons.Rounded.PlayCircle, contentDescription = null) },
                                    onClick = { menuOpen = false; playingItem = item }
                                )
                                DropdownMenuItem(
                                    text = { Text("系统播放器打开") },
                                    leadingIcon = { Icon(Icons.Rounded.OpenInNew, contentDescription = null) },
                                    onClick = { menuOpen = false; viewModel.openWithSystemPlayer(item) }
                                )
                                DropdownMenuItem(
                                    text = { Text("重命名") },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                    onClick = { menuOpen = false; renamingItem = item }
                                )
                                DropdownMenuItem(
                                    text = { Text("移动到其他目录") },
                                    leadingIcon = { Icon(Icons.Rounded.DriveFileMove, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        movingItem = item
                                        moveFolderLauncher.launch(null)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("分享") },
                                    leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                                    onClick = { menuOpen = false; viewModel.shareMedia(listOf(item)) }
                                )
                                DropdownMenuItem(
                                    text = { Text("文件详情") },
                                    leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                                    onClick = { menuOpen = false; infoItem = item }
                                )
                                DropdownMenuItem(
                                    text = { Text("删除") },
                                    leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                                    onClick = { menuOpen = false; viewModel.deleteMediaItems(listOf(item)) }
                                )
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }

    playingItem?.let { item ->
        InAppMediaPlayerDialog(
            item = item,
            onDismiss = { playingItem = null },
            onOpenExternal = {
                playingItem = null
                viewModel.openWithSystemPlayer(item)
            }
        )
    }

    renamingItem?.let { item ->
        var newName by remember(item.id) { mutableStateOf(item.displayName.substringBeforeLast('.')) }
        AlertDialog(
            onDismissRequest = { renamingItem = null },
            title = { Text("重命名文件") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (newName.isNotBlank()) viewModel.renameMedia(item, newName)
                    renamingItem = null
                }) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingItem = null }) { Text("取消") }
            }
        )
    }

    infoItem?.let { item ->
        val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
        AlertDialog(
            onDismissRequest = { infoItem = null },
            title = { Text("文件详情") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("名称：${item.displayName}", style = MaterialTheme.typography.bodySmall)
                    Text("类型：${item.mimeType}", style = MaterialTheme.typography.bodySmall)
                    Text("大小：${FormatUtils.formatBytes(item.sizeBytes)}", style = MaterialTheme.typography.bodySmall)
                    if (item.width > 0 && item.height > 0) {
                        Text("分辨率：${item.width} × ${item.height}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (item.durationMillis > 0) {
                        Text("时长：${FormatUtils.formatDuration(item.durationMillis / 1000)}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text("目录：${item.folderName}", style = MaterialTheme.typography.bodySmall)
                    Text("时间：${fmt.format(Date(item.dateAddedMillis))}", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { infoItem = null }) { Text("关闭") }
            }
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun InAppMediaPlayerDialog(
    item: MediaItem,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit
) {
    val context = LocalContext.current
    val player = remember(item.uriString) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(ExoMediaItem.fromUri(Uri.parse(item.uriString)))
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(player) {
        onDispose {
            player.release()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onOpenExternal) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = "系统播放器")
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭")
                    }
                }
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            this.player = player
                            useController = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(if (item.isVideo) 16f / 9f else 16f / 7f)
                        .clip(RoundedCornerShape(16.dp))
                )
            }
        }
    }
}
