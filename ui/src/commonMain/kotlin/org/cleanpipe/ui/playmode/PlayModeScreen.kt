package org.cleanpipe.ui.playmode

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import org.cleanpipe.ui.components.InfoboxDoodle
import org.cleanpipe.ui.components.MotionSpecs
import org.cleanpipe.ui.components.TextPromptDialog
import org.cleanpipe.ui.components.pressScale
import org.cleanpipe.ui.theme.UiScreenTheme
import org.cleanpipe.ui.theme.UiTheme
import androidx.compose.ui.graphics.lerp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.cleanpipe.ui.Formats
import org.cleanpipe.ui.platform.loadAmbientColor
import org.cleanpipe.ui.resources.Res
import org.cleanpipe.ui.resources.ui_add_to_loved
import org.cleanpipe.ui.resources.ui_add_to_playlist
import org.cleanpipe.ui.resources.ui_add_to_queue
import org.cleanpipe.ui.resources.ui_about_channel
import org.cleanpipe.ui.resources.ui_always_on
import org.cleanpipe.ui.resources.ui_audio_output
import org.cleanpipe.ui.resources.ui_back
import org.cleanpipe.ui.resources.ui_choose_playlist
import org.cleanpipe.ui.resources.ui_choose_playlist_to_save
import org.cleanpipe.ui.resources.ui_choose_speed
import org.cleanpipe.ui.resources.ui_close_and_stop
import org.cleanpipe.ui.resources.ui_create
import org.cleanpipe.ui.resources.ui_create_playlist
import org.cleanpipe.ui.resources.ui_empty_play_mode
import org.cleanpipe.ui.resources.ui_go_to_artist
import org.cleanpipe.ui.resources.ui_go_to_artist_radio
import org.cleanpipe.ui.resources.ui_go_to_queue
import org.cleanpipe.ui.resources.ui_go_to_song_radio
import org.cleanpipe.ui.resources.ui_jam_added_by
import org.cleanpipe.ui.resources.ui_jam_live_header
import org.cleanpipe.ui.resources.ui_jam_move_down
import org.cleanpipe.ui.resources.ui_jam_move_up
import org.cleanpipe.ui.resources.ui_jam_reconnecting_header
import org.cleanpipe.ui.resources.ui_jam_reconnecting_in
import org.cleanpipe.ui.resources.ui_jam_start_action
import org.cleanpipe.ui.resources.ui_live_jam
import org.cleanpipe.ui.resources.ui_lyrics
import org.cleanpipe.ui.resources.ui_lyrics_error
import org.cleanpipe.ui.resources.ui_lyrics_idle
import org.cleanpipe.ui.resources.ui_lyrics_instrumental
import org.cleanpipe.ui.resources.ui_lyrics_loading
import org.cleanpipe.ui.resources.ui_lyrics_not_found
import org.cleanpipe.ui.resources.ui_loading_suggestions
import org.cleanpipe.ui.resources.ui_more_like_this
import org.cleanpipe.ui.resources.ui_more_options
import org.cleanpipe.ui.resources.ui_new_playlist
import org.cleanpipe.ui.resources.ui_next
import org.cleanpipe.ui.resources.ui_no_playlists
import org.cleanpipe.ui.resources.ui_now_playing
import org.cleanpipe.ui.resources.ui_open_playlist
import org.cleanpipe.ui.resources.ui_pause
import org.cleanpipe.ui.resources.ui_play
import org.cleanpipe.ui.resources.ui_playback_position
import org.cleanpipe.ui.resources.ui_play_as_video
import org.cleanpipe.ui.resources.ui_playback_speed
import org.cleanpipe.ui.resources.ui_playing_from_queue
import org.cleanpipe.ui.resources.ui_playing_from_radio
import org.cleanpipe.ui.resources.ui_playlist_name
import org.cleanpipe.ui.resources.ui_previous
import org.cleanpipe.ui.resources.ui_queue
import org.cleanpipe.ui.resources.ui_queue_empty
import org.cleanpipe.ui.resources.ui_radio
import org.cleanpipe.ui.resources.ui_radio_endless_hint
import org.cleanpipe.ui.resources.ui_related_to_current_track
import org.cleanpipe.ui.resources.ui_remove_from_loved
import org.cleanpipe.ui.resources.ui_remove_from_queue
import org.cleanpipe.ui.resources.ui_repeat
import org.cleanpipe.ui.resources.ui_repeat_one
import org.cleanpipe.ui.resources.ui_replay
import org.cleanpipe.ui.resources.ui_retry
import org.cleanpipe.ui.resources.ui_save_to_playlist
import org.cleanpipe.ui.resources.ui_settings
import org.cleanpipe.ui.resources.ui_share
import org.cleanpipe.ui.resources.ui_shuffle
import org.cleanpipe.ui.resources.ui_starting_radio
import org.cleanpipe.ui.resources.ui_stop_radio
import org.cleanpipe.ui.resources.ui_subscribers
import org.cleanpipe.ui.resources.ui_tracks
import org.cleanpipe.ui.resources.ui_up_next
import org.cleanpipe.ui.resources.ui_view_channel
import org.cleanpipe.ui.theme.UiIcons
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

val PlayModeAccent = Color(0xFFFFFFFF)

/** The dark glyph color drawn on the accent's white surfaces. */
val PlayModeInk = Color(0xFF000000)

private val SpotifyGreen = Color(0xFF1ED760)
private val BackgroundTop = Color(0xFF3A2B20)
private val BackgroundMid = Color(0xFF181818)
private val BackgroundBottom = Color(0xFF0E0E0E)
private val TextPrimary = Color(0xFFFFFFFF)
private val Muted = Color(0xFFB3B3B3)
private val TrackIdle = Color(0x3DFFFFFF)
private val Surface = Color(0xFF282828)
private val DetailsBackground = Color(0xFF121212)
private val MiniHeaderBackground = Color(0xF8121212)
private val CardSurface = Color(0xFF1E1E1E)
private val SheetBackground = Color(0xFF1C1C1C)
private val SheetHandle = Color(0xFF666666)
private val SwitchTrack = Color(0xFF3E3E3E)
private val BorderHairline = Color(0x18FFFFFF)
private val BorderSubtle = Color(0x28FFFFFF)
private val BorderFocused = Color(0x4DFFFFFF)
private val Divider = BorderHairline

private val SpeedOptions = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

private enum class Sheet { NONE, OPTIONS, SPEED, QUEUE, PLAYLISTS, LYRICS }
private enum class PlaylistMode { OPEN, SAVE }

/**
 * Samples the dominant color of the artwork and clamps it into a dark warm range, so the top of
 * the ambient gradient follows the artwork without ever getting too bright or too vivid.
 */
@Composable
private fun rememberAmbientColor(url: String?): Color {
    var sampled by remember(url) { mutableStateOf<Color?>(null) }
    val context = LocalPlatformContext.current
    LaunchedEffect(url) {
        if (url.isNullOrBlank()) return@LaunchedEffect
        sampled = withContext(Dispatchers.Default) {
            loadAmbientColor(context, url)
        }
    }
    return animateColorAsState(
        targetValue = sampled ?: BackgroundTop,
        animationSpec = tween(durationMillis = 700),
        label = "playModeAmbient"
    ).value
}

@Composable
fun PlayModeScreen(model: PlayModeUiModel, actions: PlayModeActions, accent: Color = PlayModeAccent) {
    var sheet by remember { mutableStateOf(Sheet.NONE) }
    var playlistMode by remember { mutableStateOf(PlaylistMode.OPEN) }
    var showCreatePlaylist by rememberSaveable { mutableStateOf(false) }

    val openPlaylists: (PlaylistMode) -> Unit = { mode ->
        playlistMode = mode
        actions.loadPlaylists(mode == PlaylistMode.SAVE)
        sheet = Sheet.PLAYLISTS
    }
    val ambientColor = rememberAmbientColor(model.thumbnailUrl)
    val effectiveAccent = accent
    val topGradient = lerp(ambientColor, Color(0xFF121212), 0.14f)
    val midGradient = lerp(ambientColor, BackgroundMid, 0.70f)

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to topGradient,
                    0.56f to midGradient,
                    1f to BackgroundBottom
                )
            )
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            if (maxWidth > maxHeight) {
                Landscape(
                    model = model,
                    actions = actions,
                    accent = effectiveAccent,
                    onOptions = { sheet = Sheet.OPTIONS },
                    onQueue = { sheet = Sheet.QUEUE },
                    onLyrics = { sheet = Sheet.LYRICS },
                    onOpenPlaylist = { openPlaylists(PlaylistMode.OPEN) },
                    onSave = { openPlaylists(PlaylistMode.SAVE) }
                )
            } else {
                Portrait(
                    model = model,
                    actions = actions,
                    accent = effectiveAccent,
                    onOptions = { sheet = Sheet.OPTIONS },
                    onQueue = { sheet = Sheet.QUEUE },
                    onLyrics = { sheet = Sheet.LYRICS },
                    onOpenPlaylist = { openPlaylists(PlaylistMode.OPEN) },
                    onSave = { openPlaylists(PlaylistMode.SAVE) }
                )
            }
        }
    }

    when (sheet) {
        Sheet.NONE -> Unit
        Sheet.OPTIONS -> OptionsSheet(
            model = model,
            actions = actions,
            onDismiss = { sheet = Sheet.NONE },
            onSpeed = { sheet = Sheet.SPEED },
            onDetails = {
                sheet = Sheet.NONE
                actions.openDetails()
            },
            onSave = { openPlaylists(PlaylistMode.SAVE) },
            onOpenPlaylist = { openPlaylists(PlaylistMode.OPEN) },
            onQueue = { sheet = Sheet.QUEUE }
        )
        Sheet.SPEED -> SpeedSheet(
            model = model,
            actions = actions,
            accent = effectiveAccent,
            onDismiss = { sheet = Sheet.NONE }
        )
        Sheet.QUEUE -> QueueSheet(
            model = model,
            actions = actions,
            accent = effectiveAccent,
            onDismiss = { sheet = Sheet.NONE }
        )
        Sheet.PLAYLISTS -> PlaylistsSheet(
            model = model,
            actions = actions,
            accent = effectiveAccent,
            forSaving = playlistMode == PlaylistMode.SAVE,
            onDismiss = { sheet = Sheet.NONE },
            onNewPlaylist = {
                sheet = Sheet.NONE
                showCreatePlaylist = true
            }
        )
        Sheet.LYRICS -> LyricsSheet(
            model = model,
            actions = actions,
            accent = effectiveAccent,
            ambientColor = ambientColor,
            onDismiss = { sheet = Sheet.NONE }
        )
    }

    if (showCreatePlaylist) {
        CreatePlaylistDialog(
            accent = effectiveAccent,
            onDismiss = { showCreatePlaylist = false },
            onCreate = { name ->
                actions.createPlaylist(name)
                showCreatePlaylist = false
            }
        )
    }
}

@Composable
private fun Portrait(
    model: PlayModeUiModel,
    actions: PlayModeActions,
    accent: Color,
    onOptions: () -> Unit,
    onQueue: () -> Unit,
    onLyrics: () -> Unit,
    onOpenPlaylist: () -> Unit,
    onSave: () -> Unit
) {
    val ambientColor = rememberAmbientColor(model.thumbnailUrl)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pageHeight = maxHeight
        val pageHeightPx = with(LocalDensity.current) { pageHeight.toPx() }
        val scrollState = rememberScrollState()
        val showMiniPlayer by remember(scrollState, pageHeightPx) {
            derivedStateOf { scrollState.value > pageHeightPx * 0.62f }
        }
        LaunchedEffect(model.trackUrl) { scrollState.scrollTo(0) }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .height(pageHeight)
            ) {
                Header(model, actions, onOptions)
                if (model.hasItem) {
                    // Spotify hero square album artwork centerpiece
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 14.dp)
                    ) {
                        Artwork(
                            model = model,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f),
                            cornerRadius = 8.dp
                        )
                    }
                    TrackMetadata(model, actions, onSave, horizontalPadding = 24.dp)
                    Seek(model, accent = accent, onSeek = actions::seekTo, horizontalPadding = 24.dp, topPadding = 16.dp)
                    Controls(model, actions, accent, horizontalPadding = 24.dp)
                    PlayerFooter(model, actions, onQueue, onLyrics)
                    Spacer(Modifier.height(10.dp))
                } else {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Empty(onOpenPlaylist, Modifier.fillMaxWidth())
                    }
                }
            }
            if (model.hasItem) {
                DetailsContent(model, actions, ambientColor, onLyrics)
            }
        }
        AnimatedVisibility(
            visible = showMiniPlayer && model.hasItem,
            enter = fadeIn(MotionSpecs.stateFade(160)) + slideInVertically(MotionSpecs.snappySpring()) { -it / 2 },
            exit = fadeOut(MotionSpecs.stateFade(120)) + slideOutVertically { -it / 2 }
        ) {
            MiniPlayerHeader(model, actions)
        }
    }
}

@Composable
private fun MiniPlayerHeader(
    model: PlayModeUiModel,
    actions: PlayModeActions
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MiniHeaderBackground)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Surface)
            ) {
                if (model.thumbnailUrl != null) {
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
                    model.title,
                    color = TextPrimary,
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (model.uploader.isNotBlank()) {
                    Text(
                        model.uploader,
                        color = Muted,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            IconAction(
                icon = if (model.loved) PlayModeIcons.HeartFilled else PlayModeIcons.Heart,
                description = stringResource(if (model.loved) Res.string.ui_remove_from_loved else Res.string.ui_add_to_loved),
                tint = if (model.loved) SpotifyGreen else TextPrimary,
                onClick = actions::toggleLoved,
                size = 38.dp,
                iconSize = 22.dp
            )
            Spacer(Modifier.width(4.dp))
            if (model.buffering && !model.playing) {
                Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        color = TextPrimary,
                        strokeWidth = 2.2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                IconAction(
                    icon = when {
                        model.ended -> PlayModeIcons.Replay
                        model.playing -> PlayModeIcons.Pause
                        else -> PlayModeIcons.Play
                    },
                    description = stringResource(
                        when {
                            model.ended -> Res.string.ui_replay
                            model.playing -> Res.string.ui_pause
                            else -> Res.string.ui_play
                        }
                    ),
                    tint = TextPrimary,
                    onClick = actions::playPause,
                    size = 40.dp,
                    iconSize = 24.dp
                )
            }
        }
        HorizontalDivider(color = BorderHairline, thickness = 0.75.dp)
    }
}

@Composable
private fun Landscape(
    model: PlayModeUiModel,
    actions: PlayModeActions,
    accent: Color,
    onOptions: () -> Unit,
    onQueue: () -> Unit,
    onLyrics: () -> Unit,
    onOpenPlaylist: () -> Unit,
    onSave: () -> Unit
) {
    val ambientColor = rememberAmbientColor(model.thumbnailUrl)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pageWidth = maxWidth
        val pageHeight = maxHeight
        val scrollState = rememberScrollState()
        LaunchedEffect(model.trackUrl) { scrollState.scrollTo(0) }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .height(pageHeight)
            ) {
                Header(model, actions, onOptions)
                if (model.hasItem) {
                    Row(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.weight(0.75f).fillMaxHeight(),
                            contentAlignment = Alignment.Center
                        ) {
                            Artwork(model, Modifier.size(minOf(pageWidth, pageHeight) * 0.58f), cornerRadius = 8.dp)
                        }
                        Spacer(Modifier.width(24.dp))
                        Column(Modifier.weight(1f)) {
                            TrackMetadata(
                                model = model,
                                actions = actions,
                                onSave = onSave,
                                horizontalPadding = 0.dp
                            )
                            Seek(model, accent = accent, onSeek = actions::seekTo, horizontalPadding = 0.dp, topPadding = 12.dp)
                            Controls(model, actions, accent, horizontalPadding = 0.dp)
                        }
                    }
                    PlayerFooter(model, actions, onQueue, onLyrics)
                } else {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Empty(onOpenPlaylist, Modifier.fillMaxWidth())
                    }
                }
            }
            if (model.hasItem) {
                DetailsContent(model, actions, ambientColor, onLyrics)
            }
        }
    }
}

@Composable
private fun Header(
    model: PlayModeUiModel,
    actions: PlayModeActions,
    onOptions: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconAction(
            icon = PlayModeIcons.ChevronDown,
            description = stringResource(Res.string.ui_back),
            tint = TextPrimary,
            onClick = actions::close,
            size = 44.dp,
            iconSize = 25.dp
        )
        Column(
            Modifier
                .weight(1f)
                .clickable(enabled = model.jamActive || model.radioActive) {
                    if (model.jamActive) actions.openJamSheet() else actions.openSongRadioPage()
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val headerLabel = when {
                model.jamActive && model.jamReconnecting && model.jamReconnectCountdownSec > 0 ->
                    stringResource(Res.string.ui_jam_reconnecting_in, model.jamReconnectCountdownSec)
                model.jamActive && model.jamReconnecting ->
                    stringResource(Res.string.ui_jam_reconnecting_header)
                model.jamActive -> stringResource(
                    Res.string.ui_jam_live_header,
                    model.jamParticipants.size.coerceAtLeast(1)
                )
                model.radioLoading -> stringResource(Res.string.ui_starting_radio)
                model.radioActive -> stringResource(Res.string.ui_playing_from_radio)
                model.queueTitle.isBlank() -> stringResource(Res.string.ui_now_playing)
                else -> stringResource(Res.string.ui_playing_from_queue)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (model.jamActive) {
                    Box(
                        Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                if (model.jamReconnecting) Color(0xFFF59E0B) else SpotifyGreen
                            )
                    )
                } else if (model.radioActive || model.radioLoading) {
                    Icon(
                        PlayModeIcons.Radio,
                        contentDescription = null,
                        tint = SpotifyGreen,
                        modifier = Modifier.size(13.dp)
                    )
                }
                Text(
                    headerLabel.uppercase(),
                    color = TextPrimary.copy(alpha = if (model.jamActive || model.radioActive) 0.90f else 0.72f),
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.1.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
            val headerTitle = when {
                model.jamActive && model.jamRoomCode.isNotBlank() -> model.jamRoomCode
                model.radioActive && model.radioStationName.isNotBlank() -> model.radioStationName
                else -> model.queueTitle
            }
            if (headerTitle.isNotBlank()) {
                Text(
                    headerTitle,
                    color = TextPrimary,
                    fontSize = 13.5.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
        IconAction(
            icon = PlayModeIcons.MoreHoriz,
            description = stringResource(Res.string.ui_more_options),
            tint = TextPrimary,
            onClick = onOptions,
            size = 44.dp,
            iconSize = 23.dp
        )
    }
}

@Composable
private fun Artwork(model: PlayModeUiModel, modifier: Modifier, cornerRadius: Dp = 8.dp) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier
            .shadow(18.dp, shape, ambientColor = Color.Black.copy(alpha = 0.65f), spotColor = Color.Black.copy(alpha = 0.75f))
            .clip(shape)
            .background(Surface)
    ) {
        if (model.thumbnailUrl != null) {
            AsyncImage(
                model = model.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                PlayModeIcons.Play,
                contentDescription = null,
                tint = TextPrimary.copy(alpha = 0.22f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(48.dp)
            )
        }
        if (model.buffering) {
            CircularProgressIndicator(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(30.dp),
                color = TextPrimary,
                strokeWidth = 2.5.dp
            )
        }
    }
}

@Composable
private fun TrackMetadata(
    model: PlayModeUiModel,
    actions: PlayModeActions,
    onSave: () -> Unit,
    horizontalPadding: Dp
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            Modifier
                .weight(1f)
                .clickable(enabled = model.channel?.url?.isNotBlank() == true) {
                    actions.openChannel()
                }
        ) {
            Text(
                model.title,
                color = TextPrimary,
                fontSize = 22.sp,
                lineHeight = 27.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (model.uploader.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    model.uploader,
                    color = Muted,
                    fontSize = 15.5.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        IconAction(
            icon = PlayModeIcons.Plus,
            description = stringResource(Res.string.ui_save_to_playlist),
            tint = TextPrimary.copy(alpha = 0.88f),
            onClick = onSave,
            size = 40.dp,
            iconSize = 22.dp
        )
        IconAction(
            icon = if (model.loved) PlayModeIcons.HeartFilled else PlayModeIcons.Heart,
            description = stringResource(
                if (model.loved) Res.string.ui_remove_from_loved else Res.string.ui_add_to_loved
            ),
            tint = if (model.loved) SpotifyGreen else TextPrimary,
            onClick = actions::toggleLoved,
            size = 42.dp,
            iconSize = 25.dp
        )
    }
}

@Composable
private fun Seek(
    model: PlayModeUiModel,
    accent: Color,
    onSeek: (Long) -> Unit,
    horizontalPadding: Dp,
    topPadding: Dp
) {
    var scrubPositionMs by remember { mutableStateOf<Long?>(null) }
    var showRemaining by rememberSaveable { mutableStateOf(true) }
    val shownPositionMs = scrubPositionMs ?: model.positionMs
    val remainingSeconds = ((model.durationMs - shownPositionMs).coerceAtLeast(0L)) / 1000L
    val rightLabel = if (showRemaining && model.durationMs > 0L) {
        "-${Formats.duration(remainingSeconds)}"
    } else {
        Formats.duration(model.durationMs / 1000L)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = horizontalPadding, end = horizontalPadding, top = topPadding)
    ) {
        PlayModeSeekBar(
            positionMs = model.positionMs,
            durationMs = model.durationMs,
            accent = accent,
            onScrubbing = { scrubPositionMs = it },
            onSeek = { targetMs ->
                scrubPositionMs = null
                onSeek(targetMs)
            },
            modifier = Modifier.fillMaxWidth()
        )
        Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
            Text(
                Formats.duration(shownPositionMs / 1000L),
                color = Muted,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.weight(1f))
            Text(
                rightLabel,
                color = Muted,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showRemaining = !showRemaining }
            )
        }
    }
}

@Composable
private fun PlayModeSeekBar(
    positionMs: Long,
    durationMs: Long,
    accent: Color,
    onScrubbing: (Long?) -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var draggingFraction by remember { mutableStateOf<Float?>(null) }
    var widthPx by remember { mutableStateOf(0f) }
    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestOnScrubbing by rememberUpdatedState(onScrubbing)
    val latestOnSeek by rememberUpdatedState(onSeek)
    val playbackFraction = if (durationMs > 0) {
        (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val fraction = draggingFraction ?: playbackFraction
    val positionLabel = stringResource(Res.string.ui_playback_position)

    Canvas(
        modifier
            .fillMaxWidth()
            .height(26.dp)
            .onSizeChanged { widthPx = it.width.toFloat() }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val totalMs = latestDurationMs
                    if (totalMs > 0L && widthPx > 0f) {
                        val f = (offset.x / widthPx).coerceIn(0f, 1f)
                        latestOnSeek((f * totalMs).toLong())
                    }
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val totalMs = latestDurationMs
                        if (totalMs > 0L && widthPx > 0f) {
                            val f = (offset.x / widthPx).coerceIn(0f, 1f)
                            draggingFraction = f
                            latestOnScrubbing((f * totalMs).toLong())
                        }
                    },
                    onHorizontalDrag = { change, _ ->
                        val totalMs = latestDurationMs
                        if (totalMs > 0L && widthPx > 0f) {
                            change.consume()
                            val f = (change.position.x / widthPx).coerceIn(0f, 1f)
                            draggingFraction = f
                            latestOnScrubbing((f * totalMs).toLong())
                        }
                    },
                    onDragEnd = {
                        val finalFraction = draggingFraction
                        draggingFraction = null
                        val totalMs = latestDurationMs
                        if (finalFraction != null && totalMs > 0L) {
                            latestOnSeek((finalFraction * totalMs).toLong())
                        } else {
                            latestOnScrubbing(null)
                        }
                    },
                    onDragCancel = {
                        draggingFraction = null
                        latestOnScrubbing(null)
                    }
                )
            }
            .semantics {
                contentDescription = positionLabel
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
            }
    ) {
        if (size.width <= 0f) return@Canvas
        val trackHeight = if (draggingFraction != null) 4.5.dp.toPx() else 3.dp.toPx()
        val centerY = size.height / 2f
        val radius = trackHeight / 2f
        drawRoundRect(
            color = TrackIdle,
            topLeft = Offset(0f, centerY - radius),
            size = Size(size.width, trackHeight),
            cornerRadius = CornerRadius(radius, radius)
        )
        if (fraction > 0f) {
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(0f, centerY - radius),
                size = Size(size.width * fraction, trackHeight),
                cornerRadius = CornerRadius(radius, radius)
            )
        }
        val thumbRadius = if (draggingFraction != null) 7.dp.toPx() else 5.5.dp.toPx()
        val minThumbX = thumbRadius.coerceAtMost(size.width / 2f)
        val maxThumbX = (size.width - thumbRadius).coerceAtLeast(minThumbX)
        drawCircle(
            color = Color.White,
            radius = thumbRadius,
            center = Offset(
                (size.width * fraction).coerceIn(minThumbX, maxThumbX),
                centerY
            )
        )
    }
}

@Composable
private fun Controls(
    model: PlayModeUiModel,
    actions: PlayModeActions,
    accent: Color,
    horizontalPadding: Dp
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .padding(top = 12.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        ControlButton(
            icon = PlayModeIcons.Shuffle,
            description = stringResource(Res.string.ui_shuffle),
            tint = if (model.shuffled) SpotifyGreen else TextPrimary.copy(alpha = 0.90f),
            active = model.shuffled,
            onClick = actions::toggleShuffle
        )
        IconAction(
            icon = PlayModeIcons.Previous,
            description = stringResource(Res.string.ui_previous),
            tint = TextPrimary,
            onClick = actions::previous,
            size = 48.dp,
            iconSize = 32.dp
        )
        PlayPauseButton(model, actions, accent)
        IconAction(
            icon = PlayModeIcons.Next,
            description = stringResource(Res.string.ui_next),
            tint = TextPrimary,
            onClick = actions::next,
            size = 48.dp,
            iconSize = 32.dp
        )
        ControlButton(
            icon = if (model.repeatMode == PlayModeRepeat.ONE) {
                PlayModeIcons.RepeatOne
            } else {
                PlayModeIcons.Repeat
            },
            description = stringResource(
                if (model.repeatMode == PlayModeRepeat.ONE) {
                    Res.string.ui_repeat_one
                } else {
                    Res.string.ui_repeat
                }
            ),
            tint = if (model.repeatMode == PlayModeRepeat.OFF) TextPrimary.copy(alpha = 0.90f) else SpotifyGreen,
            active = model.repeatMode != PlayModeRepeat.OFF,
            onClick = actions::cycleRepeat
        )
    }
}

@Composable
private fun PlayPauseButton(
    model: PlayModeUiModel,
    actions: PlayModeActions,
    accent: Color
) {
    val description = stringResource(
        when {
            model.ended -> Res.string.ui_replay
            model.playing -> Res.string.ui_pause
            else -> Res.string.ui_play
        }
    )
    val interaction = remember { MutableInteractionSource() }

    Box(
        Modifier
            .size(66.dp)
            .pressScale(interaction, pressedScale = 0.92f)
            .clip(CircleShape)
            .background(Color.White)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClickLabel = description,
                onClick = actions::playPause
            ),
        contentAlignment = Alignment.Center
    ) {
        if (model.buffering && !model.playing) {
            CircularProgressIndicator(
                modifier = Modifier.size(26.dp),
                color = Color.Black,
                strokeWidth = 2.5.dp
            )
        } else {
            Icon(
                when {
                    model.ended -> PlayModeIcons.Replay
                    model.playing -> PlayModeIcons.Pause
                    else -> PlayModeIcons.Play
                },
                contentDescription = description,
                tint = Color.Black,
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

@Composable
private fun ControlButton(
    icon: ImageVector,
    description: String,
    tint: Color,
    active: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }

    Box(
        Modifier
            .size(44.dp)
            .pressScale(interaction, pressedScale = 0.90f)
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClickLabel = description,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = tint,
            modifier = Modifier
                .size(23.dp)
                .offset(y = if (active) (-2).dp else 0.dp)
        )
        if (active) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp)
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(tint)
            )
        }
    }
}

@Composable
private fun IconAction(
    icon: ImageVector,
    description: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    enabled: Boolean = true
) {
    val interaction = remember { MutableInteractionSource() }

    Box(
        modifier
            .size(size)
            .pressScale(interaction, pressedScale = 0.90f, enabled = enabled)
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                onClickLabel = description,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = tint.copy(alpha = if (enabled) 1f else 0.4f),
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun PlayerFooter(
    model: PlayModeUiModel,
    actions: PlayModeActions,
    onQueue: () -> Unit,
    onLyrics: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconAction(
            icon = PlayModeIcons.Cast,
            description = stringResource(Res.string.ui_audio_output),
            tint = TextPrimary.copy(alpha = 0.92f),
            onClick = actions::openOutput,
            size = 42.dp,
            iconSize = 21.dp
        )
        IconAction(
            icon = PlayModeIcons.Jam,
            description = stringResource(Res.string.ui_live_jam),
            tint = if (model.jamActive) SpotifyGreen else TextPrimary.copy(alpha = 0.88f),
            onClick = actions::openJamSheet,
            size = 42.dp,
            iconSize = 21.dp
        )
        Spacer(Modifier.weight(1f))
        IconAction(
            icon = PlayModeIcons.Lyrics,
            description = stringResource(Res.string.ui_lyrics),
            tint = TextPrimary.copy(alpha = 0.92f),
            onClick = onLyrics,
            size = 42.dp,
            iconSize = 21.dp
        )
        IconAction(
            icon = PlayModeIcons.Share,
            description = stringResource(Res.string.ui_share),
            tint = TextPrimary.copy(alpha = 0.92f),
            onClick = actions::share,
            size = 42.dp,
            iconSize = 21.dp
        )
        IconAction(
            icon = PlayModeIcons.Queue,
            description = stringResource(Res.string.ui_up_next),
            tint = TextPrimary.copy(alpha = 0.92f),
            onClick = onQueue,
            size = 42.dp,
            iconSize = 22.dp
        )
    }
}

@Composable
private fun DetailsContent(
    model: PlayModeUiModel,
    actions: PlayModeActions,
    ambientColor: Color,
    onLyrics: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(DetailsBackground)
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
            SpotifyLyricsPreviewCard(
                model = model,
                actions = actions,
                ambientColor = ambientColor,
                onClick = onLyrics
            )
            Spacer(Modifier.height(14.dp))
            ChannelCard(model, actions)
            if (model.suggestionsLoading || model.suggestions.isNotEmpty()) {
                Spacer(Modifier.height(22.dp))
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Text(
                        stringResource(Res.string.ui_more_like_this),
                        color = TextPrimary,
                        fontSize = 17.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        stringResource(Res.string.ui_related_to_current_track),
                        color = Muted,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Spacer(Modifier.height(6.dp))
                if (model.suggestionsLoading) {
                    Row(
                        Modifier.fillMaxWidth().padding(20.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            color = TextPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            stringResource(Res.string.ui_loading_suggestions),
                            color = Muted,
                            fontSize = 13.sp
                        )
                    }
                } else {
                    model.suggestions.forEachIndexed { index, suggestion ->
                        SuggestionRow(suggestion, actions)
                        if (index < model.suggestions.lastIndex) {
                            HorizontalDivider(
                                color = BorderHairline,
                                thickness = 0.75.dp,
                                modifier = Modifier.padding(start = 108.dp, end = 20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotifyLyricsPreviewCard(
    model: PlayModeUiModel,
    actions: PlayModeActions,
    ambientColor: Color,
    onClick: () -> Unit
) {
    LaunchedEffect(model.trackUrl, model.hasItem, model.lyricsStatus) {
        if (model.hasItem &&
            model.trackUrl != null &&
            model.lyricsStatus == PlayModeLyricsStatus.IDLE
        ) {
            actions.loadLyrics()
        }
    }
    val cardColor = lerp(ambientColor, Color(0xFF282828), 0.18f)
    val interaction = remember { MutableInteractionSource() }
    val previewLines = remember(model.lyrics, model.positionMs, model.lyricsStatus) {
        if (model.lyricsStatus != PlayModeLyricsStatus.READY || model.lyrics.isEmpty()) {
            emptyList()
        } else {
            val synced = model.lyrics.firstOrNull()?.let { it.startMs >= 0L } == true
            val startIdx = if (synced) {
                model.lyrics.indexOfLast { it.startMs <= model.positionMs }.coerceAtLeast(0)
            } else {
                0
            }
            model.lyrics.drop(startIdx).filter { it.text.isNotBlank() }.take(4)
        }
    }
    Column(
        modifier = Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .pressScale(interaction, pressedScale = 0.985f)
            .clip(RoundedCornerShape(16.dp))
            .background(cardColor)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClickLabel = stringResource(Res.string.ui_lyrics),
                onClick = onClick
            )
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                stringResource(Res.string.ui_lyrics),
                color = TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.28f))
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Icon(
                    PlayModeIcons.Lyrics,
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(14.dp)
                )
                Icon(
                    UiIcons.Chevron,
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        when {
            previewLines.isNotEmpty() -> {
                previewLines.forEachIndexed { idx, line ->
                    Text(
                        text = line.text,
                        color = if (idx == 0) Color.White else Color.White.copy(alpha = 0.65f),
                        fontSize = 18.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(vertical = 3.dp)
                    )
                }
            }
            model.lyricsStatus == PlayModeLyricsStatus.LOADING -> {
                Text(
                    text = stringResource(Res.string.ui_lyrics_loading),
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            model.lyricsStatus == PlayModeLyricsStatus.INSTRUMENTAL -> {
                Text(
                    text = stringResource(Res.string.ui_lyrics_instrumental),
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            else -> {
                Text(
                    text = stringResource(Res.string.ui_lyrics_idle),
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun ChannelCard(model: PlayModeUiModel, actions: PlayModeActions) {
    val channel = model.channel
    val name = channel?.name?.ifBlank { model.uploader } ?: model.uploader
    val description = channel?.description?.trim().orEmpty()
    val cardShape = RoundedCornerShape(14.dp)
    val channelInteraction = remember { MutableInteractionSource() }
    Column(
        Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .clip(cardShape)
            .background(CardSurface)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(
            stringResource(Res.string.ui_about_channel).uppercase(),
            color = Muted,
            fontSize = 10.5.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.9.sp
        )
        HorizontalDivider(
            color = BorderHairline,
            thickness = 0.75.dp,
            modifier = Modifier.padding(vertical = 8.dp)
        )
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChannelAvatar(channel?.avatarUrl, name)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        name,
                        color = TextPrimary,
                        fontSize = 15.5.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (channel?.verified == true) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            UiIcons.Check,
                            contentDescription = null,
                            tint = TextPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                if (channel != null && channel.subscriberCount >= 0) {
                    Text(
                        pluralStringResource(
                            Res.plurals.ui_subscribers,
                            channel.subscriberCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                            Formats.compactCount(channel.subscriberCount)
                        ),
                        color = Muted,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (channel != null && channel.url.isNotBlank()) {
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .pressScale(channelInteraction, pressedScale = 0.94f)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable(
                            interactionSource = channelInteraction,
                            indication = LocalIndication.current,
                            onClickLabel = stringResource(Res.string.ui_view_channel),
                            onClick = actions::openChannel
                        )
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    Text(
                        stringResource(Res.string.ui_view_channel),
                        color = TextPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
        if (description.isNotBlank()) {
            HorizontalDivider(
                color = BorderHairline,
                thickness = 0.75.dp,
                modifier = Modifier.padding(vertical = 10.dp)
            )
            Text(
                description,
                color = Muted,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ChannelAvatar(url: String?, name: String) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Surface),
        contentAlignment = Alignment.Center
    ) {
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                UiIcons.Person,
                contentDescription = null,
                tint = Muted,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun SuggestionRow(suggestion: PlayModeSuggestion, actions: PlayModeActions) {
    val interaction = remember { MutableInteractionSource() }
    val thumbShape = RoundedCornerShape(6.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .pressScale(interaction, pressedScale = 0.985f)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClickLabel = suggestion.title
            ) { actions.playSuggestion(suggestion) }
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .width(76.dp)
                .height(46.dp)
                .clip(thumbShape)
                .background(Surface)
        ) {
            if (suggestion.thumbnailUrl != null) {
                AsyncImage(
                    model = suggestion.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    PlayModeIcons.Play,
                    contentDescription = null,
                    tint = Muted.copy(alpha = 0.6f),
                    modifier = Modifier.align(Alignment.Center).size(22.dp)
                )
            }
            if (suggestion.durationSeconds > 0) {
                Text(
                    Formats.duration(suggestion.durationSeconds),
                    color = Color.White,
                    fontSize = 9.5.sp,
                    lineHeight = 12.sp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(3.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.Black.copy(alpha = 0.78f))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                suggestion.title,
                color = TextPrimary,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (suggestion.uploader.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    suggestion.uploader,
                    color = Muted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            PlayModeIcons.Play,
            contentDescription = stringResource(Res.string.ui_play),
            tint = TextPrimary.copy(alpha = 0.85f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun Empty(onOpenPlaylist: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f))
        ) {
            Icon(
                PlayModeIcons.Queue,
                contentDescription = null,
                tint = TextPrimary.copy(alpha = 0.82f),
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            stringResource(Res.string.ui_empty_play_mode),
            color = Muted,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onOpenPlaylist,
            colors = ButtonDefaults.buttonColors(
                containerColor = PlayModeAccent,
                contentColor = PlayModeInk
            ),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            shape = CircleShape
        ) {
            Text(stringResource(Res.string.ui_open_playlist), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayModeSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    sheetGesturesEnabled: Boolean = true,
    containerColor: Color = SheetBackground,
    content: @Composable ColumnScope.() -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        // Material3 finishes its own hide animation before invoking this callback. Starting
        // another hide here makes the sheet disappear, rebound, and dismiss a second time.
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = sheetState,
        sheetGesturesEnabled = sheetGesturesEnabled,
        containerColor = containerColor,
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 8.dp, bottom = 4.dp)
                    .size(width = 28.dp, height = 3.dp)
                    .clip(CircleShape)
                    .background(SheetHandle)
            )
        },
        scrimColor = Color.Black.copy(alpha = 0.6f),
        tonalElevation = 0.dp
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 16.dp),
            content = content
        )
    }
}

@Composable
private fun OptionsSheet(
    model: PlayModeUiModel,
    actions: PlayModeActions,
    onDismiss: () -> Unit,
    onSpeed: () -> Unit,
    onDetails: () -> Unit,
    onSave: () -> Unit,
    onOpenPlaylist: () -> Unit,
    onQueue: () -> Unit
) {
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val dragOffset = remember { Animatable(0f) }
    val dismiss by rememberUpdatedState(onDismiss)
    val density = LocalDensity.current
    val dismissDistance = with(density) { 96.dp.toPx() }
    val dismissTarget = with(density) { 1000.dp.toPx() }
    val dismissVelocity = with(density) { 700.dp.toPx() }
    val dragConnection = remember(scrollState, dragOffset, dismissDistance, dismissTarget, dismissVelocity) {
        object : NestedScrollConnection {
            private fun dragBy(delta: Float): Float {
                val old = dragOffset.value
                val new = (old + delta).coerceAtLeast(0f)
                if (new != old) scope.launch { dragOffset.snapTo(new) }
                return new - old
            }

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                return when {
                    dragOffset.value > 0f -> Offset(0f, dragBy(available.y))
                    available.y > 0f && scrollState.value == 0 -> Offset(0f, dragBy(available.y))
                    else -> Offset.Zero
                }
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                return if (available.y > 0f && scrollState.value == 0) {
                    Offset(0f, dragBy(available.y))
                } else {
                    Offset.Zero
                }
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dragOffset.value <= 0f) return Velocity.Zero
                if (dragOffset.value >= dismissDistance || available.y >= dismissVelocity) {
                    scope.launch {
                        dragOffset.animateTo(dismissTarget, tween(180))
                        dismiss()
                    }
                } else {
                    scope.launch { dragOffset.animateTo(0f, tween(180)) }
                }
                return available
            }
        }
    }

    PlayModeSheet(
        onDismiss = onDismiss,
        modifier = Modifier.graphicsLayer { translationY = dragOffset.value },
        sheetGesturesEnabled = false
    ) {
        Column(
            Modifier
                .nestedScroll(dragConnection)
                .verticalScroll(scrollState)
        ) {
            if (model.hasItem) {
                SheetTrack(model)
                OptionRow(
                    icon = if (model.loved) PlayModeIcons.HeartFilled else PlayModeIcons.Heart,
                    iconTint = if (model.loved) SpotifyGreen else TextPrimary,
                    label = stringResource(
                        if (model.loved) Res.string.ui_remove_from_loved else Res.string.ui_add_to_loved
                    ),
                    onClick = actions::toggleLoved
                )
                OptionRow(
                    icon = PlayModeIcons.Plus,
                    label = stringResource(Res.string.ui_add_to_playlist),
                    onClick = onSave
                )
                OptionRow(
                    icon = UiIcons.AddToQueue,
                    label = stringResource(Res.string.ui_add_to_queue),
                    onClick = {
                        onDismiss()
                        actions.addCurrentToQueue()
                    }
                )
                OptionRow(
                    icon = PlayModeIcons.Share,
                    label = stringResource(Res.string.ui_share),
                    onClick = {
                        onDismiss()
                        actions.share()
                    }
                )
                OptionRow(
                    icon = PlayModeIcons.Queue,
                    label = stringResource(Res.string.ui_go_to_queue),
                    onClick = onQueue
                )
                if (model.channel?.url?.isNotBlank() == true) {
                    OptionRow(
                        icon = UiIcons.Person,
                        label = stringResource(Res.string.ui_go_to_artist),
                        onClick = {
                            onDismiss()
                            actions.openChannel()
                        }
                    )
                }
                OptionRow(
                    icon = PlayModeIcons.Radio,
                    label = stringResource(
                        if (model.radioActive) Res.string.ui_radio else Res.string.ui_go_to_song_radio
                    ),
                    value = if (model.radioActive) model.radioStationName.takeIf { it.isNotBlank() } else null,
                    onClick = {
                        onDismiss()
                        actions.openSongRadioPage()
                    }
                )
                if (model.uploader.isNotBlank()) {
                    OptionRow(
                        icon = PlayModeIcons.Radio,
                        label = stringResource(Res.string.ui_go_to_artist_radio),
                        onClick = {
                            onDismiss()
                            actions.openArtistRadioPage()
                        }
                    )
                }
                OptionRow(
                    icon = PlayModeIcons.Jam,
                    label = stringResource(
                        if (model.jamActive) Res.string.ui_live_jam else Res.string.ui_jam_start_action
                    ),
                    value = if (model.jamActive) model.jamRoomCode.takeIf { it.isNotBlank() } else null,
                    onClick = {
                        onDismiss()
                        actions.openJamSheet()
                    }
                )
                HorizontalDivider(color = BorderHairline, thickness = 0.75.dp, modifier = Modifier.padding(vertical = 6.dp))
                OptionRow(
                    icon = PlayModeIcons.Speed,
                    label = stringResource(Res.string.ui_playback_speed),
                    value = speedLabel(model.playbackSpeed),
                    onClick = onSpeed
                )
                OptionRow(
                    icon = UiIcons.Play,
                    label = stringResource(Res.string.ui_play_as_video),
                    onClick = onDetails
                )
                OptionRow(
                    icon = UiIcons.PlaylistStack,
                    label = stringResource(Res.string.ui_open_playlist),
                    onClick = onOpenPlaylist
                )
                OptionRow(
                    icon = PlayModeIcons.Cast,
                    label = stringResource(Res.string.ui_audio_output),
                    onClick = {
                        onDismiss()
                        actions.openOutput()
                    }
                )
                HorizontalDivider(color = BorderHairline, thickness = 0.75.dp, modifier = Modifier.padding(vertical = 6.dp))
            }
            OptionRow(
                icon = UiIcons.Settings,
                label = stringResource(Res.string.ui_settings),
                onClick = {
                    onDismiss()
                    actions.openSettings()
                }
            )
            OptionRow(
                icon = UiIcons.Close,
                label = stringResource(Res.string.ui_close_and_stop),
                onClick = {
                    onDismiss()
                    actions.closeAndStop()
                }
            )
        }
    }
}

@Composable
private fun SheetTrack(model: PlayModeUiModel) {
    val source = model.queueTitle.takeIf { it.isNotBlank() && it != model.title }
    val subtitle = listOfNotNull(
        model.uploader.takeIf { it.isNotBlank() },
        source
    ).joinToString(" • ")
    val thumbShape = RoundedCornerShape(8.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 16.dp)
    ) {
        Box(
            Modifier
                .size(96.dp)
                .shadow(14.dp, thumbShape, clip = false)
                .clip(thumbShape)
                .background(Surface)
        ) {
            if (model.thumbnailUrl != null) {
                AsyncImage(
                    model = model.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    PlayModeIcons.Queue,
                    contentDescription = null,
                    tint = Muted.copy(alpha = 0.45f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(28.dp)
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            model.title,
            color = TextPrimary,
            fontSize = 18.sp,
            lineHeight = 23.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        if (subtitle.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                subtitle,
                color = Muted,
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    }
    HorizontalDivider(color = BorderHairline, thickness = 0.75.dp, modifier = Modifier.padding(bottom = 8.dp))
}

@Composable
private fun OptionRow(
    icon: ImageVector,
    label: String,
    iconTint: Color = TextPrimary.copy(alpha = 0.88f),
    value: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val clickModifier = if (onClick != null) {
        Modifier
            .pressScale(interaction, pressedScale = 0.985f)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClickLabel = label,
                onClick = onClick
            )
    } else {
        Modifier
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(8.dp))
            .then(clickModifier)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(23.dp)
        )
        Spacer(Modifier.width(16.dp))
        Text(
            label,
            color = TextPrimary,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 20.sp,
            modifier = Modifier.weight(1f)
        )
        if (value != null) {
            Text(
                value,
                color = Muted,
                fontSize = 13.sp,
                lineHeight = 16.sp
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
private fun BackgroundSwitch(accent: Color) {
    val alwaysOn = stringResource(Res.string.ui_always_on)
    Box(
        Modifier
            .size(width = 36.dp, height = 22.dp)
            .clip(CircleShape)
            .background(SwitchTrack)
            .semantics { stateDescription = alwaysOn },
        contentAlignment = Alignment.CenterEnd
    ) {
        Box(
            Modifier
                .padding(end = 2.dp)
                .size(18.dp)
                .clip(CircleShape)
                .background(accent)
        )
    }
}

@Composable
private fun SpeedSheet(
    model: PlayModeUiModel,
    actions: PlayModeActions,
    accent: Color,
    onDismiss: () -> Unit
) {
    PlayModeSheet(onDismiss) {
        Text(
            stringResource(Res.string.ui_playback_speed),
            color = TextPrimary,
            fontSize = 18.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp
        )
        Spacer(Modifier.height(3.dp))
        Text(
            stringResource(Res.string.ui_choose_speed),
            color = Muted,
            fontSize = 12.5.sp,
            lineHeight = 17.sp
        )
        HorizontalDivider(color = BorderHairline, thickness = 0.75.dp, modifier = Modifier.padding(vertical = 10.dp))
        SpeedOptions.forEachIndexed { index, speed ->
            val selected = abs(model.playbackSpeed - speed) < 0.01f
            val rowShape = RoundedCornerShape(8.dp)
            val interaction = remember { MutableInteractionSource() }
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 42.dp)
                    .pressScale(interaction, pressedScale = 0.985f)
                    .clip(rowShape)
                    .then(
                        if (selected) {
                            Modifier.background(SpotifyGreen.copy(alpha = 0.14f))
                        } else {
                            Modifier
                        }
                    )
                    .clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        onClickLabel = speedLabel(speed)
                    ) {
                        actions.setPlaybackSpeed(speed)
                        onDismiss()
                    }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    speedLabel(speed),
                    color = if (selected) SpotifyGreen else TextPrimary,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.weight(1f)
                )
                if (selected) {
                    Icon(
                        UiIcons.Check,
                        contentDescription = null,
                        tint = SpotifyGreen,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            if (index < SpeedOptions.lastIndex && !selected) {
                HorizontalDivider(color = BorderHairline, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 10.dp))
            }
        }
    }
}

@Composable
private fun LyricsSheet(
    model: PlayModeUiModel,
    actions: PlayModeActions,
    accent: Color,
    ambientColor: Color,
    onDismiss: () -> Unit
) {
    LaunchedEffect(model.trackUrl, model.hasItem, model.lyricsStatus) {
        if (model.hasItem &&
            model.trackUrl != null &&
            model.lyricsStatus == PlayModeLyricsStatus.IDLE
        ) {
            actions.loadLyrics()
        }
    }
    val lyricsBg = lerp(ambientColor, Color(0xFF141414), 0.24f)
    PlayModeSheet(onDismiss = onDismiss, containerColor = lyricsBg) {
        Text(
            stringResource(Res.string.ui_lyrics),
            color = Color.White,
            fontSize = 20.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.3).sp
        )
        Spacer(Modifier.height(3.dp))
        Text(
            listOfNotNull(
                model.title.takeIf { it.isNotBlank() },
                model.uploader.takeIf { it.isNotBlank() }
            ).joinToString(" • ").ifBlank { stringResource(Res.string.ui_now_playing) },
            color = Color.White.copy(alpha = 0.72f),
            fontSize = 13.sp,
            lineHeight = 17.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        HorizontalDivider(color = Color.White.copy(alpha = 0.14f), thickness = 0.75.dp, modifier = Modifier.padding(vertical = 12.dp))
        when (model.lyricsStatus) {
            PlayModeLyricsStatus.IDLE -> LyricsMessage(
                stringResource(Res.string.ui_lyrics_idle),
                accent,
                onRetry = null
            )
            PlayModeLyricsStatus.LOADING -> {
                val loadingDescription = stringResource(Res.string.ui_lyrics_loading)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp)
                        .semantics { contentDescription = loadingDescription },
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = Color.White,
                        strokeWidth = 2.4.dp
                    )
                }
            }
            PlayModeLyricsStatus.INSTRUMENTAL -> LyricsMessage(
                stringResource(Res.string.ui_lyrics_instrumental),
                accent,
                onRetry = null
            )
            PlayModeLyricsStatus.NOT_FOUND -> LyricsMessage(
                stringResource(Res.string.ui_lyrics_not_found),
                accent,
                onRetry = null
            )
            PlayModeLyricsStatus.ERROR -> LyricsMessage(
                stringResource(Res.string.ui_lyrics_error),
                accent,
                onRetry = actions::loadLyrics
            )
            PlayModeLyricsStatus.READY -> LyricsList(model)
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun LyricsMessage(text: String, accent: Color, onRetry: (() -> Unit)?) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text,
            color = Color.White.copy(alpha = 0.80f),
            fontSize = 15.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )
        if (onRetry != null) {
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = onRetry) {
                Text(stringResource(Res.string.ui_retry), color = accent, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Lyrics follow playback when they are time-synced; the active line pops in bold white Spotify style. */
@Composable
private fun LyricsList(model: PlayModeUiModel) {
    val lines = model.lyrics
    val synced = remember(lines) { lines.firstOrNull()?.let { it.startMs >= 0 } == true }
    val currentIndex = remember(lines, model.positionMs, synced) {
        if (synced) lines.indexOfLast { it.startMs <= model.positionMs } else -1
    }
    val listState = rememberLazyListState()
    LaunchedEffect(currentIndex, synced) {
        if (synced && currentIndex >= 0) {
            listState.animateScrollToItem((currentIndex - 2).coerceAtLeast(0))
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 500.dp)
    ) {
        itemsIndexed(lines) { index, line ->
            val active = synced && index == currentIndex
            val past = synced && currentIndex >= 0 && index < currentIndex
            Text(
                line.text,
                color = when {
                    active -> Color.White
                    past -> Color.White.copy(alpha = 0.42f)
                    else -> Color.White.copy(alpha = 0.72f)
                },
                fontSize = if (active) 21.sp else 19.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 7.dp)
            )
        }
    }
}

@Composable
private fun QueueSheet(
    model: PlayModeUiModel,
    actions: PlayModeActions,
    accent: Color,
    onDismiss: () -> Unit
) {
    val trackCount = pluralStringResource(
        Res.plurals.ui_tracks,
        model.queue.size,
        model.queue.size
    )
    val subtitle = model.queueTitle.ifBlank { trackCount }
    val removeLabel = stringResource(Res.string.ui_remove_from_queue)
    val moveUpLabel = stringResource(Res.string.ui_jam_move_up)
    val moveDownLabel = stringResource(Res.string.ui_jam_move_down)
    val canReorder = !model.jamActive || model.jamIsHost || model.jamGuestsCanControl

    PlayModeSheet(onDismiss) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(Res.string.ui_queue),
                    color = TextPrimary,
                    fontSize = 18.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    subtitle,
                    color = Muted,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (model.radioActive) {
                val stopInteraction = remember { MutableInteractionSource() }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .pressScale(stopInteraction, pressedScale = 0.94f)
                        .clip(CircleShape)
                        .background(SpotifyGreen.copy(alpha = 0.16f))
                        .clickable(
                            interactionSource = stopInteraction,
                            indication = LocalIndication.current,
                            onClickLabel = stringResource(Res.string.ui_stop_radio)
                        ) { actions.stopRadio() }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        PlayModeIcons.Radio,
                        contentDescription = null,
                        tint = SpotifyGreen,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        stringResource(Res.string.ui_stop_radio),
                        color = SpotifyGreen,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        HorizontalDivider(color = BorderHairline, thickness = 0.75.dp, modifier = Modifier.padding(vertical = 10.dp))
        if (model.queue.isEmpty()) {
            Text(
                stringResource(Res.string.ui_queue_empty),
                color = Muted,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 20.dp),
                textAlign = TextAlign.Center
            )
        } else {
            val currentItem = model.queue.getOrNull(model.queueIndex)
            LazyColumn(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                contentPadding = PaddingValues(bottom = 6.dp)
            ) {
                if (currentItem != null) {
                    item(key = "queue_now_playing_header") {
                        Text(
                            stringResource(Res.string.ui_now_playing),
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
                        )
                    }
                    item(key = "queue_now_playing_row") {
                        val thumbShape = RoundedCornerShape(6.dp)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.06f))
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .clip(thumbShape)
                                    .background(Surface)
                            ) {
                                if (currentItem.thumbnailUrl != null) {
                                    AsyncImage(
                                        model = currentItem.thumbnailUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        PlayModeIcons.Queue,
                                        contentDescription = null,
                                        tint = Muted.copy(alpha = 0.4f),
                                        modifier = Modifier.align(Alignment.Center).size(18.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    currentItem.title,
                                    color = SpotifyGreen,
                                    fontSize = 14.5.sp,
                                    lineHeight = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (currentItem.uploader.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        currentItem.uploader,
                                        color = Muted,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (model.jamActive && !currentItem.addedBy.isNullOrBlank()) {
                                    Text(
                                        stringResource(Res.string.ui_jam_added_by, currentItem.addedBy),
                                        color = SpotifyGreen.copy(alpha = 0.85f),
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            stringResource(Res.string.ui_up_next),
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                }
                itemsIndexed(model.queue) { index, item ->
                    if (index == model.queueIndex) return@itemsIndexed
                    val rowShape = RoundedCornerShape(10.dp)
                    val thumbShape = RoundedCornerShape(6.dp)
                    val interaction = remember { MutableInteractionSource() }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .pressScale(interaction, pressedScale = 0.985f)
                            .clip(rowShape)
                            .clickable(
                                interactionSource = interaction,
                                indication = LocalIndication.current,
                                onClickLabel = item.title
                            ) {
                                actions.selectQueueItem(index)
                                onDismiss()
                            }
                            .padding(horizontal = 4.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(thumbShape)
                                .background(Surface)
                        ) {
                            if (item.thumbnailUrl != null) {
                                AsyncImage(
                                    model = item.thumbnailUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    PlayModeIcons.Queue,
                                    contentDescription = null,
                                    tint = Muted.copy(alpha = 0.4f),
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(16.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                item.title,
                                color = TextPrimary,
                                fontSize = 14.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (item.uploader.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    item.uploader,
                                    color = Muted,
                                    fontSize = 12.sp,
                                    lineHeight = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (model.jamActive && !item.addedBy.isNullOrBlank()) {
                                Text(
                                    stringResource(Res.string.ui_jam_added_by, item.addedBy),
                                    color = SpotifyGreen.copy(alpha = 0.85f),
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (item.durationSeconds > 0 && !model.jamActive) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                Formats.duration(item.durationSeconds),
                                color = Muted,
                                fontSize = 11.5.sp,
                                lineHeight = 14.sp
                            )
                        }
                        if (canReorder && model.queue.size > 1) {
                            if (index > 0) {
                                IconAction(
                                    icon = PlayModeIcons.ArrowUp,
                                    description = moveUpLabel,
                                    tint = Muted,
                                    onClick = { actions.reorderQueueItem(index, index - 1) },
                                    size = 30.dp,
                                    iconSize = 16.dp
                                )
                            }
                            if (index < model.queue.lastIndex) {
                                IconAction(
                                    icon = PlayModeIcons.ArrowDown,
                                    description = moveDownLabel,
                                    tint = Muted,
                                    onClick = { actions.reorderQueueItem(index, index + 1) },
                                    size = 30.dp,
                                    iconSize = 16.dp
                                )
                            }
                        }
                        IconAction(
                            icon = UiIcons.Remove,
                            description = removeLabel,
                            tint = Muted,
                            onClick = { actions.removeQueueItem(index) },
                            size = 32.dp,
                            iconSize = 17.dp
                        )
                    }
                }
                if (model.radioActive) {
                    item(key = "radio_footer") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 14.dp, bottom = 6.dp)
                        ) {
                            Icon(
                                PlayModeIcons.Radio,
                                contentDescription = null,
                                tint = Muted,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                stringResource(Res.string.ui_radio_endless_hint),
                                color = Muted,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = BorderHairline, thickness = 0.75.dp, modifier = Modifier.padding(top = 6.dp))
            Controls(model = model, actions = actions, accent = accent, horizontalPadding = 6.dp)
        }
    }
}

@Composable
private fun PlaylistsSheet(
    model: PlayModeUiModel,
    actions: PlayModeActions,
    accent: Color,
    forSaving: Boolean,
    onDismiss: () -> Unit,
    onNewPlaylist: () -> Unit
) {
    PlayModeSheet(onDismiss) {
        Text(
            stringResource(
                if (forSaving) Res.string.ui_save_to_playlist else Res.string.ui_open_playlist
            ),
            color = TextPrimary,
            fontSize = 18.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp
        )
        Spacer(Modifier.height(3.dp))
        Text(
            stringResource(
                if (forSaving) Res.string.ui_choose_playlist_to_save else Res.string.ui_choose_playlist
            ),
            color = Muted,
            fontSize = 12.5.sp,
            lineHeight = 17.sp
        )
        HorizontalDivider(color = BorderHairline, thickness = 0.75.dp, modifier = Modifier.padding(vertical = 10.dp))

        if (forSaving) {
            PlaylistRow(
                icon = UiIcons.Plus,
                name = stringResource(Res.string.ui_new_playlist),
                subtitle = null,
                onClick = onNewPlaylist
            )
            HorizontalDivider(color = BorderHairline, thickness = 0.75.dp, modifier = Modifier.padding(vertical = 6.dp))
        }

        when {
            model.playlistsLoading -> {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = accent,
                        strokeWidth = 2.dp
                    )
                }
            }
            model.playlists.isEmpty() -> {
                Text(
                    stringResource(Res.string.ui_no_playlists),
                    color = Muted,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    textAlign = TextAlign.Center
                )
            }
            else -> {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    model.playlists.forEachIndexed { index, playlist ->
                        val local = playlist as? PlayModePlaylist.Local
                        val count = local?.streamCount
                            ?.coerceAtMost(Int.MAX_VALUE.toLong())
                            ?.toInt()
                        val subtitle = if (count != null) {
                            pluralStringResource(Res.plurals.ui_tracks, count, count)
                        } else {
                            null
                        }
                        PlaylistRow(
                            icon = UiIcons.PlaylistStack,
                            name = playlist.name,
                            subtitle = subtitle,
                            onClick = {
                                onDismiss()
                                if (forSaving) {
                                    actions.saveToPlaylist(playlist)
                                } else {
                                    actions.openPlaylist(playlist)
                                }
                            }
                        )
                        if (index < model.playlists.lastIndex) {
                            HorizontalDivider(
                                color = BorderHairline,
                                thickness = 0.5.dp,
                                modifier = Modifier.padding(start = 38.dp, end = 6.dp)
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun PlaylistRow(
    icon: ImageVector,
    name: String,
    subtitle: String?,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .pressScale(interaction, pressedScale = 0.985f)
            .clip(RoundedCornerShape(8.dp))
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClickLabel = name,
                onClick = onClick
            )
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = Muted,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                name,
                color = TextPrimary,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    color = Muted,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CreatePlaylistDialog(
    accent: Color,
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    UiScreenTheme(UiTheme.DARK, accent) {
        TextPromptDialog(
            title = stringResource(Res.string.ui_create_playlist),
            confirmLabel = stringResource(Res.string.ui_create),
            onConfirm = onCreate,
            onDismiss = onDismiss,
            placeholder = stringResource(Res.string.ui_playlist_name),
            doodle = InfoboxDoodle.PLAYLIST
        )
    }
}

private fun speedLabel(speed: Float): String {
    val formatted = String.format(Locale.US, "%.2f", speed).trimEnd('0')
    val value = if (formatted.endsWith('.')) formatted + "0" else formatted
    return "$value×"
}
