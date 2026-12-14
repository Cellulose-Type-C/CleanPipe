package org.cleanpipe.videopage.ui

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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.cleanpipe.ui.platform.rememberPlatformContext
import org.cleanpipe.ui.theme.ColorfulMode
import org.cleanpipe.ui.theme.rememberVideoPalette
import org.jetbrains.compose.resources.stringResource
import org.cleanpipe.videopage.resources.Res
import org.cleanpipe.videopage.resources.vp_bot_check
import org.cleanpipe.videopage.resources.vp_load_failed
import org.cleanpipe.videopage.resources.vp_playback_failed
import org.cleanpipe.videopage.resources.vp_recaptcha_check
import org.cleanpipe.videopage.VideoPage
import org.cleanpipe.videopage.data.Images
import org.cleanpipe.videopage.data.channelName
import org.cleanpipe.videopage.playback.PlaybackEngine
import org.cleanpipe.videopage.ui.components.rememberPlayerUiState
import org.cleanpipe.videopage.ui.sections.AudioTrackOption
import org.cleanpipe.videopage.ui.sections.InfoCardActions
import org.cleanpipe.videopage.ui.sections.MiniPlayerBar
import org.cleanpipe.videopage.ui.sections.PlayerArea
import org.cleanpipe.videopage.ui.sections.PlayerMenus
import org.cleanpipe.videopage.ui.theme.LocalPageColors
import org.cleanpipe.extractor.exceptions.ReCaptchaException
import org.cleanpipe.extractor.exceptions.SignInConfirmNotBotException

// The floating video card: right aligned, 16:9 video above a compact control row.
private val MINI_WIDTH = 184.dp
private val MINI_HEIGHT = 148.dp
private val MINI_SIDE = 12.dp
private val MINI_RADIUS = 14.dp
private val MINI_VIDEO_HEIGHT = 104.dp
private val MINI_VIDEO_INSET = 0.dp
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
    onDismiss: () -> Unit,
    miniBottomShiftPx: () -> Float = { 0f }
) {
    val colors = LocalPageColors.current
    val context = rememberPlatformContext()
    val activity = rememberPlatformActivity()
    val preferences = VideoPage.host.preferences
    val scope = rememberCoroutineScope()

    val modeState = PageController.mode.collectAsState()
    val mode = modeState.value
    val show by PageController.show.collectAsState()
    val fullscreenRequested by PageController.fullscreenRequested.collectAsState()
    val inPictureInPicture by PageController.pictureInPicture.collectAsState()

    val expansion = remember { Animatable(if (mode == PageMode.EXPANDED) 1f else 0f) }
    val entrance = remember { Animatable(if (mode == PageMode.HIDDEN) 0f else 1f) }
    var wasHidden by remember { mutableStateOf(mode == PageMode.HIDDEN) }
    val dismissOffset = remember { Animatable(0f) }
    var dismissJob by remember { mutableStateOf<Job?>(null) }
    var expansionJob by remember { mutableStateOf<Job?>(null) }

    fun animateTo(target: PageMode, fractionVelocity: Float = 0f) {
        expansionJob?.cancel()
        expansionJob = scope.launch {
            if (target == PageMode.HIDDEN) {
                expansion.snapTo(0f)
            } else {
                expansion.animateTo(
                    if (target == PageMode.EXPANDED) 1f else 0f,
                    spring(dampingRatio = 0.88f, stiffness = 440f),
                    fractionVelocity
                )
            }
        }
    }

    fun settle(target: PageMode, fractionVelocity: Float = 0f) {
        if (target == PageMode.EXPANDED) {
            dismissJob?.cancel()
            dismissJob = null
            scope.launch { dismissOffset.snapTo(0f) }
        }
        PageController.settle(target)
        // The controller closes the page instead of minimizing it while Play mode has the sound.
        animateTo(PageController.mode.value, fractionVelocity)
    }

    // The mode can also change from outside (Back, opening a channel, the notification).
    LaunchedEffect(mode) {
        when {
            mode == PageMode.HIDDEN -> {
                wasHidden = true
                entrance.snapTo(0f)
                animateTo(PageMode.HIDDEN)
            }
            mode == PageMode.EXPANDED && wasHidden -> {
                wasHidden = false
                expansion.snapTo(1f)
                entrance.snapTo(0f)
                entrance.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 460f))
            }
            else -> {
                wasHidden = false
                if (entrance.value < 1f) entrance.snapTo(1f)
                val resting = if (mode == PageMode.EXPANDED) 1f else 0f
                if (expansion.targetValue != resting) animateTo(mode)
            }
        }
    }

    // A new video (or the same one again) opens the page in full.
    LaunchedEffect(show?.id) {
        val current = show ?: return@LaunchedEffect
        dismissOffset.snapTo(0f)
        viewModel.open(current.request)
        if (PageController.mode.value != PageMode.EXPANDED) {
            settle(PageMode.EXPANDED)
        }
    }

    // Tell the app how far the page is open, so it can move its navigation in step.
    val reportChange by rememberUpdatedState(onLayerChanged)
    LaunchedEffect(Unit) {
        snapshotFlow { (expansion.value * entrance.value) to (modeState.value != PageMode.HIDDEN) }
            .collect { (fraction, shown) -> reportChange(fraction, shown) }
    }

    val isFullscreen = (mode != PageMode.HIDDEN && inPictureInPicture) ||
        (mode == PageMode.EXPANDED && (landscapeIsFullscreen || fullscreenRequested))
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
    val sponsorSegments by viewModel.sponsorSegments.collectAsStateWithLifecycle()
    val info = (details as? DetailsState.Loaded)?.info
    val thumbUrl = Images.small(info?.thumbnails) ?: Images.best(info?.thumbnails) ?: request?.thumbnailUrl
    val seed = request?.url ?: request?.title
    val videoPalette = rememberVideoPalette(thumbUrl, seed)
    LaunchedEffect(mode, thumbUrl, seed, videoPalette) {
        if (mode != PageMode.HIDDEN && seed != null) {
            ColorfulMode.setActiveMedia(thumbUrl, videoPalette, seed, ColorfulMode.MediaSource.VIDEO_PAGE)
        } else {
            ColorfulMode.clearActiveMedia(ColorfulMode.MediaSource.VIDEO_PAGE)
        }
    }
    DisposableEffect(Unit) {
        onDispose { ColorfulMode.clearActiveMedia(ColorfulMode.MediaSource.VIDEO_PAGE) }
    }
    // The engine may still be busy with another video while this one loads.
    val plan = nowPlaying?.takeIf { it.request.url == request?.url }?.plan
    val activePlayer = player.takeIf { plan != null }
    val playerState = rememberPlayerUiState(activePlayer)

    KeepScreenOn(playerState.isPlaying)
    PageWindowChrome(darkStatusBar = mode == PageMode.EXPANDED, fullscreen = isFullscreen)

    if (mode == PageMode.HIDDEN) return

    val seekTo: (Long) -> Unit = { position ->
        val current = activePlayer
        if (current != null) current.seekTo(position) else viewModel.playIfIdle(position)
    }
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
    val detailsError = (details as? DetailsState.Failed)?.error
        ?: failure?.takeIf { it.request.url == request?.url }?.error
    val botCheck = detailsError
        ?.let { error -> generateSequence(error) { it.cause }.any { it is SignInConfirmNotBotException } } == true
    val recaptchaError = detailsError
        ?.let { error -> generateSequence(error) { it.cause }.filterIsInstance<ReCaptchaException>().firstOrNull() }
    val failureMessage = when {
        botCheck -> stringResource(Res.string.vp_bot_check)
        recaptchaError != null -> stringResource(Res.string.vp_recaptcha_check)
        details is DetailsState.Failed -> stringResource(Res.string.vp_load_failed)
        failure != null && failure?.request?.url == request?.url -> stringResource(Res.string.vp_playback_failed)
        else -> null
    }
    val activeAudioTrack = plan?.audioTracks?.firstOrNull { it.id == plan.selectedAudioTrackId }
    val menus = PlayerMenus(
        qualities = plan?.qualities?.map { it.label }.orEmpty(),
        chosenQuality = plan?.selectedQuality?.takeIf { plan.qualityChosenByUser },
        currentQuality = plan?.selectedQuality,
        onSelectQuality = { PlaybackEngine.changeQuality(context, it) },
        speed = playerState.speed,
        onSelectSpeed = PlaybackEngine::setPlaybackSpeed,
        hasCaptions = plan?.subtitles?.isNotEmpty() == true,
        captionsEnabled = captionsEnabled,
        onToggleCaptions = { PlaybackEngine.setCaptionsEnabled(!captionsEnabled, context) },
        audioTracks = plan?.audioTracks?.map { AudioTrackOption(it.id, it.label, it.shortLabel) }.orEmpty(),
        chosenAudioTrackId = plan?.selectedAudioTrackId?.takeIf { plan.audioChosenByUser },
        currentAudioTrackLabel = activeAudioTrack?.label,
        currentAudioTrackShortLabel = activeAudioTrack?.shortLabel,
        onSelectAudioTrack = { PlaybackEngine.changeAudioTrack(context, it) }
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
            val cardWidth = min(MINI_WIDTH.toPx(), width - 2 * MINI_SIDE.toPx())
            val cardRight = width - MINI_SIDE.toPx()
            val card = Rect(cardRight - cardWidth, cardBottom - MINI_HEIGHT.toPx(), cardRight, cardBottom)
            val miniVideo = Rect(
                Offset(card.left + MINI_VIDEO_INSET.toPx(), card.top + MINI_VIDEO_INSET.toPx()),
                Size(cardWidth, MINI_VIDEO_HEIGHT.toPx())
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
        val snapExpanded = wasHidden && mode == PageMode.EXPANDED
        fun fraction() = if (isFullscreen || snapExpanded) 1f else expansion.value
        fun miniShift(f: Float) = miniBottomShiftPx() * (1f - f)
        fun videoRect(): Rect {
            val f = fraction()
            return lerp(geometry.miniVideo, geometry.fullPlayer, f).translate(dismissOffset.value, miniShift(f))
        }

        // A few switches flip once per transition, so recomposing on them is cheap.
        val compactVideo by remember(isFullscreen, snapExpanded) {
            derivedStateOf { !isFullscreen && !snapExpanded && expansion.value < 0.5f }
        }
        val showMiniBar by remember(snapExpanded) {
            derivedStateOf { !snapExpanded && expansion.value < 0.3f }
        }

        // Dim the app behind the page independently of the entrance slide/scale transform.
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val f = fraction()
                    val e = if (isFullscreen) 1f else entrance.value
                    if (f * e > 0.001f) drawRect(Color.Black.copy(alpha = 0.6f * f * e))
                }
        )

        // All page surfaces share a single GPU launch transform when opening from hidden state.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val e = if (isFullscreen) 1f else entrance.value
                    if (e < 0.999f) {
                        val inv = (1f - e).coerceIn(0f, 1f)
                        translationY = height * 0.14f * inv
                        val scale = 0.945f + 0.055f * e
                        scaleX = scale
                        scaleY = scale
                        alpha = (e / 0.42f).coerceIn(0f, 1f)
                        transformOrigin = TransformOrigin(0.5f, 0.25f)
                        shape = RoundedCornerShape(24.dp * inv)
                        clip = true
                    }
                }
        ) {
        // Draw the surface that grows from the mini card into the full page.
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val f = fraction()
                    val dx = dismissOffset.value
                    val dy = miniShift(f)
                    val surface = lerp(geometry.card, geometry.screen, f).translate(dx, dy)
                    val radius = miniRadius * (1f - f)
                    val fade = 1f - abs(dx) / width * 0.6f
                    val shadow = (1f - f * 2f).coerceIn(0f, 1f)
                    if (shadow > 0f) {
                        val layers = 4
                        for (i in layers downTo 1) {
                            val frac = i.toFloat() / layers
                            val spread = shadowRadius * shadow * frac
                            val yOffset = shadowRadius * 0.25f * shadow * frac
                            val alpha = 0.12f * fade * shadow * (1f - frac * 0.65f)
                            drawRoundRect(
                                color = Color.Black.copy(alpha = alpha),
                                topLeft = Offset(surface.left - spread * 0.35f, surface.top - spread * 0.15f + yOffset),
                                size = Size(surface.width + spread * 0.7f, surface.height + spread * 0.5f),
                                cornerRadius = CornerRadius(radius + spread * 0.3f, radius + spread * 0.3f)
                            )
                        }
                    }
                    drawRoundRect(
                        color = lerp(colors.miniCard, colors.page, f).copy(alpha = fade),
                        topLeft = Offset(surface.left, surface.top),
                        size = Size(surface.width, surface.height),
                        cornerRadius = CornerRadius(radius, radius)
                    )
                    if (shadow > 0f) {
                        drawRoundRect(
                            color = colors.tileBorder.copy(alpha = fade * shadow * 0.9f),
                            topLeft = Offset(surface.left, surface.top),
                            size = Size(surface.width, surface.height),
                            cornerRadius = CornerRadius(radius, radius),
                            style = Stroke(width = 1.dp.toPx())
                        )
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

        // Below the video: the strip, details, comments and Up next. Kept alive across minimize
        // and fullscreen transitions so comments/description sheets and scroll state survive.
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
            expanded = mode == PageMode.EXPANDED && !isFullscreen,
            modifier = Modifier
                .size(with(density) { width.toDp() }, with(density) { (height - geometry.fullPlayer.bottom).toDp() })
                .graphicsLayer {
                    val f = fraction()
                    translationY = if (isFullscreen || f < 0.01f) height else videoRect().bottom
                    alpha = if (isFullscreen) 0f else ((f - 0.55f) / 0.45f).coerceIn(0f, 1f)
                    // Fading the whole page through an offscreen buffer is slow on weak GPUs.
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
        )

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
                                onStart = { axis, delta ->
                                    if (axis == Axis.VERTICAL && delta > 0) {
                                        expansionJob?.cancel()
                                        true
                                    } else {
                                        false
                                    }
                                },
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
                        // The clip is drawn before scaling, so the radii are scaled up to match.
                        val invScale = (1f - fraction()) / scale.coerceAtLeast(0.01f)
                        val topRadius = miniRadius * invScale
                        val bottomRadius = miniVideoRadius * invScale
                        shape = RoundedCornerShape(
                            topStart = topRadius,
                            topEnd = topRadius,
                            bottomStart = bottomRadius,
                            bottomEnd = bottomRadius
                        )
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
                    onSolve = if (recaptchaError != null && activity != null) {
                        {
                            // Toasts and opens the check; once its cookies are saved the retry succeeds.
                            VideoPage.host.handleLoadError(activity, recaptchaError, request?.serviceId ?: -1, request?.url.orEmpty())
                        }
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
                    compact = compactVideo || inPictureInPicture,
                    videoKey = request?.url,
                    sponsorSegments = if (preferences.sponsorBlockEnabled) {
                        val enabledCategories = preferences.sponsorBlockCategories
                        sponsorSegments.filter { it.category.apiKey in enabledCategories }
                    } else {
                        emptyList()
                    },
                    sponsorMode = if (preferences.sponsorBlockEnabled) {
                        preferences.sponsorBlockMode
                    } else {
                        org.cleanpipe.videopage.data.SponsorSkipMode.OFF
                    },
                    chapters = info?.streamSegments.orEmpty(),
                    heatmap = info?.heatmapMarkers.orEmpty(),
                    showHeatmap = preferences.showMostReplayedHeatmap,
                    hasPaidPromotion = info?.hasPaidPromotion() == true,
                    showPaidPromotionBadge = preferences.showPaidPromotionBadge
                )
            }
        }

        // The mini player's text and buttons, and its gestures (tap, drag up, swipe away).
        if (!inPictureInPicture && (mode == PageMode.MINI || showMiniBar)) {
            MiniPlayerBar(
                state = playerState,
                seekStepMs = preferences.seekStepMs,
                onSeekBy = { delta ->
                    activePlayer?.let { current ->
                        val target = (current.currentPosition + delta).coerceAtLeast(0L)
                        current.seekTo(if (current.duration > 0) target.coerceAtMost(current.duration) else target)
                    }
                },
                onPlayPause = playPause,
                onClose = {
                    if (dismissJob?.isActive == true) return@MiniPlayerBar
                    dismissJob = scope.launch {
                        dismissOffset.animateTo(
                            width * 0.75f,
                            animationSpec = spring(dampingRatio = 0.92f, stiffness = 560f)
                        )
                        onDismiss()
                        dismissOffset.snapTo(0f)
                    }
                },
                modifier = Modifier
                    .place(geometry.card)
                    .graphicsLayer {
                        translationY = miniShift(fraction())
                    }
                    .pointerInput(travel, width) {
                        pageDragGestures(
                            onTap = { settle(PageMode.EXPANDED) },
                            // Read live: this block outlives recompositions.
                            onStart = { axis, _ ->
                                val active = modeState.value == PageMode.MINI
                                if (active && axis == Axis.VERTICAL) expansionJob?.cancel()
                                active
                            },
                            onDrag = { axis, delta ->
                                if (axis == Axis.VERTICAL) {
                                    scope.launch {
                                        expansion.snapTo((expansion.value - delta / travel).coerceIn(0f, 1f))
                                    }
                                } else {
                                    dismissJob?.cancel()
                                    dismissJob = null
                                    scope.launch {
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
                                    dismissJob?.cancel()
                                    dismissJob = scope.launch {
                                        if (abs(offset) > width * 0.4f || abs(velocity) > FLING_VELOCITY * 1.5f) {
                                            val direction = if (offset + velocity * 0.1f >= 0) 1f else -1f
                                            dismissOffset.animateTo(
                                                direction * width,
                                                animationSpec = spring(dampingRatio = 0.9f, stiffness = 500f),
                                                initialVelocity = velocity
                                            )
                                            onDismiss()
                                            dismissOffset.snapTo(0f)
                                        } else {
                                            dismissOffset.animateTo(
                                                0f,
                                                animationSpec = spring(dampingRatio = 0.82f, stiffness = 480f),
                                                initialVelocity = velocity
                                            )
                                        }
                                    }
                                }
                            }
                        )
                    }
                    .graphicsLayer {
                        translationX = dismissOffset.value
                        alpha = ((0.3f - fraction()) / 0.3f).coerceIn(0f, 1f) * (1f - abs(dismissOffset.value) / width * 0.8f)
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
                    .clip(RoundedCornerShape(MINI_RADIUS))
            )
        }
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
