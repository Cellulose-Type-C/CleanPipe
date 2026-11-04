package org.cleanpipe.videopage.ui

import android.app.Activity
import android.graphics.Color as AndroidColor
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.cleanpipe.videopage.R
import org.cleanpipe.videopage.VideoPage
import org.cleanpipe.videopage.data.Images
import org.cleanpipe.videopage.data.channelName
import org.cleanpipe.videopage.playback.PlaybackEngine
import org.cleanpipe.videopage.ui.components.rememberPlayerUiState
import org.cleanpipe.videopage.ui.sections.InfoCardActions
import org.cleanpipe.videopage.ui.sections.MiniPlayerBar
import org.cleanpipe.videopage.ui.sections.PlayerArea
import org.cleanpipe.videopage.ui.sections.PlayerMenus
import org.cleanpipe.videopage.ui.theme.LocalPageColors
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException

// The floating mini player, as designed: a 64dp card 8dp from the sides, the video on its left.
private val MINI_HEIGHT = 64.dp
private val MINI_SIDE = 8.dp
private val MINI_RADIUS = 14.dp
private val MINI_VIDEO_WIDTH = 107.dp
private val MINI_VIDEO_HEIGHT = 60.dp
private val MINI_VIDEO_INSET = 2.dp
private val MINI_VIDEO_RADIUS = 10.dp

/** Pixel speed above which a fling decides the outcome on its own. */
private const val FLING_VELOCITY = 1200f

/** Most of the height under the status bar the video takes while the page is open outside fullscreen. */
private const val MAX_PLAYER_HEIGHT_FRACTION = 0.6f

/**
 * The whole page as one layer that morphs between the full page and the floating mini player.
 * A single [expansion] value (0 = mini, 1 = full) drives every rectangle, so a drag simply moves
 * that value with the finger and the video keeps playing in the same surface throughout.
 */
@Composable
internal fun PageLayer(
    viewModel: VideoPageViewModel,
    actions: InfoCardActions,
    miniBottomMargin: Dp,
    /** Whether the screen being landscape alone means fullscreen, as on a phone. */
    landscapeIsFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onLayerChanged: (Float, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalPageColors.current
    val context = LocalContext.current
    val preferences = VideoPage.host.preferences
    val scope = rememberCoroutineScope()

    val modeState = PageController.mode.collectAsState()
    val mode = modeState.value
    val show by PageController.show.collectAsState()
    val fullscreenRequested by PageController.fullscreenRequested.collectAsState()

    val expansion = remember { Animatable(if (mode == PageMode.EXPANDED) 1f else 0f) }
    val dismissOffset = remember { Animatable(0f) }

    fun animateTo(target: PageMode, fractionVelocity: Float = 0f) {
        scope.launch {
            if (target == PageMode.HIDDEN) {
                expansion.snapTo(0f)
            } else {
                expansion.animateTo(
                    if (target == PageMode.EXPANDED) 1f else 0f,
                    spring(dampingRatio = 0.9f, stiffness = 420f),
                    fractionVelocity
                )
            }
        }
    }

    fun settle(target: PageMode, fractionVelocity: Float = 0f) {
        PageController.settle(target)
        // The controller closes the page instead of minimizing it while Play mode has the sound.
        animateTo(PageController.mode.value, fractionVelocity)
    }

    // The mode can also change from outside (Back, opening a channel, the notification).
    LaunchedEffect(mode) {
        val resting = when (mode) {
            PageMode.EXPANDED -> 1f
            else -> 0f
        }
        if (expansion.targetValue != resting || mode == PageMode.HIDDEN) animateTo(mode)
    }

    // A new video (or the same one again) opens the page in full.
    LaunchedEffect(show?.id) {
        val current = show ?: return@LaunchedEffect
        dismissOffset.snapTo(0f)
        viewModel.open(current.request)
        // The first frame builds the page; start moving only once it is on screen.
        withFrameNanos { }
        withFrameNanos { }
        settle(PageMode.EXPANDED)
    }

    // Tell the app how far the page is open, so it can move its navigation in step.
    val reportChange by rememberUpdatedState(onLayerChanged)
    LaunchedEffect(Unit) {
        snapshotFlow { expansion.value to (modeState.value != PageMode.HIDDEN) }
            .collect { (fraction, shown) -> reportChange(fraction, shown) }
    }

    val isFullscreen = mode == PageMode.EXPANDED && (landscapeIsFullscreen || fullscreenRequested)
    PageBackHandler(BackPriority.FULLSCREEN, enabled = isFullscreen) { onToggleFullscreen() }
    PageBackHandler(BackPriority.MINIMIZE, enabled = mode == PageMode.EXPANDED && !isFullscreen) {
        settle(PageMode.MINI)
    }

    // Everything that shows playback.
    val request by viewModel.request.collectAsStateWithLifecycle()
    val details by viewModel.details.collectAsStateWithLifecycle()
    val player by viewModel.player.collectAsStateWithLifecycle()
    val nowPlaying by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val playbackHeld by viewModel.playbackHeld.collectAsStateWithLifecycle()
    val failure by viewModel.playbackFailure.collectAsStateWithLifecycle()
    val captionsEnabled by viewModel.captionsEnabled.collectAsStateWithLifecycle()
    val info = (details as? DetailsState.Loaded)?.info
    // The engine may still be busy with another video while this one loads.
    val plan = nowPlaying?.takeIf { it.request.url == request?.url }?.plan
    val activePlayer = player.takeIf { plan != null }
    val playerState = rememberPlayerUiState(activePlayer)

    val view = LocalView.current
    LaunchedEffect(playerState.isPlaying) { view.keepScreenOn = playerState.isPlaying }
    WindowChrome(darkStatusBar = mode == PageMode.EXPANDED, fullscreen = isFullscreen)

    if (mode == PageMode.HIDDEN) return

    val seekTo: (Long) -> Unit = { position -> activePlayer?.seekTo(position) }
    val playPause: () -> Unit = {
        val current = activePlayer
        when {
            current == null -> viewModel.playIfIdle()
            playerState.hasEnded -> {
                current.seekTo(0)
                current.play()
            }
            current.playWhenReady -> current.pause()
            else -> current.play()
        }
    }
    // YouTube sometimes asks for proof that the request is not from a bot, mostly of VPN addresses
    val botCheck = (details as? DetailsState.Failed)?.error
        ?.let { error -> generateSequence(error) { it.cause }.any { it is SignInConfirmNotBotException } } == true
    val activity = context as? Activity
    val failureMessage = when {
        botCheck -> stringResource(R.string.vp_bot_check)
        details is DetailsState.Failed -> stringResource(R.string.vp_load_failed)
        failure != null && failure?.request?.url == request?.url -> stringResource(R.string.vp_playback_failed)
        else -> null
    }
    val menus = PlayerMenus(
        qualities = plan?.qualities?.map { it.label }.orEmpty(),
        chosenQuality = plan?.selectedQuality?.takeIf { plan.qualityChosenByUser },
        currentQuality = plan?.selectedQuality,
        onSelectQuality = { PlaybackEngine.changeQuality(context, it) },
        speed = playerState.speed,
        onSelectSpeed = PlaybackEngine::setPlaybackSpeed,
        hasCaptions = plan?.subtitles?.isNotEmpty() == true,
        captionsEnabled = captionsEnabled,
        onToggleCaptions = { PlaybackEngine.setCaptionsEnabled(!captionsEnabled, context) }
    )
    val title = info?.name ?: request?.title.orEmpty()
    val channel = info?.channelName ?: request?.uploaderName.orEmpty()
    val thumbnail = Images.best(info?.thumbnails) ?: request?.thumbnailUrl
    // A video held back for Play mode is ready, not loading: it waits for the play button, which
    // takes the sound over from Play mode.
    val waitsForPlay = playbackHeld && info != null && plan == null && failureMessage == null
    val isLoading = details is DetailsState.Loading ||
        (info != null && plan == null && failureMessage == null && !playbackHeld)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val statusTop = WindowInsets.statusBars.getTop(density).toFloat()
        val navBottom = WindowInsets.navigationBars.getBottom(density).toFloat()

        // Only the resting rectangles are computed here. Everything that moves reads the
        // expansion in its layout or draw lambda, so dragging repaints without recomposing.
        val geometry = with(density) {
            val cardBottom = height - navBottom - miniBottomMargin.toPx()
            val card = Rect(MINI_SIDE.toPx(), cardBottom - MINI_HEIGHT.toPx(), width - MINI_SIDE.toPx(), cardBottom)
            val miniVideo = Rect(
                Offset(card.left + MINI_VIDEO_INSET.toPx(), card.top + MINI_VIDEO_INSET.toPx()),
                Size(MINI_VIDEO_WIDTH.toPx(), MINI_VIDEO_HEIGHT.toPx())
            )
            val fullPlayer = if (isFullscreen) {
                Rect(0f, 0f, width, height)
            } else {
                // A tablet held sideways keeps room for the page below the video.
                val playerHeight = min(width * 9f / 16f, (height - statusTop) * MAX_PLAYER_HEIGHT_FRACTION)
                Rect(0f, statusTop, width, statusTop + playerHeight)
            }
            Geometry(card, miniVideo, fullPlayer, Rect(0f, 0f, width, height))
        }
        val travel = (geometry.miniVideo.top - geometry.fullPlayer.top).coerceAtLeast(1f)
        val miniRadius = with(density) { MINI_RADIUS.toPx() }
        val miniVideoRadius = with(density) { MINI_VIDEO_RADIUS.toPx() }
        val shadowRadius = with(density) { 14.dp.toPx() }

        // Read only inside layout/draw lambdas.
        fun fraction() = if (isFullscreen) 1f else expansion.value
        fun videoRect() = lerp(geometry.miniVideo, geometry.fullPlayer, fraction()).translate(dismissOffset.value, 0f)

        // A few switches flip once per transition, so recomposing on them is cheap.
        val compactVideo by remember(isFullscreen) { derivedStateOf { !isFullscreen && expansion.value < 0.5f } }
        val showMiniBar by remember { derivedStateOf { expansion.value < 0.3f } }

        // One paint for the whole gesture; the draw block below runs every frame.
        val surfacePaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }

        // Dim the app behind the page, and draw the surface that grows from the card into the page.
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val f = fraction()
                    val dx = dismissOffset.value
                    if (f > 0.001f) drawRect(Color.Black.copy(alpha = 0.6f * f))
                    val surface = lerp(geometry.card, geometry.screen, f).translate(dx, 0f)
                    val radius = miniRadius * (1f - f)
                    val fade = 1f - abs(dx) / width * 0.6f
                    // A blurred shadow is costly on a big surface, and it is hidden by the dimming
                    // well before the page is open, so it only exists in the first half.
                    val shadow = (1f - f * 2f).coerceIn(0f, 1f)
                    drawIntoCanvas { canvas ->
                        surfacePaint.color = lerp(colors.miniCard, colors.page, f).copy(alpha = fade).toArgb()
                        if (shadow > 0f) {
                            surfacePaint.setShadowLayer(
                                shadowRadius * shadow,
                                0f,
                                shadowRadius * 0.3f * shadow,
                                AndroidColor.argb((140 * fade * shadow).toInt(), 0, 0, 0)
                            )
                        } else {
                            surfacePaint.clearShadowLayer()
                        }
                        canvas.nativeCanvas.drawRoundRect(surface.left, surface.top, surface.right, surface.bottom, radius, radius, surfacePaint)
                    }
                    // Above the full player, the status bar area belongs to the video.
                    if (!isFullscreen && statusTop > 0f && f > 0f) {
                        val video = videoRect()
                        drawRect(Color.Black, Offset(video.left, video.top - statusTop * f), Size(video.width, statusTop * f))
                    }
                }
        )

        // While the page is open, touches must never reach the app underneath.
        if (mode == PageMode.EXPANDED) {
            Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } })
        }

        // Below the video: the strip, details, comments and Up next. Kept alive while minimized
        // (moved off screen) so opening the page never has to build it mid-animation.
        if (!isFullscreen) {
            PageBody(
                viewModel = viewModel,
                actions = actions,
                playerState = playerState,
                activePlayer = activePlayer,
                waitsForPlay = waitsForPlay,
                title = title,
                onPlayPause = playPause,
                onSeekTo = seekTo,
                onToggleFullscreen = onToggleFullscreen,
                modifier = Modifier
                    .offset {
                        val f = fraction()
                        IntOffset(0, if (f < 0.01f) height.roundToInt() else videoRect().bottom.roundToInt())
                    }
                    .size(with(density) { width.toDp() }, with(density) { (height - geometry.fullPlayer.bottom).toDp() })
                    .graphicsLayer {
                        alpha = ((fraction() - 0.55f) / 0.45f).coerceIn(0f, 1f)
                        // Fading the whole page through an offscreen buffer is slow on weak GPUs.
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
            )
        }

        // The video: laid out once at full size, then scaled and moved as a whole. Scaling a
        // texture is smooth; resizing a video surface every frame is what made it stutter.
        Box(
            Modifier
                .place(geometry.fullPlayer)
                .then(
                    if (mode == PageMode.EXPANDED && !isFullscreen) {
                        // On the unscaled parent, so drag distances stay true to the finger.
                        Modifier.pointerInput(travel) {
                            pageDragGestures(
                                onStart = { axis, delta -> axis == Axis.VERTICAL && delta > 0 },
                                onDrag = { _, delta -> scope.launch { expansion.snapTo((expansion.value - delta / travel).coerceIn(0f, 1f)) } },
                                onEnd = { _, velocity ->
                                    val collapse = velocity > FLING_VELOCITY || (velocity > -FLING_VELOCITY && expansion.value < 0.7f)
                                    settle(if (collapse) PageMode.MINI else PageMode.EXPANDED, -velocity / travel)
                                }
                            )
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val full = geometry.fullPlayer
                        val target = videoRect()
                        val scale = target.width / full.width
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = scale
                        scaleY = target.height / full.height
                        translationX = target.left - full.left
                        translationY = target.top - full.top
                        // The clip is drawn before scaling, so the radius is scaled up to match.
                        shape = RoundedCornerShape(miniVideoRadius * (1f - fraction()) / scale.coerceAtLeast(0.01f))
                        clip = true
                    }
            ) {
                PlayerArea(
                    player = activePlayer,
                    state = playerState,
                    thumbnailUrl = thumbnail,
                    title = title,
                    isLoading = isLoading,
                    failureMessage = failureMessage,
                    onRetry = { if (details is DetailsState.Failed) viewModel.retry() else viewModel.retryPlayback() },
                    onSignIn = if (botCheck && activity != null && VideoPage.host.canOfferSignIn) {
                        { VideoPage.host.openSignIn(activity) }
                    } else {
                        null
                    },
                    menus = menus,
                    seekStepMs = preferences.seekStepMs,
                    isFullscreen = isFullscreen,
                    onToggleFullscreen = onToggleFullscreen,
                    onPlayPause = playPause,
                    onSeekTo = seekTo,
                    modifier = Modifier.fillMaxSize(),
                    compact = compactVideo
                )
            }
        }

        // The mini player's text and buttons, and its gestures (tap, drag up, swipe away).
        if (mode == PageMode.MINI || showMiniBar) {
            MiniPlayerBar(
                title = title,
                channel = channel,
                state = playerState,
                videoWidth = MINI_VIDEO_WIDTH,
                onPlayPause = playPause,
                onClose = onDismiss,
                modifier = Modifier
                    .place(geometry.card)
                    .offset { IntOffset(dismissOffset.value.roundToInt(), 0) }
                    .graphicsLayer {
                        alpha = ((0.3f - fraction()) / 0.3f).coerceIn(0f, 1f) * (1f - abs(dismissOffset.value) / width * 0.8f)
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
                    .pointerInput(travel, width) {
                        pageDragGestures(
                            onTap = { settle(PageMode.EXPANDED) },
                            // Read live: this block outlives recompositions.
                            onStart = { _, _ -> modeState.value == PageMode.MINI },
                            onDrag = { axis, delta ->
                                scope.launch {
                                    if (axis == Axis.VERTICAL) {
                                        expansion.snapTo((expansion.value - delta / travel).coerceIn(0f, 1f))
                                    } else {
                                        dismissOffset.snapTo(dismissOffset.value + delta)
                                    }
                                }
                            },
                            onEnd = { axis, velocity ->
                                if (axis == Axis.VERTICAL) {
                                    val expand = velocity < -FLING_VELOCITY || (velocity < FLING_VELOCITY && expansion.value > 0.3f)
                                    settle(if (expand) PageMode.EXPANDED else PageMode.MINI, -velocity / travel)
                                } else {
                                    val offset = dismissOffset.value
                                    scope.launch {
                                        if (abs(offset) > width * 0.4f || abs(velocity) > FLING_VELOCITY * 1.5f) {
                                            val direction = if (offset + velocity * 0.1f >= 0) 1f else -1f
                                            dismissOffset.animateTo(direction * width, initialVelocity = velocity)
                                            onDismiss()
                                            dismissOffset.snapTo(0f)
                                        } else {
                                            dismissOffset.animateTo(0f, initialVelocity = velocity)
                                        }
                                    }
                                }
                            }
                        )
                    }
            )
        }
    }
}

private data class Geometry(val card: Rect, val miniVideo: Rect, val fullPlayer: Rect, val screen: Rect)

private fun lerp(start: Rect, stop: Rect, fraction: Float) = Rect(
    start.left + (stop.left - start.left) * fraction,
    start.top + (stop.top - start.top) * fraction,
    start.right + (stop.right - start.right) * fraction,
    start.bottom + (stop.bottom - start.bottom) * fraction
)

/** Positions and sizes an element exactly on [rect] (in pixels of the layer). */
@Composable
private fun Modifier.place(rect: Rect): Modifier {
    val density = LocalDensity.current
    return this
        .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
        .size(with(density) { rect.width.coerceAtLeast(0f).toDp() }, with(density) { rect.height.coerceAtLeast(0f).toDp() })
}

internal enum class Axis { HORIZONTAL, VERTICAL }

/**
 * Tap and single-axis drag detection that leaves gestures alone which children already consumed
 * (the seek bar) or which [onStart] declines (an upward drag on the full player, for example).
 */
private suspend fun PointerInputScope.pageDragGestures(
    onStart: (Axis, Float) -> Boolean,
    onDrag: (Axis, Float) -> Unit,
    onEnd: (Axis, Float) -> Unit,
    onTap: (() -> Unit)? = null
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        var total = Offset.Zero
        var axis: Axis? = null
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            tracker.addPosition(change.uptimeMillis, change.position)
            if (change.changedToUp()) {
                if (axis == null && onTap != null && !change.isConsumed) {
                    change.consume()
                    onTap()
                }
                break
            }
            val delta = change.positionChange()
            if (axis == null) {
                if (change.isConsumed) break
                total += delta
                if (total.getDistance() > viewConfiguration.touchSlop) {
                    val candidate = if (abs(total.x) > abs(total.y)) Axis.HORIZONTAL else Axis.VERTICAL
                    val amount = if (candidate == Axis.VERTICAL) total.y else total.x
                    if (!onStart(candidate, amount)) break
                    axis = candidate
                    change.consume()
                    onDrag(candidate, amount)
                }
            } else {
                change.consume()
                onDrag(axis, if (axis == Axis.VERTICAL) delta.y else delta.x)
            }
        }
        axis?.let {
            val velocity = tracker.calculateVelocity()
            onEnd(it, if (it == Axis.VERTICAL) velocity.y else velocity.x)
        }
    }
}

/**
 * The status bar turns black while the page is open (it sits above the video), and all system
 * bars hide in fullscreen. The app's own colors come back when the page is minimized.
 */
@Composable
private fun WindowChrome(darkStatusBar: Boolean, fullscreen: Boolean) {
    val activity = LocalContext.current as? Activity ?: return
    val saved = remember { SavedChrome() }
    SideEffect {
        val window = activity.window
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (saved.statusBarColor == null) {
            @Suppress("DEPRECATION")
            saved.statusBarColor = window.statusBarColor
            saved.lightStatusBar = controller.isAppearanceLightStatusBars
        }
        @Suppress("DEPRECATION")
        if (darkStatusBar) {
            window.statusBarColor = AndroidColor.BLACK
            controller.isAppearanceLightStatusBars = false
        } else {
            window.statusBarColor = saved.statusBarColor ?: AndroidColor.BLACK
            controller.isAppearanceLightStatusBars = saved.lightStatusBar
        }
        if (fullscreen) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

private class SavedChrome {
    var statusBarColor: Int? = null
    var lightStatusBar: Boolean = false
}
