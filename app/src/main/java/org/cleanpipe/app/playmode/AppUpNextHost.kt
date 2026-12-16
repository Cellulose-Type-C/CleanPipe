package org.cleanpipe.app.playmode

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.preference.PreferenceManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.cleanpipe.app.NewPipeDatabase
import org.cleanpipe.app.R
import org.cleanpipe.app.core.navigation.appNavigator
import org.cleanpipe.app.core.playback.Media3Playback
import org.cleanpipe.app.core.playback.queue.PlayQueue
import org.cleanpipe.app.core.playback.queue.PlayQueueItem
import org.cleanpipe.app.core.playback.queue.PlaylistPlayQueue
import org.cleanpipe.app.core.playback.queue.SinglePlayQueue
import org.cleanpipe.app.database.playlist.PlaylistMetadataEntry
import org.cleanpipe.app.database.playlist.model.PlaylistEntity
import org.cleanpipe.app.database.playlist.model.PlaylistRemoteEntity
import org.cleanpipe.app.database.stream.model.StreamEntity
import org.cleanpipe.app.database.subscription.SubscriptionEntity
import org.cleanpipe.app.local.bookmark.MergedPlaylistManager
import org.cleanpipe.app.local.history.HistoryRecordManager
import org.cleanpipe.app.local.playlist.LocalPlaylistManager
import org.cleanpipe.app.local.playlist.RemotePlaylistManager
import org.cleanpipe.app.local.subscription.SubscriptionManager
import org.cleanpipe.app.loved.LovedVideosStore
import org.cleanpipe.app.newui.toStreamInfoItem
import org.cleanpipe.app.newui.toVideoItem
import org.cleanpipe.app.newui.uiTheme
import org.cleanpipe.app.util.ExtractorHelper
import org.cleanpipe.app.util.NavigationHelper
import org.cleanpipe.app.util.ServiceHelper
import org.cleanpipe.app.util.external_communication.ShareUtils
import org.cleanpipe.app.util.image.ImageStrategy
import org.cleanpipe.app.util.play
import org.cleanpipe.extractor.InfoItem
import org.cleanpipe.extractor.Page
import org.cleanpipe.extractor.channel.ChannelInfoItem
import org.cleanpipe.extractor.linkhandler.ListLinkHandler
import org.cleanpipe.extractor.playlist.PlaylistInfoItem
import org.cleanpipe.extractor.stream.StreamInfoItem
import org.cleanpipe.extractor.stream.StreamType
import org.cleanpipe.library.Library
import org.cleanpipe.ui.R as UiR
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.theme.UiTheme
import org.cleanpipe.upnext.ListenedSongEntry
import org.cleanpipe.upnext.PlayModeArtistDetail
import org.cleanpipe.upnext.PlayModeArtistItem
import org.cleanpipe.upnext.PlayModeCollectionDetail
import org.cleanpipe.upnext.PlayModeCollectionKind
import org.cleanpipe.upnext.PlayModeNowPlaying
import org.cleanpipe.upnext.PlayModePlaylistItem
import org.cleanpipe.upnext.PlayModeSearchFilter
import org.cleanpipe.upnext.PlayModeSearchState
import org.cleanpipe.upnext.PlayModeTrackItem
import org.cleanpipe.upnext.UpNextHost
import org.cleanpipe.upnext.UpNextState
import org.cleanpipe.videopage.VideoRequest

/**
 * Backs the Play Mode (PM) hub with real CleanPipe data: local & remote playlists, Play Mode
 * listening history, Loved songs, subscribed & listened artists, YouTube Music search, collection
 * & artist detail pages, Media3 playback, standalone Radio, and Live Jam.
 */
class AppUpNextHost(
    context: Context,
    override val videoActions: VideoActions
) : UpNextHost {
    private val app = context.applicationContext
    private val database by lazy { NewPipeDatabase.getInstance(app) }
    private val localPlaylists by lazy { LocalPlaylistManager(database) }
    private val remotePlaylists by lazy { RemotePlaylistManager(database) }
    private val historyManager by lazy { HistoryRecordManager(app) }
    private val subscriptionManager by lazy { SubscriptionManager(app) }
    private val lovedStore by lazy { LovedVideosStore.get(app) }
    private val prefs by lazy { PreferenceManager.getDefaultSharedPreferences(app) }

    private val stateFlow = MutableStateFlow(UpNextState())
    private val playModeIntroSeenFlow = MutableStateFlow(
        prefs.getBoolean(KEY_PLAY_MODE_INTRO_SEEN, false)
    )
    private val songsIntroSeenFlow = MutableStateFlow(
        prefs.getBoolean(KEY_SONGS_INTRO_SEEN, false)
    )

    private var playlistLoadJob: Job? = null
    private var searchJob: Job? = null
    private var searchMoreJob: Job? = null
    private var collectionJob: Job? = null
    private var collectionMoreJob: Job? = null
    private var artistJob: Job? = null
    private var artistMoreJob: Job? = null
    private var scope: CoroutineScope? = null

    // Pagination cursors so search, artist pages, and remote playlists load beyond page 1 (~29-30 items)
    private var searchNextPage: Page? = null
    private var searchServiceId: Int = 0
    private var searchActiveQuery: String = ""
    private var searchActiveFilters: List<String> = emptyList()
    private var searchUsedGeneralFallback: Boolean = false

    private var collectionNextPage: Page? = null
    private var collectionServiceId: Int = 0
    private var collectionRemoteUrl: String? = null

    private var artistNextPage: Page? = null
    private var artistServiceId: Int = 0
    private var artistTabHandler: ListLinkHandler? = null
    private var artistFallbackName: String = ""
    private var artistFallbackUrl: String = ""

    override val theme: UiTheme
        get() = uiTheme(app)

    /** Grid and Card both mean the grid layout; Auto and List keep the list. */
    override val playlistsGridByDefault: Boolean
        get() {
            val mode = prefs.getString(
                app.getString(R.string.list_view_mode_key),
                app.getString(R.string.list_view_mode_value)
            )
            val grid = app.getString(R.string.list_view_mode_grid_key)
            val card = app.getString(R.string.list_view_mode_card_key)
            return mode == grid || mode == card
        }

    override fun state(): StateFlow<UpNextState> = stateFlow

    override fun start() {
        if (scope != null) return
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = newScope
        Media3Playback.startObserving()
        PlayModeRadioEngine.ensureObserving()
        PlayModeJamEngine.initialize(app)

        val historyEnabled = prefs.getBoolean(app.getString(R.string.enable_watch_history_key), true)
        val lovedPlaylistName = app.getString(org.cleanpipe.library.R.string.lb_loved_videos)

        // Core local library, playlists, history, and intro state
        newScope.launch {
            combine(
                MergedPlaylistManager.getMergedOrderedPlaylists(localPlaylists, remotePlaylists),
                database.playlistStreamDAO().getPlaylistDurations(),
                historyManager.playModeStreamStatistics,
                playModeIntroSeenFlow,
                songsIntroSeenFlow
            ) { rawPlaylists, durations, statistics, playModeIntroSeen, songsIntroSeen ->
                val durationMap = durations.associate { it.playlistId to it.totalDuration }
                val playlists = rawPlaylists.mapNotNull { item ->
                    when (item) {
                        is PlaylistMetadataEntry -> {
                            if (item.orderingName == lovedPlaylistName) return@mapNotNull null
                            PlayModePlaylistItem(
                                id = item.uid,
                                name = item.orderingName?.takeIf { it.isNotBlank() }
                                    ?: app.getString(R.string.play_mode_unnamed_playlist),
                                thumbnailUrl = item.thumbnailUrl,
                                videoCount = item.streamCount,
                                totalDurationSeconds = durationMap[item.uid] ?: 0L,
                                isRemote = false
                            )
                        }

                        is PlaylistRemoteEntity -> item.url?.let { url ->
                            if (item.orderingName == lovedPlaylistName) return@mapNotNull null
                            PlayModePlaylistItem(
                                id = item.uid,
                                name = item.orderingName?.takeIf { it.isNotBlank() }
                                    ?: app.getString(R.string.play_mode_unnamed_playlist),
                                thumbnailUrl = item.thumbnailUrl,
                                videoCount = item.streamCount ?: -1L,
                                totalDurationSeconds = -1L,
                                isRemote = true,
                                serviceId = item.serviceId,
                                remoteUrl = url,
                                uploader = item.uploader
                            )
                        }

                        else -> null
                    }
                }
                val songs = statistics
                    .sortedByDescending { it.latestAccessDate }
                    .map { entry ->
                        ListenedSongEntry(
                            video = entry.streamEntity.toVideoItem(
                                entry.progressMillis,
                                localId = entry.streamId
                            ),
                            listenedAt = entry.latestAccessDate.toInstant(),
                            watchCount = entry.watchCount
                        )
                    }
                CoreLibrarySnapshot(
                    playlists = playlists,
                    songs = songs,
                    playModeIntroSeen = playModeIntroSeen,
                    songsIntroSeen = songsIntroSeen
                )
            }
                .flowOn(Dispatchers.Default)
                .collect { core ->
                    stateFlow.update { current ->
                        val updatedCollection = when (current.activeCollection?.kind) {
                            PlayModeCollectionKind.TOP_SONGS -> buildTopSongsDetail(core.songs)
                            else -> current.activeCollection
                        }
                        current.copy(
                            playlists = core.playlists,
                            songs = core.songs,
                            activeCollection = updatedCollection,
                            historyEnabled = historyEnabled,
                            playModeIntroSeen = core.playModeIntroSeen,
                            songsIntroSeen = core.songsIntroSeen
                        )
                    }
                }
        }

        // Loved songs + Subscribed artists + Recent searches
        newScope.launch {
            combine(
                lovedStore.entries(),
                subscriptionManager.subscriptions(),
                historyManager.getRelatedSearches("", 15, 15)
            ) { lovedItems, subscriptions, recentSearches ->
                val lovedTracks = lovedItems.map { video ->
                    PlayModeTrackItem(
                        serviceId = video.serviceId,
                        url = video.url,
                        title = video.title,
                        uploader = video.channelName,
                        uploaderUrl = video.channelUrl,
                        thumbnailUrl = video.thumbnailUrl,
                        durationSeconds = video.durationSeconds
                    )
                }
                val artists = subscriptions
                    .mapNotNull { sub ->
                        val url = sub.url?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        PlayModeArtistItem(
                            serviceId = sub.serviceId,
                            url = url,
                            name = sub.name?.takeIf { it.isNotBlank() } ?: url,
                            avatarUrl = sub.avatarUrl,
                            subscriberCount = sub.subscriberCount ?: -1L
                        )
                    }
                    .distinctBy { it.url }
                Triple(lovedTracks, artists, recentSearches)
            }
                .flowOn(Dispatchers.Default)
                .collect { (lovedTracks, artists, recentSearches) ->
                    val lovedUrls = lovedTracks.mapTo(HashSet(lovedTracks.size)) { it.url }
                    stateFlow.update { current ->
                        val updatedCollection = when (current.activeCollection?.kind) {
                            PlayModeCollectionKind.LIKED_SONGS -> buildLikedSongsDetail(lovedTracks)
                            else -> current.activeCollection
                        }
                        val updatedArtist = current.activeArtist?.let { art ->
                            art.copy(subscribed = artists.any { it.url == art.url })
                        }
                        current.copy(
                            lovedSongs = lovedTracks,
                            lovedUrls = lovedUrls,
                            artists = artists,
                            recentSearches = recentSearches,
                            activeCollection = updatedCollection,
                            activeArtist = updatedArtist
                        )
                    }
                }
        }

        // Live playback, Jam, and Radio state
        newScope.launch {
            combine(
                Media3Playback.state,
                PlayModeJamEngine.state,
                PlayModeRadioEngine.state
            ) { playback, jam, radio ->
                val currentItem = playback.items.getOrNull(playback.index)
                val nowPlaying = if (currentItem != null) {
                    PlayModeNowPlaying(
                        trackUrl = currentItem.url,
                        title = currentItem.title,
                        uploader = currentItem.uploader,
                        thumbnailUrl = currentItem.thumbnailUrl,
                        playing = playback.playing
                    )
                } else {
                    PlayModeNowPlaying()
                }
                Triple(nowPlaying, jam, radio)
            }.collect { (nowPlaying, jam, radio) ->
                stateFlow.update { current ->
                    current.copy(
                        nowPlaying = nowPlaying,
                        jamActive = jam.active,
                        jamRoomCode = jam.roomCode,
                        radioActive = radio.active,
                        radioStationName = radio.stationName
                    )
                }
            }
        }
    }

    override fun stop() {
        scope?.cancel()
        scope = null
        playlistLoadJob?.cancel()
        playlistLoadJob = null
        searchJob?.cancel()
        searchJob = null
        searchMoreJob?.cancel()
        searchMoreJob = null
        collectionJob?.cancel()
        collectionJob = null
        collectionMoreJob?.cancel()
        collectionMoreJob = null
        artistJob?.cancel()
        artistJob = null
        artistMoreJob?.cancel()
        artistMoreJob = null
    }

    override fun playPlaylist(activity: Activity, playlist: PlayModePlaylistItem) {
        val remoteUrl = if (playlist.isRemote) playlist.remoteUrl ?: return else null
        val targetScope = scope ?: CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        playlistLoadJob?.cancel()
        playlistLoadJob = targetScope.launch {
            try {
                val queue: PlayQueue = withContext(Dispatchers.IO) {
                    if (remoteUrl != null) {
                        val info = ExtractorHelper.getPlaylistInfo(playlist.serviceId, remoteUrl, false)
                        PlaylistPlayQueue(info, 0)
                    } else {
                        val entries = localPlaylists.getPlaylistStreams(playlist.id).first()
                        SinglePlayQueue(entries.map { it.toStreamInfoItem() }, 0).apply {
                            name = playlist.name
                        }
                    }
                }
                if (queue.isEmpty) {
                    Toast.makeText(activity, R.string.play_mode_playlist_empty, Toast.LENGTH_SHORT).show()
                } else {
                    queue.play(activity, false)
                    NavigationHelper.openPlayMode(activity)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                Toast.makeText(activity, R.string.play_mode_playlist_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun openPlaylist(activity: Activity, playlist: PlayModePlaylistItem) {
        val fragmentActivity = activity as? FragmentActivity ?: return
        if (playlist.isRemote) {
            val url = playlist.remoteUrl ?: return
            fragmentActivity.appNavigator().openPlaylist(
                fragmentActivity,
                playlist.serviceId,
                url,
                playlist.name
            )
        } else {
            fragmentActivity.appNavigator().showScreen(fragmentActivity, Library.playlistScreen(playlist.id))
        }
    }

    override suspend fun createPlaylist(name: String) {
        withContext(Dispatchers.IO) {
            database.playlistDAO().insert(
                PlaylistEntity(0, name, false, PlaylistEntity.DEFAULT_THUMBNAIL_ID, -1)
            )
        }
    }

    override suspend fun renamePlaylist(playlistId: Long, name: String) {
        localPlaylists.renamePlaylist(playlistId, name)
    }

    override suspend fun deletePlaylist(playlist: PlayModePlaylistItem) {
        if (playlist.isRemote) {
            remotePlaylists.deletePlaylist(playlist.id)
        } else {
            localPlaylists.updatePlaylists(emptyList(), listOf(playlist.id))
        }
    }

    override fun playSong(activity: Activity, song: ListenedSongEntry) {
        NavigationHelper.playInPlayMode(
            activity,
            SinglePlayQueue(song.video.toStreamInfoItem()),
            true
        )
    }

    override suspend fun removeSongFromHistory(entry: ListenedSongEntry) {
        historyManager.deleteStreamHistoryAndState(entry.video.localId)
    }

    override fun openSettings(activity: Activity) {
        NavigationHelper.openSettings(activity)
    }

    override fun markPlayModeIntroSeen() {
        if (playModeIntroSeenFlow.value) return
        playModeIntroSeenFlow.value = true
        prefs.edit().putBoolean(KEY_PLAY_MODE_INTRO_SEEN, true).apply()
    }

    override fun markSongsIntroSeen() {
        if (songsIntroSeenFlow.value) return
        songsIntroSeenFlow.value = true
        prefs.edit().putBoolean(KEY_SONGS_INTRO_SEEN, true).apply()
    }

    // --- Play Mode Spotify-alternative hub implementations ---

    override fun search(query: String, filter: PlayModeSearchFilter) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            clearSearch()
            return
        }
        val targetScope = scope ?: return
        searchJob?.cancel()
        searchMoreJob?.cancel()
        searchNextPage = null
        searchUsedGeneralFallback = false
        stateFlow.update {
            it.copy(
                search = PlayModeSearchState(
                    query = trimmed,
                    filter = filter,
                    loading = true,
                    loadingMore = false,
                    hasMore = false
                )
            )
        }
        searchJob = targetScope.launch {
            try {
                val serviceId = ServiceHelper.getSelectedServiceId(app)
                runCatching { historyManager.onSearched(serviceId, trimmed) }
                val primaryFilters = when {
                    serviceId == 0 && filter == PlayModeSearchFilter.SONGS -> listOf("music_songs")
                    serviceId == 0 && filter == PlayModeSearchFilter.ARTISTS -> listOf("music_artists")
                    serviceId == 0 && filter == PlayModeSearchFilter.PLAYLISTS -> listOf("music_playlists")
                    else -> emptyList()
                }
                var usedFilters = primaryFilters
                val info = withContext(Dispatchers.IO) {
                    runCatching {
                        ExtractorHelper.searchFor(serviceId, trimmed, primaryFilters, "")
                    }.getOrElse {
                        // Fall back to unfiltered search if the selected service does not support music_* filters
                        usedFilters = emptyList()
                        ExtractorHelper.searchFor(serviceId, trimmed, emptyList(), "")
                    }
                }
                val (songs, artists, playlists) = mapSearchItems(info.relatedItems.orEmpty())
                val nextPage = info.nextPage?.takeIf { Page.isValid(it) }
                searchServiceId = serviceId
                searchActiveQuery = trimmed
                searchActiveFilters = usedFilters
                searchNextPage = nextPage
                searchUsedGeneralFallback = usedFilters.isEmpty()
                val canFallback = usedFilters.isNotEmpty() &&
                    (filter == PlayModeSearchFilter.SONGS || filter == PlayModeSearchFilter.ALL)
                stateFlow.update {
                    it.copy(
                        search = PlayModeSearchState(
                            query = trimmed,
                            filter = filter,
                            loading = false,
                            loadingMore = false,
                            hasMore = nextPage != null || canFallback,
                            songs = songs,
                            artists = artists,
                            playlists = playlists
                        )
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                Log.w(TAG, "Play Mode search failed", error)
                stateFlow.update {
                    it.copy(
                        search = PlayModeSearchState(
                            query = trimmed,
                            filter = filter,
                            loading = false,
                            loadingMore = false,
                            hasMore = false,
                            error = error.localizedMessage ?: "Search failed"
                        )
                    )
                }
            }
        }
    }

    override fun loadMoreSearch() {
        val targetScope = scope ?: return
        val currentSearch = stateFlow.value.search
        if (currentSearch.loading || currentSearch.loadingMore || !currentSearch.hasMore) return
        if (currentSearch.query.isBlank()) return

        stateFlow.update { it.copy(search = it.search.copy(loadingMore = true)) }
        searchMoreJob?.cancel()
        searchMoreJob = targetScope.launch {
            try {
                var accSongs = stateFlow.value.search.songs
                var accArtists = stateFlow.value.search.artists
                var accPlaylists = stateFlow.value.search.playlists
                val seenSongUrls = accSongs.mapTo(HashSet(accSongs.size + 32)) { it.url }
                val seenArtistUrls = accArtists.mapTo(HashSet(accArtists.size + 16)) { it.url }
                val seenPlaylistUrls = accPlaylists.mapTo(HashSet(accPlaylists.size + 16)) { it.remoteUrl ?: "${it.id}" }

                var addedAny = false
                var attempts = 0
                while (!addedAny && attempts < 3) {
                    attempts++
                    val page = searchNextPage
                    if (page != null && Page.isValid(page)) {
                        val more = withContext(Dispatchers.IO) {
                            ExtractorHelper.getMoreSearchItems(
                                searchServiceId,
                                searchActiveQuery,
                                searchActiveFilters,
                                "",
                                page
                            )
                        }
                        val (newSongs, newArtists, newPlaylists) = mapSearchItems(more.items.orEmpty(), accPlaylists.size)
                        val freshSongs = newSongs.filter { seenSongUrls.add(it.url) }
                        val freshArtists = newArtists.filter { seenArtistUrls.add(it.url) }
                        val freshPlaylists = newPlaylists.filter { seenPlaylistUrls.add(it.remoteUrl ?: "${it.id}") }
                        if (freshSongs.isNotEmpty() || freshArtists.isNotEmpty() || freshPlaylists.isNotEmpty()) {
                            accSongs = accSongs + freshSongs
                            accArtists = accArtists + freshArtists
                            accPlaylists = accPlaylists + freshPlaylists
                            addedAny = true
                        }
                        searchNextPage = more.nextPage?.takeIf { Page.isValid(it) }
                    } else if (!searchUsedGeneralFallback &&
                        (currentSearch.filter == PlayModeSearchFilter.SONGS || currentSearch.filter == PlayModeSearchFilter.ALL)
                    ) {
                        // YouTube Music music_songs filter often caps around 20-30 items; seamlessly
                        // continue with general YouTube search pages so the user gets full artist catalogs.
                        searchUsedGeneralFallback = true
                        searchActiveFilters = emptyList()
                        val fallbackQuery = if (currentSearch.filter == PlayModeSearchFilter.SONGS &&
                            !searchActiveQuery.contains("song", ignoreCase = true)
                        ) {
                            "$searchActiveQuery songs"
                        } else {
                            searchActiveQuery
                        }
                        searchActiveQuery = fallbackQuery
                        val info = withContext(Dispatchers.IO) {
                            ExtractorHelper.searchFor(searchServiceId, fallbackQuery, emptyList(), "")
                        }
                        val (newSongs, newArtists, newPlaylists) = mapSearchItems(info.relatedItems.orEmpty(), accPlaylists.size)
                        val freshSongs = newSongs.filter { seenSongUrls.add(it.url) }
                        val freshArtists = newArtists.filter { seenArtistUrls.add(it.url) }
                        val freshPlaylists = newPlaylists.filter { seenPlaylistUrls.add(it.remoteUrl ?: "${it.id}") }
                        if (freshSongs.isNotEmpty() || freshArtists.isNotEmpty() || freshPlaylists.isNotEmpty()) {
                            accSongs = accSongs + freshSongs
                            accArtists = accArtists + freshArtists
                            accPlaylists = accPlaylists + freshPlaylists
                            addedAny = true
                        }
                        searchNextPage = info.nextPage?.takeIf { Page.isValid(it) }
                    } else {
                        searchNextPage = null
                        break
                    }
                }

                val canFallback = !searchUsedGeneralFallback &&
                    (currentSearch.filter == PlayModeSearchFilter.SONGS || currentSearch.filter == PlayModeSearchFilter.ALL)
                stateFlow.update {
                    if (it.search.query != currentSearch.query) return@update it
                    it.copy(
                        search = it.search.copy(
                            loadingMore = false,
                            hasMore = searchNextPage != null || canFallback,
                            songs = accSongs,
                            artists = accArtists,
                            playlists = accPlaylists
                        )
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                Log.w(TAG, "Could not load more Play Mode search results", error)
                stateFlow.update {
                    it.copy(search = it.search.copy(loadingMore = false, hasMore = false))
                }
            }
        }
    }

    private fun mapSearchItems(
        items: List<InfoItem>,
        playlistIdOffset: Int = 0
    ): Triple<List<PlayModeTrackItem>, List<PlayModeArtistItem>, List<PlayModePlaylistItem>> {
        val songs = items.filterIsInstance<StreamInfoItem>()
            .distinctBy { it.url }
            .map { s ->
                PlayModeTrackItem(
                    serviceId = s.serviceId,
                    url = s.url,
                    title = s.name.orEmpty(),
                    uploader = s.uploaderName.orEmpty(),
                    uploaderUrl = s.uploaderUrl,
                    thumbnailUrl = ImageStrategy.choosePreferredImage(s.thumbnails),
                    durationSeconds = s.duration
                )
            }
        val artists = items.filterIsInstance<ChannelInfoItem>()
            .distinctBy { it.url }
            .map { ch ->
                PlayModeArtistItem(
                    serviceId = ch.serviceId,
                    url = ch.url,
                    name = ch.name.orEmpty(),
                    avatarUrl = ImageStrategy.choosePreferredImage(ch.thumbnails),
                    subscriberCount = ch.subscriberCount,
                    verified = ch.isVerified
                )
            }
        val playlists = items.filterIsInstance<PlaylistInfoItem>()
            .distinctBy { it.url }
            .mapIndexed { idx, pl ->
                PlayModePlaylistItem(
                    id = (playlistIdOffset + idx).toLong(),
                    name = pl.name.orEmpty(),
                    thumbnailUrl = ImageStrategy.choosePreferredImage(pl.thumbnails),
                    videoCount = pl.streamCount,
                    isRemote = true,
                    serviceId = pl.serviceId,
                    remoteUrl = pl.url,
                    uploader = pl.uploaderName
                )
            }
        return Triple(songs, artists, playlists)
    }

    override fun clearSearch() {
        searchJob?.cancel()
        searchMoreJob?.cancel()
        searchNextPage = null
        searchUsedGeneralFallback = false
        stateFlow.update { it.copy(search = PlayModeSearchState()) }
    }

    override suspend fun deleteSearchHistory(query: String) {
        historyManager.deleteSearchHistory(query)
    }

    override fun openLocalPlaylistDetail(playlist: PlayModePlaylistItem) {
        val targetScope = scope ?: return
        collectionJob?.cancel()
        stateFlow.update {
            it.copy(
                activeCollection = PlayModeCollectionDetail(
                    kind = PlayModeCollectionKind.LOCAL_PLAYLIST,
                    id = "local:${playlist.id}",
                    title = playlist.name,
                    coverUrl = playlist.thumbnailUrl,
                    localPlaylistId = playlist.id,
                    loading = true
                )
            )
        }
        collectionJob = targetScope.launch {
            try {
                val entries = withContext(Dispatchers.IO) {
                    localPlaylists.getPlaylistStreams(playlist.id).first()
                }
                val tracks = entries.map { entry ->
                    val stream = entry.streamEntity
                    PlayModeTrackItem(
                        serviceId = stream.serviceId,
                        url = stream.url,
                        title = stream.title,
                        uploader = stream.uploader,
                        uploaderUrl = stream.uploaderUrl,
                        thumbnailUrl = stream.thumbnailUrl,
                        durationSeconds = stream.duration
                    )
                }
                stateFlow.update { current ->
                    current.copy(
                        activeCollection = PlayModeCollectionDetail(
                            kind = PlayModeCollectionKind.LOCAL_PLAYLIST,
                            id = "local:${playlist.id}",
                            title = playlist.name,
                            coverUrl = playlist.thumbnailUrl ?: tracks.firstOrNull()?.thumbnailUrl,
                            localPlaylistId = playlist.id,
                            tracks = tracks,
                            loading = false
                        )
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                Log.w(TAG, "Could not load local playlist detail", error)
                stateFlow.update { current ->
                    current.copy(
                        activeCollection = current.activeCollection?.copy(
                            loading = false,
                            error = app.getString(R.string.play_mode_playlist_failed)
                        )
                    )
                }
            }
        }
    }

    override fun openRemotePlaylistDetail(playlist: PlayModePlaylistItem) {
        val remoteUrl = playlist.remoteUrl?.takeIf { it.isNotBlank() } ?: return
        val targetScope = scope ?: return
        collectionJob?.cancel()
        collectionMoreJob?.cancel()
        collectionNextPage = null
        collectionRemoteUrl = remoteUrl
        collectionServiceId = playlist.serviceId
        stateFlow.update {
            it.copy(
                activeCollection = PlayModeCollectionDetail(
                    kind = PlayModeCollectionKind.REMOTE_PLAYLIST,
                    id = "remote:$remoteUrl",
                    title = playlist.name,
                    creator = playlist.uploader.orEmpty(),
                    coverUrl = playlist.thumbnailUrl,
                    serviceId = playlist.serviceId,
                    remoteUrl = remoteUrl,
                    loading = true
                )
            )
        }
        collectionJob = targetScope.launch {
            try {
                val info = withContext(Dispatchers.IO) {
                    ExtractorHelper.getPlaylistInfo(playlist.serviceId, remoteUrl, false)
                }
                val tracks = info.relatedItems.orEmpty()
                    .filterIsInstance<StreamInfoItem>()
                    .map { s ->
                        PlayModeTrackItem(
                            serviceId = s.serviceId,
                            url = s.url,
                            title = s.name.orEmpty(),
                            uploader = s.uploaderName.orEmpty(),
                            uploaderUrl = s.uploaderUrl,
                            thumbnailUrl = ImageStrategy.choosePreferredImage(s.thumbnails),
                            durationSeconds = s.duration
                        )
                    }
                val nextPage = info.nextPage?.takeIf { Page.isValid(it) }
                collectionNextPage = nextPage
                val cover = ImageStrategy.choosePreferredImage(info.thumbnails)
                    ?: playlist.thumbnailUrl
                    ?: tracks.firstOrNull()?.thumbnailUrl
                stateFlow.update { current ->
                    current.copy(
                        activeCollection = PlayModeCollectionDetail(
                            kind = PlayModeCollectionKind.REMOTE_PLAYLIST,
                            id = "remote:$remoteUrl",
                            title = info.name.ifBlank { playlist.name },
                            creator = info.uploaderName.orEmpty().ifBlank { playlist.uploader.orEmpty() },
                            coverUrl = cover,
                            serviceId = playlist.serviceId,
                            remoteUrl = remoteUrl,
                            tracks = tracks,
                            loading = false,
                            loadingMore = false,
                            hasMore = nextPage != null
                        )
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                Log.w(TAG, "Could not load remote playlist detail", error)
                stateFlow.update { current ->
                    current.copy(
                        activeCollection = current.activeCollection?.copy(
                            loading = false,
                            loadingMore = false,
                            hasMore = false,
                            error = app.getString(R.string.play_mode_playlist_failed)
                        )
                    )
                }
            }
        }
    }

    override fun loadMoreCollectionTracks() {
        val targetScope = scope ?: return
        val detail = stateFlow.value.activeCollection ?: return
        val page = collectionNextPage?.takeIf { Page.isValid(it) } ?: return
        val remoteUrl = collectionRemoteUrl ?: return
        if (detail.loading || detail.loadingMore || !detail.hasMore) return

        stateFlow.update {
            it.copy(activeCollection = it.activeCollection?.copy(loadingMore = true))
        }
        collectionMoreJob?.cancel()
        collectionMoreJob = targetScope.launch {
            try {
                val more = withContext(Dispatchers.IO) {
                    ExtractorHelper.getMorePlaylistItems(collectionServiceId, remoteUrl, page)
                }
                val nextPage = more.nextPage?.takeIf { Page.isValid(it) }
                collectionNextPage = nextPage
                val incoming = more.items.orEmpty().map { s ->
                    PlayModeTrackItem(
                        serviceId = s.serviceId,
                        url = s.url,
                        title = s.name.orEmpty(),
                        uploader = s.uploaderName.orEmpty(),
                        uploaderUrl = s.uploaderUrl,
                        thumbnailUrl = ImageStrategy.choosePreferredImage(s.thumbnails),
                        durationSeconds = s.duration
                    )
                }
                stateFlow.update { current ->
                    val active = current.activeCollection ?: return@update current
                    if (active.id != detail.id) return@update current
                    val existing = active.tracks.mapTo(HashSet(active.tracks.size + incoming.size)) { it.url }
                    val appended = incoming.filter { existing.add(it.url) }
                    current.copy(
                        activeCollection = active.copy(
                            tracks = active.tracks + appended,
                            loadingMore = false,
                            hasMore = nextPage != null
                        )
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                Log.w(TAG, "Could not load more playlist tracks", error)
                stateFlow.update {
                    it.copy(activeCollection = it.activeCollection?.copy(loadingMore = false, hasMore = false))
                }
            }
        }
    }

    override fun openLikedSongsDetail() {
        collectionJob?.cancel()
        stateFlow.update { current ->
            current.copy(activeCollection = buildLikedSongsDetail(current.lovedSongs))
        }
    }

    override fun openTopSongsDetail() {
        collectionJob?.cancel()
        stateFlow.update { current ->
            current.copy(activeCollection = buildTopSongsDetail(current.songs.orEmpty()))
        }
    }

    override fun closeCollectionDetail() {
        collectionJob?.cancel()
        collectionMoreJob?.cancel()
        collectionNextPage = null
        stateFlow.update { it.copy(activeCollection = null) }
    }

    override fun openArtistDetail(artist: PlayModeArtistItem) {
        val targetScope = scope ?: return
        artistJob?.cancel()
        artistMoreJob?.cancel()
        artistNextPage = null
        artistTabHandler = null
        artistServiceId = artist.serviceId
        val isSub = stateFlow.value.artists.any { it.url == artist.url }
        val localMatches = stateFlow.value.songs.orEmpty()
            .filter { it.video.channelUrl == artist.url || it.video.channelName.equals(artist.name, ignoreCase = true) }
            .map { entry ->
                PlayModeTrackItem(
                    serviceId = entry.video.serviceId,
                    url = entry.video.url,
                    title = entry.video.title,
                    uploader = entry.video.channelName,
                    uploaderUrl = entry.video.channelUrl,
                    thumbnailUrl = entry.video.thumbnailUrl,
                    durationSeconds = entry.video.durationSeconds,
                    watchCount = entry.watchCount
                )
            }
        stateFlow.update {
            it.copy(
                activeArtist = PlayModeArtistDetail(
                    serviceId = artist.serviceId,
                    url = artist.url,
                    name = artist.name,
                    avatarUrl = artist.avatarUrl,
                    subscriberCount = artist.subscriberCount,
                    verified = artist.verified,
                    subscribed = isSub,
                    tracks = localMatches,
                    loading = true
                )
            )
        }
        artistJob = targetScope.launch {
            try {
                val info = withContext(Dispatchers.IO) {
                    ExtractorHelper.getChannelInfo(artist.serviceId, artist.url, false)
                }
                val firstTab = info.tabs.firstOrNull()
                var nextTabPage: Page? = null
                val tabTracks = if (firstTab != null) {
                    withContext(Dispatchers.IO) {
                        runCatching {
                            val tabInfo = ExtractorHelper.getChannelTab(artist.serviceId, firstTab, false)
                            nextTabPage = tabInfo.nextPage?.takeIf { Page.isValid(it) }
                            tabInfo.relatedItems
                                .orEmpty()
                                .filterIsInstance<StreamInfoItem>()
                                .map { s ->
                                    PlayModeTrackItem(
                                        serviceId = s.serviceId,
                                        url = s.url,
                                        title = s.name.orEmpty(),
                                        uploader = s.uploaderName.orEmpty().ifBlank { info.name },
                                        uploaderUrl = s.uploaderUrl ?: info.url,
                                        thumbnailUrl = ImageStrategy.choosePreferredImage(s.thumbnails),
                                        durationSeconds = s.duration
                                    )
                                }
                        }.getOrDefault(emptyList())
                    }
                } else {
                    emptyList()
                }
                artistTabHandler = firstTab
                artistNextPage = nextTabPage
                artistFallbackName = info.name.ifBlank { artist.name }
                artistFallbackUrl = info.url
                val combinedTracks = (tabTracks + localMatches).distinctBy { it.url }
                stateFlow.update { current ->
                    val currentlySub = current.artists.any { it.url == info.url || it.url == artist.url }
                    current.copy(
                        activeArtist = PlayModeArtistDetail(
                            serviceId = info.serviceId,
                            url = info.url,
                            name = info.name.ifBlank { artist.name },
                            avatarUrl = ImageStrategy.choosePreferredImage(info.avatars) ?: artist.avatarUrl,
                            bannerUrl = ImageStrategy.choosePreferredImage(info.banners),
                            subscriberCount = info.subscriberCount.takeIf { it >= 0 } ?: artist.subscriberCount,
                            description = info.description.orEmpty(),
                            verified = info.isVerified,
                            subscribed = currentlySub,
                            tracks = combinedTracks,
                            loading = false,
                            loadingMore = false,
                            hasMore = nextTabPage != null
                        )
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                Log.w(TAG, "Could not load artist detail", error)
                stateFlow.update { current ->
                    current.copy(
                        activeArtist = current.activeArtist?.copy(
                            loading = false,
                            loadingMore = false,
                            hasMore = false,
                            error = if (localMatches.isEmpty()) error.localizedMessage else null
                        )
                    )
                }
            }
        }
    }

    override fun loadMoreArtistTracks() {
        val targetScope = scope ?: return
        val active = stateFlow.value.activeArtist ?: return
        val handler = artistTabHandler ?: return
        val page = artistNextPage?.takeIf { Page.isValid(it) } ?: return
        if (active.loading || active.loadingMore || !active.hasMore) return

        stateFlow.update { it.copy(activeArtist = it.activeArtist?.copy(loadingMore = true)) }
        artistMoreJob?.cancel()
        artistMoreJob = targetScope.launch {
            try {
                val more = withContext(Dispatchers.IO) {
                    ExtractorHelper.getMoreChannelTabItems(artistServiceId, handler, page)
                }
                val nextPage = more.nextPage?.takeIf { Page.isValid(it) }
                artistNextPage = nextPage
                val incoming = more.items.orEmpty()
                    .filterIsInstance<StreamInfoItem>()
                    .map { s ->
                        PlayModeTrackItem(
                            serviceId = s.serviceId,
                            url = s.url,
                            title = s.name.orEmpty(),
                            uploader = s.uploaderName.orEmpty().ifBlank { artistFallbackName },
                            uploaderUrl = s.uploaderUrl ?: artistFallbackUrl,
                            thumbnailUrl = ImageStrategy.choosePreferredImage(s.thumbnails),
                            durationSeconds = s.duration
                        )
                    }
                stateFlow.update { current ->
                    val currentArtist = current.activeArtist ?: return@update current
                    if (currentArtist.url != active.url) return@update current
                    val existing = currentArtist.tracks.mapTo(HashSet(currentArtist.tracks.size + incoming.size)) { it.url }
                    val appended = incoming.filter { existing.add(it.url) }
                    current.copy(
                        activeArtist = currentArtist.copy(
                            tracks = currentArtist.tracks + appended,
                            loadingMore = false,
                            hasMore = nextPage != null
                        )
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                Log.w(TAG, "Could not load more artist tracks", error)
                stateFlow.update {
                    it.copy(activeArtist = it.activeArtist?.copy(loadingMore = false, hasMore = false))
                }
            }
        }
    }

    override fun closeArtistDetail() {
        artistJob?.cancel()
        artistMoreJob?.cancel()
        artistNextPage = null
        artistTabHandler = null
        stateFlow.update { it.copy(activeArtist = null) }
    }

    override suspend fun toggleFollowArtist(artist: PlayModeArtistDetail) {
        withContext(Dispatchers.IO) {
            if (artist.subscribed) {
                subscriptionManager.deleteSubscription(artist.serviceId, artist.url)
            } else {
                subscriptionManager.insertSubscription(
                    SubscriptionEntity(
                        serviceId = artist.serviceId,
                        url = artist.url,
                        name = artist.name,
                        avatarUrl = artist.avatarUrl,
                        subscriberCount = artist.subscriberCount.takeIf { it >= 0L },
                        description = artist.description.takeIf { it.isNotBlank() }
                    )
                )
            }
        }
    }

    override fun playTracks(
        activity: Activity,
        tracks: List<PlayModeTrackItem>,
        startIndex: Int,
        shuffle: Boolean,
        queueTitle: String
    ) {
        if (tracks.isEmpty()) return
        val ordered = if (shuffle) tracks.shuffled() else tracks
        val safeIndex = if (shuffle) 0 else startIndex.coerceIn(ordered.indices)
        val requests = ordered.map { track ->
            VideoRequest(
                serviceId = track.serviceId,
                url = track.url,
                title = track.title,
                uploaderName = track.uploader,
                uploaderUrl = track.uploaderUrl,
                thumbnailUrl = track.thumbnailUrl,
                durationSeconds = track.durationSeconds
            )
        }
        Media3Playback.playQueue(
            context = activity,
            requests = requests,
            startIndex = safeIndex,
            startPositionMs = 0L,
            playWhenReady = true,
            queueTitle = queueTitle.ifBlank { ordered[safeIndex].title }
        )
        NavigationHelper.openPlayMode(activity)
    }

    override fun enqueueTrack(activity: Activity, track: PlayModeTrackItem) {
        val request = VideoRequest(
            serviceId = track.serviceId,
            url = track.url,
            title = track.title,
            uploaderName = track.uploader,
            uploaderUrl = track.uploaderUrl,
            thumbnailUrl = track.thumbnailUrl,
            durationSeconds = track.durationSeconds
        )
        val added = Media3Playback.enqueue(listOf(request), next = false)
        Toast.makeText(
            activity,
            if (added) UiR.string.ui_added_to_queue else UiR.string.ui_queue_add_failed,
            Toast.LENGTH_SHORT
        ).show()
    }

    override suspend fun toggleLovedTrack(track: PlayModeTrackItem) {
        val preview = StreamInfoItem(
            track.serviceId,
            track.url,
            track.title.ifBlank { track.url },
            StreamType.VIDEO_STREAM
        ).apply {
            uploaderName = track.uploader
            uploaderUrl = track.uploaderUrl
            duration = track.durationSeconds
            thumbnails = ImageStrategy.dbUrlToImageList(track.thumbnailUrl)
        }
        lovedStore.toggle(PlayQueueItem.fromPublicItem(preview))
    }

    override suspend fun addTrackToPlaylist(activity: Activity, playlistId: Long, track: PlayModeTrackItem) {
        try {
            val entity = StreamEntity(
                serviceId = track.serviceId,
                url = track.url,
                title = track.title.ifBlank { track.url },
                streamType = StreamType.VIDEO_STREAM,
                duration = track.durationSeconds.coerceAtLeast(0L),
                uploader = track.uploader,
                uploaderUrl = track.uploaderUrl,
                thumbnailUrl = track.thumbnailUrl
            )
            withContext(Dispatchers.IO) {
                localPlaylists.appendToPlaylist(playlistId, listOf(entity))
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(activity, UiR.string.ui_saved_to_playlist, Toast.LENGTH_SHORT).show()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Log.w(TAG, "Could not save track to playlist", error)
            withContext(Dispatchers.Main) {
                Toast.makeText(activity, UiR.string.ui_save_to_playlist_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun openTrackRadio(activity: Activity, track: PlayModeTrackItem, artistMode: Boolean) {
        activity.startActivity(
            PlayModeRadioActivity.createIntentForTrack(
                context = activity,
                serviceId = track.serviceId,
                url = track.url,
                title = track.title,
                uploader = track.uploader,
                uploaderUrl = track.uploaderUrl,
                thumbnailUrl = track.thumbnailUrl,
                durationSeconds = track.durationSeconds,
                artistMode = artistMode
            )
        )
    }

    override fun openCurrentRadio(activity: Activity, artistMode: Boolean) {
        activity.startActivity(PlayModeRadioActivity.createIntent(activity, artistMode = artistMode))
    }

    override fun openLiveJam(activity: Activity) {
        activity.startActivity(PlayModeJamActivity.createIntent(activity))
    }

    override fun openAudioOutput(activity: Activity) {
        val intent = Intent(Settings.ACTION_SOUND_SETTINGS)
        if (intent.resolveActivity(activity.packageManager) != null) {
            activity.startActivity(intent)
        }
    }

    override fun openNowPlaying(activity: Activity) {
        NavigationHelper.openPlayMode(activity)
    }

    override fun shareItem(activity: Activity, title: String, url: String, thumbnailUrl: String?) {
        ShareUtils.shareText(activity, title, url, thumbnailUrl)
    }

    override fun copyLink(activity: Activity, url: String) {
        val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(url, url))
        Toast.makeText(activity, R.string.msg_copied, Toast.LENGTH_SHORT).show()
    }

    private fun buildLikedSongsDetail(lovedTracks: List<PlayModeTrackItem>): PlayModeCollectionDetail = PlayModeCollectionDetail(
        kind = PlayModeCollectionKind.LIKED_SONGS,
        id = "liked_songs",
        title = "Liked Songs",
        subtitle = "Songs you loved across CleanPipe",
        tracks = lovedTracks,
        loading = false
    )

    private fun buildTopSongsDetail(songs: List<ListenedSongEntry>): PlayModeCollectionDetail {
        val ranked = songs
            .sortedWith(compareByDescending<ListenedSongEntry> { it.watchCount }.thenByDescending { it.listenedAt })
            .take(50)
            .map { entry ->
                PlayModeTrackItem(
                    serviceId = entry.video.serviceId,
                    url = entry.video.url,
                    title = entry.video.title,
                    uploader = entry.video.channelName,
                    uploaderUrl = entry.video.channelUrl,
                    thumbnailUrl = entry.video.thumbnailUrl,
                    durationSeconds = entry.video.durationSeconds,
                    watchCount = entry.watchCount
                )
            }
        return PlayModeCollectionDetail(
            kind = PlayModeCollectionKind.TOP_SONGS,
            id = "top_songs",
            title = "Your Top Songs",
            subtitle = "Your most replayed tracks in Play Mode",
            tracks = ranked,
            loading = false
        )
    }

    private data class CoreLibrarySnapshot(
        val playlists: List<PlayModePlaylistItem>,
        val songs: List<ListenedSongEntry>,
        val playModeIntroSeen: Boolean,
        val songsIntroSeen: Boolean
    )

    companion object {
        private const val TAG = "AppUpNextHost"
        private const val KEY_PLAY_MODE_INTRO_SEEN = "play_mode_intro_seen"
        private const val KEY_SONGS_INTRO_SEEN = "play_mode_songs_intro_seen"
    }
}
