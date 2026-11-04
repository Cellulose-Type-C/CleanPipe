package org.cleanpipe.library.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.cleanpipe.library.HistoryEntry
import org.cleanpipe.library.Library
import org.cleanpipe.library.PlaylistSummary
import org.cleanpipe.library.R
import org.cleanpipe.ui.ComposeScreen
import org.cleanpipe.ui.Formats
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.components.ConfirmDialog
import org.cleanpipe.ui.components.Divider
import org.cleanpipe.ui.components.IconAction
import org.cleanpipe.ui.components.LinkRow
import org.cleanpipe.ui.components.MenuItem
import org.cleanpipe.ui.components.ScreenTopBar
import org.cleanpipe.ui.components.SectionHeader
import org.cleanpipe.ui.components.Skeleton
import org.cleanpipe.ui.components.SMALL_THUMB_HEIGHT
import org.cleanpipe.ui.components.SMALL_THUMB_WIDTH
import org.cleanpipe.ui.components.TextAction
import org.cleanpipe.ui.components.TextPromptDialog
import org.cleanpipe.ui.components.VideoRowActions
import org.cleanpipe.ui.components.VideoTile
import org.cleanpipe.ui.menu.VideoMenuEntry
import org.cleanpipe.ui.menu.VideoMenuSheet
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.ui.theme.UiTheme

/** The Library tab: History, Watch later and playlists, then the app's own corner. */
class LibraryScreen : ComposeScreen() {
    private val viewModel: LibraryViewModel by viewModels()

    override val theme: UiTheme
        get() = Library.host.theme

    @Composable
    override fun Content() {
        val host = Library.host
        val videoActions = host.videoActions
        val state by viewModel.state.collectAsStateWithLifecycle()
        var menuFor by remember { mutableStateOf<MenuTarget?>(null) }
        var dialog by remember { mutableStateOf<PlaylistDialog?>(null) }

        val videos = VideoRowActions(
            open = { videoActions.open(requireContext(), it) },
            menu = { menuFor = MenuTarget(it) },
            press = videoActions::prefetch
        )
        // The same video can be on several shelves; the menu only offers the shelf it came from.
        val historyVideos = VideoRowActions(
            open = videos.open,
            menu = { video -> menuFor = MenuTarget(video, state.history?.firstOrNull { it.video.localId == video.localId }) },
            press = videos.press
        )
        val lovedVideos = VideoRowActions(
            open = videos.open,
            menu = { video -> menuFor = MenuTarget(video, loved = true) },
            press = videos.press
        )
        val actions = LibraryActions(
            search = { host.openSearch(requireActivity()) },
            history = { host.showScreen(requireActivity(), Library.historyScreen()) },
            watchLater = { host.showScreen(requireActivity(), Library.watchLaterScreen()) },
            loved = { host.showScreen(requireActivity(), Library.lovedScreen()) },
            openPlaylist = { playlist ->
                val bookmark = playlist.bookmark
                if (bookmark == null) {
                    host.showScreen(requireActivity(), Library.playlistScreen(playlist.id))
                } else {
                    host.openRemotePlaylist(requireActivity(), bookmark.serviceId, bookmark.url, playlist.name)
                }
            },
            newPlaylist = { dialog = PlaylistDialog.Create },
            playlistMenu = { playlist -> playlistMenu(playlist) { dialog = it } },
            downloads = { host.openDownloads(requireActivity()) },
            settings = { host.openSettings(requireActivity()) },
            about = { host.openAbout(requireActivity()) },
            videos = videos,
            historyVideos = historyVideos,
            lovedVideos = lovedVideos
        )
        LibraryContent(state, actions)
        VideoMenuSheet(
            video = menuFor?.video,
            fragment = this,
            actions = videoActions,
            onDismiss = { menuFor = null },
            extraEntries = {
                listOfNotNull(
                    menuFor?.historyEntry?.let { entry ->
                        VideoMenuEntry(UiIcons.Remove, stringResource(R.string.lb_remove_from_history)) { viewModel.removeFromHistory(entry) }
                    },
                    menuFor?.takeIf { it.loved }?.let { target ->
                        VideoMenuEntry(UiIcons.Remove, stringResource(R.string.lb_remove_from_loved)) {
                            viewModel.removeFromLoved(target.video)
                        }
                    }
                )
            }
        )
        PlaylistDialogs(dialog, onDismiss = { dialog = null })
    }

    @Composable
    private fun playlistMenu(playlist: PlaylistSummary, show: (PlaylistDialog) -> Unit): List<MenuItem> =
        if (playlist.bookmark != null) {
            listOf(MenuItem(stringResource(R.string.lb_remove_from_library)) { viewModel.removeBookmark(playlist.id) })
        } else {
            listOf(
                MenuItem(stringResource(R.string.lb_rename)) { show(PlaylistDialog.Rename(playlist)) },
                MenuItem(stringResource(R.string.lb_delete_playlist)) { show(PlaylistDialog.Delete(playlist)) }
            )
        }

    @Composable
    private fun PlaylistDialogs(dialog: PlaylistDialog?, onDismiss: () -> Unit) {
        when (dialog) {
            null -> Unit
            PlaylistDialog.Create -> TextPromptDialog(
                title = stringResource(R.string.lb_new_playlist),
                confirmLabel = stringResource(R.string.lb_create),
                placeholder = stringResource(R.string.lb_playlist_name),
                onConfirm = viewModel::createPlaylist,
                onDismiss = onDismiss
            )
            is PlaylistDialog.Rename -> TextPromptDialog(
                title = stringResource(R.string.lb_rename_playlist),
                confirmLabel = stringResource(R.string.lb_rename),
                initial = dialog.playlist.name,
                onConfirm = { viewModel.renamePlaylist(dialog.playlist.id, it) },
                onDismiss = onDismiss
            )
            is PlaylistDialog.Delete -> ConfirmDialog(
                title = stringResource(R.string.lb_delete_playlist_title, dialog.playlist.name),
                message = stringResource(R.string.lb_delete_playlist_message),
                confirmLabel = stringResource(R.string.lb_delete),
                onConfirm = { viewModel.deletePlaylist(dialog.playlist.id) },
                onDismiss = onDismiss
            )
        }
    }
}

/** The video whose menu is open, and the shelf it was opened from. */
private data class MenuTarget(
    val video: VideoItem,
    val historyEntry: HistoryEntry? = null,
    val loved: Boolean = false
)

/** A dialog about the user's playlists. */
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
internal fun LibraryContent(state: LibraryState, actions: LibraryActions) {
    val colors = LocalUiColors.current
    Column(Modifier.fillMaxSize().background(colors.page)) {
        ScreenTopBar(stringResource(R.string.lb_library)) {
            IconAction(UiIcons.Search, stringResource(R.string.lb_search), colors.textPrimary, actions.search)
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), modifier = Modifier.fillMaxSize()) {
            item(key = "history-header") {
                SectionHeader(stringResource(R.string.lb_history)) {
                    if (!state.history.isNullOrEmpty()) TextAction(stringResource(R.string.lb_view_all), actions.history)
                }
            }
            shelf(
                key = "history",
                videos = state.history?.map { it.video },
                emptyHint = if (state.historyEnabled) R.string.lb_history_empty else R.string.lb_history_off,
                actions = actions.historyVideos
            )

            item(key = "watch-later-header") {
                val count = state.watchLater?.size
                SectionHeader(
                    stringResource(R.string.lb_watch_later),
                    count = count?.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.lb_videos, it, Formats.compactCount(it.toLong())) },
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    if (!state.watchLater.isNullOrEmpty()) TextAction(stringResource(R.string.lb_view_all), actions.watchLater)
                }
            }
            shelf(
                key = "watch-later",
                videos = state.watchLater?.take(LibraryViewModel.SHELF_SIZE),
                emptyHint = R.string.lb_watch_later_empty,
                actions = actions.videos
            )

            item(key = "loved-header") {
                val count = state.loved?.size
                SectionHeader(
                    stringResource(R.string.lb_loved_videos),
                    count = count?.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.lb_videos, it, Formats.compactCount(it.toLong())) },
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    if (!state.loved.isNullOrEmpty()) TextAction(stringResource(R.string.lb_view_all), actions.loved)
                }
            }
            shelf(
                key = "loved",
                videos = state.loved?.take(LibraryViewModel.SHELF_SIZE),
                emptyHint = R.string.lb_loved_videos_empty,
                actions = actions.lovedVideos
            )

            item(key = "playlists-header") {
                SectionHeader(stringResource(R.string.lb_playlists), modifier = Modifier.padding(top = 8.dp)) {
                    IconAction(
                        UiIcons.Plus,
                        stringResource(R.string.lb_new_playlist),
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
                playlists.isEmpty() -> item(key = "playlists-empty") { Hint(R.string.lb_playlists_empty) }
                else -> items(playlists, key = { "playlist-${if (it.bookmark != null) "b" else "l"}${it.id}" }) { playlist ->
                    PlaylistRow(playlist, onOpen = { actions.openPlaylist(playlist) }, menu = actions.playlistMenu(playlist))
                }
            }

            // What the old sidebar held now lives at the end of the Library.
            item(key = "app-divider") { Divider(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)) }
            item(key = "downloads") { LinkRow(UiIcons.Download, stringResource(R.string.lb_downloads), actions.downloads) }
            item(key = "settings") { LinkRow(UiIcons.Settings, stringResource(R.string.lb_settings), actions.settings) }
            item(key = "about") { LinkRow(UiIcons.About, stringResource(R.string.lb_about), actions.about) }
        }
    }
}

/** A sideways row of videos, a placeholder while it loads, or a hint when it is empty. */
private fun LazyListScope.shelf(key: String, videos: List<VideoItem>?, @StringRes emptyHint: Int, actions: VideoRowActions) {
    item(key = key) {
        when {
            videos == null -> Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                repeat(3) { Skeleton(Modifier.size(SMALL_THUMB_WIDTH, SMALL_THUMB_HEIGHT)) }
            }
            videos.isEmpty() -> Hint(emptyHint)
            else -> LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(videos, key = { "${it.localId}-${it.url}" }) { video -> VideoTile(video, actions) }
            }
        }
    }
}

@Composable
private fun Hint(@StringRes text: Int) {
    Text(
        stringResource(text),
        color = LocalUiColors.current.textSecondary,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
    )
}

@Composable
private fun PlaylistRowSkeleton() {
    Row(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Skeleton(Modifier.size(107.dp, 65.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 14.dp)) {
            Skeleton(Modifier.size(width = 140.dp, height = 12.dp))
            Skeleton(Modifier.size(width = 70.dp, height = 10.dp))
        }
    }
}
