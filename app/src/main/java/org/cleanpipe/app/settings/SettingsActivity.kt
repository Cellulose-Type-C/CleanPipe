package org.cleanpipe.app.settings

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.app.MainActivity
import org.cleanpipe.app.R
import org.cleanpipe.app.newui.uiTheme
import org.cleanpipe.app.ui.settings.AdvancedSettingsScreen
import org.cleanpipe.app.ui.settings.AppearanceSettingsScreen
import org.cleanpipe.app.ui.settings.BackupRestoreSettingsScreen
import org.cleanpipe.app.ui.settings.ContentSettingsScreen
import org.cleanpipe.app.ui.settings.DebugSettingsScreen
import org.cleanpipe.app.ui.settings.DownloadSettingsScreen
import org.cleanpipe.app.ui.settings.HistorySettingsScreen
import org.cleanpipe.app.ui.settings.NotificationChannelsScreen
import org.cleanpipe.app.ui.settings.NotificationsSettingsScreen
import org.cleanpipe.app.ui.settings.SettingsNavRow
import org.cleanpipe.app.ui.settings.SettingsRoute
import org.cleanpipe.app.ui.settings.SettingsSectionHeader
import org.cleanpipe.app.ui.settings.VideoAudioSettingsScreen
import org.cleanpipe.app.ui.settings.YoutubeAccountSettingsScreen
import org.cleanpipe.app.ui.settings.buildSettingsSearchIndex
import org.cleanpipe.app.ui.settings.rememberPreferenceStore
import org.cleanpipe.app.util.NavigationHelper
import org.cleanpipe.app.util.ThemeHelper
import org.cleanpipe.ui.components.Divider
import org.cleanpipe.ui.components.IconAction
import org.cleanpipe.ui.components.ScreenTopBar
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.ui.theme.UiScreenTheme
import org.cleanpipe.ui.theme.themeAccent

/**
 * Jetpack Compose host for all application settings, replacing legacy PreferenceFragments
 * and PreferenceSearchFragment.
 */
class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(ThemeHelper.getSettingsThemeStyle(this))
        ThemeHelper.applyAccent(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            UiScreenTheme(uiTheme(this), themeAccent(this)) {
                SettingsHost(
                    activity = this,
                    onClose = ::finish
                )
            }
        }
    }
}

@Composable
private fun SettingsHost(
    activity: SettingsActivity,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalUiColors.current
    val store = rememberPreferenceStore()
    val backStack = remember { mutableStateListOf(SettingsRoute.MAIN) }
    val currentRoute = backStack.last()

    var searchActive by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val searchIndex = remember(context) { buildSettingsSearchIndex(context) }

    fun navigateTo(route: SettingsRoute) {
        if (backStack.last() != route) {
            backStack.add(route)
        }
    }

    fun popBack() {
        if (searchActive) {
            searchActive = false
            searchQuery = ""
        } else if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
        } else {
            onClose()
        }
    }

    BackHandler(enabled = searchActive || backStack.size > 1) {
        popBack()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.page)
            .systemBarsPadding()
    ) {
        if (searchActive && currentRoute == SettingsRoute.MAIN) {
            SettingsSearchTopBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                onClose = {
                    searchActive = false
                    searchQuery = ""
                }
            )
        } else {
            ScreenTopBar(
                title = stringResource(currentRoute.titleRes),
                onBack = ::popBack
            ) {
                if (currentRoute == SettingsRoute.MAIN) {
                    IconAction(
                        icon = UiIcons.Search,
                        description = stringResource(R.string.search),
                        tint = colors.textPrimary,
                        onClick = { searchActive = true }
                    )
                }
            }
        }

        if (searchActive && currentRoute == SettingsRoute.MAIN) {
            Divider()
            val filtered = remember(searchQuery, searchIndex) {
                val q = searchQuery.trim()
                if (q.isEmpty()) {
                    searchIndex
                } else {
                    searchIndex.filter {
                        it.title.contains(q, ignoreCase = true) ||
                            it.summary?.contains(q, ignoreCase = true) == true ||
                            it.category.contains(q, ignoreCase = true)
                    }
                }
            }

            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(filtered) { item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) {
                                searchActive = false
                                searchQuery = ""
                                navigateTo(item.route)
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = item.title,
                            color = colors.textPrimary,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        if (!item.summary.isNullOrBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = item.summary,
                                color = colors.textSecondary,
                                fontSize = 13.sp
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.category,
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        } else {
            when (currentRoute) {
                SettingsRoute.MAIN -> MainSettingsScreen(
                    onNavigate = ::navigateTo,
                    onOpenAbout = { NavigationHelper.openAbout(activity) }
                )

                SettingsRoute.YOUTUBE_ACCOUNT -> YoutubeAccountSettingsScreen(store)

                SettingsRoute.CONTENT -> ContentSettingsScreen(store)

                SettingsRoute.APPEARANCE -> AppearanceSettingsScreen(store, activity)

                SettingsRoute.NOTIFICATIONS -> NotificationsSettingsScreen(
                    store = store,
                    onOpenChannels = { navigateTo(SettingsRoute.NOTIFICATION_CHANNELS) }
                )

                SettingsRoute.NOTIFICATION_CHANNELS -> NotificationChannelsScreen(store)

                SettingsRoute.VIDEO_AUDIO -> VideoAudioSettingsScreen(store)

                SettingsRoute.DOWNLOADS -> DownloadSettingsScreen(store)

                SettingsRoute.HISTORY -> HistorySettingsScreen(store)

                SettingsRoute.BACKUP_RESTORE -> BackupRestoreSettingsScreen(store, activity)

                SettingsRoute.ADVANCED -> AdvancedSettingsScreen(store)

                SettingsRoute.DEBUG -> DebugSettingsScreen(store, activity)
            }
        }
    }
}

@Composable
private fun SettingsSearchTopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit
) {
    val colors = LocalUiColors.current
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 4.dp)
    ) {
        IconAction(
            icon = UiIcons.Back,
            description = stringResource(R.string.cancel),
            tint = colors.textPrimary,
            onClick = onClose
        )
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(
                color = colors.textPrimary,
                fontSize = 16.sp
            ),
            cursorBrush = SolidColor(colors.textPrimary),
            decorationBox = { innerTextField ->
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.search),
                        color = colors.textTertiary,
                        fontSize = 16.sp
                    )
                }
                innerTextField()
            },
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
                .focusRequester(focusRequester)
        )
        if (query.isNotEmpty()) {
            IconAction(
                icon = UiIcons.Close,
                description = stringResource(R.string.clear),
                tint = colors.textSecondary,
                onClick = { onQueryChange("") }
            )
        }
    }
}

@Composable
private fun MainSettingsScreen(
    onNavigate: (SettingsRoute) -> Unit,
    onOpenAbout: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        SettingsSectionHeader(stringResource(R.string.settings_section_account))
        SettingsNavRow(
            title = stringResource(R.string.youtube_account_settings_title),
            icon = UiIcons.Person,
            onClick = { onNavigate(SettingsRoute.YOUTUBE_ACCOUNT) }
        )
        SettingsNavRow(
            title = stringResource(R.string.homepage_content),
            icon = UiIcons.Compass,
            onClick = { onNavigate(SettingsRoute.CONTENT) }
        )
        SettingsNavRow(
            title = stringResource(R.string.settings_category_appearance_title),
            icon = UiIcons.Sliders,
            onClick = { onNavigate(SettingsRoute.APPEARANCE) }
        )
        SettingsNavRow(
            title = stringResource(R.string.notifications),
            icon = UiIcons.Bell,
            onClick = { onNavigate(SettingsRoute.NOTIFICATIONS) }
        )
        SettingsNavRow(
            title = stringResource(R.string.settings_category_history_title),
            icon = UiIcons.History,
            onClick = { onNavigate(SettingsRoute.HISTORY) }
        )
        SettingsNavRow(
            title = stringResource(R.string.settings_category_backup_restore_title),
            icon = UiIcons.ImportExport,
            onClick = { onNavigate(SettingsRoute.BACKUP_RESTORE) }
        )

        Spacer(Modifier.height(10.dp))
        Divider()
        SettingsSectionHeader(stringResource(R.string.settings_section_video_audio))
        SettingsNavRow(
            title = stringResource(R.string.settings_category_video_audio_title),
            icon = UiIcons.PlayOutline,
            onClick = { onNavigate(SettingsRoute.VIDEO_AUDIO) }
        )
        SettingsNavRow(
            title = stringResource(R.string.settings_category_downloads_title),
            icon = UiIcons.Download,
            onClick = { onNavigate(SettingsRoute.DOWNLOADS) }
        )

        Spacer(Modifier.height(10.dp))
        Divider()
        SettingsSectionHeader(stringResource(R.string.settings_section_help_info))
        SettingsNavRow(
            title = stringResource(R.string.advanced_settings),
            icon = UiIcons.Settings,
            onClick = { onNavigate(SettingsRoute.ADVANCED) }
        )
        if (MainActivity.DEBUG) {
            SettingsNavRow(
                title = stringResource(R.string.settings_category_debug_title),
                icon = UiIcons.Error,
                onClick = { onNavigate(SettingsRoute.DEBUG) }
            )
        }
        SettingsNavRow(
            title = stringResource(R.string.settings_about_title),
            icon = UiIcons.About,
            onClick = onOpenAbout
        )

        Spacer(Modifier.height(24.dp))
    }
}
