package org.cleanpipe.videopage.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.TypedValue
import android.view.OrientationEventListener
import android.view.Surface
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.core.content.getSystemService
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import org.cleanpipe.ui.isWebUri
import org.cleanpipe.videopage.LayerListener
import org.cleanpipe.videopage.PageLayer
import org.cleanpipe.videopage.VideoPage
import org.cleanpipe.videopage.data.channelName
import org.cleanpipe.videopage.data.channelUrl
import org.cleanpipe.videopage.playback.PlaybackEngine
import org.cleanpipe.videopage.resources.Res
import org.cleanpipe.videopage.resources.vp_added_to_play_mode_queue
import org.cleanpipe.videopage.resources.vp_link_copied
import org.cleanpipe.videopage.resources.vp_notifications_unavailable
import org.cleanpipe.videopage.resources.vp_start_play_mode_first
import org.cleanpipe.videopage.ui.sections.InfoCardActions
import org.cleanpipe.videopage.ui.theme.DEFAULT_ACCENT
import org.cleanpipe.videopage.ui.theme.VideoPageTheme
import org.jetbrains.compose.resources.getString
import org.cleanpipe.extractor.stream.StreamInfo

/**
 * The page layer inside the app's main screen: a full-screen Compose view on top of the app that
 * shows the page, the mini player or nothing. It also owns what the old activity did: rotation
 * and fullscreen, Back, and what happens to playback when the screen goes away.
 */
internal class VideoPageOverlay(
    private val activity: AppCompatActivity,
    container: ViewGroup,
    private val listener: LayerListener
) : PageLayer, DefaultLifecycleObserver {

    private val viewModel = ViewModelProvider(activity)[VideoPageViewModel::class.java]
    private var started = false
    private var isLandscape by mutableStateOf(isLandscape(activity.resources.configuration))
    private var isLargeScreen by mutableStateOf(isLargeScreen(activity.resources.configuration))
    private var miniBottomShiftPx by mutableStateOf(0f)

    /** Tablets are landscape when held normally, and the sensor angles start from there. */
    private val naturallyLandscape = naturallyLandscape()
    private val orientationListener = object : OrientationEventListener(activity) {
        override fun onOrientationChanged(degrees: Int) = unlockOrientationWhenAligned(degrees)
    }

    // region Actions

    private fun currentInfo(): StreamInfo? = (viewModel.details.value as? DetailsState.Loaded)?.info

    private fun withInfo(block: (StreamInfo) -> Unit) {
        currentInfo()?.let(block)
    }

    private fun minimize() {
        PageController.settle(PageMode.MINI)
    }

    private val actions = InfoCardActions(
        onOpenDescription = {},
        onOpenChannel = {
            val request = viewModel.request.value
            val info = currentInfo()
            val url = info?.channelUrl ?: request?.uploaderUrl
            val serviceId = info?.serviceId ?: request?.serviceId
            if (!url.isNullOrEmpty() && serviceId != null) {
                // The channel opens in the app; the video keeps playing in the mini player (the page
                // closes instead if it plays nothing while Play mode has the sound).
                minimize()
                VideoPage.host.openChannel(activity, serviceId, url, info?.channelName ?: request?.uploaderName.orEmpty())
            }
        },
        onToggleSubscription = { viewModel.toggleSubscription() },
        onToggleNotifications = {
            if (VideoPage.host.subscriptions.notificationsAvailable) {
                viewModel.toggleNotifications()
            } else {
                MainScope().launch {
                    Toast.makeText(activity, getString(Res.string.vp_notifications_unavailable), Toast.LENGTH_LONG).show()
                }
            }
        },
        onLike = { viewModel.toggleLike() },
        onDislike = { viewModel.toggleDislike() },
        onShare = {
            withInfo { info ->
                val send = Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, info.name)
                    .putExtra(Intent.EXTRA_TEXT, info.url)
                activity.startActivity(Intent.createChooser(send, info.name))
            }
        },
        onPlayMode = {
            withInfo { info ->
                // Play mode has a page of its own, so close the video page UI without releasing
                // the shared player before the audio handoff takes over.
                VideoPage.host.playInPlayMode(activity, info)
                PageController.close()
            }
        },
        onEnqueuePlayMode = {
            withInfo { info ->
                val messageRes = if (VideoPage.host.enqueueInPlayMode(info)) {
                    Res.string.vp_added_to_play_mode_queue
                } else {
                    Res.string.vp_start_play_mode_first
                }
                MainScope().launch {
                    Toast.makeText(activity, getString(messageRes), Toast.LENGTH_SHORT).show()
                }
            }
        },
        onDownload = { withInfo { VideoPage.host.openDownloadDialog(activity, it) } },
        onSave = { withInfo { VideoPage.host.openAddToPlaylist(activity, it) } },
        onPopup = {
            withInfo { info ->
                // Keep the shared player and its surface alive: PiP re-parents this same video.
                VideoPage.host.openInPopup(activity, info)
            }
        },
        onOpenInBrowser = {
            viewModel.request.value?.url?.let { url ->
                // The url comes from the extractor; only web ones are handed to the system.
                if (isWebUri(url)) {
                    runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                }
            }
        },
        onCopyLink = {
            viewModel.request.value?.url?.let { url ->
                activity.getSystemService<ClipboardManager>()?.setPrimaryClip(ClipData.newPlainText(url, url))
                // Android 13+ confirms clipboard writes itself.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    MainScope().launch {
                        Toast.makeText(activity, getString(Res.string.vp_link_copied), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    )

    // endregion

    /** However the page closes (here, or for Play mode from elsewhere), it forgets its video. */
    private val closeListener: () -> Unit = {
        viewModel.close()
        if (!isLargeScreen && activity.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    private val expandFullscreenListener: () -> Unit = { enterFullscreenIfNeeded() }

    init {
        PageController.addCloseListener(closeListener)
        PageController.addExpandFullscreenListener(expandFullscreenListener)
        val accent = themeAccent()
        val view = ComposeView(activity).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                VideoPageTheme(VideoPage.host.preferences.theme, accent) {
                    PageLayer(
                        viewModel = viewModel,
                        actions = actions,
                        // The app's bottom navigation is 64dp; the card floats 8dp above it.
                        miniBottomMargin = 72.dp,
                        // On a phone, turning it sideways is the way into fullscreen.
                        landscapeIsFullscreen = isLandscape && !isLargeScreen,
                        onToggleFullscreen = ::toggleFullscreen,
                        onLayerChanged = listener::onLayerChanged,
                        onDismiss = ::dismiss,
                        miniBottomShiftPx = { miniBottomShiftPx }
                    )
                }
            }
        }
        container.addView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        activity.lifecycle.addObserver(this)
        // Build the player while the app is idle, so the first tap on a video doesn't pay for it.
        Looper.myQueue().addIdleHandler {
            if (!activity.isDestroyed) PlaybackEngine.warmUp(activity)
            false
        }
        activity.addOnConfigurationChangedListener(::onConfigurationChanged)
        // The main screen is recreated when it rotates, so a new layer starts here too.
        onConfigurationChanged(activity.resources.configuration)
    }

    private fun onConfigurationChanged(configuration: Configuration) {
        isLandscape = isLandscape(configuration)
        isLargeScreen = isLargeScreen(configuration)
        // A phone turned back upright by the user leaves fullscreen, even if it was asked for with
        // the button. While the orientation is still locked, the turn to landscape is on its way.
        if (!isLargeScreen && !isLandscape &&
            !PageController.pendingFullscreenFromPopup &&
            activity.requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        ) {
            PageController.fullscreenRequested.value = false
        }
    }

    override fun handleBack(): Boolean = PageController.handleBack()

    override fun setMiniBottomOffsetPx(offsetPx: Float) {
        miniBottomShiftPx = offsetPx
    }

    override fun onStart(owner: LifecycleOwner) {
        if (!started) {
            started = true
            PageController.startedLayers++
        }
        PlaybackEngine.onOverlayVisibilityChanged(true)
        if (orientationListener.canDetectOrientation()) orientationListener.enable()
        if (PageController.pendingFullscreenFromPopup) {
            enterFullscreenIfNeeded()
        }
    }

    private fun enterFullscreenIfNeeded() {
        PageController.pendingFullscreenFromPopup = false
        PageController.fullscreenRequested.value = true
        if (!isLargeScreen && !isLandscape) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        if (started) {
            started = false
            PageController.startedLayers--
        }
        orientationListener.disable()
        if (!activity.isChangingConfigurations) {
            // Hidden but not closed: keep the sound going, stop decoding pictures nobody sees.
            PlaybackEngine.onOverlayVisibilityChanged(false)
        }
    }

    override fun onDestroy(owner: LifecycleOwner) {
        if (started) {
            started = false
            PageController.startedLayers--
        }
        if (activity.isFinishing && !org.cleanpipe.videopage.VideoPopup.isActive) {
            // Leaving the app's main screen closes the video unless the floating popup owns it.
            dismiss()
        }
        PageController.removeCloseListener(closeListener)
        PageController.removeExpandFullscreenListener(expandFullscreenListener)
    }

    /** Stops the video and closes the page; [closeListener] then forgets the video shown. */
    private fun dismiss() {
        VideoPage.close()
    }

    // region Fullscreen

    private fun isLandscape(configuration: Configuration) =
        configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    /** Tablets show the page in either orientation, so fullscreen never turns the screen. */
    private fun isLargeScreen(configuration: Configuration) =
        configuration.smallestScreenWidthDp >= LARGE_SCREEN_MIN_WIDTH_DP

    private fun naturallyLandscape(): Boolean {
        @Suppress("DEPRECATION")
        val rotation = activity.windowManager.defaultDisplay.rotation
        val turned = rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270
        return isLandscape(activity.resources.configuration) != turned
    }

    private fun isAutoRotateOn(): Boolean =
        Settings.System.getInt(activity.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1

    /**
     * The sensor listener can fire dozens of times a second while the device moves, and each
     * direct read is a binder call into the settings provider, so the value is cached briefly.
     */
    private var autoRotateCache: Pair<Long, Boolean>? = null

    private fun isAutoRotateOnCached(): Boolean {
        val now = SystemClock.elapsedRealtime()
        autoRotateCache?.takeIf { now - it.first < 1_000 }?.let { return it.second }
        return isAutoRotateOn().also { autoRotateCache = now to it }
    }

    private fun toggleFullscreen() {
        if (isLargeScreen) {
            PageController.fullscreenRequested.value = !PageController.fullscreenRequested.value
            return
        }
        val fullscreen = PageController.fullscreenRequested.value || isLandscape
        if (fullscreen) {
            PageController.fullscreenRequested.value = false
            activity.requestedOrientation = if (isAutoRotateOn()) {
                // Stay upright until the phone is actually held upright, then follow the sensor again.
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } else {
                // With auto-rotate off the system keeps the phone upright by itself.
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        } else {
            PageController.fullscreenRequested.value = true
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    /**
     * Gives the orientation back to the system once the device is held the way the screen is
     * locked. With auto-rotate off the lock stays: unlocking would turn a fullscreen video back
     * upright while the phone is held sideways.
     */
    private fun unlockOrientationWhenAligned(degrees: Int) {
        if (degrees == OrientationEventListener.ORIENTATION_UNKNOWN) return
        val locked = activity.requestedOrientation
        if (locked != ActivityInfo.SCREEN_ORIENTATION_PORTRAIT &&
            locked != ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        ) {
            return
        }
        if (!isAutoRotateOnCached()) return
        // Angles from the portrait position, whichever way the device is held normally.
        val angle = if (naturallyLandscape) (degrees + 90) % 360 else degrees
        val upright = angle < 20 || angle > 340
        val sideways = angle in 70..110 || angle in 250..290
        if ((locked == ActivityInfo.SCREEN_ORIENTATION_PORTRAIT && upright) ||
            (locked == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE && sideways)
        ) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // endregion

    /** The app's accent color from its theme, falling back to CleanPipe red. */
    private fun themeAccent(): Color {
        val value = TypedValue()
        return if (activity.theme.resolveAttribute(androidx.appcompat.R.attr.colorAccent, value, true) &&
            value.type >= TypedValue.TYPE_FIRST_COLOR_INT && value.type <= TypedValue.TYPE_LAST_COLOR_INT
        ) {
            Color(value.data)
        } else {
            DEFAULT_ACCENT
        }
    }
}

private const val LARGE_SCREEN_MIN_WIDTH_DP = 600
