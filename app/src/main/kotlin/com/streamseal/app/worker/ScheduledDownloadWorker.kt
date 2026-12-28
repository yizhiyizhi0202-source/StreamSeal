package com.streamseal.app.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.streamseal.app.StreamSealApplication

class ScheduledDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? StreamSealApplication ?: return Result.failure()
        app.container.downloadQueueManager.triggerQueueProcessing()
        return Result.success()
    }
}
