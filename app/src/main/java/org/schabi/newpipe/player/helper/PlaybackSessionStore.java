package org.schabi.newpipe.player.helper;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.schabi.newpipe.player.PlayerType;
import org.schabi.newpipe.player.playqueue.PlayQueueItem;

/** Stores the last player item so an interrupted app session can be restored on launch. */
public final class PlaybackSessionStore {
    private static final String PREFERENCES = "playback_session";
    private static final String KEY_ACTIVE = "active";
    private static final String KEY_SERVICE_ID = "service_id";
    private static final String KEY_URL = "url";
    private static final String KEY_TITLE = "title";
    private static final String KEY_PLAYER_TYPE = "player_type";

    private static boolean restoreInProgress;

    private PlaybackSessionStore() { }

    public static void save(@NonNull final Context context,
                            @Nullable final PlayQueueItem item,
                            @NonNull final PlayerType playerType) {
        if (item == null || item.getUrl() == null || item.getUrl().isEmpty()) {
            return;
        }
        preferences(context).edit()
                .putBoolean(KEY_ACTIVE, true)
                .putInt(KEY_SERVICE_ID, item.getServiceId())
                .putString(KEY_URL, item.getUrl())
                .putString(KEY_TITLE, item.getTitle())
                .putString(KEY_PLAYER_TYPE, playerType.name())
                .apply();
    }

    @Nullable
    public static Session load(@NonNull final Context context) {
        final SharedPreferences preferences = preferences(context);
        final String url = preferences.getString(KEY_URL, null);
        if (!preferences.getBoolean(KEY_ACTIVE, false) || url == null || url.isEmpty()) {
            return null;
        }

        final PlayerType playerType;
        try {
            playerType = PlayerType.valueOf(preferences.getString(
                    KEY_PLAYER_TYPE, PlayerType.MAIN.name()));
        } catch (final IllegalArgumentException | NullPointerException ignored) {
            return new Session(preferences.getInt(KEY_SERVICE_ID, -1), url,
                    preferences.getString(KEY_TITLE, ""), PlayerType.MAIN);
        }
        return new Session(preferences.getInt(KEY_SERVICE_ID, -1), url,
                preferences.getString(KEY_TITLE, ""), playerType);
    }

    public static void clear(@NonNull final Context context) {
        preferences(context).edit().clear().apply();
    }

    public static void flush(@NonNull final Context context) {
        final SharedPreferences preferences = preferences(context);
        preferences.edit().putBoolean(KEY_ACTIVE,
                preferences.getBoolean(KEY_ACTIVE, false)).commit();
    }

    public static boolean isCurrent(@NonNull final Context context,
                                    @NonNull final Session session) {
        final Session current = load(context);
        return current != null && current.serviceId == session.serviceId
                && current.url.equals(session.url);
    }

    public static synchronized boolean beginRestore() {
        if (restoreInProgress) {
            return false;
        }
        restoreInProgress = true;
        return true;
    }

    public static synchronized void finishRestore() {
        restoreInProgress = false;
    }

    private static SharedPreferences preferences(final Context context) {
        return context.getApplicationContext().getSharedPreferences(
                PREFERENCES, Context.MODE_PRIVATE);
    }

    public static final class Session {
        public final int serviceId;
        @NonNull
        public final String url;
        @NonNull
        public final String title;
        @NonNull
        public final PlayerType playerType;

        private Session(final int serviceId, @NonNull final String url,
                        @Nullable final String title, @NonNull final PlayerType playerType) {
            this.serviceId = serviceId;
            this.url = url;
            this.title = title == null ? "" : title;
            this.playerType = playerType;
        }
    }
}
