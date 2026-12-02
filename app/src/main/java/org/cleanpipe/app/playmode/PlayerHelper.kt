package org.cleanpipe.app.playmode

import android.content.Context
import androidx.preference.PreferenceManager
import org.cleanpipe.app.R
import org.cleanpipe.app.util.ListHelper

/** Playback preferences still shared by video playback and link routing. */
object PlayerHelper {
    @JvmStatic
    fun isAutoplayAllowedByUser(context: Context): Boolean {
        val preferences = PreferenceManager.getDefaultSharedPreferences(context)
        val type = preferences.getString(context.getString(R.string.autoplay_key), "")
        if (context.getString(R.string.autoplay_never_key) == type) {
            return false
        }
        return context.getString(R.string.autoplay_wifi_key) != type ||
            !ListHelper.isMeteredNetwork(context)
    }

    @JvmStatic
    fun resetFormat() {
        // Kept as a no-op while ContentSettingsFragment migrates to typed playback preferences.
    }
}
