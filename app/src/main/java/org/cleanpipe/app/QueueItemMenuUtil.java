package org.cleanpipe.app;

import static org.cleanpipe.app.util.external_communication.ShareUtils.shareText;

import android.content.Context;
import android.view.View;

import androidx.fragment.app.FragmentManager;

import org.cleanpipe.app.database.stream.model.StreamEntity;
import org.cleanpipe.app.download.DownloadDialogLauncher;
import org.cleanpipe.app.local.dialog.PlaylistDialog;
import org.cleanpipe.app.core.playback.queue.PlayQueue;
import org.cleanpipe.app.core.playback.queue.PlayQueueItem;
import org.cleanpipe.app.settings.SettingsDialogs;
import org.cleanpipe.app.util.NavigationHelper;
import org.cleanpipe.app.util.SparseItemUtil;
import org.cleanpipe.ui.components.InfoboxDoodle;

import java.util.ArrayList;
import java.util.List;

public final class QueueItemMenuUtil {
    private QueueItemMenuUtil() {
    }

    public static void openPopupMenu(final PlayQueue playQueue,
                                     final PlayQueueItem item,
                                     final View view,
                                     final boolean hideDetails,
                                     final FragmentManager fragmentManager,
                                     final Context context) {
        final List<String> labels = new ArrayList<>();
        final List<Runnable> actions = new ArrayList<>();

        labels.add(context.getString(R.string.play_queue_remove));
        actions.add(() -> playQueue.remove(playQueue.indexOf(item)));

        if (!hideDetails) {
            labels.add(context.getString(R.string.play_queue_stream_detail));
            actions.add(() -> NavigationHelper.openVideoDetail(context, item.getServiceId(),
                    item.getUrl(), item.getTitle(), null, false));
        }

        labels.add(context.getString(R.string.add_to_playlist));
        actions.add(() -> PlaylistDialog.createCorrespondingDialog(
                context,
                List.of(new StreamEntity(item)),
                dialog -> dialog.show(fragmentManager, "QueueItemMenuUtil@append_playlist")
        ));

        labels.add(context.getString(R.string.show_channel_details));
        actions.add(() -> SparseItemUtil.fetchUploaderUrlIfSparse(context, item.getServiceId(),
                item.getUrl(), item.getUploaderUrl(),
                uploaderUrl -> NavigationHelper.openChannelFragmentUsingIntent(
                        context, item.getServiceId(), uploaderUrl, item.getUploader()
                )));

        labels.add(context.getString(R.string.share));
        actions.add(() -> shareText(context, item.getTitle(), item.getUrl(),
                item.getThumbnails()));

        labels.add(context.getString(R.string.download));
        actions.add(() -> DownloadDialogLauncher.show(fragmentManager, item.getServiceId(),
                item.getUrl()));

        SettingsDialogs.createSingleChoiceBox(
                context,
                item.getTitle(),
                item.getUploader(),
                labels,
                -1,
                InfoboxDoodle.PLAYBACK,
                true,
                index -> actions.get(index).run()
        );
    }
}
