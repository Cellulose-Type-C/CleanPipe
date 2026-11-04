package org.schabi.newpipe.util;

import android.content.Context;

import androidx.annotation.NonNull;

import org.schabi.newpipe.player.Player;
import org.schabi.newpipe.player.PlayerService;
import org.schabi.newpipe.player.helper.PlayModeSessionStore;
import org.schabi.newpipe.player.playqueue.PlayQueue;
import org.schabi.newpipe.player.playqueue.PlayQueueItem;

/** Shared actions for the active or saved Play Mode session. */
public final class PlayModeHelper {
    private PlayModeHelper() { }

    public static boolean enqueue(@NonNull final Context context,
                                  @NonNull final PlayQueue additions) {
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
}
