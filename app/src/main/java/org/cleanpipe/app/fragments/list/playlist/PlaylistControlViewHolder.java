package org.cleanpipe.app.fragments.list.playlist;

import org.cleanpipe.app.core.playback.queue.PlayQueue;

/**
 * Interface for {@code R.layout.playlist_control} view holders
 * to give access to the play queue.
 */
public interface PlaylistControlViewHolder {
    PlayQueue getPlayQueue();

    default boolean isLocalPlaylist() {
        return false;
    }
}
