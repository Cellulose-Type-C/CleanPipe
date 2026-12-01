package org.cleanpipe.app.core.playback.queue;

import org.cleanpipe.extractor.Page;
import org.cleanpipe.extractor.playlist.PlaylistInfo;
import org.cleanpipe.extractor.stream.StreamInfoItem;

import java.util.List;

/** A remote playlist queue: the loaded page plus its continuation token. */
public final class PlaylistPlayQueue extends AbstractInfoPlayQueue<PlaylistInfo> {

    public PlaylistPlayQueue(final PlaylistInfo info) {
        super(info);
    }

    public PlaylistPlayQueue(final PlaylistInfo info, final int index) {
        super(info, index);
    }

    public PlaylistPlayQueue(final int serviceId,
                             final String url,
                             final Page nextPage,
                             final List<StreamInfoItem> streams,
                             final int index) {
        super(serviceId, url, nextPage, streams, index);
    }

    public PlaylistPlayQueue(final int serviceId,
                             final String url,
                             final Page nextPage,
                             final List<StreamInfoItem> streams,
                             final int index,
                             final String name) {
        super(serviceId, url, nextPage, streams, index, name);
    }
}
