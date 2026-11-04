package org.cleanpipe.library.ui

import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.cleanpipe.library.Library
import org.cleanpipe.library.R
import org.cleanpipe.ui.ComposeScreen
import org.cleanpipe.ui.Formats
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.components.ActionPill
import org.cleanpipe.ui.components.ConfirmDialog
import org.cleanpipe.ui.components.MenuItem
import org.cleanpipe.ui.components.OverflowMenu
import org.cleanpipe.ui.components.PlaylistCover
import org.cleanpipe.ui.components.ScreenTopBar
import org.cleanpipe.ui.components.TextPromptDialog
import org.cleanpipe.ui.components.VideoRow
import org.cleanpipe.ui.components.VideoRowActions
import org.cleanpipe.ui.components.VideoRowSkeleton
import org.cleanpipe.ui.shareText
import org.cleanpipe.ui.menu.VideoMenuEntry
import org.cleanpipe.ui.menu.VideoMenuSheet
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.ui.theme.UiTheme
import org.cleanpipe.ui.totalDurationText
import org.cleanpipe.ui.videoDetailsText

/** Watch later, Loved videos, or one of the user's own playlists: its videos and the ways to play them. */
class PlaylistScreen : ComposeScreen() {
    private val viewModel: PlaylistViewModel by viewModels()

    override val theme: UiTheme
        get() = Library.host.theme

    @Composable
    override fun Content() {
        val videoActions = Library.host.videoActions
        val state by viewModel.state.collectAsStateWithLifecycle()
        val gone by viewModel.gone.collectAsStateWithLifecycle()
        var menuFor by remember { mutableStateOf<VideoItem?>(null) }
        var dialog by remember { mutableStateOf<PageDialog?>(null) }
        val colors = LocalUiColors.current

        LaunchedEffect(gone) { if (gone) close() }

        val videos = state.videos.orEmpty()
        val rowActions = VideoRowActions(
            // Like on YouTube, a video starts the playlist from there.
            open = { video -> videoActions.playAll(requireContext(), videos, videos.indexOf(video).coerceAtLeast(0)) },
            menu = { menuFor = it },
            press = videoActions::prefetch
        )

        val shareSubject = state.summary?.name ?: stringResource(
            if (state.isLoved) R.string.lb_loved_videos else R.string.lb_watch_later
        )
        val menu = buildList {
            if (!state.isLoved && videos.isNotEmpty()) {
                add(MenuItem(stringResource(R.string.lb_share)) { viewModel.share { link -> context?.let { shareText(it, shareSubject, link) } } })
            }
            if (!state.isWatchLater && !state.isLoved) {
                add(MenuItem(stringResource(R.string.lb_rename)) { dialog = PageDialog.Rename })
            }
            if (!state.isLoved && videos.any { it.isWatched }) {
                add(MenuItem(stringResource(R.string.lb_remove_watched), viewModel::removeWatched))
            }
            when {
                state.isLoved -> if (videos.isNotEmpty()) {
                    add(MenuItem(stringResource(R.string.lb_clear_loved)) { dialog = PageDialog.ClearLoved })
                }
                state.isWatchLater -> if (videos.isNotEmpty()) {
                    add(MenuItem(stringResource(R.string.lb_clear_watch_later)) { dialog = PageDialog.Clear })
                }
                else -> add(MenuItem(stringResource(R.string.lb_delete_playlist)) { dialog = PageDialog.Delete })
            }
        }

        Column(Modifier.fillMaxSize().background(colors.page)) {
            ScreenTopBar(
                title = when {
                    state.isWatchLater -> stringResource(R.string.lb_watch_later)
                    state.isLoved -> stringResource(R.string.lb_loved_videos)
                    else -> ""
                },
                onBack = ::goBack
            ) {
                OverflowMenu(menu)
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), modifier = Modifier.fillMaxSize()) {
                item(key = "header") { PlaylistHeader(state) }
                if (videos.isNotEmpty()) {
                    item(key = "play") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(
                                start = 12.dp,
                                end = 12.dp,
                                top = if (state.isWatchLater || state.isLoved) 0.dp else 6.dp
                            )
                        ) {
                            ActionPill(stringResource(R.string.lb_play_all), UiIcons.Play, primary = true, onClick = {
                                videoActions.playAll(requireContext(), videos)
                            })
                            ActionPill(stringResource(R.string.lb_shuffle), UiIcons.Shuffle, primary = false, onClick = {
                                videoActions.playAll(requireContext(), videos.shuffled())
                            })
                        }
                    }
                    item(key = "gap") { Spacer(Modifier.height(6.dp)) }
                }
                when {
                    state.videos == null -> items(4) { VideoRowSkeleton() }
                    videos.isEmpty() -> item(key = "empty") {
                        Text(
                            stringResource(
                                when {
                                    state.isWatchLater -> R.string.lb_watch_later_empty
                                    state.isLoved -> R.string.lb_loved_videos_empty
                                    else -> R.string.lb_playlist_empty
                                }
                            ),
                            color = colors.textSecondary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            modifier = Modifier.fillMaxWidth().padding(16.dp)
                        )
                    }
                    // A playlist may hold the same video twice: the entry's position tells them apart.
                    else -> itemsIndexed(videos, key = { _, video -> "entry-${video.localId}" }, contentType = { _, _ -> "video" }) { _, video ->
                        VideoRow(video, videoDetailsText(video, withChannel = false), rowActions)
                    }
                }
            }
        }

        VideoMenuSheet(
            video = menuFor,
            fragment = this,
            actions = videoActions,
            onDismiss = { menuFor = null },
            extraEntries = { video ->
                buildList {
                    add(
                        VideoMenuEntry(
                            UiIcons.Remove,
                            stringResource(
                                when {
                                    state.isLoved -> R.string.lb_remove_from_loved
                                    state.isWatchLater -> R.string.lb_remove_from_watch_later
                                    else -> R.string.lb_remove_from_playlist
                                }
                            )
                        ) { viewModel.remove(video) }
                    )
                    if (!state.isWatchLater && !state.isLoved) {
                        add(VideoMenuEntry(UiIcons.Cover, stringResource(R.string.lb_use_as_cover)) { viewModel.setCover(video) })
                    }
                }
            }
        )

        when (dialog) {
            null -> Unit
            PageDialog.Rename -> TextPromptDialog(
                title = stringResource(R.string.lb_rename_playlist),
                confirmLabel = stringResource(R.string.lb_rename),
                initial = state.summary?.name.orEmpty(),
                onConfirm = viewModel::rename,
                onDismiss = { dialog = null }
            )
            PageDialog.Delete -> ConfirmDialog(
                title = stringResource(R.string.lb_delete_playlist_title, state.summary?.name.orEmpty()),
                message = stringResource(R.string.lb_delete_playlist_message),
                confirmLabel = stringResource(R.string.lb_delete),
                onConfirm = viewModel::delete,
                onDismiss = { dialog = null }
            )
            PageDialog.Clear -> ConfirmDialog(
                title = stringResource(R.string.lb_clear_watch_later_title),
                message = stringResource(R.string.lb_clear_watch_later_message),
                confirmLabel = stringResource(R.string.lb_clear),
                onConfirm = viewModel::removeAll,
                onDismiss = { dialog = null }
            )
            PageDialog.ClearLoved -> ConfirmDialog(
                title = stringResource(R.string.lb_clear_loved_title),
                message = stringResource(R.string.lb_clear_loved_message),
                confirmLabel = stringResource(R.string.lb_clear),
                onConfirm = viewModel::removeAll,
                onDismiss = { dialog = null }
            )
        }
    }

    private enum class PageDialog { Rename, Delete, Clear, ClearLoved }

    companion object {
        internal fun watchLater() = PlaylistScreen().apply {
            arguments = Bundle().apply { putBoolean(PlaylistViewModel.ARG_WATCH_LATER, true) }
        }

        internal fun loved() = PlaylistScreen().apply {
            arguments = Bundle().apply { putBoolean(PlaylistViewModel.ARG_LOVED, true) }
        }

        internal fun playlist(playlistId: Long) = PlaylistScreen().apply {
            arguments = Bundle().apply { putLong(PlaylistViewModel.ARG_PLAYLIST_ID, playlistId) }
        }
    }
}

/**
 * Watch later and Loved videos: one line with their size. A playlist: its cover, name and size,
 * as on the design's playlist page.
 */
@Composable
private fun PlaylistHeader(state: PlaylistPageState) {
    val colors = LocalUiColors.current
    val videos = state.videos
    // "12 videos · 3 h 41 min"; an empty list has no length worth showing.
    val size = videos?.let {
        val count = pluralStringResource(R.plurals.lb_videos, it.size, Formats.compactCount(it.size.toLong()))
        if (it.isEmpty()) count else "$count · ${totalDurationText(state.totalSeconds)}"
    }
    if (state.isWatchLater || state.isLoved) {
        if (size != null) {
            Text(
                size,
                color = colors.textSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
        return
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        PlaylistCover(
            state.summary?.thumbnailUrl,
            Modifier.fillMaxWidth().height(184.dp),
            corner = 12.dp,
            strip = 8.dp,
            stripInset = 16.dp
        )
        Spacer(Modifier.height(14.dp))
        Text(
            state.summary?.name.orEmpty(),
            color = colors.textPrimary,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(Modifier.height(2.dp))
        Text(
            listOfNotNull(size, stringResource(R.string.lb_saved_on_device)).joinToString(" · "),
            color = colors.textSecondary,
            fontSize = 13.sp
        )
    }
}
