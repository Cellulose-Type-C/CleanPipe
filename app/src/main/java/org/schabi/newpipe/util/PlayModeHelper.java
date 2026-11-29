package org.schabi.newpipe.util;

import android.content.Context;

import androidx.annotation.NonNull;

import org.cleanpipe.videopage.VideoRequest;
import org.schabi.newpipe.core.playback.Media3Playback;
import org.schabi.newpipe.player.Player;
import org.schabi.newpipe.player.PlayerService;
import org.schabi.newpipe.player.helper.PlayModeSessionStore;
import org.schabi.newpipe.player.playqueue.PlayQueue;
import org.schabi.newpipe.player.playqueue.PlayQueueItem;
import org.schabi.newpipe.util.image.ImageStrategy;

import java.util.ArrayList;
import java.util.List;

/** Shared actions for the active or saved Play Mode session. */
public final class PlayModeHelper {
    private PlayModeHelper() { }

    /**
     * Starts {@code queue} on the shared Media3 engine, which Play Mode renders.
     *
     * @param context        Android context
     * @param queue          the queue to start
     * @param resumePlayback whether to resume each item's saved position
     */
    public static void play(@NonNull final Context context,
                            @NonNull final PlayQueue queue,
                            final boolean resumePlayback) {
        final List<VideoRequest> requests = toRequests(queue);
        if (requests.isEmpty()) {
            return;
        }
        final int index = Math.max(0, Math.min(queue.getIndex(), requests.size() - 1));
        final long position;
        if (!resumePlayback) {
            position = 0;
        } else {
            final PlayQueueItem item = queue.getItem(index);
            position = item == null ? 0 : Math.max(0, item.getRecoveryPosition());
        }
        Media3Playback.INSTANCE.playQueue(
                context.getApplicationContext(), requests, index, position, true, queue.getName());
    }

    public static boolean enqueue(@NonNull final Context context,
                                   @NonNull final PlayQueue additions) {
        return enqueue(context, additions, false);
    }

    /**
     * Enqueues after the current item when the shared audio queue is active.
     *
     * @param context   Android context
     * @param additions the queue containing the streams to insert
     * @return whether an active or saved audio queue accepted the streams
     */
    public static boolean enqueueNext(@NonNull final Context context,
                                       @NonNull final PlayQueue additions) {
        return enqueue(context, additions, true);
    }

    private static boolean enqueue(@NonNull final Context context,
                                   @NonNull final PlayQueue additions,
                                   final boolean next) {
        if (Media3Playback.INSTANCE.isAudioActive()) {
            return Media3Playback.INSTANCE.enqueue(toRequests(additions), next);
        }

        final PlayerService service = PlayerService.getRunningInstance();
        final Player running = service == null ? null : service.getPlayer();
        final Player audio = running != null && running.audioPlayerSelected() ? running : null;
        final PlayQueue active = audio == null ? null : audio.getPlayQueue();
        final PlayQueue queue = active == null ? PlayModeSessionStore.load(context) : active;
        if (queue == null || queue.isDisposed() || queue.isEmpty() || additions.isEmpty()) {
            return false;
        }
        queue.append(additions.getStreams());
        if (audio != null && active == queue) {
            audio.savePlayModeSession();
        } else {
            PlayModeSessionStore.save(context, queue, PlayQueueItem.RECOVERY_UNSET);
        }
        return true;
    }

    private static List<VideoRequest> toRequests(@NonNull final PlayQueue queue) {
        final List<PlayQueueItem> items = queue.getStreams();
        final List<VideoRequest> requests = new ArrayList<>(items.size());
        for (final PlayQueueItem item : items) {
            requests.add(new VideoRequest(
                    item.getServiceId(),
                    item.getUrl(),
                    item.getTitle(),
                    item.getUploader(),
                    item.getUploaderUrl(),
                    null,
                    ImageStrategy.INSTANCE.choosePreferredImage(item.getThumbnails()),
                    item.getDuration(),
                    -1));
        }
        return requests;
    }
}
