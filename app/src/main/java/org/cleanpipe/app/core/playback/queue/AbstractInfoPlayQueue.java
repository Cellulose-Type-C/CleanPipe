package org.cleanpipe.app.core.playback.queue;

import androidx.annotation.Nullable;

import org.cleanpipe.extractor.InfoItem;
import org.cleanpipe.extractor.ListInfo;
import org.cleanpipe.extractor.Page;
import org.cleanpipe.extractor.stream.StreamInfoItem;

import java.util.List;
import java.util.stream.Collectors;

/**
 * A loaded first page of a remote list plus its continuation token.
 *
 * The modern Media3 queue is bounded to the items that were loaded when playback started. The
 * token is retained for sharing/session compatibility and future coroutine-based pagination;
 * this class deliberately owns no network observers or Rx subscriptions.
 *
 * @param <T> the list info type this queue was created from
 */
abstract class AbstractInfoPlayQueue<T extends ListInfo<? extends InfoItem>>
        extends PlayQueue {
    boolean isInitial;
    private boolean isComplete;

    final int serviceId;
    final String baseUrl;
    @Nullable
    Page nextPage;

    protected AbstractInfoPlayQueue(final T info) {
        this(info, 0);
    }

    protected AbstractInfoPlayQueue(final T info, final int index) {
        this(info.getServiceId(), info.getUrl(), info.getNextPage(),
                info.getRelatedItems()
                        .stream()
                        .filter(StreamInfoItem.class::isInstance)
                        .map(StreamInfoItem.class::cast)
                        .collect(Collectors.toList()),
                index, info.getName());
    }

    protected AbstractInfoPlayQueue(final int serviceId,
                                    final String url,
                                    final Page nextPage,
                                    final List<StreamInfoItem> streams,
                                    final int index) {
        this(serviceId, url, nextPage, streams, index, null);
    }

    protected AbstractInfoPlayQueue(final int serviceId,
                                    final String url,
                                    final Page nextPage,
                                    final List<StreamInfoItem> streams,
                                    final int index,
                                    @Nullable final String name) {
        super(index, extractListItems(streams));
        setName(name);

        this.baseUrl = url;
        this.nextPage = nextPage;
        this.serviceId = serviceId;

        this.isInitial = streams.isEmpty();
        this.isComplete = !isInitial && !Page.isValid(nextPage);
    }

    @Override
    public boolean isComplete() {
        return isComplete;
    }

    private static List<PlayQueueItem> extractListItems(final List<StreamInfoItem> infoItems) {
        return infoItems.stream().map(PlayQueueItem::new).collect(Collectors.toList());
    }
}
