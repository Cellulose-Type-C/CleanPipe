package org.cleanpipe.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.cleanpipe.desktop.account.DesktopDiagnosticsLog
import org.cleanpipe.desktop.account.DesktopYoutubeAccountManager
import org.cleanpipe.desktop.data.AppSettingsData
import org.cleanpipe.desktop.data.AppThemeMode
import org.cleanpipe.desktop.data.DesktopCountryLocationManager
import org.cleanpipe.desktop.data.DesktopDatabase
import org.cleanpipe.desktop.data.DesktopPaths
import org.cleanpipe.desktop.data.DesktopSettingsStore
import org.cleanpipe.desktop.network.DesktopDownloader
import org.cleanpipe.ui.CountryFilterMode
import org.cleanpipe.ui.components.ConfirmDialog
import org.cleanpipe.ui.components.InfoBoxDialog
import org.cleanpipe.ui.components.InfoboxDoodle
import org.cleanpipe.ui.components.ScreenTopBar
import org.cleanpipe.ui.components.SingleChoiceBoxDialog
import org.cleanpipe.ui.platform.copyToClipboard
import org.cleanpipe.ui.platform.rememberPlatformContext
import org.cleanpipe.ui.platform.showToast
import org.cleanpipe.ui.theme.LibronFontFamily
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.ui.theme.colorfulPageBackground
import org.cleanpipe.extractor.NewPipe
import org.cleanpipe.extractor.localization.ContentCountry
import org.cleanpipe.extractor.localization.Localization

private object SettingsIcons {
    val Home by lazy { stroke("M3 10.5L12 3l9 7.5", "M5 9.5V20h5v-6h4v6h5V9.5") }
    val Palette by lazy {
        stroke(
            "M12 3a9 9 0 1 0 0 18c1.1 0 2-.9 2-2 0-.5-.2-1-.5-1.3-.3-.3-.5-.8-.5-1.3 0-1.1.9-2 2-2h2.3c2 0 3.7-1.6 3.7-3.7C21 6.7 17 3 12 3z"
        )
    }
    val Restore by lazy {
        stroke(
            "M14 12a2 2 0 1 1-4 0 2 2 0 0 1 4 0z",
            "M12 5a7 7 0 1 1-6.7 9",
            "M5 5v4h4"
        )
    }

    private fun stroke(vararg paths: String): ImageVector {
        val builder = ImageVector.Builder(
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        )
        paths.forEach { d ->
            builder.addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
        return builder.build()
    }
}

private data class ListChoiceDialogState<T>(
    val title: String,
    val options: List<Pair<T, String>>,
    val selected: T,
    val onSelect: (T) -> Unit
)

@Composable
internal fun DesktopSettingsScreen(
    page: SettingsPage,
    settingsStore: DesktopSettingsStore,
    db: DesktopDatabase,
    accounts: DesktopYoutubeAccountManager,
    countryManager: DesktopCountryLocationManager,
    onNavigateSubpage: (SettingsPage) -> Unit,
    onOpenSignIn: () -> Unit,
    onClearCaches: () -> Unit,
    onBack: () -> Unit
) {
    val colors = LocalUiColors.current
    val context = rememberPlatformContext()
    val settings by settingsStore.state.collectAsState()
    var searchActive by remember(page) { mutableStateOf(false) }
    var searchQuery by remember(page) { mutableStateOf("") }

    var activeListDialog by remember { mutableStateOf<ListChoiceDialogState<String>?>(null) }
    var activeConfirm by remember { mutableStateOf<Triple<String, String, () -> Unit>?>(null) }
    var showDiagnostics by remember { mutableStateOf(false) }

    val pageTitle = when (page) {
        SettingsPage.MAIN -> "Settings"
        SettingsPage.YOUTUBE_ACCOUNT -> "YouTube account"
        SettingsPage.CONTENT -> "Home and content"
        SettingsPage.VIDEO_AUDIO -> "Video and audio"
        SettingsPage.DOWNLOADS -> "Download"
        SettingsPage.NOTIFICATIONS -> "Notifications"
        SettingsPage.APPEARANCE -> "Appearance"
        SettingsPage.HISTORY_CACHE -> "History and cache"
        SettingsPage.BACKUP_RESTORE -> "Backup and restore"
        SettingsPage.ADVANCED -> "Advanced"
    }

    Column(Modifier.fillMaxSize().background(colors.page)) {
        if (page == SettingsPage.MAIN && searchActive) {
            SettingsSearchBar(
                query = searchQuery,
                onQuery = { searchQuery = it },
                onClose = {
                    searchActive = false
                    searchQuery = ""
                }
            )
        } else {
            ScreenTopBar(
                title = pageTitle,
                onBack = onBack,
                actions = {
                    if (page == SettingsPage.MAIN) {
                        IconButton(onClick = { searchActive = true }) {
                            Icon(UiIcons.Search, contentDescription = "Search settings", tint = colors.textPrimary)
                        }
                    }
                }
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 80.dp)
        ) {
            when {
                page == SettingsPage.MAIN && searchActive && searchQuery.isNotBlank() -> {
                    SettingsSearchResults(
                        query = searchQuery,
                        onOpen = { targetPage ->
                            searchActive = false
                            searchQuery = ""
                            onNavigateSubpage(targetPage)
                        }
                    )
                }
                page == SettingsPage.MAIN -> MainSettingsList(onNavigateSubpage)
                page == SettingsPage.YOUTUBE_ACCOUNT -> YoutubeAccountSettingsPage(
                    accounts = accounts,
                    onSignIn = onOpenSignIn,
                    onSignOut = {
                        activeConfirm = Triple(
                            "Sign out",
                            "Sign out of this YouTube account on this device?"
                        ) {
                            accounts.signOut()
                            showToast(context, "Signed out")
                        }
                    },
                    onShowDiagnostics = { showDiagnostics = true }
                )
                page == SettingsPage.CONTENT -> ContentSettingsPage(
                    settings = settings,
                    settingsStore = settingsStore,
                    countryManager = countryManager,
                    onOpenListDialog = { activeListDialog = it },
                    onClearCaches = onClearCaches
                )
                page == SettingsPage.VIDEO_AUDIO -> VideoAudioSettingsPage(
                    settings = settings,
                    settingsStore = settingsStore,
                    onOpenListDialog = { activeListDialog = it }
                )
                page == SettingsPage.DOWNLOADS -> DownloadSettingsPage(
                    settings = settings,
                    settingsStore = settingsStore
                )
                page == SettingsPage.NOTIFICATIONS -> NotificationsSettingsPage(
                    settings = settings,
                    settingsStore = settingsStore,
                    onOpenListDialog = { activeListDialog = it }
                )
                page == SettingsPage.APPEARANCE -> AppearanceSettingsPage(
                    settings = settings,
                    settingsStore = settingsStore,
                    onOpenListDialog = { activeListDialog = it },
                    onClearCaches = onClearCaches
                )
                page == SettingsPage.HISTORY_CACHE -> HistoryCacheSettingsPage(
                    settings = settings,
                    settingsStore = settingsStore,
                    onConfirm = { title, msg, action -> activeConfirm = Triple(title, msg, action) },
                    onClearWatchHistory = {
                        db.clearHistory()
                        showToast(context, "Cleared watch history")
                    },
                    onClearSearchHistory = {
                        db.clearSearches()
                        showToast(context, "Cleared search history")
                    },
                    onClearPlaybackPositions = {
                        db.clearPlaybackPositions()
                        showToast(context, "Deleted playback positions")
                    },
                    onWipeMetadata = {
                        onClearCaches()
                        showToast(context, "Wiped cached metadata")
                    },
                    onClearRecaptchaCookies = {
                        DesktopDownloader.setRecaptchaCookies(null)
                        showToast(context, "Cleared reCAPTCHA cookies")
                    }
                )
                page == SettingsPage.BACKUP_RESTORE -> BackupRestoreSettingsPage(
                    onImport = {
                        pickFile(save = false, title = "Import database (ZIP)") { file ->
                            if (file != null) {
                                runCatching {
                                    importBackupZip(file, db)
                                    showToast(context, "Imported backup — restart CleanPipe to reload database")
                                }.onFailure {
                                    showToast(context, "Import failed: ${it.message}")
                                }
                            }
                        }
                    },
                    onExport = {
                        pickFile(
                            save = true,
                            title = "Export database",
                            suggestedName = "CleanPipe_${LocalDate.now()}.zip"
                        ) { file ->
                            if (file != null) {
                                runCatching {
                                    exportBackupZip(file, db)
                                    showToast(context, "Exported backup to ${file.name}")
                                }.onFailure {
                                    showToast(context, "Export failed: ${it.message}")
                                }
                            }
                        }
                    },
                    onReset = {
                        activeConfirm = Triple(
                            "Reset settings",
                            "Reset all settings to their default values?"
                        ) {
                            settingsStore.resetToDefaults()
                            DesktopDownloader.updateYoutubeRestrictedMode(false)
                            countryManager.syncFromSettings(clearCaches = true)
                            showToast(context, "Settings reset to defaults")
                        }
                    }
                )
                page == SettingsPage.ADVANCED -> AdvancedSettingsPage(
                    settings = settings,
                    settingsStore = settingsStore,
                    db = db,
                    onOpenListDialog = { activeListDialog = it },
                    onClearCaches = onClearCaches,
                    onShowDiagnostics = { showDiagnostics = true }
                )
            }
        }
    }

    activeListDialog?.let { dlg ->
        SingleChoiceBoxDialog(
            title = dlg.title,
            options = dlg.options.map { it.second },
            selectedIndex = dlg.options.indexOfFirst { it.first == dlg.selected },
            onSelect = { idx ->
                dlg.onSelect(dlg.options[idx].first)
                activeListDialog = null
            },
            onDismiss = { activeListDialog = null },
            cancelLabel = "Cancel"
        )
    }

    activeConfirm?.let { (title, message, action) ->
        ConfirmDialog(
            title = title,
            message = message,
            confirmLabel = title,
            onConfirm = action,
            onDismiss = { activeConfirm = null }
        )
    }

    if (showDiagnostics) {
        val diagnostics by DesktopDiagnosticsLog.lines.collectAsState()
        val text = if (diagnostics.isEmpty()) {
            "Nothing yet. Open a video, then look here."
        } else {
            diagnostics.joinToString("\n")
        }
        InfoBoxDialog(
            title = "Diagnostics",
            message = if (diagnostics.isEmpty()) {
                "Open a video to record player diagnostics."
            } else {
                "Recent player and extractor events:"
            },
            onDismiss = { showDiagnostics = false },
            doodle = InfoboxDoodle.DIAGNOSTICS,
            primaryLabel = "Copy",
            onPrimary = {
                copyToClipboard(context, "Diagnostics", diagnostics.joinToString("\n"))
                showToast(context, "Copied")
            },
            secondaryLabel = "Close",
            onSecondary = { showDiagnostics = false },
            neutralLabel = if (diagnostics.isNotEmpty()) "Clear" else null,
            onNeutral = { DesktopDiagnosticsLog.clear() },
            codeBlock = text
        )
    }
}

private fun doodleForSettingsPage(page: SettingsPage, title: String): InfoboxDoodle {
    val t = title.lowercase()
    return when {
        "theme" in t || "night" in t || "accent" in t || "caption" in t -> InfoboxDoodle.APPEARANCE
        "resolution" in t || "player" in t || "playback" in t || "seek" in t ||
            "speed" in t || "quality" in t || "audio" in t || "video" in t -> InfoboxDoodle.PLAYBACK
        "download" in t -> InfoboxDoodle.DOWNLOADS
        "notification" in t || "feed" in t -> InfoboxDoodle.NOTIFICATIONS
        "history" in t || "cache" in t -> InfoboxDoodle.HISTORY
        "backup" in t || "restore" in t || "export" in t || "import" in t -> InfoboxDoodle.BACKUP
        "country" in t || "language" in t -> InfoboxDoodle.LANGUAGE
        else -> when (page) {
            SettingsPage.YOUTUBE_ACCOUNT -> InfoboxDoodle.SIGN_IN
            SettingsPage.CONTENT -> InfoboxDoodle.LANGUAGE
            SettingsPage.VIDEO_AUDIO -> InfoboxDoodle.PLAYBACK
            SettingsPage.DOWNLOADS -> InfoboxDoodle.DOWNLOADS
            SettingsPage.NOTIFICATIONS -> InfoboxDoodle.NOTIFICATIONS
            SettingsPage.APPEARANCE -> InfoboxDoodle.APPEARANCE
            SettingsPage.HISTORY_CACHE -> InfoboxDoodle.HISTORY
            SettingsPage.BACKUP_RESTORE -> InfoboxDoodle.BACKUP
            SettingsPage.ADVANCED -> InfoboxDoodle.DIAGNOSTICS
            SettingsPage.MAIN -> InfoboxDoodle.INFO
        }
    }
}

@Composable
private fun MainSettingsList(onNavigate: (SettingsPage) -> Unit) {
    PreferenceCategoryHeader("YouTube account")
    PreferenceRow(
        title = "YouTube account",
        icon = UiIcons.Person,
        onClick = { onNavigate(SettingsPage.YOUTUBE_ACCOUNT) }
    )

    PreferenceCategoryHeader("Content")
    PreferenceRow(
        title = "Home and content",
        icon = SettingsIcons.Home,
        onClick = { onNavigate(SettingsPage.CONTENT) }
    )
    PreferenceRow(
        title = "Appearance",
        icon = SettingsIcons.Palette,
        onClick = { onNavigate(SettingsPage.APPEARANCE) }
    )
    PreferenceRow(
        title = "Notifications",
        icon = UiIcons.Bell,
        onClick = { onNavigate(SettingsPage.NOTIFICATIONS) }
    )

    PreferenceCategoryHeader("Playback")
    PreferenceRow(
        title = "Video and audio",
        icon = UiIcons.Background,
        onClick = { onNavigate(SettingsPage.VIDEO_AUDIO) }
    )

    PreferenceCategoryHeader("Storage and data")
    PreferenceRow(
        title = "Download",
        icon = UiIcons.Download,
        onClick = { onNavigate(SettingsPage.DOWNLOADS) }
    )
    PreferenceRow(
        title = "History and cache",
        icon = UiIcons.History,
        onClick = { onNavigate(SettingsPage.HISTORY_CACHE) }
    )
    PreferenceRow(
        title = "Backup and restore",
        icon = SettingsIcons.Restore,
        onClick = { onNavigate(SettingsPage.BACKUP_RESTORE) }
    )

    PreferenceCategoryHeader("Advanced")
    PreferenceRow(
        title = "Advanced",
        summary = "Player engine, speed, captions, and diagnostics",
        icon = UiIcons.Settings,
        onClick = { onNavigate(SettingsPage.ADVANCED) }
    )
}

@Composable
private fun YoutubeAccountSettingsPage(
    accounts: DesktopYoutubeAccountManager,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onShowDiagnostics: () -> Unit
) {
    val state by accounts.state.collectAsState()
    PreferenceCategoryHeader("YouTube account")
    when (val s = state) {
        is DesktopYoutubeAccountManager.State.SignedOut -> PreferenceRow(
            title = "Not signed in",
            summary = "Everything is requested anonymously",
            enabled = true,
            onClick = null
        )
        is DesktopYoutubeAccountManager.State.SignedIn -> PreferenceRow(
            title = s.name?.let { "Signed in as $it" } ?: "Signed in",
            summary = s.handle,
            enabled = true,
            onClick = null
        )
        is DesktopYoutubeAccountManager.State.SessionExpired -> PreferenceRow(
            title = "Session expired",
            summary = "YouTube no longer accepts the account. Sign in again.",
            enabled = true,
            onClick = null
        )
    }

    if (state !is DesktopYoutubeAccountManager.State.SignedIn) {
        PreferenceRow(title = "Sign in", onClick = onSignIn)
    }
    if (state !is DesktopYoutubeAccountManager.State.SignedOut) {
        PreferenceRow(title = "Sign out", onClick = onSignOut)
    }

    PreferenceDivider()
    PreferenceRow(
        title = "Diagnostics",
        summary = "What the app did to load the last videos, to find out why one does not play. It says nothing of your account.",
        onClick = onShowDiagnostics
    )
    PreferenceRow(
        title = "What signing in does",
        summary = "Signing in is optional. It lets the app show what YouTube only shows to signed in users, such as the results of searches which are hidden behind an age confirmation. The app signs in like a web browser does, and keeps the session on this device only. It is sent to YouTube and to no one else.\n\nGoogle can restrict accounts which are used with apps which are not its own. If that matters to you, use an account which you do not mind losing.",
        onClick = null
    )
}

@Composable
private fun ContentSettingsPage(
    settings: AppSettingsData,
    settingsStore: DesktopSettingsStore,
    countryManager: DesktopCountryLocationManager,
    onOpenListDialog: (ListChoiceDialogState<String>) -> Unit,
    onClearCaches: () -> Unit
) {
    val countryState by countryManager.countryState.collectAsState()
    val languages = listOf(
        "en" to "English",
        "es" to "Spanish",
        "fr" to "French",
        "de" to "German",
        "pt" to "Portuguese",
        "ja" to "Japanese",
        "ko" to "Korean",
        "hi" to "Hindi",
        "ar" to "Arabic",
        "ru" to "Russian"
    )
    val countries = buildList {
        val systemOpt = countryState.options.firstOrNull { it.isSystem }
        add(DesktopCountryLocationManager.SYSTEM_KEY to "System default (${systemOpt?.name ?: countryState.effectiveCode})")
        countryState.options.filter { !it.isSystem }.forEach { opt ->
            add(opt.code to opt.name)
        }
    }
    val filterModes = listOf(
        CountryFilterMode.STANDARD.prefValue to "Standard (YouTube region only)",
        CountryFilterMode.PREFER_LOCAL.prefValue to "Prefer local creators",
        CountryFilterMode.STRICT_LOCAL.prefValue to "Strict local only"
    )
    val intervals = listOf(
        "1" to "Every hour",
        "2" to "Every 2 hours",
        "4" to "Every 4 hours",
        "6" to "Every 6 hours",
        "12" to "Every 12 hours",
        "24" to "Once a day"
    )
    PreferenceCategoryHeader("Language and region")
    PreferenceRow(
        title = "Default content language",
        summary = languages.firstOrNull { it.first == settings.contentLanguage }?.second ?: settings.contentLanguage,
        onClick = {
            onOpenListDialog(
                ListChoiceDialogState("Default content language", languages, settings.contentLanguage) { code ->
                    settingsStore.update { it.copy(contentLanguage = code) }
                    countryManager.syncFromSettings(clearCaches = true)
                }
            )
        }
    )
    PreferenceRow(
        title = "Default content country",
        summary = countries.firstOrNull {
            it.first.equals(settings.contentCountry, ignoreCase = true)
        }?.second ?: countryState.displayName,
        onClick = {
            val selected = if (countryState.selectedCode == null) {
                DesktopCountryLocationManager.SYSTEM_KEY
            } else {
                countryState.effectiveCode
            }
            onOpenListDialog(
                ListChoiceDialogState("Default content country", countries, selected) { code ->
                    countryManager.selectCountry(
                        if (code == DesktopCountryLocationManager.SYSTEM_KEY) null else code
                    )
                }
            )
        }
    )
    PreferenceRow(
        title = "Country filter mode",
        summary = filterModes.firstOrNull { it.first == countryState.mode.prefValue }?.second ?: countryState.mode.prefValue,
        onClick = {
            onOpenListDialog(
                ListChoiceDialogState("Country filter mode", filterModes, countryState.mode.prefValue) { value ->
                    countryManager.setCountryFilterMode(CountryFilterMode.fromPref(value))
                }
            )
        }
    )
    SwitchPreferenceRow(
        title = "Match language to country",
        summary = "Request feeds and results using the selected country's primary language",
        checked = countryState.matchLanguage,
        onCheckedChange = { countryManager.setMatchLanguage(it) }
    )
    SwitchPreferenceRow(
        title = "Anonymous country search",
        summary = "Avoid personalized or signed-in visitor bias when browsing a chosen country",
        checked = countryState.anonymousSearch,
        onCheckedChange = { countryManager.setAnonymousSearch(it) }
    )
    SwitchPreferenceRow(
        title = "Show country picker",
        summary = "Display the quick country switcher button in Home, Explore, and Search",
        checked = countryState.enabled,
        onCheckedChange = { countryManager.setEnabled(it) }
    )

    PreferenceCategoryHeader("Home page")
    SwitchPreferenceRow(
        title = "Homeplays",
        summary = "A Home feed based on topics you choose",
        checked = settings.homeplays.enabled,
        onCheckedChange = { settingsStore.setHomeplaysEnabled(it) }
    )
    SwitchPreferenceRow(
        title = "Adapt to what you watch",
        summary = "Personalize the Home feed based on your watch history without using chosen topics",
        checked = settings.homeplays.adaptive,
        enabled = settings.homeplays.enabled,
        onCheckedChange = { v ->
            settingsStore.update { it.copy(homeplays = it.homeplays.copy(adaptive = v)) }
        }
    )

    PreferenceCategoryHeader("Subscriptions")
    PreferenceRow(
        title = "Checking frequency",
        summary = intervals.firstOrNull { it.first == settings.feedRefreshIntervalHours.toString() }?.second
            ?: "Every ${settings.feedRefreshIntervalHours} hours",
        onClick = {
            onOpenListDialog(
                ListChoiceDialogState(
                    "Checking frequency",
                    intervals,
                    settings.feedRefreshIntervalHours.toString()
                ) { value ->
                    value.toIntOrNull()?.let { hours -> settingsStore.update { it.copy(feedRefreshIntervalHours = hours) } }
                }
            )
        }
    )

    PreferenceCategoryHeader("Browsing")
    SwitchPreferenceRow(
        title = "Show age restricted content",
        summary = "Show content possibly unsuitable for children because it has an age limit (like 18+)",
        checked = settings.showAgeRestrictedContent,
        onCheckedChange = { v -> settingsStore.update { it.copy(showAgeRestrictedContent = v) } }
    )
    SwitchPreferenceRow(
        title = "Turn on YouTube's \"Restricted Mode\"",
        summary = "YouTube provides a \"Restricted Mode\" which hides potentially mature content",
        checked = settings.youtubeRestrictedMode,
        onCheckedChange = { v ->
            settingsStore.update { it.copy(youtubeRestrictedMode = v) }
            DesktopDownloader.updateYoutubeRestrictedMode(v)
            onClearCaches()
        }
    )
    SwitchPreferenceRow(
        title = "Show comments",
        summary = "Disable if you want to hide the comment section below videos",
        checked = settings.showComments,
        onCheckedChange = { v -> settingsStore.update { it.copy(showComments = v) } }
    )
    SwitchPreferenceRow(
        title = "Show next and similar videos",
        checked = settings.showRelated,
        onCheckedChange = { v -> settingsStore.update { it.copy(showRelated = v) } }
    )
    SwitchPreferenceRow(
        title = "Show search suggestions",
        summary = "Fetch search suggestions from YouTube while typing",
        checked = settings.showRemoteSuggestions,
        onCheckedChange = { v -> settingsStore.update { it.copy(showRemoteSuggestions = v) } }
    )
}

@Composable
private fun VideoAudioSettingsPage(
    settings: AppSettingsData,
    settingsStore: DesktopSettingsStore,
    onOpenListDialog: (ListChoiceDialogState<String>) -> Unit
) {
    val resolutions = listOf(
        "" to "Best resolution",
        "2160p60" to "2160p60",
        "2160p" to "2160p",
        "1440p60" to "1440p60",
        "1440p" to "1440p",
        "1080p60" to "1080p60",
        "1080p" to "1080p",
        "720p60" to "720p60",
        "720p" to "720p",
        "480p" to "480p",
        "360p" to "360p",
        "240p" to "240p",
        "144p" to "144p"
    )
    val formats = listOf("" to "MPEG-4 (default)", "mp4" to "MPEG-4", "webm" to "WebM")
    val seekDurations = listOf(
        "5000" to "5 seconds",
        "10000" to "10 seconds",
        "15000" to "15 seconds",
        "30000" to "30 seconds",
        "60000" to "1 minute"
    )

    PreferenceCategoryHeader("Video")
    PreferenceRow(
        title = "Default resolution",
        summary = resolutions.firstOrNull { it.first == (settings.preferredResolution ?: "") }?.second ?: "Best resolution",
        onClick = {
            onOpenListDialog(
                ListChoiceDialogState("Default resolution", resolutions, settings.preferredResolution ?: "") { value ->
                    settingsStore.update { it.copy(preferredResolution = value.ifEmpty { null }) }
                }
            )
        }
    )
    SwitchPreferenceRow(
        title = "Show higher resolutions",
        summary = "Only some devices can play 2K/4K videos",
        checked = settings.showHigherResolutions,
        onCheckedChange = { v -> settingsStore.update { it.copy(showHigherResolutions = v) } }
    )
    PreferenceRow(
        title = "Default video format",
        summary = formats.firstOrNull { it.first == (settings.preferredVideoFormat ?: "") }?.second ?: "Auto",
        onClick = {
            onOpenListDialog(
                ListChoiceDialogState("Default video format", formats, settings.preferredVideoFormat ?: "") { value ->
                    settingsStore.update { it.copy(preferredVideoFormat = value.ifEmpty { null }) }
                }
            )
        }
    )

    PreferenceCategoryHeader("Autoplay and queue")
    SwitchPreferenceRow(
        title = "Autoplay",
        summary = "Start playback automatically",
        checked = settings.autoplayOnOpen,
        onCheckedChange = { v -> settingsStore.update { it.copy(autoplayOnOpen = v) } }
    )
    SwitchPreferenceRow(
        title = "Autoplay next video",
        summary = "Start playback of next related video automatically",
        checked = settings.autoplayNext,
        onCheckedChange = { v -> settingsStore.update { it.copy(autoplayNext = v) } }
    )

    PreferenceCategoryHeader("Player behavior")
    PreferenceRow(
        title = "Fast-forward/-rewind seek duration",
        summary = seekDurations.firstOrNull { it.first == settings.seekStepMs.toString() }?.second ?: "${settings.seekStepMs / 1000} seconds",
        onClick = {
            onOpenListDialog(
                ListChoiceDialogState(
                    "Fast-forward/-rewind seek duration",
                    seekDurations,
                    settings.seekStepMs.toString()
                ) { value ->
                    value.toLongOrNull()?.let { ms -> settingsStore.update { it.copy(seekStepMs = ms) } }
                }
            )
        }
    )
}

@Composable
private fun DownloadSettingsPage(
    settings: AppSettingsData,
    settingsStore: DesktopSettingsStore
) {
    PreferenceRow(
        title = "Video download folder",
        summary = "Downloaded files are stored in: ${settings.downloadDirectory}",
        onClick = {
            pickDirectory(settings.downloadDirectory) { chosen ->
                if (chosen != null) settingsStore.update { it.copy(downloadDirectory = chosen.absolutePath) }
            }
        }
    )
}

@Composable
private fun NotificationsSettingsPage(
    settings: AppSettingsData,
    settingsStore: DesktopSettingsStore,
    onOpenListDialog: (ListChoiceDialogState<String>) -> Unit
) {
    val intervals = listOf(
        "1" to "Every hour",
        "2" to "Every 2 hours",
        "4" to "Every 4 hours",
        "6" to "Every 6 hours",
        "12" to "Every 12 hours",
        "24" to "Once a day"
    )
    PreferenceRow(
        title = "Checking frequency",
        summary = intervals.firstOrNull { it.first == settings.feedRefreshIntervalHours.toString() }?.second
            ?: "Every ${settings.feedRefreshIntervalHours} hours",
        onClick = {
            onOpenListDialog(
                ListChoiceDialogState(
                    "Checking frequency",
                    intervals,
                    settings.feedRefreshIntervalHours.toString()
                ) { value ->
                    value.toIntOrNull()?.let { hours -> settingsStore.update { it.copy(feedRefreshIntervalHours = hours) } }
                }
            )
        }
    )
}

@Composable
private fun AppearanceSettingsPage(
    settings: AppSettingsData,
    settingsStore: DesktopSettingsStore,
    onOpenListDialog: (ListChoiceDialogState<String>) -> Unit,
    onClearCaches: () -> Unit
) {
    val context = rememberPlatformContext()
    val coilContext = LocalPlatformContext.current
    val scope = rememberCoroutineScope()
    val themes = listOf(
        AppThemeMode.DARK.name to "Dark",
        AppThemeMode.LIGHT.name to "Light",
        AppThemeMode.BLACK.name to "Black"
    )
    val nightThemes = listOf(
        AppThemeMode.DARK.name to "Dark",
        AppThemeMode.BLACK.name to "Black"
    )
    val imageQualities = listOf(
        "high" to "High quality",
        "medium" to "Medium quality",
        "low" to "Low quality",
        "none" to "Do not load images"
    )
    PreferenceCategoryHeader("Theme")
    PreferenceRow(
        title = "Theme",
        summary = themes.firstOrNull { it.first == settings.theme.name }?.second ?: "Dark",
        onClick = {
            onOpenListDialog(
                ListChoiceDialogState("Theme", themes, settings.theme.name) { chosen ->
                    val mode = AppThemeMode.valueOf(chosen)
                    settingsStore.update { it.copy(theme = mode) }
                }
            )
        }
    )
    PreferenceRow(
        title = "Night theme",
        summary = "Select your favorite night theme — ${nightThemes.firstOrNull { it.first == settings.nightTheme.name }?.second ?: "Dark"}",
        onClick = {
            onOpenListDialog(
                ListChoiceDialogState("Night theme", nightThemes, settings.nightTheme.name) { chosen ->
                    val mode = AppThemeMode.valueOf(chosen)
                    settingsStore.update { it.copy(nightTheme = mode, theme = if (it.theme != AppThemeMode.LIGHT) mode else it.theme) }
                }
            )
        }
    )
    SwitchPreferenceRow(
        title = "Colorful mode",
        summary = "Animate colors across the app, video page, and Play Mode based on what's playing",
        checked = settings.colorfulMode,
        onCheckedChange = { enabled -> settingsStore.update { it.copy(colorfulMode = enabled) } }
    )

    PreferenceCategoryHeader("Thumbnails and layout")
    val currentQualityLabel = imageQualities.firstOrNull { it.first.equals(settings.imageQuality, ignoreCase = true) }?.second
        ?: "Medium quality"
    PreferenceRow(
        title = "Image quality",
        summary = "Choose image quality and whether to load images. Changing wipes cached thumbnails — $currentQualityLabel",
        onClick = {
            onOpenListDialog(
                ListChoiceDialogState("Image quality", imageQualities, settings.imageQuality.lowercase()) { chosen ->
                    settingsStore.update { it.copy(imageQuality = chosen) }
                    settingsStore.applyImageQuality(chosen)
                    val loader = SingletonImageLoader.get(coilContext)
                    loader.memoryCache?.clear()
                    scope.launch(Dispatchers.IO) {
                        runCatching { loader.diskCache?.clear() }
                    }
                    onClearCaches()
                    showToast(context, "Cleared thumbnail cache")
                }
            )
        }
    )
}

@Composable
private fun HistoryCacheSettingsPage(
    settings: AppSettingsData,
    settingsStore: DesktopSettingsStore,
    onConfirm: (title: String, message: String, onConfirmed: () -> Unit) -> Unit,
    onClearWatchHistory: () -> Unit,
    onClearSearchHistory: () -> Unit,
    onClearPlaybackPositions: () -> Unit,
    onWipeMetadata: () -> Unit,
    onClearRecaptchaCookies: () -> Unit
) {
    SwitchPreferenceRow(
        title = "Watch history",
        summary = "Keep track of watched videos",
        checked = settings.keepWatchHistory,
        onCheckedChange = { v -> settingsStore.update { it.copy(keepWatchHistory = v) } }
    )
    SwitchPreferenceRow(
        title = "Resume playback",
        summary = "Restore last playback position",
        checked = settings.resumePlayback,
        enabled = settings.keepWatchHistory,
        onCheckedChange = { v -> settingsStore.update { it.copy(resumePlayback = v) } }
    )
    SwitchPreferenceRow(
        title = "Search history",
        summary = "Store search queries locally",
        checked = settings.keepSearchHistory,
        onCheckedChange = { v -> settingsStore.update { it.copy(keepSearchHistory = v) } }
    )

    PreferenceCategoryHeader("Clear data")
    PreferenceRow(
        title = "Clear watch history",
        summary = "Deletes the history of played streams and the playback positions",
        onClick = {
            onConfirm("Clear watch history", "Deletes the history of played streams and the playback positions.", onClearWatchHistory)
        }
    )
    PreferenceRow(
        title = "Clear search history",
        summary = "Deletes history of search keywords",
        onClick = {
            onConfirm("Clear search history", "Deletes history of search keywords.", onClearSearchHistory)
        }
    )
    PreferenceRow(
        title = "Delete playback positions",
        summary = "Deletes all playback positions",
        onClick = {
            onConfirm("Delete playback positions", "Deletes all saved playback positions.", onClearPlaybackPositions)
        }
    )
    PreferenceRow(
        title = "Wipe cached metadata",
        summary = "Remove all cached webpage data",
        onClick = onWipeMetadata
    )
    PreferenceRow(
        title = "Clear reCAPTCHA cookies",
        summary = "Clear cookies that CleanPipe stores when you solve a reCAPTCHA",
        onClick = onClearRecaptchaCookies
    )
}

@Composable
private fun BackupRestoreSettingsPage(
    onImport: () -> Unit,
    onExport: () -> Unit,
    onReset: () -> Unit
) {
    PreferenceRow(
        title = "Import database",
        summary = "Overrides your current history, subscriptions, playlists and settings",
        onClick = onImport
    )
    PreferenceRow(
        title = "Export database",
        summary = "Export history, subscriptions, playlists and settings",
        onClick = onExport
    )
    PreferenceRow(
        title = "Reset settings",
        summary = "Reset all settings to their default values",
        onClick = onReset
    )
}

@Composable
private fun AdvancedSettingsPage(
    settings: AppSettingsData,
    settingsStore: DesktopSettingsStore,
    db: DesktopDatabase,
    onOpenListDialog: (ListChoiceDialogState<String>) -> Unit,
    onClearCaches: () -> Unit,
    onShowDiagnostics: () -> Unit
) {
    val context = rememberPlatformContext()
    val speeds = listOf(
        "0.5" to "0.5x",
        "0.75" to "0.75x",
        "1.0" to "1.0x (normal)",
        "1.25" to "1.25x",
        "1.5" to "1.5x",
        "2.0" to "2.0x"
    )
    val currentSpeedKey = settings.playbackSpeed.toString()
    val currentSpeedSummary = speeds.firstOrNull { it.first.toFloatOrNull() == settings.playbackSpeed }?.second
        ?: "${settings.playbackSpeed}x"

    PreferenceCategoryHeader("Player engine")
    PreferenceRow(
        title = "Default playback speed",
        summary = currentSpeedSummary,
        onClick = {
            onOpenListDialog(
                ListChoiceDialogState("Default playback speed", speeds, currentSpeedKey) { value ->
                    value.toFloatOrNull()?.let { speed -> settingsStore.update { it.copy(playbackSpeed = speed) } }
                }
            )
        }
    )
    SwitchPreferenceRow(
        title = "Show captions by default",
        summary = "Enable subtitles automatically when a video provides captions",
        checked = settings.captionsEnabled,
        onCheckedChange = { v -> settingsStore.update { it.copy(captionsEnabled = v) } }
    )

    PreferenceCategoryHeader("Diagnostics and caches")
    PreferenceRow(
        title = "Clear channel country cache",
        summary = "Re-fetch channel country metadata on the next Home, Explore, or Search request",
        onClick = {
            db.clearChannelCountryCache()
            onClearCaches()
            showToast(context, "Cleared channel country cache")
        }
    )
    PreferenceRow(
        title = "Diagnostics",
        summary = "Inspect recent player and extractor diagnostics",
        onClick = onShowDiagnostics
    )
}

@Composable
private fun SettingsSearchBar(query: String, onQuery: (String) -> Unit, onClose: () -> Unit) {
    val colors = LocalUiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 4.dp)
    ) {
        IconButton(onClick = onClose) {
            Icon(UiIcons.Back, contentDescription = "Back", tint = colors.textPrimary)
        }
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            textStyle = TextStyle(color = colors.textPrimary, fontSize = 16.sp, fontFamily = LibronFontFamily),
            cursorBrush = SolidColor(colors.textPrimary),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text("Search settings", color = colors.textSecondary, fontSize = 16.sp)
                    }
                    inner()
                }
            },
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
        )
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQuery("") }) {
                Icon(UiIcons.Close, contentDescription = "Clear", tint = colors.textSecondary)
            }
        }
    }
}

@Composable
private fun SettingsSearchResults(query: String, onOpen: (SettingsPage) -> Unit) {
    val entries = remember {
        listOf(
            Triple("YouTube account", "Sign in, sign out, diagnostics", SettingsPage.YOUTUBE_ACCOUNT),
            Triple(
                "Home and content",
                "Language, country, filter mode, Homeplays, adaptive feed, subscriptions checking frequency, age restricted, restricted mode, comments, up next, similar videos, search suggestions",
                SettingsPage.CONTENT
            ),
            Triple("Appearance", "Theme, Light, Dark, Black, Night theme, image quality, thumbnails", SettingsPage.APPEARANCE),
            Triple("Notifications", "Feed checking frequency", SettingsPage.NOTIFICATIONS),
            Triple("Video and audio", "Resolution, 2K/4K, video format, autoplay, autoplay next, seek duration", SettingsPage.VIDEO_AUDIO),
            Triple("Download", "Download folder path", SettingsPage.DOWNLOADS),
            Triple("History and cache", "Watch history, resume playback, search history, clear data, cookies", SettingsPage.HISTORY_CACHE),
            Triple("Backup and restore", "Import database, export database, reset settings", SettingsPage.BACKUP_RESTORE),
            Triple("Advanced", "Playback speed, captions, player engine, channel country cache, diagnostics", SettingsPage.ADVANCED)
        )
    }
    val q = query.trim().lowercase()
    val matches = entries.filter { (t, s, _) -> q in t.lowercase() || q in s.lowercase() }
    if (matches.isEmpty()) {
        PreferenceRow(title = "No matching settings", summary = null, onClick = null)
    } else {
        matches.forEach { (title, summary, target) ->
            PreferenceRow(title = title, summary = summary, onClick = { onOpen(target) })
        }
    }
}

@Composable
private fun PreferenceCategoryHeader(title: String) {
    val colors = LocalUiColors.current
    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(8.dp))
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
        )
    }
}

@Composable
private fun PreferenceDivider() {
    HorizontalDivider(
        color = LocalUiColors.current.divider,
        modifier = Modifier.padding(vertical = 6.dp)
    )
}

@Composable
private fun PreferenceRow(
    title: String,
    summary: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)?
) {
    val colors = LocalUiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null && enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .alpha(if (enabled) 1f else 0.45f)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(20.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 16.sp,
                lineHeight = 22.sp
            )
            if (!summary.isNullOrEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = summary,
                    color = colors.textSecondary,
                    fontSize = 13.5.sp,
                    lineHeight = 18.sp,
                    fontFamily = LibronFontFamily
                )
            }
        }
    }
}

@Composable
private fun SwitchPreferenceRow(
    title: String,
    summary: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalUiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (enabled) Modifier.clickable { onCheckedChange(!checked) } else Modifier)
            .alpha(if (enabled) 1f else 0.45f)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 16.sp,
                lineHeight = 22.sp
            )
            if (!summary.isNullOrEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = summary,
                    color = colors.textSecondary,
                    fontSize = 13.5.sp,
                    lineHeight = 18.sp,
                    fontFamily = LibronFontFamily
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.page,
                checkedTrackColor = colors.textPrimary,
                uncheckedThumbColor = colors.textSecondary,
                uncheckedTrackColor = colors.chip
            )
        )
    }
}

private fun exportBackupZip(dest: File, db: DesktopDatabase) {
    db.checkpointWal()
    ZipOutputStream(FileOutputStream(dest)).use { zip ->
        if (DesktopPaths.databaseFile.isFile) {
            zip.putNextEntry(ZipEntry("cleanpipe.db"))
            FileInputStream(DesktopPaths.databaseFile).use { it.copyTo(zip) }
            zip.closeEntry()
        }
        if (DesktopPaths.settingsFile.isFile) {
            zip.putNextEntry(ZipEntry("settings.json"))
            FileInputStream(DesktopPaths.settingsFile).use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }
}

/**
 * Restores a backup zip. Mirrors the Android import ([org.cleanpipe.app.settings.export.ImportExportManager]):
 * entries are size-capped, the database entry must really be a SQLite file, and each file
 * is replaced atomically — a rejected or truncated entry leaves the live file intact.
 */
private fun importBackupZip(src: File, db: DesktopDatabase) {
    db.checkpointWal()
    ZipInputStream(FileInputStream(src)).use { zip ->
        var entry = zip.nextEntry
        var scanned = 0
        while (entry != null) {
            if (++scanned > MAX_BACKUP_ENTRIES) {
                throw IOException("Backup archive has too many entries")
            }
            val target = when (entry.name) {
                "cleanpipe.db" -> DesktopPaths.databaseFile
                "settings.json" -> DesktopPaths.settingsFile
                else -> null
            }
            if (target != null) {
                val maxBytes = if (entry.name == "cleanpipe.db") {
                    MAX_BACKUP_DB_BYTES
                } else {
                    MAX_BACKUP_SETTINGS_BYTES
                }
                extractBackupEntryAtomically(
                    zip, target, maxBytes,
                    requireSqliteHeader = entry.name == "cleanpipe.db"
                )
            }
            zip.closeEntry()
            entry = zip.nextEntry
        }
    }
}

private const val MAX_BACKUP_ENTRIES = 1024
private const val MAX_BACKUP_SETTINGS_BYTES = 4L * 1024 * 1024
private const val MAX_BACKUP_DB_BYTES = 512L * 1024 * 1024
private val SQLITE_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.UTF_8)

private fun extractBackupEntryAtomically(
    input: InputStream,
    target: File,
    maxBytes: Long,
    requireSqliteHeader: Boolean
) {
    val dir = target.parentFile ?: throw IOException("Backup target has no directory: $target")
    dir.mkdirs()
    val temp = Files.createTempFile(dir.toPath(), "backup_extract_", ".tmp").toFile()
    try {
        var total = 0L
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        FileOutputStream(temp).use { out ->
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    throw IOException("Backup entry ${target.name} exceeds the size limit")
                }
                out.write(buffer, 0, read)
            }
        }
        if (requireSqliteHeader && !hasSqliteHeader(temp)) {
            throw IOException("Backup database entry is not a SQLite database")
        }
        try {
            Files.move(
                temp.toPath(), target.toPath(),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING
            )
        } catch (_: IOException) {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    } finally {
        runCatching { temp.delete() }
    }
}

private fun hasSqliteHeader(file: File): Boolean = runCatching {
    file.inputStream().use { input ->
        val header = ByteArray(SQLITE_HEADER.size)
        var read = 0
        while (read < header.size) {
            val n = input.read(header, read, header.size - read)
            if (n == -1) break
            read += n
        }
        read == header.size && header.contentEquals(SQLITE_HEADER)
    }
}.getOrDefault(false)
