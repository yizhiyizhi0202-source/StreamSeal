package com.streamseal.core.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.streamseal.core.model.AppLanguage
import com.streamseal.core.model.AppSettings
import com.streamseal.core.model.AudioFormat
import com.streamseal.core.model.DownloadMode
import com.streamseal.core.model.EngineChannel
import com.streamseal.core.model.QualityPreference
import com.streamseal.core.model.ThemeMode
import com.streamseal.core.model.VideoContainer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "streamseal_settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val MAX_CONCURRENT = intPreferencesKey("max_concurrent_downloads")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val ALLOW_CELLULAR = booleanPreferencesKey("allow_cellular")
        val DUPLICATE_DETECTION = booleanPreferencesKey("duplicate_detection")
        val AUTO_SAVE = booleanPreferencesKey("auto_save_media_store")
        val DEFAULT_MODE = stringPreferencesKey("default_download_mode")
        val DEFAULT_QUALITY = stringPreferencesKey("default_quality_preference")
        val DEFAULT_VIDEO_CONTAINER = stringPreferencesKey("default_video_container")
        val DEFAULT_AUDIO_FORMAT = stringPreferencesKey("default_audio_format")
        val DEFAULT_AUDIO_KBPS = intPreferencesKey("default_audio_kbps")
        val EMBED_THUMBNAIL = booleanPreferencesKey("embed_thumbnail")
        val EMBED_METADATA = booleanPreferencesKey("embed_metadata")
        val DOWNLOAD_SUBTITLES = booleanPreferencesKey("download_subtitles")
        val AUTO_CHECK_ENGINE = booleanPreferencesKey("auto_check_engine_update")
        val ENGINE_CHANNEL = stringPreferencesKey("engine_channel")
        val PROXY_ENABLED = booleanPreferencesKey("proxy_enabled")
        val PROXY_URL = stringPreferencesKey("proxy_url")
        val CUSTOM_TREE_URI = stringPreferencesKey("custom_download_tree_uri")
        val CUSTOM_DISPLAY_PATH = stringPreferencesKey("custom_download_display_path")
        val FILENAME_TEMPLATE = stringPreferencesKey("filename_template")
        val CUSTOM_YTDLP_ARGS = stringPreferencesKey("custom_ytdlp_args")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val LANGUAGE = stringPreferencesKey("language")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            maxConcurrentDownloads = (prefs[Keys.MAX_CONCURRENT] ?: 2).coerceIn(1, 5),
            wifiOnly = prefs[Keys.WIFI_ONLY] ?: false,
            allowCellular = prefs[Keys.ALLOW_CELLULAR] ?: true,
            duplicateDetection = prefs[Keys.DUPLICATE_DETECTION] ?: true,
            autoSaveToMediaStore = prefs[Keys.AUTO_SAVE] ?: true,
            defaultDownloadMode = prefs[Keys.DEFAULT_MODE]?.let { runCatching { DownloadMode.valueOf(it) }.getOrNull() } ?: DownloadMode.VIDEO,
            defaultQualityPreference = prefs[Keys.DEFAULT_QUALITY]?.let { runCatching { QualityPreference.valueOf(it) }.getOrNull() } ?: QualityPreference.BEST_QUALITY,
            defaultVideoContainer = prefs[Keys.DEFAULT_VIDEO_CONTAINER]?.let { runCatching { VideoContainer.valueOf(it) }.getOrNull() } ?: VideoContainer.MP4,
            defaultAudioFormat = prefs[Keys.DEFAULT_AUDIO_FORMAT]?.let { runCatching { AudioFormat.valueOf(it) }.getOrNull() } ?: AudioFormat.M4A,
            defaultAudioQualityKbps = prefs[Keys.DEFAULT_AUDIO_KBPS] ?: 192,
            embedThumbnail = prefs[Keys.EMBED_THUMBNAIL] ?: true,
            embedMetadata = prefs[Keys.EMBED_METADATA] ?: true,
            downloadSubtitles = prefs[Keys.DOWNLOAD_SUBTITLES] ?: false,
            autoCheckEngineUpdate = prefs[Keys.AUTO_CHECK_ENGINE] ?: true,
            engineChannel = prefs[Keys.ENGINE_CHANNEL]?.let { runCatching { EngineChannel.valueOf(it) }.getOrNull() } ?: EngineChannel.STABLE,
            proxyEnabled = prefs[Keys.PROXY_ENABLED] ?: false,
            proxyUrl = prefs[Keys.PROXY_URL] ?: "",
            customDownloadTreeUri = prefs[Keys.CUSTOM_TREE_URI],
            customDownloadDisplayPath = prefs[Keys.CUSTOM_DISPLAY_PATH],
            filenameTemplate = prefs[Keys.FILENAME_TEMPLATE] ?: "%(title).120B [%(id)s].%(ext)s",
            customYtdlpArgs = prefs[Keys.CUSTOM_YTDLP_ARGS] ?: "",
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            language = prefs[Keys.LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() } ?: AppLanguage.ZH
        )
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val current = AppSettings(
                maxConcurrentDownloads = (prefs[Keys.MAX_CONCURRENT] ?: 2).coerceIn(1, 5),
                wifiOnly = prefs[Keys.WIFI_ONLY] ?: false,
                allowCellular = prefs[Keys.ALLOW_CELLULAR] ?: true,
                duplicateDetection = prefs[Keys.DUPLICATE_DETECTION] ?: true,
                autoSaveToMediaStore = prefs[Keys.AUTO_SAVE] ?: true,
                defaultDownloadMode = prefs[Keys.DEFAULT_MODE]?.let { runCatching { DownloadMode.valueOf(it) }.getOrNull() } ?: DownloadMode.VIDEO,
                defaultQualityPreference = prefs[Keys.DEFAULT_QUALITY]?.let { runCatching { QualityPreference.valueOf(it) }.getOrNull() } ?: QualityPreference.BEST_QUALITY,
                defaultVideoContainer = prefs[Keys.DEFAULT_VIDEO_CONTAINER]?.let { runCatching { VideoContainer.valueOf(it) }.getOrNull() } ?: VideoContainer.MP4,
                defaultAudioFormat = prefs[Keys.DEFAULT_AUDIO_FORMAT]?.let { runCatching { AudioFormat.valueOf(it) }.getOrNull() } ?: AudioFormat.M4A,
                defaultAudioQualityKbps = prefs[Keys.DEFAULT_AUDIO_KBPS] ?: 192,
                embedThumbnail = prefs[Keys.EMBED_THUMBNAIL] ?: true,
                embedMetadata = prefs[Keys.EMBED_METADATA] ?: true,
                downloadSubtitles = prefs[Keys.DOWNLOAD_SUBTITLES] ?: false,
                autoCheckEngineUpdate = prefs[Keys.AUTO_CHECK_ENGINE] ?: true,
                engineChannel = prefs[Keys.ENGINE_CHANNEL]?.let { runCatching { EngineChannel.valueOf(it) }.getOrNull() } ?: EngineChannel.STABLE,
                proxyEnabled = prefs[Keys.PROXY_ENABLED] ?: false,
                proxyUrl = prefs[Keys.PROXY_URL] ?: "",
                customDownloadTreeUri = prefs[Keys.CUSTOM_TREE_URI],
                customDownloadDisplayPath = prefs[Keys.CUSTOM_DISPLAY_PATH],
                filenameTemplate = prefs[Keys.FILENAME_TEMPLATE] ?: "%(title).120B [%(id)s].%(ext)s",
                customYtdlpArgs = prefs[Keys.CUSTOM_YTDLP_ARGS] ?: "",
                themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
                dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
                language = prefs[Keys.LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() } ?: AppLanguage.ZH
            )
            val updated = transform(current)
            prefs[Keys.MAX_CONCURRENT] = updated.maxConcurrentDownloads.coerceIn(1, 5)
            prefs[Keys.WIFI_ONLY] = updated.wifiOnly
            prefs[Keys.ALLOW_CELLULAR] = updated.allowCellular
            prefs[Keys.DUPLICATE_DETECTION] = updated.duplicateDetection
            prefs[Keys.AUTO_SAVE] = updated.autoSaveToMediaStore
            prefs[Keys.DEFAULT_MODE] = updated.defaultDownloadMode.name
            prefs[Keys.DEFAULT_QUALITY] = updated.defaultQualityPreference.name
            prefs[Keys.DEFAULT_VIDEO_CONTAINER] = updated.defaultVideoContainer.name
            prefs[Keys.DEFAULT_AUDIO_FORMAT] = updated.defaultAudioFormat.name
            prefs[Keys.DEFAULT_AUDIO_KBPS] = updated.defaultAudioQualityKbps
            prefs[Keys.EMBED_THUMBNAIL] = updated.embedThumbnail
            prefs[Keys.EMBED_METADATA] = updated.embedMetadata
            prefs[Keys.DOWNLOAD_SUBTITLES] = updated.downloadSubtitles
            prefs[Keys.AUTO_CHECK_ENGINE] = updated.autoCheckEngineUpdate
            prefs[Keys.ENGINE_CHANNEL] = updated.engineChannel.name
            prefs[Keys.PROXY_ENABLED] = updated.proxyEnabled
            prefs[Keys.PROXY_URL] = updated.proxyUrl
            if (updated.customDownloadTreeUri != null) {
                prefs[Keys.CUSTOM_TREE_URI] = updated.customDownloadTreeUri!!
            } else {
                prefs.remove(Keys.CUSTOM_TREE_URI)
            }
            if (updated.customDownloadDisplayPath != null) {
                prefs[Keys.CUSTOM_DISPLAY_PATH] = updated.customDownloadDisplayPath!!
            } else {
                prefs.remove(Keys.CUSTOM_DISPLAY_PATH)
            }
            prefs[Keys.FILENAME_TEMPLATE] = updated.filenameTemplate
            prefs[Keys.CUSTOM_YTDLP_ARGS] = updated.customYtdlpArgs
            prefs[Keys.THEME_MODE] = updated.themeMode.name
            prefs[Keys.DYNAMIC_COLOR] = updated.dynamicColor
            prefs[Keys.LANGUAGE] = updated.language.name
        }
    }
}
