package org.cleanpipe.app.playmode

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.cleanpipe.app.NewPipeDatabase
import org.cleanpipe.app.core.playback.Media3Playback
import org.cleanpipe.app.database.stream.model.StreamEntity
import org.cleanpipe.app.local.playlist.LocalPlaylistManager
import org.cleanpipe.app.util.NavigationHelper
import org.cleanpipe.app.util.ServiceHelper
import org.cleanpipe.app.util.ThemeHelper
import org.cleanpipe.app.util.external_communication.ShareUtils
import org.cleanpipe.extractor.stream.StreamType
import org.cleanpipe.ui.R as UiR
import org.cleanpipe.ui.playmode.PlayModeActions
import org.cleanpipe.ui.playmode.PlayModePlaylist
import org.cleanpipe.ui.playmode.PlayModeRadioTrack
import org.cleanpipe.ui.playmode.PlayModeRadioView
import org.cleanpipe.ui.playmode.PlayModeSuggestion
import org.cleanpipe.ui.playmode.PlayModeUiModel
import org.cleanpipe.videopage.VideoRequest

/**
 * Standalone full-screen Radio page for Play Mode, mirroring Spotify's dedicated Song/Artist
 * Radio view without crowding the Now Playing screen.
 */
class PlayModeRadioActivity : AppCompatActivity() {
    private lateinit var model: PlayModeUiModel
    private var destroyed = false
    private var saveJob: Job? = null

    private val actions = object : PlayModeActions {
        override fun close() = finish()
        override fun closeAndStop() = finish()
        override fun openSettings() = NavigationHelper.openSettings(this@PlayModeRadioActivity)
        override fun openDetails() = Unit
        override fun openChannel() = Unit
        override fun playSuggestion(suggestion: PlayModeSuggestion) = Unit
        override fun loadPlaylists(forSaving: Boolean) = Unit
        override fun openPlaylist(playlist: PlayModePlaylist) = Unit
        override fun saveToPlaylist(playlist: PlayModePlaylist) = Unit
        override fun createPlaylist(name: String) = Unit
        override fun loadLyrics() = Unit
        override fun playPause() = Media3Playback.togglePlayPause()
        override fun previous() = Media3Playback.skipPrevious()
        override fun next() = Media3Playback.skipNext()
        override fun seekTo(positionMs: Long) = Unit
        override fun toggleShuffle() = Media3Playback.toggleShuffle()
        override fun cycleRepeat() = Media3Playback.cycleRepeat()
        override fun share() = Unit
        override fun toggleLoved() = Unit
        override fun addCurrentToQueue() = Unit
        override fun selectQueueItem(index: Int) = Media3Playback.select(index)
        override fun removeQueueItem(index: Int) = Media3Playback.remove(index)
        override fun setPlaybackSpeed(speed: Float) = Media3Playback.setSpeed(speed)
        override fun openOutput() = Unit
        override fun playAsOverlay() = Unit

        override fun closeRadioPage() {
            finish()
        }

        override fun openSongRadioPage() {
            loadStation(PlayModeRadioEngine.Mode.SONG)
        }

        override fun openArtistRadioPage() {
            loadStation(PlayModeRadioEngine.Mode.ARTIST)
        }

        override fun stopRadio() {
            PlayModeRadioEngine.stop()
            Toast.makeText(this@PlayModeRadioActivity, UiR.string.ui_radio_stopped, Toast.LENGTH_SHORT).show()
        }

        override fun playRadioStation() {
            val stationPlaying = model.radioActive &&
                model.radioTracks.any { it.url == model.trackUrl }
            if (stationPlaying) {
                Media3Playback.togglePlayPause()
                return
            }
            if (PlayModeRadioEngine.playStation(this@PlayModeRadioActivity, startIndex = 0, shuffle = false)) {
                val name = model.radioStationName.ifBlank { getString(UiR.string.ui_radio) }
                Toast.makeText(
                    this@PlayModeRadioActivity,
                    getString(UiR.string.ui_radio_started, name),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        override fun shuffleRadioStation() {
            PlayModeRadioEngine.playStation(this@PlayModeRadioActivity, startIndex = 0, shuffle = true)
        }

        override fun playRadioTrack(index: Int) {
            PlayModeRadioEngine.playStation(this@PlayModeRadioActivity, startIndex = index, shuffle = false)
        }

        override fun refreshRadioStation() {
            PlayModeRadioEngine.refreshStation { started, _ ->
                if (!destroyed && !started) {
                    Toast.makeText(this@PlayModeRadioActivity, UiR.string.ui_radio_failed, Toast.LENGTH_SHORT).show()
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
                this@PlayModeRadioActivity,
                if (added) UiR.string.ui_added_to_queue else UiR.string.ui_queue_add_failed,
                Toast.LENGTH_SHORT
            ).show()
        }

        override fun openTrackRadioPage(track: PlayModeRadioTrack, artistMode: Boolean) {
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
                    Toast.makeText(this@PlayModeRadioActivity, UiR.string.ui_radio_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }

        override fun openTrackArtist(track: PlayModeRadioTrack) {
            val url = track.uploaderUrl?.takeIf { it.isNotBlank() } ?: return
            NavigationHelper.openChannelFragmentUsingIntent(
                this@PlayModeRadioActivity,
                track.serviceId,
                url,
                track.uploader
            )
        }

        override fun shareRadioTrack(track: PlayModeRadioTrack) {
            ShareUtils.shareText(
                this@PlayModeRadioActivity,
                track.title,
                track.url,
                track.thumbnailUrl
            )
        }

        override fun saveRadioStationAsPlaylist() {
            saveStationAsPlaylist()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.setDayNightMode(this)
        ThemeHelper.setTheme(this, ServiceHelper.getSelectedServiceId(this))
        super.onCreate(savedInstanceState)
        configureWindow()

        val vm = ViewModelProvider(this)[PlayModeViewModel::class.java]
        model = vm.model
        setContentView(PlayModeRadioView.create(this, model, actions))
        vm.start()

        handleLaunchIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent) {
        val artistMode = intent.getBooleanExtra(EXTRA_ARTIST_MODE, false)
        val mode = if (artistMode) PlayModeRadioEngine.Mode.ARTIST else PlayModeRadioEngine.Mode.SONG
        val seedUrl = intent.getStringExtra(EXTRA_SEED_URL)?.takeIf { it.isNotBlank() }
        if (seedUrl != null) {
            val seed = VideoRequest(
                serviceId = intent.getIntExtra(EXTRA_SEED_SERVICE_ID, 0),
                url = seedUrl,
                title = intent.getStringExtra(EXTRA_SEED_TITLE).orEmpty(),
                uploaderName = intent.getStringExtra(EXTRA_SEED_UPLOADER).orEmpty(),
                uploaderUrl = intent.getStringExtra(EXTRA_SEED_UPLOADER_URL),
                thumbnailUrl = intent.getStringExtra(EXTRA_SEED_THUMBNAIL),
                durationSeconds = intent.getLongExtra(EXTRA_SEED_DURATION, -1L)
            )
            PlayModeRadioEngine.openStationFromTrack(seed = seed, mode = mode) { started, _ ->
                if (!destroyed && !started) {
                    Toast.makeText(this, UiR.string.ui_radio_failed, Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            loadStation(mode)
        }
    }

    override fun onDestroy() {
        destroyed = true
        saveJob?.cancel()
        super.onDestroy()
    }

    private fun loadStation(mode: PlayModeRadioEngine.Mode) {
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

    private fun saveStationAsPlaylist() {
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
        saveJob?.cancel()
        saveJob = lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    manager.createPlaylist(playlistName, entities)
                }
                PlayModeRadioEngine.markSavedPlaylist()
                if (!destroyed) {
                    Toast.makeText(
                        this@PlayModeRadioActivity,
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
                        this@PlayModeRadioActivity,
                        UiR.string.ui_playlist_create_failed,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun configureWindow() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.navigationBarDividerColor = Color.TRANSPARENT
        window.setStatusBarContrastEnforced(false)
        window.setNavigationBarContrastEnforced(false)
        window.setBackgroundDrawable(ColorDrawable(0xFF121212.toInt()))
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.setAppearanceLightStatusBars(false)
        controller.setAppearanceLightNavigationBars(false)
    }

    companion object {
        private const val TAG = "PlayModeRadioActivity"
        const val EXTRA_ARTIST_MODE = "artist_mode"
        const val EXTRA_SEED_SERVICE_ID = "seed_service_id"
        const val EXTRA_SEED_URL = "seed_url"
        const val EXTRA_SEED_TITLE = "seed_title"
        const val EXTRA_SEED_UPLOADER = "seed_uploader"
        const val EXTRA_SEED_UPLOADER_URL = "seed_uploader_url"
        const val EXTRA_SEED_THUMBNAIL = "seed_thumbnail"
        const val EXTRA_SEED_DURATION = "seed_duration"

        fun createIntent(context: Context, artistMode: Boolean = false): Intent {
            return Intent(context, PlayModeRadioActivity::class.java).apply {
                putExtra(EXTRA_ARTIST_MODE, artistMode)
            }
        }

        fun createIntentForTrack(
            context: Context,
            serviceId: Int,
            url: String,
            title: String,
            uploader: String,
            uploaderUrl: String?,
            thumbnailUrl: String?,
            durationSeconds: Long,
            artistMode: Boolean = false
        ): Intent = Intent(context, PlayModeRadioActivity::class.java).apply {
            putExtra(EXTRA_ARTIST_MODE, artistMode)
            putExtra(EXTRA_SEED_SERVICE_ID, serviceId)
            putExtra(EXTRA_SEED_URL, url)
            putExtra(EXTRA_SEED_TITLE, title)
            putExtra(EXTRA_SEED_UPLOADER, uploader)
            putExtra(EXTRA_SEED_UPLOADER_URL, uploaderUrl)
            putExtra(EXTRA_SEED_THUMBNAIL, thumbnailUrl)
            putExtra(EXTRA_SEED_DURATION, durationSeconds)
        }
    }
}
