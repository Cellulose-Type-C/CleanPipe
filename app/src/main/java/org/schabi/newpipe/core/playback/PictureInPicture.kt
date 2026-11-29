package org.schabi.newpipe.core.playback

import android.app.Activity
import android.app.PictureInPictureParams
import android.util.Rational

/** Starts Android's native picture-in-picture mode using the shared Media3 session. */
object PictureInPicture {
    fun enter(activity: Activity) {
        val player = org.cleanpipe.videopage.VideoPagePlayback.existingPlayer() ?: return
        org.cleanpipe.videopage.VideoPagePlayback.setAudioOnly(false)
        player.playWhenReady = true
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .build()
        activity.enterPictureInPictureMode(params)
    }
}
