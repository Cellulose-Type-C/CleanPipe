package org.cleanpipe.upnext.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.ui.components.MenuItem
import org.cleanpipe.ui.components.OverflowMenu
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.upnext.PlayModeArtistItem
import org.cleanpipe.upnext.PlayModePlaylistItem
import org.cleanpipe.upnext.UpNextState
import org.cleanpipe.upnext.resources.Res
import org.cleanpipe.upnext.resources.pm_artist_label
import org.cleanpipe.upnext.resources.pm_clear_search
import org.cleanpipe.upnext.resources.pm_delete_playlist
import org.cleanpipe.upnext.resources.pm_filter_artists
import org.cleanpipe.upnext.resources.pm_filter_history
import org.cleanpipe.upnext.resources.pm_filter_liked
import org.cleanpipe.upnext.resources.pm_filter_playlists
import org.cleanpipe.upnext.resources.pm_liked_songs
import org.cleanpipe.upnext.resources.pm_listening_history
import org.cleanpipe.upnext.resources.pm_more_options
import org.cleanpipe.upnext.resources.pm_new_playlist
import org.cleanpipe.upnext.resources.pm_play_in_play_mode
import org.cleanpipe.upnext.resources.pm_playlist_label
import org.cleanpipe.upnext.resources.pm_playlist_videos
import org.cleanpipe.upnext.resources.pm_profile
import org.cleanpipe.upnext.resources.pm_remove_from_library
import org.cleanpipe.upnext.resources.pm_rename
import org.cleanpipe.upnext.resources.pm_search_library
import org.cleanpipe.upnext.resources.pm_sort_az
import org.cleanpipe.upnext.resources.pm_sort_recents
import org.cleanpipe.upnext.resources.pm_sort_tracks
import org.cleanpipe.upnext.resources.pm_tab_library
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private enum class LibraryFilter { ALL, PLAYLISTS, ARTISTS, LIKED, HISTORY }
private enum class LibrarySort { RECENTS, AZ, TRACKS }

/**
 * Spotify-inspired Play Mode Your Library page (PDF Page 12).
 *
 * Includes profile avatar button, filter chips (Playlists / Artists / Liked / History), sort
 * switcher, list/grid toggle, pinned Liked Songs & Listening History rows, local/remote playlists,
 * and followed/listened artists.
 */
@Composable
internal fun PmLibraryPage(
    state: UpNextState,
    palette: PmPalette,
    gridByDefault: Boolean = false,
    onOpenProfile: () -> Unit,
    onCreatePlaylist: () -> Unit,
    onOpenLikedSongs: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenPlaylist: (PlayModePlaylistItem) -> Unit,
    onPlayPlaylist: (PlayModePlaylistItem) -> Unit,
    onRenamePlaylist: (PlayModePlaylistItem) -> Unit,
    onDeletePlaylist: (PlayModePlaylistItem) -> Unit,
    onOpenArtist: (PlayModeArtistItem) -> Unit
) {
    var filter by rememberSaveable { mutableStateOf(LibraryFilter.ALL) }
    var sort by rememberSaveable { mutableStateOf(LibrarySort.RECENTS) }
    // Keyed on the setting so changing "List view mode" in Settings re-seeds the layout.
    var gridView by rememberSaveable(gridByDefault) { mutableStateOf(gridByDefault) }
    var filtering by rememberSaveable { mutableStateOf(false) }
    var filterQuery by rememberSaveable { mutableStateOf("") }

    val q = filterQuery.trim().lowercase()
    val rawPlaylists = state.playlists.orEmpty()
    val sortedPlaylists = remember(rawPlaylists, sort, q) {
        val matching = if (q.isEmpty()) rawPlaylists else rawPlaylists.filter {
            it.name.lowercase().contains(q) || it.uploader.orEmpty().lowercase().contains(q)
        }
        when (sort) {
            LibrarySort.RECENTS -> matching
            LibrarySort.AZ -> matching.sortedBy { it.name.lowercase() }
            LibrarySort.TRACKS -> matching.sortedByDescending { it.videoCount }
        }
    }
    val shownArtists = remember(state.artists, sort, q) {
        val matching = if (q.isEmpty()) state.artists else state.artists.filter {
            it.name.lowercase().contains(q)
        }
        if (sort == LibrarySort.AZ) matching.sortedBy { it.name.lowercase() } else matching
    }

    val showLiked = (filter == LibraryFilter.ALL || filter == LibraryFilter.PLAYLISTS || filter == LibraryFilter.LIKED) &&
        (q.isEmpty() || "liked songs".contains(q))
    val showHistory = (filter == LibraryFilter.ALL || filter == LibraryFilter.HISTORY) &&
        (q.isEmpty() || "listening history".contains(q) || "songs".contains(q))
    val showPlaylists = filter == LibraryFilter.ALL || filter == LibraryFilter.PLAYLISTS
    val showArtists = filter == LibraryFilter.ALL || filter == LibraryFilter.ARTISTS

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        // Header: Avatar + "Your Library" + Search + "+" (PDF Page 12)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 6.dp)
        ) {
            val avatarInteraction = remember { MutableInteractionSource() }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(PmLikedGradient))
                    .clickable(
                        interactionSource = avatarInteraction,
                        indication = LocalIndication.current,
                        onClickLabel = stringResource(Res.string.pm_profile),
                        onClick = onOpenProfile
                    )
            ) {
                Icon(
                    UiIcons.Person,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(Res.string.pm_tab_library),
                color = palette.ink,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            PmIconButton(
                icon = UiIcons.Search,
                description = stringResource(Res.string.pm_search_library),
                tint = if (filtering) palette.accent else palette.ink,
                size = 40.dp,
                iconSize = 21.dp,
                onClick = {
                    filtering = !filtering
                    if (!filtering) filterQuery = ""
                }
            )
            PmIconButton(
                icon = UiIcons.Plus,
                description = stringResource(Res.string.pm_new_playlist),
                tint = palette.ink,
                size = 40.dp,
                iconSize = 23.dp,
                onClick = onCreatePlaylist
            )
        }

        if (filtering) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .height(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.surfaceElevated)
                    .padding(horizontal = 12.dp)
            ) {
                Icon(UiIcons.Search, contentDescription = null, tint = palette.inkMuted, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (filterQuery.isEmpty()) {
                        Text(stringResource(Res.string.pm_search_library), color = palette.inkMuted, fontSize = 14.sp)
                    }
                    BasicTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        singleLine = true,
                        cursorBrush = SolidColor(palette.accent),
                        textStyle = TextStyle(color = palette.ink, fontSize = 14.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (filterQuery.isNotEmpty()) {
                    PmIconButton(
                        icon = UiIcons.Close,
                        description = stringResource(Res.string.pm_clear_search),
                        tint = palette.inkMuted,
                        size = 28.dp,
                        iconSize = 15.dp,
                        onClick = { filterQuery = "" }
                    )
                }
            }
        }

        // Filter chips (Playlists / Artists / Liked / History — PDF Page 12)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            val chips = listOf(
                LibraryFilter.PLAYLISTS to stringResource(Res.string.pm_filter_playlists),
                LibraryFilter.ARTISTS to stringResource(Res.string.pm_filter_artists),
                LibraryFilter.LIKED to stringResource(Res.string.pm_filter_liked),
                LibraryFilter.HISTORY to stringResource(Res.string.pm_filter_history)
            )
            chips.forEach { (chipFilter, label) ->
                val selected = filter == chipFilter
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) palette.accent else Color.Transparent)
                        .border(
                            width = if (selected) 0.dp else 1.dp,
                            color = if (selected) Color.Transparent else palette.border,
                            shape = CircleShape
                        )
                        .clickable {
                            filter = if (selected) LibraryFilter.ALL else chipFilter
                        }
                        .padding(horizontal = 15.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = label,
                        color = if (selected) palette.onAccent else palette.ink,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // Sort bar (PDF Page 12)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 2.dp, bottom = 4.dp)
        ) {
            val sortLabel = when (sort) {
                LibrarySort.RECENTS -> stringResource(Res.string.pm_sort_recents)
                LibrarySort.AZ -> stringResource(Res.string.pm_sort_az)
                LibrarySort.TRACKS -> stringResource(Res.string.pm_sort_tracks)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable {
                        sort = when (sort) {
                            LibrarySort.RECENTS -> LibrarySort.AZ
                            LibrarySort.AZ -> LibrarySort.TRACKS
                            LibrarySort.TRACKS -> LibrarySort.RECENTS
                        }
                    }
                    .padding(vertical = 6.dp, horizontal = 2.dp)
            ) {
                Icon(
                    PmIcons.SortArrows,
                    contentDescription = null,
                    tint = palette.ink,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = sortLabel,
                    color = palette.ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.weight(1f))
        }

        if (gridView) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 112.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (showLiked) {
                    item(key = "grid_liked") {
                        LibraryGridPinnedTile(
                            title = stringResource(Res.string.pm_liked_songs),
                            subtitle = pluralStringResource(
                                Res.plurals.pm_playlist_videos,
                                state.lovedSongs.size,
                                state.lovedSongs.size
                            ),
                            gradient = PmLikedGradient,
                            icon = PmIcons.HeartFilled,
                            palette = palette,
                            onClick = onOpenLikedSongs
                        )
                    }
                }
                if (showHistory) {
                    item(key = "grid_history") {
                        val count = state.songs?.size ?: 0
                        LibraryGridPinnedTile(
                            title = stringResource(Res.string.pm_listening_history),
                            subtitle = pluralStringResource(Res.plurals.pm_playlist_videos, count, count),
                            gradient = PmHistoryGradient,
                            icon = UiIcons.History,
                            palette = palette,
                            onClick = onOpenHistory
                        )
                    }
                }
                if (showPlaylists) {
                    items(sortedPlaylists, key = { "gpl:${it.isRemote}:${it.id}" }) { pl ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenPlaylist(pl) }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(palette.placeholder)
                            ) {
                                PmCoverSquare(
                                    url = pl.thumbnailUrl,
                                    size = 180.dp,
                                    cornerRadius = 6.dp,
                                    placeholder = palette.placeholder
                                )
                            }
                            Spacer(Modifier.height(7.dp))
                            Text(
                                text = pl.name,
                                color = palette.ink,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = playlistSubtitle(pl),
                                color = palette.inkMuted,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (showArtists) {
                    items(shownArtists, key = { "gart:${it.url}" }) { artist ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenArtist(artist) }
                        ) {
                            PmArtistAvatar(
                                url = artist.avatarUrl,
                                name = artist.name,
                                size = 140.dp,
                                placeholder = palette.placeholder,
                                ink = palette.ink
                            )
                            Spacer(Modifier.height(7.dp))
                            Text(
                                text = artist.name,
                                color = palette.ink,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(Res.string.pm_artist_label),
                                color = palette.inkMuted,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(top = 4.dp, bottom = 112.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (showLiked) {
                    item(key = "row_liked") {
                        LibraryPinnedRow(
                            title = stringResource(Res.string.pm_liked_songs),
                            subtitle = "${stringResource(Res.string.pm_playlist_label)} · " +
                                pluralStringResource(
                                    Res.plurals.pm_playlist_videos,
                                    state.lovedSongs.size,
                                    state.lovedSongs.size
                                ),
                            gradient = PmLikedGradient,
                            icon = PmIcons.HeartFilled,
                            palette = palette,
                            onClick = onOpenLikedSongs
                        )
                    }
                }
                if (showHistory) {
                    item(key = "row_history") {
                        val count = state.songs?.size ?: 0
                        LibraryPinnedRow(
                            title = stringResource(Res.string.pm_listening_history),
                            subtitle = pluralStringResource(Res.plurals.pm_playlist_videos, count, count),
                            gradient = PmHistoryGradient,
                            icon = UiIcons.History,
                            palette = palette,
                            onClick = onOpenHistory
                        )
                    }
                }
                if (showPlaylists) {
                    items(sortedPlaylists, key = { "lpl:${it.isRemote}:${it.id}" }) { pl ->
                        LibraryPlaylistRow(
                            playlist = pl,
                            palette = palette,
                            onOpen = { onOpenPlaylist(pl) },
                            onPlay = { onPlayPlaylist(pl) },
                            onRename = { onRenamePlaylist(pl) },
                            onDelete = { onDeletePlaylist(pl) }
                        )
                    }
                }
                if (showArtists) {
                    items(shownArtists, key = { "lart:${it.url}" }) { artist ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenArtist(artist) }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            PmArtistAvatar(
                                url = artist.avatarUrl,
                                name = artist.name,
                                size = 56.dp,
                                placeholder = palette.placeholder,
                                ink = palette.ink
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = artist.name,
                                    color = palette.ink,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(Res.string.pm_artist_label),
                                    color = palette.inkMuted,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryPinnedRow(
    title: String,
    subtitle: String,
    gradient: List<Color>,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    palette: PmPalette,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Brush.linearGradient(gradient))
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.ink,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(
                    PmIcons.Pin,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = subtitle,
                    color = palette.inkMuted,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun LibraryGridPinnedTile(
    title: String,
    subtitle: String,
    gradient: List<Color>,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    palette: PmPalette,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(6.dp))
                .background(Brush.linearGradient(gradient))
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(44.dp))
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = title,
            color = palette.ink,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            color = palette.inkMuted,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LibraryPlaylistRow(
    playlist: PlayModePlaylistItem,
    palette: PmPalette,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
    ) {
        PmCoverSquare(
            url = playlist.thumbnailUrl,
            size = 56.dp,
            cornerRadius = 4.dp,
            placeholder = palette.placeholder
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                color = palette.ink,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = playlistSubtitle(playlist),
                color = palette.inkMuted,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box {
            PmIconButton(
                icon = UiIcons.More,
                description = stringResource(Res.string.pm_more_options),
                tint = palette.inkMuted,
                size = 38.dp,
                iconSize = 18.dp,
                onClick = { menuOpen = true }
            )
            val menuItems = buildList {
                add(MenuItem(stringResource(Res.string.pm_play_in_play_mode), UiIcons.Play, onClick = onPlay))
                if (!playlist.isRemote) {
                    add(MenuItem(stringResource(Res.string.pm_rename), UiIcons.Edit, onClick = onRename))
                }
                add(
                    MenuItem(
                        label = stringResource(
                            if (playlist.isRemote) Res.string.pm_remove_from_library else Res.string.pm_delete_playlist
                        ),
                        icon = UiIcons.Remove,
                        destructive = true,
                        onClick = onDelete
                    )
                )
            }
            OverflowMenu(
                expanded = menuOpen,
                onDismiss = { menuOpen = false },
                items = menuItems
            )
        }
    }
}

@Composable
private fun playlistSubtitle(playlist: PlayModePlaylistItem): String {
    val label = stringResource(Res.string.pm_playlist_label)
    val countText = if (playlist.videoCount >= 0L) {
        pluralStringResource(Res.plurals.pm_playlist_videos, playlist.videoCount.toInt(), playlist.videoCount.toInt())
    } else {
        null
    }
    return buildString {
        append(label)
        if (!playlist.uploader.isNullOrBlank()) {
            append(" · ")
            append(playlist.uploader)
        } else if (countText != null) {
            append(" · ")
            append(countText)
        }
    }
}
