package org.cleanpipe.app.ui.settings

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.grack.nanojson.JsonParserException
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.cleanpipe.app.DownloaderImpl
import org.cleanpipe.app.NewPipeDatabase
import org.cleanpipe.app.R
import org.cleanpipe.app.database.subscription.NotificationMode
import org.cleanpipe.app.database.subscription.SubscriptionEntity
import org.cleanpipe.app.error.ErrorInfo
import org.cleanpipe.app.error.ErrorUtil
import org.cleanpipe.app.error.ReCaptchaActivity
import org.cleanpipe.app.error.UserAction
import org.cleanpipe.app.local.feed.notifications.NotificationHelper
import org.cleanpipe.app.local.feed.notifications.NotificationWorker
import org.cleanpipe.app.local.feed.notifications.ScheduleOptions
import org.cleanpipe.app.local.history.HistoryRecordManager
import org.cleanpipe.app.local.subscription.SubscriptionManager
import org.cleanpipe.app.newui.uiTheme
import org.cleanpipe.app.settings.NewPipeSettings
import org.cleanpipe.app.settings.export.BackupFileLocator
import org.cleanpipe.app.settings.export.ImportExportManager
import org.cleanpipe.app.streams.io.NoFileManagerSafeGuard
import org.cleanpipe.app.streams.io.StoredDirectoryHelper
import org.cleanpipe.app.streams.io.StoredFileHelper
import org.cleanpipe.app.util.InfoCache
import org.cleanpipe.app.util.NavigationHelper
import org.cleanpipe.app.util.ZipHelper
import org.cleanpipe.app.youtubeaccount.YoutubeAccountManager
import org.cleanpipe.app.youtubeaccount.YoutubeAccounts
import org.cleanpipe.app.youtubeaccount.YoutubeDiagnosticsLog
import org.cleanpipe.app.youtubeaccount.YoutubeLoginActivity
import org.cleanpipe.ui.components.Avatar
import org.cleanpipe.ui.components.ConfirmDialog
import org.cleanpipe.ui.components.InfoBanner
import org.cleanpipe.ui.components.InfoboxDoodle
import org.cleanpipe.ui.components.showInfoBoxDialog
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons

private const val ZIP_MIME_TYPE = "application/zip"

@Composable
internal fun DownloadSettingsScreen(store: PreferenceStore) {
    val context = store.context
    var messageDialog by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    fun handlePathResult(uri: Uri?, keyRes: Int) {
        if (uri == null) {
            messageDialog = R.string.general_error to R.string.invalid_directory
            return
        }
        val finalUri = if (!ContentResolver.SCHEME_FILE.equals(uri.scheme, ignoreCase = true)) {
            try {
                context.grantUriPermission(
                    context.packageName,
                    uri,
                    StoredDirectoryHelper.PERMISSION_FLAGS
                )
                val mainStorage = StoredDirectoryHelper(context, uri, null)
                if (!mainStorage.canWrite()) {
                    throw IOException("No write permissions on $uri")
                }
                uri
            } catch (_: IOException) {
                messageDialog = R.string.general_error to R.string.no_available_dir
                return
            }
        } else {
            val target = File(uri.path ?: uri.toString())
            if (!target.canWrite()) {
                messageDialog = R.string.download_to_sdcard_error_title to R.string.download_to_sdcard_error_message
                return
            }
            Uri.fromFile(target)
        }
        store.putString(keyRes, finalUri.toString())
    }

    val videoPathLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            handlePathResult(result.data?.data, R.string.download_path_video_key)
        }
    }
    val audioPathLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            handlePathResult(result.data?.data, R.string.download_path_audio_key)
        }
    }

    fun pathSummary(keyRes: Int, defaultRes: Int): String {
        val raw = store.getString(keyRes, "")
        val uri = Uri.parse(raw)
        if (uri == Uri.EMPTY) return context.getString(defaultRes)
        return if (ContentResolver.SCHEME_FILE == uri.scheme) {
            uri.path ?: uri.toString()
        } else {
            uri.toString()
        }
    }

    val storageAsk = store.getBoolean(R.string.downloads_storage_ask, false)
    val useSaf = NewPipeSettings.useStorageAccessFramework(context)
    val isQPlus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        SettingsActionRow(
            title = stringResource(R.string.download_path_title),
            summary = pathSummary(R.string.download_path_video_key, R.string.download_path_summary),
            enabled = !storageAsk,
            onClick = {
                NoFileManagerSafeGuard.launchSafe(
                    videoPathLauncher,
                    StoredDirectoryHelper.getPicker(context),
                    "DownloadSettings",
                    context
                )
            }
        )
        SettingsActionRow(
            title = stringResource(R.string.download_path_audio_title),
            summary = pathSummary(R.string.download_path_audio_key, R.string.download_path_audio_summary),
            enabled = !storageAsk,
            onClick = {
                NoFileManagerSafeGuard.launchSafe(
                    audioPathLauncher,
                    StoredDirectoryHelper.getPicker(context),
                    "DownloadSettings",
                    context
                )
            }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.downloads_storage_ask_title),
            summary = stringResource(
                if (isQPlus) R.string.downloads_storage_ask_summary_no_saf_notice else R.string.downloads_storage_ask_summary
            ),
            checked = storageAsk,
            onCheckedChange = { store.putBoolean(R.string.downloads_storage_ask, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.downloads_storage_use_saf_title),
            summary = stringResource(
                if (isQPlus) R.string.downloads_storage_use_saf_summary_api_29 else R.string.downloads_storage_use_saf_summary
            ),
            checked = useSaf,
            enabled = !isQPlus,
            onCheckedChange = { checked ->
                store.putBoolean(R.string.storage_use_saf, checked)
                if (!checked) {
                    NewPipeSettings.saveDefaultVideoDownloadDirectory(context)
                    NewPipeSettings.saveDefaultAudioDownloadDirectory(context)
                } else {
                    store.putString(R.string.download_path_video_key, null)
                    store.putString(R.string.download_path_audio_key, null)
                }
            }
        )
        SettingsSingleChoiceRow(
            title = stringResource(R.string.settings_file_charset_title),
            entries = stringArrayResource(R.array.settings_filename_charset_name).toList(),
            values = stringArrayResource(R.array.settings_filename_charset).toList(),
            selectedValue = store.getString(R.string.settings_file_charset_key, R.string.default_file_charset_value),
            doodle = InfoboxDoodle.DOWNLOADS,
            onValueSelected = { store.putString(R.string.settings_file_charset_key, it) }
        )
        SettingsEditTextRow(
            title = stringResource(R.string.settings_file_replacement_character_title),
            summary = stringResource(R.string.settings_file_replacement_character_summary),
            value = store.getString(
                R.string.settings_file_replacement_character_key,
                R.string.settings_file_replacement_character_default_value
            ),
            doodle = InfoboxDoodle.DOWNLOADS,
            onValueSaved = { store.putString(R.string.settings_file_replacement_character_key, it) }
        )
        SettingsSingleChoiceRow(
            title = stringResource(R.string.max_retry_msg),
            summary = stringResource(R.string.max_retry_desc),
            entries = stringArrayResource(R.array.downloads_maximum_retry_list).toList(),
            values = stringArrayResource(R.array.downloads_maximum_retry_list).toList(),
            selectedValue = store.getString(R.string.downloads_maximum_retry, R.string.downloads_maximum_retry_default),
            useSelectedSummary = false,
            doodle = InfoboxDoodle.DOWNLOADS,
            onValueSelected = { store.putString(R.string.downloads_maximum_retry, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.pause_downloads_on_mobile),
            summary = stringResource(R.string.pause_downloads_on_mobile_desc),
            checked = store.getBoolean(R.string.downloads_cross_network, false),
            onCheckedChange = { store.putBoolean(R.string.downloads_cross_network, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.enable_queue_limit),
            summary = stringResource(R.string.enable_queue_limit_desc),
            checked = store.getBoolean(R.string.downloads_queue_limit, true),
            onCheckedChange = { store.putBoolean(R.string.downloads_queue_limit, it) }
        )

        Spacer(Modifier.height(24.dp))
    }

    messageDialog?.let { (titleRes, msgRes) ->
        ConfirmDialog(
            title = stringResource(titleRes),
            message = stringResource(msgRes),
            confirmLabel = stringResource(R.string.ok),
            onConfirm = { messageDialog = null },
            onDismiss = { messageDialog = null }
        )
    }
}

private enum class HistoryClearDialog {
    WATCH_HISTORY,
    SEARCH_HISTORY,
    PLAYBACK_STATES
}

@Composable
internal fun HistorySettingsScreen(store: PreferenceStore) {
    val context = store.context
    val scope = rememberCoroutineScope()
    val recordManager = remember(context) { HistoryRecordManager(context) }
    var hasCookies by remember {
        mutableStateOf(ReCaptchaActivity.loadCookies(context) != null)
    }
    var confirmDialog by remember { mutableStateOf<HistoryClearDialog?>(null) }

    val watchHistoryEnabled = store.getBoolean(R.string.enable_watch_history_key, true)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        SettingsSwitchRow(
            title = stringResource(R.string.enable_watch_history_title),
            summary = stringResource(R.string.enable_watch_history_summary),
            checked = watchHistoryEnabled,
            onCheckedChange = { store.putBoolean(R.string.enable_watch_history_key, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.enable_playback_resume_title),
            summary = stringResource(R.string.enable_playback_resume_summary),
            checked = store.getBoolean(R.string.enable_playback_resume_key, true),
            enabled = watchHistoryEnabled,
            onCheckedChange = { store.putBoolean(R.string.enable_playback_resume_key, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.enable_search_history_title),
            summary = stringResource(R.string.enable_search_history_summary),
            checked = store.getBoolean(R.string.enable_search_history_key, true),
            onCheckedChange = { store.putBoolean(R.string.enable_search_history_key, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.enable_playback_state_lists_title),
            summary = stringResource(R.string.enable_playback_state_lists_summary),
            checked = store.getBoolean(R.string.enable_playback_state_lists_key, true),
            enabled = watchHistoryEnabled,
            onCheckedChange = { store.putBoolean(R.string.enable_playback_state_lists_key, it) }
        )

        SettingsCategoryHeader(stringResource(R.string.settings_category_clear_data_title))

        SettingsActionRow(
            title = stringResource(R.string.clear_views_history_title),
            summary = stringResource(R.string.clear_views_history_summary),
            onClick = { confirmDialog = HistoryClearDialog.WATCH_HISTORY }
        )
        SettingsActionRow(
            title = stringResource(R.string.clear_search_history_title),
            summary = stringResource(R.string.clear_search_history_summary),
            onClick = { confirmDialog = HistoryClearDialog.SEARCH_HISTORY }
        )
        SettingsActionRow(
            title = stringResource(R.string.clear_playback_states_title),
            summary = stringResource(R.string.clear_playback_states_summary),
            onClick = { confirmDialog = HistoryClearDialog.PLAYBACK_STATES }
        )
        SettingsActionRow(
            title = stringResource(R.string.metadata_cache_wipe_title),
            summary = stringResource(R.string.metadata_cache_wipe_summary),
            onClick = {
                InfoCache.getInstance().clearCache()
                Toast.makeText(context, R.string.metadata_cache_wipe_complete_notice, Toast.LENGTH_SHORT).show()
            }
        )
        SettingsActionRow(
            title = stringResource(R.string.clear_cookie_title),
            summary = stringResource(R.string.clear_cookie_summary),
            enabled = hasCookies,
            onClick = {
                ReCaptchaActivity.clearCookies(context)
                DownloaderImpl.getInstance().setCookie(ReCaptchaActivity.RECAPTCHA_COOKIES_KEY, null)
                Toast.makeText(context, R.string.recaptcha_cookies_cleared, Toast.LENGTH_SHORT).show()
                hasCookies = false
            }
        )

        Spacer(Modifier.height(24.dp))
    }

    when (confirmDialog) {
        HistoryClearDialog.WATCH_HISTORY -> ConfirmDialog(
            title = stringResource(R.string.delete_view_history_alert),
            message = "",
            confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                confirmDialog = null
                scope.launch {
                    runCatching {
                        recordManager.deleteCompleteStreamStateHistory()
                        recordManager.deleteWholeStreamHistory()
                        recordManager.removeOrphanedRecords()
                    }.onSuccess {
                        Toast.makeText(context, R.string.watch_history_deleted, Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        ErrorUtil.openActivity(
                            context,
                            ErrorInfo(it, UserAction.DELETE_FROM_HISTORY, "Delete watch history")
                        )
                    }
                }
            },
            onDismiss = { confirmDialog = null }
        )

        HistoryClearDialog.PLAYBACK_STATES -> ConfirmDialog(
            title = stringResource(R.string.delete_playback_states_alert),
            message = "",
            confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                confirmDialog = null
                scope.launch {
                    runCatching {
                        recordManager.deleteCompleteStreamStateHistory()
                    }.onSuccess {
                        Toast.makeText(context, R.string.watch_history_states_deleted, Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        ErrorUtil.openActivity(
                            context,
                            ErrorInfo(it, UserAction.DELETE_FROM_HISTORY, "Delete playback states")
                        )
                    }
                }
            },
            onDismiss = { confirmDialog = null }
        )

        HistoryClearDialog.SEARCH_HISTORY -> ConfirmDialog(
            title = stringResource(R.string.delete_search_history_alert),
            message = "",
            confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                confirmDialog = null
                scope.launch {
                    runCatching {
                        recordManager.deleteCompleteSearchHistory()
                    }.onSuccess {
                        Toast.makeText(context, R.string.search_history_deleted, Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        ErrorUtil.openActivity(
                            context,
                            ErrorInfo(it, UserAction.DELETE_FROM_HISTORY, "Delete search history")
                        )
                    }
                }
            },
            onDismiss = { confirmDialog = null }
        )

        null -> Unit
    }
}

@Composable
internal fun BackupRestoreSettingsScreen(
    store: PreferenceStore,
    activity: Activity?
) {
    val context = store.context
    val scope = rememberCoroutineScope()
    val manager = remember(context) { ImportExportManager(BackupFileLocator(context)) }
    val dateFormat = remember { SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US) }

    var pendingImport by remember { mutableStateOf<Pair<StoredFileHelper, Uri>?>(null) }
    var pendingPrefsImport by remember { mutableStateOf<Triple<StoredFileHelper, Uri, Boolean>?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }

    fun finishImport(importDataUri: Uri) {
        store.putString(R.string.import_export_data_path, importDataUri.toString())
        if (activity != null) {
            NavigationHelper.restartApp(activity)
        }
    }

    fun cleanImport(prefs: android.content.SharedPreferences) {
        val tunnelingKey = context.getString(R.string.disable_media_tunneling_key)
        val automaticTunnelingKey = context.getString(R.string.disabled_media_tunneling_automatically_key)
        if (prefs.getInt(automaticTunnelingKey, -1) == 1 && prefs.getBoolean(tunnelingKey, false)) {
            prefs.edit {
                putInt(automaticTunnelingKey, -1)
                putBoolean(tunnelingKey, false)
            }
            NewPipeSettings.setMediaTunneling(context)
        }
    }

    fun performImport(file: StoredFileHelper, importDataUri: Uri) {
        if (!ZipHelper.isValidZipFile(file)) {
            Toast.makeText(context, R.string.no_valid_zip_file, Toast.LENGTH_SHORT).show()
            return
        }
        try {
            manager.ensureDbDirectoryExists()
            if (!manager.extractDb(file)) {
                Toast.makeText(context, R.string.could_not_import_all_files, Toast.LENGTH_LONG).show()
            }
            val hasJsonPrefs = manager.exportHasJsonPrefs(file)
            if (hasJsonPrefs || manager.exportHasSerializedPrefs(file)) {
                pendingPrefsImport = Triple(file, importDataUri, hasJsonPrefs)
            } else {
                finishImport(importDataUri)
            }
        } catch (e: Exception) {
            ErrorUtil.showUiErrorSnackbar(context, "Importing database and settings", e)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val dataUri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && dataUri != null) {
            val file = StoredFileHelper(context, dataUri, ZIP_MIME_TYPE)
            pendingImport = file to dataUri
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val dataUri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && dataUri != null) {
            val file = StoredFileHelper(context, dataUri, ZIP_MIME_TYPE)
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        NewPipeDatabase.getInstance(context.applicationContext)
                        NewPipeDatabase.checkpoint()
                        manager.exportDatabase(store.prefs, file)
                    }
                    store.putString(R.string.import_export_data_path, dataUri.toString())
                    Toast.makeText(context, R.string.export_complete_toast, Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    ErrorUtil.showUiErrorSnackbar(context, "Exporting database and settings", e)
                }
            }
        }
    }

    val savedPath = store.getString(R.string.import_export_data_path, "").takeIf { it.isNotBlank() }?.let(Uri::parse)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        SettingsActionRow(
            title = stringResource(R.string.import_data_title),
            summary = stringResource(R.string.import_data_summary),
            onClick = {
                NoFileManagerSafeGuard.launchSafe(
                    importLauncher,
                    StoredFileHelper.getPicker(context, ZIP_MIME_TYPE, savedPath),
                    "BackupRestore",
                    context
                )
            }
        )
        SettingsActionRow(
            title = stringResource(R.string.export_data_title),
            summary = stringResource(R.string.export_data_summary),
            onClick = {
                NoFileManagerSafeGuard.launchSafe(
                    exportLauncher,
                    StoredFileHelper.getNewPicker(
                        context,
                        "CleanPipeData-${dateFormat.format(Date())}.zip",
                        ZIP_MIME_TYPE,
                        savedPath
                    ),
                    "BackupRestore",
                    context
                )
            }
        )
        SettingsActionRow(
            title = stringResource(R.string.reset_settings_title),
            summary = stringResource(R.string.reset_settings_summary),
            onClick = { showResetConfirm = true }
        )

        Spacer(Modifier.height(24.dp))
    }

    pendingImport?.let { (file, uri) ->
        ConfirmDialog(
            title = stringResource(R.string.override_current_data),
            message = "",
            confirmLabel = stringResource(R.string.ok),
            onConfirm = {
                pendingImport = null
                performImport(file, uri)
            },
            onDismiss = { pendingImport = null }
        )
    }

    pendingPrefsImport?.let { (file, uri, hasJsonPrefs) ->
        ConfirmDialog(
            title = stringResource(R.string.import_settings),
            message = if (hasJsonPrefs) "" else stringResource(R.string.import_settings_vulnerable_format),
            confirmLabel = stringResource(R.string.ok),
            onConfirm = {
                pendingPrefsImport = null
                try {
                    if (hasJsonPrefs) {
                        manager.loadJsonPrefs(file, store.prefs)
                    } else {
                        @Suppress("DEPRECATION")
                        manager.loadSerializedPrefs(file, store.prefs)
                    }
                    cleanImport(store.prefs)
                } catch (e: Exception) {
                    if (e is IOException || e is ClassNotFoundException || e is JsonParserException) {
                        ErrorUtil.createNotification(
                            context,
                            ErrorInfo(e, UserAction.DATABASE_IMPORT_EXPORT, "Importing preferences")
                        )
                    } else {
                        throw e
                    }
                } finally {
                    finishImport(uri)
                }
            },
            onDismiss = {
                pendingPrefsImport = null
                finishImport(uri)
            }
        )
    }

    if (showResetConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.reset_settings_title),
            message = stringResource(R.string.reset_all_settings),
            confirmLabel = stringResource(R.string.ok),
            onConfirm = {
                showResetConfirm = false
                store.prefs.edit { clear() }
                if (activity != null) {
                    NavigationHelper.restartApp(activity)
                }
            },
            onDismiss = { showResetConfirm = false }
        )
    }
}

@Composable
internal fun YoutubeAccountSettingsScreen(store: PreferenceStore) {
    val context = store.context
    val state by YoutubeAccounts.manager.state.collectAsStateWithLifecycle()

    val (statusTitle, statusSummary) = when (val s = state) {
        YoutubeAccountManager.State.SignedOut ->
            stringResource(R.string.youtube_account_status_signed_out) to
                stringResource(R.string.youtube_account_status_signed_out_summary)

        is YoutubeAccountManager.State.SignedIn ->
            (
                s.name?.let { stringResource(R.string.youtube_account_status_signed_in, it) }
                    ?: stringResource(R.string.youtube_account_status_signed_in_no_name)
                ) to s.handle

        is YoutubeAccountManager.State.SessionExpired ->
            stringResource(R.string.youtube_account_status_expired) to
                stringResource(R.string.youtube_account_status_expired_summary)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        SettingsCategoryHeader(stringResource(R.string.youtube_account_settings_title))

        SettingsActionRow(
            title = statusTitle,
            summary = statusSummary,
            enabled = false,
            onClick = {}
        )
        if (state !is YoutubeAccountManager.State.SignedIn) {
            SettingsActionRow(
                title = stringResource(R.string.youtube_account_sign_in),
                onClick = { context.startActivity(Intent(context, YoutubeLoginActivity::class.java)) }
            )
        }
        if (state !is YoutubeAccountManager.State.SignedOut) {
            SettingsActionRow(
                title = stringResource(R.string.youtube_account_sign_out),
                onClick = {
                    showInfoBoxDialog(
                        context = context,
                        theme = uiTheme(context),
                        title = context.getString(R.string.youtube_account_sign_out),
                        message = context.getString(R.string.youtube_account_sign_out_confirm),
                        primaryLabel = context.getString(R.string.youtube_account_sign_out),
                        onPrimary = {
                            val appContext = context.applicationContext
                            thread(name = "YouTubeSignOut") {
                                YoutubeAccounts.manager.signOut()
                                android.os.Handler(appContext.mainLooper).post {
                                    Toast.makeText(
                                        appContext,
                                        R.string.youtube_account_signed_out_toast,
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        doodle = InfoboxDoodle.SIGN_IN,
                        secondaryLabel = context.getString(android.R.string.cancel)
                    )
                }
            )
        }
        SettingsActionRow(
            title = stringResource(R.string.youtube_account_diagnostics_title),
            summary = stringResource(R.string.youtube_account_diagnostics_summary),
            onClick = {
                val log = YoutubeDiagnosticsLog.instance
                val diagnosticsText = log.text().ifEmpty {
                    context.getString(R.string.youtube_account_diagnostics_empty)
                }
                showInfoBoxDialog(
                    context = context,
                    theme = uiTheme(context),
                    title = context.getString(R.string.youtube_account_diagnostics_title),
                    message = null,
                    primaryLabel = context.getString(R.string.youtube_account_diagnostics_copy),
                    onPrimary = {
                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                        clipboard.setPrimaryClip(
                            ClipData.newPlainText(
                                context.getString(R.string.youtube_account_diagnostics_title),
                                log.text()
                            )
                        )
                        Toast.makeText(context, R.string.youtube_account_diagnostics_copied, Toast.LENGTH_SHORT).show()
                    },
                    doodle = InfoboxDoodle.DIAGNOSTICS,
                    secondaryLabel = context.getString(R.string.youtube_account_close),
                    neutralLabel = context.getString(R.string.youtube_account_diagnostics_clear),
                    onNeutral = { log.clear() },
                    dismissOnNeutral = true,
                    codeBlock = diagnosticsText
                )
            }
        )
        SettingsActionRow(
            title = stringResource(R.string.youtube_account_about_title),
            summary = stringResource(R.string.youtube_account_about_summary),
            enabled = false,
            onClick = {}
        )

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
internal fun NotificationsSettingsScreen(
    store: PreferenceStore,
    onOpenChannels: () -> Unit
) {
    val context = store.context
    val deviceEnabled = NotificationHelper.areNotificationsEnabledOnDevice(context)
    val inAppEnabled = store.getBoolean(R.string.enable_streams_notifications, false)
    val (intervalEntries, intervalValues) = remember(context) {
        durationEntries(
            context,
            R.array.streams_notifications_interval_description,
            R.array.streams_notifications_interval_values
        )
    }

    val subscriptionManager = remember(context) { SubscriptionManager(context) }
    val subscriptions by remember(subscriptionManager) {
        subscriptionManager.subscriptions()
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val channelsSummary = remember(subscriptions) {
        val enabledCount = subscriptions.count { it.notificationMode != NotificationMode.DISABLED }
        "$enabledCount/${subscriptions.size}"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        if (!deviceEnabled) {
            InfoBanner(
                icon = UiIcons.Bell,
                title = stringResource(R.string.notifications_disabled),
                message = null,
                actionLabel = stringResource(R.string.settings),
                onAction = { NotificationHelper.openNewPipeSystemNotificationSettings(context) },
                modifier = Modifier.padding(16.dp)
            )
        }

        SettingsSwitchRow(
            title = stringResource(R.string.enable_streams_notifications_title),
            summary = stringResource(R.string.enable_streams_notifications_summary),
            checked = inAppEnabled,
            enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU || deviceEnabled,
            onCheckedChange = { enabled ->
                store.putBoolean(R.string.enable_streams_notifications, enabled)
                if (enabled) {
                    NotificationWorker.schedule(context)
                } else {
                    NotificationWorker.cancel(context)
                }
            }
        )
        SettingsSingleChoiceRow(
            title = stringResource(R.string.streams_notifications_interval_title),
            entries = intervalEntries,
            values = intervalValues,
            selectedValue = store.getString(
                R.string.streams_notifications_interval_key,
                R.string.streams_notifications_interval_default
            ),
            enabled = inAppEnabled,
            doodle = InfoboxDoodle.NOTIFICATIONS,
            onValueSelected = {
                store.putString(R.string.streams_notifications_interval_key, it)
                NotificationWorker.schedule(context, ScheduleOptions.from(context), true)
            }
        )
        SettingsSingleChoiceRow(
            title = stringResource(R.string.streams_notifications_network_title),
            entries = stringArrayResource(R.array.streams_notifications_network_description).toList(),
            values = stringArrayResource(R.array.streams_notifications_network_values).toList(),
            selectedValue = store.getString(
                R.string.streams_notifications_network_key,
                R.string.streams_notifications_network_default
            ),
            enabled = inAppEnabled,
            doodle = InfoboxDoodle.NOTIFICATIONS,
            onValueSelected = {
                store.putString(R.string.streams_notifications_network_key, it)
                NotificationWorker.schedule(context, ScheduleOptions.from(context), true)
            }
        )
        SettingsNavRow(
            title = stringResource(R.string.channels),
            summary = channelsSummary,
            showChevron = true,
            onClick = { if (inAppEnabled) onOpenChannels() }
        )

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
internal fun NotificationChannelsScreen(store: PreferenceStore) {
    val context = store.context
    val colors = LocalUiColors.current
    val scope = rememberCoroutineScope()
    val subscriptionManager = remember(context) { SubscriptionManager(context) }
    val subscriptions by remember(subscriptionManager) {
        subscriptionManager.subscriptions()
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    if (subscriptions.isEmpty()) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Text(
                text = stringResource(R.string.no_channel_subscribed_yet),
                color = colors.textSecondary,
                fontSize = 15.sp
            )
        }
        return
    }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(subscriptions, key = { it.uid }) { sub: SubscriptionEntity ->
            val enabled = sub.notificationMode != NotificationMode.DISABLED
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Switch) {
                        val url = sub.url ?: return@clickable
                        val newMode = if (enabled) NotificationMode.DISABLED else NotificationMode.ENABLED
                        scope.launch {
                            subscriptionManager.updateNotificationMode(sub.serviceId, url, newMode)
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Avatar(sub.avatarUrl, sub.name.orEmpty(), 36.dp)
                Text(
                    text = sub.name.orEmpty(),
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = enabled,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.page,
                        checkedTrackColor = colors.textPrimary,
                        uncheckedThumbColor = colors.textSecondary,
                        uncheckedTrackColor = colors.chip
                    )
                )
            }
        }
    }
}

@Composable
internal fun AdvancedSettingsScreen(store: PreferenceStore) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        SettingsCategoryHeader(stringResource(R.string.settings_category_external_players_title))

        SettingsSingleChoiceRow(
            title = stringResource(R.string.preferred_open_action_settings_title),
            summary = stringResource(R.string.preferred_open_action_settings_summary),
            entries = stringArrayResource(R.array.preferred_open_action_description_list).toList(),
            values = stringArrayResource(R.array.preferred_open_action_values_list).toList(),
            selectedValue = store.getString(R.string.preferred_open_action_key, R.string.preferred_open_action_default),
            useSelectedSummary = false,
            doodle = InfoboxDoodle.PLAYBACK,
            onValueSelected = { store.putString(R.string.preferred_open_action_key, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.use_external_video_player_title),
            summary = stringResource(R.string.use_external_video_player_summary),
            checked = store.getBoolean(R.string.use_external_video_player_key, false),
            onCheckedChange = { store.putBoolean(R.string.use_external_video_player_key, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.use_external_audio_player_title),
            checked = store.getBoolean(R.string.use_external_audio_player_key, false),
            onCheckedChange = { store.putBoolean(R.string.use_external_audio_player_key, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.show_play_with_kodi_title),
            summary = stringResource(R.string.show_play_with_kodi_summary),
            checked = store.getBoolean(R.string.show_play_with_kodi_key, false),
            onCheckedChange = { store.putBoolean(R.string.show_play_with_kodi_key, it) }
        )

        SettingsCategoryHeader(stringResource(R.string.settings_category_player_engine_title))

        SettingsSwitchRow(
            title = stringResource(R.string.ignore_hardware_media_buttons_title),
            summary = stringResource(R.string.ignore_hardware_media_buttons_summary),
            checked = store.getBoolean(R.string.ignore_hardware_media_buttons_key, false),
            onCheckedChange = { store.putBoolean(R.string.ignore_hardware_media_buttons_key, it) }
        )

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
internal fun DebugSettingsScreen(
    store: PreferenceStore,
    activity: FragmentActivity?
) {
    val context = store.context
    val leakCanaryInstance = remember {
        runCatching {
            Class.forName("org.cleanpipe.app.settings.DebugSettingsBVDLeakCanary")
                .getDeclaredConstructor()
                .newInstance()
        }.getOrNull()
    }
    val hasLeakCanary = leakCanaryInstance != null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        SettingsSwitchRow(
            title = stringResource(R.string.leakcanary),
            summary = stringResource(
                if (hasLeakCanary) R.string.enable_leak_canary_summary else R.string.leak_canary_not_available
            ),
            checked = store.getBoolean(R.string.allow_heap_dumping_key, false),
            enabled = hasLeakCanary,
            onCheckedChange = { store.putBoolean(R.string.allow_heap_dumping_key, it) }
        )
        SettingsActionRow(
            title = stringResource(R.string.show_memory_leaks),
            summary = if (hasLeakCanary) null else stringResource(R.string.leak_canary_not_available),
            enabled = hasLeakCanary,
            onClick = {
                runCatching {
                    val intent = leakCanaryInstance!!.javaClass
                        .getMethod("getNewLeakDisplayActivityIntent")
                        .invoke(leakCanaryInstance) as Intent
                    context.startActivity(intent)
                }
            }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.enable_disposed_exceptions_title),
            summary = stringResource(R.string.enable_disposed_exceptions_summary),
            checked = store.getBoolean(R.string.allow_disposed_exceptions_key, false),
            onCheckedChange = { store.putBoolean(R.string.allow_disposed_exceptions_key, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.show_original_time_ago_title),
            summary = stringResource(R.string.show_original_time_ago_summary),
            checked = store.getBoolean(R.string.show_original_time_ago_key, false),
            onCheckedChange = { store.putBoolean(R.string.show_original_time_ago_key, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.show_crash_the_player_title),
            summary = stringResource(R.string.show_crash_the_player_summary),
            checked = store.getBoolean(R.string.show_crash_the_player_key, false),
            onCheckedChange = { store.putBoolean(R.string.show_crash_the_player_key, it) }
        )
        SettingsActionRow(
            title = stringResource(R.string.check_new_streams),
            onClick = { NotificationWorker.runNow(context) }
        )
        SettingsActionRow(
            title = stringResource(R.string.crash_the_app),
            onClick = { throw RuntimeException("Dummy") }
        )
        SettingsActionRow(
            title = stringResource(R.string.show_error_snackbar),
            onClick = {
                if (activity != null) {
                    ErrorUtil.showUiErrorSnackbar(activity, "Dummy", RuntimeException("Dummy"))
                }
            }
        )
        SettingsActionRow(
            title = stringResource(R.string.create_error_notification),
            onClick = {
                ErrorUtil.createNotification(
                    context,
                    ErrorInfo(RuntimeException("Dummy"), UserAction.UI_ERROR, "Dummy")
                )
            }
        )

        Spacer(Modifier.height(24.dp))
    }
}
