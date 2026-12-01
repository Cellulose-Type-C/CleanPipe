package org.cleanpipe.app.playmode;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.preference.PreferenceManager;

import org.cleanpipe.app.R;
import org.cleanpipe.app.util.ListHelper;


/** Playback preferences still shared by video playback and link routing. */
public final class PlayerHelper {
    private PlayerHelper() {
    }

    public static boolean isAutoplayAllowedByUser(@NonNull final Context context) {
        final SharedPreferences preferences =
                PreferenceManager.getDefaultSharedPreferences(context);
        final String type = preferences.getString(context.getString(R.string.autoplay_key), "");
        if (context.getString(R.string.autoplay_never_key).equals(type)) {
            return false;
        }
        return !context.getString(R.string.autoplay_wifi_key).equals(type)
                || !ListHelper.isMeteredNetwork(context);
    }

    public static void resetFormat() {
        // Kept as a no-op while ContentSettingsFragment migrates to typed playback preferences.
    }
}
