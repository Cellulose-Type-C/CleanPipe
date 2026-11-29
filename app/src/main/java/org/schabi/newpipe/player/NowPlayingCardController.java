package org.schabi.newpipe.player;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.schabi.newpipe.core.playback.Media3Playback;
import org.schabi.newpipe.core.playback.PlaybackStateObserver;

import java.util.Objects;

/** Keeps the docked now-playing bar in step with the shared Media3 audio session. */
public final class NowPlayingCardController {
    private static final long PROGRESS_REFRESH_MS = 500L;

    /** What the bar should display for one main-thread state of the live session. */
    public static final class Snapshot {
        public static final Snapshot HIDDEN = new Snapshot(
                false, "", "", null, null, 0, 0L, 0L);

        public final boolean visible;
        @NonNull
        public final String title;
        @NonNull
        public final String uploader;
        @Nullable
        public final String thumbnailUrl;
        /** Service and URL of the current item, so late metadata cannot change another item. */
        @Nullable
        public final String itemKey;
        /** One of the {@code Player.STATE_*} constants, meaningful only while visible. */
        public final int playbackState;
        public final long positionMs;
        public final long durationMs;

        Snapshot(final boolean visible, @NonNull final String title, @NonNull final String uploader,
                 @Nullable final String thumbnailUrl, @Nullable final String itemKey,
                 final int playbackState, final long positionMs, final long durationMs) {
            this.visible = visible;
            this.title = title;
            this.uploader = uploader;
            this.thumbnailUrl = thumbnailUrl;
            this.itemKey = itemKey;
            this.playbackState = playbackState;
            this.positionMs = positionMs;
            this.durationMs = durationMs;
        }

        @Override
        public boolean equals(final Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Snapshot)) {
                return false;
            }
            final Snapshot that = (Snapshot) other;
            return visible == that.visible
                    && playbackState == that.playbackState
                    && positionMs == that.positionMs
                    && durationMs == that.durationMs
                    && title.equals(that.title)
                    && uploader.equals(that.uploader)
                    && Objects.equals(thumbnailUrl, that.thumbnailUrl)
                    && Objects.equals(itemKey, that.itemKey);
        }

        @Override
        public int hashCode() {
            return Objects.hash(visible, title, uploader, thumbnailUrl, itemKey, playbackState,
                    positionMs, durationMs);
        }
    }

    /** Told on the main thread whenever the live session or displayed progress changes. */
    public interface Listener {
        void onSnapshotChanged(@NonNull Snapshot snapshot);
    }

    @NonNull
    private final Listener listener;
    @NonNull
    private final PlaybackStateObserver observer;
    @NonNull
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean started;
    @NonNull
    private Snapshot lastSnapshot = Snapshot.HIDDEN;

    private final Runnable progressRefresh = new Runnable() {
        @Override
        public void run() {
            if (!started) {
                return;
            }
            refresh();
            handler.postDelayed(this, PROGRESS_REFRESH_MS);
        }
    };

    public NowPlayingCardController(@NonNull final Listener listener) {
        this.listener = listener;
        this.observer = new PlaybackStateObserver(this::onPlaybackState);
    }

    /** Starts observing, or refreshes an observation that is already running. */
    @MainThread
    public void start() {
        if (started) {
            refresh();
            return;
        }
        started = true;
        observer.start();
        handler.removeCallbacks(progressRefresh);
        handler.postDelayed(progressRefresh, PROGRESS_REFRESH_MS);
    }

    /** Stops observing and reports the bar as hidden. */
    @MainThread
    public void stop() {
        started = false;
        handler.removeCallbacks(progressRefresh);
        observer.stop();
        publish(Snapshot.HIDDEN);
    }

    /** Reconciles with the live session, for example after a player-started broadcast. */
    @MainThread
    public void refresh() {
        if (started) {
            onPlaybackState(Media3Playback.INSTANCE.getState().getValue());
        }
    }

    private void onPlaybackState(@NonNull final Media3Playback.State state) {
        if (!started || !state.getAudioMode() || state.getItems().isEmpty()) {
            publish(Snapshot.HIDDEN);
            return;
        }
        final int index = state.getIndex();
        if (index < 0 || index >= state.getItems().size()) {
            publish(Snapshot.HIDDEN);
            return;
        }
        final Media3Playback.QueueItem item = state.getItems().get(index);
        publish(new Snapshot(
                true,
                item.getTitle(),
                item.getUploader(),
                item.getThumbnailUrl(),
                item.getServiceId() + ":" + item.getUrl(),
                legacyStateOf(state),
                Math.max(0L, Media3Playback.INSTANCE.currentPosition()),
                Math.max(0L, Media3Playback.INSTANCE.currentDuration())));
    }

    private static int legacyStateOf(@NonNull final Media3Playback.State state) {
        if (state.getStarting()
                || state.getPlaybackState() == androidx.media3.common.Player.STATE_BUFFERING) {
            return Player.STATE_BUFFERING;
        }
        if (state.getPlaybackState() == androidx.media3.common.Player.STATE_ENDED) {
            return Player.STATE_COMPLETED;
        }
        return state.getPlaying() ? Player.STATE_PLAYING : Player.STATE_PAUSED;
    }

    private void publish(@NonNull final Snapshot newSnapshot) {
        if (newSnapshot.equals(lastSnapshot)) {
            return;
        }
        lastSnapshot = newSnapshot;
        listener.onSnapshotChanged(newSnapshot);
    }
}
