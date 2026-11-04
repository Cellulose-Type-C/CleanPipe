package org.schabi.newpipe.player;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.player.playqueue.PlayQueue;
import org.schabi.newpipe.player.playqueue.PlayQueueItem;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Keeps the in-app now-playing card in step with the live audio session.
 *
 * <p>It observes the running service and its current player without binding to the service or
 * starting a player, and publishes immutable snapshots on the main thread. The host adds its own
 * placement conditions, such as the legacy player covering the bottom of the screen, before
 * showing the card; the card floats above the watch page as well.</p>
 */
public final class NowPlayingCardController {
    /** What the card should display for one main-thread state of the live session. */
    public static final class Snapshot {
        /** The card is hidden while there is no live audio item to return to. */
        public static final Snapshot HIDDEN = new Snapshot(false, "", null, 0);

        public final boolean visible;
        /** The current item's title, or an empty string while it is still unknown. */
        @NonNull
        public final String title;
        /** Service and URL of the current item, so late metadata cannot change another item. */
        @Nullable
        public final String itemKey;
        /** One of the {@code Player.STATE_*} constants, meaningful only while visible. */
        public final int playbackState;

        Snapshot(final boolean visible, @NonNull final String title,
                 @Nullable final String itemKey, final int playbackState) {
            this.visible = visible;
            this.title = title;
            this.itemKey = itemKey;
            this.playbackState = playbackState;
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
                    && title.equals(that.title)
                    && Objects.equals(itemKey, that.itemKey);
        }

        @Override
        public int hashCode() {
            return Objects.hash(visible, title, itemKey, playbackState);
        }
    }

    /** Told on the main thread whenever the live session or the item it plays changes. */
    public interface Listener {
        /**
         * Shows or updates the card from a new snapshot.
         *
         * @param snapshot the current state
         */
        void onSnapshotChanged(@NonNull Snapshot snapshot);
    }

    @NonNull
    private final Listener listener;
    @NonNull
    private final Consumer<Player> servicePlayerListener = this::onServicePlayerChanged;
    @NonNull
    private final Runnable playerStateListener = this::refresh;

    @Nullable
    private PlayerService service;
    @Nullable
    private Player player;
    private boolean started;
    @NonNull
    private Snapshot lastSnapshot = Snapshot.HIDDEN;

    public NowPlayingCardController(@NonNull final Listener listener) {
        this.listener = listener;
    }

    /** Starts observing, or refreshes an observation that is already running. */
    @MainThread
    public void start() {
        started = true;
        refresh();
    }

    /** Stops observing and reports the card as hidden. */
    @MainThread
    public void stop() {
        started = false;
        detachPlayer();
        detachService();
        publish(Snapshot.HIDDEN);
    }

    /** Reconciles with the live service, for example after a player-started broadcast. */
    @MainThread
    public void refresh() {
        if (!started) {
            return;
        }
        final PlayerService runningService = PlayerService.getRunningInstance();
        if (runningService == null) {
            detachPlayer();
            detachService();
            publish(Snapshot.HIDDEN);
            return;
        }
        if (runningService != service) {
            detachPlayer();
            detachService();
            attachService(runningService);
        } else {
            final Player runningPlayer = runningService.getPlayer();
            if (runningPlayer != player) {
                detachPlayer();
                if (runningPlayer != null) {
                    attachPlayer(runningPlayer);
                }
            }
        }
        publish(snapshot());
    }

    private void attachService(@NonNull final PlayerService newService) {
        service = newService;
        // Reports the current player immediately, so no state can slip between read and listener.
        newService.addPlayerListener(servicePlayerListener);
    }

    private void detachService() {
        if (service != null) {
            service.removePlayerListener(servicePlayerListener);
            service = null;
        }
    }

    private void onServicePlayerChanged(@Nullable final Player newPlayer) {
        if (!started) {
            return;
        }
        if (newPlayer == null) {
            detachPlayer();
            if (PlayerService.getRunningInstance() != service) {
                // The service is being destroyed, so do not keep a reference to it.
                detachService();
            }
            publish(Snapshot.HIDDEN);
            return;
        }
        if (newPlayer != player) {
            detachPlayer();
            attachPlayer(newPlayer);
        }
        publish(snapshot());
    }

    private void attachPlayer(@NonNull final Player newPlayer) {
        player = newPlayer;
        newPlayer.addStateListener(playerStateListener);
    }

    private void detachPlayer() {
        if (player != null) {
            player.removeStateListener(playerStateListener);
            player = null;
        }
    }

    @NonNull
    private Snapshot snapshot() {
        if (!started || player == null || player.getPlayerType() != PlayerType.AUDIO) {
            return Snapshot.HIDDEN;
        }
        final PlayQueue queue = player.getPlayQueue();
        final PlayQueueItem item = queue == null ? null : queue.getItem();
        if (item == null) {
            return Snapshot.HIDDEN;
        }
        return new Snapshot(true, titleOf(item), item.getServiceId() + ":" + item.getUrl(),
                player.getCurrentState());
    }

    /**
     * Prefers the queue title and only trusts richer metadata which describes this same item.
     *
     * @param item the current queue item
     * @return the item title, or an empty string while no title is known
     */
    @NonNull
    private String titleOf(@NonNull final PlayQueueItem item) {
        final String queueTitle = item.getTitle();
        if (!queueTitle.trim().isEmpty()) {
            return queueTitle;
        }
        if (player == null) {
            return "";
        }
        final Optional<StreamInfo> maybeInfo = player.getCurrentStreamInfo();
        if (maybeInfo.isPresent()) {
            final StreamInfo info = maybeInfo.get();
            final String name = info.getName();
            if (info.getServiceId() == item.getServiceId()
                    && item.getUrl().equals(info.getUrl())
                    && name != null && !name.trim().isEmpty()) {
                return name;
            }
        }
        return "";
    }

    private void publish(@NonNull final Snapshot newSnapshot) {
        if (newSnapshot.equals(lastSnapshot)) {
            return;
        }
        lastSnapshot = newSnapshot;
        listener.onSnapshotChanged(newSnapshot);
    }
}
