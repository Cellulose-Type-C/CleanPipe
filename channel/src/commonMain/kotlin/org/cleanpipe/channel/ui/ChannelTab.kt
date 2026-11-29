package org.cleanpipe.channel.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.cleanpipe.channel.ChannelPage
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.components.VideoRowActions
import org.cleanpipe.ui.menu.VideoMenuSheet
import org.cleanpipe.ui.platform.PlatformActivity
import org.cleanpipe.ui.platform.PlatformBackHandler
import org.cleanpipe.ui.platform.PlatformFragment
import org.cleanpipe.ui.platform.openWebLink
import org.cleanpipe.ui.platform.rememberPlatformContext
import org.cleanpipe.ui.platform.showToast
import org.cleanpipe.ui.shareText
import org.jetbrains.compose.resources.getString

private enum class DesktopChannelSheet { SUBSCRIPTION, GROUPS }

/**
 * Multiplatform Channel screen composable for non-Fragment hosts (Desktop/Linux).
 */
@Composable
fun ChannelTab(
    serviceId: Int,
    url: String,
    name: String,
    activity: PlatformActivity,
    fragment: PlatformFragment,
    onBack: () -> Unit
) {
    val host = ChannelPage.host
    val videoActions = host.videoActions
    val context = rememberPlatformContext()
    val viewModel: ChannelViewModel = viewModel(key = "channel:$serviceId:$url") {
        ChannelViewModel(
            SavedStateHandle(
                mapOf(
                    ChannelPage.ARG_SERVICE_ID to serviceId,
                    ChannelPage.ARG_URL to url,
                    ChannelPage.ARG_NAME to name
                )
            )
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    var menuFor by remember { mutableStateOf<VideoItem?>(null) }
    var sheet by rememberSaveable { mutableStateOf<DesktopChannelSheet?>(null) }

    PlatformBackHandler(enabled = state.search != null) {
        viewModel.closeSearch()
    }

    LaunchedEffect(viewModel) {
        viewModel.problems.collect { msg -> showToast(context, getString(msg)) }
    }

    val title = (state.profile as? ProfileState.Loaded)?.profile?.name ?: state.name
    val link = (state.profile as? ProfileState.Loaded)?.profile?.url ?: state.url

    ChannelContent(
        state = state,
        videos = VideoRowActions(
            open = { videoActions.open(context, it) },
            menu = { menuFor = it },
            press = videoActions::prefetch
        ),
        actions = ChannelActions(
            back = onBack,
            share = { shareText(context, title, link) },
            openInBrowser = { openWebLink(context, link) },
            reload = viewModel::load,
            select = viewModel::select,
            loadMore = viewModel::loadMore,
            retryList = viewModel::retry,
            subscribe = viewModel::subscribe,
            manageSubscription = { sheet = DesktopChannelSheet.SUBSCRIPTION },
            playAll = { videoActions.playAll(context, it) },
            openPlaylist = { host.openPlaylist(activity, it) },
            setSort = viewModel::setSort,
            retryAbout = viewModel::retryAbout,
            openSearch = viewModel::openSearch,
            closeSearch = viewModel::closeSearch,
            updateQuery = viewModel::updateQuery,
            submitSearch = viewModel::submitSearch,
            loadMoreSearch = viewModel::loadMoreSearch,
            retrySearch = viewModel::retrySearch
        )
    )

    VideoMenuSheet(menuFor?.copy(channelUrl = null), fragment, videoActions, onDismiss = { menuFor = null })

    when (sheet) {
        DesktopChannelSheet.SUBSCRIPTION -> SubscriptionSheet(
            channelName = title,
            notify = (state.follow as? FollowStatus.Following)?.notify == true,
            onNotify = viewModel::setNotifications,
            onGroups = { sheet = DesktopChannelSheet.GROUPS },
            onShare = { shareText(context, title, link) },
            onUnsubscribe = viewModel::unsubscribe,
            onDismiss = { sheet = null }
        )
        DesktopChannelSheet.GROUPS -> GroupsSheet(groups, viewModel::setInGroup, onDismiss = { sheet = null })
        null -> Unit
    }
}
