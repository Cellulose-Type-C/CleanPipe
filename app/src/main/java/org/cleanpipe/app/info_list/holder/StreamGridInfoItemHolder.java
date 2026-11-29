package org.cleanpipe.app.info_list.holder;

import android.view.ViewGroup;

import org.cleanpipe.app.R;
import org.cleanpipe.app.info_list.InfoItemBuilder;

public class StreamGridInfoItemHolder extends StreamInfoItemHolder {
    public StreamGridInfoItemHolder(final InfoItemBuilder infoItemBuilder, final ViewGroup parent) {
        super(infoItemBuilder, R.layout.list_stream_grid_item, parent);
    }
}
