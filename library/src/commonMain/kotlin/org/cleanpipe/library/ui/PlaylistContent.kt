package org.cleanpipe.library.ui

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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.cleanpipe.library.Library
import org.cleanpipe.library.resources.Res
import org.cleanpipe.library.resources.lb_clear
import org.cleanpipe.library.resources.lb_clear_loved
import org.cleanpipe.library.resources.lb_clear_loved_message
import org.cleanpipe.library.resources.lb_clear_loved_title
import org.cleanpipe.library.resources.lb_clear_watch_later
import org.cleanpipe.library.resources.lb_clear_watch_later_message
import org.cleanpipe.library.resources.lb_clear_watch_later_title
import org.cleanpipe.library.resources.lb_delete
import org.cleanpipe.library.resources.lb_delete_playlist
import org.cleanpipe.library.resources.lb_delete_playlist_message
import org.cleanpipe.library.resources.lb_delete_playlist_title
import org.cleanpipe.library.resources.lb_loved_videos
import org.cleanpipe.library.resources.lb_loved_videos_empty
import org.cleanpipe.library.resources.lb_play_all
import org.cleanpipe.library.resources.lb_playlist_empty
import org.cleanpipe.library.resources.lb_remove_from_loved
import org.cleanpipe.library.resources.lb_remove_from_playlist
import org.cleanpipe.library.resources.lb_remove_from_watch_later
import org.cleanpipe.library.resources.lb_remove_watched
import org.cleanpipe.library.resources.lb_rename
import org.cleanpipe.library.resources.lb_rename_playlist
import org.cleanpipe.library.resources.lb_saved_on_device
import org.cleanpipe.library.resources.lb_share
import org.cleanpipe.library.resources.lb_shuffle
import org.cleanpipe.library.resources.lb_use_as_cover
import org.cleanpipe.library.resources.lb_videos
import org.cleanpipe.library.resources.lb_watch_later
import org.cleanpipe.library.resources.lb_watch_later_empty
import org.cleanpipe.ui.Formats
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.components.ActionPill
import org.cleanpipe.ui.components.ConfirmDialog
import org.cleanpipe.ui.components.MenuItem
import org.cleanpipe.ui.components.OverflowMenu
import org.cleanpipe.ui.components.PlaylistCover
import org.cleanpipe.ui.components.ScreenTopBar
import org.cleanpipe.ui.components.ScrollAwayHeader
import org.cleanpipe.ui.components.TextPromptDialog
import org.cleanpipe.ui.components.VideoRow
import org.cleanpipe.ui.components.VideoRowActions
import org.cleanpipe.ui.components.VideoRowSkeleton
import org.cleanpipe.ui.menu.VideoMenuEntry
import org.cleanpipe.ui.menu.VideoMenuSheet
import org.cleanpipe.ui.platform.PlatformFragment
import org.cleanpipe.ui.platform.rememberPlatformContext
import org.cleanpipe.ui.shareText
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.colorfulPageBackground
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.ui.totalDurationText
import org.cleanpipe.ui.videoDetailsText
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private enum class PageDialog { Rename, Delete, Clear, ClearLoved }

@Composable
fun PlaylistTab(
    fragment: PlatformFragment,
    isWatchLater: Boolean = false,
    isLoved: Boolean = false,
    playlistId: Long? = null,
    onBack: () -> Unit,
    onGone: () -> Unit = onBack,
    scrollAwayHeader: Boolean = true
) {
    val viewModel: PlaylistViewModel = viewModel(key = "playlist:$isWatchLater:$isLoved:$playlistId") {
        PlaylistViewModel(
            SavedStateHandle(
                buildMap {
                    put(PlaylistViewModel.ARG_WATCH_LATER, isWatchLater)
                    put(PlaylistViewModel.ARG_LOVED, isLoved)
                    if (playlistId != null) put(PlaylistViewModel.ARG_PLAYLIST_ID, playlistId)
                }
            )
        )
    }
    ScrollAwayHeader(scrollAwayHeader) {
        PlaylistTabContent(viewModel, fragment, onBack, onGone)
    }
}

@Composable
internal fun PlaylistTabContent(
    viewModel: PlaylistViewModel,
    fragment: PlatformFragment,
    onBack: () -> Unit,
    onGone: () -> Unit
) {
    val context = rememberPlatformContext()
    val videoActions = Library.host.videoActions
    val state by viewModel.state.collectAsStateWithLifecycle()
    val gone by viewModel.gone.collectAsStateWithLifecycle()
    var menuFor by remember { mutableStateOf<VideoItem?>(null) }
    var dialog by remember { mutableStateOf<PageDialog?>(null) }
    val colors = LocalUiColors.current

    LaunchedEffect(gone) { if (gone) onGone() }

    val videos = state.videos.orEmpty()
    val rowActions = VideoRowActions(
        // Like on YouTube, a video starts the playlist from there.
        open = { video -> videoActions.playAll(context, videos, videos.indexOf(video).coerceAtLeast(0)) },
        menu = { menuFor = it },
        press = videoActions::prefetch
    )

    val shareSubject = state.summary?.name ?: stringResource(
        if (state.isLoved) Res.string.lb_loved_videos else Res.string.lb_watch_later
    )
    val menu = buildList {
        if (!state.isLoved && videos.isNotEmpty()) {
            add(MenuItem(stringResource(Res.string.lb_share)) { viewModel.share { link -> shareText(context, shareSubject, link) } })
        }
        if (!state.isWatchLater && !state.isLoved) {
            add(MenuItem(stringResource(Res.string.lb_rename)) { dialog = PageDialog.Rename })
        }
        if (!state.isLoved && videos.any { it.isWatched }) {
            add(MenuItem(stringResource(Res.string.lb_remove_watched), viewModel::removeWatched))
        }
        when {
            state.isLoved -> if (videos.isNotEmpty()) {
                add(MenuItem(stringResource(Res.string.lb_clear_loved)) { dialog = PageDialog.ClearLoved })
            }
            state.isWatchLater -> if (videos.isNotEmpty()) {
                add(MenuItem(stringResource(Res.string.lb_clear_watch_later)) { dialog = PageDialog.Clear })
            }
            else -> add(MenuItem(stringResource(Res.string.lb_delete_playlist)) { dialog = PageDialog.Delete })
        }
    }

    Column(Modifier.fillMaxSize().background(colors.page)) {
        ScreenTopBar(
            title = when {
                state.isWatchLater -> stringResource(Res.string.lb_watch_later)
                state.isLoved -> stringResource(Res.string.lb_loved_videos)
                else -> ""
            },
            onBack = onBack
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
                        ActionPill(stringResource(Res.string.lb_play_all), UiIcons.Play, primary = true, onClick = {
                            videoActions.playAll(context, videos)
                        })
                        ActionPill(stringResource(Res.string.lb_shuffle), UiIcons.Shuffle, primary = false, onClick = {
                            videoActions.playAll(context, videos.shuffled())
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
                                state.isWatchLater -> Res.string.lb_watch_later_empty
                                state.isLoved -> Res.string.lb_loved_videos_empty
                                else -> Res.string.lb_playlist_empty
                            }
                        ),
                        color = colors.textSecondary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        modifier = Modifier.fillMaxWidth().padding(16.dp)
                    )
                }
                // A playlist may hold the same video twice: the entry's localId tells them apart.
                else -> itemsIndexed(
                    videos,
                    key = { index, video -> if (video.localId >= 0L) "entry-${video.localId}" else "idx-$index-${video.url}" },
                    contentType = { _, _ -> "video" }
                ) { _, video ->
                    VideoRow(video, videoDetailsText(video, withChannel = false), rowActions)
                }
            }
        }
    }

    VideoMenuSheet(
        video = menuFor,
        fragment = fragment,
        actions = videoActions,
        onDismiss = { menuFor = null },
        extraEntries = { video ->
            buildList {
                add(
                    VideoMenuEntry(
                        UiIcons.Remove,
                        stringResource(
                            when {
                                state.isLoved -> Res.string.lb_remove_from_loved
                                state.isWatchLater -> Res.string.lb_remove_from_watch_later
                                else -> Res.string.lb_remove_from_playlist
                            }
                        )
                    ) { viewModel.remove(video) }
                )
                if (!state.isWatchLater && !state.isLoved) {
                    add(VideoMenuEntry(UiIcons.Cover, stringResource(Res.string.lb_use_as_cover)) { viewModel.setCover(video) })
                }
            }
        }
    )

    when (dialog) {
        null -> Unit
        PageDialog.Rename -> TextPromptDialog(
            title = stringResource(Res.string.lb_rename_playlist),
            confirmLabel = stringResource(Res.string.lb_rename),
            initial = state.summary?.name.orEmpty(),
            onConfirm = viewModel::rename,
            onDismiss = { dialog = null }
        )
        PageDialog.Delete -> ConfirmDialog(
            title = stringResource(Res.string.lb_delete_playlist_title, state.summary?.name.orEmpty()),
            message = stringResource(Res.string.lb_delete_playlist_message),
            confirmLabel = stringResource(Res.string.lb_delete),
            onConfirm = viewModel::delete,
            onDismiss = { dialog = null }
        )
        PageDialog.Clear -> ConfirmDialog(
            title = stringResource(Res.string.lb_clear_watch_later_title),
            message = stringResource(Res.string.lb_clear_watch_later_message),
            confirmLabel = stringResource(Res.string.lb_clear),
            onConfirm = viewModel::removeAll,
            onDismiss = { dialog = null }
        )
        PageDialog.ClearLoved -> ConfirmDialog(
            title = stringResource(Res.string.lb_clear_loved_title),
            message = stringResource(Res.string.lb_clear_loved_message),
            confirmLabel = stringResource(Res.string.lb_clear),
            onConfirm = viewModel::removeAll,
            onDismiss = { dialog = null }
        )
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
        val count = pluralStringResource(Res.plurals.lb_videos, it.size, Formats.compactCount(it.size.toLong()))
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
            listOfNotNull(size, stringResource(Res.string.lb_saved_on_device)).joinToString(" · "),
            color = colors.textSecondary,
            fontSize = 13.sp
        )
    }
}
