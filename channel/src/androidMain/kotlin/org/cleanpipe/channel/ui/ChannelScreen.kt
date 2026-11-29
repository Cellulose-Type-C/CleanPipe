package org.cleanpipe.channel.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.cleanpipe.channel.ChannelPage
import org.cleanpipe.ui.ComposeScreen
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.isWebUri
import org.cleanpipe.ui.components.VideoRowActions
import org.cleanpipe.ui.menu.VideoMenuSheet
import org.cleanpipe.ui.shareText
import org.cleanpipe.ui.theme.UiTheme

/** Which sheet is open over the page. */
private enum class ChannelSheet { SUBSCRIPTION, GROUPS }

/** A channel: its banner, subscribe controls and lists of videos, shorts, live streams and playlists. */
class ChannelScreen : ComposeScreen() {
    private val viewModel: ChannelViewModel by viewModels()

    override val theme: UiTheme
        get() = ChannelPage.host.theme

    // The page's own bar sits over the banner and stays put.
    override val hidesHeaderOnScroll: Boolean
        get() = false

    /** Back leaves the search of the channel before it leaves the channel. */
    private val backFromSearch = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = viewModel.closeSearch()
    }

    override fun onViewCreated(view: android.view.View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backFromSearch)
    }

    @Composable
    override fun Content() {
        val host = ChannelPage.host
        val videoActions = host.videoActions
        val context = LocalContext.current
        val state by viewModel.state.collectAsStateWithLifecycle()
        val groups by viewModel.groups.collectAsStateWithLifecycle()
        var menuFor by remember { mutableStateOf<VideoItem?>(null) }
        var sheet by rememberSaveable { mutableStateOf<ChannelSheet?>(null) }

        SideEffect { backFromSearch.isEnabled = state.search != null }

        LaunchedEffect(Unit) {
            viewModel.problems.collect {
                Toast.makeText(context, org.jetbrains.compose.resources.getString(it), Toast.LENGTH_SHORT).show()
            }
        }

        val title = (state.profile as? ProfileState.Loaded)?.profile?.name ?: state.name
        val link = (state.profile as? ProfileState.Loaded)?.profile?.url ?: state.url

        ChannelContent(
            state = state,
            videos = VideoRowActions(
                open = { videoActions.open(requireContext(), it) },
                menu = { menuFor = it },
                press = videoActions::prefetch
            ),
            actions = ChannelActions(
                back = ::goBack,
                share = { shareText(requireContext(), title, link) },
                openInBrowser = { openInBrowser(link) },
                reload = viewModel::load,
                select = viewModel::select,
                loadMore = viewModel::loadMore,
                retryList = viewModel::retry,
                subscribe = viewModel::subscribe,
                manageSubscription = { sheet = ChannelSheet.SUBSCRIPTION },
                playAll = { videoActions.playAll(requireContext(), it) },
                openPlaylist = { host.openPlaylist(requireActivity(), it) },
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

        // The menu of a video on this page need not offer the page's own channel.
        VideoMenuSheet(menuFor?.copy(channelUrl = null), this, videoActions, onDismiss = { menuFor = null })

        when (sheet) {
            ChannelSheet.SUBSCRIPTION -> SubscriptionSheet(
                channelName = title,
                notify = (state.follow as? FollowStatus.Following)?.notify == true,
                onNotify = viewModel::setNotifications,
                onGroups = { sheet = ChannelSheet.GROUPS },
                onShare = { shareText(requireContext(), title, link) },
                onUnsubscribe = viewModel::unsubscribe,
                onDismiss = { sheet = null }
            )
            ChannelSheet.GROUPS -> GroupsSheet(groups, viewModel::setInGroup, onDismiss = { sheet = null })
            null -> Unit
        }
    }

    private fun openInBrowser(url: String) {
        // The url can come from the server (the channel about links); only web ones are opened.
        if (!isWebUri(url)) {
            return
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        runCatching { startActivity(intent) }
    }
}
