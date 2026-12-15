package org.cleanpipe.upnext.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.ui.components.pressScale
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.upnext.PlayModeArtistItem
import org.cleanpipe.upnext.PlayModePlaylistItem
import org.cleanpipe.upnext.PlayModeTrackItem
import org.cleanpipe.upnext.UpNextState
import org.cleanpipe.upnext.resources.Res
import org.cleanpipe.upnext.resources.pm_artist_label
import org.cleanpipe.upnext.resources.pm_jump_back_in
import org.cleanpipe.upnext.resources.pm_liked_songs
import org.cleanpipe.upnext.resources.pm_liked_songs_sub
import org.cleanpipe.upnext.resources.pm_listening_history
import org.cleanpipe.upnext.resources.pm_live_jam
import org.cleanpipe.upnext.resources.pm_live_jam_active
import org.cleanpipe.upnext.resources.pm_live_jam_sub
import org.cleanpipe.upnext.resources.pm_made_for_you
import org.cleanpipe.upnext.resources.pm_playlist_videos
import org.cleanpipe.upnext.resources.pm_profile
import org.cleanpipe.upnext.resources.pm_radio
import org.cleanpipe.upnext.resources.pm_radio_mixes
import org.cleanpipe.upnext.resources.pm_radio_sub
import org.cleanpipe.upnext.resources.pm_recently_played
import org.cleanpipe.upnext.resources.pm_settings
import org.cleanpipe.upnext.resources.pm_your_in_review
import org.cleanpipe.upnext.resources.pm_your_top_songs
import org.cleanpipe.upnext.resources.pm_your_top_songs_sub
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private sealed interface RecentCardItem {
    val key: String
    data class Track(val track: PlayModeTrackItem) : RecentCardItem {
        override val key: String = "track:${track.url}"
    }
    data class Artist(val artist: PlayModeArtistItem) : RecentCardItem {
        override val key: String = "artist:${artist.url}"
    }
    data class Playlist(val playlist: PlayModePlaylistItem) : RecentCardItem {
        override val key: String = "pl:${playlist.isRemote}:${playlist.id}"
    }
}

/**
 * Spotify-inspired Play Mode Home page (PDF Page 2).
 *
 * Driven entirely by real CleanPipe listening history, loved songs, playlists, subscribed artists,
 * standalone Radio stations, and Live Jam state.
 */
@Composable
internal fun PmHomePage(
    state: UpNextState,
    palette: PmPalette,
    onOpenHistory: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLiveJam: () -> Unit,
    onOpenCurrentRadio: () -> Unit,
    onOpenLikedSongs: () -> Unit,
    onOpenTopSongs: () -> Unit,
    onOpenPlaylist: (PlayModePlaylistItem) -> Unit,
    onOpenArtist: (PlayModeArtistItem) -> Unit,
    onPlayTrack: (PlayModeTrackItem) -> Unit,
    onOpenTrackRadio: (PlayModeTrackItem) -> Unit,
    onOpenSearch: () -> Unit
) {
    val songs = state.songs.orEmpty()
    val playlists = state.playlists.orEmpty()
    val artists = state.artists

    // Build mixed Recently Played carousel (square tracks/playlists + circular artists like PDF Page 2)
    val recentItems = remember(songs, artists, playlists) {
        val out = ArrayList<RecentCardItem>()
        val recentTracks = songs.take(5).map { entry ->
            PlayModeTrackItem(
                serviceId = entry.video.serviceId,
                url = entry.video.url,
                title = entry.video.title,
                uploader = entry.video.channelName,
                uploaderUrl = entry.video.channelUrl,
                thumbnailUrl = entry.video.thumbnailUrl,
                durationSeconds = entry.video.durationSeconds,
                watchCount = entry.watchCount
            )
        }
        val maxLen = maxOf(recentTracks.size, artists.take(4).size, playlists.take(4).size)
        for (i in 0 until maxLen) {
            recentTracks.getOrNull(i)?.let { out.add(RecentCardItem.Track(it)) }
            artists.getOrNull(i)?.let { out.add(RecentCardItem.Artist(it)) }
            playlists.getOrNull(i)?.let { out.add(RecentCardItem.Playlist(it)) }
        }
        out.take(12)
    }

    // Radio mix seeds drawn from the user's real most-listened or recently listened tracks
    val radioMixSeeds = remember(songs, state.lovedSongs) {
        val fromHistory = songs
            .sortedByDescending { it.watchCount }
            .distinctBy { it.video.channelName.lowercase() }
            .take(6)
            .map { entry ->
                PlayModeTrackItem(
                    serviceId = entry.video.serviceId,
                    url = entry.video.url,
                    title = entry.video.title,
                    uploader = entry.video.channelName,
                    uploaderUrl = entry.video.channelUrl,
                    thumbnailUrl = entry.video.thumbnailUrl,
                    durationSeconds = entry.video.durationSeconds,
                    watchCount = entry.watchCount
                )
            }
        if (fromHistory.isNotEmpty()) fromHistory else state.lovedSongs.take(6)
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 112.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        // Top Header: "Recently played" + Jam / History / Profile / Settings icons (PDF Page 2)
        item(key = "home_header") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)
            ) {
                Text(
                    text = stringResource(Res.string.pm_recently_played),
                    color = palette.ink,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box {
                    PmIconButton(
                        icon = PmIcons.Jam,
                        description = stringResource(Res.string.pm_live_jam),
                        tint = if (state.jamActive) palette.accent else palette.ink,
                        size = 40.dp,
                        iconSize = 21.dp,
                        onClick = onOpenLiveJam
                    )
                    if (state.jamActive) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 8.dp, end = 7.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(palette.accent)
                        )
                    }
                }
                PmIconButton(
                    icon = UiIcons.History,
                    description = stringResource(Res.string.pm_listening_history),
                    tint = palette.ink,
                    size = 40.dp,
                    iconSize = 21.dp,
                    onClick = onOpenHistory
                )
                PmIconButton(
                    icon = UiIcons.Person,
                    description = stringResource(Res.string.pm_profile),
                    tint = palette.ink,
                    size = 40.dp,
                    iconSize = 20.dp,
                    onClick = onOpenProfile
                )
                PmIconButton(
                    icon = UiIcons.Settings,
                    description = stringResource(Res.string.pm_settings),
                    tint = palette.ink,
                    size = 40.dp,
                    iconSize = 21.dp,
                    onClick = onOpenSettings
                )
            }
        }

        // Recently Played horizontal shelf (square tracks/playlists + circular artists)
        if (recentItems.isNotEmpty()) {
            item(key = "recent_shelf") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(recentItems, key = { it.key }) { item ->
                        when (item) {
                            is RecentCardItem.Track -> RecentSquareCard(
                                title = item.track.title,
                                thumbnailUrl = item.track.thumbnailUrl,
                                palette = palette,
                                onClick = { onPlayTrack(item.track) }
                            )
                            is RecentCardItem.Playlist -> RecentSquareCard(
                                title = item.playlist.name,
                                thumbnailUrl = item.playlist.thumbnailUrl,
                                palette = palette,
                                onClick = { onOpenPlaylist(item.playlist) }
                            )
                            is RecentCardItem.Artist -> RecentArtistCard(
                                artist = item.artist,
                                palette = palette,
                                onClick = { onOpenArtist(item.artist) }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }

        // "MADE FOR YOU / Your listening in review" section (PDF Page 2 editorial block)
        item(key = "in_review") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Brush.linearGradient(PmTopSongsGradient))
                    ) {
                        Icon(
                            UiIcons.Music,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(Res.string.pm_made_for_you),
                            color = palette.inkMuted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp
                        )
                        Text(
                            text = stringResource(Res.string.pm_your_in_review),
                            color = palette.ink,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    EditorialSquareCard(
                        title = stringResource(Res.string.pm_your_top_songs),
                        subtitle = if (songs.isNotEmpty()) {
                            pluralStringResource(Res.plurals.pm_playlist_videos, songs.size, songs.size)
                        } else {
                            stringResource(Res.string.pm_your_top_songs_sub)
                        },
                        headlineText = stringResource(Res.string.pm_your_top_songs),
                        gradient = PmTopSongsGradient,
                        textColor = Color(0xFF141A12),
                        palette = palette,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenTopSongs
                    )
                    EditorialSquareCard(
                        title = stringResource(Res.string.pm_liked_songs),
                        subtitle = if (state.lovedSongs.isNotEmpty()) {
                            pluralStringResource(
                                Res.plurals.pm_playlist_videos,
                                state.lovedSongs.size,
                                state.lovedSongs.size
                            )
                        } else {
                            stringResource(Res.string.pm_liked_songs_sub)
                        },
                        headlineText = stringResource(Res.string.pm_liked_songs),
                        gradient = PmLikedGradient,
                        textColor = Color.White,
                        palette = palette,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenLikedSongs
                    )
                }
            }
            Spacer(Modifier.height(22.dp))
        }

        // Quick standalone feature strip: Live Jam & Radio
        item(key = "jam_radio_strip") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                FeatureQuickCard(
                    title = if (state.jamActive) {
                        stringResource(Res.string.pm_live_jam_active, state.jamRoomCode)
                    } else {
                        stringResource(Res.string.pm_live_jam)
                    },
                    subtitle = stringResource(Res.string.pm_live_jam_sub),
                    icon = PmIcons.Jam,
                    gradient = PmJamGradient,
                    accent = PmSpotifyGreen,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenLiveJam
                )
                FeatureQuickCard(
                    title = stringResource(Res.string.pm_radio),
                    subtitle = if (state.radioActive && state.radioStationName.isNotBlank()) {
                        state.radioStationName
                    } else {
                        stringResource(Res.string.pm_radio_sub)
                    },
                    icon = PmIcons.Radio,
                    gradient = PmRadioGradient,
                    accent = Color(0xFFFCA5A5),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val firstSeed = radioMixSeeds.firstOrNull()
                        if (state.nowPlaying.trackUrl != null || state.radioActive) {
                            onOpenCurrentRadio()
                        } else if (firstSeed != null) {
                            onOpenTrackRadio(firstSeed)
                        } else {
                            onOpenSearch()
                        }
                    }
                )
            }
            Spacer(Modifier.height(26.dp))
        }

        // Radio Mixes for You (built from user's top tracks)
        if (radioMixSeeds.isNotEmpty()) {
            item(key = "radio_mixes_header") {
                Text(
                    text = stringResource(Res.string.pm_radio_mixes),
                    color = palette.ink,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Spacer(Modifier.height(12.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(radioMixSeeds, key = { "mix:${it.url}" }) { seed ->
                        LargeShelfCard(
                            title = if (seed.uploader.isNotBlank()) "${seed.uploader} Radio" else seed.title,
                            subtitle = seed.title,
                            thumbnailUrl = seed.thumbnailUrl,
                            palette = palette,
                            badgeText = "RADIO",
                            onClick = { onOpenTrackRadio(seed) }
                        )
                    }
                }
                Spacer(Modifier.height(26.dp))
            }
        }

        // Your Playlists shelf ("Editor's picks" large square card style from PDF Page 2)
        if (playlists.isNotEmpty()) {
            item(key = "playlists_shelf") {
                Text(
                    text = stringResource(Res.string.pm_jump_back_in),
                    color = palette.ink,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Spacer(Modifier.height(12.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(playlists, key = { "home_pl:${it.isRemote}:${it.id}" }) { pl ->
                        val sub = when {
                            pl.videoCount >= 0L -> pluralStringResource(
                                Res.plurals.pm_playlist_videos,
                                pl.videoCount.toInt(),
                                pl.videoCount.toInt()
                            )
                            !pl.uploader.isNullOrBlank() -> pl.uploader
                            else -> ""
                        }
                        LargeShelfCard(
                            title = pl.name,
                            subtitle = sub,
                            thumbnailUrl = pl.thumbnailUrl,
                            palette = palette,
                            onClick = { onOpenPlaylist(pl) }
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun RecentSquareCard(
    title: String,
    thumbnailUrl: String?,
    palette: PmPalette,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .width(114.dp)
            .pressScale(interaction, pressedScale = 0.96f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
    ) {
        PmCoverSquare(
            url = thumbnailUrl,
            size = 114.dp,
            cornerRadius = 6.dp,
            placeholder = palette.placeholder
        )
        Spacer(Modifier.height(7.dp))
        Text(
            text = title,
            color = palette.ink,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RecentArtistCard(
    artist: PlayModeArtistItem,
    palette: PmPalette,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(114.dp)
            .pressScale(interaction, pressedScale = 0.96f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
    ) {
        PmArtistAvatar(
            url = artist.avatarUrl,
            name = artist.name,
            size = 114.dp,
            placeholder = palette.placeholder,
            ink = palette.ink
        )
        Spacer(Modifier.height(7.dp))
        Text(
            text = artist.name,
            color = palette.ink,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = stringResource(Res.string.pm_artist_label),
            color = palette.inkMuted,
            fontSize = 11.5.sp,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
private fun EditorialSquareCard(
    title: String,
    subtitle: String,
    headlineText: String,
    gradient: List<Color>,
    textColor: Color,
    palette: PmPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .pressScale(interaction, pressedScale = 0.96f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(142.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Brush.linearGradient(gradient))
                .padding(14.dp)
        ) {
            Text(
                text = headlineText,
                color = textColor,
                fontSize = 20.sp,
                lineHeight = 23.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.align(Alignment.BottomStart)
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = title,
            color = palette.ink,
            fontSize = 13.5.sp,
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
private fun FeatureQuickCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    gradient: List<Color>,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .pressScale(interaction, pressedScale = 0.96f)
            .clip(shape)
            .background(Brush.linearGradient(gradient))
            .border(0.75.dp, Color.White.copy(alpha = 0.14f), shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(14.dp)
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = title,
            color = Color.White,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = subtitle,
            color = Color.White.copy(alpha = 0.72f),
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LargeShelfCard(
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    palette: PmPalette,
    badgeText: String? = null,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .width(152.dp)
            .pressScale(interaction, pressedScale = 0.96f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
    ) {
        Box {
            PmCoverSquare(
                url = thumbnailUrl,
                size = 152.dp,
                cornerRadius = 6.dp,
                placeholder = palette.placeholder
            )
            if (!badgeText.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badgeText,
                        color = PmSpotifyGreen,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = title,
            color = palette.ink,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (subtitle.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = palette.inkMuted,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
