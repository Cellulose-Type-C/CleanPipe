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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.ZoneId
import org.cleanpipe.ui.Formats
import org.cleanpipe.ui.components.pressScale
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.upnext.ListenedSongEntry
import org.cleanpipe.upnext.PlayModeArtistDetail
import org.cleanpipe.upnext.PlayModeArtistItem
import org.cleanpipe.upnext.PlayModeCollectionDetail
import org.cleanpipe.upnext.PlayModeCollectionKind
import org.cleanpipe.upnext.PlayModePlaylistItem
import org.cleanpipe.upnext.PlayModeTrackItem
import org.cleanpipe.upnext.UpNextState
import org.cleanpipe.upnext.resources.Res
import org.cleanpipe.upnext.resources.pm_artist_label
import org.cleanpipe.upnext.resources.pm_artist_radio
import org.cleanpipe.upnext.resources.pm_back
import org.cleanpipe.upnext.resources.pm_clear_search
import org.cleanpipe.upnext.resources.pm_empty_collection
import org.cleanpipe.upnext.resources.pm_find_in_playlist
import org.cleanpipe.upnext.resources.pm_follow
import org.cleanpipe.upnext.resources.pm_following
import org.cleanpipe.upnext.resources.pm_history_off_message
import org.cleanpipe.upnext.resources.pm_history_off_title
import org.cleanpipe.upnext.resources.pm_jump_back_in
import org.cleanpipe.upnext.resources.pm_listened_empty_message
import org.cleanpipe.upnext.resources.pm_listened_empty_title
import org.cleanpipe.upnext.resources.pm_listener_name
import org.cleanpipe.upnext.resources.pm_load_more
import org.cleanpipe.upnext.resources.pm_loading
import org.cleanpipe.upnext.resources.pm_loading_more
import org.cleanpipe.upnext.resources.pm_no_match
import org.cleanpipe.upnext.resources.pm_play
import org.cleanpipe.upnext.resources.pm_playlist_videos
import org.cleanpipe.upnext.resources.pm_popular_tracks
import org.cleanpipe.upnext.resources.pm_search_listened
import org.cleanpipe.upnext.resources.pm_see_all_playlists
import org.cleanpipe.upnext.resources.pm_settings
import org.cleanpipe.upnext.resources.pm_settings_all
import org.cleanpipe.upnext.resources.pm_settings_all_desc
import org.cleanpipe.upnext.resources.pm_settings_devices
import org.cleanpipe.upnext.resources.pm_settings_devices_desc
import org.cleanpipe.upnext.resources.pm_settings_history
import org.cleanpipe.upnext.resources.pm_settings_history_off
import org.cleanpipe.upnext.resources.pm_settings_history_on
import org.cleanpipe.upnext.resources.pm_settings_live_jam
import org.cleanpipe.upnext.resources.pm_settings_live_jam_desc
import org.cleanpipe.upnext.resources.pm_settings_playback
import org.cleanpipe.upnext.resources.pm_settings_playback_desc
import org.cleanpipe.upnext.resources.pm_settings_storage
import org.cleanpipe.upnext.resources.pm_settings_storage_desc
import org.cleanpipe.upnext.resources.pm_share
import org.cleanpipe.upnext.resources.pm_shuffle
import org.cleanpipe.upnext.resources.pm_sort
import org.cleanpipe.upnext.resources.pm_sort_artist
import org.cleanpipe.upnext.resources.pm_sort_az
import org.cleanpipe.upnext.resources.pm_sort_duration
import org.cleanpipe.upnext.resources.pm_sort_history
import org.cleanpipe.upnext.resources.pm_sort_oldest
import org.cleanpipe.upnext.resources.pm_stat_following
import org.cleanpipe.upnext.resources.pm_stat_liked
import org.cleanpipe.upnext.resources.pm_stat_playlists
import org.cleanpipe.upnext.resources.pm_tab_listened
import org.cleanpipe.upnext.resources.pm_today
import org.cleanpipe.upnext.resources.pm_top_artists
import org.cleanpipe.upnext.resources.pm_view_profile
import org.cleanpipe.upnext.resources.pm_yesterday
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private enum class CollectionSort { DEFAULT, AZ, ARTIST, DURATION }

/**
 * Spotify-style Playlist / Album / Liked Songs / Top Songs Detail page (PDF Pages 5 & 11).
 */
@Composable
internal fun PmCollectionDetailPage(
    detail: PlayModeCollectionDetail,
    state: UpNextState,
    palette: PmPalette,
    onBack: () -> Unit,
    onPlayAll: (List<PlayModeTrackItem>, Int, Boolean) -> Unit,
    onTrackMore: (PlayModeTrackItem) -> Unit,
    onStartRadio: (PlayModeTrackItem) -> Unit,
    onShareCollection: () -> Unit,
    onLoadMore: () -> Unit = {}
) {
    var filterQuery by rememberSaveable(detail.id) { mutableStateOf("") }
    var sort by rememberSaveable(detail.id) { mutableStateOf(CollectionSort.DEFAULT) }

    val fallbackColor = when (detail.kind) {
        PlayModeCollectionKind.LIKED_SONGS -> Color(0xFF450AF5)
        PlayModeCollectionKind.TOP_SONGS -> Color(0xFF28894B)
        else -> Color(0xFF7D241C)
    }
    val coverUrl = detail.coverUrl ?: detail.tracks.firstOrNull()?.thumbnailUrl
    val heroTint = rememberPmArtworkTint(
        imageUrl = if (detail.kind == PlayModeCollectionKind.LIKED_SONGS || detail.kind == PlayModeCollectionKind.TOP_SONGS) null else coverUrl,
        fallback = fallbackColor
    )
    val heroBackdrop = remember(heroTint, palette.bg) {
        Brush.verticalGradient(
            0.0f to heroTint,
            0.52f to palette.bg,
            1.0f to palette.bg
        )
    }

    val displayedTracks = remember(detail.tracks, filterQuery, sort) {
        val q = filterQuery.trim().lowercase()
        val filtered = if (q.isEmpty()) detail.tracks else detail.tracks.filter {
            it.title.lowercase().contains(q) || it.uploader.lowercase().contains(q)
        }
        when (sort) {
            CollectionSort.DEFAULT -> filtered
            CollectionSort.AZ -> filtered.sortedBy { it.title.lowercase() }
            CollectionSort.ARTIST -> filtered.sortedBy { it.uploader.lowercase() }
            CollectionSort.DURATION -> filtered.sortedByDescending { it.durationSeconds }
        }
    }

    val totalSeconds = remember(detail.tracks) {
        detail.tracks.sumOf { it.durationSeconds.coerceAtLeast(0L) }
    }
    val totalDurationText = formatPmTotalDuration(totalSeconds)
    val countText = pluralStringResource(Res.plurals.pm_playlist_videos, detail.tracks.size, detail.tracks.size)
    val sortLabel = when (sort) {
        CollectionSort.DEFAULT -> stringResource(Res.string.pm_sort)
        CollectionSort.AZ -> stringResource(Res.string.pm_sort_az)
        CollectionSort.ARTIST -> stringResource(Res.string.pm_sort_artist)
        CollectionSort.DURATION -> stringResource(Res.string.pm_sort_duration)
    }

    val listState = rememberLazyListState()
    val shouldLoadMore by remember(listState, detail.hasMore, detail.loading, detail.loadingMore, filterQuery) {
        derivedStateOf {
            if (!detail.hasMore || detail.loading || detail.loadingMore || filterQuery.isNotBlank()) return@derivedStateOf false
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            total > 0 && lastVisible >= total - 5
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) onLoadMore()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = 112.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Gradient Hero Header matching PDF Pages 5 & 11
            item(key = "collection_hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(heroBackdrop)
                        .padding(bottom = 12.dp)
                ) {
                    // Back + "Find in playlist" + "Sort" bar (PDF Page 11)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, end = 16.dp, top = 8.dp, bottom = 10.dp)
                    ) {
                        PmIconButton(
                            icon = UiIcons.Back,
                            description = stringResource(Res.string.pm_back),
                            tint = Color.White,
                            onClick = onBack
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.White.copy(alpha = 0.14f))
                                .padding(horizontal = 10.dp)
                        ) {
                            Icon(
                                UiIcons.Search,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (filterQuery.isEmpty()) {
                                    Text(
                                        text = stringResource(Res.string.pm_find_in_playlist),
                                        color = Color.White.copy(alpha = 0.8f),
                                        fontSize = 13.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = filterQuery,
                                    onValueChange = { filterQuery = it },
                                    singleLine = true,
                                    cursorBrush = SolidColor(Color.White),
                                    textStyle = TextStyle(color = Color.White, fontSize = 13.5.sp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (filterQuery.isNotEmpty()) {
                                PmIconButton(
                                    icon = UiIcons.Close,
                                    description = stringResource(Res.string.pm_clear_search),
                                    tint = Color.White,
                                    size = 24.dp,
                                    iconSize = 14.dp,
                                    onClick = { filterQuery = "" }
                                )
                            }
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .height(38.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.White.copy(alpha = 0.14f))
                                .clickable {
                                    sort = when (sort) {
                                        CollectionSort.DEFAULT -> CollectionSort.AZ
                                        CollectionSort.AZ -> CollectionSort.ARTIST
                                        CollectionSort.ARTIST -> CollectionSort.DURATION
                                        CollectionSort.DURATION -> CollectionSort.DEFAULT
                                    }
                                }
                                .padding(horizontal = 12.dp)
                        ) {
                            Text(
                                text = sortLabel,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Centered Square Cover Art (PDF Pages 5 & 11)
                    Spacer(Modifier.height(8.dp))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        when (detail.kind) {
                            PlayModeCollectionKind.LIKED_SONGS -> PmCoverSquare(
                                url = null,
                                size = 196.dp,
                                cornerRadius = 6.dp,
                                fallbackGradient = PmLikedGradient,
                                fallbackIcon = PmIcons.HeartFilled,
                                fallbackTint = Color.White
                            )
                            PlayModeCollectionKind.TOP_SONGS -> PmCoverSquare(
                                url = null,
                                size = 196.dp,
                                cornerRadius = 6.dp,
                                fallbackGradient = PmTopSongsGradient,
                                fallbackIcon = UiIcons.Music,
                                fallbackTint = Color.Black
                            )
                            else -> PmCoverSquare(
                                url = coverUrl,
                                size = 196.dp,
                                cornerRadius = 6.dp,
                                placeholder = palette.placeholder
                            )
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    // Title + Metadata + Action Row with right-aligned Spotify Green Play button
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Text(
                            text = detail.title,
                            color = palette.ink,
                            fontSize = 24.sp,
                            lineHeight = 29.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (detail.subtitle.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = detail.subtitle,
                                color = palette.inkMuted,
                                fontSize = 13.5.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        val metaLine = buildString {
                            if (detail.creator.isNotBlank()) {
                                append(detail.creator)
                                append(" · ")
                            }
                            append(countText)
                            if (totalDurationText.isNotBlank()) {
                                append(" · ")
                                append(totalDurationText)
                            }
                        }
                        Text(
                            text = metaLine,
                            color = palette.inkMuted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )

                        Spacer(Modifier.height(14.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            PmIconButton(
                                icon = UiIcons.Shuffle,
                                description = stringResource(Res.string.pm_shuffle),
                                tint = palette.inkMuted,
                                enabled = displayedTracks.isNotEmpty(),
                                onClick = { onPlayAll(displayedTracks, 0, true) }
                            )
                            PmIconButton(
                                icon = PmIcons.Radio,
                                description = stringResource(Res.string.pm_artist_radio),
                                tint = palette.inkMuted,
                                enabled = displayedTracks.isNotEmpty(),
                                onClick = { displayedTracks.firstOrNull()?.let(onStartRadio) }
                            )
                            if (!detail.remoteUrl.isNullOrBlank()) {
                                PmIconButton(
                                    icon = UiIcons.Share,
                                    description = stringResource(Res.string.pm_share),
                                    tint = palette.inkMuted,
                                    onClick = onShareCollection
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            val playInteraction = remember { MutableInteractionSource() }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(54.dp)
                                    .pressScale(playInteraction, pressedScale = 0.92f)
                                    .clip(CircleShape)
                                    .background(if (displayedTracks.isNotEmpty()) PmSpotifyGreen else palette.chip)
                                    .clickable(
                                        interactionSource = playInteraction,
                                        indication = LocalIndication.current,
                                        enabled = displayedTracks.isNotEmpty(),
                                        onClickLabel = stringResource(Res.string.pm_play),
                                        onClick = { onPlayAll(displayedTracks, 0, false) }
                                    )
                            ) {
                                Icon(
                                    UiIcons.Play,
                                    contentDescription = null,
                                    tint = Color.Black,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }
                }
            }

            when {
                detail.loading -> {
                    item(key = "collection_loading") {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = palette.accent, strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
                                Spacer(Modifier.height(10.dp))
                                Text(stringResource(Res.string.pm_loading), color = palette.inkMuted, fontSize = 13.5.sp)
                            }
                        }
                    }
                }

                !detail.error.isNullOrBlank() -> {
                    item(key = "collection_error") {
                        Text(
                            text = detail.error,
                            color = palette.inkMuted,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 48.dp)
                        )
                    }
                }

                displayedTracks.isEmpty() -> {
                    item(key = "collection_empty") {
                        Text(
                            text = if (filterQuery.isNotBlank()) {
                                stringResource(Res.string.pm_no_match, filterQuery)
                            } else {
                                stringResource(Res.string.pm_empty_collection)
                            },
                            color = palette.inkMuted,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 48.dp)
                        )
                    }
                }

                else -> {
                    itemsIndexed(displayedTracks, key = { idx, t -> "col:${t.url}:$idx" }) { index, track ->
                        val isCurrent = state.nowPlaying.trackUrl == track.url
                        PmTrackRow(
                            track = track,
                            palette = palette,
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && state.nowPlaying.playing,
                            showCover = detail.kind != PlayModeCollectionKind.TOP_SONGS,
                            indexNumber = if (detail.kind == PlayModeCollectionKind.TOP_SONGS) index + 1 else null,
                            onClick = { onPlayAll(displayedTracks, index, false) },
                            onMore = { onTrackMore(track) }
                        )
                    }
                    if (detail.loadingMore || detail.hasMore) {
                        item(key = "collection_load_more") {
                            PmLoadMoreFooter(
                                loadingMore = detail.loadingMore,
                                palette = palette,
                                onLoadMore = onLoadMore
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Spotify-style Artist page inside Play Mode.
 */
@Composable
internal fun PmArtistPage(
    artist: PlayModeArtistDetail,
    state: UpNextState,
    palette: PmPalette,
    onBack: () -> Unit,
    onToggleFollow: () -> Unit,
    onPlayTracks: (List<PlayModeTrackItem>, Int, Boolean) -> Unit,
    onTrackMore: (PlayModeTrackItem) -> Unit,
    onStartArtistRadio: (PlayModeTrackItem) -> Unit,
    onLoadMore: () -> Unit = {}
) {
    val heroTint = rememberPmArtworkTint(artist.avatarUrl ?: artist.bannerUrl, fallback = Color(0xFF224252))
    val backdrop = remember(heroTint, palette.bg) {
        Brush.verticalGradient(
            0.0f to heroTint,
            0.55f to palette.bg,
            1.0f to palette.bg
        )
    }
    val listState = rememberLazyListState()
    val shouldLoadMore by remember(listState, artist.hasMore, artist.loading, artist.loadingMore) {
        derivedStateOf {
            if (!artist.hasMore || artist.loading || artist.loadingMore) return@derivedStateOf false
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            total > 0 && lastVisible >= total - 5
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) onLoadMore()
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(bottom = 112.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        item(key = "artist_hero") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(backdrop)
                    .padding(bottom = 16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    PmIconButton(
                        icon = UiIcons.Back,
                        description = stringResource(Res.string.pm_back),
                        tint = Color.White,
                        onClick = onBack
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    PmArtistAvatar(
                        url = artist.avatarUrl,
                        name = artist.name,
                        size = 132.dp,
                        placeholder = palette.placeholder,
                        ink = Color.White
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = artist.name,
                        color = palette.ink,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (artist.subscriberCount >= 0L) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${Formats.compactCount(artist.subscriberCount)} ${stringResource(Res.string.pm_stat_following).lowercase()}",
                            color = palette.inkMuted,
                            fontSize = 13.sp
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (artist.subscribed) palette.accent.copy(alpha = 0.16f) else Color.Transparent)
                            .border(
                                width = 1.dp,
                                color = if (artist.subscribed) palette.accent else palette.border,
                                shape = CircleShape
                            )
                            .clickable(onClick = onToggleFollow)
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = stringResource(if (artist.subscribed) Res.string.pm_following else Res.string.pm_follow),
                            color = if (artist.subscribed) palette.accent else palette.ink,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (artist.tracks.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(CircleShape)
                                .border(1.dp, palette.border, CircleShape)
                                .clickable { onStartArtistRadio(artist.tracks.first()) }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(PmIcons.Radio, contentDescription = null, tint = palette.ink, modifier = Modifier.size(15.dp))
                            Text(
                                text = stringResource(Res.string.pm_artist_radio),
                                color = palette.ink,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    val playInteraction = remember { MutableInteractionSource() }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(52.dp)
                            .pressScale(playInteraction, pressedScale = 0.92f)
                            .clip(CircleShape)
                            .background(if (artist.tracks.isNotEmpty()) PmSpotifyGreen else palette.chip)
                            .clickable(
                                interactionSource = playInteraction,
                                indication = LocalIndication.current,
                                enabled = artist.tracks.isNotEmpty(),
                                onClick = { onPlayTracks(artist.tracks, 0, false) }
                            )
                    ) {
                        Icon(UiIcons.Play, contentDescription = null, tint = Color.Black, modifier = Modifier.size(25.dp))
                    }
                }
            }
        }

        item(key = "artist_popular_title") {
            Text(
                text = stringResource(Res.string.pm_popular_tracks),
                color = palette.ink,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        when {
            artist.loading -> {
                item(key = "artist_loading") {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp)
                    ) {
                        CircularProgressIndicator(color = palette.accent, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                    }
                }
            }

            artist.tracks.isEmpty() -> {
                item(key = "artist_empty") {
                    Text(
                        text = artist.error ?: stringResource(Res.string.pm_empty_collection),
                        color = palette.inkMuted,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(32.dp)
                    )
                }
            }

            else -> {
                itemsIndexed(artist.tracks, key = { idx, t -> "art:${t.url}:$idx" }) { index, track ->
                    val isCurrent = state.nowPlaying.trackUrl == track.url
                    PmTrackRow(
                        track = track,
                        palette = palette,
                        isCurrent = isCurrent,
                        isPlaying = isCurrent && state.nowPlaying.playing,
                        indexNumber = index + 1,
                        showCover = true,
                        onClick = { onPlayTracks(artist.tracks, index, false) },
                        onMore = { onTrackMore(track) }
                    )
                }
                if (artist.loadingMore || artist.hasMore) {
                    item(key = "artist_load_more") {
                        PmLoadMoreFooter(
                            loadingMore = artist.loadingMore,
                            palette = palette,
                            onLoadMore = onLoadMore
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PmLoadMoreFooter(
    loadingMore: Boolean,
    palette: PmPalette,
    onLoadMore: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp)
    ) {
        if (loadingMore) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    color = palette.accent,
                    strokeWidth = 2.2.dp,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(Res.string.pm_loading_more),
                    color = palette.inkMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        } else {
            val interaction = remember { MutableInteractionSource() }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .pressScale(interaction, pressedScale = 0.95f)
                    .clip(CircleShape)
                    .background(palette.chip)
                    .clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        onClick = onLoadMore
                    )
                    .padding(horizontal = 20.dp, vertical = 9.dp)
            ) {
                Text(
                    text = stringResource(Res.string.pm_load_more),
                    color = palette.ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/**
 * Dedicated Listening History page ("Songs I listened") inside Play Mode.
 */
@Composable
internal fun PmHistoryPage(
    state: UpNextState,
    palette: PmPalette,
    onBack: () -> Unit,
    onPlaySong: (ListenedSongEntry) -> Unit,
    onTrackMore: (PlayModeTrackItem) -> Unit,
    onOpenSettings: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var oldestFirst by rememberSaveable { mutableStateOf(false) }

    val rawSongs = state.songs.orEmpty()
    val filtered = remember(rawSongs, query, oldestFirst) {
        val q = query.trim().lowercase()
        val matching = if (q.isEmpty()) rawSongs else rawSongs.filter {
            it.video.title.lowercase().contains(q) || it.video.channelName.lowercase().contains(q)
        }
        if (oldestFirst) matching.sortedBy { it.listenedAt } else matching.sortedByDescending { it.listenedAt }
    }
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zone) }
    val yesterday = remember(today) { today.minusDays(1) }
    val grouped = remember(filtered, zone) {
        filtered.groupBy { it.listenedAt.atZone(zone).toLocalDate() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 12.dp, top = 8.dp, bottom = 6.dp)
        ) {
            PmIconButton(
                icon = UiIcons.Back,
                description = stringResource(Res.string.pm_back),
                tint = palette.ink,
                onClick = onBack
            )
            Text(
                text = stringResource(Res.string.pm_tab_listened),
                color = palette.ink,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(palette.chip)
                    .clickable { oldestFirst = !oldestFirst }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = stringResource(if (oldestFirst) Res.string.pm_sort_oldest else Res.string.pm_sort_history),
                    color = palette.ink,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Inline filter field
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .height(38.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(palette.surfaceElevated)
                .padding(horizontal = 12.dp)
        ) {
            Icon(UiIcons.Search, contentDescription = null, tint = palette.inkMuted, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(stringResource(Res.string.pm_search_listened), color = palette.inkMuted, fontSize = 13.5.sp)
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    cursorBrush = SolidColor(palette.accent),
                    textStyle = TextStyle(color = palette.ink, fontSize = 13.5.sp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                PmIconButton(
                    icon = UiIcons.Close,
                    description = stringResource(Res.string.pm_clear_search),
                    tint = palette.inkMuted,
                    size = 24.dp,
                    iconSize = 14.dp,
                    onClick = { query = "" }
                )
            }
        }

        if (!state.historyEnabled) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.surfaceElevated)
                    .clickable(onClick = onOpenSettings)
                    .padding(14.dp)
            ) {
                Text(stringResource(Res.string.pm_history_off_title), color = palette.ink, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(Res.string.pm_history_off_message), color = palette.inkMuted, fontSize = 13.sp)
            }
        }

        if (filtered.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize().padding(32.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (query.isNotBlank()) stringResource(Res.string.pm_no_match, query) else stringResource(Res.string.pm_listened_empty_title),
                        color = palette.ink,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    if (query.isBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(Res.string.pm_listened_empty_message),
                            color = palette.inkMuted,
                            fontSize = 13.5.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(top = 6.dp, bottom = 112.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                grouped.forEach { (day, entries) ->
                    item(key = "day:$day") {
                        val dayLabel = when (day) {
                            today -> stringResource(Res.string.pm_today)
                            yesterday -> stringResource(Res.string.pm_yesterday)
                            else -> day.toString()
                        }
                        Text(
                            text = dayLabel,
                            color = palette.inkMuted,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    items(entries, key = { "hist:${it.video.localId}:${it.video.url}" }) { entry ->
                        val track = PlayModeTrackItem(
                            serviceId = entry.video.serviceId,
                            url = entry.video.url,
                            title = entry.video.title,
                            uploader = entry.video.channelName,
                            uploaderUrl = entry.video.channelUrl,
                            thumbnailUrl = entry.video.thumbnailUrl,
                            durationSeconds = entry.video.durationSeconds,
                            watchCount = entry.watchCount
                        )
                        val isCurrent = state.nowPlaying.trackUrl == track.url
                        PmTrackRow(
                            track = track,
                            palette = palette,
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && state.nowPlaying.playing,
                            showCover = true,
                            onClick = { onPlaySong(entry) },
                            onMore = { onTrackMore(track) }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Spotify-style Profile page (PDF Page 14) showing real CleanPipe Play Mode stats, playlists, and top artists.
 */
@Composable
internal fun PmProfilePage(
    state: UpNextState,
    palette: PmPalette,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPlaylist: (PlayModePlaylistItem) -> Unit,
    onSeeAllPlaylists: () -> Unit,
    onOpenArtist: (PlayModeArtistItem) -> Unit
) {
    val playlists = state.playlists.orEmpty()
    val profileBackdrop = remember(palette.bg) {
        Brush.verticalGradient(
            0.0f to Color(0xFF0E4B5A),
            0.46f to palette.bg,
            1.0f to palette.bg
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 112.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        item(key = "profile_hero") {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(profileBackdrop)
                    .padding(bottom = 22.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    PmIconButton(
                        icon = UiIcons.Back,
                        description = stringResource(Res.string.pm_back),
                        tint = Color.White,
                        onClick = onBack
                    )
                    Spacer(Modifier.weight(1f))
                    PmIconButton(
                        icon = UiIcons.Settings,
                        description = stringResource(Res.string.pm_settings),
                        tint = Color.White,
                        onClick = onOpenSettings
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(104.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(PmLikedGradient))
                ) {
                    Icon(UiIcons.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(48.dp))
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(Res.string.pm_listener_name),
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.height(22.dp))
                // 3-column Spotify stats strip (PDF Page 14)
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    ProfileStat(value = playlists.size.toString(), label = stringResource(Res.string.pm_stat_playlists), palette = palette)
                    ProfileStat(value = state.lovedSongs.size.toString(), label = stringResource(Res.string.pm_stat_liked), palette = palette)
                    ProfileStat(value = state.artists.size.toString(), label = stringResource(Res.string.pm_stat_following), palette = palette)
                }
            }
        }

        // Playlists section (PDF Page 14)
        item(key = "profile_pl_header") {
            Text(
                text = stringResource(Res.string.pm_jump_back_in),
                color = palette.ink,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }
        items(playlists.take(4), key = { "prof_pl:${it.isRemote}:${it.id}" }) { pl ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenPlaylist(pl) }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                PmCoverSquare(
                    url = pl.thumbnailUrl,
                    size = 52.dp,
                    cornerRadius = 4.dp,
                    placeholder = palette.placeholder
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(pl.name, color = palette.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (pl.videoCount >= 0L) {
                        Text(
                            text = pluralStringResource(Res.plurals.pm_playlist_videos, pl.videoCount.toInt(), pl.videoCount.toInt()),
                            color = palette.inkMuted,
                            fontSize = 12.5.sp
                        )
                    }
                }
                Icon(UiIcons.Chevron, contentDescription = null, tint = palette.inkMuted, modifier = Modifier.size(18.dp))
            }
        }
        item(key = "see_all_pl") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onSeeAllPlaylists)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text(
                    text = stringResource(Res.string.pm_see_all_playlists),
                    color = palette.ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Icon(UiIcons.Chevron, contentDescription = null, tint = palette.inkMuted, modifier = Modifier.size(18.dp))
            }
        }

        if (state.artists.isNotEmpty()) {
            item(key = "profile_artists_header") {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(Res.string.pm_top_artists),
                    color = palette.ink,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
            items(state.artists.take(5), key = { "prof_art:${it.url}" }) { artist ->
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
                        size = 48.dp,
                        placeholder = palette.placeholder,
                        ink = palette.ink
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(artist.name, color = palette.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(stringResource(Res.string.pm_artist_label), color = palette.inkMuted, fontSize = 12.5.sp)
                    }
                    Icon(UiIcons.Chevron, contentDescription = null, tint = palette.inkMuted, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun ProfileStat(value: String, label: String, palette: PmPalette) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value, color = palette.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))
        Text(text = label, color = palette.inkMuted, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
    }
}

/**
 * Spotify-style Settings page inside Play Mode (PDF Page 15).
 */
@Composable
internal fun PmSettingsPage(
    state: UpNextState,
    palette: PmPalette,
    onBack: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenLiveJam: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(bottom = 112.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        item(key = "settings_bar") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                PmIconButton(
                    icon = UiIcons.Back,
                    description = stringResource(Res.string.pm_back),
                    tint = palette.ink,
                    onClick = onBack
                )
                Text(
                    text = stringResource(Res.string.pm_settings),
                    color = palette.ink,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.size(42.dp))
            }
        }

        // Profile shortcut row (PDF Page 15)
        item(key = "settings_profile_row") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenProfile)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(PmLikedGradient))
                ) {
                    Icon(UiIcons.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(Res.string.pm_listener_name),
                        color = palette.ink,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(Res.string.pm_view_profile),
                        color = palette.inkMuted,
                        fontSize = 13.sp
                    )
                }
                Icon(UiIcons.Chevron, contentDescription = null, tint = palette.inkMuted, modifier = Modifier.size(20.dp))
            }
            HorizontalDivider(color = palette.border, thickness = 0.75.dp, modifier = Modifier.padding(horizontal = 16.dp))
            Spacer(Modifier.height(8.dp))
        }

        item(key = "settings_list") {
            PmSettingsRow(
                icon = PmIcons.Jam,
                title = stringResource(Res.string.pm_settings_live_jam),
                subtitle = stringResource(Res.string.pm_settings_live_jam_desc),
                palette = palette,
                onClick = onOpenLiveJam
            )
            PmSettingsRow(
                icon = PmIcons.Speaker,
                title = stringResource(Res.string.pm_settings_devices),
                subtitle = stringResource(Res.string.pm_settings_devices_desc),
                palette = palette,
                onClick = onOpenAudioOutput
            )
            PmSettingsRow(
                icon = UiIcons.Music,
                title = stringResource(Res.string.pm_settings_playback),
                subtitle = stringResource(Res.string.pm_settings_playback_desc),
                palette = palette,
                onClick = onOpenAppSettings
            )
            PmSettingsRow(
                icon = UiIcons.History,
                title = stringResource(Res.string.pm_settings_history),
                subtitle = stringResource(
                    if (state.historyEnabled) Res.string.pm_settings_history_on else Res.string.pm_settings_history_off
                ),
                palette = palette,
                onClick = onOpenHistory
            )
            PmSettingsRow(
                icon = UiIcons.Folder,
                title = stringResource(Res.string.pm_settings_storage),
                subtitle = stringResource(Res.string.pm_settings_storage_desc),
                palette = palette,
                onClick = onOpenAppSettings
            )
            PmSettingsRow(
                icon = UiIcons.Settings,
                title = stringResource(Res.string.pm_settings_all),
                subtitle = stringResource(Res.string.pm_settings_all_desc),
                palette = palette,
                onClick = onOpenAppSettings
            )
        }
    }
}

@Composable
private fun PmSettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    palette: PmPalette,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Icon(icon, contentDescription = null, tint = palette.inkMuted, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(text = title, color = palette.ink, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(text = subtitle, color = palette.inkMuted, fontSize = 12.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Icon(UiIcons.Chevron, contentDescription = null, tint = palette.inkMuted, modifier = Modifier.size(18.dp))
    }
}
