package org.cleanpipe.videopage

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import org.cleanpipe.ui.isWebUri
import org.cleanpipe.ui.platform.PlatformActivity
import org.cleanpipe.ui.platform.PlatformContext
import org.cleanpipe.ui.platform.PlatformFragmentActivity
import org.cleanpipe.ui.platform.copyToClipboard
import org.cleanpipe.ui.platform.openWebLink
import org.cleanpipe.ui.platform.rememberPlatformContext
import org.cleanpipe.ui.platform.shareText
import org.cleanpipe.ui.platform.showToast
import org.cleanpipe.videopage.data.channelName
import org.cleanpipe.videopage.data.channelUrl
import org.cleanpipe.videopage.playback.PlaybackEngine
import org.cleanpipe.videopage.resources.Res
import org.cleanpipe.videopage.resources.vp_added_to_play_mode_queue
import org.cleanpipe.videopage.resources.vp_link_copied
import org.cleanpipe.videopage.resources.vp_notifications_unavailable
import org.cleanpipe.videopage.resources.vp_start_play_mode_first
import org.cleanpipe.videopage.ui.LocalDesktopFullscreenCallback
import org.cleanpipe.videopage.ui.PageController
import org.cleanpipe.videopage.ui.PageLayer
import org.cleanpipe.videopage.ui.PageMode
import org.cleanpipe.videopage.ui.VideoPageViewModel
import org.cleanpipe.videopage.ui.sections.InfoCardActions
import org.cleanpipe.videopage.ui.theme.DEFAULT_ACCENT
import org.cleanpipe.videopage.ui.theme.VideoPageTheme
import org.jetbrains.compose.resources.getString

actual object VideoPage {
    actual val ACTION_SHOW_PAGE: String = "org.cleanpipe.videopage.SHOW_PAGE"

    internal actual val host: VideoPageHost
        get() = VideoPageState.host

    actual fun install(host: VideoPageHost) {
        VideoPageState.install(host)
    }

    actual fun open(context: PlatformContext, request: VideoRequest) {
        prefetch(request.serviceId, request.url)
        PageController.show(request)
    }

    actual fun openQueue(context: PlatformContext, requests: List<VideoRequest>, startIndex: Int) {
        VideoPageShared.openQueue(context, requests, startIndex)
    }

    actual fun enqueue(context: PlatformContext, request: VideoRequest) {
        VideoPageShared.enqueue(context, request)
    }

    actual fun prefetch(serviceId: Int, url: String) = VideoPageShared.prefetch(serviceId, url)

    actual fun close() = VideoPageShared.close()

    actual fun onOtherPlaybackStarted() = VideoPageShared.onOtherPlaybackStarted()

    actual fun onNetworkChanged() = VideoPageShared.onNetworkChanged()

    actual fun onAccountChanged() = VideoPageShared.onAccountChanged()

    /** Handles desktop Back / Escape key press inside an open video page or sheet. */
    fun handleBack(): Boolean = PageController.handleBack()

    /** Renders the animated video page + floating mini-player layer inside a Desktop window. */
    @Composable
    fun DesktopLayer(
        miniBottomMargin: Dp = 80.dp,
        accent: androidx.compose.ui.graphics.Color = DEFAULT_ACCENT,
        onFullscreenChanged: (Boolean) -> Unit = {},
        onLayerChanged: (expandFraction: Float, miniPlayerShown: Boolean) -> Unit = { _, _ -> }
    ) {
        val context = rememberPlatformContext()
        val viewModel: VideoPageViewModel = viewModel { VideoPageViewModel() }
        val scope = rememberCoroutineScope()

        LaunchedEffect(Unit) {
            PageController.startedLayers++
            PlaybackEngine.warmUp(context)
        }
        DisposableEffect(Unit) {
            val closeListener: () -> Unit = { viewModel.close() }
            PageController.addCloseListener(closeListener)
            onDispose {
                PageController.startedLayers = (PageController.startedLayers - 1).coerceAtLeast(0)
                PageController.removeCloseListener(closeListener)
            }
        }

        val actions = InfoCardActions(
            onOpenDescription = {},
            onOpenChannel = {
                val request = viewModel.request.value
                val info = (viewModel.details.value as? org.cleanpipe.videopage.ui.DetailsState.Loaded)?.info
                val url = info?.channelUrl ?: request?.uploaderUrl
                val serviceId = info?.serviceId ?: request?.serviceId
                if (!url.isNullOrEmpty() && serviceId != null) {
                    PageController.settle(PageMode.MINI)
                    host.openChannel(PlatformActivity.Default, serviceId, url, info?.channelName ?: request?.uploaderName.orEmpty())
                }
            },
            onToggleSubscription = { viewModel.toggleSubscription() },
            onToggleNotifications = {
                if (host.subscriptions.notificationsAvailable) {
                    viewModel.toggleNotifications()
                } else {
                    scope.launch { showToast(context, getString(Res.string.vp_notifications_unavailable), long = true) }
                }
            },
            onLike = { viewModel.toggleLike() },
            onDislike = { viewModel.toggleDislike() },
            onShare = {
                val info = (viewModel.details.value as? org.cleanpipe.videopage.ui.DetailsState.Loaded)?.info
                if (info != null) {
                    shareText(context, info.name, info.url, info.name)
                }
            },
            onPlayMode = {
                val info = (viewModel.details.value as? org.cleanpipe.videopage.ui.DetailsState.Loaded)?.info
                if (info != null) {
                    close()
                    host.playInPlayMode(PlatformActivity.Default, info)
                }
            },
            onEnqueuePlayMode = {
                val info = (viewModel.details.value as? org.cleanpipe.videopage.ui.DetailsState.Loaded)?.info
                if (info != null) {
                    scope.launch {
                        val res = if (host.enqueueInPlayMode(info)) {
                            Res.string.vp_added_to_play_mode_queue
                        } else {
                            Res.string.vp_start_play_mode_first
                        }
                        showToast(context, getString(res))
                    }
                }
            },
            onDownload = {
                val info = (viewModel.details.value as? org.cleanpipe.videopage.ui.DetailsState.Loaded)?.info
                if (info != null) host.openDownloadDialog(PlatformFragmentActivity.Default, info)
            },
            onSave = {
                val info = (viewModel.details.value as? org.cleanpipe.videopage.ui.DetailsState.Loaded)?.info
                if (info != null) host.openAddToPlaylist(PlatformFragmentActivity.Default, info)
            },
            onPopup = {
                val info = (viewModel.details.value as? org.cleanpipe.videopage.ui.DetailsState.Loaded)?.info
                if (info != null) {
                    close()
                    host.openInPopup(PlatformActivity.Default, info)
                }
            },
            onOpenInBrowser = {
                viewModel.request.value?.url?.let { url ->
                    if (isWebUri(url)) openWebLink(context, url)
                }
            },
            onCopyLink = {
                viewModel.request.value?.url?.let { url ->
                    copyToClipboard(context, "URL", url)
                    scope.launch { showToast(context, getString(Res.string.vp_link_copied)) }
                }
            }
        )

        CompositionLocalProvider(LocalDesktopFullscreenCallback provides onFullscreenChanged) {
            VideoPageTheme(host.preferences.theme, accent) {
                PageLayer(
                    viewModel = viewModel,
                    actions = actions,
                    miniBottomMargin = miniBottomMargin,
                    landscapeIsFullscreen = false,
                    onToggleFullscreen = {
                        PageController.fullscreenRequested.value = !PageController.fullscreenRequested.value
                    },
                    onLayerChanged = onLayerChanged,
                    onDismiss = ::close
                )
            }
        }
    }
}
