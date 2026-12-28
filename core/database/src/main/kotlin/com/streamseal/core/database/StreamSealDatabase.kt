package com.streamseal.core.database

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import com.streamseal.core.model.CookieSite
import com.streamseal.core.model.DownloadMode
import com.streamseal.core.model.DownloadTask
import com.streamseal.core.model.ErrorCategory
import com.streamseal.core.model.PlatformType
import com.streamseal.core.model.TaskStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "download_tasks")
data class DownloadTaskEntity(
    @PrimaryKey val id: String,
    val url: String,
    val title: String,
    val uploader: String?,
    val thumbnailUrl: String?,
    val platform: String,
    val mode: String,
    val formatLabel: String,
    val formatSelector: String,
    val outputContainer: String,
    val status: String,
    val progress: Float,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
    val etaSeconds: Long?,
    val filePath: String?,
    val contentUri: String?,
    val fileName: String?,
    val fileSizeBytes: Long,
    val errorCategory: String?,
    val errorMessageZh: String?,
    val errorLogSanitized: String?,
    val retryCount: Int,
    val maxRetries: Int,
    val requestJson: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val completedAtMillis: Long?
)

@Entity(tableName = "cookie_sites")
data class CookieSiteEntity(
    @PrimaryKey val id: String,
    val domain: String,
    val displayName: String,
    val entryCount: Int,
    val expiresAtEpochSec: Long?,
    val updatedAtMillis: Long
)

fun DownloadTaskEntity.toModel(): DownloadTask = DownloadTask(
    id = id,
    url = url,
    title = title,
    uploader = uploader,
    thumbnailUrl = thumbnailUrl,
    platform = runCatching { PlatformType.valueOf(platform) }.getOrDefault(PlatformType.GENERIC),
    mode = runCatching { DownloadMode.valueOf(mode) }.getOrDefault(DownloadMode.VIDEO),
    formatLabel = formatLabel,
    formatSelector = formatSelector,
    outputContainer = outputContainer,
    status = runCatching { TaskStatus.valueOf(status) }.getOrDefault(TaskStatus.QUEUED),
    progress = progress,
    downloadedBytes = downloadedBytes,
    totalBytes = totalBytes,
    speedBytesPerSec = speedBytesPerSec,
    etaSeconds = etaSeconds,
    filePath = filePath,
    contentUri = contentUri,
    fileName = fileName,
    fileSizeBytes = fileSizeBytes,
    errorCategory = errorCategory?.let { runCatching { ErrorCategory.valueOf(it) }.getOrNull() },
    errorMessageZh = errorMessageZh,
    errorLogSanitized = errorLogSanitized,
    retryCount = retryCount,
    maxRetries = maxRetries,
    requestJson = requestJson,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    completedAtMillis = completedAtMillis
)

fun DownloadTask.toEntity(): DownloadTaskEntity = DownloadTaskEntity(
    id = id,
    url = url,
    title = title,
    uploader = uploader,
    thumbnailUrl = thumbnailUrl,
    platform = platform.name,
    mode = mode.name,
    formatLabel = formatLabel,
    formatSelector = formatSelector,
    outputContainer = outputContainer,
    status = status.name,
    progress = progress,
    downloadedBytes = downloadedBytes,
    totalBytes = totalBytes,
    speedBytesPerSec = speedBytesPerSec,
    etaSeconds = etaSeconds,
    filePath = filePath,
    contentUri = contentUri,
    fileName = fileName,
    fileSizeBytes = fileSizeBytes,
    errorCategory = errorCategory?.name,
    errorMessageZh = errorMessageZh,
    errorLogSanitized = errorLogSanitized,
    retryCount = retryCount,
    maxRetries = maxRetries,
    requestJson = requestJson,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    completedAtMillis = completedAtMillis
)

fun CookieSiteEntity.toModel(): CookieSite = CookieSite(
    id = id,
    domain = domain,
    displayName = displayName,
    entryCount = entryCount,
    expiresAtEpochSec = expiresAtEpochSec,
    updatedAtMillis = updatedAtMillis
)

fun CookieSite.toEntity(): CookieSiteEntity = CookieSiteEntity(
    id = id,
    domain = domain,
    displayName = displayName,
    entryCount = entryCount,
    expiresAtEpochSec = expiresAtEpochSec,
    updatedAtMillis = updatedAtMillis
)

@Dao
interface DownloadTaskDao {
    @Query("SELECT * FROM download_tasks ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM download_tasks WHERE status = 'COMPLETED' ORDER BY completedAtMillis DESC LIMIT :limit")
    fun observeRecentCompleted(limit: Int = 10): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM download_tasks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadTaskEntity?

    @Query("SELECT * FROM download_tasks WHERE url = :url AND mode = :mode AND status IN ('QUEUED','PARSING','DOWNLOADING','MERGING','COMPLETED') LIMIT 1")
    suspend fun findDuplicate(url: String, mode: String): DownloadTaskEntity?

    @Query("SELECT * FROM download_tasks WHERE status IN ('PARSING','DOWNLOADING','MERGING')")
    suspend fun getActiveTasks(): List<DownloadTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadTaskEntity)

    @Update
    suspend fun update(entity: DownloadTaskEntity)

    @Query("DELETE FROM download_tasks WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM download_tasks WHERE status IN ('COMPLETED','FAILED','CANCELED')")
    suspend fun clearFinished()

    @Query("UPDATE download_tasks SET status = 'PAUSED', speedBytesPerSec = 0, etaSeconds = NULL, updatedAtMillis = :now WHERE status IN ('PARSING','DOWNLOADING','MERGING')")
    suspend fun pauseInterruptedTasks(now: Long = System.currentTimeMillis())
}

@Dao
interface CookieSiteDao {
    @Query("SELECT * FROM cookie_sites ORDER BY domain ASC")
    fun observeAll(): Flow<List<CookieSiteEntity>>

    @Query("SELECT * FROM cookie_sites ORDER BY domain ASC")
    suspend fun getAll(): List<CookieSiteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CookieSiteEntity)

    @Query("DELETE FROM cookie_sites WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM cookie_sites")
    suspend fun clearAll()
}

@Database(
    entities = [DownloadTaskEntity::class, CookieSiteEntity::class],
    version = 1,
    exportSchema = false
)
abstract class StreamSealDatabase : RoomDatabase() {
    abstract fun downloadTaskDao(): DownloadTaskDao
    abstract fun cookieSiteDao(): CookieSiteDao

    companion object {
        @Volatile
        private var INSTANCE: StreamSealDatabase? = null

        fun getInstance(context: Context): StreamSealDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StreamSealDatabase::class.java,
                    "streamseal.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

class TaskRepository(private val dao: DownloadTaskDao) {
    fun observeAllTasks(): Flow<List<DownloadTask>> =
        dao.observeAll().map { list -> list.map { it.toModel() } }

    fun observeRecentCompleted(limit: Int = 8): Flow<List<DownloadTask>> =
        dao.observeRecentCompleted(limit).map { list -> list.map { it.toModel() } }

    suspend fun getTask(id: String): DownloadTask? = dao.getById(id)?.toModel()

    suspend fun findDuplicate(url: String, mode: DownloadMode): DownloadTask? =
        dao.findDuplicate(url, mode.name)?.toModel()

    suspend fun upsert(task: DownloadTask) = dao.upsert(task.toEntity())

    suspend fun delete(id: String) = dao.deleteById(id)

    suspend fun clearFinished() = dao.clearFinished()

    suspend fun pauseInterruptedOnStartup() = dao.pauseInterruptedTasks()
}
