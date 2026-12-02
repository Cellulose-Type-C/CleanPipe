package org.cleanpipe.videopage

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import coil3.compose.AsyncImage
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import org.cleanpipe.extractor.stream.StreamInfo
import org.cleanpipe.ui.components.InfoboxDoodle
import org.cleanpipe.ui.components.showInfoBoxDialog
import org.cleanpipe.ui.theme.UiTheme
import org.cleanpipe.videopage.playback.PlaybackConsts
import org.cleanpipe.videopage.playback.PlaybackEngine
import org.cleanpipe.videopage.resources.Res
import org.cleanpipe.videopage.resources.vp_cancel
import org.cleanpipe.videopage.resources.vp_close
import org.cleanpipe.videopage.resources.vp_fullscreen
import org.cleanpipe.videopage.resources.vp_pause
import org.cleanpipe.videopage.resources.vp_play
import org.cleanpipe.videopage.resources.vp_playback_failed
import org.cleanpipe.videopage.resources.vp_popup_permission_allow
import org.cleanpipe.videopage.resources.vp_popup_permission_message
import org.cleanpipe.videopage.resources.vp_popup_permission_title
import org.cleanpipe.videopage.resources.vp_replay
import org.cleanpipe.videopage.ui.PageController
import org.cleanpipe.videopage.ui.components.rememberPlayerUiState
import org.cleanpipe.videopage.ui.sections.VideoPlayerSurface
import org.cleanpipe.videopage.ui.theme.DEFAULT_ACCENT
import org.cleanpipe.videopage.ui.theme.PageIcons
import org.cleanpipe.videopage.ui.theme.VideoPageTheme
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

private const val CONTROLS_HIDE_DELAY_MS = 3_500L

/**
 * Floating overlay video popup tuned to open in the top-left corner at a comfortable size with
 * minimal controls (Play/Pause, Close, and Fullscreen), backed by the shared [PlaybackEngine].
 */
object VideoPopup {
    private const val DEFAULT_PHONE_WIDTH_DP = 264
    private const val DEFAULT_TABLET_WIDTH_DP = 320
    private const val MIN_WIDTH_DP = 180
    private const val IDLE_FLAGS =
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
    private const val ACTIVE_FLAGS = IDLE_FLAGS or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON

    private val mainHandler = Handler(Looper.getMainLooper())
    internal val pendingRequest = MutableStateFlow<VideoRequest?>(null)

    private var windowManager: WindowManager? = null
    private var overlayView: ComposeView? = null
    private var lifecycleOwner: PopupOverlayOwner? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var currentAspectRatio = 16f / 9f

    val isActive: Boolean
        get() = overlayView != null

    /** Opens the currently loaded video from [VideoPage] in the floating popup overlay. */
    fun openFromPage(context: Context, info: StreamInfo? = null) {
        runOnMain {
            if (!ensureOverlayPermission(context)) return@runOnMain
            val app = context.applicationContext
            val playbackRequest = PlaybackEngine.currentRequest()
            val targetIsPlaying = playbackRequest != null &&
                playbackRequest.url == info?.url &&
                !PlaybackEngine.isAudioOnly()
            val request = if (targetIsPlaying) {
                playbackRequest
            } else {
                info?.let {
                    VideoRequest(
                        serviceId = it.serviceId,
                        url = it.url,
                        title = it.name,
                        uploaderName = it.uploaderName,
                        uploaderUrl = it.uploaderUrl,
                        thumbnailUrl = org.cleanpipe.videopage.data.Images.best(it.thumbnails),
                        durationSeconds = it.duration
                    )
                } ?: playbackRequest
            }
            pendingRequest.value = request
            if (info != null && request?.url == info.url && PlaybackEngine.currentRequest()?.url != info.url) {
                PlaybackEngine.setAudioOnly(false)
                PlaybackEngine.play(app, request, info, startPositionMs = -1L, playWhenReady = true)
            }
            PlaybackEngine.onPopupVisibilityChanged(true, app)
            PageController.close()
            showWindow(app)
        }
    }

    /** Switches active audio-only Play Mode playback into the floating video popup overlay. */
    fun openFromPlayMode(context: Context, fallback: VideoRequest? = null): Boolean {
        // The caller needs to know synchronously whether the overlay really appeared, so all work
        // must happen on the main thread before returning.
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { openFromPlayMode(context, fallback) }
            return false
        }
        if (!Settings.canDrawOverlays(context)) {
            ensureOverlayPermission(context)
            return false
        }
        val request = PlaybackEngine.currentRequest() ?: fallback ?: return false
        if (PlaybackEngine.currentRequest() == null) {
            openQueue(context, listOf(request), 0)
            return isActive
        }
        val app = context.applicationContext
        pendingRequest.value = request
        PlaybackEngine.onPopupVisibilityChanged(true, app)
        showWindow(app)
        // addView() can fail (bad token, revoked permission, etc.); never claim success unless the
        // window is actually attached, otherwise the caller closes Play Mode into a dead overlay.
        return isActive
    }

    /** Opens [requests] starting at [startIndex] directly in the floating popup overlay. */
    fun openQueue(context: Context, requests: List<VideoRequest>, startIndex: Int = 0) {
        if (requests.isEmpty()) return
        runOnMain {
            if (!ensureOverlayPermission(context)) return@runOnMain
            val app = context.applicationContext
            val bounded = startIndex.coerceIn(requests.indices)
            pendingRequest.value = requests[bounded]
            PageController.close()
            PlaybackEngine.onPopupVisibilityChanged(true, app)
            showWindow(app)
            PlaybackEngine.playQueueDirect(app, requests, bounded) {
                mainHandler.post {
                    MainScope().launch {
                        Toast.makeText(app, getString(Res.string.vp_playback_failed), Toast.LENGTH_SHORT).show()
                    }
                    close()
                }
            }
        }
    }

    /** Returns from the floating popup back to fullscreen [VideoPage] without interrupting playback. */
    fun expandToFullscreen(context: Context) {
        runOnMain {
            val app = context.applicationContext
            val request = PlaybackEngine.currentRequest() ?: pendingRequest.value
            detachWindow()
            PlaybackEngine.onPopupVisibilityChanged(false, app)
            PageController.requestFullscreenFromPopup()
            if (request != null) {
                VideoPage.open(app, request)
            }
        }
    }

    /** Detaches the popup overlay without stopping playback (e.g. when returning to full page). */
    fun dismissOverlayOnly() {
        if (!isActive) return
        runOnMain {
            detachWindow()
            PlaybackEngine.onPopupVisibilityChanged(false)
            pendingRequest.value = null
        }
    }

    internal fun onEngineReleased() {
        if (!isActive) return
        runOnMain {
            detachWindow()
            pendingRequest.value = null
        }
    }

    /** Closes the floating popup overlay and stops its playback. */
    fun close() {
        runOnMain {
            detachWindow()
            PlaybackEngine.onPopupVisibilityChanged(false)
            PlaybackEngine.release()
            pendingRequest.value = null
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun ensureOverlayPermission(context: Context): Boolean {
        if (Settings.canDrawOverlays(context)) return true
        val activity = findActivity(context)
        val packageUri = Uri.parse("package:${context.packageName}")
        val openSettings = {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
        if (activity != null && !activity.isFinishing && !activity.isDestroyed) {
            val uiTheme = runCatching {
                when (VideoPage.host.preferences.theme) {
                    PageTheme.LIGHT -> UiTheme.LIGHT
                    PageTheme.BLACK -> UiTheme.BLACK
                    PageTheme.DARK -> UiTheme.DARK
                }
            }.getOrDefault(UiTheme.DARK)
            MainScope().launch {
                val title = getString(Res.string.vp_popup_permission_title)
                val message = getString(Res.string.vp_popup_permission_message)
                val allow = getString(Res.string.vp_popup_permission_allow)
                val cancel = getString(Res.string.vp_cancel)
                if (!activity.isFinishing && !activity.isDestroyed) {
                    showInfoBoxDialog(
                        context = activity,
                        theme = uiTheme,
                        title = title,
                        message = message,
                        primaryLabel = allow,
                        onPrimary = { openSettings() },
                        doodle = InfoboxDoodle.INFO,
                        secondaryLabel = cancel
                    )
                }
            }
        } else {
            MainScope().launch {
                Toast.makeText(
                    context.applicationContext,
                    getString(Res.string.vp_popup_permission_message),
                    Toast.LENGTH_LONG
                ).show()
            }
            openSettings()
        }
        return false
    }

    @SuppressLint("RtlHardcoded")
    private fun showWindow(app: Context) {
        // An existing popup keeps the user's drag/resize position. Re-opening a video in it must
        // not teleport the window back to the top-left corner.
        if (overlayView != null) return
        val wm = ContextCompat.getSystemService(app, WindowManager::class.java) ?: return
        windowManager = wm

        val (screenW, screenH) = screenBounds(wm, app)
        val density = app.resources.displayMetrics.density
        val isTablet = app.resources.configuration.smallestScreenWidthDp >= 600
        val defaultWidthPx = ((if (isTablet) DEFAULT_TABLET_WIDTH_DP else DEFAULT_PHONE_WIDTH_DP) * density).roundToInt()
        val minWidthPx = (MIN_WIDTH_DP * density).roundToInt()
        val initialWidth = defaultWidthPx.coerceIn(minWidthPx, maxOf(minWidthPx, screenW))
        val initialHeight = (initialWidth / currentAspectRatio).roundToInt()
            .coerceIn((minWidthPx * 9f / 16f).roundToInt(), maxOf(1, screenH))

        val params = WindowManager.LayoutParams(
            initialWidth,
            initialHeight,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            ACTIVE_FLAGS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = 0
            y = 0
        }
        layoutParams = params

        val owner = PopupOverlayOwner().apply { onAttach() }
        lifecycleOwner = owner

        val view = ComposeView(app).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setContent {
                val theme = runCatching { VideoPage.host.preferences.theme }.getOrDefault(PageTheme.DARK)
                VideoPageTheme(theme, DEFAULT_ACCENT) {
                    PopupOverlayContent(
                        app = app,
                        onKeepScreenOn = ::setKeepScreenOn,
                        onAspectRatio = ::updateAspectRatio,
                        onMoveBy = ::moveBy,
                        onResizeBy = ::resizeBy
                    )
                }
            }
        }
        overlayView = view
        runCatching { wm.addView(view, params) }.onFailure {
            detachWindow()
        }
    }

    private fun detachWindow() {
        val view = overlayView
        val wm = windowManager
        overlayView = null
        layoutParams = null
        if (view != null && wm != null) {
            runCatching { wm.removeViewImmediate(view) }
        }
        lifecycleOwner?.onDetach()
        lifecycleOwner = null
    }

    private fun setKeepScreenOn(keepOn: Boolean) {
        val params = layoutParams ?: return
        val view = overlayView ?: return
        val wm = windowManager ?: return
        val targetFlags = if (keepOn) ACTIVE_FLAGS else IDLE_FLAGS
        if (params.flags != targetFlags) {
            params.flags = targetFlags
            runCatching { wm.updateViewLayout(view, params) }
        }
    }

    private fun updateAspectRatio(ratio: Float) {
        val clamped = ratio.coerceIn(0.6f, 2.2f)
        if (abs(clamped - currentAspectRatio) < 0.02f) return
        currentAspectRatio = clamped
        val params = layoutParams ?: return
        updatePositionAndSize(params.x, params.y, params.width)
    }

    private fun moveBy(dx: Float, dy: Float) {
        val params = layoutParams ?: return
        updatePositionAndSize(
            x = params.x + dx.roundToInt(),
            y = params.y + dy.roundToInt(),
            widthPx = params.width
        )
    }

    private fun resizeBy(zoom: Float) {
        val params = layoutParams ?: return
        if (abs(zoom - 1f) < 0.005f) return
        updatePositionAndSize(
            x = params.x,
            y = params.y,
            widthPx = (params.width * zoom).roundToInt()
        )
    }

    private fun updatePositionAndSize(x: Int, y: Int, widthPx: Int?) {
        val params = layoutParams ?: return
        val view = overlayView ?: return
        val wm = windowManager ?: return
        val app = view.context
        val (screenW, screenH) = screenBounds(wm, app)
        val density = app.resources.displayMetrics.density
        val minWidthPx = (MIN_WIDTH_DP * density).roundToInt()
        val maxWidthPx = maxOf(minWidthPx, screenW)
        val targetW = (widthPx ?: params.width).coerceIn(minWidthPx, maxWidthPx)
        val targetH = (targetW / currentAspectRatio).roundToInt().coerceIn(minWidthPx / 2, maxOf(1, screenH))

        params.width = targetW
        params.height = targetH
        params.x = x.coerceIn(0, maxOf(0, screenW - targetW))
        params.y = y.coerceIn(0, maxOf(0, screenH - targetH))
        runCatching { wm.updateViewLayout(view, params) }
    }

    private fun screenBounds(wm: WindowManager, context: Context): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = wm.currentWindowMetrics
            val bounds = metrics.bounds
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            (bounds.width() - insets.left - insets.right).coerceAtLeast(1) to
                (bounds.height() - insets.top - insets.bottom).coerceAtLeast(1)
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getMetrics(dm)
            dm.widthPixels.coerceAtLeast(1) to dm.heightPixels.coerceAtLeast(1)
        }
    }

    private tailrec fun findActivity(context: Context): Activity? = when (context) {
        is Activity -> context
        is ContextWrapper -> findActivity(context.baseContext)
        else -> null
    }
}

@Composable
private fun PopupOverlayContent(
    app: Context,
    onKeepScreenOn: (Boolean) -> Unit,
    onAspectRatio: (Float) -> Unit,
    onMoveBy: (Float, Float) -> Unit,
    onResizeBy: (Float) -> Unit
) {
    val player by PlaybackEngine.player.collectAsState()
    val nowPlaying by PlaybackEngine.nowPlaying.collectAsState()
    val pending by VideoPopup.pendingRequest.collectAsState()
    val playerState = rememberPlayerUiState(player)
    val rawPlayer by PlaybackEngine.rawPlayer.collectAsState()

    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }

    val thumbnailUrl = nowPlaying?.request?.thumbnailUrl ?: pending?.thumbnailUrl
    val isLoading = nowPlaying == null && pending != null

    LaunchedEffect(playerState.isPlaying) {
        onKeepScreenOn(playerState.isPlaying)
    }

    LaunchedEffect(rawPlayer?.videoSize) {
        val size = rawPlayer?.videoSize ?: return@LaunchedEffect
        if (size.width > 0 && size.height > 0) {
            onAspectRatio(size.width.toFloat() / size.height.toFloat())
        }
    }

    LaunchedEffect(controlsVisible, interactionTick, playerState.isPlaying) {
        if (controlsVisible && playerState.isPlaying) {
            delay(CONTROLS_HIDE_DELAY_MS)
            controlsVisible = false
        }
    }

    val playPause = {
        interactionTick++
        val current = player
        when {
            current == null -> Unit
            playerState.hasEnded -> {
                current.seekTo(0)
                current.play()
            }
            current.playWhenReady -> current.pause()
            else -> current.play()
        }
    }

    Surface(
        color = Color.Black,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        shadowElevation = 10.dp,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var moved = false
                    var zoomed = false
                    var consumedByChild = false
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.any { it.isConsumed }) {
                            consumedByChild = true
                        }
                        val pressed = event.changes.count { it.pressed }
                        if (pressed >= 2) {
                            val zoom = event.calculateZoom()
                            if (abs(zoom - 1f) > 0.01f) {
                                zoomed = true
                                onResizeBy(zoom)
                                event.changes.forEach { it.consume() }
                            }
                        } else if (pressed == 1 && !consumedByChild) {
                            val pan = event.calculatePan()
                            if (abs(pan.x) > 1.5f || abs(pan.y) > 1.5f) {
                                moved = true
                                onMoveBy(pan.x, pan.y)
                                event.changes.forEach { it.consume() }
                            }
                        } else {
                            @Suppress("UNUSED_EXPRESSION")
                            event.calculateCentroid()
                        }
                    } while (event.changes.any { it.pressed })

                    if (!moved && !zoomed && !consumedByChild) {
                        interactionTick++
                        controlsVisible = !controlsVisible
                    }
                }
            }
    ) {
        Box(Modifier.fillMaxSize()) {
            val shutter: @Composable () -> Unit = {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    if (thumbnailUrl != null) {
                        AsyncImage(
                            model = thumbnailUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (isLoading || playerState.playbackState == PlaybackConsts.STATE_IDLE) {
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
                    }
                }
            }

            val activePlayer = player
            if (activePlayer != null) {
                VideoPlayerSurface(
                    player = activePlayer,
                    modifier = Modifier.fillMaxSize(),
                    shutter = shutter
                )
            } else {
                shutter()
            }

            if (isLoading || playerState.isBuffering) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 3.dp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(28.dp)
                )
            }

            AnimatedVisibility(
                visible = controlsVisible || !playerState.isPlaying || playerState.hasEnded,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.36f))
                ) {
                    // Only 3 controls: Close (top-left), Fullscreen (top-right), Play/Pause (center)
                    PopupCircleButton(
                        icon = PageIcons.Close,
                        description = stringResource(Res.string.vp_close),
                        onClick = { VideoPopup.close() },
                        size = 34.dp,
                        iconSize = 18.dp,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    )
                    PopupCircleButton(
                        icon = PageIcons.Fullscreen,
                        description = stringResource(Res.string.vp_fullscreen),
                        onClick = { VideoPopup.expandToFullscreen(app) },
                        size = 34.dp,
                        iconSize = 18.dp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    )
                    if (!isLoading && !playerState.isBuffering) {
                        val icon = when {
                            playerState.hasEnded -> PageIcons.Replay
                            playerState.isPlaying -> PageIcons.Pause
                            else -> PageIcons.Play
                        }
                        val label = when {
                            playerState.hasEnded -> stringResource(Res.string.vp_replay)
                            playerState.isPlaying -> stringResource(Res.string.vp_pause)
                            else -> stringResource(Res.string.vp_play)
                        }
                        PopupCircleButton(
                            icon = icon,
                            description = label,
                            onClick = playPause,
                            size = 46.dp,
                            iconSize = 24.dp,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PopupCircleButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    size: Dp,
    iconSize: Dp,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = Color.White,
            modifier = Modifier.size(iconSize)
        )
    }
}

private class PopupOverlayOwner : LifecycleRegistryOwnerShim(), SavedStateRegistryOwner, ViewModelStoreOwner {
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    override val viewModelStore: ViewModelStore
        get() = store

    fun onAttach() {
        savedStateController.performRestore(null)
        handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        handleLifecycleEvent(Lifecycle.Event.ON_START)
        handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun onDetach() {
        handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
    }
}

private open class LifecycleRegistryOwnerShim : androidx.lifecycle.LifecycleOwner {
    private val registry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = registry

    protected fun handleLifecycleEvent(event: Lifecycle.Event) {
        registry.handleLifecycleEvent(event)
    }
}
