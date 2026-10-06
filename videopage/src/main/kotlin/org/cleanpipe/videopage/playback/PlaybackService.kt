package org.cleanpipe.videopage.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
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
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply {
                setSmallIcon(VideoPage.host.notificationSmallIcon)
            }
        )
        session = MediaSession.Builder(this, PlaybackEngine.obtainPlayer(this))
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

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Swiping the app away keeps music going, but a paused player has no reason to stay.
        if (!isPlaybackOngoing) {
            PlaybackEngine.release()
        }
    }

    override fun onDestroy() {
        session?.release()
        session = null
        PlaybackEngine.release()
        super.onDestroy()
    }
}
