package org.cleanpipe.app.core.playback.queue;

import org.cleanpipe.extractor.Page;
import org.cleanpipe.extractor.channel.tabs.ChannelTabInfo;
import org.cleanpipe.extractor.linkhandler.ListLinkHandler;
import org.cleanpipe.extractor.stream.StreamInfoItem;

import java.util.Collections;
import java.util.List;

/** A channel-tab queue: the loaded page plus the link handler needed for a continuation. */
public final class ChannelTabPlayQueue extends AbstractInfoPlayQueue<ChannelTabInfo> {

    final ListLinkHandler linkHandler;

    public ChannelTabPlayQueue(final int serviceId,
                               final ListLinkHandler linkHandler,
                               final Page nextPage,
                               final List<StreamInfoItem> streams,
                               final int index) {
        super(serviceId, linkHandler.getUrl(), nextPage, streams, index);
        this.linkHandler = linkHandler;
    }

    public ChannelTabPlayQueue(final int serviceId, final ListLinkHandler linkHandler) {
        this(serviceId, linkHandler, null, Collections.emptyList(), 0);
    }
}
