package org.cleanpipe.upnext.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.ui.components.pressScale
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.upnext.PlayModeArtistItem
import org.cleanpipe.upnext.PlayModePlaylistItem
import org.cleanpipe.upnext.PlayModeSearchFilter
import org.cleanpipe.upnext.PlayModeTrackItem
import org.cleanpipe.upnext.UpNextState
import org.cleanpipe.upnext.resources.Res
import org.cleanpipe.upnext.resources.pm_artist_label
import org.cleanpipe.upnext.resources.pm_browse_all
import org.cleanpipe.upnext.resources.pm_cancel
import org.cleanpipe.upnext.resources.pm_clear_search
import org.cleanpipe.upnext.resources.pm_filter_all
import org.cleanpipe.upnext.resources.pm_filter_artists
import org.cleanpipe.upnext.resources.pm_filter_playlists
import org.cleanpipe.upnext.resources.pm_filter_songs
import org.cleanpipe.upnext.resources.pm_no_match
import org.cleanpipe.upnext.resources.pm_playlist_label
import org.cleanpipe.upnext.resources.pm_popular_categories
import org.cleanpipe.upnext.resources.pm_recent_searches
import org.cleanpipe.upnext.resources.pm_search_empty_prompt
import org.cleanpipe.upnext.resources.pm_search_hint
import org.cleanpipe.upnext.resources.pm_searching
import org.cleanpipe.upnext.resources.pm_tab_search
import org.cleanpipe.upnext.resources.pm_your_top_genres
import org.jetbrains.compose.resources.stringResource

private data class PmBrowseTile(
    val title: String,
    val query: String,
    val color: Color,
    val coverTop: Color,
    val coverBottom: Color,
    val accentDot: Color,
    val icon: ImageVector
)

private fun topGenres() = listOf(
    PmBrowseTile("Pop", "pop music hits", Color(0xFF8C67AB), Color(0xFFFF6EC7), Color(0xFF4F2B6B), Color(0xFFFFD166), PmIcons.GenrePop),
    PmBrowseTile("Indie", "indie music playlist", Color(0xFF608108), Color(0xFFC5E86C), Color(0xFF2B4203), Color(0xFFFFF3B0), PmIcons.GenreIndie),
    PmBrowseTile("Hip-Hop", "hip hop rap music", Color(0xFFBA5D07), Color(0xFFFFB703), Color(0xFF6D2E02), Color(0xFFFFE5A5), PmIcons.GenreHipHop),
    PmBrowseTile("Rock", "rock music classics", Color(0xFFE61E32), Color(0xFFFF6B6B), Color(0xFF6B0914), Color(0xFFFFD93D), PmIcons.GenreRock)
)

private fun popularCategories() = listOf(
    PmBrowseTile("Podcasts", "popular podcasts", Color(0xFF006450), Color(0xFF2EC4B6), Color(0xFF003329), Color(0xFFCBF3F0), PmIcons.GenrePodcasts),
    PmBrowseTile("Comedy", "comedy podcast", Color(0xFFD84000), Color(0xFFFF9F1C), Color(0xFF701D00), Color(0xFFFFEC99), PmIcons.GenreComedy),
    PmBrowseTile("News & Talk", "news politics podcast", Color(0xFF2D6CE0), Color(0xFF66B2FF), Color(0xFF132E66), Color(0xFFD6EAFF), PmIcons.GenreNews),
    PmBrowseTile("True Crime", "true crime podcast", Color(0xFFAF2896), Color(0xFFE86AD0), Color(0xFF4F0E44), Color(0xFFFFD6F6), PmIcons.GenreCrime)
)

private fun browseAllCategories() = listOf(
    PmBrowseTile("Lo-Fi & Chill", "lofi chill beats", Color(0xFF477D95), Color(0xFF8ED6E6), Color(0xFF1D3B49), Color(0xFFE0FBFC), PmIcons.GenreLofi),
    PmBrowseTile("Charts", "top music charts", Color(0xFF7D4CDB), Color(0xFFB388FF), Color(0xFF3A1D70), Color(0xFFFFD166), PmIcons.GenreCharts),
    PmBrowseTile("Focus", "deep focus study music", Color(0xFF503750), Color(0xFFA67FA6), Color(0xFF241624), Color(0xFFEADCF0), PmIcons.GenreFocus),
    PmBrowseTile("Workout", "workout gym music mix", Color(0xFFDC148C), Color(0xFFFF66C4), Color(0xFF6E0645), Color(0xFFFFE066), PmIcons.GenreWorkout),
    PmBrowseTile("Electronic", "electronic dance music", Color(0xFF1E3264), Color(0xFF4CC9F0), Color(0xFF0C1530), Color(0xFF72EFDD), PmIcons.GenreElectronic),
    PmBrowseTile("Acoustic", "acoustic chill songs", Color(0xFF7A5C43), Color(0xFFD9A679), Color(0xFF3E2B1C), Color(0xFFFFE8D6), PmIcons.GenreAcoustic)
)

/**
 * Spotify-inspired Play Mode Search & Browse page (PDF Pages 4 & 3).
 */
@Composable
internal fun PmSearchPage(
    state: UpNextState,
    palette: PmPalette,
    activeSearch: Boolean,
    queryText: String,
    onQueryChange: (String) -> Unit,
    onEnterActiveSearch: () -> Unit,
    onCancelActiveSearch: () -> Unit,
    onSubmitSearch: (String, PlayModeSearchFilter) -> Unit,
    onLoadMore: () -> Unit = {},
    onDeleteRecentSearch: (String) -> Unit,
    onPlayTrack: (PlayModeTrackItem, List<PlayModeTrackItem>) -> Unit,
    onTrackMore: (PlayModeTrackItem) -> Unit,
    onOpenArtist: (PlayModeArtistItem) -> Unit,
    onOpenPlaylist: (PlayModePlaylistItem) -> Unit
) {
    if (activeSearch) {
        PmActiveSearchView(
            state = state,
            palette = palette,
            queryText = queryText,
            onQueryChange = onQueryChange,
            onCancel = onCancelActiveSearch,
            onSubmit = onSubmitSearch,
            onLoadMore = onLoadMore,
            onDeleteRecent = onDeleteRecentSearch,
            onPlayTrack = onPlayTrack,
            onTrackMore = onTrackMore,
            onOpenArtist = onOpenArtist,
            onOpenPlaylist = onOpenPlaylist
        )
    } else {
        PmBrowseView(
            palette = palette,
            onTapSearchBar = onEnterActiveSearch,
            onTapTile = { tile ->
                onQueryChange(tile.query)
                onEnterActiveSearch()
                onSubmitSearch(tile.query, PlayModeSearchFilter.ALL)
            }
        )
    }
}

@Composable
private fun PmBrowseView(
    palette: PmPalette,
    onTapSearchBar: () -> Unit,
    onTapTile: (PmBrowseTile) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        item(key = "search_header") {
            Text(
                text = stringResource(Res.string.pm_tab_search),
                color = palette.ink,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(14.dp))
            // Prominent white Spotify search bar (PDF Page 4)
            val barInteraction = remember { MutableInteractionSource() }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .pressScale(barInteraction, pressedScale = 0.98f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White)
                    .clickable(
                        interactionSource = barInteraction,
                        indication = LocalIndication.current,
                        onClick = onTapSearchBar
                    )
                    .padding(horizontal = 14.dp)
            ) {
                Icon(
                    UiIcons.Search,
                    contentDescription = null,
                    tint = Color(0xFF121212),
                    modifier = Modifier.size(21.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(Res.string.pm_search_hint),
                    color = Color(0xFF444444),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        item(key = "genres_section") {
            val tiles = remember { topGenres() }
            BrowseSection(
                title = stringResource(Res.string.pm_your_top_genres),
                tiles = tiles,
                palette = palette,
                onTapTile = onTapTile
            )
        }

        item(key = "podcasts_section") {
            val tiles = remember { popularCategories() }
            BrowseSection(
                title = stringResource(Res.string.pm_popular_categories),
                tiles = tiles,
                palette = palette,
                onTapTile = onTapTile
            )
        }

        item(key = "browse_all_section") {
            val tiles = remember { browseAllCategories() }
            BrowseSection(
                title = stringResource(Res.string.pm_browse_all),
                tiles = tiles,
                palette = palette,
                onTapTile = onTapTile
            )
        }
    }
}

@Composable
private fun BrowseSection(
    title: String,
    tiles: List<PmBrowseTile>,
    palette: PmPalette,
    onTapTile: (PmBrowseTile) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            color = palette.ink,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(12.dp))
        val rows = tiles.chunked(2)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            rows.forEach { pair ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    pair.forEach { tile ->
                        BrowseGenreCard(
                            tile = tile,
                            modifier = Modifier.weight(1f),
                            onClick = { onTapTile(tile) }
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowseGenreCard(
    tile: PmBrowseTile,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val cardGradient = remember(tile.color, tile.coverBottom) {
        Brush.linearGradient(
            colors = listOf(tile.color, tile.coverBottom.copy(alpha = 0.88f))
        )
    }
    val miniCoverGradient = remember(tile.coverTop, tile.coverBottom) {
        Brush.linearGradient(
            colors = listOf(tile.coverTop, tile.coverBottom)
        )
    }
    Box(
        modifier = modifier
            .height(98.dp)
            .pressScale(interaction, pressedScale = 0.96f)
            .clip(RoundedCornerShape(8.dp))
            .background(cardGradient)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick
            )
    ) {
        // Distinctive tilted Spotify-style mini-cover artwork per genre
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 12.dp, y = 8.dp)
                .size(66.dp)
                .rotate(24f)
                .shadow(8.dp, RoundedCornerShape(7.dp))
                .clip(RoundedCornerShape(7.dp))
                .background(miniCoverGradient)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = tile.accentDot.copy(alpha = 0.24f),
                    radius = size.minDimension * 0.44f,
                    center = Offset(size.width * 0.85f, size.height * 0.18f)
                )
                drawCircle(
                    color = Color.Black.copy(alpha = 0.16f),
                    radius = size.minDimension * 0.36f,
                    center = Offset(size.width * 0.14f, size.height * 0.86f)
                )
            }
            Icon(
                imageVector = tile.icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(30.dp)
            )
        }
        Text(
            text = tile.title,
            color = Color.White,
            fontSize = 15.5.sp,
            lineHeight = 19.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 12.dp, top = 12.dp, end = 60.dp)
        )
    }
}

@Composable
private fun PmActiveSearchView(
    state: UpNextState,
    palette: PmPalette,
    queryText: String,
    onQueryChange: (String) -> Unit,
    onCancel: () -> Unit,
    onSubmit: (String, PlayModeSearchFilter) -> Unit,
    onLoadMore: () -> Unit,
    onDeleteRecent: (String) -> Unit,
    onPlayTrack: (PlayModeTrackItem, List<PlayModeTrackItem>) -> Unit,
    onTrackMore: (PlayModeTrackItem) -> Unit,
    onOpenArtist: (PlayModeArtistItem) -> Unit,
    onOpenPlaylist: (PlayModePlaylistItem) -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        if (state.search.query.isBlank() && queryText.isBlank()) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        // Dark search bar + Cancel (PDF Page 3)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.surfaceElevated)
                    .padding(horizontal = 12.dp)
            ) {
                Icon(
                    UiIcons.Search,
                    contentDescription = null,
                    tint = palette.inkMuted,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier.weight(1f)
                ) {
                    if (queryText.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.pm_search_hint),
                            color = palette.inkMuted,
                            fontSize = 14.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = queryText,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        cursorBrush = SolidColor(palette.accent),
                        textStyle = TextStyle(
                            color = palette.ink,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                keyboard?.hide()
                                if (queryText.isNotBlank()) {
                                    onSubmit(queryText.trim(), state.search.filter)
                                }
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                    )
                }
                if (queryText.isNotEmpty()) {
                    PmIconButton(
                        icon = UiIcons.Close,
                        description = stringResource(Res.string.pm_clear_search),
                        tint = palette.inkMuted,
                        size = 28.dp,
                        iconSize = 16.dp,
                        onClick = { onQueryChange("") }
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(Res.string.pm_cancel),
                color = palette.ink,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = {
                        keyboard?.hide()
                        onCancel()
                    })
                    .padding(horizontal = 6.dp, vertical = 8.dp)
            )
        }

        // Filter chips when a search has been submitted
        if (state.search.query.isNotBlank()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                val filters = listOf(
                    PlayModeSearchFilter.ALL to stringResource(Res.string.pm_filter_all),
                    PlayModeSearchFilter.SONGS to stringResource(Res.string.pm_filter_songs),
                    PlayModeSearchFilter.ARTISTS to stringResource(Res.string.pm_filter_artists),
                    PlayModeSearchFilter.PLAYLISTS to stringResource(Res.string.pm_filter_playlists)
                )
                filters.forEach { (filter, label) ->
                    val selected = state.search.filter == filter
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) palette.accent else palette.chip)
                            .border(
                                width = if (selected) 0.dp else 0.75.dp,
                                color = if (selected) Color.Transparent else palette.border,
                                shape = CircleShape
                            )
                            .clickable { onSubmit(state.search.query, filter) }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = label,
                            color = if (selected) palette.onAccent else palette.ink,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        when {
            state.search.loading -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(
                            color = palette.accent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = stringResource(Res.string.pm_searching),
                            color = palette.inkMuted,
                            fontSize = 14.sp
                        )
                    }
                }
            }

            state.search.query.isBlank() -> {
                // Recent searches list (PDF Page 3)
                LazyColumn(
                    contentPadding = PaddingValues(top = 8.dp, bottom = 112.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (state.recentSearches.isNotEmpty()) {
                        item(key = "recent_search_header") {
                            Text(
                                text = stringResource(Res.string.pm_recent_searches),
                                color = palette.ink,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                        items(state.recentSearches, key = { "rs:$it" }) { recent ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        keyboard?.hide()
                                        onQueryChange(recent)
                                        onSubmit(recent, PlayModeSearchFilter.ALL)
                                    }
                                    .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(palette.surfaceElevated)
                                ) {
                                    Icon(
                                        UiIcons.History,
                                        contentDescription = null,
                                        tint = palette.inkMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = recent,
                                    color = palette.ink,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                PmIconButton(
                                    icon = UiIcons.Close,
                                    description = stringResource(Res.string.pm_clear_search),
                                    tint = palette.inkMuted,
                                    size = 38.dp,
                                    iconSize = 17.dp,
                                    onClick = { onDeleteRecent(recent) }
                                )
                            }
                        }
                    } else {
                        item(key = "search_prompt") {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 32.dp, vertical = 64.dp)
                            ) {
                                Text(
                                    text = stringResource(Res.string.pm_search_empty_prompt),
                                    color = palette.inkMuted,
                                    fontSize = 14.5.sp
                                )
                            }
                        }
                    }
                }
            }

            !state.search.error.isNullOrBlank() -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp)
                ) {
                    Text(
                        text = state.search.error,
                        color = palette.inkMuted,
                        fontSize = 14.5.sp
                    )
                }
            }

            state.search.songs.isEmpty() &&
                state.search.artists.isEmpty() &&
                state.search.playlists.isEmpty() -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp)
                ) {
                    Text(
                        text = stringResource(Res.string.pm_no_match, state.search.query),
                        color = palette.inkMuted,
                        fontSize = 14.5.sp
                    )
                }
            }

            else -> {
                val resultsListState = rememberLazyListState()
                val shouldLoadMore by remember(
                    resultsListState,
                    state.search.hasMore,
                    state.search.loading,
                    state.search.loadingMore
                ) {
                    derivedStateOf {
                        if (!state.search.hasMore || state.search.loading || state.search.loadingMore) {
                            return@derivedStateOf false
                        }
                        val total = resultsListState.layoutInfo.totalItemsCount
                        val lastVisible = resultsListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                        total > 0 && lastVisible >= total - 5
                    }
                }
                LaunchedEffect(shouldLoadMore) {
                    if (shouldLoadMore) onLoadMore()
                }

                LazyColumn(
                    state = resultsListState,
                    contentPadding = PaddingValues(top = 6.dp, bottom = 112.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Artists results (circular avatars matching PDF Page 3)
                    if (state.search.artists.isNotEmpty() &&
                        (state.search.filter == PlayModeSearchFilter.ALL || state.search.filter == PlayModeSearchFilter.ARTISTS)
                    ) {
                        val shownArtists = if (state.search.filter == PlayModeSearchFilter.ALL) {
                            state.search.artists.take(3)
                        } else {
                            state.search.artists
                        }
                        items(shownArtists, key = { "sa:${it.url}" }) { artist ->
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
                                    size = 50.dp,
                                    placeholder = palette.placeholder,
                                    ink = palette.ink
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = artist.name,
                                        color = palette.ink,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(Res.string.pm_artist_label),
                                        color = palette.inkMuted,
                                        fontSize = 13.sp
                                    )
                                }
                                Icon(
                                    UiIcons.Chevron,
                                    contentDescription = null,
                                    tint = palette.inkMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Songs results
                    if (state.search.songs.isNotEmpty() &&
                        (state.search.filter == PlayModeSearchFilter.ALL || state.search.filter == PlayModeSearchFilter.SONGS)
                    ) {
                        items(state.search.songs, key = { "ss:${it.url}" }) { song ->
                            val isCurrent = state.nowPlaying.trackUrl == song.url
                            PmTrackRow(
                                track = song,
                                palette = palette,
                                isCurrent = isCurrent,
                                isPlaying = isCurrent && state.nowPlaying.playing,
                                showCover = true,
                                onClick = { onPlayTrack(song, state.search.songs) },
                                onMore = { onTrackMore(song) }
                            )
                        }
                    }

                    // Playlists / Albums results
                    if (state.search.playlists.isNotEmpty() &&
                        (state.search.filter == PlayModeSearchFilter.ALL || state.search.filter == PlayModeSearchFilter.PLAYLISTS)
                    ) {
                        items(state.search.playlists, key = { "sp:${it.remoteUrl ?: it.id}" }) { pl ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenPlaylist(pl) }
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                PmCoverSquare(
                                    url = pl.thumbnailUrl,
                                    size = 50.dp,
                                    cornerRadius = 4.dp,
                                    placeholder = palette.placeholder
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = pl.name,
                                        color = palette.ink,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = buildString {
                                        append(stringResource(Res.string.pm_playlist_label))
                                        if (!pl.uploader.isNullOrBlank()) {
                                            append(" · ")
                                            append(pl.uploader)
                                        }
                                    }
                                    Text(
                                        text = sub,
                                        color = palette.inkMuted,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    UiIcons.Chevron,
                                    contentDescription = null,
                                    tint = palette.inkMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Infinite-scroll / Load more footer so artist searches load well beyond 29-30 songs
                    if (state.search.loadingMore || state.search.hasMore) {
                        item(key = "search_load_more") {
                            PmLoadMoreFooter(
                                loadingMore = state.search.loadingMore,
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
