package org.cleanpipe.videopage.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import org.cleanpipe.videopage.VideoPage

/**
 * Exposes [PlaybackEngine]'s player as a media session. Media3 turns that into the media
 * notification, lock-screen controls and a foreground service while something plays.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        PlaybackEngine.onServiceCreated(this)
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply {
                setSmallIcon(VideoPage.host.notificationSmallIcon)
            }
        )
        val player = object : ForwardingPlayer(PlaybackEngine.obtainPlayer(this)) {
            // The engine keeps one player item at a time, so the queue moves itself.
            override fun getAvailableCommands(): Player.Commands {
                if (!PlaybackEngine.hasSharedQueue) return super.getAvailableCommands()
                return super.getAvailableCommands().buildUpon()
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .build()
            }

            override fun isCommandAvailable(command: Int): Boolean {
                if (!PlaybackEngine.hasSharedQueue) return super.isCommandAvailable(command)
                return when (command) {
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> true
                    else -> super.isCommandAvailable(command)
                }
            }

            override fun seekToPreviousMediaItem() = PlaybackEngine.skipToPrevious()

            override fun seekToPrevious() = PlaybackEngine.skipToPrevious()

            override fun seekToNextMediaItem() = PlaybackEngine.skipToNext()

            override fun seekToNext() = PlaybackEngine.skipToNext()

            override fun getRepeatMode(): Int = PlaybackEngine.repeatMode

            override fun setRepeatMode(repeatMode: Int) = PlaybackEngine.setRepeatMode(repeatMode)

            override fun getShuffleModeEnabled(): Boolean = PlaybackEngine.shuffled

            override fun setShuffleModeEnabled(shuffleModeEnabled: Boolean) =
                PlaybackEngine.setShuffleEnabled(shuffleModeEnabled)
        }
        session = MediaSession.Builder(this, player)
            .setSessionActivity(
                PendingIntent.getActivity(
                    this,
                    0,
                    VideoPage.host.mainScreenIntent(this)
                        .setAction(VideoPage.ACTION_SHOW_PAGE)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        PlaybackEngine.onServiceCreated(this)
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Swiping the app away keeps music going, but a paused player has no reason to stay.
        if (!isPlaybackOngoing) {
            PlaybackEngine.release()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        session?.release()
        session = null
        PlaybackEngine.onServiceDestroyed(this)
        super.onDestroy()
    }
}
