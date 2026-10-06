package org.cleanpipe.channel.ui

import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.cleanpipe.channel.ChannelPage
import org.cleanpipe.channel.ChannelProfile
import org.cleanpipe.channel.ChannelTab
import org.cleanpipe.channel.ChannelTabKind
import org.cleanpipe.channel.GroupChoice
import org.cleanpipe.channel.PlaylistItem
import org.cleanpipe.channel.R
import org.cleanpipe.ui.VideoItem

/** Whether the channel is loaded. */
internal sealed interface ProfileState {
    data object Loading : ProfileState

    data object Failed : ProfileState

    @Immutable
    data class Loaded(val profile: ChannelProfile) : ProfileState
}

/** The user's subscription, which is not known for the first instant after the page opens. */
internal sealed interface FollowStatus {
    data object Unknown : FollowStatus

    data object NotFollowing : FollowStatus

    data class Following(val notify: Boolean) : FollowStatus
}

/** What one list of the channel holds so far. */
@Immutable
internal data class TabState(
    val videos: List<VideoItem> = emptyList(),
    val playlists: List<PlaylistItem> = emptyList(),
    val next: Any? = null,
    /** Whether the first page has arrived. */
    val loaded: Boolean = false,
    val loading: Boolean = false,
    val failed: Boolean = false
)

@Immutable
internal data class ChannelState(
    /** The name the page was opened with, shown until the channel loads. */
    val name: String,
    val url: String,
    val profile: ProfileState,
    val follow: FollowStatus,
    /** The lists to choose from, About last. Empty until the channel has loaded. */
    val tabs: List<ChannelTabKind>,
    val selected: ChannelTabKind?,
    val tab: TabState
)

@OptIn(ExperimentalCoroutinesApi::class)
internal class ChannelViewModel(private val savedState: SavedStateHandle) : ViewModel() {
    private val host = ChannelPage.host
    private val serviceId: Int = checkNotNull(savedState[ChannelPage.ARG_SERVICE_ID])
    private val url: String = checkNotNull(savedState[ChannelPage.ARG_URL])
    private val name: String = savedState[ChannelPage.ARG_NAME] ?: ""

    /** The address the channel is stored under: the one the page was opened with, then the channel's own. */
    private val address = MutableStateFlow(url)

    private val profile = MutableStateFlow<ProfileState>(ProfileState.Loading)
    private val tabs = MutableStateFlow<Map<ChannelTabKind, TabState>>(emptyMap())
    private val selected = savedState.getStateFlow<String?>(KEY_SELECTED, null)
    private val follow = address.flatMapLatest { host.follow(serviceId, it) }
        .map { if (it == null) FollowStatus.NotFollowing else FollowStatus.Following(it.notify) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), FollowStatus.Unknown)

    /** The groups the channel can be put in. */
    val groups: StateFlow<List<GroupChoice>> = address.flatMapLatest { host.groups(serviceId, it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val problemsOut = MutableSharedFlow<Int>(extraBufferCapacity = 1)

    /** Strings to tell the user about something that did not work. */
    val problems: SharedFlow<Int> = problemsOut

    val state: StateFlow<ChannelState> = combine(profile, tabs, selected, follow) { profile, tabs, selected, follow ->
        val kinds = (profile as? ProfileState.Loaded)?.profile?.shownTabs()?.map { it.kind }.orEmpty()
        val kind = kinds.firstOrNull { it.name == selected } ?: kinds.firstOrNull()
        ChannelState(name, url, profile, follow, kinds, kind, tabs[kind] ?: TabState())
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        ChannelState(name, url, ProfileState.Loading, FollowStatus.Unknown, emptyList(), null, TabState())
    )

    init {
        load()
    }

    fun load() {
        profile.value = ProfileState.Loading
        viewModelScope.launch {
            val result = try {
                ProfileState.Loaded(host.load(serviceId, url))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Could not load $url", e)
                ProfileState.Failed
            }
            profile.value = result
            if (result is ProfileState.Loaded) {
                address.value = result.profile.url
                val kinds = result.profile.shownTabs().map { it.kind }
                (kinds.firstOrNull { it.name == selected.value } ?: kinds.firstOrNull())?.let(::loadTab)
            }
        }
    }

    fun select(kind: ChannelTabKind) {
        savedState[KEY_SELECTED] = kind.name
        if (tabs.value[kind] == null) loadTab(kind)
    }

    /** Fetches the next page of [kind]'s list, if there is one and nothing is on its way. */
    fun loadMore(kind: ChannelTabKind) {
        val current = tabs.value[kind] ?: return
        if (current.loaded && current.next != null && !current.failed) loadTab(kind)
    }

    /** Tries again after a failure. */
    fun retry(kind: ChannelTabKind) {
        tabs.update { it + (kind to (it[kind] ?: TabState()).copy(failed = false)) }
        loadTab(kind)
    }

    private fun loadTab(kind: ChannelTabKind) {
        val tab = (profile.value as? ProfileState.Loaded)?.profile?.shownTabs()?.firstOrNull { it.kind == kind } ?: return
        if (kind == ChannelTabKind.ABOUT) return
        val current = tabs.value[kind] ?: TabState()
        if (current.loading || (current.loaded && current.next == null)) return
        tabs.update { it + (kind to current.copy(loading = true, failed = false)) }
        viewModelScope.launch {
            try {
                val page = host.loadTab(serviceId, tab, current.next)
                tabs.update { all ->
                    val old = all[kind] ?: TabState()
                    val known = old.videos.mapTo(HashSet()) { it.url }
                    val knownPlaylists = old.playlists.mapTo(HashSet()) { it.url }
                    val merged = TabState(
                        videos = old.videos + page.videos.filter { known.add(it.url) },
                        playlists = old.playlists + page.playlists.filter { knownPlaylists.add(it.url) },
                        next = page.next,
                        loaded = true
                    )
                    all + (kind to merged)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Could not load $kind of $url", e)
                tabs.update { all -> all + (kind to (all[kind] ?: TabState()).copy(loading = false, failed = true)) }
            }
        }
    }

    /** Subscribes, optionally with notifications on at once. */
    fun subscribe(notify: Boolean) = act(R.string.ch_subscribe_failed) { host.subscribe(serviceId, address.value, notify) }

    fun unsubscribe() = act(R.string.ch_unsubscribe_failed) { host.unsubscribe(serviceId, address.value) }

    fun setNotifications(enabled: Boolean) = act(R.string.ch_notifications_failed) { host.setNotifications(serviceId, address.value, enabled) }

    fun setInGroup(groupId: Long, isMember: Boolean) = act(R.string.ch_group_failed) { host.setInGroup(serviceId, address.value, groupId, isMember) }

    private fun act(@StringRes failure: Int, action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Channel action failed for $url", e)
                problemsOut.tryEmit(failure)
            }
        }
    }

    private companion object {
        const val TAG = "ChannelViewModel"
        const val KEY_SELECTED = "selected"
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

/** The lists to show: each of the channel's once, About last. */
internal fun ChannelProfile.shownTabs(): List<ChannelTab> = tabs.distinctBy { it.kind }.sortedBy { it.kind == ChannelTabKind.ABOUT }
