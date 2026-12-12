package org.cleanpipe.library.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.cleanpipe.library.HistoryEntry
import org.cleanpipe.library.Library
import org.cleanpipe.library.PlaylistSummary
import org.cleanpipe.library.resources.Res
import org.cleanpipe.library.resources.lb_about
import org.cleanpipe.library.resources.lb_create
import org.cleanpipe.library.resources.lb_delete
import org.cleanpipe.library.resources.lb_delete_playlist
import org.cleanpipe.library.resources.lb_delete_playlist_message
import org.cleanpipe.library.resources.lb_delete_playlist_title
import org.cleanpipe.library.resources.lb_downloads
import org.cleanpipe.library.resources.lb_history
import org.cleanpipe.library.resources.lb_history_empty
import org.cleanpipe.library.resources.lb_history_off
import org.cleanpipe.library.resources.lb_library
import org.cleanpipe.library.resources.lb_loved_videos
import org.cleanpipe.library.resources.lb_loved_videos_empty
import org.cleanpipe.library.resources.lb_new_playlist
import org.cleanpipe.library.resources.lb_playlist_name
import org.cleanpipe.library.resources.lb_playlists
import org.cleanpipe.library.resources.lb_playlists_empty
import org.cleanpipe.library.resources.lb_remove_from_history
import org.cleanpipe.library.resources.lb_remove_from_library
import org.cleanpipe.library.resources.lb_remove_from_loved
import org.cleanpipe.library.resources.lb_rename
import org.cleanpipe.library.resources.lb_rename_playlist
import org.cleanpipe.library.resources.lb_search
import org.cleanpipe.library.resources.lb_settings
import org.cleanpipe.library.resources.lb_videos
import org.cleanpipe.library.resources.lb_view_all
import org.cleanpipe.library.resources.lb_watch_later
import org.cleanpipe.library.resources.lb_watch_later_empty
import org.cleanpipe.ui.Formats
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.components.ConfirmDialog
import org.cleanpipe.ui.components.Divider
import org.cleanpipe.ui.components.IconAction
import org.cleanpipe.ui.components.LinkRow
import org.cleanpipe.ui.components.LocalScrollAwayHeader
import org.cleanpipe.ui.components.LocalTabReselectTicks
import org.cleanpipe.ui.components.MenuItem
import org.cleanpipe.ui.components.MotionSpecs
import org.cleanpipe.ui.components.SMALL_THUMB_HEIGHT
import org.cleanpipe.ui.components.SMALL_THUMB_WIDTH
import org.cleanpipe.ui.components.ScreenTopBar
import org.cleanpipe.ui.components.ScrollAwayHeader
import org.cleanpipe.ui.components.SectionHeader
import org.cleanpipe.ui.components.Skeleton
import org.cleanpipe.ui.components.TextAction
import org.cleanpipe.ui.components.TextPromptDialog
import org.cleanpipe.ui.components.VideoRowActions
import org.cleanpipe.ui.components.VideoTile
import org.cleanpipe.ui.menu.VideoMenuEntry
import org.cleanpipe.ui.menu.VideoMenuSheet
import org.cleanpipe.ui.platform.PlatformActivity
import org.cleanpipe.ui.platform.PlatformFragment
import org.cleanpipe.ui.platform.rememberPlatformContext
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.colorfulSmokeBackground
import org.cleanpipe.ui.theme.UiIcons
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Menu opened from a shelf. */
private data class MenuTarget(
    val video: VideoItem,
    val historyEntry: HistoryEntry? = null,
    val loved: Boolean = false
)

/** A playlist dialog. */
internal sealed interface PlaylistDialog {
    data object Create : PlaylistDialog

    data class Rename(val playlist: PlaylistSummary) : PlaylistDialog

    data class Delete(val playlist: PlaylistSummary) : PlaylistDialog
}

internal class LibraryActions(
    val search: () -> Unit,
    val history: () -> Unit,
    val watchLater: () -> Unit,
    val loved: () -> Unit,
    val openPlaylist: (PlaylistSummary) -> Unit,
    val newPlaylist: () -> Unit,
    val playlistMenu: @Composable (PlaylistSummary) -> List<MenuItem>,
    val downloads: () -> Unit,
    val settings: () -> Unit,
    val about: () -> Unit,
    val videos: VideoRowActions,
    val historyVideos: VideoRowActions,
    val lovedVideos: VideoRowActions
)

@Composable
fun LibraryTab(
    activity: PlatformActivity,
    fragment: PlatformFragment,
    onOpenHistory: () -> Unit,
    onOpenWatchLater: () -> Unit,
    onOpenLoved: () -> Unit,
    onOpenLocalPlaylist: (Long) -> Unit,
    scrollAwayHeader: Boolean = true
) {
    val viewModel: LibraryViewModel = viewModel { LibraryViewModel() }
    ScrollAwayHeader(scrollAwayHeader) {
        LibraryTabContent(
            viewModel = viewModel,
            activity = activity,
            fragment = fragment,
            onOpenHistory = onOpenHistory,
            onOpenWatchLater = onOpenWatchLater,
            onOpenLoved = onOpenLoved,
            onOpenLocalPlaylist = onOpenLocalPlaylist
        )
    }
}

@Composable
internal fun LibraryTabContent(
    viewModel: LibraryViewModel,
    activity: PlatformActivity,
    fragment: PlatformFragment,
    onOpenHistory: () -> Unit,
    onOpenWatchLater: () -> Unit,
    onOpenLoved: () -> Unit,
    onOpenLocalPlaylist: (Long) -> Unit
) {
    val host = Library.host
    val context = rememberPlatformContext()
    val videoActions = host.videoActions
    val state by viewModel.state.collectAsStateWithLifecycle()
    var menuFor by remember { mutableStateOf<MenuTarget?>(null) }
    var dialog by remember { mutableStateOf<PlaylistDialog?>(null) }

    val videos = VideoRowActions(
        open = { videoActions.open(context, it) },
        menu = { menuFor = MenuTarget(it) },
        press = videoActions::prefetch
    )
    // A video can sit on several shelves; menus offer only the shelf it came from.
    val historyVideos = VideoRowActions(
        open = videos.open,
        menu = { video ->
            // Videos without a DB id all use -1, so also compare the URL to avoid picking the
            // wrong history entry for the menu.
            menuFor = MenuTarget(
                video,
                state.history?.firstOrNull {
                    it.video.localId == video.localId && it.video.url == video.url
                }
            )
        },
        press = videos.press
    )
    val lovedVideos = VideoRowActions(
        open = videos.open,
        menu = { video -> menuFor = MenuTarget(video, loved = true) },
        press = videos.press
    )
    val actions = LibraryActions(
        search = { host.openSearch(activity) },
        history = onOpenHistory,
        watchLater = onOpenWatchLater,
        loved = onOpenLoved,
        openPlaylist = { playlist ->
            val bookmark = playlist.bookmark
            if (bookmark == null) {
                onOpenLocalPlaylist(playlist.id)
            } else {
                host.openRemotePlaylist(activity, bookmark.serviceId, bookmark.url, playlist.name)
            }
        },
        newPlaylist = { dialog = PlaylistDialog.Create },
        playlistMenu = { playlist -> playlistMenu(viewModel, playlist) { dialog = it } },
        downloads = { host.openDownloads(activity) },
        settings = { host.openSettings(activity) },
        about = { host.openAbout(activity) },
        videos = videos,
        historyVideos = historyVideos,
        lovedVideos = lovedVideos
    )
    LibraryContent(state, actions)
    VideoMenuSheet(
        video = menuFor?.video,
        fragment = fragment,
        actions = videoActions,
        onDismiss = { menuFor = null },
        extraEntries = {
            listOfNotNull(
                menuFor?.historyEntry?.let { entry ->
                    VideoMenuEntry(UiIcons.Remove, stringResource(Res.string.lb_remove_from_history)) { viewModel.removeFromHistory(entry) }
                },
                menuFor?.takeIf { it.loved }?.let { target ->
                    VideoMenuEntry(UiIcons.Remove, stringResource(Res.string.lb_remove_from_loved)) {
                        viewModel.removeFromLoved(target.video)
                    }
                }
            )
        }
    )
    PlaylistDialogs(viewModel, dialog, onDismiss = { dialog = null })
}

@Composable
private fun playlistMenu(
    viewModel: LibraryViewModel,
    playlist: PlaylistSummary,
    show: (PlaylistDialog) -> Unit
): List<MenuItem> = if (playlist.bookmark != null) {
    listOf(MenuItem(stringResource(Res.string.lb_remove_from_library)) { viewModel.removeBookmark(playlist.id) })
} else {
    listOf(
        MenuItem(stringResource(Res.string.lb_rename)) { show(PlaylistDialog.Rename(playlist)) },
        MenuItem(stringResource(Res.string.lb_delete_playlist)) { show(PlaylistDialog.Delete(playlist)) }
    )
}

@Composable
private fun PlaylistDialogs(viewModel: LibraryViewModel, dialog: PlaylistDialog?, onDismiss: () -> Unit) {
    when (dialog) {
        null -> Unit
        PlaylistDialog.Create -> TextPromptDialog(
            title = stringResource(Res.string.lb_new_playlist),
            confirmLabel = stringResource(Res.string.lb_create),
            placeholder = stringResource(Res.string.lb_playlist_name),
            onConfirm = viewModel::createPlaylist,
            onDismiss = onDismiss
        )
        is PlaylistDialog.Rename -> TextPromptDialog(
            title = stringResource(Res.string.lb_rename_playlist),
            confirmLabel = stringResource(Res.string.lb_rename),
            initial = dialog.playlist.name,
            onConfirm = { viewModel.renamePlaylist(dialog.playlist.id, it) },
            onDismiss = onDismiss
        )
        is PlaylistDialog.Delete -> ConfirmDialog(
            title = stringResource(Res.string.lb_delete_playlist_title, dialog.playlist.name),
            message = stringResource(Res.string.lb_delete_playlist_message),
            confirmLabel = stringResource(Res.string.lb_delete),
            onConfirm = { viewModel.deletePlaylist(dialog.playlist.id) },
            onDismiss = onDismiss
        )
    }
}

/** The Library tab with all shelves and links: History, Watch later, Loved, Playlists, Downloads, Settings, About. */
@Composable
internal fun LibraryContent(state: LibraryState, actions: LibraryActions) {
    val colors = LocalUiColors.current
    val headerState = LocalScrollAwayHeader.current
    val reselectTicks = LocalTabReselectTicks.current
    val listState = rememberLazyListState()

    LaunchedEffect(reselectTicks) {
        if (reselectTicks > 0) {
            headerState.expand()
            if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                listState.animateScrollToItem(0)
            }
        }
    }

    Column(Modifier.fillMaxSize().colorfulSmokeBackground(colors.page, colors.isDark)) {
        ScreenTopBar(stringResource(Res.string.lb_library)) {
            IconAction(UiIcons.Search, stringResource(Res.string.lb_search), colors.textPrimary, actions.search)
        }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 4.dp, bottom = 88.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "history-header") {
                ShelfHeader(Res.string.lb_history, null, topSpacing = 4.dp) {
                    if (!state.history.isNullOrEmpty()) TextAction(stringResource(Res.string.lb_view_all), actions.history)
                }
            }
            shelf(
                key = "history",
                videos = state.history?.map { it.video },
                emptyHint = if (state.historyEnabled) Res.string.lb_history_empty else Res.string.lb_history_off,
                actions = actions.historyVideos
            )

            item(key = "watch-later-header") {
                ShelfHeader(Res.string.lb_watch_later, state.watchLater?.size, topSpacing = 14.dp) {
                    if (!state.watchLater.isNullOrEmpty()) TextAction(stringResource(Res.string.lb_view_all), actions.watchLater)
                }
            }
            shelf(
                key = "watch-later",
                videos = state.watchLater?.take(LibraryViewModel.SHELF_SIZE),
                emptyHint = Res.string.lb_watch_later_empty,
                actions = actions.videos
            )

            item(key = "loved-header") {
                ShelfHeader(Res.string.lb_loved_videos, state.loved?.size, topSpacing = 14.dp) {
                    if (!state.loved.isNullOrEmpty()) TextAction(stringResource(Res.string.lb_view_all), actions.loved)
                }
            }
            shelf(
                key = "loved",
                videos = state.loved?.take(LibraryViewModel.SHELF_SIZE),
                emptyHint = Res.string.lb_loved_videos_empty,
                actions = actions.lovedVideos
            )

            item(key = "playlists-header") {
                SectionHeader(stringResource(Res.string.lb_playlists), modifier = Modifier.padding(top = 14.dp)) {
                    IconAction(
                        UiIcons.Plus,
                        stringResource(Res.string.lb_new_playlist),
                        colors.textPrimary,
                        actions.newPlaylist,
                        size = 44.dp,
                        iconSize = 22.dp
                    )
                }
            }
            val playlists = state.playlists
            when {
                playlists == null -> item(key = "playlists-loading") { PlaylistRowSkeleton() }
                playlists.isEmpty() -> item(key = "playlists-empty") { Hint(Res.string.lb_playlists_empty) }
                else -> items(playlists, key = { "playlist-${if (it.bookmark != null) "b" else "l"}${it.id}" }) { playlist ->
                    PlaylistRow(playlist, onOpen = { actions.openPlaylist(playlist) }, menu = actions.playlistMenu(playlist))
                }
            }

            item(key = "app-links-card") {
                val cardShape = RoundedCornerShape(20.dp)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 8.dp)
                        .clip(cardShape)
                        .background(colors.card)
                        .border(1.dp, colors.divider.copy(alpha = 0.7f), cardShape)
                ) {
                    LinkRow(UiIcons.Download, stringResource(Res.string.lb_downloads), actions.downloads)
                    Divider(Modifier.padding(start = 72.dp, end = 16.dp))
                    LinkRow(UiIcons.Settings, stringResource(Res.string.lb_settings), actions.settings)
                    Divider(Modifier.padding(start = 72.dp, end = 16.dp))
                    LinkRow(UiIcons.About, stringResource(Res.string.lb_about), actions.about)
                }
            }
        }
    }
}

/** Section title with a compact "12 videos" count. */
@Composable
private fun ShelfHeader(
    title: StringResource,
    count: Int?,
    topSpacing: androidx.compose.ui.unit.Dp = 12.dp,
    actions: @Composable RowScope.() -> Unit = {}
) {
    SectionHeader(
        stringResource(title),
        count = count?.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.lb_videos, it, Formats.compactCount(it.toLong())) },
        modifier = Modifier.padding(top = topSpacing),
        actions = actions
    )
}

/** A shelf: tiles, skeletons while loading, or a one-line hint when empty. */
private fun LazyListScope.shelf(key: String, videos: List<VideoItem>?, emptyHint: StringResource, actions: VideoRowActions) {
    item(key = key) {
        val stateKind = when {
            videos == null -> 0
            videos.isEmpty() -> 1
            else -> 2
        }
        AnimatedContent(
            targetState = stateKind,
            transitionSpec = {
                fadeIn(MotionSpecs.stateFade(180)) togetherWith fadeOut(MotionSpecs.stateFade(110))
            },
            label = "shelf-$key"
        ) { kind ->
            when (kind) {
                0 -> Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp)
                ) {
                    repeat(3) { Skeleton(Modifier.size(SMALL_THUMB_WIDTH, SMALL_THUMB_HEIGHT), RoundedCornerShape(10.dp)) }
                }
                1 -> Hint(emptyHint)
                else -> LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(videos.orEmpty(), key = { "${it.localId}-${it.url}" }) { video -> VideoTile(video, actions) }
                }
            }
        }
    }
}

@Composable
private fun Hint(text: StringResource) {
    Text(
        stringResource(text),
        color = LocalUiColors.current.textSecondary,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 6.dp)
    )
}

/** Loading placeholder for a playlist row. */
@Composable
private fun PlaylistRowSkeleton() {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Skeleton(Modifier.size(100.dp, 60.dp), RoundedCornerShape(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
            Skeleton(Modifier.size(width = 132.dp, height = 12.dp), RoundedCornerShape(6.dp))
            Skeleton(Modifier.size(width = 64.dp, height = 10.dp), RoundedCornerShape(5.dp))
        }
    }
}
