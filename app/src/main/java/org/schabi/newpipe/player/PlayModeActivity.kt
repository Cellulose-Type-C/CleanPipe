package org.schabi.newpipe.player

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.snapshotFlow
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.core.Single
import io.reactivex.rxjava3.disposables.SerialDisposable
import io.reactivex.rxjava3.schedulers.Schedulers
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.cleanpipe.ui.R as UiR
import org.cleanpipe.ui.playmode.PlayModeActions
import org.cleanpipe.ui.playmode.PlayModeLyricsStatus
import org.cleanpipe.ui.playmode.PlayModePlaylist
import org.cleanpipe.ui.playmode.PlayModeSuggestion
import org.cleanpipe.ui.playmode.PlayModeUiModel
import org.cleanpipe.ui.playmode.PlayModeView
import org.cleanpipe.videopage.VideoPage
import org.cleanpipe.videopage.VideoPagePlayback
import org.cleanpipe.videopage.VideoRequest
import org.schabi.newpipe.NewPipeDatabase
import org.schabi.newpipe.R as AppR
import org.schabi.newpipe.core.playback.Media3Playback
import org.schabi.newpipe.database.playlist.PlaylistLocalItem
import org.schabi.newpipe.database.playlist.PlaylistMetadataEntry
import org.schabi.newpipe.database.playlist.model.PlaylistRemoteEntity
import org.schabi.newpipe.database.stream.model.StreamEntity
import org.schabi.newpipe.local.bookmark.MergedPlaylistManager
import org.schabi.newpipe.local.playlist.LocalPlaylistManager
import org.schabi.newpipe.local.playlist.RemotePlaylistManager
import org.schabi.newpipe.loved.LovedVideosStore
import org.schabi.newpipe.player.helper.PlayModeSessionStore
import org.schabi.newpipe.player.playqueue.PlayQueue
import org.schabi.newpipe.player.playqueue.PlayQueueItem
import org.schabi.newpipe.player.playqueue.PlaylistPlayQueue
import org.schabi.newpipe.player.playqueue.SinglePlayQueue
import org.schabi.newpipe.util.ExtractorHelper
import org.schabi.newpipe.util.NavigationHelper
import org.schabi.newpipe.util.PermissionHelper
import org.schabi.newpipe.util.PlayModeHelper
import org.schabi.newpipe.util.ServiceHelper
import org.schabi.newpipe.util.ThemeHelper
import org.schabi.newpipe.util.external_communication.ShareUtils
import org.schabi.newpipe.util.image.ImageStrategy

/** The Play Mode screen, driven by the shared Media3 audio queue. */
class PlayModeActivity : AppCompatActivity() {
    private var viewModel: PlayModeViewModel? = null
    private lateinit var model: PlayModeUiModel
    private var destroyed = false
    private val playlistLoad = SerialDisposable()
    private val playlistWrite = SerialDisposable()
    private val lyricsLoad = SerialDisposable()
    private val lovedLoad = SerialDisposable()
    private val lovedWrite = SerialDisposable()
    private val lyricsCache = HashMap<String, LyricsRepository.Lyrics>()
    private var lyricsUrl: String? = null
    private var activeLyricsLookup: LyricsRepository.Lookup? = null
    private var lyricsGeneration = 0
    private val actions = object : PlayModeActions {
        override fun close() {
            finish()
        }

        override fun closeAndStop() {
            PlayerService.getRunningInstance()?.player?.takeIf { it.audioPlayerSelected() }?.let {
                it.service.destroyPlayerAndStopService()
            }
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
            if (VideoPagePlayback.existingPlayer() == null && VideoPagePlayback.isInUse()) {
                return
            }
            Media3Playback.togglePlayPause()
        }

        override fun previous() {
            if (model.queue.isNotEmpty()) {
                Media3Playback.select((model.queueIndex - 1).coerceAtLeast(0))
            }
        }

        override fun next() {
            if (model.queue.isNotEmpty()) {
                Media3Playback.select((model.queueIndex + 1).coerceAtMost(model.queue.lastIndex))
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
            startActivity(Intent(Settings.ACTION_SOUND_SETTINGS))
        }

        override fun playAsOverlay() {
            playCurrentAsOverlay()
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
        adoptLegacyPlayer()
        vm.start()
        var observedTrack: String? = null
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                snapshotFlow { model.trackUrl }.distinctUntilChanged().collect { url ->
                    if (url != observedTrack) {
                        observedTrack = url
                        onTrackChanged(url)
                    }
                }
            }
        }
    }

    /**
     * Moves an audio or popup queue that the old player is still running onto the shared
     * engine, so Play Mode does not open next to sound it cannot control.
     */
    private fun adoptLegacyPlayer() {
        if (VideoPagePlayback.isInUse()) {
            return
        }
        val service = PlayerService.getRunningInstance() ?: return
        val player = service.player?.takeIf { it.audioPlayerSelected() || it.popupPlayerSelected() }
            ?: return
        val queue = player.playQueue ?: return
        if (queue.isDisposed || queue.isEmpty) {
            return
        }
        PlayModeHelper.play(this, queue, true)
        PlayModeSessionStore.clear(this)
        service.destroyPlayerAndStopService()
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
        if (!PermissionHelper.isPopupEnabledElseAsk(this)) {
            return
        }
        val snapshot = VideoPagePlayback.snapshot.value
        if (snapshot.items.isEmpty()) return
        val items = snapshot.items.map { item ->
            org.schabi.newpipe.extractor.stream.StreamInfoItem(
                item.serviceId,
                item.url,
                item.title,
                org.schabi.newpipe.extractor.stream.StreamType.VIDEO_STREAM
            ).apply {
                uploaderName = item.uploader
                duration = item.durationSeconds
                thumbnails = ImageStrategy.dbUrlToImageList(item.thumbnailUrl)
            }
        }
        val queue = SinglePlayQueue(items, snapshot.index.coerceIn(items.indices)).apply {
            name = snapshot.queueTitle
        }
        val position = Media3Playback.currentPosition()
        if (position > 0) {
            queue.setRecovery(queue.index, position)
        }
        // The popup player has its own engine; do not leave Media3 audible underneath it.
        VideoPagePlayback.release()
        Media3Playback.clearSession(this)
        PlayModeSessionStore.clear(this)
        NavigationHelper.playOnPopupPlayer(this, queue, true)
        finish()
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
        playlistWrite.set(
            manager.appendToPlaylist(playlist.uid, listOf(StreamEntity(item)))
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({ _: List<Long> ->
                    if (!destroyed) {
                        Toast.makeText(
                            this,
                            UiR.string.ui_saved_to_playlist,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }, { error: Throwable ->
                    Log.e(TAG, "Could not add the current track to a playlist", error)
                    if (!destroyed) {
                        Toast.makeText(
                            this,
                            UiR.string.ui_save_to_playlist_failed,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                })
        )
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
        playlistWrite.set(
            manager.createPlaylist(trimmed, listOf(StreamEntity(item)))
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({ _: List<Long> ->
                    if (!destroyed) {
                        Toast.makeText(
                            this,
                            UiR.string.ui_playlist_created,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }, { error: Throwable ->
                    Log.e(TAG, "Could not create a playlist", error)
                    if (!destroyed) {
                        Toast.makeText(
                            this,
                            UiR.string.ui_playlist_create_failed,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                })
        )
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
        lovedLoad.set(null)
        model.loved = false
        if (url == null) return
        lovedLoad.set(
            LovedVideosStore.get(this).observeIsLoved(url)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({ loved ->
                    if (!destroyed) model.loved = loved
                }, { error ->
                    Log.w(TAG, "Could not observe Loved videos", error)
                })
        )
    }

    private fun toggleCurrentLoved() {
        val item = currentItem() ?: return
        val previous = model.loved
        lovedWrite.set(
            LovedVideosStore.get(this).toggleRx(item)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({ loved ->
                    if (!destroyed) {
                        model.loved = loved
                        Toast.makeText(
                            this,
                            if (loved) UiR.string.ui_added_to_loved else UiR.string.ui_removed_from_loved,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }, { error ->
                    if (!destroyed) {
                        model.loved = previous
                        Log.w(TAG, "Could not update Loved videos", error)
                        Toast.makeText(this, UiR.string.ui_loved_update_failed, Toast.LENGTH_SHORT).show()
                    }
                })
        )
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

        val request = Single.create<LyricsRepository.Lyrics> { emitter ->
            emitter.setCancellable { lookup.cancel() }
            try {
                val lyrics = LyricsRepository.fetch(item, lookup)
                if (!emitter.isDisposed && !lookup.isCancelled) {
                    emitter.onSuccess(lyrics)
                }
            } catch (failure: LyricsRepository.LyricsException) {
                if (!emitter.isDisposed && !lookup.isCancelled &&
                    failure.kind != LyricsRepository.LyricsException.Kind.CANCELLED
                ) {
                    emitter.onError(failure)
                }
            } catch (failure: RuntimeException) {
                if (!emitter.isDisposed && !lookup.isCancelled) {
                    emitter.onError(failure)
                }
            }
        }

        lyricsLoad.set(
            request
                .subscribeOn(Schedulers.io())
                .timeout(LYRICS_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({ lyrics ->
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
                }, { failure ->
                    if (isCurrentLyrics(generation, url)) {
                        if (activeLyricsLookup === lookup) {
                            activeLyricsLookup = null
                        }
                        Log.w(TAG, "Lyrics lookup $generation failed", failure)
                        model.lyricsStatus = PlayModeLyricsStatus.ERROR
                    }
                })
        )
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
        lyricsLoad.set(null)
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
        playlistLoad.set(null)

        val request: Single<List<PlayModePlaylist>> = if (forSaving) {
            local.playlists
                .firstOrError()
                .map { playlists -> mapLocalPlaylists(playlists) }
        } else {
            val remote = RemotePlaylistManager(database)
            MergedPlaylistManager.getMergedOrderedPlaylists(local, remote)
                .firstOrError()
                .map { playlists -> mapPlaylists(playlists) }
        }

        playlistLoad.set(
            request
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({ playlists ->
                    if (!destroyed) {
                        model.playlistsLoading = false
                        model.playlists = playlists
                    }
                }, { error ->
                    if (!destroyed) {
                        model.playlistsLoading = false
                        Log.e(TAG, "Could not load playlists", error)
                        Toast.makeText(
                            this,
                            UiR.string.ui_playlists_load_failed,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                })
        )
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
                subscribePlaylistQueue(
                    manager.getPlaylistStreams(playlist.uid)
                        .firstOrError()
                        .map { entries ->
                            val selected = SinglePlayQueue(
                                entries.map { it.toStreamInfoItem() },
                                0
                            )
                            selected.name = playlist.name
                            selected as PlayQueue
                        }
                )
            }

            is PlayModePlaylist.Remote -> {
                subscribePlaylistQueue(
                    ExtractorHelper.getPlaylistInfo(playlist.serviceId, playlist.url, false)
                        .subscribeOn(Schedulers.io())
                        .map { info -> PlaylistPlayQueue(info, 0) as PlayQueue }
                )
            }
        }
    }

    private fun subscribePlaylistQueue(queue: Single<PlayQueue>) {
        playlistLoad.set(null)
        playlistLoad.set(
            queue.observeOn(AndroidSchedulers.mainThread())
                .subscribe({ selected ->
                    if (!destroyed) {
                        if (selected.isEmpty) {
                            Toast.makeText(
                                this,
                                AppR.string.play_mode_playlist_empty,
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            PlayModeHelper.play(this, selected, false)
                        }
                    }
                }, { showPlaylistError() })
        )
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
        playlistLoad.dispose()
        playlistWrite.dispose()
        lyricsLoad.dispose()
        lovedLoad.dispose()
        lovedWrite.dispose()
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
