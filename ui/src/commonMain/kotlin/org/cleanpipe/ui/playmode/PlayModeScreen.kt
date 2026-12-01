package org.cleanpipe.ui.playmode

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import org.cleanpipe.ui.components.TextPromptDialog
import org.cleanpipe.ui.theme.AnimatedColorfulPalette
import org.cleanpipe.ui.theme.ColorfulMode
import org.cleanpipe.ui.theme.UiScreenTheme
import org.cleanpipe.ui.theme.UiTheme
import org.cleanpipe.ui.theme.rememberAnimatedColorfulPalette
import org.cleanpipe.ui.theme.rememberVideoPalette
import androidx.compose.ui.graphics.lerp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.blur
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
import org.cleanpipe.ui.resources.ui_background_listening
import org.cleanpipe.ui.resources.ui_cancel
import org.cleanpipe.ui.resources.ui_choose_playlist
import org.cleanpipe.ui.resources.ui_choose_playlist_to_save
import org.cleanpipe.ui.resources.ui_choose_speed
import org.cleanpipe.ui.resources.ui_close_and_stop
import org.cleanpipe.ui.resources.ui_create
import org.cleanpipe.ui.resources.ui_create_playlist
import org.cleanpipe.ui.resources.ui_empty_play_mode
import org.cleanpipe.ui.resources.ui_exit_play_mode
import org.cleanpipe.ui.resources.ui_go_to_artist
import org.cleanpipe.ui.resources.ui_go_to_queue
import org.cleanpipe.ui.resources.ui_lyrics
import org.cleanpipe.ui.resources.ui_lyrics_error
import org.cleanpipe.ui.resources.ui_lyrics_idle
import org.cleanpipe.ui.resources.ui_lyrics_instrumental
import org.cleanpipe.ui.resources.ui_lyrics_loading
import org.cleanpipe.ui.resources.ui_lyrics_not_found
import org.cleanpipe.ui.resources.ui_loading_suggestions
import org.cleanpipe.ui.resources.ui_make_listen_yours
import org.cleanpipe.ui.resources.ui_more_like_this
import org.cleanpipe.ui.resources.ui_more_options
import org.cleanpipe.ui.resources.ui_new_playlist
import org.cleanpipe.ui.resources.ui_next
import org.cleanpipe.ui.resources.ui_no_playlists
import org.cleanpipe.ui.resources.ui_now_playing
import org.cleanpipe.ui.resources.ui_open_playlist
import org.cleanpipe.ui.resources.ui_pause
import org.cleanpipe.ui.resources.ui_play
import org.cleanpipe.ui.resources.ui_playback_options
import org.cleanpipe.ui.resources.ui_playback_position
import org.cleanpipe.ui.resources.ui_play_as_video
import org.cleanpipe.ui.resources.ui_playback_speed
import org.cleanpipe.ui.resources.ui_playing_from_queue
import org.cleanpipe.ui.resources.ui_playlist_name
import org.cleanpipe.ui.resources.ui_previous
import org.cleanpipe.ui.resources.ui_queue
import org.cleanpipe.ui.resources.ui_queue_empty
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
import org.cleanpipe.ui.resources.ui_subscribers
import org.cleanpipe.ui.resources.ui_tracks
import org.cleanpipe.ui.resources.ui_up_next
import org.cleanpipe.ui.resources.ui_video_details
import org.cleanpipe.ui.resources.ui_view_channel
import org.cleanpipe.ui.theme.UiIcons
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

val PlayModeAccent = Color(0xFFFFFFFF)

/** The dark glyph color drawn on the accent's white surfaces. */
val PlayModeInk = Color(0xFF120B07)

private val BackgroundTop = Color(0xFF2B2117)
private val BackgroundMid = Color(0xFF181009)
private val BackgroundBottom = Color(0xFF0B0705)
private val TextPrimary = Color(0xFFF8F4EF)
private val Muted = Color(0xFFA69D93)
private val TrackIdle = Color(0x47FFFFFF)
private val Surface = Color(0xFF221A12)
private val DetailsBackground = Color(0xF2141414)
private val CardBackground = Color(0xEB292929)
private val SheetBackground = Color(0xFF201810)
private val SheetHandle = Color(0xFF6E655C)
private val SwitchTrack = Color(0xFF3D3126)
private val Divider = Color(0x14FFFFFF)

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

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to ambientColor,
                    0.48f to BackgroundMid,
                    1f to BackgroundBottom
                )
            )
    ) {
        BlurredArtworkBackground(url = model.thumbnailUrl)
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
private fun BlurredArtworkBackground(url: String?) {
    if (!url.isNullOrBlank()) {
        AsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = 1.20f
                    scaleY = 1.20f
                }
                .blur(42.dp)
        )
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.38f),
                    0.52f to Color.Black.copy(alpha = 0.48f),
                    1f to Color(0xFF101010).copy(alpha = 0.94f)
                )
            )
    )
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
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pageHeight = maxHeight
        val pageHeightPx = with(LocalDensity.current) { pageHeight.toPx() }
        val scrollState = rememberScrollState()
        val showMiniPlayer by remember(scrollState, pageHeightPx) {
            derivedStateOf { scrollState.value > pageHeightPx * 0.65f }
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
                    Spacer(Modifier.weight(1f))
                    TrackMetadata(model, onSave, horizontalPadding = 24.dp)
                    Seek(model, accent = accent, onSeek = actions::seekTo, horizontalPadding = 24.dp, topPadding = 18.dp)
                    Controls(model, actions, accent, horizontalPadding = 24.dp)
                    PlayerFooter(actions, onQueue, onLyrics)
                } else {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Empty(onOpenPlaylist, Modifier.fillMaxWidth())
                    }
                }
            }
            if (model.hasItem) {
                DetailsContent(model, actions)
            }
        }
        if (showMiniPlayer && model.hasItem) {
            MiniPlayerHeader(model, actions, onSave)
        }
    }
}

@Composable
private fun MiniPlayerHeader(
    model: PlayModeUiModel,
    actions: PlayModeActions,
    onSave: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(82.dp)
            .background(Color(0xF2262626))
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                model.title,
                color = TextPrimary,
                fontSize = 20.sp,
                lineHeight = 25.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (model.uploader.isNotBlank()) {
                Text(
                    model.uploader,
                    color = Muted,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        IconAction(
            icon = UiIcons.Plus,
            description = stringResource(Res.string.ui_save_to_playlist),
            tint = TextPrimary,
            onClick = onSave,
            modifier = Modifier.border(1.dp, TextPrimary, CircleShape),
            size = 42.dp,
            iconSize = 24.dp
        )
        Spacer(Modifier.width(8.dp))
        if (model.buffering && !model.playing) {
            CircularProgressIndicator(
                color = TextPrimary,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(28.dp)
            )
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
                size = 46.dp,
                iconSize = 30.dp
            )
        }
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
                            Modifier.weight(0.8f).fillMaxHeight(),
                            contentAlignment = Alignment.Center
                        ) {
                            Artwork(model, Modifier.size(minOf(pageWidth, pageHeight) * 0.62f))
                        }
                        Spacer(Modifier.width(24.dp))
                        Column(Modifier.weight(1f)) {
                            TrackMetadata(
                                model,
                                onSave,
                                horizontalPadding = 0.dp,
                                showArtwork = false
                            )
                            Seek(model, accent = accent, onSeek = actions::seekTo, horizontalPadding = 0.dp, topPadding = 12.dp)
                            Controls(model, actions, accent, horizontalPadding = 0.dp)
                        }
                    }
                    PlayerFooter(actions, onQueue, onLyrics)
                } else {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Empty(onOpenPlaylist, Modifier.fillMaxWidth())
                    }
                }
            }
            if (model.hasItem) {
                DetailsContent(model, actions)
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
            .height(64.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconAction(
            icon = PlayModeIcons.ChevronDown,
            description = stringResource(Res.string.ui_back),
            tint = TextPrimary,
            onClick = actions::close
        )
        Column(
            Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                if (model.queueTitle.isBlank()) {
                    stringResource(Res.string.ui_now_playing)
                } else {
                    stringResource(Res.string.ui_playing_from_queue)
                },
                color = TextPrimary.copy(alpha = 0.82f),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            if (model.queueTitle.isNotBlank()) {
                Text(
                    model.queueTitle,
                    color = TextPrimary,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
        IconAction(
            icon = UiIcons.More,
            description = stringResource(Res.string.ui_more_options),
            tint = TextPrimary,
            onClick = onOptions
        )
    }
}

@Composable
private fun Artwork(model: PlayModeUiModel, modifier: Modifier) {
    Box(
        modifier
            .shadow(20.dp, RoundedCornerShape(10.dp))
            .clip(RoundedCornerShape(10.dp))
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
                tint = TextPrimary.copy(alpha = 0.12f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(64.dp)
            )
        }
        if (model.buffering) {
            CircularProgressIndicator(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(36.dp),
                color = TextPrimary,
                strokeWidth = 3.dp
            )
        }
    }
}

@Composable
private fun TrackMetadata(
    model: PlayModeUiModel,
    onSave: () -> Unit,
    horizontalPadding: Dp,
    showArtwork: Boolean = true
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showArtwork) {
            Artwork(model, Modifier.size(64.dp))
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                model.title,
                color = TextPrimary,
                fontSize = 23.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (model.uploader.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    model.uploader,
                    color = Muted,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier
                .size(44.dp)
                .border(1.5.dp, TextPrimary, CircleShape)
                .clip(CircleShape)
                .clickable(
                    onClickLabel = stringResource(Res.string.ui_save_to_playlist),
                    onClick = onSave
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                UiIcons.Plus,
                contentDescription = stringResource(Res.string.ui_save_to_playlist),
                tint = TextPrimary,
                modifier = Modifier.size(25.dp)
            )
        }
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
    val shownPositionMs = scrubPositionMs ?: model.positionMs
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
        Row(Modifier.fillMaxWidth().padding(top = 5.dp)) {
            Text(
                Formats.duration(shownPositionMs / 1000),
                color = Muted,
                fontSize = 11.sp,
                lineHeight = 14.sp
            )
            Spacer(Modifier.weight(1f))
            Text(
                Formats.duration(model.durationMs / 1000),
                color = Muted,
                fontSize = 11.sp,
                lineHeight = 14.sp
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
            .height(32.dp)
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
        val trackHeight = if (draggingFraction != null) 4.dp.toPx() else 2.5.dp.toPx()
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
                color = accent,
                topLeft = Offset(0f, centerY - radius),
                size = Size(size.width * fraction, trackHeight),
                cornerRadius = CornerRadius(radius, radius)
            )
        }
        val thumbRadius = if (draggingFraction != null) 7.dp.toPx() else 5.5.dp.toPx()
        val minThumbX = thumbRadius.coerceAtMost(size.width / 2f)
        val maxThumbX = (size.width - thumbRadius).coerceAtLeast(minThumbX)
        drawCircle(
            color = accent,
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
            .padding(top = 26.dp, bottom = 22.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        ControlButton(
            icon = UiIcons.Shuffle,
            description = stringResource(Res.string.ui_shuffle),
            tint = if (model.shuffled) accent else Muted,
            active = model.shuffled,
            onClick = actions::toggleShuffle
        )
        IconAction(
            icon = PlayModeIcons.Previous,
            description = stringResource(Res.string.ui_previous),
            tint = TextPrimary,
            onClick = actions::previous,
            size = 52.dp,
            iconSize = 30.dp
        )
        PlayPauseButton(model, actions, accent)
        IconAction(
            icon = PlayModeIcons.Next,
            description = stringResource(Res.string.ui_next),
            tint = TextPrimary,
            onClick = actions::next,
            size = 52.dp,
            iconSize = 30.dp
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
            tint = if (model.repeatMode == PlayModeRepeat.OFF) Muted else accent,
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
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "playModePlay"
    )

    Box(
        Modifier
            .size(68.dp)
            .shadow(8.dp, CircleShape)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(accent)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClickLabel = description,
                onClick = actions::playPause
            ),
        contentAlignment = Alignment.Center
    ) {
        val onAccentInk = org.cleanpipe.ui.theme.contrastInkFor(accent)
        if (model.buffering && !model.playing) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                color = onAccentInk,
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
                tint = onAccentInk,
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
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "playModeControl"
    )

    Box(
        Modifier
            .size(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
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
                .size(24.dp)
                .offset(y = if (active) (-2).dp else 0.dp)
        )
        if (active) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 7.dp)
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
    size: Dp = 48.dp,
    iconSize: Dp = 24.dp,
    enabled: Boolean = true
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.94f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "playModeIcon"
    )

    Box(
        modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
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
    actions: PlayModeActions,
    onQueue: () -> Unit,
    onLyrics: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(60.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconAction(
            icon = PlayModeIcons.Cast,
            description = stringResource(Res.string.ui_audio_output),
            tint = TextPrimary,
            onClick = actions::openOutput
        )
        TextButton(onClick = onLyrics) {
            Text(
                stringResource(Res.string.ui_lyrics).uppercase(),
                color = Muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp
            )
        }
        Spacer(Modifier.weight(1f))
        IconAction(
            icon = UiIcons.Share,
            description = stringResource(Res.string.ui_share),
            tint = TextPrimary,
            onClick = actions::share
        )
        IconAction(
            icon = PlayModeIcons.Queue,
            description = stringResource(Res.string.ui_up_next),
            tint = TextPrimary,
            onClick = onQueue
        )
    }
}

@Composable
private fun DetailsContent(model: PlayModeUiModel, actions: PlayModeActions) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(DetailsBackground)
            .padding(vertical = 24.dp)
    ) {
        ChannelCard(model, actions)
        if (model.suggestionsLoading || model.suggestions.isNotEmpty()) {
            Spacer(Modifier.height(28.dp))
            Text(
                stringResource(Res.string.ui_more_like_this),
                color = TextPrimary,
                fontSize = 23.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
            Text(
                stringResource(Res.string.ui_related_to_current_track),
                color = Muted,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
            )
            Spacer(Modifier.height(8.dp))
            if (model.suggestionsLoading) {
                Row(
                    Modifier.fillMaxWidth().padding(24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        color = TextPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        stringResource(Res.string.ui_loading_suggestions),
                        color = Muted,
                        fontSize = 14.sp
                    )
                }
            } else {
                model.suggestions.forEach { suggestion ->
                    SuggestionRow(suggestion, actions)
                }
            }
        }
    }
}

@Composable
private fun ChannelCard(model: PlayModeUiModel, actions: PlayModeActions) {
    val channel = model.channel
    val name = channel?.name?.ifBlank { model.uploader } ?: model.uploader
    val description = channel?.description?.trim().orEmpty()
    Column(
        Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(CardBackground)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(210.dp)
                .background(Surface)
        ) {
            val bannerUrl = channel?.bannerUrl ?: model.thumbnailUrl
            if (bannerUrl != null) {
                AsyncImage(
                    model = bannerUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.18f),
                            1f to Color.Black.copy(alpha = 0.68f)
                        )
                    )
            )
            Text(
                stringResource(Res.string.ui_about_channel),
                color = TextPrimary,
                fontSize = 22.sp,
                lineHeight = 27.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(20.dp)
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = 20.dp,
                    bottom = if (description.isBlank()) 20.dp else 0.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChannelAvatar(channel?.avatarUrl, name)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        name,
                        color = TextPrimary,
                        fontSize = 20.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (channel?.verified == true) {
                        Spacer(Modifier.width(5.dp))
                        Icon(
                            UiIcons.Check,
                            contentDescription = null,
                            tint = TextPrimary,
                            modifier = Modifier.size(17.dp)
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
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (channel != null && channel.url.isNotBlank()) {
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .border(1.dp, Muted, CircleShape)
                        .clip(CircleShape)
                        .clickable(
                            onClickLabel = stringResource(Res.string.ui_view_channel),
                            onClick = actions::openChannel
                        )
                        .padding(horizontal = 13.dp, vertical = 9.dp)
                ) {
                    Text(
                        stringResource(Res.string.ui_view_channel),
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
        if (description.isNotBlank()) {
            Text(
                description,
                color = Muted,
                fontSize = 14.sp,
                lineHeight = 22.sp,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = 16.dp,
                    bottom = 20.dp
                )
            )
        }
    }
}

@Composable
private fun ChannelAvatar(url: String?, name: String) {
    Box(
        Modifier
            .size(56.dp)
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
                modifier = Modifier.size(27.dp)
            )
        }
    }
}

@Composable
private fun SuggestionRow(suggestion: PlayModeSuggestion, actions: PlayModeActions) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClickLabel = suggestion.title) { actions.playSuggestion(suggestion) }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .width(104.dp)
                .height(74.dp)
                .clip(RoundedCornerShape(10.dp))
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
                    tint = Muted.copy(alpha = 0.5f),
                    modifier = Modifier.align(Alignment.Center).size(28.dp)
                )
            }
            if (suggestion.durationSeconds > 0) {
                Text(
                    Formats.duration(suggestion.durationSeconds),
                    color = Color.White,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.76f))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                suggestion.title,
                color = TextPrimary,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (suggestion.uploader.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    suggestion.uploader,
                    color = Muted,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            PlayModeIcons.Play,
            contentDescription = stringResource(Res.string.ui_play),
            tint = TextPrimary,
            modifier = Modifier.size(24.dp)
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
        Icon(
            PlayModeIcons.Queue,
            contentDescription = null,
            tint = TextPrimary.copy(alpha = 0.35f),
            modifier = Modifier.size(48.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(Res.string.ui_empty_play_mode),
            color = Muted,
            fontSize = 15.sp,
            lineHeight = 21.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onOpenPlaylist,
            colors = ButtonDefaults.buttonColors(
                containerColor = PlayModeAccent,
                contentColor = PlayModeInk
            ),
            shape = RoundedCornerShape(24.dp)
        ) {
            Text(stringResource(Res.string.ui_open_playlist), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayModeSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    sheetGesturesEnabled: Boolean = true,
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
        containerColor = SheetBackground,
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp)
                    .size(width = 32.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(SheetHandle)
            )
        },
        scrimColor = Color.Black.copy(alpha = 0.55f),
        tonalElevation = 0.dp
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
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
                    icon = UiIcons.Share,
                    label = stringResource(Res.string.ui_share),
                    onClick = {
                        onDismiss()
                        actions.share()
                    }
                )
                OptionRow(
                    icon = if (model.loved) PlayModeIcons.HeartFilled else PlayModeIcons.Heart,
                    label = stringResource(
                        if (model.loved) Res.string.ui_remove_from_loved else Res.string.ui_add_to_loved
                    ),
                    onClick = actions::toggleLoved
                )
                OptionRow(
                    icon = UiIcons.Plus,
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
                HorizontalDivider(color = Divider, modifier = Modifier.padding(vertical = 8.dp))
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
                HorizontalDivider(color = Divider, modifier = Modifier.padding(vertical = 8.dp))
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
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(8.dp))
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
                    tint = Muted.copy(alpha = 0.4f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(22.dp)
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                model.title,
                color = TextPrimary,
                fontSize = 20.sp,
                lineHeight = 25.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(5.dp))
                Text(
                    subtitle,
                    color = Muted,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
    HorizontalDivider(color = Divider, modifier = Modifier.padding(bottom = 20.dp))
}

@Composable
private fun OptionRow(
    icon: ImageVector,
    label: String,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val clickModifier = if (onClick != null) {
        Modifier.clickable(onClickLabel = label, onClick = onClick)
    } else {
        Modifier
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(10.dp))
            .then(clickModifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = Muted,
            modifier = Modifier.size(26.dp)
        )
        Spacer(Modifier.width(18.dp))
        Text(
            label,
            color = TextPrimary,
            fontSize = 17.sp,
            lineHeight = 23.sp,
            modifier = Modifier.weight(1f)
        )
        if (value != null) {
            Text(
                value,
                color = Muted,
                fontSize = 13.sp,
                lineHeight = 17.sp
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
            fontSize = 24.sp,
            lineHeight = 29.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp
        )
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(Res.string.ui_choose_speed),
            color = Muted,
            fontSize = 14.sp,
            lineHeight = 19.sp
        )
        Spacer(Modifier.height(16.dp))
        SpeedOptions.forEach { speed ->
            val selected = abs(model.playbackSpeed - speed) < 0.01f
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClickLabel = speedLabel(speed)) {
                        actions.setPlaybackSpeed(speed)
                        onDismiss()
                    }
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    speedLabel(speed),
                    color = if (selected) accent else TextPrimary,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier.weight(1f)
                )
                if (selected) {
                    Icon(
                        UiIcons.Check,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LyricsSheet(
    model: PlayModeUiModel,
    actions: PlayModeActions,
    accent: Color,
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
    PlayModeSheet(onDismiss) {
        Text(
            stringResource(Res.string.ui_lyrics),
            color = TextPrimary,
            fontSize = 24.sp,
            lineHeight = 29.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp
        )
        Spacer(Modifier.height(6.dp))
        Text(
            model.title.ifBlank { stringResource(Res.string.ui_now_playing) },
            color = Muted,
            fontSize = 14.sp,
            lineHeight = 19.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(14.dp))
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
                        .padding(vertical = 32.dp)
                        .semantics { contentDescription = loadingDescription },
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        color = accent,
                        strokeWidth = 2.5.dp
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
        Spacer(Modifier.height(8.dp))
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
            color = Muted,
            fontSize = 15.sp,
            lineHeight = 21.sp,
            textAlign = TextAlign.Center
        )
        if (onRetry != null) {
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = onRetry) {
                Text(stringResource(Res.string.ui_retry), color = accent)
            }
        }
    }
}

/** Lyrics follow playback when they are time-synced; the active line is highlighted. */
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
            .heightIn(max = 520.dp)
    ) {
        itemsIndexed(lines) { index, line ->
            val active = synced && index == currentIndex
            Text(
                line.text,
                color = if (active) TextPrimary else Muted.copy(alpha = 0.75f),
                fontSize = if (active) 18.sp else 17.sp,
                lineHeight = 25.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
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

    PlayModeSheet(onDismiss) {
        Text(
            stringResource(Res.string.ui_queue),
            color = TextPrimary,
            fontSize = 24.sp,
            lineHeight = 29.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp
        )
        Spacer(Modifier.height(6.dp))
        Text(
            subtitle,
            color = Muted,
            fontSize = 14.sp,
            lineHeight = 19.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(16.dp))
        if (model.queue.isEmpty()) {
            Text(
                stringResource(Res.string.ui_queue_empty),
                color = Muted,
                fontSize = 15.sp,
                lineHeight = 21.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                textAlign = TextAlign.Center
            )
        } else {
            LazyColumn(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                itemsIndexed(model.queue) { index, item ->
                    val current = index == model.queueIndex
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (current) accent.copy(alpha = 0.08f)
                                else Color.Transparent
                            )
                            .clickable(onClickLabel = item.title) {
                                actions.selectQueueItem(index)
                                onDismiss()
                            }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .width(3.dp)
                                .height(40.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    if (current) accent else Color.Transparent
                                )
                        )
                        Spacer(Modifier.width(9.dp))
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(6.dp))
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
                                        .size(20.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                item.title,
                                color = if (current) accent else TextPrimary,
                                fontSize = 14.sp,
                                lineHeight = 18.sp,
                                fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (item.uploader.isNotBlank()) {
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    item.uploader,
                                    color = Muted,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (item.durationSeconds > 0) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                Formats.duration(item.durationSeconds),
                                color = Muted,
                                fontSize = 11.sp,
                                lineHeight = 14.sp
                            )
                        }
                        IconAction(
                            icon = UiIcons.Remove,
                            description = removeLabel,
                            tint = Muted,
                            onClick = { actions.removeQueueItem(index) },
                            size = 40.dp,
                            iconSize = 20.dp
                        )
                    }
                }
            }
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
            fontSize = 24.sp,
            lineHeight = 29.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp
        )
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(
                if (forSaving) Res.string.ui_choose_playlist_to_save else Res.string.ui_choose_playlist
            ),
            color = Muted,
            fontSize = 14.sp,
            lineHeight = 19.sp
        )
        Spacer(Modifier.height(16.dp))

        if (forSaving) {
            PlaylistRow(
                icon = UiIcons.Plus,
                name = stringResource(Res.string.ui_new_playlist),
                subtitle = null,
                onClick = onNewPlaylist
            )
            HorizontalDivider(color = Divider, modifier = Modifier.padding(vertical = 8.dp))
        }

        when {
            model.playlistsLoading -> {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        color = accent,
                        strokeWidth = 2.5.dp
                    )
                }
            }
            model.playlists.isEmpty() -> {
                Text(
                    stringResource(Res.string.ui_no_playlists),
                    color = Muted,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    textAlign = TextAlign.Center
                )
            }
            else -> {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    model.playlists.forEach { playlist ->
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
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun PlaylistRow(
    icon: ImageVector,
    name: String,
    subtitle: String?,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClickLabel = name, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = Muted,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                name,
                color = TextPrimary,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Spacer(Modifier.height(3.dp))
                Text(
                    subtitle,
                    color = Muted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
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
