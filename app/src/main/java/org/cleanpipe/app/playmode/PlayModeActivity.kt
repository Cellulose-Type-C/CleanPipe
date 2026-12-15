package org.cleanpipe.app.playmode

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.snapshotFlow
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.cleanpipe.app.NewPipeDatabase
import org.cleanpipe.app.R as AppR
import org.cleanpipe.app.core.playback.Media3Playback
import org.cleanpipe.app.core.playback.queue.PlayQueue
import org.cleanpipe.app.core.playback.queue.PlayQueueItem
import org.cleanpipe.app.core.playback.queue.PlaylistPlayQueue
import org.cleanpipe.app.core.playback.queue.SinglePlayQueue
import org.cleanpipe.app.database.playlist.PlaylistLocalItem
import org.cleanpipe.app.database.playlist.PlaylistMetadataEntry
import org.cleanpipe.app.database.playlist.model.PlaylistRemoteEntity
import org.cleanpipe.app.database.stream.model.StreamEntity
import org.cleanpipe.app.local.bookmark.MergedPlaylistManager
import org.cleanpipe.app.local.playlist.LocalPlaylistManager
import org.cleanpipe.app.local.playlist.RemotePlaylistManager
import org.cleanpipe.app.loved.LovedVideosStore
import org.cleanpipe.app.playmode.PlayModeSessionStore
import org.cleanpipe.app.util.ExtractorHelper
import org.cleanpipe.app.util.NavigationHelper
import org.cleanpipe.app.util.PermissionHelper
import org.cleanpipe.app.util.ServiceHelper
import org.cleanpipe.app.util.ThemeHelper
import org.cleanpipe.app.util.external_communication.ShareUtils
import org.cleanpipe.app.util.image.ImageStrategy
import org.cleanpipe.app.util.play
import org.cleanpipe.extractor.stream.StreamType
import org.cleanpipe.ui.R as UiR
import org.cleanpipe.ui.playmode.PlayModeActions
import org.cleanpipe.ui.playmode.PlayModeLyricsStatus
import org.cleanpipe.ui.playmode.PlayModePlaylist
import org.cleanpipe.ui.playmode.PlayModeRadioTrack
import org.cleanpipe.ui.playmode.PlayModeSuggestion
import org.cleanpipe.ui.playmode.PlayModeUiModel
import org.cleanpipe.ui.playmode.PlayModeView
import org.cleanpipe.videopage.VideoPage
import org.cleanpipe.videopage.VideoPagePlayback
import org.cleanpipe.videopage.VideoRequest

/** The Play Mode screen, driven by the shared Media3 audio queue. */
class PlayModeActivity : AppCompatActivity() {
    private var viewModel: PlayModeViewModel? = null
    private lateinit var model: PlayModeUiModel
    private var destroyed = false
    private var playlistLoadJob: Job? = null
    private var playlistWriteJob: Job? = null
    private var lyricsLoadJob: Job? = null
    private var lovedLoadJob: Job? = null
    private var lovedWriteJob: Job? = null
    private var lovedUrl: String? = null
    private val lyricsCache = HashMap<String, LyricsRepository.Lyrics>()
    private var lyricsUrl: String? = null
    private var activeLyricsLookup: LyricsRepository.Lookup? = null
    private var lyricsGeneration = 0
    private val actions = object : PlayModeActions {
        override fun close() {
            finish()
        }

        override fun closeAndStop() {
            PlayModeJamEngine.leaveJam()
            PlayModeRadioEngine.stop()
            VideoPagePlayback.release()
            Media3Playback.clearSession(this@PlayModeActivity)
            PlayModeSessionStore.clear(this@PlayModeActivity)
            finish()
        }

        override fun openSettings() {
            NavigationHelper.openSettings(this@PlayModeActivity)
        }

        override fun openDetails() {
            openCurrentDetails()
        }

        override fun openChannel() {
            val channel = model.channel ?: return
            if (channel.url.isBlank()) return
            NavigationHelper.openChannelFragmentUsingIntent(
                this@PlayModeActivity,
                channel.serviceId,
                channel.url,
                channel.name
            )
        }

        override fun playSuggestion(suggestion: PlayModeSuggestion) {
            val request = VideoRequest(
                serviceId = suggestion.serviceId,
                url = suggestion.url,
                title = suggestion.title,
                uploaderName = suggestion.uploader,
                uploaderUrl = suggestion.uploaderUrl,
                thumbnailUrl = suggestion.thumbnailUrl,
                durationSeconds = suggestion.durationSeconds
            )
            Media3Playback.playQueue(
                this@PlayModeActivity,
                listOf(request),
                0,
                0,
                true,
                getString(UiR.string.ui_more_like_this)
            )
        }

        override fun loadPlaylists(forSaving: Boolean) {
            loadPlaylistsFor(forSaving)
        }

        override fun openPlaylist(playlist: PlayModePlaylist) {
            openSelectedPlaylist(playlist)
        }

        override fun saveToPlaylist(playlist: PlayModePlaylist) {
            saveCurrentToPlaylist(playlist)
        }

        override fun createPlaylist(name: String) {
            createPlaylistWithCurrent(name)
        }

        override fun loadLyrics() {
            loadCurrentLyrics()
        }

        override fun playPause() {
            Media3Playback.togglePlayPause()
        }

        override fun previous() {
            if (model.queue.isNotEmpty()) {
                Media3Playback.skipPrevious()
            }
        }

        override fun next() {
            if (model.queue.isNotEmpty()) {
                Media3Playback.skipNext()
            }
        }

        override fun seekTo(positionMs: Long) {
            VideoPagePlayback.existingPlayer()?.seekTo(positionMs)
            // Keep the thumb where the user dropped it until the player's next progress update.
            model.positionMs = positionMs
        }

        override fun toggleShuffle() {
            Media3Playback.toggleShuffle()
        }

        override fun cycleRepeat() {
            Media3Playback.cycleRepeat()
        }

        override fun share() {
            shareCurrent()
        }

        override fun toggleLoved() {
            toggleCurrentLoved()
        }

        override fun addCurrentToQueue() {
            addCurrentTrackToQueue()
        }

        override fun selectQueueItem(index: Int) {
            Media3Playback.select(index)
        }

        override fun removeQueueItem(index: Int) {
            Media3Playback.remove(index)
        }

        override fun setPlaybackSpeed(speed: Float) {
            model.playbackSpeed = speed
            Media3Playback.setSpeed(speed)
        }

        override fun openOutput() {
            val intent = Intent(Settings.ACTION_SOUND_SETTINGS)
            if (intent.resolveActivity(packageManager) != null) {
                startActivity(intent)
            }
        }

        override fun playAsOverlay() {
            playCurrentAsOverlay()
        }

        override fun startSongRadio() {
            launchRadio(PlayModeRadioEngine.Mode.SONG)
        }

        override fun startArtistRadio() {
            launchRadio(PlayModeRadioEngine.Mode.ARTIST)
        }

        override fun stopRadio() {
            PlayModeRadioEngine.stop()
            Toast.makeText(this@PlayModeActivity, UiR.string.ui_radio_stopped, Toast.LENGTH_SHORT).show()
        }

        override fun startSuggestionRadio(suggestion: PlayModeSuggestion) {
            val request = VideoRequest(
                serviceId = suggestion.serviceId,
                url = suggestion.url,
                title = suggestion.title,
                uploaderName = suggestion.uploader,
                uploaderUrl = suggestion.uploaderUrl,
                thumbnailUrl = suggestion.thumbnailUrl,
                durationSeconds = suggestion.durationSeconds
            )
            PlayModeRadioEngine.startFromTrack(
                context = this@PlayModeActivity,
                seed = request,
                mode = PlayModeRadioEngine.Mode.SONG
            ) { started, stationName ->
                if (destroyed) return@startFromTrack
                val message = if (started) {
                    getString(UiR.string.ui_radio_started, stationName)
                } else {
                    getString(UiR.string.ui_radio_failed)
                }
                Toast.makeText(this@PlayModeActivity, message, Toast.LENGTH_SHORT).show()
            }
        }

        override fun openSongRadioPage() {
            openRadioPage(PlayModeRadioEngine.Mode.SONG)
        }

        override fun openArtistRadioPage() {
            openRadioPage(PlayModeRadioEngine.Mode.ARTIST)
        }

        override fun closeRadioPage() {
            model.radioPageOpen = false
        }

        override fun playRadioStation() {
            val stationPlaying = model.radioActive &&
                model.radioTracks.any { it.url == model.trackUrl }
            if (stationPlaying) {
                Media3Playback.togglePlayPause()
                return
            }
            if (PlayModeRadioEngine.playStation(this@PlayModeActivity, startIndex = 0, shuffle = false)) {
                val name = model.radioStationName.ifBlank { getString(UiR.string.ui_radio) }
                Toast.makeText(
                    this@PlayModeActivity,
                    getString(UiR.string.ui_radio_started, name),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        override fun shuffleRadioStation() {
            PlayModeRadioEngine.playStation(this@PlayModeActivity, startIndex = 0, shuffle = true)
        }

        override fun playRadioTrack(index: Int) {
            PlayModeRadioEngine.playStation(this@PlayModeActivity, startIndex = index, shuffle = false)
        }

        override fun refreshRadioStation() {
            PlayModeRadioEngine.refreshStation { started, _ ->
                if (!destroyed && !started) {
                    Toast.makeText(
                        this@PlayModeActivity,
                        UiR.string.ui_radio_failed,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        override fun loadMoreRadioTracks() {
            PlayModeRadioEngine.loadMoreTracks()
        }

        override fun enqueueRadioTrack(track: PlayModeRadioTrack) {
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
                this@PlayModeActivity,
                if (added) UiR.string.ui_added_to_queue else UiR.string.ui_queue_add_failed,
                Toast.LENGTH_SHORT
            ).show()
        }

        override fun openTrackRadioPage(track: PlayModeRadioTrack, artistMode: Boolean) {
            model.radioPageOpen = true
            val seed = VideoRequest(
                serviceId = track.serviceId,
                url = track.url,
                title = track.title,
                uploaderName = track.uploader,
                uploaderUrl = track.uploaderUrl,
                thumbnailUrl = track.thumbnailUrl,
                durationSeconds = track.durationSeconds
            )
            val mode = if (artistMode) PlayModeRadioEngine.Mode.ARTIST else PlayModeRadioEngine.Mode.SONG
            PlayModeRadioEngine.openStationFromTrack(seed = seed, mode = mode) { started, _ ->
                if (!destroyed && !started) {
                    Toast.makeText(
                        this@PlayModeActivity,
                        UiR.string.ui_radio_failed,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        override fun shareRadioTrack(track: PlayModeRadioTrack) {
            ShareUtils.shareText(
                this@PlayModeActivity,
                track.title,
                track.url,
                track.thumbnailUrl
            )
        }

        override fun saveRadioStationAsPlaylist() {
            saveCurrentRadioStation()
        }

        override fun openJamSheet() {
            PlayModeJamEngine.clearError()
            model.jamSheetOpen = true
        }

        override fun closeJamSheet() {
            model.jamSheetOpen = false
        }

        override fun startJam(serverUrl: String, displayName: String, guestsCanControl: Boolean) {
            PlayModeJamEngine.startJam(
                context = this@PlayModeActivity,
                serverUrlInput = serverUrl,
                displayNameInput = displayName,
                guestsCanControl = guestsCanControl
            )
        }

        override fun joinJam(serverUrl: String, roomCodeOrLink: String, displayName: String) {
            PlayModeJamEngine.joinJam(
                context = this@PlayModeActivity,
                serverUrlInput = serverUrl,
                roomCodeOrLink = roomCodeOrLink,
                displayNameInput = displayName
            )
        }

        override fun leaveJam() {
            PlayModeJamEngine.leaveJam()
            model.jamSheetOpen = false
        }

        override fun endJam() {
            PlayModeJamEngine.endJam()
            model.jamSheetOpen = false
        }

        override fun setJamGuestsCanControl(allowed: Boolean) {
            PlayModeJamEngine.setGuestsCanControl(allowed)
        }

        override fun shareJamInvite() {
            val code = model.jamRoomCode
            val link = model.jamInviteLink
            if (code.isBlank()) return
            val shareBody = if (link.isNotBlank()) {
                getString(UiR.string.ui_jam_share_message, code, link)
            } else {
                code
            }
            ShareUtils.shareText(
                this@PlayModeActivity,
                getString(UiR.string.ui_live_jam),
                shareBody,
                model.thumbnailUrl
            )
        }

        override fun copyJamCode() {
            val code = model.jamRoomCode
            if (code.isBlank()) return
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText(getString(UiR.string.ui_live_jam), code))
            Toast.makeText(
                this@PlayModeActivity,
                UiR.string.ui_jam_code_copied,
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun openRadioPage(mode: PlayModeRadioEngine.Mode) {
        model.radioPageOpen = true
        PlayModeRadioEngine.openStationFromCurrent(
            mode = mode,
            applyToPlayback = false,
            forceRefresh = false
        ) { started, _ ->
            if (!destroyed && !started) {
                Toast.makeText(this, UiR.string.ui_radio_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun saveCurrentRadioStation() {
        val tracks = PlayModeRadioEngine.state.value.tracks
        if (tracks.isEmpty()) return
        val playlistName = PlayModeRadioEngine.state.value.stationName
            .ifBlank { getString(UiR.string.ui_radio) }
        val entities = tracks.map { track ->
            StreamEntity(
                serviceId = track.serviceId,
                url = track.url,
                title = track.title.orEmpty().ifBlank { track.url },
                streamType = StreamType.VIDEO_STREAM,
                duration = track.durationSeconds.coerceAtLeast(0L),
                uploader = track.uploaderName.orEmpty(),
                uploaderUrl = track.uploaderUrl,
                thumbnailUrl = track.thumbnailUrl
            )
        }
        val manager = LocalPlaylistManager(NewPipeDatabase.getInstance(this))
        playlistWriteJob?.cancel()
        playlistWriteJob = lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    manager.createPlaylist(playlistName, entities)
                }
                PlayModeRadioEngine.markSavedPlaylist()
                if (!destroyed) {
                    Toast.makeText(
                        this@PlayModeActivity,
                        UiR.string.ui_radio_saved_playlist,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                Log.e(TAG, "Could not save Radio station as playlist", error)
                if (!destroyed) {
                    Toast.makeText(
                        this@PlayModeActivity,
                        UiR.string.ui_playlist_create_failed,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun launchRadio(mode: PlayModeRadioEngine.Mode) {
        PlayModeRadioEngine.startFromCurrent(mode = mode) { started, stationName ->
            if (destroyed) return@startFromCurrent
            val message = if (started) {
                getString(UiR.string.ui_radio_started, stationName)
            } else {
                getString(UiR.string.ui_radio_failed)
            }
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.setDayNightMode(this)
        ThemeHelper.setTheme(this, ServiceHelper.getSelectedServiceId(this))
        super.onCreate(savedInstanceState)
        configureWindow()
        val vm = ViewModelProvider(this)[PlayModeViewModel::class.java]
        viewModel = vm
        model = vm.model
        setContentView(PlayModeView.create(this, model, actions))
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    when {
                        model.jamSheetOpen -> model.jamSheetOpen = false
                        model.radioPageOpen -> model.radioPageOpen = false
                        else -> finish()
                    }
                }
            }
        )
        vm.start()
        handleJamInviteIntent(intent)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                snapshotFlow { model.trackUrl }.distinctUntilChanged().collect { url ->
                    if (url != vm.lastObservedTrackUrl) {
                        vm.lastObservedTrackUrl = url
                        onTrackChanged(url)
                    } else {
                        observeLoved(url)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleJamInviteIntent(intent)
    }

    private fun handleJamInviteIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (!uri.scheme.equals("cleanpipe", ignoreCase = true) ||
            !uri.host.equals("jam", ignoreCase = true)
        ) {
            return
        }
        val parsed = PlayModeJamEngine.parseInviteInput(uri.toString()) ?: return
        model.jamPrefillCode = parsed.roomCode
        model.jamPrefillServer = parsed.serverUrl.orEmpty()
        PlayModeJamEngine.clearError()
        model.jamSheetOpen = true
    }

    /**
     * Lets the ambient gradient behind the Compose content run under the transparent system
     * bars, which keep light icons whatever the artwork's sampled color is.
     */
    private fun configureWindow() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.navigationBarDividerColor = Color.TRANSPARENT
        window.setStatusBarContrastEnforced(false)
        window.setNavigationBarContrastEnforced(false)
        // A dark fallback for the first frame before Compose's animated gradient paints.
        window.setBackgroundDrawable(ColorDrawable(FALLBACK_BACKGROUND))
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.setAppearanceLightStatusBars(false)
        controller.setAppearanceLightNavigationBars(false)
    }

    private fun currentItem(): PlayQueueItem? = viewModel?.currentItem()

    private fun shareCurrent() {
        val item = currentItem() ?: return
        ShareUtils.shareText(
            this,
            item.title,
            item.url,
            ImageStrategy.choosePreferredImage(item.thumbnails)
        )
    }

    private fun playCurrentAsOverlay() {
        val snapshot = VideoPagePlayback.snapshot.value
        // Build the fallback from the same snapshot that was checked. Media3Playback.state is a
        // separate flow and can still be empty/stale, which previously produced a null fallback
        // and finished this Activity into an empty overlay.
        val current = snapshot.items.getOrNull(snapshot.index) ?: return
        val fallback = VideoRequest(
            serviceId = current.serviceId,
            url = current.url,
            title = current.title,
            uploaderName = current.uploader,
            uploaderUrl = current.uploaderUrl,
            uploaderAvatarUrl = current.uploaderAvatarUrl,
            thumbnailUrl = current.thumbnailUrl,
            durationSeconds = current.durationSeconds,
            startPositionMs = Media3Playback.currentPosition().coerceAtLeast(0)
        )
        if (org.cleanpipe.videopage.VideoPopup.openFromPlayMode(this, fallback)) {
            finish()
        }
    }

    private fun openCurrentDetails() {
        val item = currentItem() ?: return
        val uploaderUrl = item.uploaderUrl?.takeIf { it.isNotBlank() }
            ?: model.channel?.url?.takeIf { it.isNotBlank() }
        val uploaderAvatarUrl = Media3Playback.currentItem()?.uploaderAvatarUrl
            ?: model.channel?.avatarUrl
        val request = VideoRequest(
            serviceId = item.serviceId,
            url = item.url,
            title = item.title,
            uploaderName = item.uploader,
            uploaderUrl = uploaderUrl,
            uploaderAvatarUrl = uploaderAvatarUrl,
            thumbnailUrl = ImageStrategy.choosePreferredImage(item.thumbnails),
            durationSeconds = item.duration,
            startPositionMs = Media3Playback.currentPosition()
        )
        // Leave audio mode before opening the page, or MainActivity routes the intent back here.
        VideoPagePlayback.release()
        Media3Playback.clearSession(this)
        PlayModeSessionStore.clear(this)
        VideoPage.open(this, request)
        finish()
    }

    private fun saveCurrentToPlaylist(playlist: PlayModePlaylist) {
        if (playlist !is PlayModePlaylist.Local) {
            return
        }
        val item = currentItem() ?: return
        val manager = LocalPlaylistManager(NewPipeDatabase.getInstance(this))
        playlistWriteJob?.cancel()
        playlistWriteJob = lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    manager.appendToPlaylist(playlist.uid, listOf(StreamEntity(item)))
                }
                if (!destroyed) {
                    Toast.makeText(
                        this@PlayModeActivity,
                        UiR.string.ui_saved_to_playlist,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                Log.e(TAG, "Could not add the current track to a playlist", error)
                if (!destroyed) {
                    Toast.makeText(
                        this@PlayModeActivity,
                        UiR.string.ui_save_to_playlist_failed,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun createPlaylistWithCurrent(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            Toast.makeText(
                this,
                UiR.string.ui_playlist_name_required,
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        val item = currentItem() ?: return
        val manager = LocalPlaylistManager(NewPipeDatabase.getInstance(this))
        playlistWriteJob?.cancel()
        playlistWriteJob = lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    manager.createPlaylist(trimmed, listOf(StreamEntity(item)))
                }
                if (!destroyed) {
                    Toast.makeText(
                        this@PlayModeActivity,
                        UiR.string.ui_playlist_created,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                Log.e(TAG, "Could not create a playlist", error)
                if (!destroyed) {
                    Toast.makeText(
                        this@PlayModeActivity,
                        UiR.string.ui_playlist_create_failed,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    /**
     * Loads lyrics for the current track. The sheet trigger and the explicit Retry both come
     * through here; repeated requests for the same active lookup are ignored.
     */
    private fun loadCurrentLyrics() {
        if (destroyed) {
            return
        }
        val item = currentItem()
        if (item == null) {
            clearLyricsForNoTrack()
            return
        }
        val url = item.url
        if (url == lyricsUrl && activeLyricsLookup != null &&
            model.lyricsStatus == PlayModeLyricsStatus.LOADING
        ) {
            return
        }
        val cached = lyricsCache[url]
        if (cached != null) {
            stopLyricsLookup()
            lyricsUrl = url
            model.trackUrl = url
            applyLyrics(cached)
            return
        }
        startLyricsLookup(item, url)
    }

    private fun observeLoved(url: String?) {
        lovedLoadJob?.cancel()
        lovedLoadJob = null
        lovedUrl = url
        model.loved = false
        if (url == null) return
        lovedLoadJob = lifecycleScope.launch {
            try {
                LovedVideosStore.get(this@PlayModeActivity).isLoved(url).collect { loved ->
                    if (!destroyed && lovedUrl == url) model.loved = loved
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                Log.w(TAG, "Could not observe Loved videos", error)
            }
        }
    }

    private fun toggleCurrentLoved() {
        val item = currentItem() ?: return
        val url = item.url
        val previous = model.loved
        lovedWriteJob?.cancel()
        lovedWriteJob = lifecycleScope.launch {
            try {
                val loved = withContext(Dispatchers.IO) {
                    LovedVideosStore.get(this@PlayModeActivity).toggle(item)
                }
                // The user may have switched tracks while the database write was in flight.
                // Never apply a stale result to the newly selected track.
                if (!destroyed && lovedUrl == url) {
                    model.loved = loved
                    Toast.makeText(
                        this@PlayModeActivity,
                        if (loved) UiR.string.ui_added_to_loved else UiR.string.ui_removed_from_loved,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                if (!destroyed && lovedUrl == url) {
                    model.loved = previous
                    Log.w(TAG, "Could not update Loved videos", error)
                    Toast.makeText(
                        this@PlayModeActivity,
                        UiR.string.ui_loved_update_failed,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun addCurrentTrackToQueue() {
        val item = currentItem() ?: return
        val request = VideoRequest(
            serviceId = item.serviceId,
            url = item.url,
            title = item.title,
            uploaderName = item.uploader,
            uploaderUrl = item.uploaderUrl,
            thumbnailUrl = ImageStrategy.choosePreferredImage(item.thumbnails),
            durationSeconds = item.duration
        )
        val added = Media3Playback.enqueue(listOf(request), false)
        Toast.makeText(
            this,
            if (added) UiR.string.ui_added_to_queue else UiR.string.ui_queue_add_failed,
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun onTrackChanged(url: String?) {
        observeLoved(url)
        stopLyricsLookup()
        lyricsUrl = url
        model.lyricsStatus = PlayModeLyricsStatus.IDLE
        model.lyrics = emptyList()
    }

    private fun startLyricsLookup(item: PlayQueueItem, url: String) {
        stopLyricsLookup()
        val generation = ++lyricsGeneration
        val lookup = LyricsRepository.newLookup(generation)
        activeLyricsLookup = lookup
        lyricsUrl = url
        model.trackUrl = url
        model.lyricsStatus = PlayModeLyricsStatus.LOADING
        model.lyrics = emptyList()

        lyricsLoadJob = lifecycleScope.launch {
            try {
                val lyrics = withTimeout(LYRICS_TIMEOUT_SECONDS * 1000L) {
                    withContext(Dispatchers.IO) {
                        LyricsRepository.fetch(item, lookup)
                    }
                }
                if (isCurrentLyrics(generation, url)) {
                    if (activeLyricsLookup === lookup) {
                        activeLyricsLookup = null
                    }
                    if (lyrics.status == PlayModeLyricsStatus.READY ||
                        lyrics.status == PlayModeLyricsStatus.INSTRUMENTAL
                    ) {
                        lyricsCache[url] = lyrics
                    }
                    applyLyrics(lyrics)
                }
            } catch (cancelled: CancellationException) {
                lookup.cancel()
                throw cancelled
            } catch (failure: Throwable) {
                if (isCurrentLyrics(generation, url)) {
                    if (activeLyricsLookup === lookup) {
                        activeLyricsLookup = null
                    }
                    Log.w(TAG, "Lyrics lookup $generation failed", failure)
                    model.lyricsStatus = PlayModeLyricsStatus.ERROR
                }
            }
        }
    }

    private fun clearLyricsForNoTrack() {
        stopLyricsLookup()
        lyricsUrl = null
        model.trackUrl = null
        model.lyricsStatus = PlayModeLyricsStatus.IDLE
        model.lyrics = emptyList()
    }

    /**
     * Invalidates and cancels outstanding work without touching the displayed lyrics state. The
     * next request gets a fresh generation, so late callbacks from this one are rejected.
     */
    private fun stopLyricsLookup() {
        lyricsGeneration++
        val lookup = activeLyricsLookup
        activeLyricsLookup = null
        lookup?.cancel()
        lyricsLoadJob?.cancel()
        lyricsLoadJob = null
    }

    private fun isCurrentLyrics(generation: Int, url: String): Boolean {
        if (destroyed || generation != lyricsGeneration) {
            return false
        }
        val item = currentItem()
        return item != null && url == item.url && url == lyricsUrl
    }

    private fun applyLyrics(lyrics: LyricsRepository.Lyrics) {
        model.lyricsStatus = lyrics.status
        model.lyrics = lyrics.lines
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onStop() {
        viewModel?.saveSession()
        super.onStop()
    }

    private fun loadPlaylistsFor(forSaving: Boolean) {
        val database = NewPipeDatabase.getInstance(this)
        val local = LocalPlaylistManager(database)
        model.playlists = emptyList()
        model.playlistsLoading = true
        playlistLoadJob?.cancel()
        playlistLoadJob = lifecycleScope.launch {
            try {
                val playlists = withContext(Dispatchers.IO) {
                    if (forSaving) {
                        mapLocalPlaylists(local.playlists.first())
                    } else {
                        val remote = RemotePlaylistManager(database)
                        mapPlaylists(MergedPlaylistManager.getMergedOrderedPlaylists(local, remote).first())
                    }
                }
                if (!destroyed) {
                    model.playlistsLoading = false
                    model.playlists = playlists
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                if (!destroyed) {
                    model.playlistsLoading = false
                    Log.e(TAG, "Could not load playlists", error)
                    Toast.makeText(
                        this@PlayModeActivity,
                        UiR.string.ui_playlists_load_failed,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun mapLocalPlaylists(
        playlists: List<PlaylistMetadataEntry>
    ): List<PlayModePlaylist> {
        val result = ArrayList<PlayModePlaylist>(playlists.size)
        for (playlist in playlists) {
            if (isLovedPlaylist(playlist.orderingName)) {
                continue
            }
            result.add(
                PlayModePlaylist.Local(
                    playlist.uid,
                    displayPlaylistName(playlist.orderingName),
                    playlist.streamCount
                )
            )
        }
        return result
    }

    private fun mapPlaylists(playlists: List<PlaylistLocalItem>): List<PlayModePlaylist> {
        val result = ArrayList<PlayModePlaylist>(playlists.size)
        for (playlist in playlists) {
            when (playlist) {
                is PlaylistMetadataEntry -> {
                    if (isLovedPlaylist(playlist.orderingName)) {
                        continue
                    }
                    result.add(
                        PlayModePlaylist.Local(
                            playlist.uid,
                            displayPlaylistName(playlist.orderingName),
                            playlist.streamCount
                        )
                    )
                }

                is PlaylistRemoteEntity -> {
                    val url = playlist.url
                    if (url == null || playlist.serviceId != 0 ||
                        isLovedPlaylist(playlist.orderingName)
                    ) {
                        continue
                    }
                    result.add(
                        PlayModePlaylist.Remote(
                            playlist.serviceId,
                            url,
                            displayPlaylistName(playlist.orderingName)
                        )
                    )
                }
            }
        }
        return result
    }

    private fun isLovedPlaylist(name: String?): Boolean = name != null && name == getString(org.cleanpipe.library.R.string.lb_loved_videos)

    private fun displayPlaylistName(name: String?): String = if (name == null || name.trim().isEmpty()) {
        getString(AppR.string.play_mode_unnamed_playlist)
    } else {
        name
    }

    private fun openSelectedPlaylist(playlist: PlayModePlaylist) {
        when (playlist) {
            is PlayModePlaylist.Local -> {
                val manager = LocalPlaylistManager(NewPipeDatabase.getInstance(this))
                launchPlaylistQueue {
                    val entries = manager.getPlaylistStreams(playlist.uid).first()
                    SinglePlayQueue(entries.map { it.toStreamInfoItem() }, 0).apply {
                        name = playlist.name
                    }
                }
            }

            is PlayModePlaylist.Remote -> {
                launchPlaylistQueue {
                    val info = ExtractorHelper.getPlaylistInfo(playlist.serviceId, playlist.url, false)
                    PlaylistPlayQueue(info, 0)
                }
            }
        }
    }

    private fun launchPlaylistQueue(load: suspend () -> PlayQueue) {
        playlistLoadJob?.cancel()
        playlistLoadJob = lifecycleScope.launch {
            try {
                val selected = withContext(Dispatchers.IO) { load() }
                if (!destroyed) {
                    if (selected.isEmpty) {
                        Toast.makeText(
                            this@PlayModeActivity,
                            AppR.string.play_mode_playlist_empty,
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        selected.play(this@PlayModeActivity, false)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                showPlaylistError()
            }
        }
    }

    private fun showPlaylistError() {
        if (!destroyed) {
            Toast.makeText(this, AppR.string.play_mode_playlist_failed, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroy() {
        destroyed = true
        viewModel = null
        stopLyricsLookup()
        playlistLoadJob?.cancel()
        playlistWriteJob?.cancel()
        lyricsLoadJob?.cancel()
        lovedLoadJob?.cancel()
        lovedWriteJob?.cancel()
        super.onDestroy()
    }

    companion object {
        /** Compatibility extra used by existing Play Mode launch intents. */
        const val EXTRA_PLAYBACK_STARTED = "playback_started"

        private const val TAG = "PlayModeActivity"
        private val FALLBACK_BACKGROUND = 0xFF0B0705.toInt()
        private const val LYRICS_TIMEOUT_SECONDS = 20L
    }
}
