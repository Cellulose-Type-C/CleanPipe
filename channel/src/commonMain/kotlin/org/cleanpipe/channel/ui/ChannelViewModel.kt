package org.cleanpipe.channel.ui

import org.cleanpipe.channel.resources.Res
import org.cleanpipe.channel.resources.ch_group_failed
import org.cleanpipe.channel.resources.ch_notifications_failed
import org.cleanpipe.channel.resources.ch_subscribe_failed
import org.cleanpipe.channel.resources.ch_unsubscribe_failed

import org.cleanpipe.ui.platform.PlatformLog
import org.jetbrains.compose.resources.StringResource
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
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
import org.cleanpipe.channel.ChannelAboutDetails
import org.cleanpipe.channel.ChannelPage
import org.cleanpipe.channel.ChannelProfile
import org.cleanpipe.channel.ChannelSort
import org.cleanpipe.channel.ChannelTab
import org.cleanpipe.channel.ChannelTabKind
import org.cleanpipe.channel.GroupChoice
import org.cleanpipe.channel.PlaylistItem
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

/** What the About of the channel tells, which is asked for when the tab is opened. */
internal sealed interface AboutState {
    data object Loading : AboutState

    data object Failed : AboutState

    /** [details] is null when the service has nothing more to tell than the profile. */
    @Immutable
    data class Loaded(val details: ChannelAboutDetails?) : AboutState
}

/** The search in the channel: what is typed, and what was searched for with what it found. */
@Immutable
internal data class SearchState(
    val query: String = "",
    /** The text the list is for, null before the first search. */
    val submitted: String? = null,
    val list: TabState = TabState()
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
    val tab: TabState,
    /** The order of the selected list, which only the videos, shorts and live lists have. */
    val sort: ChannelSort = ChannelSort.LATEST,
    /** Null until the About tab is opened. */
    val about: AboutState? = null,
    /** Null unless the channel is being searched. */
    val search: SearchState? = null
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
    private val sorts = MutableStateFlow<Map<ChannelTabKind, ChannelSort>>(emptyMap())
    private val about = MutableStateFlow<AboutState?>(null)
    private val search = MutableStateFlow<SearchState?>(null)

    /** What is being loaded, to stop it when the list it is for changes under it. */
    private val tabJobs = HashMap<ChannelTabKind, Job>()
    private var searchJob: Job? = null
    private val selected = savedState.getStateFlow<String?>(KEY_SELECTED, null)
    private val follow = address.flatMapLatest { host.follow(serviceId, it) }
        .map { if (it == null) FollowStatus.NotFollowing else FollowStatus.Following(it.notify) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), FollowStatus.Unknown)

    /** The groups the channel can be put in. */
    val groups: StateFlow<List<GroupChoice>> = address.flatMapLatest { host.groups(serviceId, it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val problemsOut = MutableSharedFlow<StringResource>(extraBufferCapacity = 1)

    /** Strings to tell the user about something that did not work. */
    val problems: SharedFlow<StringResource> = problemsOut

    /** What the page adds to the lists of the channel. */
    private data class Extras(val sorts: Map<ChannelTabKind, ChannelSort>, val about: AboutState?, val search: SearchState?)

    private val extras = combine(sorts, about, search) { sorts, about, search -> Extras(sorts, about, search) }

    val state: StateFlow<ChannelState> = combine(profile, tabs, selected, follow, extras) { profile, tabs, selected, follow, extras ->
        val kinds = (profile as? ProfileState.Loaded)?.profile?.shownTabs()?.map { it.kind }.orEmpty()
        val kind = kinds.firstOrNull { it.name == selected } ?: kinds.firstOrNull()
        ChannelState(
            name, url, profile, follow, kinds, kind, tabs[kind] ?: TabState(),
            sort = extras.sorts[kind] ?: ChannelSort.LATEST,
            about = extras.about,
            search = extras.search
        )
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
        about.value = null
        viewModelScope.launch {
            val result = try {
                ProfileState.Loaded(host.load(serviceId, url))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PlatformLog.w(TAG, "Could not load $url", e)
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

    /** Lists the videos, shorts or live streams of the channel in another order. */
    fun setSort(kind: ChannelTabKind, sort: ChannelSort) {
        if ((sorts.value[kind] ?: ChannelSort.LATEST) == sort) return
        sorts.update { it + (kind to sort) }
        tabJobs.remove(kind)?.cancel()
        tabs.update { it - kind }
        loadTab(kind)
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
        if (kind == ChannelTabKind.ABOUT) {
            loadAbout()
            return
        }
        val current = tabs.value[kind] ?: TabState()
        if (current.loading || (current.loaded && current.next == null)) return
        val sort = sorts.value[kind] ?: ChannelSort.LATEST
        tabs.update { it + (kind to current.copy(loading = true, failed = false)) }
        tabJobs[kind] = viewModelScope.launch {
            try {
                val page = host.loadTab(serviceId, tab, sort, current.next)
                // The list was put in another order while this page was on its way
                if ((sorts.value[kind] ?: ChannelSort.LATEST) != sort) return@launch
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
                PlatformLog.w(TAG, "Could not load $kind of $url", e)
                tabs.update { all -> all + (kind to (all[kind] ?: TabState()).copy(loading = false, failed = true)) }
            }
        }
    }

    /** Asks for the details of the About once; the answer stays for as long as the page does. */
    private fun loadAbout() {
        if (about.value != null) return
        about.value = AboutState.Loading
        viewModelScope.launch {
            about.value = try {
                AboutState.Loaded(host.loadAbout(serviceId, address.value))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PlatformLog.w(TAG, "Could not load the About of $url", e)
                AboutState.Failed
            }
        }
    }

    fun retryAbout() {
        about.value = null
        loadAbout()
    }

    /** Starts searching the channel. */
    fun openSearch() {
        if (search.value == null) search.value = SearchState()
    }

    fun closeSearch() {
        searchJob?.cancel()
        search.value = null
    }

    fun updateQuery(query: String) {
        search.update { it?.copy(query = query) }
    }

    /** Searches for what is typed. */
    fun submitSearch() {
        val query = search.value?.query?.trim().orEmpty()
        if (query.isEmpty()) return
        searchJob?.cancel()
        search.value = SearchState(query = query, submitted = query)
        loadSearchPage()
    }

    fun loadMoreSearch() {
        val list = search.value?.list ?: return
        if (list.loaded && list.next != null && !list.failed) loadSearchPage()
    }

    fun retrySearch() {
        search.update { it?.copy(list = it.list.copy(failed = false)) }
        loadSearchPage()
    }

    private fun loadSearchPage() {
        val current = search.value ?: return
        val query = current.submitted ?: return
        if (current.list.loading || (current.list.loaded && current.list.next == null)) return
        search.update { it?.copy(list = it.list.copy(loading = true, failed = false)) }
        searchJob = viewModelScope.launch {
            try {
                val page = host.search(serviceId, address.value, query, current.list.next)
                search.update { now ->
                    // Another search was started, or the search was closed, while this one was on its way
                    if (now?.submitted != query) return@update now
                    val known = now.list.videos.mapTo(HashSet()) { it.url }
                    val knownPlaylists = now.list.playlists.mapTo(HashSet()) { it.url }
                    now.copy(
                        list = TabState(
                            videos = now.list.videos + page.videos.filter { known.add(it.url) },
                            playlists = now.list.playlists + page.playlists.filter { knownPlaylists.add(it.url) },
                            next = page.next,
                            loaded = true
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PlatformLog.w(TAG, "Could not search $url for $query", e)
                search.update { now ->
                    if (now?.submitted != query) now else now.copy(list = now.list.copy(loading = false, failed = true))
                }
            }
        }
    }

    /** Subscribes, optionally with notifications on at once. */
    fun subscribe(notify: Boolean) = act(Res.string.ch_subscribe_failed) { host.subscribe(serviceId, address.value, notify) }

    fun unsubscribe() = act(Res.string.ch_unsubscribe_failed) { host.unsubscribe(serviceId, address.value) }

    fun setNotifications(enabled: Boolean) = act(Res.string.ch_notifications_failed) { host.setNotifications(serviceId, address.value, enabled) }

    fun setInGroup(groupId: Long, isMember: Boolean) = act(Res.string.ch_group_failed) { host.setInGroup(serviceId, address.value, groupId, isMember) }

    private fun act(failure: StringResource, action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PlatformLog.w(TAG, "Channel action failed for $url", e)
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
