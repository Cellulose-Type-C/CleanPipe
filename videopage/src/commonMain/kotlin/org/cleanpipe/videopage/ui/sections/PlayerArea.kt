package org.cleanpipe.videopage.ui.sections

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import org.cleanpipe.ui.components.MotionSpecs
import org.cleanpipe.ui.components.pressScale
import org.cleanpipe.ui.theme.LibronFontFamily
import org.cleanpipe.videopage.data.Formats
import org.cleanpipe.videopage.playback.PlaybackConsts
import org.cleanpipe.videopage.playback.VideoPlaybackSession
import org.cleanpipe.videopage.resources.Res
import org.cleanpipe.videopage.resources.vp_auto
import org.cleanpipe.videopage.resources.vp_close_menu
import org.cleanpipe.videopage.resources.vp_exit_fullscreen
import org.cleanpipe.videopage.resources.vp_live
import org.cleanpipe.videopage.resources.vp_pause
import org.cleanpipe.videopage.resources.vp_play
import org.cleanpipe.videopage.resources.vp_quality
import org.cleanpipe.videopage.resources.vp_replay
import org.cleanpipe.videopage.resources.vp_retry
import org.cleanpipe.videopage.resources.vp_seek_amount
import org.cleanpipe.videopage.resources.vp_sign_in
import org.cleanpipe.videopage.resources.vp_solve_check
import org.cleanpipe.videopage.resources.vp_speed
import org.cleanpipe.videopage.resources.vp_subtitles
import org.cleanpipe.videopage.ui.components.PlayerUiState
import org.cleanpipe.videopage.ui.theme.LocalPageColors
import org.cleanpipe.videopage.ui.theme.PageIcons
import org.jetbrains.compose.resources.stringResource

/** What the quality and speed menus show and do. */
internal data class PlayerMenus(
    val qualities: List<String>,
    /** Null while the default ("Auto") quality is used. */
    val chosenQuality: String?,
    val currentQuality: String?,
    val onSelectQuality: (String?) -> Unit,
    val speed: Float,
    val onSelectSpeed: (Float) -> Unit,
    val hasCaptions: Boolean,
    val captionsEnabled: Boolean,
    val onToggleCaptions: () -> Unit
)

private enum class OpenMenu { NONE, QUALITY, SPEED }

private val SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

/** How long the buttons stay on the video after the last touch, while it plays. */
private const val BUTTONS_HIDE_DELAY_MS = 4_000L

/** How long an open menu waits for a choice before it closes by itself. */
private const val MENU_CLOSE_DELAY_MS = 6_000L

/**
 * The video itself and everything drawn on top of it. In portrait the playback buttons live in
 * the strip below; in fullscreen they appear over the video on tap.
 *
 * The subtitles, speed and quality buttons are over the video in both. They hide a few seconds
 * after the last touch while the video plays, and a tap on the video shows or hides them. A menu
 * which they opened closes by itself if nothing is chosen, or on a tap anywhere.
 */
@Composable
internal fun PlayerArea(
    player: VideoPlaybackSession?,
    state: PlayerUiState,
    thumbnailUrl: String?,
    title: String,
    isLoading: Boolean,
    failureMessage: String?,
    onRetry: () -> Unit,
    menus: PlayerMenus,
    seekStepMs: Long,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onPlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
    /** In the mini player only the picture is shown; the card around it handles touches. */
    compact: Boolean = false,
    /** Offered next to the retry button when signing in can help, as after a check for bots. */
    onSignIn: (() -> Unit)? = null,
    /** Offered next to the retry button when solving a check can help, as after a captcha. */
    onSolve: (() -> Unit)? = null
) {
    val colors = LocalPageColors.current
    var openMenu by remember { mutableStateOf(OpenMenu.NONE) }
    var overlayVisible by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var seekFeedback by remember { mutableStateOf<SeekFeedback?>(null) }
    var scrubPosition by remember { mutableStateOf<Long?>(null) }

    // The buttons over the video hide themselves a few seconds after the last interaction while
    // playing. Paused, they stay, as they are the way to the settings.
    LaunchedEffect(overlayVisible, interactionTick, state.isPlaying, openMenu, scrubPosition) {
        if (overlayVisible && state.isPlaying && openMenu == OpenMenu.NONE && scrubPosition == null) {
            delay(BUTTONS_HIDE_DELAY_MS)
            overlayVisible = false
        }
    }
    // A menu nobody chooses from is closed, and then the buttons hide as above
    LaunchedEffect(openMenu, interactionTick) {
        if (openMenu != OpenMenu.NONE) {
            delay(MENU_CLOSE_DELAY_MS)
            openMenu = OpenMenu.NONE
        }
    }
    // Shown when the page opens and when it changes between portrait and fullscreen
    LaunchedEffect(isFullscreen) { overlayVisible = true }

    val seekBy: (Int) -> Unit = { direction ->
        val target = (state.positionMs + direction * seekStepMs).coerceAtLeast(0)
        onSeekTo(if (state.durationMs > 0) target.coerceAtMost(state.durationMs) else target)
        val previous = seekFeedback
        val steps = if (previous != null && previous.direction == direction) previous.steps + 1 else 1
        seekFeedback = SeekFeedback(direction, steps, System.nanoTime())
    }

    Box(
        modifier
            .background(colors.videoBackground)
            .clipToBounds()
            .pointerInput(isFullscreen, compact) {
                if (compact) return@pointerInput
                detectTapGestures(
                    onTap = {
                        interactionTick++
                        if (openMenu != OpenMenu.NONE) {
                            openMenu = OpenMenu.NONE
                        } else {
                            overlayVisible = !overlayVisible
                        }
                    },
                    onDoubleTap = { offset ->
                        when {
                            offset.x < size.width / 3f -> seekBy(-1)
                            offset.x > size.width * 2f / 3f -> seekBy(1)
                            else -> onToggleFullscreen()
                        }
                    }
                )
            }
    ) {
        val thumbnail: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize()) {
                if (thumbnailUrl != null) {
                    AsyncImage(
                        model = thumbnailUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (isLoading || state.playbackState == PlaybackConsts.STATE_IDLE) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
                }
            }
        }
        if (player != null) {
            VideoPlayerSurface(
                player = player,
                modifier = Modifier.fillMaxSize(),
                shutter = thumbnail
            )
        } else {
            thumbnail()
        }

        if (compact) return@Box

        if (menus.captionsEnabled) {
            Captions(state, overlayVisible && isFullscreen)
        }

        AnimatedVisibility(
            visible = state.isBuffering || (isLoading && failureMessage == null),
            enter = fadeIn(MotionSpecs.stateFade(150)) + scaleIn(initialScale = 0.85f),
            exit = fadeOut(MotionSpecs.stateFade(150)) + scaleOut(targetScale = 0.85f),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.48f))
            ) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(30.dp)
                )
            }
        }

        SeekFeedbackBadge(seekFeedback, seekStepMs) { seekFeedback = null }

        if (state.hasEnded && !isFullscreen) {
            RoundOverlayButton(PageIcons.Replay, stringResource(Res.string.vp_replay), Modifier.align(Alignment.Center)) {
                onSeekTo(0)
                onPlayPause()
            }
        }

        if (isFullscreen) {
            FullscreenOverlay(
                visible = overlayVisible,
                title = title,
                state = state,
                seekStepMs = seekStepMs,
                scrubPosition = scrubPosition,
                onScrub = { scrubPosition = it; interactionTick++ },
                onPlayPause = { interactionTick++; onPlayPause() },
                onSeekBy = { interactionTick++; seekBy(it) },
                onSeekTo = onSeekTo,
                onExitFullscreen = onToggleFullscreen
            )
        } else {
            AnimatedVisibility(
                visible = overlayVisible,
                enter = fadeIn(MotionSpecs.stateFade(160)),
                exit = fadeOut(MotionSpecs.stateFade(180)),
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth()
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(68.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.52f), Color.Transparent)
                            )
                        )
                )
            }
        }

        // Subtitles, speed and quality: with the overlay in fullscreen, and for as long as the buttons
        // are shown in portrait.
        AnimatedVisibility(
            visible = overlayVisible,
            enter = fadeIn(MotionSpecs.stateFade(160)),
            exit = fadeOut(MotionSpecs.stateFade(180)),
            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (menus.hasCaptions) {
                    PillButton(
                        onClick = { interactionTick++; menus.onToggleCaptions() },
                        description = stringResource(Res.string.vp_subtitles),
                        selected = menus.captionsEnabled,
                        enabled = !isLoading
                    ) { tint -> Icon(PageIcons.Captions, null, tint = tint, modifier = Modifier.size(20.dp)) }
                }
                if (!state.isLive) {
                    PillButton(
                        onClick = {
                            interactionTick++
                            openMenu = if (openMenu == OpenMenu.SPEED) OpenMenu.NONE else OpenMenu.SPEED
                        },
                        description = stringResource(Res.string.vp_speed),
                        enabled = !isLoading
                    ) { tint -> PillText(speedLabel(menus.speed), tint) }
                }
                if (menus.qualities.isNotEmpty()) {
                    PillButton(
                        onClick = {
                            interactionTick++
                            openMenu = if (openMenu == OpenMenu.QUALITY) OpenMenu.NONE else OpenMenu.QUALITY
                        },
                        description = stringResource(Res.string.vp_quality),
                        enabled = !isLoading
                    ) { tint ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(PageIcons.Gear, null, tint = tint, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            PillText(menus.chosenQuality ?: menus.currentQuality.orEmpty(), tint)
                        }
                    }
                }
            }
        }

        if (!isFullscreen && !state.isLive) {
            SeekBar(
                positionMs = scrubPosition ?: state.positionMs,
                bufferedMs = state.bufferedMs,
                durationMs = state.durationMs,
                accent = colors.accent,
                onSeek = onSeekTo,
                onScrub = { scrubPosition = it },
                trackHeight = 3.dp,
                touchHeight = 20.dp,
                alignTrackToBottom = true,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
            scrubPosition?.let { ScrubTime(it, state.durationMs, Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp)) }
        }

        // Menus sit above everything else, with a scrim that closes them.
        AnimatedVisibility(
            visible = openMenu != OpenMenu.NONE,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(100)),
            modifier = Modifier.matchParentSize()
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = stringResource(Res.string.vp_close_menu)
                    ) { openMenu = OpenMenu.NONE }
            )
        }
        AnimatedVisibility(
            visible = openMenu != OpenMenu.NONE,
            enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.92f, transformOrigin = TransformOrigin(1f, 0f)),
            exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.92f, transformOrigin = TransformOrigin(1f, 0f)),
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
        ) {
            val entries = if (openMenu == OpenMenu.SPEED) {
                SPEEDS.map { MenuEntry(speedLabel(it), it == menus.speed) { menus.onSelectSpeed(it) } }
            } else {
                val auto = stringResource(Res.string.vp_auto)
                listOf(
                    MenuEntry(
                        auto + (menus.currentQuality?.takeIf { menus.chosenQuality == null }?.let { " · $it" } ?: ""),
                        menus.chosenQuality == null
                    ) { menus.onSelectQuality(null) }
                ) + menus.qualities.map { MenuEntry(it, it == menus.chosenQuality) { menus.onSelectQuality(it) } }
            }
            OptionMenu(
                title = stringResource(if (openMenu == OpenMenu.SPEED) Res.string.vp_speed else Res.string.vp_quality),
                entries = entries,
                onPicked = { openMenu = OpenMenu.NONE }
            )
        }

        if (failureMessage != null) {
            ErrorOverlay(failureMessage, onRetry, onSignIn, onSolve)
        }
    }
}

private data class SeekFeedback(val direction: Int, val steps: Int, val at: Long)

@Composable
private fun BoxScope.SeekFeedbackBadge(feedback: SeekFeedback?, stepMs: Long, onDone: () -> Unit) {
    LaunchedEffect(feedback) {
        if (feedback != null) {
            delay(650)
            onDone()
        }
    }
    AnimatedVisibility(
        visible = feedback != null,
        enter = fadeIn(tween(90)) + scaleIn(initialScale = 0.85f, animationSpec = MotionSpecs.snappySpring()),
        exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.9f, animationSpec = tween(180)),
        modifier = Modifier.align(if ((feedback?.direction ?: 1) < 0) Alignment.CenterStart else Alignment.CenterEnd)
    ) {
        val seconds = (stepMs / 1000).toInt() * (feedback?.steps ?: 1)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .size(72.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f)),
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                if ((feedback?.direction ?: 1) < 0) PageIcons.SeekBack else PageIcons.SeekForward,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
            Text(stringResource(Res.string.vp_seek_amount, seconds), color = Color.White, fontSize = 11.sp)
        }
    }
}

@Composable
internal expect fun VideoPlayerSurface(
    player: VideoPlaybackSession,
    modifier: Modifier,
    shutter: @Composable () -> Unit
)

@Composable
private fun BoxScope.Captions(state: PlayerUiState, raised: Boolean) {
    val text = state.cues.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
    if (text.isEmpty()) return
    Text(
        text = text,
        color = Color.White,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(start = 24.dp, end = 24.dp, bottom = if (raised) 72.dp else 16.dp)
            .widthIn(max = 560.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(horizontal = 10.dp, vertical = 3.dp)
    )
}

@Composable
private fun ScrubTime(positionMs: Long, durationMs: Long, modifier: Modifier) {
    Text(
        text = "${Formats.durationMs(positionMs)} / ${Formats.durationMs(durationMs)}",
        color = Color.White,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

@Composable
private fun BoxScope.FullscreenOverlay(
    visible: Boolean,
    title: String,
    state: PlayerUiState,
    seekStepMs: Long,
    scrubPosition: Long?,
    onScrub: (Long?) -> Unit,
    onPlayPause: () -> Unit,
    onSeekBy: (Int) -> Unit,
    onSeekTo: (Long) -> Unit,
    onExitFullscreen: () -> Unit
) {
    val colors = LocalPageColors.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(MotionSpecs.stateFade(160)),
        exit = fadeOut(MotionSpecs.stateFade(180)),
        modifier = Modifier.matchParentSize()
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.68f),
                        0.28f to Color.Black.copy(alpha = 0.22f),
                        0.70f to Color.Black.copy(alpha = 0.22f),
                        1f to Color.Black.copy(alpha = 0.72f)
                    )
                )
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 24.dp, top = 18.dp, end = 240.dp)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(40.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.align(Alignment.Center)
            ) {
                val step = (seekStepMs / 1000).toInt()
                SeekButton(back = true, seconds = step, size = 56) { onSeekBy(-1) }
                RoundOverlayButton(
                    if (state.playWhenReady) PageIcons.Pause else PageIcons.Play,
                    stringResource(if (state.playWhenReady) Res.string.vp_pause else Res.string.vp_play),
                    onClick = onPlayPause
                )
                SeekButton(back = false, seconds = step, size = 56) { onSeekBy(1) }
            }
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    if (state.isLive) {
                        LiveBadge()
                    } else {
                        Text(
                            "${Formats.durationMs(scrubPosition ?: state.positionMs)} / ${Formats.durationMs(state.durationMs)}",
                            color = Color.White,
                            fontSize = 13.sp
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    StripIconButton(PageIcons.FullscreenExit, stringResource(Res.string.vp_exit_fullscreen), tint = Color.White, onClick = onExitFullscreen)
                }
                if (!state.isLive) {
                    SeekBar(
                        positionMs = scrubPosition ?: state.positionMs,
                        bufferedMs = state.bufferedMs,
                        durationMs = state.durationMs,
                        accent = colors.accent,
                        onSeek = onSeekTo,
                        onScrub = onScrub,
                        trackHeight = 4.dp,
                        touchHeight = 28.dp,
                        alwaysShowThumb = true
                    )
                }
            }
        }
    }
}

@Composable
internal fun LiveBadge() {
    Text(
        stringResource(Res.string.vp_live),
        color = Color.White,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFFCC2F2F))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

@Composable
private fun RoundOverlayButton(icon: ImageVector, description: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(64.dp)
            .pressScale(interactionSource, pressedScale = 0.88f)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.48f))
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClickLabel = description,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Icon(icon, contentDescription = description, tint = Color.White, modifier = Modifier.size(32.dp))
    }
}

@Composable
private fun PillButton(
    onClick: () -> Unit,
    description: String,
    selected: Boolean = false,
    enabled: Boolean = true,
    content: @Composable (Color) -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val bgColor by animateColorAsState(
        targetValue = if (selected) Color.White else Color.Black.copy(alpha = 0.54f),
        animationSpec = MotionSpecs.stateFade(160),
        label = "pillBg"
    )
    // 44dp touch target around a 32dp pill.
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .heightIn(min = 44.dp)
            .pressScale(interactionSource, pressedScale = 0.92f, enabled = enabled)
            .clickable(
                enabled = enabled,
                onClickLabel = description,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 4.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .height(32.dp)
                .widthIn(min = 36.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(bgColor)
                .padding(horizontal = 10.dp)
        ) {
            content(
                when {
                    !enabled -> Color.White.copy(alpha = 0.4f)
                    selected -> Color(0xFF0E0E10)
                    else -> Color.White
                }
            )
        }
    }
}

@Composable
private fun PillText(text: String, color: Color) {
    Text(text, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
}

private data class MenuEntry(val label: String, val selected: Boolean, val onClick: () -> Unit)

@Composable
private fun OptionMenu(title: String, entries: List<MenuEntry>, onPicked: () -> Unit) {
    val colors = LocalPageColors.current
    Column(
        Modifier
            .width(176.dp)
            .heightIn(max = 200.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.sheet)
            .verticalScroll(rememberScrollState())
            .padding(4.dp)
    ) {
        Text(
            title,
            color = colors.textSecondary,
            fontSize = 12.sp,
            modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 4.dp)
        )
        entries.forEach { entry ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (entry.selected) colors.chip else Color.Transparent)
                    .clickable(role = Role.RadioButton) {
                        entry.onClick()
                        onPicked()
                    }
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    entry.label,
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = if (entry.selected) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                if (entry.selected) {
                    Icon(PageIcons.Check, null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun BoxScope.ErrorOverlay(
    message: String,
    onRetry: () -> Unit,
    onSignIn: (() -> Unit)? = null,
    onSolve: (() -> Unit)? = null
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .matchParentSize()
            .background(Color.Black.copy(alpha = 0.75f))
            .padding(24.dp)
    ) {
        Text(message, fontFamily = LibronFontFamily, color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center, maxLines = 5)
        Spacer(Modifier.height(12.dp))
        val retryInteraction = remember { MutableInteractionSource() }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .pressScale(retryInteraction, pressedScale = 0.94f)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White)
                .clickable(
                    interactionSource = retryInteraction,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onRetry
                )
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Icon(PageIcons.Retry, null, tint = Color(0xFF0E0E10), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(Res.string.vp_retry), color = Color(0xFF0E0E10), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        // The two are mutually exclusive in practice; solving a check wins if both apply.
        val secondary = when {
            onSolve != null -> stringResource(Res.string.vp_solve_check) to onSolve
            onSignIn != null -> stringResource(Res.string.vp_sign_in) to onSignIn
            else -> null
        }
        if (secondary != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                secondary.first,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(role = Role.Button, onClick = secondary.second)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}

internal fun speedLabel(speed: Float): String {
    val text = if (speed % 1f == 0f) speed.toInt().toString() else speed.toString().trimEnd('0')
    return "${text}x"
}
