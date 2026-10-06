package org.cleanpipe.subscriptions.ui

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.cleanpipe.subscriptions.Channel
import org.cleanpipe.subscriptions.R
import org.cleanpipe.subscriptions.Subscriptions
import org.cleanpipe.ui.ComposeScreen
import org.cleanpipe.ui.components.ConfirmDialog
import org.cleanpipe.ui.shareText
import org.cleanpipe.ui.theme.UiTheme

/** Every channel the user follows, to filter, group, mute or unsubscribe from. */
class ChannelsScreen : ComposeScreen() {
    private val viewModel: ChannelsViewModel by viewModels()

    override val theme: UiTheme
        get() = Subscriptions.host.theme

    @Composable
    override fun Content() {
        val host = Subscriptions.host
        val state by viewModel.state.collectAsStateWithLifecycle()

        // The channels are kept by id, so what is open survives a rotation.
        var optionsId by rememberSaveable { mutableStateOf<Long?>(null) }
        var groupsId by rememberSaveable { mutableStateOf<Long?>(null) }
        var leaveId by rememberSaveable { mutableStateOf<Long?>(null) }
        fun channelOf(id: Long?): Channel? = id?.let { wanted -> state.all.firstOrNull { it.id == wanted } }

        val actions = ChannelsActions(
            back = ::goBack,
            importExport = { host.showScreen(requireActivity(), Subscriptions.importScreen()) },
            setFilter = viewModel::setFilter,
            setSort = viewModel::setSort,
            selectGroup = viewModel::selectGroup,
            editGroup = { host.showScreen(requireActivity(), Subscriptions.groupScreen(it.id)) },
            open = { host.openChannel(requireActivity(), it) },
            setNotifications = viewModel::setNotifications,
            options = { optionsId = it.id }
        )
        ChannelsContent(state, actions)

        channelOf(optionsId)?.let { channel ->
            ChannelOptionsSheet(
                channel = channel,
                groups = state.groups,
                onDismiss = { optionsId = null },
                onOpen = { host.openChannel(requireActivity(), channel) },
                onNotify = { viewModel.setNotifications(channel, it) },
                onGroups = { groupsId = channel.id },
                onShare = { shareText(requireContext(), channel.name, channel.url) },
                onUnsubscribe = { leaveId = channel.id }
            )
        }
        channelOf(groupsId)?.let { channel ->
            ChannelGroupsSheet(
                channel = channel,
                groups = state.groups,
                onDismiss = { groupsId = null },
                onChange = { viewModel.setGroups(channel, it) },
                onEdit = { host.showScreen(requireActivity(), Subscriptions.groupScreen(it.id)) },
                onNewGroup = { host.showScreen(requireActivity(), Subscriptions.groupScreen(null)) }
            )
        }
        channelOf(leaveId)?.let { channel ->
            ConfirmDialog(
                title = stringResource(R.string.sb_unsubscribe_title, channel.name),
                message = stringResource(R.string.sb_unsubscribe_message),
                confirmLabel = stringResource(R.string.sb_unsubscribe),
                onConfirm = {
                    viewModel.unsubscribe(channel)
                    Toast.makeText(requireContext(), getString(R.string.sb_unsubscribed, channel.name), Toast.LENGTH_SHORT).show()
                },
                onDismiss = { leaveId = null }
            )
        }
    }
}
