package org.cleanpipe.subscriptions.ui

import org.cleanpipe.ui.platform.PlatformLog
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.cleanpipe.subscriptions.Channel
import org.cleanpipe.subscriptions.ChannelGroup
import org.cleanpipe.subscriptions.Subscriptions

/** The editor of one group. */
@Immutable
internal data class GroupState(
    /** False until the group being edited is read. */
    val loaded: Boolean,
    val isNew: Boolean,
    val name: String,
    val channels: List<Channel>,
    val selected: Set<Long>,
    /** Whether something was changed since the editor opened. */
    val dirty: Boolean
) {
    val canSave: Boolean get() = name.isNotBlank()
}

internal class GroupViewModel(private val savedState: SavedStateHandle) : ViewModel() {
    private val host = Subscriptions.host

    /** The group being edited; null when making a new one. */
    private val groupId: Long? = savedState.get<Long>(ARG_GROUP_ID)?.takeIf { it >= 0 }

    private val name = MutableStateFlow(savedState[KEY_NAME] ?: "")
    private val selected = MutableStateFlow(savedState.get<LongArray>(KEY_SELECTED)?.toSet().orEmpty())
    private val loaded = MutableStateFlow(groupId == null || savedState[KEY_LOADED] ?: false)

    private val _finished = MutableStateFlow(false)

    /** Set once the group was saved, deleted or found gone, so the editor can close. */
    val finished: StateFlow<Boolean> = _finished.asStateFlow()

    private val _asking = MutableStateFlow(false)

    /** Whether the user is being asked to discard what they changed. */
    val askingToDiscard: StateFlow<Boolean> = _asking.asStateFlow()

    init {
        if (groupId != null && !loaded.value) {
            viewModelScope.launch {
                val group = try {
                    host.groups.first().firstOrNull { it.id == groupId }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    PlatformLog.w(TAG, "Could not load the group", e)
                    null
                }
                if (group == null) {
                    _finished.value = true
                } else {
                    name.value = group.name
                    selected.value = group.channelIds
                    remember()
                    loaded.value = true
                    savedState[KEY_LOADED] = true
                }
            }
        }
    }

    private val groups = host.groups.catch { emit(emptyList()) }
    private val channels = host.channels.catch { emit(emptyList()) }

    val state: StateFlow<GroupState> = combine(channels, groups, name, selected, loaded) { channels, groups, name, selected, loaded ->
        val original: ChannelGroup? = groups.firstOrNull { it.id == groupId }
        val dirty = if (original == null) {
            name.isNotBlank() || selected.isNotEmpty()
        } else {
            name != original.name || selected != original.channelIds
        }
        // A channel unsubscribed meanwhile can't stay ticked.
        val ids = channels.mapTo(HashSet()) { it.id }
        GroupState(loaded, groupId == null, name, channels, selected.filterTo(HashSet()) { it in ids }, dirty)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        GroupState(loaded = false, isNew = groupId == null, name = "", channels = emptyList(), selected = emptySet(), dirty = false)
    )

    fun setName(text: String) {
        name.value = text
        remember()
    }

    fun toggle(channel: Channel) {
        selected.value = if (channel.id in selected.value) selected.value - channel.id else selected.value + channel.id
        remember()
    }

    fun save() {
        val current = state.value
        if (!current.canSave) return
        act("save the group") {
            host.saveGroup(groupId, current.name.trim(), current.selected)
            _finished.value = true
        }
    }

    fun delete() {
        val id = groupId ?: return
        act("delete the group") {
            host.deleteGroup(id)
            _finished.value = true
        }
    }

    /** Leaving with changes asks first; leaving without just goes. Returns whether to leave now. */
    fun requestClose(): Boolean {
        if (!state.value.dirty) return true
        _asking.value = true
        return false
    }

    fun stopAsking() {
        _asking.value = false
    }

    private fun remember() {
        savedState[KEY_NAME] = name.value
        savedState[KEY_SELECTED] = selected.value.toLongArray()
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

    companion object {
        const val ARG_GROUP_ID = "group_id"
        private const val TAG = "GroupViewModel"
        private const val KEY_NAME = "name"
        private const val KEY_SELECTED = "selected"
        private const val KEY_LOADED = "loaded"
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}
