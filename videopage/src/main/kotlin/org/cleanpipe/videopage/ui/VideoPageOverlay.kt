package org.cleanpipe.videopage.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Looper
import android.util.TypedValue
import android.view.OrientationEventListener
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
import org.cleanpipe.videopage.LayerListener
import org.cleanpipe.videopage.PageLayer
import org.cleanpipe.videopage.R
import org.cleanpipe.videopage.VideoPage
import org.cleanpipe.videopage.data.channelName
import org.cleanpipe.videopage.data.channelUrl
import org.cleanpipe.videopage.playback.PlaybackEngine
import org.cleanpipe.videopage.ui.sections.InfoCardActions
import org.cleanpipe.videopage.ui.theme.DEFAULT_ACCENT
import org.cleanpipe.videopage.ui.theme.VideoPageTheme
import org.schabi.newpipe.extractor.stream.StreamInfo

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
    private var isLandscape by mutableStateOf(isLandscape(activity.resources.configuration))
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
                // The channel opens in the app; the video keeps playing in the mini player.
                minimize()
                VideoPage.host.openChannel(activity, serviceId, url, info?.channelName ?: request?.uploaderName.orEmpty())
            }
        },
        onToggleSubscription = { viewModel.toggleSubscription() },
        onToggleNotifications = {
            if (VideoPage.host.subscriptions.notificationsAvailable) {
                viewModel.toggleNotifications()
            } else {
                Toast.makeText(activity, R.string.vp_notifications_unavailable, Toast.LENGTH_LONG).show()
            }
        },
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
                PlaybackEngine.existingPlayer()?.pause()
                VideoPage.host.playInPlayMode(activity, info)
            }
        },
        onDownload = { withInfo { VideoPage.host.openDownloadDialog(activity, it) } },
        onSave = { withInfo { VideoPage.host.openAddToPlaylist(activity, it) } },
        onPopup = {
            withInfo { info ->
                dismiss()
                VideoPage.host.openInPopup(activity, info)
            }
        },
        onOpenInBrowser = {
            viewModel.request.value?.url?.let { url ->
                runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            }
        },
        onCopyLink = {
            viewModel.request.value?.url?.let { url ->
                activity.getSystemService<ClipboardManager>()?.setPrimaryClip(ClipData.newPlainText(url, url))
                // Android 13+ confirms clipboard writes itself.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    Toast.makeText(activity, R.string.vp_link_copied, Toast.LENGTH_SHORT).show()
                }
            }
        }
    )

    // endregion

    init {
        PageController.attachedLayers++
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
                        isLandscape = isLandscape,
                        onToggleFullscreen = ::toggleFullscreen,
                        onLayerChanged = listener::onLayerChanged,
                        onDismiss = ::dismiss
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
        activity.addOnConfigurationChangedListener { isLandscape = isLandscape(it) }
    }

    override fun handleBack(): Boolean = PageController.handleBack()

    override fun onStart(owner: LifecycleOwner) {
        PlaybackEngine.setVideoTrackEnabled(true)
        if (orientationListener.canDetectOrientation()) orientationListener.enable()
    }

    override fun onStop(owner: LifecycleOwner) {
        orientationListener.disable()
        if (!activity.isChangingConfigurations) {
            // Hidden but not closed: keep the sound going, stop decoding pictures nobody sees.
            PlaybackEngine.setVideoTrackEnabled(false)
        }
    }

    override fun onDestroy(owner: LifecycleOwner) {
        PageController.attachedLayers--
        if (activity.isFinishing) {
            // Leaving the app's main screen closes the video.
            dismiss()
        }
    }

    private fun dismiss() {
        PlaybackEngine.release()
        viewModel.close()
        PageController.fullscreenRequested.value = false
        PageController.settle(PageMode.HIDDEN)
    }

    // region Fullscreen

    private fun isLandscape(configuration: Configuration) =
        configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    private fun toggleFullscreen() {
        val fullscreen = PageController.fullscreenRequested.value || isLandscape
        if (fullscreen) {
            PageController.fullscreenRequested.value = false
            // Stay upright until the phone is actually held upright, then follow the sensor again.
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            PageController.fullscreenRequested.value = true
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    private fun unlockOrientationWhenAligned(degrees: Int) {
        if (degrees == OrientationEventListener.ORIENTATION_UNKNOWN) return
        val upright = degrees < 20 || degrees > 340
        val sideways = degrees in 70..110 || degrees in 250..290
        val locked = activity.requestedOrientation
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
