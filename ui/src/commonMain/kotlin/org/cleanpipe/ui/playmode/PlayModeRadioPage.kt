package org.cleanpipe.ui.playmode

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.cleanpipe.ui.components.pressScale
import org.cleanpipe.ui.platform.loadAmbientColor
import org.cleanpipe.ui.resources.Res
import org.cleanpipe.ui.resources.ui_add_to_queue
import org.cleanpipe.ui.resources.ui_artist_radio
import org.cleanpipe.ui.resources.ui_back
import org.cleanpipe.ui.resources.ui_go_to_artist_radio
import org.cleanpipe.ui.resources.ui_go_to_song_radio
import org.cleanpipe.ui.resources.ui_hours_minutes_short
import org.cleanpipe.ui.resources.ui_hours_short
import org.cleanpipe.ui.resources.ui_minutes_short
import org.cleanpipe.ui.resources.ui_more_options
import org.cleanpipe.ui.resources.ui_pause
import org.cleanpipe.ui.resources.ui_play
import org.cleanpipe.ui.resources.ui_radio
import org.cleanpipe.ui.resources.ui_radio_empty
import org.cleanpipe.ui.resources.ui_radio_endless_hint
import org.cleanpipe.ui.resources.ui_radio_endless_tag
import org.cleanpipe.ui.resources.ui_radio_load_more
import org.cleanpipe.ui.resources.ui_radio_loading_station
import org.cleanpipe.ui.resources.ui_radio_made_from
import org.cleanpipe.ui.resources.ui_radio_play_now
import org.cleanpipe.ui.resources.ui_radio_save_playlist
import org.cleanpipe.ui.resources.ui_radio_title_col
import org.cleanpipe.ui.resources.ui_refresh_radio
import org.cleanpipe.ui.resources.ui_share
import org.cleanpipe.ui.resources.ui_shuffle
import org.cleanpipe.ui.resources.ui_song_radio
import org.cleanpipe.ui.resources.ui_stop_radio
import org.cleanpipe.ui.resources.ui_tracks
import org.cleanpipe.ui.theme.UiIcons
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val RadioPageBg = Color(0xFF101010)
private val RadioHeroFallback = Color(0xFF4A1818)
private val RadioTextPrimary = Color(0xFFF6F3EE)
private val RadioTextMuted = Color(0xFFA8A098)
private val RadioBorderHairline = Color(0x1FFFFFFF)
private val RadioBorderSubtle = Color(0x33FFFFFF)
private val RadioCardSurface = Color(0x14FFFFFF)
private val RadioSheetBg = Color(0xFF161412)
private val RadioSheetHandle = Color(0xFF5D564F)
private val RadioMiniBarBg = Color(0xF21B1816)

/**
 * Dedicated full-screen Spotify-inspired mobile Radio Page.
 *
 * Displays the artwork-tinted hero header, Song/Artist Radio mode toggle, prominent circular
 * Play/Pause & Shuffle controls, Save-as-Playlist & Refresh actions, a scrollable mobile
 * tracklist with per-track options (including pivoting to any track's Song/Artist Radio),
 * manual load-more + endless auto-refill hint, and a persistent mini-player bar back to Play Mode.
 */
@Composable
internal fun PlayModeRadioPage(
    model: PlayModeUiModel,
    actions: PlayModeActions,
    accent: Color
) {
    val listState = rememberLazyListState()
    var menuTrack by remember { mutableStateOf<PlayModeRadioTrack?>(null) }

    val coverUrl = model.radioCoverUrl?.takeIf { it.isNotBlank() } ?: model.thumbnailUrl
    val heroTint = rememberRadioHeroColor(coverUrl)

    val showCollapsedBar by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 360
        }
    }

    val stationName = model.radioStationName.ifBlank {
        stringResource(if (model.radioIsArtist) Res.string.ui_artist_radio else Res.string.ui_song_radio)
    }
    val stationIsPlaying = model.radioActive &&
        model.playing &&
        model.radioTracks.any { it.url == model.trackUrl }

    val totalSeconds = remember(model.radioTracks) {
        model.radioTracks.sumOf { it.durationSeconds.coerceAtLeast(0L) }
    }
    val durationLabel = formatRadioTotalDuration(totalSeconds)
    val trackCountLabel = pluralStringResource(
        Res.plurals.ui_tracks,
        model.radioTracks.size,
        model.radioTracks.size
    )
    val seedSubtitle = when {
        model.radioSeedUploader.isNotBlank() ->
            stringResource(Res.string.ui_radio_made_from, model.radioSeedUploader)
        model.radioSeedTitle.isNotBlank() ->
            stringResource(Res.string.ui_radio_made_from, model.radioSeedTitle)
        else -> ""
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(RadioPageBg)
    ) {
        // Artwork-tinted top hero gradient fading cleanly into dark obsidian for the tracklist.
        Box(
            Modifier
                .fillMaxWidth()
                .height(430.dp)
                .background(
                    Brush.verticalGradient(
                        0f to heroTint,
                        0.55f to heroTint.copy(alpha = 0.42f),
                        1f to RadioPageBg
                    )
                )
        )
        if (!coverUrl.isNullOrBlank()) {
            AsyncImage(
                model = coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .graphicsLayer { alpha = 0.16f }
                    .blur(48.dp)
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.65f to RadioPageBg.copy(alpha = 0.6f),
                            1f to RadioPageBg
                        )
                    )
            )
        }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                top = 62.dp,
                bottom = if (model.hasItem) 104.dp else 36.dp
            ),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Hero artwork + mode toggle + metadata + Spotify mobile action bar
            item(key = "radio_hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Spacer(Modifier.height(6.dp))
                    // Centered crisp square cover art with subtle RADIO badge
                    Box(
                        modifier = Modifier
                            .size(196.dp)
                            .align(Alignment.CenterHorizontally)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1F1B18))
                            .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                    ) {
                        if (!coverUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = coverUrl,
                                contentDescription = stationName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    PlayModeIcons.Radio,
                                    contentDescription = null,
                                    tint = RadioTextMuted,
                                    modifier = Modifier.size(48.dp)
                                )
                            }
                        }
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        0.68f to Color.Transparent,
                                        1f to Color.Black.copy(alpha = 0.62f)
                                    )
                                )
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(10.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.66f))
                                .border(0.6.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                PlayModeIcons.Radio,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                stringResource(Res.string.ui_radio).uppercase(),
                                color = RadioTextPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.9.sp
                            )
                        }
                    }

                    Spacer(Modifier.height(20.dp))

                    // Song Radio / Artist Radio mode switcher
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RadioModePill(
                            label = stringResource(Res.string.ui_song_radio),
                            selected = !model.radioIsArtist,
                            accent = accent,
                            enabled = !model.radioLoading,
                            onClick = {
                                if (model.radioIsArtist) {
                                    val seedTrack = model.radioTracks.firstOrNull()
                                    if (seedTrack != null) {
                                        actions.openTrackRadioPage(seedTrack, artistMode = false)
                                    } else {
                                        actions.openSongRadioPage()
                                    }
                                }
                            }
                        )
                        if (model.radioSeedUploader.isNotBlank() || model.uploader.isNotBlank()) {
                            RadioModePill(
                                label = stringResource(Res.string.ui_artist_radio),
                                selected = model.radioIsArtist,
                                accent = accent,
                                enabled = !model.radioLoading,
                                onClick = {
                                    if (!model.radioIsArtist) {
                                        val seedTrack = model.radioTracks.firstOrNull()
                                        if (seedTrack != null) {
                                            actions.openTrackRadioPage(seedTrack, artistMode = true)
                                        } else {
                                            actions.openArtistRadioPage()
                                        }
                                    }
                                }
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Text(
                        text = stationName,
                        color = RadioTextPrimary,
                        fontSize = 24.sp,
                        lineHeight = 29.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(6.dp))

                    val metaParts = buildList {
                        if (seedSubtitle.isNotBlank()) add(seedSubtitle)
                        if (model.radioTracks.isNotEmpty()) add(trackCountLabel)
                        if (durationLabel.isNotBlank()) add(durationLabel)
                        add(stringResource(Res.string.ui_radio_endless_tag))
                    }
                    Text(
                        text = metaParts.joinToString(" · "),
                        color = RadioTextMuted,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(16.dp))

                    // Spotify-style mobile action bar: Save / Refresh / Stop on left, Shuffle + Big Play on right
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        RadioCircleIconAction(
                            icon = if (model.radioSavedPlaylist) UiIcons.Check else UiIcons.Plus,
                            description = stringResource(Res.string.ui_radio_save_playlist),
                            tint = if (model.radioSavedPlaylist) accent else RadioTextPrimary,
                            highlighted = model.radioSavedPlaylist,
                            accent = accent,
                            enabled = model.radioTracks.isNotEmpty() && !model.radioLoading,
                            onClick = actions::saveRadioStationAsPlaylist
                        )
                        Spacer(Modifier.width(10.dp))
                        RadioCircleIconAction(
                            icon = PlayModeIcons.Replay,
                            description = stringResource(Res.string.ui_refresh_radio),
                            tint = RadioTextPrimary,
                            highlighted = false,
                            accent = accent,
                            enabled = !model.radioLoading,
                            onClick = actions::refreshRadioStation
                        )
                        if (model.radioActive) {
                            Spacer(Modifier.width(10.dp))
                            val stopInteraction = remember { MutableInteractionSource() }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier
                                    .pressScale(stopInteraction, pressedScale = 0.94f)
                                    .clip(CircleShape)
                                    .background(RadioCardSurface)
                                    .border(0.75.dp, RadioBorderSubtle, CircleShape)
                                    .clickable(
                                        interactionSource = stopInteraction,
                                        indication = LocalIndication.current,
                                        onClickLabel = stringResource(Res.string.ui_stop_radio),
                                        onClick = actions::stopRadio
                                    )
                                    .padding(horizontal = 11.dp, vertical = 7.dp)
                            ) {
                                Icon(
                                    UiIcons.Close,
                                    contentDescription = null,
                                    tint = RadioTextPrimary.copy(alpha = 0.85f),
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    stringResource(Res.string.ui_stop_radio),
                                    color = RadioTextPrimary.copy(alpha = 0.9f),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        RadioPlainIconAction(
                            icon = UiIcons.Shuffle,
                            description = stringResource(Res.string.ui_shuffle),
                            tint = if (model.radioActive && model.shuffled) accent else RadioTextPrimary.copy(alpha = 0.86f),
                            enabled = model.radioTracks.size > 1 && !model.radioLoading,
                            onClick = actions::shuffleRadioStation
                        )
                        Spacer(Modifier.width(8.dp))
                        val playInteraction = remember { MutableInteractionSource() }
                        val playDesc = stringResource(
                            if (stationIsPlaying) Res.string.ui_pause else Res.string.ui_play
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(54.dp)
                                .pressScale(playInteraction, pressedScale = 0.92f)
                                .clip(CircleShape)
                                .background(accent)
                                .semantics { contentDescription = playDesc }
                                .clickable(
                                    interactionSource = playInteraction,
                                    indication = LocalIndication.current,
                                    enabled = model.radioTracks.isNotEmpty() && !model.radioLoading,
                                    onClickLabel = playDesc,
                                    onClick = actions::playRadioStation
                                )
                        ) {
                            if (model.radioLoading) {
                                CircularProgressIndicator(
                                    color = PlayModeInk,
                                    strokeWidth = 2.2.dp,
                                    modifier = Modifier.size(22.dp)
                                )
                            } else {
                                Icon(
                                    if (stationIsPlaying) PlayModeIcons.Pause else PlayModeIcons.Play,
                                    contentDescription = null,
                                    tint = PlayModeInk,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    // Subtle tracklist column header matching the Spotify reference
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                    ) {
                        Text(
                            text = "#",
                            color = RadioTextMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(26.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(Res.string.ui_radio_title_col).uppercase(),
                            color = RadioTextMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HorizontalDivider(color = RadioBorderHairline, thickness = 0.75.dp)
                }
            }

            // Loading / empty / track rows
            if (model.radioLoading && model.radioTracks.size <= 1) {
                item(key = "radio_loading") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 40.dp)
                    ) {
                        CircularProgressIndicator(
                            color = accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(Res.string.ui_radio_loading_station),
                            color = RadioTextMuted,
                            fontSize = 14.sp
                        )
                    }
                }
            } else if (model.radioTracks.isEmpty()) {
                item(key = "radio_empty") {
                    Text(
                        text = stringResource(Res.string.ui_radio_empty),
                        color = RadioTextMuted,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp, vertical = 40.dp)
                    )
                }
            } else {
                itemsIndexed(
                    items = model.radioTracks,
                    key = { index, item -> "${index}_${item.url}" }
                ) { index, track ->
                    val isCurrent = model.trackUrl == track.url
                    RadioTrackRow(
                        index = index + 1,
                        track = track,
                        isCurrent = isCurrent,
                        isPlaying = isCurrent && model.playing,
                        accent = accent,
                        onClick = { actions.playRadioTrack(index) },
                        onMore = { menuTrack = track }
                    )
                }

                // Footer: Load more tracks + endless auto-refill hint
                item(key = "radio_load_more_footer") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 18.dp)
                    ) {
                        val moreInteraction = remember { MutableInteractionSource() }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .pressScale(moreInteraction, pressedScale = 0.95f)
                                .clip(CircleShape)
                                .background(RadioCardSurface)
                                .border(0.75.dp, RadioBorderSubtle, CircleShape)
                                .clickable(
                                    interactionSource = moreInteraction,
                                    indication = LocalIndication.current,
                                    enabled = !model.radioLoadingMore && !model.radioLoading,
                                    onClickLabel = stringResource(Res.string.ui_radio_load_more),
                                    onClick = actions::loadMoreRadioTracks
                                )
                                .padding(horizontal = 18.dp, vertical = 10.dp)
                        ) {
                            if (model.radioLoadingMore) {
                                CircularProgressIndicator(
                                    color = accent,
                                    strokeWidth = 1.8.dp,
                                    modifier = Modifier.size(15.dp)
                                )
                            } else {
                                Icon(
                                    PlayModeIcons.Radio,
                                    contentDescription = null,
                                    tint = RadioTextPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                text = stringResource(Res.string.ui_radio_load_more),
                                color = RadioTextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = stringResource(Res.string.ui_radio_endless_hint),
                            color = RadioTextMuted,
                            fontSize = 11.5.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        // Sticky top bar with collapsing background & compact play button when scrolled
        val barBackground by animateColorAsState(
            targetValue = if (showCollapsedBar) Color(0xEC141210) else Color.Transparent,
            animationSpec = tween(durationMillis = 200),
            label = "radioTopBarBg"
        )
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(barBackground)
                .statusBarsPadding()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 8.dp)
            ) {
                RadioPlainIconAction(
                    icon = UiIcons.Back,
                    description = stringResource(Res.string.ui_back),
                    tint = RadioTextPrimary,
                    onClick = actions::closeRadioPage
                )
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp)
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showCollapsedBar,
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(140))
                    ) {
                        Text(
                            text = stationName,
                            color = RadioTextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = showCollapsedBar && model.radioTracks.isNotEmpty(),
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(140))
                ) {
                    val miniPlayInteraction = remember { MutableInteractionSource() }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(36.dp)
                            .pressScale(miniPlayInteraction, pressedScale = 0.92f)
                            .clip(CircleShape)
                            .background(accent)
                            .clickable(
                                interactionSource = miniPlayInteraction,
                                indication = LocalIndication.current,
                                onClickLabel = stringResource(
                                    if (stationIsPlaying) Res.string.ui_pause else Res.string.ui_play
                                ),
                                onClick = actions::playRadioStation
                            )
                    ) {
                        Icon(
                            if (stationIsPlaying) PlayModeIcons.Pause else PlayModeIcons.Play,
                            contentDescription = null,
                            tint = PlayModeInk,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            if (showCollapsedBar) {
                HorizontalDivider(color = RadioBorderHairline, thickness = 0.75.dp)
            }
        }

        // Persistent bottom mini-player bar to return smoothly to full Play Mode
        if (model.hasItem) {
            RadioMiniNowPlayingBar(
                model = model,
                accent = accent,
                onOpenPlayer = actions::closeRadioPage,
                onPlayPause = actions::playPause,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            )
        }
    }

    menuTrack?.let { selected ->
        RadioTrackOptionsSheet(
            track = selected,
            accent = accent,
            onDismiss = { menuTrack = null },
            onPlayNow = {
                val idx = model.radioTracks.indexOfFirst { it.url == selected.url }
                if (idx >= 0) actions.playRadioTrack(idx)
            },
            onAddToQueue = { actions.enqueueRadioTrack(selected) },
            onGoToSongRadio = { actions.openTrackRadioPage(selected, artistMode = false) },
            onGoToArtistRadio = { actions.openTrackRadioPage(selected, artistMode = true) },
            onShare = { actions.shareRadioTrack(selected) }
        )
    }
}

@Composable
private fun rememberRadioHeroColor(url: String?): Color {
    var sampled by remember(url) { mutableStateOf<Color?>(null) }
    val context = LocalPlatformContext.current
    LaunchedEffect(url) {
        if (url.isNullOrBlank()) return@LaunchedEffect
        sampled = withContext(Dispatchers.Default) {
            loadAmbientColor(context, url)
        }
    }
    return animateColorAsState(
        targetValue = sampled ?: RadioHeroFallback,
        animationSpec = tween(durationMillis = 650),
        label = "radioHeroTint"
    ).value
}

@Composable
private fun RadioModePill(
    label: String,
    selected: Boolean,
    accent: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .pressScale(interaction, pressedScale = 0.94f)
            .clip(CircleShape)
            .background(if (selected) accent.copy(alpha = 0.18f) else RadioCardSurface)
            .border(
                0.75.dp,
                if (selected) accent.copy(alpha = 0.72f) else RadioBorderSubtle,
                CircleShape
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                onClickLabel = label,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = if (selected) accent else RadioTextPrimary.copy(alpha = 0.82f),
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun RadioCircleIconAction(
    icon: ImageVector,
    description: String,
    tint: Color,
    highlighted: Boolean,
    accent: Color,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(40.dp)
            .pressScale(interaction, pressedScale = 0.92f)
            .clip(CircleShape)
            .background(if (highlighted) accent.copy(alpha = 0.16f) else RadioCardSurface)
            .border(
                0.75.dp,
                if (highlighted) accent.copy(alpha = 0.65f) else RadioBorderSubtle,
                CircleShape
            )
            .semantics { contentDescription = description }
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                onClickLabel = description,
                onClick = onClick
            )
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (enabled) tint else tint.copy(alpha = 0.4f),
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun RadioPlainIconAction(
    icon: ImageVector,
    description: String,
    tint: Color,
    enabled: Boolean = true,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .pressScale(interaction, pressedScale = 0.9f)
            .clip(CircleShape)
            .semantics { contentDescription = description }
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                onClickLabel = description,
                onClick = onClick
            )
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (enabled) tint else tint.copy(alpha = 0.4f),
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun RadioTrackRow(
    index: Int,
    track: PlayModeRadioTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    accent: Color,
    onClick: () -> Unit,
    onMore: () -> Unit
) {
    val rowInteraction = remember { MutableInteractionSource() }
    val rowBg = if (isCurrent) accent.copy(alpha = 0.10f) else Color.Transparent

    Column(Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(rowBg)
                .clickable(
                    interactionSource = rowInteraction,
                    indication = LocalIndication.current,
                    onClick = onClick
                )
                .padding(start = 16.dp, end = 6.dp, top = 9.dp, bottom = 9.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.width(26.dp)
            ) {
                if (isCurrent) {
                    Icon(
                        if (isPlaying) PlayModeIcons.Radio else PlayModeIcons.Play,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(15.dp)
                    )
                } else {
                    Text(
                        text = index.toString(),
                        color = RadioTextMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF1F1B18))
            ) {
                if (!track.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = track.thumbnailUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = track.title.ifBlank { track.url },
                    color = if (isCurrent) accent else RadioTextPrimary,
                    fontSize = 14.5.sp,
                    lineHeight = 19.sp,
                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (track.uploader.isNotBlank()) {
                    Text(
                        text = track.uploader,
                        color = RadioTextMuted,
                        fontSize = 12.5.sp,
                        lineHeight = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (track.durationSeconds > 0L) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formatRadioTrackDuration(track.durationSeconds),
                    color = RadioTextMuted,
                    fontSize = 12.sp
                )
            }
            RadioPlainIconAction(
                icon = UiIcons.More,
                description = stringResource(Res.string.ui_more_options),
                tint = RadioTextMuted,
                size = 40.dp,
                iconSize = 18.dp,
                onClick = onMore
            )
        }
        HorizontalDivider(
            color = RadioBorderHairline,
            thickness = 0.5.dp,
            modifier = Modifier.padding(start = 104.dp, end = 16.dp)
        )
    }
}

@Composable
private fun RadioMiniNowPlayingBar(
    model: PlayModeUiModel,
    accent: Color,
    onOpenPlayer: () -> Unit,
    onPlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val barInteraction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(14.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(RadioMiniBarBg)
            .border(0.75.dp, RadioBorderSubtle, shape)
            .clickable(
                interactionSource = barInteraction,
                indication = LocalIndication.current,
                onClick = onOpenPlayer
            )
            .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF231F1C))
        ) {
            if (!model.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = model.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = model.title,
                color = RadioTextPrimary,
                fontSize = 13.5.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (model.uploader.isNotBlank()) {
                Text(
                    text = model.uploader,
                    color = RadioTextMuted,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        RadioPlainIconAction(
            icon = if (model.playing) PlayModeIcons.Pause else PlayModeIcons.Play,
            description = stringResource(if (model.playing) Res.string.ui_pause else Res.string.ui_play),
            tint = accent,
            size = 42.dp,
            iconSize = 20.dp,
            onClick = onPlayPause
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RadioTrackOptionsSheet(
    track: PlayModeRadioTrack,
    accent: Color,
    onDismiss: () -> Unit,
    onPlayNow: () -> Unit,
    onAddToQueue: () -> Unit,
    onGoToSongRadio: () -> Unit,
    onGoToArtistRadio: () -> Unit,
    onShare: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = RadioSheetBg,
        contentColor = RadioTextPrimary,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(RadioSheetHandle)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF231F1C))
                ) {
                    if (!track.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = track.thumbnailUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = track.title.ifBlank { track.url },
                        color = RadioTextPrimary,
                        fontSize = 15.5.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (track.uploader.isNotBlank()) {
                        Text(
                            text = track.uploader,
                            color = RadioTextMuted,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            HorizontalDivider(color = RadioBorderHairline, thickness = 0.75.dp)
            Spacer(Modifier.height(4.dp))
            RadioSheetOptionRow(
                icon = UiIcons.Play,
                label = stringResource(Res.string.ui_radio_play_now),
                tint = RadioTextPrimary,
                onClick = {
                    onDismiss()
                    onPlayNow()
                }
            )
            RadioSheetOptionRow(
                icon = UiIcons.AddToQueue,
                label = stringResource(Res.string.ui_add_to_queue),
                tint = RadioTextPrimary,
                onClick = {
                    onDismiss()
                    onAddToQueue()
                }
            )
            RadioSheetOptionRow(
                icon = PlayModeIcons.Radio,
                label = stringResource(Res.string.ui_go_to_song_radio),
                tint = accent,
                onClick = {
                    onDismiss()
                    onGoToSongRadio()
                }
            )
            if (track.uploader.isNotBlank()) {
                RadioSheetOptionRow(
                    icon = PlayModeIcons.Radio,
                    label = stringResource(Res.string.ui_go_to_artist_radio),
                    tint = RadioTextPrimary,
                    onClick = {
                        onDismiss()
                        onGoToArtistRadio()
                    }
                )
            }
            RadioSheetOptionRow(
                icon = UiIcons.Share,
                label = stringResource(Res.string.ui_share),
                tint = RadioTextPrimary,
                onClick = {
                    onDismiss()
                    onShare()
                }
            )
        }
    }
}

@Composable
private fun RadioSheetOptionRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(horizontal = 4.dp, vertical = 13.dp)
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            color = RadioTextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatRadioTrackDuration(seconds: Long): String {
    if (seconds <= 0L) return ""
    val hrs = seconds / 3600L
    val mins = (seconds % 3600L) / 60L
    val secs = seconds % 60L
    val secStr = if (secs < 10L) "0$secs" else "$secs"
    return if (hrs > 0L) {
        val minStr = if (mins < 10L) "0$mins" else "$mins"
        "$hrs:$minStr:$secStr"
    } else {
        "$mins:$secStr"
    }
}

@Composable
private fun formatRadioTotalDuration(totalSeconds: Long): String {
    if (totalSeconds < 60L) return ""
    val totalMinutes = (totalSeconds / 60L).toInt()
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours > 0 && minutes > 0 -> stringResource(Res.string.ui_hours_minutes_short, hours, minutes)
        hours > 0 -> stringResource(Res.string.ui_hours_short, hours)
        else -> stringResource(Res.string.ui_minutes_short, minutes)
    }
}
