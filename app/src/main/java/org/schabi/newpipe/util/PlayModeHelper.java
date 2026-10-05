package org.schabi.newpipe.util;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.preference.PreferenceManager;

import org.schabi.newpipe.R;

/** Centralized Play Mode state and preference access. */
public final class PlayModeHelper {
    private PlayModeHelper() { }

    public static boolean isLibraryOnly(@NonNull final Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(context.getString(R.string.play_mode_library_only_key), false);
    }

    public static void setLibraryOnly(@NonNull final Context context, final boolean enabled) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putBoolean(context.getString(R.string.play_mode_library_only_key), enabled)
                .apply();
    }
}
