package org.cleanpipe.upnext.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.components.ConfirmDialog
import org.cleanpipe.ui.components.InfoBoxDialog
import org.cleanpipe.ui.components.InfoboxDoodle
import org.cleanpipe.ui.components.LocalTabReselectTicks
import org.cleanpipe.ui.components.TextPromptDialog
import org.cleanpipe.ui.components.pressScale
import org.cleanpipe.ui.platform.PlatformBackHandler
import org.cleanpipe.ui.platform.PlatformFragment
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.upnext.ListenedSongEntry
import org.cleanpipe.upnext.PlayModeArtistDetail
import org.cleanpipe.upnext.PlayModeArtistItem
import org.cleanpipe.upnext.PlayModePlaylistItem
import org.cleanpipe.upnext.PlayModeSearchFilter
import org.cleanpipe.upnext.PlayModeTrackItem
import org.cleanpipe.upnext.UpNextState
import org.cleanpipe.upnext.resources.Res
import org.cleanpipe.upnext.resources.pm_create
import org.cleanpipe.upnext.resources.pm_delete
import org.cleanpipe.upnext.resources.pm_delete_playlist_message
import org.cleanpipe.upnext.resources.pm_delete_playlist_title
import org.cleanpipe.upnext.resources.pm_intro_body
import org.cleanpipe.upnext.resources.pm_intro_got_it
import org.cleanpipe.upnext.resources.pm_intro_title
import org.cleanpipe.upnext.resources.pm_new_playlist
import org.cleanpipe.upnext.resources.pm_playlist_name
import org.cleanpipe.upnext.resources.pm_rename
import org.cleanpipe.upnext.resources.pm_rename_playlist
import org.cleanpipe.upnext.resources.pm_tab_home
import org.cleanpipe.upnext.resources.pm_tab_library
import org.cleanpipe.upnext.resources.pm_tab_search
import org.jetbrains.compose.resources.stringResource

/** Actions handled by the Play Mode Spotify-alternative hub. */
internal class UpNextActions(
    val playPlaylist: (PlayModePlaylistItem) -> Unit,
    val openPlaylist: (PlayModePlaylistItem) -> Unit,
    val createPlaylist: (String) -> Unit,
    val renamePlaylist: (Long, String) -> Unit,
    val deletePlaylist: (PlayModePlaylistItem) -> Unit,
    val playSong: (ListenedSongEntry) -> Unit,
    val removeSong: (ListenedSongEntry) -> Unit,
    val openSettings: () -> Unit,
    val markPlayModeIntroSeen: () -> Unit = {},
    val markSongsIntroSeen: () -> Unit = {},
    val videoActions: VideoActions,
    val search: (String, PlayModeSearchFilter) -> Unit = { _, _ -> },
    val loadMoreSearch: () -> Unit = {},
    val clearSearch: () -> Unit = {},
    val deleteSearchHistory: (String) -> Unit = {},
    val openLocalPlaylistDetail: (PlayModePlaylistItem) -> Unit = {},
    val openRemotePlaylistDetail: (PlayModePlaylistItem) -> Unit = {},
    val loadMoreCollectionTracks: () -> Unit = {},
    val openLikedSongsDetail: () -> Unit = {},
    val openTopSongsDetail: () -> Unit = {},
    val closeCollectionDetail: () -> Unit = {},
    val openArtistDetail: (PlayModeArtistItem) -> Unit = {},
    val loadMoreArtistTracks: () -> Unit = {},
    val closeArtistDetail: () -> Unit = {},
    val toggleFollowArtist: (PlayModeArtistDetail) -> Unit = {},
    val playTracks: (List<PlayModeTrackItem>, Int, Boolean, String) -> Unit = { _, _, _, _ -> },
    val enqueueTrack: (PlayModeTrackItem) -> Unit = {},
    val toggleLovedTrack: (PlayModeTrackItem) -> Unit = {},
    val addTrackToPlaylist: (Long, PlayModeTrackItem) -> Unit = { _, _ -> },
    val openTrackRadio: (PlayModeTrackItem, Boolean) -> Unit = { _, _ -> },
    val openCurrentRadio: (Boolean) -> Unit = {},
    val openLiveJam: () -> Unit = {},
    val openAudioOutput: () -> Unit = {},
    val openNowPlaying: () -> Unit = {},
    val shareItem: (String, String, String?) -> Unit = { _, _, _ -> },
    val copyLink: (String) -> Unit = {},
    val playlistsGridByDefault: Boolean = false
)

private enum class PmRootTab { HOME, SEARCH, LIBRARY }
private enum class PmSubPage { NONE, COLLECTION, ARTIST, HISTORY, PROFILE, SETTINGS }

private sealed interface PlaylistDialogState {
    data object Create : PlaylistDialogState
    data class Rename(val playlist: PlayModePlaylistItem) : PlaylistDialogState
    data class Delete(val playlist: PlayModePlaylistItem) : PlaylistDialogState
}

private data class ShareOverlayTarget(
    val title: String,
    val subtitle: String,
    val url: String,
    val thumbnailUrl: String?
)

/**
 * Root Play Mode (PM) hub composable: Spotify-inspired multi-page music experience inside
 * CleanPipe with Home, Search/Browse, Your Library, Playlist/Album Detail, Artist, Listening
 * History, Profile, Settings, full-screen Context Menu, and Share Overlay.
 */
@Composable
internal fun UpNextContent(
    state: UpNextState,
    actions: UpNextActions,
    @Suppress("UNUSED_PARAMETER") fragment: PlatformFragment
) {
    val colors = LocalUiColors.current
    val palette = pmPalette(colors)
    val reselectTicks = LocalTabReselectTicks.current

    var rootTab by rememberSaveable { mutableStateOf(PmRootTab.HOME) }
    var subPage by rememberSaveable { mutableStateOf(PmSubPage.NONE) }
    var activeSearch by rememberSaveable { mutableStateOf(false) }
    var searchText by rememberSaveable { mutableStateOf("") }

    var contextTrack by remember { mutableStateOf<PlayModeTrackItem?>(null) }
    var shareTarget by remember { mutableStateOf<ShareOverlayTarget?>(null) }
    var addToPlaylistTrack by remember { mutableStateOf<PlayModeTrackItem?>(null) }
    var playlistDialog by remember { mutableStateOf<PlaylistDialogState?>(null) }
    var showIntro by remember { mutableStateOf(false) }

    LaunchedEffect(state.playModeIntroSeen) {
        if (!state.playModeIntroSeen) {
            showIntro = true
        }
    }

    // Re-tapping the PM tab pops back to the top of the current root page
    var lastTick by remember { mutableStateOf(reselectTicks) }
    LaunchedEffect(reselectTicks) {
        if (reselectTicks != lastTick) {
            lastTick = reselectTicks
            subPage = PmSubPage.NONE
            activeSearch = false
            actions.closeCollectionDetail()
            actions.closeArtistDetail()
        }
    }

    val openPlaylistDetail: (PlayModePlaylistItem) -> Unit = { pl ->
        if (pl.isRemote) {
            actions.openRemotePlaylistDetail(pl)
        } else {
            actions.openLocalPlaylistDetail(pl)
        }
        subPage = PmSubPage.COLLECTION
    }

    val openArtist: (PlayModeArtistItem) -> Unit = { artist ->
        actions.openArtistDetail(artist)
        subPage = PmSubPage.ARTIST
    }

    val closeSubPage: () -> Unit = {
        when (subPage) {
            PmSubPage.COLLECTION -> actions.closeCollectionDetail()
            PmSubPage.ARTIST -> actions.closeArtistDetail()
            else -> Unit
        }
        subPage = PmSubPage.NONE
    }

    // Handle system Back cleanly across overlays, active search, and sub-pages
    PlatformBackHandler(
        enabled = shareTarget != null ||
            contextTrack != null ||
            addToPlaylistTrack != null ||
            subPage != PmSubPage.NONE ||
            activeSearch ||
            rootTab != PmRootTab.HOME
    ) {
        when {
            shareTarget != null -> shareTarget = null
            contextTrack != null -> contextTrack = null
            addToPlaylistTrack != null -> addToPlaylistTrack = null
            subPage != PmSubPage.NONE -> closeSubPage()
            activeSearch -> {
                activeSearch = false
                searchText = ""
                actions.clearSearch()
            }
            rootTab != PmRootTab.HOME -> rootTab = PmRootTab.HOME
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Spotify 3-pillar switcher (Home · Search · Your Library) on root pages
            if (subPage == PmSubPage.NONE && !activeSearch) {
                PmRootNavBar(
                    selected = rootTab,
                    palette = palette,
                    onSelect = { tab -> rootTab = tab }
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (subPage) {
                    PmSubPage.COLLECTION -> {
                        val detail = state.activeCollection
                        if (detail != null) {
                            PmCollectionDetailPage(
                                detail = detail,
                                state = state,
                                palette = palette,
                                onBack = closeSubPage,
                                onPlayAll = { tracks, index, shuffle ->
                                    actions.playTracks(tracks, index, shuffle, detail.title)
                                },
                                onTrackMore = { contextTrack = it },
                                onStartRadio = { track -> actions.openTrackRadio(track, false) },
                                onShareCollection = {
                                    val url = detail.remoteUrl ?: return@PmCollectionDetailPage
                                    shareTarget = ShareOverlayTarget(
                                        title = detail.title,
                                        subtitle = detail.creator,
                                        url = url,
                                        thumbnailUrl = detail.coverUrl
                                    )
                                },
                                onLoadMore = actions.loadMoreCollectionTracks
                            )
                        } else {
                            subPage = PmSubPage.NONE
                        }
                    }

                    PmSubPage.ARTIST -> {
                        val artistDetail = state.activeArtist
                        if (artistDetail != null) {
                            PmArtistPage(
                                artist = artistDetail,
                                state = state,
                                palette = palette,
                                onBack = closeSubPage,
                                onToggleFollow = { actions.toggleFollowArtist(artistDetail) },
                                onPlayTracks = { tracks, index, shuffle ->
                                    actions.playTracks(tracks, index, shuffle, artistDetail.name)
                                },
                                onTrackMore = { contextTrack = it },
                                onStartArtistRadio = { track -> actions.openTrackRadio(track, true) },
                                onLoadMore = actions.loadMoreArtistTracks
                            )
                        } else {
                            subPage = PmSubPage.NONE
                        }
                    }

                    PmSubPage.HISTORY -> {
                        PmHistoryPage(
                            state = state,
                            palette = palette,
                            onBack = closeSubPage,
                            onPlaySong = actions.playSong,
                            onTrackMore = { contextTrack = it },
                            onOpenSettings = actions.openSettings
                        )
                    }

                    PmSubPage.PROFILE -> {
                        PmProfilePage(
                            state = state,
                            palette = palette,
                            onBack = closeSubPage,
                            onOpenSettings = { subPage = PmSubPage.SETTINGS },
                            onOpenPlaylist = openPlaylistDetail,
                            onSeeAllPlaylists = {
                                subPage = PmSubPage.NONE
                                rootTab = PmRootTab.LIBRARY
                            },
                            onOpenArtist = openArtist
                        )
                    }

                    PmSubPage.SETTINGS -> {
                        PmSettingsPage(
                            state = state,
                            palette = palette,
                            onBack = closeSubPage,
                            onOpenProfile = { subPage = PmSubPage.PROFILE },
                            onOpenLiveJam = actions.openLiveJam,
                            onOpenAudioOutput = actions.openAudioOutput,
                            onOpenHistory = { subPage = PmSubPage.HISTORY },
                            onOpenAppSettings = actions.openSettings
                        )
                    }

                    PmSubPage.NONE -> {
                        AnimatedContent(
                            targetState = rootTab,
                            transitionSpec = {
                                fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                            },
                            label = "pmRootTab"
                        ) { tab ->
                            when (tab) {
                                PmRootTab.HOME -> PmHomePage(
                                    state = state,
                                    palette = palette,
                                    onOpenHistory = { subPage = PmSubPage.HISTORY },
                                    onOpenProfile = { subPage = PmSubPage.PROFILE },
                                    onOpenSettings = { subPage = PmSubPage.SETTINGS },
                                    onOpenLiveJam = actions.openLiveJam,
                                    onOpenCurrentRadio = { actions.openCurrentRadio(false) },
                                    onOpenLikedSongs = {
                                        actions.openLikedSongsDetail()
                                        subPage = PmSubPage.COLLECTION
                                    },
                                    onOpenTopSongs = {
                                        actions.openTopSongsDetail()
                                        subPage = PmSubPage.COLLECTION
                                    },
                                    onOpenPlaylist = openPlaylistDetail,
                                    onOpenArtist = openArtist,
                                    onPlayTrack = { track ->
                                        actions.playTracks(listOf(track), 0, false, track.title)
                                    },
                                    onOpenTrackRadio = { track -> actions.openTrackRadio(track, false) },
                                    onOpenSearch = {
                                        rootTab = PmRootTab.SEARCH
                                        activeSearch = true
                                    }
                                )

                                PmRootTab.SEARCH -> PmSearchPage(
                                    state = state,
                                    palette = palette,
                                    activeSearch = activeSearch,
                                    queryText = searchText,
                                    onQueryChange = {
                                        searchText = it
                                        if (it.isBlank()) actions.clearSearch()
                                    },
                                    onEnterActiveSearch = { activeSearch = true },
                                    onCancelActiveSearch = {
                                        activeSearch = false
                                        searchText = ""
                                        actions.clearSearch()
                                    },
                                    onSubmitSearch = { q, filter -> actions.search(q, filter) },
                                    onLoadMore = actions.loadMoreSearch,
                                    onDeleteRecentSearch = actions.deleteSearchHistory,
                                    onPlayTrack = { track, all ->
                                        val idx = all.indexOfFirst { it.url == track.url }.coerceAtLeast(0)
                                        actions.playTracks(all, idx, false, state.search.query.ifBlank { track.title })
                                    },
                                    onTrackMore = { contextTrack = it },
                                    onOpenArtist = openArtist,
                                    onOpenPlaylist = openPlaylistDetail
                                )

                                PmRootTab.LIBRARY -> PmLibraryPage(
                                    state = state,
                                    palette = palette,
                                    gridByDefault = actions.playlistsGridByDefault,
                                    onOpenProfile = { subPage = PmSubPage.PROFILE },
                                    onCreatePlaylist = { playlistDialog = PlaylistDialogState.Create },
                                    onOpenLikedSongs = {
                                        actions.openLikedSongsDetail()
                                        subPage = PmSubPage.COLLECTION
                                    },
                                    onOpenHistory = { subPage = PmSubPage.HISTORY },
                                    onOpenPlaylist = openPlaylistDetail,
                                    onPlayPlaylist = actions.playPlaylist,
                                    onRenamePlaylist = { playlistDialog = PlaylistDialogState.Rename(it) },
                                    onDeletePlaylist = { playlistDialog = PlaylistDialogState.Delete(it) },
                                    onOpenArtist = openArtist
                                )
                            }
                        }
                    }
                }
            }
        }

        // Full-screen Spotify Track Context Overlay (PDF Pages 6 & 8)
        contextTrack?.let { track ->
            PmTrackContextOverlay(
                track = track,
                isLoved = track.url in state.lovedUrls,
                onDismiss = { contextTrack = null },
                onToggleLove = { actions.toggleLovedTrack(track) },
                onAddToPlaylist = { addToPlaylistTrack = track },
                onAddToQueue = { actions.enqueueTrack(track) },
                onSongRadio = { actions.openTrackRadio(track, false) },
                onArtistRadio = { actions.openTrackRadio(track, true) },
                onViewArtist = {
                    val artistUrl = track.uploaderUrl ?: return@PmTrackContextOverlay
                    openArtist(
                        PlayModeArtistItem(
                            serviceId = track.serviceId,
                            url = artistUrl,
                            name = track.uploader.ifBlank { artistUrl }
                        )
                    )
                },
                onShare = {
                    shareTarget = ShareOverlayTarget(
                        title = track.title,
                        subtitle = track.uploader,
                        url = track.url,
                        thumbnailUrl = track.thumbnailUrl
                    )
                }
            )
        }

        // Full-screen Spotify Share Overlay (PDF Page 9)
        shareTarget?.let { target ->
            PmShareOverlay(
                title = target.title,
                subtitle = target.subtitle,
                thumbnailUrl = target.thumbnailUrl,
                onDismiss = { shareTarget = null },
                onCopyLink = { actions.copyLink(target.url) },
                onShareSystem = { actions.shareItem(target.title, target.url, target.thumbnailUrl) }
            )
        }
    }

    // Add-to-playlist picker sheet
    addToPlaylistTrack?.let { track ->
        PmAddToPlaylistSheet(
            playlists = state.playlists.orEmpty(),
            palette = palette,
            onDismiss = { addToPlaylistTrack = null },
            onSelect = { pl -> actions.addTrackToPlaylist(pl.id, track) },
            onCreateNew = { playlistDialog = PlaylistDialogState.Create }
        )
    }

    // Create / Rename / Delete playlist dialogs
    when (val dlg = playlistDialog) {
        PlaylistDialogState.Create -> {
            TextPromptDialog(
                title = stringResource(Res.string.pm_new_playlist),
                placeholder = stringResource(Res.string.pm_playlist_name),
                confirmLabel = stringResource(Res.string.pm_create),
                onConfirm = { name ->
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) actions.createPlaylist(trimmed)
                    playlistDialog = null
                },
                onDismiss = { playlistDialog = null }
            )
        }

        is PlaylistDialogState.Rename -> {
            TextPromptDialog(
                title = stringResource(Res.string.pm_rename_playlist),
                placeholder = stringResource(Res.string.pm_playlist_name),
                initial = dlg.playlist.name,
                confirmLabel = stringResource(Res.string.pm_rename),
                onConfirm = { name ->
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) actions.renamePlaylist(dlg.playlist.id, trimmed)
                    playlistDialog = null
                },
                onDismiss = { playlistDialog = null }
            )
        }

        is PlaylistDialogState.Delete -> {
            ConfirmDialog(
                title = stringResource(Res.string.pm_delete_playlist_title),
                message = stringResource(Res.string.pm_delete_playlist_message, dlg.playlist.name),
                confirmLabel = stringResource(Res.string.pm_delete),
                onConfirm = {
                    actions.deletePlaylist(dlg.playlist)
                    playlistDialog = null
                },
                onDismiss = { playlistDialog = null }
            )
        }

        null -> Unit
    }

    if (showIntro) {
        InfoBoxDialog(
            title = stringResource(Res.string.pm_intro_title),
            message = stringResource(Res.string.pm_intro_body),
            primaryLabel = stringResource(Res.string.pm_intro_got_it),
            onPrimary = {
                showIntro = false
                actions.markPlayModeIntroSeen()
            },
            onDismiss = {
                showIntro = false
                actions.markPlayModeIntroSeen()
            },
            doodle = InfoboxDoodle.PLAYBACK
        )
    }
}

@Composable
private fun PmRootNavBar(
    selected: PmRootTab,
    palette: PmPalette,
    onSelect: (PmRootTab) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.bg)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            PmNavPill(
                label = stringResource(Res.string.pm_tab_home),
                icon = if (selected == PmRootTab.HOME) PmIcons.HomeFilled else PmIcons.Home,
                selected = selected == PmRootTab.HOME,
                palette = palette,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(PmRootTab.HOME) }
            )
            PmNavPill(
                label = stringResource(Res.string.pm_tab_search),
                icon = UiIcons.Search,
                selected = selected == PmRootTab.SEARCH,
                palette = palette,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(PmRootTab.SEARCH) }
            )
            PmNavPill(
                label = stringResource(Res.string.pm_tab_library),
                icon = if (selected == PmRootTab.LIBRARY) PmIcons.LibraryFilled else PmIcons.Library,
                selected = selected == PmRootTab.LIBRARY,
                palette = palette,
                modifier = Modifier.weight(1.15f),
                onClick = { onSelect(PmRootTab.LIBRARY) }
            )
        }
        HorizontalDivider(color = palette.border, thickness = 0.5.dp)
    }
}

@Composable
private fun PmNavPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    palette: PmPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .pressScale(interaction, pressedScale = 0.96f)
            .clip(CircleShape)
            .background(if (selected) palette.accent else palette.chip)
            .border(
                width = if (selected) 0.dp else 0.75.dp,
                color = if (selected) Color.Transparent else palette.border,
                shape = CircleShape
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (selected) palette.onAccent else palette.ink,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            color = if (selected) palette.onAccent else palette.ink,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}
