package com.streamseal.core.media

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.streamseal.core.common.FormatUtils
import com.streamseal.core.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

data class SavedMediaResult(
    val contentUri: String,
    val fileName: String,
    val sizeBytes: Long,
    val filePath: String? = null
)

class MediaFileManager(private val context: Context) {

    fun getStagingDir(): File {
        return File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir, "staging").apply {
            mkdirs()
        }
    }

    suspend fun saveToPublicStorage(
        sourceFile: File,
        isVideo: Boolean,
        customTreeUriString: String?
    ): Result<SavedMediaResult> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = FormatUtils.sanitizeFileName(sourceFile.nameWithoutExtension) +
                ".${sourceFile.extension.ifBlank { if (isVideo) "mp4" else "m4a" }}"
            val mimeType = guessMimeType(sourceFile.extension, isVideo)

            // 1. If user chose a custom SAF folder, save directly there
            if (!customTreeUriString.isNullOrBlank()) {
                val treeUri = Uri.parse(customTreeUriString)
                val treeDoc = DocumentFile.fromTreeUri(context, treeUri)
                if (treeDoc != null && treeDoc.canWrite()) {
                    val target = treeDoc.createFile(mimeType, safeName)
                        ?: throw IllegalStateException("无法在所选 SAF 目录创建文件。")
                    context.contentResolver.openOutputStream(target.uri)?.use { out ->
                        FileInputStream(sourceFile).use { input -> input.copyTo(out) }
                    } ?: throw IllegalStateException("无法打开目标文件输出流。")
                    val size = sourceFile.length()
                    sourceFile.delete()
                    return@runCatching SavedMediaResult(
                        contentUri = target.uri.toString(),
                        fileName = target.name ?: safeName,
                        sizeBytes = size
                    )
                }
            }

            // 2. Save via MediaStore (Android 10+ Scoped Storage friendly, zero extra permissions)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val collection = if (isVideo) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                }
                val relativePath = if (isVideo) {
                    "${Environment.DIRECTORY_MOVIES}/StreamSeal"
                } else {
                    "${Environment.DIRECTORY_MUSIC}/StreamSeal"
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(collection, values)
                    ?: throw IllegalStateException("无法在 MediaStore 创建媒体记录。")
                try {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(sourceFile).use { input -> input.copyTo(out) }
                    } ?: throw IllegalStateException("无法写入 MediaStore 输出流。")

                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    context.contentResolver.update(uri, values, null, null)
                } catch (e: Throwable) {
                    context.contentResolver.delete(uri, null, null)
                    throw e
                }
                val size = sourceFile.length()
                sourceFile.delete()
                SavedMediaResult(
                    contentUri = uri.toString(),
                    fileName = safeName,
                    sizeBytes = size
                )
            } else {
                // Legacy Android 7–9 app-scoped external storage fallback
                val base = context.getExternalFilesDir(
                    if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_MUSIC
                ) ?: context.filesDir
                val targetDir = File(base, "StreamSeal").apply { mkdirs() }
                val targetFile = uniqueFile(targetDir, safeName)
                sourceFile.copyTo(targetFile, overwrite = true)
                sourceFile.delete()
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", targetFile)
                SavedMediaResult(
                    contentUri = uri.toString(),
                    fileName = targetFile.name,
                    sizeBytes = targetFile.length(),
                    filePath = targetFile.absolutePath
                )
            }
        }
    }

    suspend fun listMediaItems(isVideo: Boolean, customTreeUriString: String? = null): List<MediaItem> =
        withContext(Dispatchers.IO) {
            val items = mutableListOf<MediaItem>()

            // MediaStore items under StreamSeal folder
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val collection = if (isVideo) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                }
                val projection = arrayOf(
                    MediaStore.MediaColumns._ID,
                    MediaStore.MediaColumns.DISPLAY_NAME,
                    MediaStore.MediaColumns.MIME_TYPE,
                    MediaStore.MediaColumns.SIZE,
                    MediaStore.MediaColumns.DURATION,
                    MediaStore.MediaColumns.WIDTH,
                    MediaStore.MediaColumns.HEIGHT,
                    MediaStore.MediaColumns.DATE_ADDED,
                    MediaStore.MediaColumns.RELATIVE_PATH
                )
                val folderFilter = if (isVideo) "%StreamSeal%" else "%StreamSeal%"
                val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
                val sortOrder = "${MediaStore.MediaColumns.DATE_ADDED} DESC"

                runCatching {
                    context.contentResolver.query(collection, projection, selection, arrayOf(folderFilter), sortOrder)?.use { cursor ->
                        val idIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                        val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                        val mimeIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                        val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                        val durIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DURATION)
                        val wIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.WIDTH)
                        val hIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.HEIGHT)
                        val dateIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                        val relIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)

                        while (cursor.moveToNext()) {
                            val id = cursor.getLong(idIdx)
                            val uri = ContentUris.withAppendedId(collection, id)
                            items.add(
                                MediaItem(
                                    id = "ms_${if (isVideo) "v" else "a"}_$id",
                                    uriString = uri.toString(),
                                    displayName = cursor.getString(nameIdx) ?: "media",
                                    isVideo = isVideo,
                                    mimeType = cursor.getString(mimeIdx) ?: if (isVideo) "video/mp4" else "audio/mp4",
                                    sizeBytes = cursor.getLong(sizeIdx),
                                    durationMillis = cursor.getLong(durIdx),
                                    width = cursor.getInt(wIdx),
                                    height = cursor.getInt(hIdx),
                                    dateAddedMillis = cursor.getLong(dateIdx) * 1000L,
                                    folderName = cursor.getString(relIdx)?.trim('/') ?: "StreamSeal"
                                )
                            )
                        }
                    }
                }
            } else {
                val base = context.getExternalFilesDir(
                    if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_MUSIC
                ) ?: context.filesDir
                val targetDir = File(base, "StreamSeal")
                targetDir.listFiles()?.filter { it.isFile }?.forEach { file ->
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    items.add(
                        MediaItem(
                            id = "file_${file.absolutePath.hashCode()}",
                            uriString = uri.toString(),
                            filePath = file.absolutePath,
                            displayName = file.name,
                            isVideo = isVideo,
                            mimeType = guessMimeType(file.extension, isVideo),
                            sizeBytes = file.length(),
                            dateAddedMillis = file.lastModified(),
                            folderName = "StreamSeal"
                        )
                    )
                }
            }

            // Also inspect user custom SAF folder if configured
            if (!customTreeUriString.isNullOrBlank()) {
                runCatching {
                    val treeDoc = DocumentFile.fromTreeUri(context, Uri.parse(customTreeUriString))
                    treeDoc?.listFiles()?.filter { it.isFile }?.forEach { doc ->
                        val mime = doc.type.orEmpty()
                        val matches = if (isVideo) mime.startsWith("video/") else mime.startsWith("audio/")
                        if (matches) {
                            items.add(
                                MediaItem(
                                    id = "saf_${doc.uri.toString().hashCode()}",
                                    uriString = doc.uri.toString(),
                                    displayName = doc.name ?: "media",
                                    isVideo = isVideo,
                                    mimeType = mime.ifBlank { if (isVideo) "video/mp4" else "audio/mp4" },
                                    sizeBytes = doc.length(),
                                    dateAddedMillis = doc.lastModified(),
                                    folderName = treeDoc.name ?: "自定义目录"
                                )
                            )
                        }
                    }
                }
            }

            items.distinctBy { it.uriString }
        }

    suspend fun renameMedia(item: MediaItem, newBaseName: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val ext = item.displayName.substringAfterLast('.', "")
            val sanitized = FormatUtils.sanitizeFileName(newBaseName)
            val fullName = if (ext.isNotBlank() && !sanitized.endsWith(".$ext", ignoreCase = true)) {
                "$sanitized.$ext"
            } else {
                sanitized
            }
            val uri = Uri.parse(item.uriString)
            if (item.id.startsWith("saf_")) {
                val doc = DocumentFile.fromSingleUri(context, uri)
                    ?: throw IllegalStateException("找不到目标文件。")
                if (!doc.renameTo(fullName)) {
                    throw IllegalStateException("重命名失败，请检查文件权限。")
                }
            } else if (item.id.startsWith("ms_")) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fullName)
                }
                val rows = context.contentResolver.update(uri, values, null, null)
                if (rows <= 0) throw IllegalStateException("重命名失败，系统拒绝修改。")
            } else if (item.filePath != null) {
                val oldFile = File(item.filePath)
                val target = File(oldFile.parentFile, fullName)
                if (!oldFile.renameTo(target)) throw IllegalStateException("文件重命名失败。")
            }
        }
    }

    suspend fun deleteMedia(item: MediaItem): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(item.uriString)
            if (item.id.startsWith("saf_")) {
                DocumentFile.fromSingleUri(context, uri)?.delete()
                    ?: throw IllegalStateException("无法删除目标文件。")
            } else if (item.id.startsWith("ms_")) {
                val rows = context.contentResolver.delete(uri, null, null)
                if (rows <= 0) throw IllegalStateException("无法删除媒体记录。")
            } else if (item.filePath != null) {
                File(item.filePath).delete()
            }
            Unit
        }
    }

    suspend fun moveMediaToSafFolder(item: MediaItem, targetTreeUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val destTree = DocumentFile.fromTreeUri(context, targetTreeUri)
                ?: throw IllegalStateException("目标目录无效。")
            val newDoc = destTree.createFile(item.mimeType, item.displayName)
                ?: throw IllegalStateException("无法在目标目录创建文件。")
            val srcUri = Uri.parse(item.uriString)
            context.contentResolver.openInputStream(srcUri)?.use { input ->
                context.contentResolver.openOutputStream(newDoc.uri)?.use { out ->
                    input.copyTo(out)
                } ?: throw IllegalStateException("无法写入目标目录。")
            } ?: throw IllegalStateException("无法读取源文件。")
            deleteMedia(item).getOrThrow()
        }
    }

    fun openWithSystemPlayer(item: MediaItem) {
        val uri = Uri.parse(item.uriString)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, item.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(Intent.createChooser(intent, "选择播放器")) }
    }

    fun shareMedia(items: List<MediaItem>) {
        if (items.isEmpty()) return
        val intent = if (items.size == 1) {
            val item = items.first()
            Intent(Intent.ACTION_SEND).apply {
                type = item.mimeType
                putExtra(Intent.EXTRA_STREAM, Uri.parse(item.uriString))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            val uris = ArrayList(items.map { Uri.parse(it.uriString) })
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = if (items.all { it.isVideo }) "video/*" else if (items.all { !it.isVideo }) "audio/*" else "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        val chooser = Intent.createChooser(intent, "分享媒体文件").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }

    private fun uniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val base = name.substringBeforeLast('.')
        val ext = name.substringAfterLast('.', "")
        var idx = 1
        while (candidate.exists()) {
            val next = if (ext.isNotBlank()) "$base ($idx).$ext" else "$base ($idx)"
            candidate = File(dir, next)
            idx++
        }
        return candidate
    }

    private fun guessMimeType(ext: String, isVideo: Boolean): String {
        val fromMap = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.lowercase())
        if (!fromMap.isNullOrBlank()) return fromMap
        return if (isVideo) "video/mp4" else "audio/mp4"
    }
}
