package org.cleanpipe.ui.playmode

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.cleanpipe.ui.Formats
import org.cleanpipe.ui.R
import org.cleanpipe.ui.theme.UiIcons

internal val PlayModeAccent = Color(0xFFFFFFFF)

/** The dark glyph color drawn on the accent's white surfaces. */
internal val PlayModeInk = Color(0xFF120B07)

private val BackgroundTop = Color(0xFF2B2117)
private val BackgroundMid = Color(0xFF181009)
private val BackgroundBottom = Color(0xFF0B0705)
private val TextPrimary = Color(0xFFF8F4EF)
private val Muted = Color(0xFFA69D93)
private val TrackIdle = Color(0x47FFFFFF)
private val Surface = Color(0xFF221A12)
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
    val context = LocalContext.current
    LaunchedEffect(url) {
        if (url.isNullOrBlank()) return@LaunchedEffect
        val result = try {
            context.imageLoader.execute(
                ImageRequest.Builder(context)
                    .data(url)
                    .allowHardware(false)
                    .size(48, 48)
                    .build()
            ).image
        } catch (_: Exception) {
            null
        }
        sampled = withContext(Dispatchers.Default) {
            result?.toBitmap()?.let { bitmap ->
                val pixel = Bitmap.createScaledBitmap(bitmap, 1, 1, true).getPixel(0, 0)
                val hsv = floatArrayOf(0f, 0f, 0f)
                android.graphics.Color.colorToHSV(pixel, hsv)
                hsv[1] = hsv[1].coerceIn(0.10f, 0.42f)
                hsv[2] = hsv[2].coerceIn(0.16f, 0.50f)
                Color(android.graphics.Color.HSVToColor(hsv))
            }
        }
    }
    return animateColorAsState(
        targetValue = sampled ?: BackgroundTop,
        animationSpec = tween(durationMillis = 700),
        label = "playModeAmbient"
    ).value
}

@Composable
internal fun PlayModeScreen(model: PlayModeUiModel, actions: PlayModeActions, accent: Color) {
    var sheet by remember { mutableStateOf(Sheet.NONE) }
    var playlistMode by remember { mutableStateOf(PlaylistMode.OPEN) }
    var showCreatePlaylist by rememberSaveable { mutableStateOf(false) }

    val openPlaylists: (PlaylistMode) -> Unit = { mode ->
        playlistMode = mode
        actions.loadPlaylists(mode == PlaylistMode.SAVE)
        sheet = Sheet.PLAYLISTS
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to BackgroundTop,
                    0.48f to BackgroundMid,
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
                    accent = accent,
                    onOptions = { sheet = Sheet.OPTIONS },
                    onQueue = { sheet = Sheet.QUEUE },
                    onLyrics = { sheet = Sheet.LYRICS },
                    onOpenPlaylist = { openPlaylists(PlaylistMode.OPEN) }
                )
            } else {
                Portrait(
                    model = model,
                    actions = actions,
                    accent = accent,
                    onOptions = { sheet = Sheet.OPTIONS },
                    onQueue = { sheet = Sheet.QUEUE },
                    onLyrics = { sheet = Sheet.LYRICS },
                    onOpenPlaylist = { openPlaylists(PlaylistMode.OPEN) }
                )
            }
        }
    }

    when (sheet) {
        Sheet.NONE -> Unit
        Sheet.OPTIONS -> OptionsSheet(
            model = model,
            actions = actions,
            accent = accent,
            onDismiss = { sheet = Sheet.NONE },
            onSpeed = { sheet = Sheet.SPEED },
            onDetails = {
                sheet = Sheet.NONE
                actions.openDetails()
            },
            onSave = { openPlaylists(PlaylistMode.SAVE) },
            onOpenPlaylist = { openPlaylists(PlaylistMode.OPEN) }
        )
        Sheet.SPEED -> SpeedSheet(
            model = model,
            actions = actions,
            accent = accent,
            onDismiss = { sheet = Sheet.NONE }
        )
        Sheet.QUEUE -> QueueSheet(
            model = model,
            actions = actions,
            accent = accent,
            onDismiss = { sheet = Sheet.NONE }
        )
        Sheet.PLAYLISTS -> PlaylistsSheet(
            model = model,
            actions = actions,
            accent = accent,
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
            accent = accent,
            onDismiss = { sheet = Sheet.NONE }
        )
    }

    if (showCreatePlaylist) {
        CreatePlaylistDialog(
            accent = accent,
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
    onOpenPlaylist: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Header(actions, onOptions)
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(Modifier.height(24.dp))
            if (model.hasItem) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                ) {
                    Artwork(
                        model,
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                    )
                }
                Metadata(model, horizontalPadding = 24.dp, topPadding = 24.dp)
                Seek(model, actions, horizontalPadding = 24.dp, topPadding = 24.dp)
                Controls(model, actions, accent, horizontalPadding = 24.dp)
            } else {
                Empty(
                    onOpenPlaylist,
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 420.dp)
                )
            }
        }
        BottomTabs(
            onUpNext = onQueue,
            onLyrics = onLyrics,
            enabled = model.hasItem,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(top = 8.dp, bottom = 22.dp)
        )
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
    onOpenPlaylist: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Header(actions, onOptions)
        Row(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BoxWithConstraints(
                Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                if (model.hasItem) {
                    Artwork(model, Modifier.size(minOf(maxWidth, maxHeight)))
                } else {
                    Icon(
                        PlayModeIcons.Queue,
                        contentDescription = null,
                        tint = TextPrimary.copy(alpha = 0.3f),
                        modifier = Modifier.size(48.dp)
                    )
                }
            }
            Spacer(Modifier.width(24.dp))
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center
            ) {
                if (model.hasItem) {
                    Metadata(model, horizontalPadding = 0.dp, topPadding = 0.dp)
                    Seek(model, actions, horizontalPadding = 0.dp, topPadding = 24.dp)
                    Controls(model, actions, accent, horizontalPadding = 0.dp)
                } else {
                    Empty(onOpenPlaylist, Modifier.fillMaxWidth())
                }
            }
        }
        BottomTabs(
            onUpNext = onQueue,
            onLyrics = onLyrics,
            enabled = model.hasItem,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(top = 8.dp, bottom = 22.dp)
        )
    }
}

@Composable
private fun Header(
    actions: PlayModeActions,
    onOptions: () -> Unit
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 12.dp)
    ) {
        Row(
            Modifier.align(Alignment.CenterStart),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconAction(
                icon = PlayModeIcons.ChevronDown,
                description = stringResource(R.string.ui_back),
                tint = TextPrimary,
                onClick = actions::close
            )
            IconAction(
                icon = UiIcons.Close,
                description = stringResource(R.string.ui_close),
                tint = TextPrimary,
                onClick = actions::closeAndStop
            )
        }
        Row(
            Modifier.align(Alignment.CenterEnd),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconAction(
                icon = PlayModeIcons.Cast,
                description = stringResource(R.string.ui_audio_output),
                tint = TextPrimary,
                onClick = actions::openOutput
            )
            IconAction(
                icon = UiIcons.More,
                description = stringResource(R.string.ui_more_options),
                tint = TextPrimary,
                onClick = onOptions
            )
        }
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
private fun Metadata(
    model: PlayModeUiModel,
    horizontalPadding: Dp,
    topPadding: Dp
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = horizontalPadding, end = horizontalPadding, top = topPadding)
    ) {
        Text(
            model.title,
            color = TextPrimary,
            fontSize = 22.sp,
            lineHeight = 27.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (model.uploader.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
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
}

@Composable
private fun Seek(
    model: PlayModeUiModel,
    actions: PlayModeActions,
    horizontalPadding: Dp,
    topPadding: Dp
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = horizontalPadding, end = horizontalPadding, top = topPadding)
    ) {
        PlayModeSeekBar(
            positionMs = model.positionMs,
            durationMs = model.durationMs,
            onSeek = actions::seekTo,
            modifier = Modifier.fillMaxWidth()
        )
        Row(Modifier.fillMaxWidth().padding(top = 5.dp)) {
            Text(
                Formats.duration(model.positionMs / 1000),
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
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val duration by rememberUpdatedState(durationMs)
    val seek by rememberUpdatedState(onSeek)
    val canSeek = durationMs > 0
    val fraction = when {
        dragFraction != null -> dragFraction!!
        canSeek -> (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
        else -> 0f
    }
    val positionLabel = stringResource(R.string.ui_playback_position)

    Canvas(
        modifier
            .fillMaxWidth()
            .height(24.dp)
            .semantics {
                contentDescription = positionLabel
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                if (canSeek) {
                    setProgress { target ->
                        seek((target.coerceIn(0f, 1f) * duration).toLong())
                        true
                    }
                }
            }
            .pointerInput(canSeek) {
                if (!canSeek) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragFraction = (offset.x / size.width).coerceIn(0f, 1f)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        dragFraction?.let { seek((it * duration).toLong()) }
                        dragFraction = null
                    },
                    onDragCancel = { dragFraction = null }
                )
            }
            .pointerInput(canSeek) {
                if (!canSeek) return@pointerInput
                detectTapGestures { offset ->
                    seek(((offset.x / size.width).coerceIn(0f, 1f) * duration).toLong())
                }
            }
    ) {
        val dragging = dragFraction != null
        val trackHeight = 2.dp.toPx()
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
        val thumbRadius = (if (dragging) 6.5.dp else 5.dp).toPx()
        drawCircle(
            color = Color.White,
            radius = thumbRadius,
            center = Offset(
                (size.width * fraction).coerceIn(thumbRadius, size.width - thumbRadius),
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
            description = stringResource(R.string.ui_shuffle),
            tint = if (model.shuffled) TextPrimary else Muted,
            active = model.shuffled,
            onClick = actions::toggleShuffle
        )
        IconAction(
            icon = PlayModeIcons.Previous,
            description = stringResource(R.string.ui_previous),
            tint = TextPrimary,
            onClick = actions::previous,
            size = 52.dp,
            iconSize = 30.dp
        )
        PlayPauseButton(model, actions)
        IconAction(
            icon = PlayModeIcons.Next,
            description = stringResource(R.string.ui_next),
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
                    R.string.ui_repeat_one
                } else {
                    R.string.ui_repeat
                }
            ),
            tint = if (model.repeatMode == PlayModeRepeat.OFF) Muted else TextPrimary,
            active = model.repeatMode != PlayModeRepeat.OFF,
            onClick = actions::cycleRepeat
        )
    }
}

@Composable
private fun PlayPauseButton(
    model: PlayModeUiModel,
    actions: PlayModeActions
) {
    val description = stringResource(
        when {
            model.ended -> R.string.ui_replay
            model.playing -> R.string.ui_pause
            else -> R.string.ui_play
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
            .background(PlayModeAccent)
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
                modifier = Modifier.size(28.dp),
                color = PlayModeInk,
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
                tint = PlayModeInk,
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

/** The bottom tab bar: UP NEXT opens the queue sheet, LYRICS the lyrics sheet. */
@Composable
private fun BottomTabs(
    onUpNext: () -> Unit,
    onLyrics: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier.height(48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TabButton(
            label = stringResource(R.string.ui_up_next).uppercase(),
            enabled = enabled,
            onClick = onUpNext,
            modifier = Modifier.weight(1f)
        )
        TabButton(
            label = stringResource(R.string.ui_lyrics).uppercase(),
            enabled = enabled,
            onClick = onLyrics,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun TabButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier
            .fillMaxHeight()
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                onClickLabel = label,
                role = Role.Tab,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = Muted.copy(alpha = if (enabled) 1f else 0.4f),
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = 1.4.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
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
            stringResource(R.string.ui_empty_play_mode),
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
            Text(stringResource(R.string.ui_open_playlist), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayModeSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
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
    accent: Color,
    onDismiss: () -> Unit,
    onSpeed: () -> Unit,
    onDetails: () -> Unit,
    onSave: () -> Unit,
    onOpenPlaylist: () -> Unit
) {
    PlayModeSheet(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (model.hasItem) {
                SheetTrack(model)
            }
            Text(
                stringResource(R.string.ui_playback_options),
                color = TextPrimary,
                fontSize = 24.sp,
                lineHeight = 29.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.ui_make_listen_yours),
                color = Muted,
                fontSize = 14.sp,
                lineHeight = 19.sp
            )
            Spacer(Modifier.height(22.dp))

            OptionRow(
                icon = UiIcons.Background,
                label = stringResource(R.string.ui_background_listening),
                trailing = { BackgroundSwitch(accent) }
            )
            if (model.hasItem) {
                OptionRow(
                    icon = PlayModeIcons.Speed,
                    label = stringResource(R.string.ui_playback_speed),
                    value = speedLabel(model.playbackSpeed),
                    onClick = onSpeed
                )
                OptionRow(
                    icon = UiIcons.About,
                    label = stringResource(R.string.ui_video_details),
                    onClick = onDetails
                )
                HorizontalDivider(color = Divider, modifier = Modifier.padding(vertical = 8.dp))
                OptionRow(
                    icon = UiIcons.Save,
                    label = stringResource(R.string.ui_save_to_playlist),
                    onClick = onSave
                )
                OptionRow(
                    icon = UiIcons.PlaylistStack,
                    label = stringResource(R.string.ui_open_playlist),
                    onClick = onOpenPlaylist
                )
                OptionRow(
                    icon = PlayModeIcons.Cast,
                    label = stringResource(R.string.ui_audio_output),
                    onClick = {
                        onDismiss()
                        actions.openOutput()
                    }
                )
                HorizontalDivider(color = Divider, modifier = Modifier.padding(vertical = 8.dp))
            }
            OptionRow(
                icon = UiIcons.Settings,
                label = stringResource(R.string.ui_settings),
                onClick = {
                    onDismiss()
                    actions.openSettings()
                }
            )
            OptionRow(
                icon = UiIcons.Close,
                label = stringResource(R.string.ui_exit_play_mode),
                onClick = {
                    onDismiss()
                    actions.close()
                }
            )
        }
    }
}

@Composable
private fun SheetTrack(model: PlayModeUiModel) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(48.dp)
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
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                model.title,
                color = TextPrimary,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (model.uploader.isNotBlank()) {
                Spacer(Modifier.height(5.dp))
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
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(10.dp))
            .then(clickModifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = Muted,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(16.dp))
        Text(
            label,
            color = TextPrimary,
            fontSize = 15.sp,
            lineHeight = 20.sp,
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
    val alwaysOn = stringResource(R.string.ui_always_on)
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
            stringResource(R.string.ui_playback_speed),
            color = TextPrimary,
            fontSize = 24.sp,
            lineHeight = 29.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp
        )
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.ui_choose_speed),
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
            stringResource(R.string.ui_lyrics),
            color = TextPrimary,
            fontSize = 24.sp,
            lineHeight = 29.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp
        )
        Spacer(Modifier.height(6.dp))
        Text(
            model.title.ifBlank { stringResource(R.string.ui_now_playing) },
            color = Muted,
            fontSize = 14.sp,
            lineHeight = 19.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(14.dp))
        when (model.lyricsStatus) {
            PlayModeLyricsStatus.IDLE -> LyricsMessage(
                stringResource(R.string.ui_lyrics_idle),
                accent,
                onRetry = null
            )
            PlayModeLyricsStatus.LOADING -> {
                val loadingDescription = stringResource(R.string.ui_lyrics_loading)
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
                stringResource(R.string.ui_lyrics_instrumental),
                accent,
                onRetry = null
            )
            PlayModeLyricsStatus.NOT_FOUND -> LyricsMessage(
                stringResource(R.string.ui_lyrics_not_found),
                accent,
                onRetry = null
            )
            PlayModeLyricsStatus.ERROR -> LyricsMessage(
                stringResource(R.string.ui_lyrics_error),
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
                Text(stringResource(R.string.ui_retry), color = accent)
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
        R.plurals.ui_tracks,
        model.queue.size,
        model.queue.size
    )
    val subtitle = model.queueTitle.ifBlank { trackCount }
    val removeLabel = stringResource(R.string.ui_remove_from_queue)

    PlayModeSheet(onDismiss) {
        Text(
            stringResource(R.string.ui_queue),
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
                stringResource(R.string.ui_queue_empty),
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
                if (forSaving) R.string.ui_save_to_playlist else R.string.ui_open_playlist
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
                if (forSaving) R.string.ui_choose_playlist_to_save else R.string.ui_choose_playlist
            ),
            color = Muted,
            fontSize = 14.sp,
            lineHeight = 19.sp
        )
        Spacer(Modifier.height(16.dp))

        if (forSaving) {
            PlaylistRow(
                icon = UiIcons.Plus,
                name = stringResource(R.string.ui_new_playlist),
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
                    stringResource(R.string.ui_no_playlists),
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
                            pluralStringResource(R.plurals.ui_tracks, count, count)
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
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SheetBackground,
        titleContentColor = TextPrimary,
        textContentColor = TextPrimary,
        title = {
            Text(
                stringResource(R.string.ui_create_playlist),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.ui_playlist_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent,
                    unfocusedBorderColor = Divider,
                    cursorColor = accent,
                    focusedLabelColor = accent,
                    unfocusedLabelColor = Muted
                )
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(name.trim()) },
                enabled = name.isNotBlank()
            ) {
                Text(
                    stringResource(R.string.ui_create),
                    color = if (name.isNotBlank()) accent else Muted
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.ui_cancel), color = Muted)
            }
        }
    )
}

private fun speedLabel(speed: Float): String {
    val formatted = String.format(Locale.US, "%.2f", speed).trimEnd('0')
    val value = if (formatted.endsWith('.')) formatted + "0" else formatted
    return "$value×"
}
