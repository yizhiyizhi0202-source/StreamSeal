package com.streamseal.app.di

import android.content.Context
import com.streamseal.app.download.DownloadQueueManager
import com.streamseal.core.database.StreamSealDatabase
import com.streamseal.core.database.TaskRepository
import com.streamseal.core.engine.DirectMediaParser
import com.streamseal.core.engine.EngineUpdateManager
import com.streamseal.core.engine.ParserRegistry
import com.streamseal.core.engine.YtDlpEngine
import com.streamseal.core.engine.YtDlpParser
import com.streamseal.core.media.MediaFileManager
import com.streamseal.core.settings.CookieVault
import com.streamseal.core.settings.SettingsRepository

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database = StreamSealDatabase.getInstance(appContext)
    val taskRepository = TaskRepository(database.downloadTaskDao())
    val settingsRepository = SettingsRepository(appContext)
    val cookieVault = CookieVault(appContext, database.cookieSiteDao())

    val ytDlpEngine = YtDlpEngine(appContext, cookieVault)
    val parserRegistry = ParserRegistry(
        listOf(
            DirectMediaParser(),
            YtDlpParser(ytDlpEngine)
        )
    )
    val engineUpdateManager = EngineUpdateManager(appContext, ytDlpEngine)
    val mediaFileManager = MediaFileManager(appContext)

    val downloadQueueManager = DownloadQueueManager(
        context = appContext,
        taskRepository = taskRepository,
        settingsRepository = settingsRepository,
        ytDlpEngine = ytDlpEngine,
        mediaFileManager = mediaFileManager
    )
}
