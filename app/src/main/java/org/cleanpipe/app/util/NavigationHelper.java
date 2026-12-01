package org.cleanpipe.app.util;

import static org.cleanpipe.app.util.ListHelper.getUrlAndNonTorrentStreams;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.jakewharton.processphoenix.ProcessPhoenix;

import org.cleanpipe.shared.extensions.ContextKt;
import org.cleanpipe.shared.navigation.Destination;

import org.cleanpipe.app.MainActivity;
import org.cleanpipe.app.NewPipeDatabase;
import org.cleanpipe.app.R;
import org.cleanpipe.app.RouterActivity;
import org.cleanpipe.app.download.DownloadActivity;
import org.cleanpipe.app.settings.SettingsDialogs;
import org.cleanpipe.extractor.NewPipe;
import org.cleanpipe.extractor.StreamingService;
import org.cleanpipe.extractor.exceptions.ExtractionException;
import org.cleanpipe.extractor.stream.AudioStream;
import org.cleanpipe.extractor.stream.DeliveryMethod;
import org.cleanpipe.ui.components.InfoboxDoodle;
import org.cleanpipe.extractor.stream.Stream;
import org.cleanpipe.extractor.stream.StreamInfo;
import org.cleanpipe.extractor.stream.VideoStream;

import org.cleanpipe.app.playmode.PlayModeActivity;
import org.cleanpipe.app.core.playback.Media3Playback;
import org.cleanpipe.app.core.playback.queue.PlayQueue;
import org.cleanpipe.app.settings.SettingsActivity;
import org.cleanpipe.app.util.external_communication.ShareUtils;

import java.util.List;

public final class NavigationHelper {
    /** Back stack name of Home, the root every other tab sits on. */
    public static final String MAIN_FRAGMENT_TAG = "main_fragment_tag";
    public static final String SEARCH_FRAGMENT_TAG = "search_fragment_tag";
    /** Back stack names of the other bottom navigation tabs. */
    public static final String EXPLORE_TAB_TAG = "explore_tab";
    public static final String SUBSCRIPTIONS_TAB_TAG = "subscriptions_tab";
    public static final String PLAY_MODE_TAB_TAG = "play_mode_tab";
    public static final String LIBRARY_TAB_TAG = "library_tab";

    private static final String TAG = NavigationHelper.class.getSimpleName();

    private NavigationHelper() {
    }

    /*//////////////////////////////////////////////////////////////////////////
    // Playback actions used by playlist/share compatibility entry points
    //////////////////////////////////////////////////////////////////////////*/

    public static void playOnMainPlayer(final Context context,
                                        @NonNull final PlayQueue queue,
                                        final boolean switchingPlayers) {
        final java.util.List<org.cleanpipe.videopage.VideoRequest> requests =
                org.cleanpipe.app.util.PlayModeHelper.toRequests(queue);
        if (!requests.isEmpty()) {
            org.cleanpipe.videopage.VideoPage.INSTANCE.openQueue(context, requests,
                    Math.max(0, Math.min(queue.getIndex(), requests.size() - 1)));
        }
    }

    public static void playOnPopupPlayer(final Context context,
                                         @NonNull final PlayQueue queue,
                                         final boolean resumePlayback) {
        final java.util.List<org.cleanpipe.videopage.VideoRequest> requests =
                org.cleanpipe.app.util.PlayModeHelper.toRequests(queue);
        if (!requests.isEmpty()) {
            org.cleanpipe.videopage.VideoPopup.INSTANCE.openQueue(
                    context,
                    requests,
                    Math.max(0, Math.min(queue.getIndex(), requests.size() - 1))
            );
        }
    }

    public static void playOnBackgroundPlayer(final Context context,
                                              @NonNull final PlayQueue queue,
                                              final boolean resumePlayback) {
        PlayModeHelper.play(queue, context, resumePlayback, true);
    }

    public static void playInPlayMode(final Context context,
                                      @NonNull final PlayQueue queue,
                                      final boolean resumePlayback) {
        PlayModeHelper.play(queue, context, resumePlayback, true);
        context.startActivity(getPlayModeActivityIntent(context));
    }

    public static void enqueueOnPlayer(final Context context,
                                       @NonNull final PlayQueue queue) {
        if (queue.isEmpty()) {
            return;
        }
        if (Media3Playback.INSTANCE.isAudioActive()) {
            PlayModeHelper.enqueueInPlayMode(queue, context);
        } else {
            org.cleanpipe.app.util.PlayModeHelper.toRequests(queue).forEach(request ->
                    org.cleanpipe.videopage.VideoPage.INSTANCE.enqueue(context, request));
        }
        Toast.makeText(context, R.string.enqueued, Toast.LENGTH_SHORT).show();
    }

    public static void enqueueNextOnPlayer(final Context context,
                                           @NonNull final PlayQueue queue) {
        PlayModeHelper.enqueueNext(queue, context);
        Toast.makeText(context, R.string.enqueued_next, Toast.LENGTH_SHORT).show();
    }

    /*//////////////////////////////////////////////////////////////////////////
    // External Players
    //////////////////////////////////////////////////////////////////////////*/

    public static void playOnExternalAudioPlayer(@NonNull final Context context,
                                                 @NonNull final StreamInfo info) {
        final List<AudioStream> audioStreams = info.getAudioStreams();
        if (audioStreams == null || audioStreams.isEmpty()) {
            Toast.makeText(context, R.string.audio_streams_empty, Toast.LENGTH_SHORT).show();
            return;
        }

        final List<AudioStream> audioStreamsForExternalPlayers =
                getUrlAndNonTorrentStreams(audioStreams);
        if (audioStreamsForExternalPlayers.isEmpty()) {
            Toast.makeText(context, R.string.no_audio_streams_available_for_external_players,
                    Toast.LENGTH_SHORT).show();
            return;
        }

        final int index = ListHelper.getDefaultAudioFormat(context, audioStreamsForExternalPlayers);
        final AudioStream audioStream = audioStreamsForExternalPlayers.get(index);

        playOnExternalPlayer(context, info.getName(), info.getUploaderName(), audioStream);
    }

    public static void playOnExternalVideoPlayer(final Context context,
                                                 @NonNull final StreamInfo info) {
        final List<VideoStream> videoStreams = info.getVideoStreams();
        if (videoStreams == null || videoStreams.isEmpty()) {
            Toast.makeText(context, R.string.video_streams_empty, Toast.LENGTH_SHORT).show();
            return;
        }

        final List<VideoStream> videoStreamsForExternalPlayers =
                ListHelper.getSortedStreamVideosList(context,
                        getUrlAndNonTorrentStreams(videoStreams), null, false, false);
        if (videoStreamsForExternalPlayers.isEmpty()) {
            Toast.makeText(context, R.string.no_video_streams_available_for_external_players,
                    Toast.LENGTH_SHORT).show();
            return;
        }

        final int index = ListHelper.getDefaultResolutionIndex(context,
                videoStreamsForExternalPlayers);

        final VideoStream videoStream = videoStreamsForExternalPlayers.get(index);
        playOnExternalPlayer(context, info.getName(), info.getUploaderName(), videoStream);
    }

    public static void playOnExternalPlayer(@NonNull final Context context,
                                            @Nullable final String name,
                                            @Nullable final String artist,
                                            @NonNull final Stream stream) {
        final DeliveryMethod deliveryMethod = stream.getDeliveryMethod();
        final String mimeType;

        if (!stream.isUrl() || deliveryMethod == DeliveryMethod.TORRENT) {
            Toast.makeText(context, R.string.selected_stream_external_player_not_supported,
                    Toast.LENGTH_SHORT).show();
            return;
        }

        switch (deliveryMethod) {
            case PROGRESSIVE_HTTP:
                if (stream.getFormat() == null) {
                    if (stream instanceof AudioStream) {
                        mimeType = "audio/*";
                    } else if (stream instanceof VideoStream) {
                        mimeType = "video/*";
                    } else {
                        // This should never be reached, because subtitles are not opened in
                        // external players
                        return;
                    }
                } else {
                    mimeType = stream.getFormat().getMimeType();
                }
                break;
            case HLS:
                mimeType = "application/x-mpegURL";
                break;
            case DASH:
                mimeType = "application/dash+xml";
                break;
            case SS:
                mimeType = "application/vnd.ms-sstr+xml";
                break;
            default:
                // Torrent streams are not exposed to external players
                mimeType = "";
        }

        final Intent intent = new Intent();
        intent.setAction(Intent.ACTION_VIEW);
        intent.setDataAndType(Uri.parse(stream.getContent()), mimeType);
        intent.putExtra(Intent.EXTRA_TITLE, name);
        intent.putExtra("title", name);
        intent.putExtra("artist", artist);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

        resolveActivityOrAskToInstall(context, intent);
    }

    public static void resolveActivityOrAskToInstall(@NonNull final Context context,
                                                     @NonNull final Intent intent) {
        if (!ShareUtils.tryOpenIntentInApp(context, intent)) {
            if (context instanceof Activity) {
                SettingsDialogs.showConfirmBox(
                        context,
                        context.getString(R.string.no_player_found),
                        null,
                        context.getString(R.string.install),
                        context.getString(R.string.cancel),
                        InfoboxDoodle.PLAYBACK,
                        true,
                        () -> ShareUtils.installApp(context,
                                context.getString(R.string.vlc_package)),
                        () -> Log.i("NavigationHelper", "You unlocked a secret unicorn.")
                );
            } else {
                Toast.makeText(context, R.string.no_player_found_toast, Toast.LENGTH_LONG).show();
            }
        }
    }

    /*//////////////////////////////////////////////////////////////////////////
    // Content entry points retained while their legacy callers are migrated
    //////////////////////////////////////////////////////////////////////////*/

    /*//////////////////////////////////////////////////////////////////////////
    // Through Intents
    //////////////////////////////////////////////////////////////////////////*/

    public static void openSearch(final Context context, final int serviceId,
                                  final String searchString) {
        final Intent mIntent = new Intent(context, MainActivity.class);
        mIntent.putExtra(Constants.KEY_SERVICE_ID, serviceId);
        mIntent.putExtra(Constants.KEY_SEARCH_STRING, searchString);
        mIntent.putExtra(Constants.KEY_OPEN_SEARCH, true);
        context.startActivity(mIntent);
    }

    public static void openVideoDetail(final Context context,
                                       final int serviceId,
                                       final String url,
                                       @NonNull final String title,
                                       @Nullable final PlayQueue playQueue,
                                       final boolean switchingPlayers) {
        playOnMainPlayer(context, playQueue, switchingPlayers);
    }

    /**
     * Opens the channel page.
     * Use this instead of {@link #openChannelFragment(FragmentManager, int, String, String)}
     * when no fragments are used / no FragmentManager is available.
     * @param context
     * @param serviceId
     * @param url
     * @param title
     */
    public static void openChannelFragmentUsingIntent(final Context context,
                                                      final int serviceId,
                                                      final String url,
                                                      @NonNull final String title) {
        final Intent intent = getOpenIntent(context, url, serviceId,
                StreamingService.LinkType.CHANNEL);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        intent.putExtra(Constants.KEY_TITLE, title);

        context.startActivity(intent);
    }

    public static void openMainActivity(final Context context) {
        final Intent mIntent = new Intent(context, MainActivity.class);
        mIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        mIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK);
        context.startActivity(mIntent);
    }

    public static void openRouterActivity(final Context context, final String url) {
        final Intent mIntent = new Intent(context, RouterActivity.class);
        mIntent.setData(Uri.parse(url));
        context.startActivity(mIntent);
    }

    public static void openAbout(final Context context) {
        ContextKt.navigateTo(context, Destination.About.INSTANCE);
    }

    public static void openSettings(final Context context) {
        // TODO: Replace with "ContextKt.navigateTo(context, Destination.Settings.INSTANCE);" later
        final Intent intent = new Intent(context, SettingsActivity.class);
        context.startActivity(intent);
    }

    public static void openDownloads(final Activity activity) {
        activity.startActivity(new Intent(activity, DownloadActivity.class));
    }

    public static Intent getPlayModeActivityIntent(final Context context) {
        final Intent intent = new Intent(context, PlayModeActivity.class)
                .putExtra(PlayModeActivity.EXTRA_PLAYBACK_STARTED, true)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (!(context instanceof Activity)) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        return intent;
    }

    public static void openPlayMode(@NonNull final Context context) {
        openPlayMode(context, false);
    }

    private static void openPlayMode(@NonNull final Context context,
                                     final boolean playbackStarted) {
        final Intent intent = getPlayModeActivityIntent(context)
                .putExtra(PlayModeActivity.EXTRA_PLAYBACK_STARTED, playbackStarted);
        context.startActivity(intent);
    }

    /*//////////////////////////////////////////////////////////////////////////
    // Link handling
    //////////////////////////////////////////////////////////////////////////*/

    private static Intent getOpenIntent(final Context context, final String url,
                                        final int serviceId, final StreamingService.LinkType type) {
        final Intent mIntent = new Intent(context, MainActivity.class);
        mIntent.putExtra(Constants.KEY_SERVICE_ID, serviceId);
        mIntent.putExtra(Constants.KEY_URL, url);
        mIntent.putExtra(Constants.KEY_LINK_TYPE, type);
        return mIntent;
    }

    public static Intent getIntentByLink(final Context context, final String url)
            throws ExtractionException {
        return getIntentByLink(context, NewPipe.getServiceByUrl(url), url);
    }

    public static Intent getIntentByLink(final Context context,
                                         final StreamingService service,
                                         final String url) throws ExtractionException {
        final StreamingService.LinkType linkType = service.getLinkTypeByUrl(url);

        if (linkType == StreamingService.LinkType.NONE) {
            throw new ExtractionException("Url not known to service. service=" + service
                    + " url=" + url);
        }

        return getOpenIntent(context, url, service.getServiceId(), linkType);
    }

    public static Intent getChannelIntent(final Context context,
                                          final int serviceId,
                                          final String url) {
        return getOpenIntent(context, url, serviceId, StreamingService.LinkType.CHANNEL);
    }

    public static Intent getStreamIntent(final Context context,
                                         final int serviceId,
                                         final String url,
                                         @Nullable final String title) {
        return getOpenIntent(context, url, serviceId, StreamingService.LinkType.STREAM)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(Constants.KEY_TITLE, title);
    }

    /**
     * Finish this <code>Activity</code> as well as all <code>Activities</code> running below it
     * and then start <code>MainActivity</code>.
     *
     * @param activity the activity to finish
     */
    public static void restartApp(final Activity activity) {
        NewPipeDatabase.close();

        ProcessPhoenix.triggerRebirth(activity.getApplicationContext());
    }
}
