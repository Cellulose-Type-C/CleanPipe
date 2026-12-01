package org.cleanpipe.app.info_list.dialog;

import static org.cleanpipe.app.core.navigation.AppNavigatorKt.appNavigator;
import static org.cleanpipe.app.util.SparseItemUtil.fetchItemInfoIfSparse;
import static org.cleanpipe.app.util.SparseItemUtil.fetchUploaderUrlIfSparse;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;

import org.cleanpipe.app.R;
import org.cleanpipe.app.database.stream.model.StreamEntity;
import org.cleanpipe.app.download.DownloadDialogLauncher;
import org.cleanpipe.app.download.DownloadSheet;
import org.cleanpipe.app.error.ErrorInfo;
import org.cleanpipe.app.error.ErrorUtil;
import org.cleanpipe.app.error.UserAction;
import org.cleanpipe.app.local.dialog.PlaylistAppendDialog;
import org.cleanpipe.app.local.dialog.PlaylistDialog;
import org.cleanpipe.app.local.history.HistoryRecordManager;
import org.cleanpipe.app.util.NavigationHelper;
import org.cleanpipe.app.util.external_communication.KoreUtils;
import org.cleanpipe.app.util.external_communication.ShareUtils;

import java.util.List;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;

/**
 * <p>
 *     This enum provides entries that are accepted
 *     by the {@link InfoItemDialog.Builder}.
 * </p>
 * <p>
 *     These entries contain a String {@link #resource} which is displayed in the dialog and
 *     a default {@link #action} that is executed
 *     when the entry is selected (via <code>onClick()</code>).
 *     <br/>
 *     They action can be overridden by using the Builder's
 *     {@link InfoItemDialog.Builder#setAction(
 *     StreamDialogDefaultEntry, StreamDialogEntry.StreamDialogEntryAction)}
 *     method.
 * </p>
 */
public enum StreamDialogDefaultEntry {
    SHOW_CHANNEL_DETAILS(R.string.show_channel_details, (fragment, item) ->
            fetchUploaderUrlIfSparse(fragment.requireContext(), item.getServiceId(), item.getUrl(),
                    item.getUploaderUrl(), url -> appNavigator(fragment.requireActivity())
                    .openChannel(
                    fragment.requireActivity(), item.getServiceId(), url, item.getUploaderName()))
    ),

    /**
     * Enqueues the stream automatically to the current PlayerType.
     */
    ENQUEUE(R.string.enqueue_stream, (fragment, item) -> {
            final Context ctx = fragment.requireContext().getApplicationContext();
            fetchItemInfoIfSparse(ctx, item, singlePlayQueue ->
                NavigationHelper.enqueueOnPlayer(ctx, singlePlayQueue));
    }),

    /**
     * Enqueues the stream automatically to the current PlayerType
     * after the currently playing stream.
     */
    ENQUEUE_NEXT(R.string.enqueue_next_stream, (fragment, item) -> {
            final Context ctx = fragment.requireContext().getApplicationContext();
            fetchItemInfoIfSparse(ctx, item, singlePlayQueue ->
                NavigationHelper.enqueueNextOnPlayer(ctx, singlePlayQueue));
    }),

    START_HERE_ON_BACKGROUND(R.string.start_here_in_play_mode, (fragment, item) -> {
            final Context ctx = fragment.requireContext().getApplicationContext();
            fetchItemInfoIfSparse(ctx, item, singlePlayQueue ->
                NavigationHelper.playInPlayMode(ctx, singlePlayQueue, true));
    }),

    START_HERE_ON_POPUP(R.string.start_here_on_popup, (fragment, item) -> {
            final Context ctx = fragment.requireContext().getApplicationContext();
            final Context hostCtx = fragment.getActivity() != null ? fragment.getActivity() : ctx;
            fetchItemInfoIfSparse(ctx, item, singlePlayQueue ->
                NavigationHelper.playOnPopupPlayer(hostCtx, singlePlayQueue, true));
    }),

    SET_AS_PLAYLIST_THUMBNAIL(R.string.set_as_playlist_thumbnail, (fragment, item) -> {
        throw new UnsupportedOperationException("This needs to be implemented manually "
                + "by using InfoItemDialog.Builder.setAction()");
    }),

    DELETE(R.string.delete, (fragment, item) -> {
        throw new UnsupportedOperationException("This needs to be implemented manually "
                + "by using InfoItemDialog.Builder.setAction()");
    }),

    /**
     * Opens a {@link PlaylistDialog} to either append the stream to a playlist
     * or create a new playlist if there are no local playlists.
     */
    APPEND_PLAYLIST(R.string.add_to_playlist, (fragment, item) ->
        PlaylistDialog.createCorrespondingDialog(
                fragment.getContext(),
                List.of(new StreamEntity(item)),
                dialog -> {
                    if (!fragment.isAdded()
                            || fragment.getParentFragmentManager().isStateSaved()) {
                        return;
                    }
                    dialog.show(
                            fragment.getParentFragmentManager(),
                            "StreamDialogEntry@"
                                    + (dialog instanceof PlaylistAppendDialog ? "append" : "create")
                                    + "_playlist"
                    );
                }
        )
    ),

    PLAY_WITH_KODI(R.string.play_with_kodi_title, (fragment, item) ->
            KoreUtils.playWithKore(fragment.requireContext(), Uri.parse(item.getUrl()))),

    SHARE(R.string.share, (fragment, item) ->
            ShareUtils.shareText(fragment.requireContext(), item.getName(), item.getUrl(),
                    item.getThumbnails())),

    /**
     * Opens the CleanPipe {@link DownloadSheet}, which loads its own download formats.
     */
    DOWNLOAD(R.string.download, (fragment, item) ->
            DownloadDialogLauncher.show(fragment, item.getServiceId(), item.getUrl())),

    OPEN_IN_BROWSER(R.string.open_in_browser, (fragment, item) ->
            ShareUtils.openUrlInBrowser(fragment.requireContext(), item.getUrl())),


    MARK_AS_WATCHED(R.string.mark_as_watched, (fragment, item) ->
        new HistoryRecordManager(fragment.getContext())
                .markAsWatched(item)
                .observeOn(AndroidSchedulers.mainThread())
                .doOnError(error -> {
                    if (!fragment.isAdded()) {
                        return;
                    }
                    ErrorUtil.showSnackbar(
                            fragment.requireContext(),
                            new ErrorInfo(
                                    error,
                                    UserAction.OPEN_INFO_ITEM_DIALOG,
                                    "Got an error when trying to mark as watched"
                            )
                    );
                })
                .onErrorComplete()
                .subscribe()
    );


    @StringRes
    public final int resource;
    @NonNull
    public final StreamDialogEntry.StreamDialogEntryAction action;

    StreamDialogDefaultEntry(@StringRes final int resource,
                             @NonNull final StreamDialogEntry.StreamDialogEntryAction action) {
        this.resource = resource;
        this.action = action;
    }

    @NonNull
    public StreamDialogEntry toStreamDialogEntry() {
        return new StreamDialogEntry(resource, action);
    }

}
