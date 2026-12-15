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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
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
import org.cleanpipe.ui.resources.ui_go_to_artist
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
import org.cleanpipe.ui.resources.ui_radio_load_more
import org.cleanpipe.ui.resources.ui_radio_loading_station
import org.cleanpipe.ui.resources.ui_radio_play_now
import org.cleanpipe.ui.resources.ui_radio_save_playlist
import org.cleanpipe.ui.resources.ui_radio_title_col
import org.cleanpipe.ui.resources.ui_refresh_radio
import org.cleanpipe.ui.resources.ui_share
import org.cleanpipe.ui.resources.ui_shuffle
import org.cleanpipe.ui.resources.ui_song_radio
import org.cleanpipe.ui.resources.ui_stop_radio
import org.cleanpipe.ui.resources.ui_switch_to_artist_radio
import org.cleanpipe.ui.resources.ui_switch_to_song_radio
import org.cleanpipe.ui.resources.ui_tracks
import org.cleanpipe.ui.theme.UiIcons
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val SpotifyGreen = Color(0xFF1ED760)
private val SpotifyInk = Color(0xFF000000)
private val RadioBg = Color(0xFF121212)
private val RadioHeroFallback = Color(0xFF6B0F0F)
private val RadioTextPrimary = Color(0xFFFFFFFF)
private val RadioTextMuted = Color(0xFFB3B3B3)
private val RadioRowActiveBg = Color(0x18FFFFFF)
private val RadioDivider = Color(0x22FFFFFF)
private val RadioBorderSubtle = Color(0x38FFFFFF)
private val RadioMenuBg = Color(0xFF242424)
private val RadioMenuHandle = Color(0xFF6A6A6A)
private val RadioMiniBarBg = Color(0xF51F1F1F)

/**
 * Standalone Spotify-style mobile Radio Page hosted in its own Activity (`PlayModeRadioActivity`).
 *
 * Mirrors the classic Spotify album/radio page layout adapted for mobile screens: vivid
 * artwork-tinted gradient header, crisp square cover art, bold display title, compact artist +
 * track count/duration line, left-aligned vibrant green Play/Pause + Shuffle + Save (+) + More
 * action bar, clean numbered `#  Title  Duration` tracklist rows, and a Spotify-style per-track
 * context sheet.
 */
@Composable
fun PlayModeRadioPage(
    model: PlayModeUiModel,
    actions: PlayModeActions
) {
    val listState = rememberLazyListState()
    var menuTrack by remember { mutableStateOf<PlayModeRadioTrack?>(null) }
    var showStationMenu by remember { mutableStateOf(false) }

    val coverUrl = model.radioCoverUrl?.takeIf { it.isNotBlank() } ?: model.thumbnailUrl
    val heroColor = rememberRadioHeroColor(coverUrl)

    val showCollapsedBar by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 380
        }
    }

    val stationName = model.radioStationName.ifBlank {
        stringResource(if (model.radioIsArtist) Res.string.ui_artist_radio else Res.string.ui_song_radio)
    }
    val radioTypeLabel = stringResource(
        if (model.radioIsArtist) Res.string.ui_artist_radio else Res.string.ui_song_radio
    )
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

    Box(
        Modifier
            .fillMaxSize()
            .background(RadioBg)
    ) {
        // Rich artwork-tinted top gradient matching the Spotify hero backdrop
        Box(
            Modifier
                .fillMaxWidth()
                .height(440.dp)
                .background(
                    Brush.verticalGradient(
                        0f to heroColor,
                        0.58f to lerp(heroColor, RadioBg, 0.58f),
                        1f to RadioBg
                    )
                )
        )

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                top = 56.dp,
                bottom = if (model.hasItem) 100.dp else 36.dp
            ),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Hero header: Cover art + type label + big bold title + artist/length metadata + green Play bar
            item(key = "radio_hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Spacer(Modifier.height(8.dp))

                    // Crisp square artwork (centered for mobile)
                    Box(
                        modifier = Modifier
                            .size(196.dp)
                            .align(Alignment.CenterHorizontally)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF1F1F1F))
                            .border(0.75.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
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
                                    modifier = Modifier.size(52.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(22.dp))

                    // Small type eyebrow ("Song Radio" / "Artist Radio" — mirrors "Album" in screenshot)
                    Text(
                        text = radioTypeLabel,
                        color = RadioTextPrimary.copy(alpha = 0.9f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(Modifier.height(4.dp))

                    // Heavy bold Spotify headline
                    Text(
                        text = stationName,
                        color = RadioTextPrimary,
                        fontSize = 28.sp,
                        lineHeight = 32.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.8).sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(8.dp))

                    // Artist + track count + duration metadata line (mirrors "Ulcerate • 7 songs, 57 min")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val artistName = model.radioSeedUploader.ifBlank { model.uploader }
                        if (artistName.isNotBlank()) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.16f))
                            ) {
                                Text(
                                    text = artistName.first().uppercaseChar().toString(),
                                    color = RadioTextPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = artistName,
                                color = RadioTextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                        val tail = buildList {
                            if (model.radioTracks.isNotEmpty()) add(trackCountLabel)
                            if (durationLabel.isNotBlank()) add(durationLabel)
                        }.joinToString(", ")
                        if (tail.isNotBlank()) {
                            Text(
                                text = if (artistName.isNotBlank()) "• $tail" else tail,
                                color = RadioTextMuted,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    // Spotify action bar (left: Green Play Circle, Shuffle, (+) Save, ••• More | right: Mode toggle)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val playInteraction = remember { MutableInteractionSource() }
                        val playDesc = stringResource(
                            if (stationIsPlaying) Res.string.ui_pause else Res.string.ui_play
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(52.dp)
                                .pressScale(playInteraction, pressedScale = 0.92f)
                                .clip(CircleShape)
                                .background(SpotifyGreen)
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
                                    color = SpotifyInk,
                                    strokeWidth = 2.2.dp,
                                    modifier = Modifier.size(22.dp)
                                )
                            } else {
                                Icon(
                                    if (stationIsPlaying) PlayModeIcons.Pause else PlayModeIcons.Play,
                                    contentDescription = null,
                                    tint = SpotifyInk,
                                    modifier = Modifier.size(25.dp)
                                )
                            }
                        }

                        Spacer(Modifier.width(12.dp))

                        RadioPlainIcon(
                            icon = UiIcons.Shuffle,
                            description = stringResource(Res.string.ui_shuffle),
                            tint = if (model.radioActive && model.shuffled) SpotifyGreen else RadioTextMuted,
                            enabled = model.radioTracks.size > 1 && !model.radioLoading,
                            size = 40.dp,
                            iconSize = 22.dp,
                            onClick = actions::shuffleRadioStation
                        )

                        Spacer(Modifier.width(6.dp))

                        // Circular (+) Save station as playlist — matches the (+) circle button in screenshot
                        val saveInteraction = remember { MutableInteractionSource() }
                        val saveDesc = stringResource(Res.string.ui_radio_save_playlist)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(30.dp)
                                .pressScale(saveInteraction, pressedScale = 0.9f)
                                .clip(CircleShape)
                                .background(if (model.radioSavedPlaylist) SpotifyGreen else Color.Transparent)
                                .border(
                                    width = 1.6.dp,
                                    color = if (model.radioSavedPlaylist) SpotifyGreen else RadioTextMuted,
                                    shape = CircleShape
                                )
                                .semantics { contentDescription = saveDesc }
                                .clickable(
                                    interactionSource = saveInteraction,
                                    indication = LocalIndication.current,
                                    enabled = model.radioTracks.isNotEmpty() && !model.radioLoading,
                                    onClickLabel = saveDesc,
                                    onClick = actions::saveRadioStationAsPlaylist
                                )
                        ) {
                            Icon(
                                if (model.radioSavedPlaylist) UiIcons.Check else UiIcons.Plus,
                                contentDescription = null,
                                tint = if (model.radioSavedPlaylist) SpotifyInk else RadioTextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        Spacer(Modifier.width(8.dp))

                        RadioPlainIcon(
                            icon = UiIcons.More,
                            description = stringResource(Res.string.ui_more_options),
                            tint = RadioTextMuted,
                            size = 40.dp,
                            iconSize = 21.dp,
                            onClick = { showStationMenu = true }
                        )

                        Spacer(Modifier.weight(1f))

                        // Compact Song/Artist mode switcher on right (mirrors "List" position cleanly)
                        if (model.radioSeedUploader.isNotBlank() || model.uploader.isNotBlank()) {
                            val modeInteraction = remember { MutableInteractionSource() }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier
                                    .pressScale(modeInteraction, pressedScale = 0.94f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(
                                        interactionSource = modeInteraction,
                                        indication = LocalIndication.current,
                                        enabled = !model.radioLoading
                                    ) {
                                        val seedTrack = model.radioTracks.firstOrNull()
                                        if (seedTrack != null) {
                                            actions.openTrackRadioPage(seedTrack, artistMode = !model.radioIsArtist)
                                        } else if (model.radioIsArtist) {
                                            actions.openSongRadioPage()
                                        } else {
                                            actions.openArtistRadioPage()
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = radioTypeLabel,
                                    color = RadioTextMuted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Icon(
                                    PlayModeIcons.Radio,
                                    contentDescription = null,
                                    tint = RadioTextMuted,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    // Column header row matching screenshot: `#   Title` + duration header
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                    ) {
                        Text(
                            text = "#",
                            color = RadioTextMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(26.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = stringResource(Res.string.ui_radio_title_col),
                            color = RadioTextMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HorizontalDivider(color = RadioDivider, thickness = 0.75.dp)
                    Spacer(Modifier.height(4.dp))
                }
            }

            if (model.radioLoading && model.radioTracks.size <= 1) {
                item(key = "radio_loading") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 44.dp)
                    ) {
                        CircularProgressIndicator(
                            color = SpotifyGreen,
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
                            .padding(horizontal = 28.dp, vertical = 44.dp)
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
                        onClick = { actions.playRadioTrack(index) },
                        onMore = { menuTrack = track }
                    )
                }

                item(key = "radio_load_more") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 20.dp)
                    ) {
                        val moreInteraction = remember { MutableInteractionSource() }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .pressScale(moreInteraction, pressedScale = 0.95f)
                                .clip(CircleShape)
                                .border(0.75.dp, RadioBorderSubtle, CircleShape)
                                .clickable(
                                    interactionSource = moreInteraction,
                                    indication = LocalIndication.current,
                                    enabled = !model.radioLoadingMore && !model.radioLoading,
                                    onClickLabel = stringResource(Res.string.ui_radio_load_more),
                                    onClick = actions::loadMoreRadioTracks
                                )
                                .padding(horizontal = 18.dp, vertical = 9.dp)
                        ) {
                            if (model.radioLoadingMore) {
                                CircularProgressIndicator(
                                    color = SpotifyGreen,
                                    strokeWidth = 1.8.dp,
                                    modifier = Modifier.size(14.dp)
                                )
                            } else {
                                Icon(
                                    PlayModeIcons.Radio,
                                    contentDescription = null,
                                    tint = RadioTextPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Text(
                                text = stringResource(Res.string.ui_radio_load_more),
                                color = RadioTextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(Modifier.height(10.dp))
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

        // Collapsing sticky top bar (Back button + faded-in title & green mini Play circle on scroll)
        val topBarBg by animateColorAsState(
            targetValue = if (showCollapsedBar) lerp(heroColor, RadioBg, 0.65f) else Color.Transparent,
            animationSpec = tween(durationMillis = 200),
            label = "radioTopBarBg"
        )
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(topBarBg)
                .statusBarsPadding()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .padding(horizontal = 6.dp)
            ) {
                RadioPlainIcon(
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
                    AnimatedVisibility(
                        visible = showCollapsedBar,
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(140))
                    ) {
                        Text(
                            text = stationName,
                            color = RadioTextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                AnimatedVisibility(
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
                            .background(SpotifyGreen)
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
                            tint = SpotifyInk,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            if (showCollapsedBar) {
                HorizontalDivider(color = RadioDivider, thickness = 0.75.dp)
            }
        }

        // Persistent mini-player bar at bottom returning to Play Mode
        if (model.hasItem) {
            RadioMiniNowPlayingBar(
                model = model,
                onOpenPlayer = actions::closeRadioPage,
                onPlayPause = actions::playPause,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }
    }

    menuTrack?.let { selected ->
        RadioTrackContextSheet(
            track = selected,
            onDismiss = { menuTrack = null },
            onPlayNow = {
                val idx = model.radioTracks.indexOfFirst { it.url == selected.url }
                if (idx >= 0) actions.playRadioTrack(idx)
            },
            onAddToQueue = { actions.enqueueRadioTrack(selected) },
            onGoToSongRadio = { actions.openTrackRadioPage(selected, artistMode = false) },
            onGoToArtistRadio = { actions.openTrackRadioPage(selected, artistMode = true) },
            onGoToArtist = { actions.openTrackArtist(selected) },
            onShare = { actions.shareRadioTrack(selected) }
        )
    }

    if (showStationMenu) {
        RadioStationMenuSheet(
            model = model,
            actions = actions,
            onDismiss = { showStationMenu = false }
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
        animationSpec = tween(durationMillis = 600),
        label = "radioHeroColor"
    ).value
}

@Composable
private fun RadioPlainIcon(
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
    onClick: () -> Unit,
    onMore: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (isCurrent) RadioRowActiveBg else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(start = 12.dp, end = 2.dp, top = 10.dp, bottom = 10.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.width(26.dp)
        ) {
            if (isCurrent) {
                Icon(
                    if (isPlaying) PlayModeIcons.Radio else PlayModeIcons.Play,
                    contentDescription = null,
                    tint = SpotifyGreen,
                    modifier = Modifier.size(15.dp)
                )
            } else {
                Text(
                    text = index.toString(),
                    color = RadioTextMuted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Normal,
                    textAlign = TextAlign.Center
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = track.title.ifBlank { track.url },
                color = if (isCurrent) SpotifyGreen else RadioTextPrimary,
                fontSize = 15.sp,
                lineHeight = 19.sp,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (track.uploader.isNotBlank()) {
                Spacer(Modifier.height(1.dp))
                Text(
                    text = track.uploader,
                    color = RadioTextMuted,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (track.durationSeconds > 0L) {
            Spacer(Modifier.width(10.dp))
            Text(
                text = formatRadioTrackDuration(track.durationSeconds),
                color = RadioTextMuted,
                fontSize = 13.sp
            )
        }
        RadioPlainIcon(
            icon = UiIcons.More,
            description = stringResource(Res.string.ui_more_options),
            tint = RadioTextMuted,
            size = 38.dp,
            iconSize = 18.dp,
            onClick = onMore
        )
    }
}

@Composable
private fun RadioMiniNowPlayingBar(
    model: PlayModeUiModel,
    onOpenPlayer: () -> Unit,
    onPlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val barInteraction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(10.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(RadioMiniBarBg)
            .border(0.75.dp, RadioDivider, shape)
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
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFF282828))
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
        RadioPlainIcon(
            icon = if (model.playing) PlayModeIcons.Pause else PlayModeIcons.Play,
            description = stringResource(if (model.playing) Res.string.ui_pause else Res.string.ui_play),
            tint = RadioTextPrimary,
            size = 42.dp,
            iconSize = 20.dp,
            onClick = onPlayPause
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RadioTrackContextSheet(
    track: PlayModeRadioTrack,
    onDismiss: () -> Unit,
    onPlayNow: () -> Unit,
    onAddToQueue: () -> Unit,
    onGoToSongRadio: () -> Unit,
    onGoToArtistRadio: () -> Unit,
    onGoToArtist: () -> Unit,
    onShare: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = RadioMenuBg,
        contentColor = RadioTextPrimary,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(RadioMenuHandle)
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
                        .size(44.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF333333))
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
                        fontSize = 15.sp,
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
            HorizontalDivider(color = RadioDivider, thickness = 0.75.dp)
            Spacer(Modifier.height(4.dp))
            RadioMenuOption(
                icon = UiIcons.Play,
                label = stringResource(Res.string.ui_radio_play_now),
                tint = RadioTextPrimary,
                onClick = { onDismiss(); onPlayNow() }
            )
            RadioMenuOption(
                icon = UiIcons.AddToQueue,
                label = stringResource(Res.string.ui_add_to_queue),
                tint = RadioTextPrimary,
                onClick = { onDismiss(); onAddToQueue() }
            )
            RadioMenuOption(
                icon = PlayModeIcons.Radio,
                label = stringResource(Res.string.ui_go_to_song_radio),
                tint = SpotifyGreen,
                onClick = { onDismiss(); onGoToSongRadio() }
            )
            if (track.uploader.isNotBlank()) {
                RadioMenuOption(
                    icon = PlayModeIcons.Radio,
                    label = stringResource(Res.string.ui_go_to_artist_radio),
                    tint = RadioTextPrimary,
                    onClick = { onDismiss(); onGoToArtistRadio() }
                )
            }
            if (!track.uploaderUrl.isNullOrBlank()) {
                RadioMenuOption(
                    icon = UiIcons.Person,
                    label = stringResource(Res.string.ui_go_to_artist),
                    tint = RadioTextPrimary,
                    onClick = { onDismiss(); onGoToArtist() }
                )
            }
            RadioMenuOption(
                icon = UiIcons.Share,
                label = stringResource(Res.string.ui_share),
                tint = RadioTextPrimary,
                onClick = { onDismiss(); onShare() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RadioStationMenuSheet(
    model: PlayModeUiModel,
    actions: PlayModeActions,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = RadioMenuBg,
        contentColor = RadioTextPrimary,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(RadioMenuHandle)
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
            if (model.radioSeedUploader.isNotBlank() || model.uploader.isNotBlank()) {
                RadioMenuOption(
                    icon = PlayModeIcons.Radio,
                    label = stringResource(
                        if (model.radioIsArtist) {
                            Res.string.ui_switch_to_song_radio
                        } else {
                            Res.string.ui_switch_to_artist_radio
                        }
                    ),
                    tint = RadioTextPrimary,
                    onClick = {
                        onDismiss()
                        val seedTrack = model.radioTracks.firstOrNull()
                        if (seedTrack != null) {
                            actions.openTrackRadioPage(seedTrack, artistMode = !model.radioIsArtist)
                        } else if (model.radioIsArtist) {
                            actions.openSongRadioPage()
                        } else {
                            actions.openArtistRadioPage()
                        }
                    }
                )
            }
            RadioMenuOption(
                icon = PlayModeIcons.Replay,
                label = stringResource(Res.string.ui_refresh_radio),
                tint = RadioTextPrimary,
                onClick = {
                    onDismiss()
                    actions.refreshRadioStation()
                }
            )
            RadioMenuOption(
                icon = UiIcons.Plus,
                label = stringResource(Res.string.ui_radio_save_playlist),
                tint = RadioTextPrimary,
                onClick = {
                    onDismiss()
                    actions.saveRadioStationAsPlaylist()
                }
            )
            if (model.radioActive) {
                RadioMenuOption(
                    icon = UiIcons.Close,
                    label = stringResource(Res.string.ui_stop_radio),
                    tint = RadioTextMuted,
                    onClick = {
                        onDismiss()
                        actions.stopRadio()
                    }
                )
            }
        }
    }
}

@Composable
private fun RadioMenuOption(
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
            .clip(RoundedCornerShape(8.dp))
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
