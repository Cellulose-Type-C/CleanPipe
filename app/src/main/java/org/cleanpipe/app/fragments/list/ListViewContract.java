package org.cleanpipe.app.fragments.list;

import org.cleanpipe.app.fragments.ViewContract;

public interface ListViewContract<I, N> extends ViewContract<I> {
    void showListFooter(boolean show);

    void handleNextItems(N result);
}
