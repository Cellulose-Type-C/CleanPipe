package org.cleanpipe.app.core.playback

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Rational
import androidx.media3.common.Player
import org.cleanpipe.app.MainActivity

/** Native PiP for the shared Media3 video player. There is no second playback engine. */
object PictureInPicture {
    const val ACTION_ENTER_PIP = "org.cleanpipe.app.ENTER_PIP"

    /** Requests PiP, deferring to the main host until the video surface is ready. */
    fun request(context: Context) {
        if (context is MainActivity && canEnterNow() && enter(context)) return
        // The caller may hold only an application or themed context, and may be finishing.
        // Starting the main host with NEW_TASK is safe from any context.
        runCatching {
            context.startActivity(
                Intent(context.applicationContext, MainActivity::class.java)
                    .setAction(ACTION_ENTER_PIP)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }.onFailure {
            // PiP is best-effort: playback must not die because the system refused the request.
        }
    }

    fun canEnterNow(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val state = Media3Playback.state.value
        val ratio = validRatio(state.videoWidth, state.videoHeight)
        return !state.audioMode && ratio != null &&
            (state.playbackState == Player.STATE_READY || state.playbackState == Player.STATE_BUFFERING)
    }

    fun enter(activity: Activity): Boolean {
        if (!canEnterNow()) return false
        if (activity.isFinishing || activity.isDestroyed) return false
        val ratio = validRatio(
            Media3Playback.state.value.videoWidth,
            Media3Playback.state.value.videoHeight
        ) ?: return false
        return runCatching {
            activity.enterPictureInPictureMode(
                PictureInPictureParams.Builder().setAspectRatio(ratio).build()
            )
            true
        }.getOrDefault(false)
    }

    private fun validRatio(width: Int, height: Int): Rational? {
        if (width <= 0 || height <= 0) return null
        val value = width.toFloat() / height
        if (value < 0.4f || value > 2.5f) return null
        return Rational(width, height)
    }
}
