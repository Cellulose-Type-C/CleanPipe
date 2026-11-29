package org.cleanpipe.subscriptions.ui

import org.cleanpipe.ui.platform.PlatformLog
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.cleanpipe.subscriptions.Channel
import org.cleanpipe.subscriptions.ChannelGroup
import org.cleanpipe.subscriptions.Subscriptions

/** How the channel list is ordered. */
internal enum class ChannelSort { NAME, SUBSCRIBERS, LATEST }

/** The channel list with the user's filter, group and order applied. */
@Immutable
internal data class ChannelsState(
    /** False until the channels are read. */
    val loaded: Boolean,
    /** How many channels the user follows, whatever is filtered out. */
    val total: Int,
    /** Every followed channel, whatever the filter hides. */
    val all: List<Channel>,
    /** What the list shows: [all] narrowed and ordered. */
    val channels: List<Channel>,
    val groups: List<ChannelGroup>,
    /** The group the list is narrowed to, if any. */
    val group: ChannelGroup?,
    val filter: String,
    val sort: ChannelSort
)

internal class ChannelsViewModel(private val savedState: SavedStateHandle) : ViewModel() {
    private val host = Subscriptions.host

    private val filter = savedState.getStateFlow(KEY_FILTER, "")
    private val sort = savedState.getStateFlow(KEY_SORT, ChannelSort.NAME.ordinal).map { ChannelSort.entries[it] }
    private val groupId = savedState.getStateFlow(KEY_GROUP, NO_GROUP)

    private val channels = host.channels
        .map<List<Channel>, List<Channel>?> { it }
        .onStart { emit(null) }
        .catch { error ->
            PlatformLog.w(TAG, "Could not load the channels", error)
            emit(emptyList())
        }

    private val groups = host.groups.catch { error ->
        PlatformLog.w(TAG, "Could not load the groups", error)
        emit(emptyList())
    }

    /** When each channel last uploaded, from the stored feed (for ordering by latest video). */
    private val latestUpload = host.feed.state.map { feed ->
        buildMap<String, Instant> {
            for (video in feed.videos) {
                val channelUrl = video.channelUrl ?: continue
                val at = video.uploadedAt ?: continue
                if (at.isAfter(this[channelUrl] ?: Instant.MIN)) put(channelUrl, at)
            }
        }
    }.catch { emit(emptyMap()) }

    val state: StateFlow<ChannelsState> = combine(channels, groups, latestUpload, filter, sort) { channels, groups, latest, filter, sort ->
        Inputs(channels, groups, latest, filter, sort)
    }.combine(groupId) { inputs, selectedGroup ->
        build(inputs, selectedGroup)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        ChannelsState(loaded = false, total = 0, all = emptyList(), channels = emptyList(), groups = emptyList(), group = null, filter = "", sort = ChannelSort.NAME)
    )

    fun setFilter(text: String) {
        savedState[KEY_FILTER] = text
    }

    fun setSort(sort: ChannelSort) {
        savedState[KEY_SORT] = sort.ordinal
    }

    /** Narrows the list to a group, or back to everyone with null. */
    fun selectGroup(id: Long?) {
        savedState[KEY_GROUP] = id ?: NO_GROUP
    }

    fun setNotifications(channel: Channel, enabled: Boolean) = act("change notifications") { host.setNotifications(channel, enabled) }

    fun unsubscribe(channel: Channel) = act("unsubscribe") { host.unsubscribe(channel) }

    /** Puts [channel] in exactly the groups [groupIds] and takes it out of the others. */
    fun setGroups(channel: Channel, groupIds: Set<Long>) = act("change the groups of a channel") {
        for (group in state.value.groups) {
            val shouldBeIn = group.id in groupIds
            if ((channel.id in group.channelIds) == shouldBeIn) continue
            val members = if (shouldBeIn) group.channelIds + channel.id else group.channelIds - channel.id
            host.saveGroup(group.id, group.name, members)
        }
    }

    private fun act(what: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PlatformLog.w(TAG, "Could not $what", e)
            }
        }
    }

    private class Inputs(
        val channels: List<Channel>?,
        val groups: List<ChannelGroup>,
        val latest: Map<String, Instant>,
        val filter: String,
        val sort: ChannelSort
    )

    private fun build(inputs: Inputs, selectedGroup: Long): ChannelsState {
        val all = inputs.channels ?: return ChannelsState(false, 0, emptyList(), emptyList(), inputs.groups, null, inputs.filter, inputs.sort)
        // A group that was deleted meanwhile no longer narrows anything.
        val group = inputs.groups.firstOrNull { it.id == selectedGroup }
        val query = inputs.filter.trim()
        val shown = all
            .filter { group == null || it.id in group.channelIds }
            .filter { query.isEmpty() || it.name.contains(query, ignoreCase = true) }
        val ordered = when (inputs.sort) {
            ChannelSort.NAME -> shown
            ChannelSort.SUBSCRIBERS -> shown.sortedByDescending { it.subscriberCount }
            ChannelSort.LATEST -> shown.sortedByDescending { inputs.latest[it.url] ?: Instant.EPOCH }
        }
        return ChannelsState(true, all.size, all, ordered, inputs.groups, group, inputs.filter, inputs.sort)
    }

    private companion object {
        const val TAG = "ChannelsViewModel"
        const val KEY_FILTER = "filter"
        const val KEY_SORT = "sort"
        const val KEY_GROUP = "group"
        const val NO_GROUP = -1L
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
