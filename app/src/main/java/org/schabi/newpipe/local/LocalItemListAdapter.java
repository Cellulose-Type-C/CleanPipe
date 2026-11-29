package org.schabi.newpipe.local;

import android.content.Context;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import org.schabi.newpipe.database.LocalItem;
import org.schabi.newpipe.local.history.HistoryRecordManager;
import org.schabi.newpipe.local.holder.LocalPlaylistItemHolder;
import org.schabi.newpipe.util.Localization;
import org.schabi.newpipe.util.OnClickGesture;

import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;

/** Displays local playlists in the playlist-append dialog. */
public final class LocalItemListAdapter extends RecyclerView.Adapter<LocalPlaylistItemHolder> {
    private final LocalItemBuilder localItemBuilder;
    private final ArrayList<LocalItem> localItems = new ArrayList<>();
    private final HistoryRecordManager recordManager;
    private final DateTimeFormatter dateTimeFormatter;

    public LocalItemListAdapter(final Context context) {
        recordManager = new HistoryRecordManager(context);
        localItemBuilder = new LocalItemBuilder(context);
        dateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
                .withLocale(Localization.getPreferredLocale(context));
    }

    public void setSelectedListener(final OnClickGesture<LocalItem> listener) {
        localItemBuilder.setOnItemSelectedListener(listener);
    }

    public void unsetSelectedListener() {
        localItemBuilder.setOnItemSelectedListener(null);
    }

    public void addItems(@Nullable final List<? extends LocalItem> data) {
        if (data == null || data.isEmpty()) {
            return;
        }
        final int offsetStart = localItems.size();
        localItems.addAll(data);
        notifyItemRangeInserted(offsetStart, data.size());
    }

    public void clearStreamItemList() {
        final int count = localItems.size();
        if (count == 0) {
            return;
        }
        localItems.clear();
        notifyItemRangeRemoved(0, count);
    }

    @Override
    public int getItemCount() {
        return localItems.size();
    }

    @NonNull
    @Override
    public LocalPlaylistItemHolder onCreateViewHolder(@NonNull final ViewGroup parent,
                                                       final int viewType) {
        return new LocalPlaylistItemHolder(localItemBuilder, parent);
    }

    @Override
    public void onBindViewHolder(@NonNull final LocalPlaylistItemHolder holder,
                                 final int position) {
        holder.updateFromItem(localItems.get(position), recordManager, dateTimeFormatter);
    }
}
