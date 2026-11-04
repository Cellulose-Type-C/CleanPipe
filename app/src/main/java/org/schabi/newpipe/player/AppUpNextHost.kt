package org.schabi.newpipe.player

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import com.google.android.exoplayer2.PlaybackParameters
import com.google.android.exoplayer2.Player as ExoPlayer
import java.util.function.Consumer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.cleanpipe.ui.playmode.PlayModeQueueItem
import org.cleanpipe.ui.playmode.PlayModeRepeat
import org.cleanpipe.ui.theme.UiTheme
import org.cleanpipe.upnext.UpNextHost
import org.cleanpipe.upnext.UpNextState
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.newui.uiTheme
import org.schabi.newpipe.player.event.PlayerEventListener
import org.schabi.newpipe.player.playqueue.PlayQueue
import org.schabi.newpipe.util.NavigationHelper
import org.schabi.newpipe.util.image.ImageStrategy

/**
 * Plugs the music player's queue into the Up next tab. It binds to the player service while the
 * tab is shown and mirrors the live queue into a [StateFlow], the way [NowPlayingCardController]
 * keeps the now-playing card in step with the player.
 */
class AppUpNextHost(context: Context) : UpNextHost {
    private val app = context.applicationContext

    private val stateFlow = MutableStateFlow(UpNextState())
    private var serviceConnection: ServiceConnection? = null
    private var started = false
    private var playerService: PlayerService? = null
    private var player: Player? = null

    override val theme: UiTheme
        get() = uiTheme(app)

    override fun state(): StateFlow<UpNextState> = stateFlow

    override fun start() {
        if (serviceConnection != null) {
            return
        }
        started = true
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) {
                if (!started) {
                    return
                }
                val boundService = (service as? PlayerService.LocalBinder)?.service ?: return
                playerService = boundService
                // Answers with the current player (or null) right away.
                boundService.addPlayerListener(playerStateListener)
            }

            override fun onServiceDisconnected(name: ComponentName) {
                playerService?.removePlayerListener(playerStateListener)
                playerService = null
                attachPlayer(null)
            }
        }
        serviceConnection = connection
        val bound = app.bindService(
            Intent(app, PlayerService::class.java)
                .setAction(PlayerService.BIND_PLAYER_HOLDER_ACTION),
            connection,
            Context.BIND_AUTO_CREATE
        )
        if (!bound) {
            serviceConnection = null
            started = false
        }
    }

    override fun stop() {
        started = false
        val connection = serviceConnection ?: return
        serviceConnection = null
        playerService?.removePlayerListener(playerStateListener)
        playerService = null
        attachPlayer(null)
        app.unbindService(connection)
    }

    override fun select(activity: Activity, index: Int) {
        val activePlayer = player ?: return
        val queue = activePlayer.playQueue ?: return
        if (index < 0 || index >= queue.size()) {
            return
        }
        val item = queue.getItem(index) ?: return
        activePlayer.selectQueueItem(item)
    }

    override fun remove(activity: Activity, index: Int) {
        val queue = player?.playQueue ?: return
        if (index < 0 || index >= queue.size()) {
            return
        }
        queue.remove(index)
    }

    override fun toggleShuffle() {
        player?.toggleShuffleModeEnabled()
    }

    override fun cycleRepeat() {
        player?.cycleNextRepeatMode()
    }

    override fun openPlayMode(activity: Activity) {
        NavigationHelper.openPlayMode(activity)
    }

    private val playerStateListener = Consumer<Player> { attachPlayer(it) }

    private val eventListener = object : PlayerEventListener {
        override fun onQueueUpdate(queue: PlayQueue) {
            updateQueue(queue)
        }

        override fun onPlaybackUpdate(
            state: Int,
            repeatMode: Int,
            shuffled: Boolean,
            parameters: PlaybackParameters
        ) {
            stateFlow.update {
                it.copy(
                    playing = state == Player.STATE_PLAYING,
                    shuffled = shuffled,
                    repeat = repeatOf(repeatMode)
                )
            }
        }

        override fun onProgressUpdate(currentProgress: Int, duration: Int, bufferPercent: Int) {
            // The Up next page shows no progress; the card and Play mode handle that.
        }

        override fun onMetadataUpdate(info: StreamInfo, queue: PlayQueue) {
            updateQueue(queue)
        }

        override fun onServiceStopped() {
            player?.removeActivityListener(this)
            player = null
            stateFlow.value = UpNextState()
        }
    }

    private fun attachPlayer(activePlayer: Player?) {
        val old = player
        if (old === activePlayer) {
            refresh(activePlayer)
            return
        }
        old?.removeActivityListener(eventListener)
        player = activePlayer
        if (activePlayer != null) {
            activePlayer.setActivityListener(eventListener)
        }
        refresh(activePlayer)
    }

    private fun refresh(activePlayer: Player?) {
        updateQueue(activePlayer?.playQueue)
        updatePlayback(activePlayer)
    }

    private fun updateQueue(queue: PlayQueue?) {
        val entries = queue?.streams.orEmpty().map { stream ->
            PlayModeQueueItem(
                url = stream.url ?: "",
                title = stream.title ?: "",
                uploader = stream.uploader ?: "",
                thumbnailUrl = ImageStrategy.choosePreferredImage(stream.thumbnails),
                durationSeconds = stream.duration
            )
        }
        stateFlow.update {
            it.copy(
                hasPlayer = queue != null && entries.isNotEmpty(),
                queue = entries,
                index = queue?.index ?: 0
            )
        }
    }

    private fun updatePlayback(activePlayer: Player?) {
        if (activePlayer == null) {
            stateFlow.update { it.copy(playing = false, shuffled = false, repeat = PlayModeRepeat.OFF) }
            return
        }
        stateFlow.update {
            it.copy(
                playing = activePlayer.isPlaying,
                shuffled = activePlayer.playQueue?.isShuffled ?: false,
                repeat = repeatOf(activePlayer.repeatMode)
            )
        }
    }

    private fun repeatOf(repeatMode: Int): PlayModeRepeat = when (repeatMode) {
        ExoPlayer.REPEAT_MODE_ONE -> PlayModeRepeat.ONE
        ExoPlayer.REPEAT_MODE_ALL -> PlayModeRepeat.ALL
        else -> PlayModeRepeat.OFF
    }
}
