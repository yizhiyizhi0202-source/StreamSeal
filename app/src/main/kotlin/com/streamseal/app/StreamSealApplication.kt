package com.streamseal.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.streamseal.app.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class StreamSealApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        createNotificationChannels()

        appScope.launch {
            // Mark any previously active tasks interrupted by process kill as PAUSED
            container.taskRepository.pauseInterruptedOnStartup()
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            val progressChannel = NotificationChannel(
                CHANNEL_DOWNLOAD_PROGRESS,
                "下载进度",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "显示后台视频/音频下载进度"
                setShowBadge(false)
            }
            val completeChannel = NotificationChannel(
                CHANNEL_DOWNLOAD_COMPLETE,
                "下载完成与异常提醒",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "下载完成或失败时发送提醒"
            }
            manager.createNotificationChannel(progressChannel)
            manager.createNotificationChannel(completeChannel)
        }
    }

    companion object {
        const val CHANNEL_DOWNLOAD_PROGRESS = "streamseal_download_progress"
        const val CHANNEL_DOWNLOAD_COMPLETE = "streamseal_download_complete"
    }
}
