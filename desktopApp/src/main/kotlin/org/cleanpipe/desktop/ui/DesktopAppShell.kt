package org.cleanpipe.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import org.cleanpipe.channel.ui.ChannelTab
import org.cleanpipe.desktop.DesktopAppServices
import org.cleanpipe.desktop.data.AppThemeMode
import org.cleanpipe.home.ui.ExploreTab
import org.cleanpipe.home.ui.HomeTab
import org.cleanpipe.library.ui.HistoryTab
import org.cleanpipe.library.ui.LibraryTab
import org.cleanpipe.library.ui.PlaylistTab
import org.cleanpipe.search.ui.SearchTab
import org.cleanpipe.subscriptions.ImportSource
import org.cleanpipe.subscriptions.ui.ChannelsTab
import org.cleanpipe.subscriptions.ui.GroupTab
import org.cleanpipe.subscriptions.ui.ImportTab
import org.cleanpipe.subscriptions.ui.SubscriptionsTab
import org.cleanpipe.ui.downloads.DownloadFooterBox
import org.cleanpipe.ui.downloads.DownloadSetupSheet
import org.cleanpipe.ui.downloads.DownloadsPage
import org.cleanpipe.ui.platform.DesktopNotifications
import org.cleanpipe.ui.platform.PlatformActivity
import org.cleanpipe.ui.platform.PlatformFragment
import org.cleanpipe.ui.platform.rememberPlatformContext
import org.cleanpipe.ui.playmode.PlayModeScreen
import org.cleanpipe.ui.theme.DEFAULT_ACCENT
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.ui.theme.UiScreenTheme
import org.cleanpipe.ui.theme.UiTheme
import org.cleanpipe.upnext.ui.UpNextTab
import org.cleanpipe.videopage.VideoPage

@Composable
internal fun DesktopAppShell(
    services: DesktopAppServices,
    onFullscreenChanged: (Boolean) -> Unit
) {
    val baseOwner = LocalViewModelStoreOwner.current
    val safeOwner = remember(baseOwner) {
        baseOwner?.let { owner ->
            object : ViewModelStoreOwner, HasDefaultViewModelProviderFactory {
                override val viewModelStore: ViewModelStore get() = owner.viewModelStore
                override val defaultViewModelProviderFactory: ViewModelProvider.Factory
                    get() = ViewModelProvider.NewInstanceFactory.instance
                override val defaultViewModelCreationExtras: CreationExtras
                    get() = (owner as? HasDefaultViewModelProviderFactory)?.defaultViewModelCreationExtras
                        ?: CreationExtras.Empty
            }
        }
    }
    if (safeOwner != null) {
        CompositionLocalProvider(LocalViewModelStoreOwner provides safeOwner) {
            DesktopAppShellContent(services, onFullscreenChanged)
        }
    } else {
        DesktopAppShellContent(services, onFullscreenChanged)
    }
}

@Composable
private fun DesktopAppShellContent(
    services: DesktopAppServices,
    onFullscreenChanged: (Boolean) -> Unit
) {
    val settings by services.settings.state.collectAsState()
    val uiTheme = when (settings.theme) {
        AppThemeMode.LIGHT -> UiTheme.LIGHT
        AppThemeMode.DARK -> UiTheme.DARK
        AppThemeMode.BLACK -> UiTheme.BLACK
    }
    val setupState by services.downloads.setupState.collectAsState()
    val footerState by services.downloads.footerState.collectAsState()

    var toastText by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        DesktopNotifications.messages.collect { msg ->
            toastText = msg
            delay(2_800L)
            if (toastText == msg) toastText = null
        }
    }

    var pageExpandFraction by remember { mutableStateOf(0f) }
    var miniPlayerShown by remember { mutableStateOf(false) }

    UiScreenTheme(uiTheme, DEFAULT_ACCENT) {
        val colors = LocalUiColors.current
        BoxWithConstraints(Modifier.fillMaxSize().background(colors.page)) {
            val wideLayout = maxWidth >= 880.dp

            Row(Modifier.fillMaxSize()) {
                if (wideLayout && (!miniPlayerShown || pageExpandFraction < 0.7f)) {
                    DesktopNavRail(
                        active = services.navigator.activeTab,
                        hasBackStack = services.navigator.backStack.isNotEmpty(),
                        onSelect = { tab -> services.navigator.selectTab(tab) },
                        onOpenSearch = {
                            services.navigator.push(DesktopRoute.Search(org.cleanpipe.extractor.ServiceList.YouTube.serviceId))
                        },
                        onOpenDownloads = { services.navigator.push(DesktopRoute.Downloads) },
                        onOpenSettings = { services.navigator.push(DesktopRoute.Settings) }
                    )
                }

                Box(Modifier.weight(1f).fillMaxHeight()) {
                    val playModel = services.playMode.model
                    val showDockedPlayBar = playModel.hasItem &&
                        !services.navigator.showPlayMode &&
                        pageExpandFraction < 0.7f

                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            MainRouteContent(services)
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = showDockedPlayBar,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            PlayModeMiniBar(
                                title = playModel.title,
                                uploader = playModel.uploader,
                                thumbnailUrl = playModel.thumbnailUrl,
                                playing = playModel.playing,
                                buffering = playModel.buffering,
                                positionMs = playModel.positionMs,
                                durationMs = playModel.durationMs,
                                onOpen = { services.navigator.showPlayMode = true },
                                onPlayPause = { services.playMode.actions.playPause() },
                                onClose = { services.playMode.actions.closeAndStop() }
                            )
                        }

                        footerState?.let { footer ->
                            Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                                DownloadFooterBox(
                                    state = footer,
                                    onConfirm = {},
                                    onCancel = { services.downloads.dismissFooter() },
                                    onOpen = { services.navigator.push(DesktopRoute.Downloads) },
                                    onDismiss = { services.downloads.dismissFooter() }
                                )
                            }
                        }

                        if (!wideLayout && (!miniPlayerShown || pageExpandFraction < 0.7f)) {
                            DesktopBottomBar(
                                active = services.navigator.activeTab,
                                onSelect = { tab -> services.navigator.selectTab(tab) }
                            )
                        }
                    }

                    // Video page and morphing floating mini-player
                    VideoPage.DesktopLayer(
                        miniBottomMargin = (if (!wideLayout) 76.dp else 16.dp) +
                            (if (showDockedPlayBar) 67.dp else 0.dp) +
                            (if (footerState != null) 72.dp else 0.dp),
                        accent = DEFAULT_ACCENT,
                        onFullscreenChanged = onFullscreenChanged,
                        onLayerChanged = { f, shown ->
                            pageExpandFraction = f
                            miniPlayerShown = shown
                        }
                    )
                }
            }

            // Download setup modal sheet
            setupState?.let { setup ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable { if (!setup.busy) services.downloads.closeSetup() },
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .clickable(enabled = false) {}
                    ) {
                        DownloadSetupSheet(
                            state = setup,
                            onSave = { id, fileName -> services.downloads.startSelected(id, fileName) },
                            onRetry = { services.downloads.retrySetup() },
                            onClose = { services.downloads.closeSetup() }
                        )
                    }
                }
            }

            // Play Mode full-screen overlay
            if (services.navigator.showPlayMode) {
                PlayModeScreen(
                    model = services.playMode.model,
                    actions = services.playMode.actions,
                    accent = Color.White
                )
            }

            // Add to playlist dialog
            services.navigator.addToPlaylistTarget?.let { target ->
                AddToPlaylistDialog(
                    video = target,
                    db = services.db,
                    onDismiss = { services.navigator.addToPlaylistTarget = null }
                )
            }

            // YouTube Sign-In dialog
            if (services.navigator.showSignInDialog) {
                YouTubeSignInDialog(
                    accounts = services.accounts,
                    onDismiss = { services.navigator.showSignInDialog = false }
                )
            }

            // Toast notification banner
            AnimatedVisibility(
                visible = toastText != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp)
            ) {
                Surface(
                    color = colors.card,
                    shape = RoundedCornerShape(24.dp),
                    shadowElevation = 6.dp
                ) {
                    Text(
                        toastText.orEmpty(),
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MainRouteContent(services: DesktopAppServices) {
    val nav = services.navigator
    val activity = PlatformActivity.Default
    val fragment = PlatformFragment.Default
    val route = nav.currentRoute

    if (route == null) {
        when (nav.activeTab) {
            TopTab.HOME -> HomeTab(activity = activity, fragment = fragment, onShownKey = Unit)
            TopTab.EXPLORE -> ExploreTab(activity = activity, fragment = fragment)
            TopTab.SUBSCRIPTIONS -> SubscriptionsTab(
                activity = activity,
                fragment = fragment,
                onOpenChannels = { nav.push(DesktopRoute.Channels) },
                onOpenImport = { nav.push(DesktopRoute.ImportExport) },
                onShownKey = Unit
            )
            TopTab.PLAY_MODE -> UpNextTab(activity = activity, fragment = fragment)
            TopTab.LIBRARY -> LibraryTab(
                activity = activity,
                fragment = fragment,
                onOpenHistory = { nav.push(DesktopRoute.History) },
                onOpenWatchLater = { nav.push(DesktopRoute.LocalPlaylist(isWatchLater = true)) },
                onOpenLoved = { nav.push(DesktopRoute.LocalPlaylist(isLoved = true)) },
                onOpenLocalPlaylist = { id -> nav.push(DesktopRoute.LocalPlaylist(playlistId = id)) }
            )
        }
        return
    }

    when (route) {
        is DesktopRoute.Search -> SearchTab(
            serviceId = route.serviceId,
            initialQuery = route.initialQuery,
            activity = activity,
            fragment = fragment,
            onBack = { nav.pop() }
        )
        is DesktopRoute.Channel -> ChannelTab(
            serviceId = route.serviceId,
            url = route.url,
            name = route.name,
            activity = activity,
            fragment = fragment,
            onBack = { nav.pop() }
        )
        is DesktopRoute.RemotePlaylist -> RemotePlaylistScreen(
            serviceId = route.serviceId,
            url = route.url,
            initialName = route.name,
            db = services.db,
            metadata = services.metadata,
            videoActions = services.videoActions,
            playMode = services.playMode,
            fragment = fragment,
            onBack = { nav.pop() },
            onOpenPlayMode = { nav.showPlayMode = true }
        )
        is DesktopRoute.History -> HistoryTab(
            activity = activity,
            fragment = fragment,
            onBack = { nav.pop() }
        )
        is DesktopRoute.LocalPlaylist -> PlaylistTab(
            fragment = fragment,
            isWatchLater = route.isWatchLater,
            isLoved = route.isLoved,
            playlistId = route.playlistId,
            onBack = { nav.pop() }
        )
        is DesktopRoute.Channels -> ChannelsTab(
            activity = activity,
            onBack = { nav.pop() },
            onOpenImport = { nav.push(DesktopRoute.ImportExport) },
            onOpenGroup = { groupId -> nav.push(DesktopRoute.ChannelGroup(groupId)) }
        )
        is DesktopRoute.ChannelGroup -> GroupTab(
            groupId = route.groupId,
            onClose = { nav.pop() }
        )
        is DesktopRoute.ImportExport -> ImportTab(
            onBack = { nav.pop() },
            onPickImport = { source ->
                val title = if (source == ImportSource.YOUTUBE_EXPORT) {
                    "Import YouTube subscriptions (CSV / OPML)"
                } else {
                    "Import CleanPipe / NewPipe backup (JSON)"
                }
                pickFile(save = false, title = title) { file ->
                    if (file != null) services.subscriptionsHost.importChannels(source, file.absolutePath)
                }
            },
            onPickExport = { suggestedName ->
                pickFile(save = true, title = "Export subscriptions", suggestedName = suggestedName) { file ->
                    if (file != null) services.subscriptionsHost.exportChannels(file.absolutePath)
                }
            }
        )
        is DesktopRoute.Downloads -> {
            val state by services.downloads.downloadsState.collectAsState()
            val ctx = rememberPlatformContext()
            DownloadsPage(
                state = state,
                onBack = { nav.pop() },
                onAction = { id, action -> services.downloads.handleAction(ctx, id, action) }
            )
        }
        is DesktopRoute.Settings -> DesktopSettingsScreen(
            page = SettingsPage.MAIN,
            settingsStore = services.settings,
            db = services.db,
            accounts = services.accounts,
            countryManager = services.countryManager,
            onNavigateSubpage = { page -> nav.push(DesktopRoute.SettingsSub(page)) },
            onOpenSignIn = { nav.showSignInDialog = true },
            onClearCaches = { services.clearCaches() },
            onBack = { nav.pop() }
        )
        is DesktopRoute.SettingsSub -> DesktopSettingsScreen(
            page = route.page,
            settingsStore = services.settings,
            db = services.db,
            accounts = services.accounts,
            countryManager = services.countryManager,
            onNavigateSubpage = { page -> nav.push(DesktopRoute.SettingsSub(page)) },
            onOpenSignIn = { nav.showSignInDialog = true },
            onClearCaches = { services.clearCaches() },
            onBack = { nav.pop() }
        )
        is DesktopRoute.About -> AboutDesktopScreen(onBack = { nav.pop() })
    }
}

@Composable
private fun DesktopNavRail(
    active: TopTab,
    hasBackStack: Boolean,
    onSelect: (TopTab) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalUiColors.current
    NavigationRail(
        containerColor = colors.bar,
        contentColor = colors.textPrimary,
        header = {
            NavigationRailItem(
                selected = false,
                onClick = onOpenSearch,
                icon = { Icon(UiIcons.Search, contentDescription = "Search") },
                label = { Text("Search") }
            )
        }
    ) {
        NavigationRailItem(
            selected = !hasBackStack && active == TopTab.HOME,
            onClick = { onSelect(TopTab.HOME) },
            icon = { Icon(UiIcons.Subscriptions, contentDescription = "Home") },
            label = { Text("Home") }
        )
        NavigationRailItem(
            selected = !hasBackStack && active == TopTab.EXPLORE,
            onClick = { onSelect(TopTab.EXPLORE) },
            icon = { Icon(UiIcons.Compass, contentDescription = "Explore") },
            label = { Text("Explore") }
        )
        NavigationRailItem(
            selected = !hasBackStack && active == TopTab.SUBSCRIPTIONS,
            onClick = { onSelect(TopTab.SUBSCRIPTIONS) },
            icon = { Icon(UiIcons.Bookmark, contentDescription = "Subscriptions") },
            label = { Text("Subs") }
        )
        NavigationRailItem(
            selected = !hasBackStack && active == TopTab.PLAY_MODE,
            onClick = { onSelect(TopTab.PLAY_MODE) },
            icon = { Icon(UiIcons.Music, contentDescription = "Play Mode") },
            label = { Text("Play Mode") }
        )
        NavigationRailItem(
            selected = !hasBackStack && active == TopTab.LIBRARY,
            onClick = { onSelect(TopTab.LIBRARY) },
            icon = { Icon(UiIcons.Folder, contentDescription = "Library") },
            label = { Text("Library") }
        )
        Spacer(Modifier.weight(1f))
        NavigationRailItem(
            selected = false,
            onClick = onOpenDownloads,
            icon = { Icon(UiIcons.Download, contentDescription = "Downloads") },
            label = { Text("Downloads") }
        )
        NavigationRailItem(
            selected = false,
            onClick = onOpenSettings,
            icon = { Icon(UiIcons.Settings, contentDescription = "Settings") },
            label = { Text("Settings") }
        )
    }
}

@Composable
private fun DesktopBottomBar(
    active: TopTab,
    onSelect: (TopTab) -> Unit
) {
    val colors = LocalUiColors.current
    NavigationBar(containerColor = colors.bar) {
        NavigationBarItem(
            selected = active == TopTab.HOME,
            onClick = { onSelect(TopTab.HOME) },
            icon = { Icon(UiIcons.Subscriptions, contentDescription = "Home") },
            label = { Text("Home") }
        )
        NavigationBarItem(
            selected = active == TopTab.EXPLORE,
            onClick = { onSelect(TopTab.EXPLORE) },
            icon = { Icon(UiIcons.Compass, contentDescription = "Explore") },
            label = { Text("Explore") }
        )
        NavigationBarItem(
            selected = active == TopTab.SUBSCRIPTIONS,
            onClick = { onSelect(TopTab.SUBSCRIPTIONS) },
            icon = { Icon(UiIcons.Bookmark, contentDescription = "Subscriptions") },
            label = { Text("Subs") }
        )
        NavigationBarItem(
            selected = active == TopTab.PLAY_MODE,
            onClick = { onSelect(TopTab.PLAY_MODE) },
            icon = { Icon(UiIcons.Music, contentDescription = "Play Mode") },
            label = { Text("Play Mode") }
        )
        NavigationBarItem(
            selected = active == TopTab.LIBRARY,
            onClick = { onSelect(TopTab.LIBRARY) },
            icon = { Icon(UiIcons.Folder, contentDescription = "Library") },
            label = { Text("Library") }
        )
    }
}

@Composable
private fun PlayModeMiniBar(
    title: String,
    uploader: String,
    thumbnailUrl: String?,
    playing: Boolean,
    buffering: Boolean,
    positionMs: Long,
    durationMs: Long,
    onOpen: () -> Unit,
    onPlayPause: () -> Unit,
    onClose: () -> Unit
) {
    val colors = LocalUiColors.current
    val barBackground = if (colors.isDark) colors.card else Color(0xFFF5F1E8)
    val dividerColor = if (colors.isDark) Color(0x14F5F1E8) else Color(0x14111111)
    val primaryText = if (colors.isDark) Color(0xFFF5F1E8) else Color(0xFF111111)
    val secondaryText = if (colors.isDark) Color(0xFFA39E92) else Color(0xFF6B665C)
    val accentColor = colors.accent
    val trackColor = if (colors.isDark) Color(0x26F5F1E8) else Color(0x1F111111)
    val artworkBg = if (colors.isDark) Color(0xFF2A2825) else Color(0xFFE0DACB)
    val progress = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val displayTitle = when {
        title.isNotBlank() -> title
        buffering -> "Loading..."
        else -> "Untitled"
    }

    Surface(
        color = barBackground,
        contentColor = primaryText,
        shadowElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
    ) {
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(2.dp).background(trackColor)) {
                if (progress > 0f) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress)
                            .background(accentColor)
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(start = 12.dp, end = 8.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(artworkBg)
                ) {
                    Icon(
                        UiIcons.Music,
                        contentDescription = null,
                        tint = secondaryText,
                        modifier = Modifier.size(20.dp)
                    )
                    if (!thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = thumbnailUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp)
                ) {
                    Text(
                        text = displayTitle,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = primaryText
                    )
                    if (uploader.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = uploader,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = secondaryText
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))

                Surface(
                    shape = CircleShape,
                    color = accentColor,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onPlayPause)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (playing) UiIcons.Pause else UiIcons.Play,
                            contentDescription = if (playing) "Pause" else "Play",
                            tint = colors.onAccent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                IconButton(
                    onClick = onClose,
                    modifier = Modifier.width(40.dp).height(48.dp)
                ) {
                    Icon(
                        imageVector = UiIcons.Close,
                        contentDescription = "Close Play mode",
                        tint = secondaryText,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
