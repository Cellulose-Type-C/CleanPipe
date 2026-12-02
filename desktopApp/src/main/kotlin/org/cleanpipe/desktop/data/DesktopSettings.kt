package org.cleanpipe.desktop.data

import java.io.File
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.cleanpipe.home.HomeplaysCache
import org.cleanpipe.home.HomeplaysSelection
import org.cleanpipe.home.HomeplaysSettings
import org.cleanpipe.search.SearchTheme
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.theme.ColorfulMode
import org.cleanpipe.ui.theme.UiTheme
import org.cleanpipe.videopage.PageTheme
import org.cleanpipe.extractor.stream.StreamType

@Serializable
enum class AppThemeMode { LIGHT, DARK, BLACK }

@Serializable
data class PersistedHomeplaysSelection(
    val broadId: String,
    val areaIds: Set<String> = emptySet(),
    val topics: Map<String, Set<String>> = emptyMap(),
    val customPhrase: String? = null
)

@Serializable
data class PersistedHomeplays(
    val enabled: Boolean = false,
    val adaptive: Boolean = true,
    val selections: List<PersistedHomeplaysSelection> = emptyList(),
    val legacySubscriptionsOnHome: Boolean = false,
    val legacyNoticeDismissed: Boolean = false
)

@Serializable
data class AppSettingsData(
    val theme: AppThemeMode = AppThemeMode.DARK,
    val nightTheme: AppThemeMode = AppThemeMode.DARK,
    val contentLanguage: String = "en",
    val contentCountry: String = "SYSTEM",
    val countryPickerEnabled: Boolean = true,
    val countryFilterMode: String = "strict",
    val countryMatchLanguage: Boolean = true,
    val countryAnonymousSearch: Boolean = true,
    val preferredResolution: String? = null,
    val preferredVideoFormat: String? = null,
    val showHigherResolutions: Boolean = true,
    val showComments: Boolean = true,
    val showRelated: Boolean = true,
    val autoplayOnOpen: Boolean = true,
    val autoplayNext: Boolean = false,
    val keepWatchHistory: Boolean = true,
    val resumePlayback: Boolean = true,
    val keepSearchHistory: Boolean = true,
    val showRemoteSuggestions: Boolean = true,
    val showAgeRestrictedContent: Boolean = false,
    val youtubeRestrictedMode: Boolean = false,
    val seekStepMs: Long = 10_000L,
    val playbackSpeed: Float = 1f,
    val captionsEnabled: Boolean = false,
    val feedRefreshIntervalHours: Int = 4,
    val imageQuality: String = "medium",
    val downloadDirectory: String = DesktopPaths.defaultDownloadDir.absolutePath,
    val homeplays: PersistedHomeplays = PersistedHomeplays(),
    val playModeIntroSeen: Boolean = false,
    val playModeSongsIntroSeen: Boolean = false,
    val colorfulMode: Boolean = false,
    val settingsVersion: Int = 0
)

@Serializable
private data class PersistedVideoItem(
    val serviceId: Int,
    val url: String,
    val title: String,
    val channelName: String,
    val channelUrl: String? = null,
    val channelAvatarUrl: String? = null,
    val thumbnailUrl: String? = null,
    val durationSeconds: Long = -1,
    val viewCount: Long = -1,
    val uploadedAtMs: Long? = null,
    val uploadedText: String? = null,
    val streamTypeName: String = StreamType.VIDEO_STREAM.name,
    val isShort: Boolean = false
)

@Serializable
private data class PersistedHomeplaysCache(
    val videos: List<PersistedVideoItem>,
    val savedAtMs: Long,
    val key: String
)

internal class DesktopSettingsStore(
    private val settingsFile: File = DesktopPaths.settingsFile,
    private val cacheFile: File = DesktopPaths.homeplaysCacheFile
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val _state = MutableStateFlow(loadFromDisk())
    val state: StateFlow<AppSettingsData> = _state.asStateFlow()

    init {
        ColorfulMode.setEnabled(_state.value.colorfulMode)
    }

    val current: AppSettingsData get() = _state.value

    val uiTheme: UiTheme
        get() = when (_state.value.theme) {
            AppThemeMode.LIGHT -> UiTheme.LIGHT
            AppThemeMode.DARK -> UiTheme.DARK
            AppThemeMode.BLACK -> UiTheme.BLACK
        }

    val pageTheme: PageTheme
        get() = when (_state.value.theme) {
            AppThemeMode.LIGHT -> PageTheme.LIGHT
            AppThemeMode.DARK -> PageTheme.DARK
            AppThemeMode.BLACK -> PageTheme.BLACK
        }

    val searchTheme: SearchTheme
        get() = when (_state.value.theme) {
            AppThemeMode.LIGHT -> SearchTheme.LIGHT
            AppThemeMode.DARK -> SearchTheme.DARK
            AppThemeMode.BLACK -> SearchTheme.BLACK
        }

    fun update(transform: (AppSettingsData) -> AppSettingsData) {
        var updated: AppSettingsData? = null
        _state.update { prev ->
            transform(prev).also { updated = it }
        }
        updated?.let { data ->
            ColorfulMode.setEnabled(data.colorfulMode)
            saveToDisk(data)
        }
    }

    fun homeplaysFlow(): Flow<HomeplaysSettings> = state.map { data ->
        HomeplaysSettings(
            enabled = data.homeplays.enabled,
            adaptive = data.homeplays.adaptive,
            selections = data.homeplays.selections.map { sel ->
                HomeplaysSelection(
                    broadId = sel.broadId,
                    areaIds = sel.areaIds,
                    topics = sel.topics,
                    customPhrase = sel.customPhrase
                )
            },
            legacySubscriptionsOnHome = data.homeplays.legacySubscriptionsOnHome,
            legacyNoticeDismissed = data.homeplays.legacyNoticeDismissed
        )
    }

    fun saveHomeplays(settings: HomeplaysSettings) {
        update { data ->
            data.copy(
                homeplays = data.homeplays.copy(
                    enabled = settings.enabled,
                    adaptive = settings.adaptive,
                    selections = settings.selections.map {
                        PersistedHomeplaysSelection(it.broadId, it.areaIds, it.topics, it.customPhrase)
                    },
                    legacyNoticeDismissed = settings.legacyNoticeDismissed
                )
            )
        }
    }

    fun setHomeplaysEnabled(enabled: Boolean) {
        update { it.copy(homeplays = it.homeplays.copy(enabled = enabled)) }
    }

    fun resetHomeplays() {
        update { it.copy(homeplays = PersistedHomeplays(legacyNoticeDismissed = it.homeplays.legacyNoticeDismissed)) }
        runCatching { cacheFile.delete() }
    }

    fun dismissLegacyNotice() {
        update { it.copy(homeplays = it.homeplays.copy(legacyNoticeDismissed = true)) }
    }

    fun loadHomeplaysCache(): HomeplaysCache? {
        if (!cacheFile.isFile) return null
        return runCatching {
            val parsed = json.decodeFromString<PersistedHomeplaysCache>(cacheFile.readText())
            HomeplaysCache(
                videos = parsed.videos.map { item ->
                    VideoItem(
                        serviceId = item.serviceId,
                        url = item.url,
                        title = item.title,
                        channelName = item.channelName,
                        channelUrl = item.channelUrl,
                        channelAvatarUrl = item.channelAvatarUrl,
                        thumbnailUrl = item.thumbnailUrl,
                        durationSeconds = item.durationSeconds,
                        viewCount = item.viewCount,
                        uploadedAt = item.uploadedAtMs?.let(Instant::ofEpochMilli),
                        uploadedText = item.uploadedText,
                        streamType = runCatching { StreamType.valueOf(item.streamTypeName) }.getOrDefault(StreamType.VIDEO_STREAM),
                        isShort = item.isShort
                    )
                },
                savedAt = Instant.ofEpochMilli(parsed.savedAtMs),
                key = parsed.key
            )
        }.getOrNull()
    }

    fun saveHomeplaysCache(cache: HomeplaysCache) {
        runCatching {
            cacheFile.parentFile?.mkdirs()
            val payload = PersistedHomeplaysCache(
                videos = cache.videos.map {
                    PersistedVideoItem(
                        serviceId = it.serviceId,
                        url = it.url,
                        title = it.title,
                        channelName = it.channelName,
                        channelUrl = it.channelUrl,
                        channelAvatarUrl = it.channelAvatarUrl,
                        thumbnailUrl = it.thumbnailUrl,
                        durationSeconds = it.durationSeconds,
                        viewCount = it.viewCount,
                        uploadedAtMs = it.uploadedAt?.toEpochMilli(),
                        uploadedText = it.uploadedText,
                        streamTypeName = it.streamType.name,
                        isShort = it.isShort
                    )
                },
                savedAtMs = cache.savedAt.toEpochMilli(),
                key = cache.key
            )
            cacheFile.writeText(json.encodeToString(payload))
        }
    }

    @Volatile
    private var needsChannelCountryCachePurge = false

    fun consumeNeedsChannelCountryPurge(): Boolean {
        val needed = needsChannelCountryCachePurge
        needsChannelCountryCachePurge = false
        return needed
    }

    fun applyImageQuality(quality: String = current.imageQuality) {
        when (quality.lowercase()) {
            "none" -> {
                org.cleanpipe.videopage.data.Images.loadImages = false
            }
            "low" -> {
                org.cleanpipe.videopage.data.Images.loadImages = true
                org.cleanpipe.videopage.data.Images.defaultMaxHeight = 360
            }
            "high" -> {
                org.cleanpipe.videopage.data.Images.loadImages = true
                org.cleanpipe.videopage.data.Images.defaultMaxHeight = 2160
            }
            else -> {
                org.cleanpipe.videopage.data.Images.loadImages = true
                org.cleanpipe.videopage.data.Images.defaultMaxHeight = 720
            }
        }
    }

    fun resetToDefaults() {
        val defaults = AppSettingsData(settingsVersion = CURRENT_SETTINGS_VERSION)
        _state.value = defaults
        ColorfulMode.setEnabled(defaults.colorfulMode)
        applyImageQuality(defaults.imageQuality)
        saveToDisk(defaults)
    }

    private fun loadFromDisk(): AppSettingsData {
        if (!settingsFile.isFile) return AppSettingsData(settingsVersion = CURRENT_SETTINGS_VERSION)
        val loaded = runCatching { json.decodeFromString<AppSettingsData>(settingsFile.readText()) }
            .getOrElse { return AppSettingsData(settingsVersion = CURRENT_SETTINGS_VERSION) }
        return migrateIfNeeded(loaded)
    }

    private fun migrateIfNeeded(loaded: AppSettingsData): AppSettingsData {
        if (loaded.settingsVersion >= CURRENT_SETTINGS_VERSION) return loaded
        val upgradedMode = if (loaded.countryFilterMode.equals("prefer", ignoreCase = true)) {
            "strict"
        } else {
            loaded.countryFilterMode
        }
        val migrated = loaded.copy(
            countryPickerEnabled = true,
            countryFilterMode = upgradedMode,
            settingsVersion = CURRENT_SETTINGS_VERSION
        )
        needsChannelCountryCachePurge = true
        saveToDisk(migrated)
        return migrated
    }

    private companion object {
        const val CURRENT_SETTINGS_VERSION = 2
    }

    private fun saveToDisk(data: AppSettingsData) {
        runCatching {
            settingsFile.parentFile?.mkdirs()
            val tmp = File(settingsFile.parentFile, "${settingsFile.name}.tmp")
            tmp.writeText(json.encodeToString(data))
            if (!tmp.renameTo(settingsFile)) {
                settingsFile.writeText(json.encodeToString(data))
                tmp.delete()
            }
        }
    }
}
