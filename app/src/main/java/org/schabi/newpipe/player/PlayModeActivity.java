package org.schabi.newpipe.player;

import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.IBinder;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.android.exoplayer2.PlaybackParameters;

import org.cleanpipe.ui.playmode.PlayModeActions;
import org.cleanpipe.ui.playmode.PlayModeLyricsStatus;
import org.cleanpipe.ui.playmode.PlayModePlaylist;
import org.cleanpipe.ui.playmode.PlayModeQueueItem;
import org.cleanpipe.ui.playmode.PlayModeRepeat;
import org.cleanpipe.ui.playmode.PlayModeUiModel;
import org.cleanpipe.ui.playmode.PlayModeView;
import org.schabi.newpipe.NewPipeDatabase;
import org.schabi.newpipe.R;
import org.schabi.newpipe.database.playlist.PlaylistLocalItem;
import org.schabi.newpipe.database.playlist.PlaylistMetadataEntry;
import org.schabi.newpipe.database.playlist.PlaylistStreamEntry;
import org.schabi.newpipe.database.playlist.model.PlaylistRemoteEntity;
import org.schabi.newpipe.database.stream.model.StreamEntity;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.local.bookmark.MergedPlaylistManager;
import org.schabi.newpipe.local.playlist.LocalPlaylistManager;
import org.schabi.newpipe.local.playlist.RemotePlaylistManager;
import org.schabi.newpipe.player.event.PlayerEventListener;
import org.schabi.newpipe.player.helper.PlayModeSessionStore;
import org.schabi.newpipe.player.playqueue.PlayQueue;
import org.schabi.newpipe.player.playqueue.PlayQueueItem;
import org.schabi.newpipe.player.playqueue.PlaylistPlayQueue;
import org.schabi.newpipe.player.playqueue.SinglePlayQueue;
import org.schabi.newpipe.util.ExtractorHelper;
import org.schabi.newpipe.util.NavigationHelper;
import org.schabi.newpipe.util.PermissionHelper;
import org.schabi.newpipe.util.ServiceHelper;
import org.schabi.newpipe.util.ThemeHelper;
import org.schabi.newpipe.util.external_communication.ShareUtils;
import org.schabi.newpipe.util.image.ImageStrategy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.SerialDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/** A compact controller for the existing audio/background player. */
public final class PlayModeActivity extends AppCompatActivity implements PlayerEventListener {
    /** Compatibility extra used by existing Play Mode launch intents. */
    public static final String EXTRA_PLAYBACK_STARTED = "playback_started";

    private static final String TAG = "PlayModeActivity";
    private static final int FALLBACK_BACKGROUND = 0xFF0B0705;
    private static final long LYRICS_TIMEOUT_SECONDS = 20;

    private Player player;
    private PlayerService playerService;
    private final Consumer<Player> playerStateListener = this::attachPlayer;
    private boolean serviceBound;
    private ServiceConnection serviceConnection;
    private boolean destroyed;
    private boolean restoringSession;
    private final PlayModeUiModel model = new PlayModeUiModel();
    private final SerialDisposable playlistLoad = new SerialDisposable();
    private final SerialDisposable playlistWrite = new SerialDisposable();
    private final SerialDisposable lyricsLoad = new SerialDisposable();
    private final Map<String, LyricsRepository.Lyrics> lyricsCache = new HashMap<>();
    @Nullable
    private String lyricsUrl;
    @Nullable
    private LyricsRepository.Lookup activeLyricsLookup;
    private int lyricsGeneration;
    private final PlayModeActions actions = new PlayModeActions() {
        @Override
        public void close() {
            finish();
        }

        @Override
        public void closeAndStop() {
            final PlayerService runningService = PlayerService.getRunningInstance();
            if (runningService != null) {
                runningService.destroyPlayerAndStopService();
            }
            PlayModeSessionStore.clear(PlayModeActivity.this);
            finish();
        }

        @Override
        public void openSettings() {
            NavigationHelper.openSettings(PlayModeActivity.this);
        }

        @Override
        public void openDetails() {
            openCurrentDetails();
        }

        @Override
        public void loadPlaylists(final boolean forSaving) {
            loadPlaylistsFor(forSaving);
        }

        @Override
        public void openPlaylist(final PlayModePlaylist playlist) {
            openSelectedPlaylist(playlist);
        }

        @Override
        public void saveToPlaylist(final PlayModePlaylist playlist) {
            saveCurrentToPlaylist(playlist);
        }

        @Override
        public void createPlaylist(final String name) {
            createPlaylistWithCurrent(name);
        }

        @Override
        public void loadLyrics() {
            loadCurrentLyrics();
        }

        @Override
        public void playPause() {
            togglePlayPause();
        }

        @Override
        public void previous() {
            if (player != null) {
                player.playPrevious();
            }
        }

        @Override
        public void next() {
            if (player != null) {
                player.playNext();
            }
        }

        @Override
        public void seekTo(final long positionMs) {
            if (player != null) {
                player.seekTo(positionMs);
            }
            // Keep the thumb where the user dropped it until the player's next progress update.
            model.setPositionMs(positionMs);
        }

        @Override
        public void toggleShuffle() {
            if (player != null) {
                player.toggleShuffleModeEnabled();
            }
        }

        @Override
        public void cycleRepeat() {
            if (player != null) {
                player.cycleNextRepeatMode();
            }
        }

        @Override
        public void share() {
            shareCurrent();
        }

        @Override
        public void selectQueueItem(final int index) {
            selectQueueItemAt(index);
        }

        @Override
        public void removeQueueItem(final int index) {
            removeQueueItemAt(index);
        }

        @Override
        public void setPlaybackSpeed(final float speed) {
            setPlaybackSpeedFor(speed);
        }

        @Override
        public void openOutput() {
            startActivity(new Intent(Settings.ACTION_SOUND_SETTINGS));
        }

        @Override
        public void playAsOverlay() {
            playCurrentAsOverlay();
        }
    };

    @Override
    protected void onCreate(@Nullable final Bundle savedInstanceState) {
        ThemeHelper.setDayNightMode(this);
        ThemeHelper.setTheme(this, ServiceHelper.getSelectedServiceId(this));
        super.onCreate(savedInstanceState);
        configureWindow();
        setContentView(PlayModeView.create(this, model, actions));

        serviceConnection = getServiceConnection();
        bind();
    }

    /**
     * Lets the ambient gradient behind the Compose content run under the transparent system
     * bars, which keep light icons whatever the artwork's sampled color is.
     */
    private void configureWindow() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarDividerColor(Color.TRANSPARENT);
        getWindow().setStatusBarContrastEnforced(false);
        getWindow().setNavigationBarContrastEnforced(false);
        // A dark fallback for the first frame before Compose's animated gradient paints.
        getWindow().setBackgroundDrawable(new ColorDrawable(FALLBACK_BACKGROUND));
        final WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.setAppearanceLightStatusBars(false);
        controller.setAppearanceLightNavigationBars(false);
    }

    private void bind() {
        final Intent intent = new Intent(this, PlayerService.class)
                .setAction(PlayerService.BIND_PLAYER_HOLDER_ACTION);
        serviceBound = bindService(intent, serviceConnection, BIND_AUTO_CREATE);
    }

    private ServiceConnection getServiceConnection() {
        return new ServiceConnection() {
            @Override
            public void onServiceConnected(final ComponentName name, final IBinder service) {
                if (destroyed) {
                    return;
                }
                if (service instanceof PlayerService.LocalBinder) {
                    playerService =
                            ((PlayerService.LocalBinder) service).getService();
                    if (playerService != null) {
                        playerService.addPlayerListener(playerStateListener);
                    }
                }
            }

            @Override
            public void onServiceDisconnected(final ComponentName name) {
                if (playerService != null) {
                    playerService.removePlayerListener(playerStateListener);
                }
                playerService = null;
                attachPlayer(null);
            }
        };
    }

    private void attachPlayer(@Nullable final Player activePlayer) {
        if (destroyed) {
            return;
        }
        if (player != null) {
            player.removeActivityListener(this);
        }
        player = activePlayer;
        // Subscribe before the queue or ExoPlayer exists: both are created after service binding.
        if (player != null) {
            player.setActivityListener(this);
        }
        updateQueueInfo(player == null ? null : player.getPlayQueue());
        updatePlaybackState();
        restoreSavedSession();
    }

    private void restoreSavedSession() {
        if (restoringSession || playerService == null) {
            return;
        }
        // Only inspect the saved session on attachment, never while an active player closes.
        restoringSession = true;
        // Recents can reopen an old intent that still says playback was started.
        if (player != null && player.getPlayQueue() != null) {
            return;
        }
        final PlayQueue saved = PlayModeSessionStore.load(this);
        if (saved == null) {
            return;
        }
        final Intent intent = NavigationHelper.getPlayerIntent(this, PlayerService.class, saved,
                        PlayerIntentType.AllOthers)
                .putExtra(Player.PLAYER_TYPE, PlayerType.AUDIO)
                .putExtra(Player.PLAY_WHEN_READY, false)
                .putExtra(Player.RESUME_PLAYBACK, false)
                .putExtra(Player.RESTORE_PLAY_MODE_SESSION, true);
        ContextCompat.startForegroundService(this, intent);
    }

    @Nullable
    private PlayQueueItem currentItem() {
        return player == null || player.getPlayQueue() == null
                ? null : player.getPlayQueue().getItem();
    }

    private void updateQueueInfo(@Nullable final PlayQueue queue) {
        final PlayQueueItem item = queue == null ? null : queue.getItem();
        model.setHasItem(item != null);
        final String url = item == null ? null : item.getUrl();
        model.setTrackUrl(url);
        if (url == null || !url.equals(lyricsUrl)) {
            stopLyricsLookup();
            lyricsUrl = url;
            model.setLyricsStatus(PlayModeLyricsStatus.IDLE);
            model.setLyrics(Collections.emptyList());
        }
        if (item != null) {
            model.setTitle(item.getTitle());
            model.setUploader(item.getUploader());
            model.setThumbnailUrl(
                    ImageStrategy.INSTANCE.choosePreferredImage(item.getThumbnails()));
        } else {
            model.setTitle("");
            model.setUploader("");
            model.setThumbnailUrl(null);
        }
        final String name = queue == null ? null : queue.getName();
        model.setQueueTitle(name != null && !name.trim().isEmpty()
                ? name : item != null ? item.getTitle() : "");

        final List<PlayQueueItem> streams = queue == null
                ? Collections.emptyList() : queue.getStreams();
        final List<PlayModeQueueItem> entries = new ArrayList<>(streams.size());
        for (final PlayQueueItem stream : streams) {
            final String title = stream.getTitle() == null ? "" : stream.getTitle();
            final String uploader = stream.getUploader() == null ? "" : stream.getUploader();
            entries.add(new PlayModeQueueItem(
                    stream.getUrl() == null ? "" : stream.getUrl(),
                    title,
                    uploader,
                    ImageStrategy.INSTANCE.choosePreferredImage(stream.getThumbnails()),
                    stream.getDuration()));
        }
        model.setQueue(entries);
        model.setQueueIndex(queue == null ? 0 : queue.getIndex());
    }

    private void updatePlaybackState() {
        if (player == null) {
            model.setPlaying(false);
            model.setEnded(false);
            model.setBuffering(false);
            model.setShuffled(false);
            model.setRepeatMode(PlayModeRepeat.OFF);
            model.setPlaybackSpeed(1f);
            return;
        }
        final PlayQueue queue = player.getPlayQueue();
        model.setPlaying(player.isPlaying());
        model.setShuffled(queue != null && queue.isShuffled());
        model.setRepeatMode(repeatModeOf(player.getRepeatMode()));
        model.setPlaybackSpeed(player.getPlaybackSpeed());
    }

    private static PlayModeRepeat repeatModeOf(final int repeatMode) {
        if (repeatMode == com.google.android.exoplayer2.Player.REPEAT_MODE_ONE) {
            return PlayModeRepeat.ONE;
        } else if (repeatMode == com.google.android.exoplayer2.Player.REPEAT_MODE_ALL) {
            return PlayModeRepeat.ALL;
        }
        return PlayModeRepeat.OFF;
    }

    private void togglePlayPause() {
        if (player == null) {
            return;
        }
        if (!player.audioPlayerSelected() && !player.isPlaying()) {
            // the queue is still in the video or popup player: continue it as audio
            player.setRecovery();
            NavigationHelper.playOnAudioPlayer(this, player.getPlayQueue(), true);
        } else {
            player.playPause();
        }
    }

    private void shareCurrent() {
        final PlayQueueItem item = currentItem();
        if (item == null) {
            return;
        }
        ShareUtils.shareText(this, item.getTitle(), item.getUrl(),
                ImageStrategy.INSTANCE.choosePreferredImage(item.getThumbnails()));
    }

    private void playCurrentAsOverlay() {
        if (player == null || player.getPlayQueue() == null) {
            return;
        }
        if (!PermissionHelper.isPopupEnabledElseAsk(this)) {
            return;
        }
        player.setRecovery();
        NavigationHelper.playOnPopupPlayer(this, player.getPlayQueue(), false);
        finish();
    }

    private void openCurrentDetails() {
        final PlayQueueItem item = currentItem();
        if (item == null) {
            return;
        }
        NavigationHelper.openVideoDetail(this, item.getServiceId(), item.getUrl(),
                item.getTitle(), null, false);
    }

    private void selectQueueItemAt(final int index) {
        if (player == null) {
            return;
        }
        final PlayQueue queue = player.getPlayQueue();
        if (queue == null || index < 0 || index >= queue.size()) {
            return;
        }
        final PlayQueueItem item = queue.getItem(index);
        if (item != null) {
            player.selectQueueItem(item);
        }
    }

    private void removeQueueItemAt(final int index) {
        if (player == null) {
            return;
        }
        final PlayQueue queue = player.getPlayQueue();
        if (queue == null || index < 0 || index >= queue.size()) {
            return;
        }
        queue.remove(index);
    }

    private void setPlaybackSpeedFor(final float speed) {
        model.setPlaybackSpeed(speed);
        if (player != null) {
            player.setPlaybackSpeed(speed);
        }
    }

    private void saveCurrentToPlaylist(final PlayModePlaylist playlist) {
        if (!(playlist instanceof PlayModePlaylist.Local)) {
            return;
        }
        final PlayQueueItem item = currentItem();
        if (item == null) {
            return;
        }
        final PlayModePlaylist.Local local = (PlayModePlaylist.Local) playlist;
        final LocalPlaylistManager manager =
                new LocalPlaylistManager(NewPipeDatabase.getInstance(this));
        playlistWrite.set(manager.appendToPlaylist(local.getUid(),
                        Collections.singletonList(new StreamEntity(item)))
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(ids -> {
                    if (!destroyed) {
                        Toast.makeText(this, org.cleanpipe.ui.R.string.ui_saved_to_playlist,
                                Toast.LENGTH_SHORT).show();
                    }
                }, error -> {
                    Log.e(TAG, "Could not add the current track to a playlist", error);
                    if (!destroyed) {
                        Toast.makeText(this, org.cleanpipe.ui.R.string.ui_save_to_playlist_failed,
                                Toast.LENGTH_SHORT).show();
                    }
                }));
    }

    private void createPlaylistWithCurrent(final String name) {
        final String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) {
            Toast.makeText(this, org.cleanpipe.ui.R.string.ui_playlist_name_required,
                    Toast.LENGTH_SHORT).show();
            return;
        }
        final PlayQueueItem item = currentItem();
        if (item == null) {
            return;
        }
        final LocalPlaylistManager manager =
                new LocalPlaylistManager(NewPipeDatabase.getInstance(this));
        playlistWrite.set(manager.createPlaylist(trimmed,
                        Collections.singletonList(new StreamEntity(item)))
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(ids -> {
                    if (!destroyed) {
                        Toast.makeText(this, org.cleanpipe.ui.R.string.ui_playlist_created,
                                Toast.LENGTH_SHORT).show();
                    }
                }, error -> {
                    Log.e(TAG, "Could not create a playlist", error);
                    if (!destroyed) {
                        Toast.makeText(this, org.cleanpipe.ui.R.string.ui_playlist_create_failed,
                                Toast.LENGTH_SHORT).show();
                    }
                }));
    }

    /**
     * Loads lyrics for the current track. The sheet trigger and the explicit Retry both come
     * through here; repeated requests for the same active lookup are ignored.
     */
    private void loadCurrentLyrics() {
        if (destroyed) {
            return;
        }
        final PlayQueueItem item = currentItem();
        if (item == null) {
            clearLyricsForNoTrack();
            return;
        }
        final String url = item.getUrl();
        if (url.equals(lyricsUrl) && activeLyricsLookup != null
                && model.getLyricsStatus() == PlayModeLyricsStatus.LOADING) {
            return;
        }
        final LyricsRepository.Lyrics cached = lyricsCache.get(url);
        if (cached != null) {
            stopLyricsLookup();
            lyricsUrl = url;
            model.setTrackUrl(url);
            applyLyrics(cached);
            return;
        }
        startLyricsLookup(item, url);
    }

    private void startLyricsLookup(final PlayQueueItem item, final String url) {
        stopLyricsLookup();
        final int generation = ++lyricsGeneration;
        final LyricsRepository.Lookup lookup = LyricsRepository.newLookup(generation);
        activeLyricsLookup = lookup;
        lyricsUrl = url;
        model.setTrackUrl(url);
        model.setLyricsStatus(PlayModeLyricsStatus.LOADING);
        model.setLyrics(Collections.emptyList());

        final Single<LyricsRepository.Lyrics> request = Single.create(emitter -> {
            emitter.setCancellable(lookup::cancel);
            try {
                final LyricsRepository.Lyrics lyrics = LyricsRepository.fetch(item, lookup);
                if (!emitter.isDisposed() && !lookup.isCancelled()) {
                    emitter.onSuccess(lyrics);
                }
            } catch (final LyricsRepository.LyricsException failure) {
                if (!emitter.isDisposed() && !lookup.isCancelled()
                        && failure.getKind() != LyricsRepository.LyricsException.Kind.CANCELLED) {
                    emitter.onError(failure);
                }
            } catch (final RuntimeException failure) {
                if (!emitter.isDisposed() && !lookup.isCancelled()) {
                    emitter.onError(failure);
                }
            }
        });

        lyricsLoad.set(request
                .subscribeOn(Schedulers.io())
                .timeout(LYRICS_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(lyrics -> {
                    if (!isCurrentLyrics(generation, url)) {
                        return;
                    }
                    if (activeLyricsLookup == lookup) {
                        activeLyricsLookup = null;
                    }
                    if (lyrics.getStatus() == PlayModeLyricsStatus.READY
                            || lyrics.getStatus() == PlayModeLyricsStatus.INSTRUMENTAL) {
                        lyricsCache.put(url, lyrics);
                    }
                    applyLyrics(lyrics);
                }, failure -> {
                    if (!isCurrentLyrics(generation, url)) {
                        return;
                    }
                    if (activeLyricsLookup == lookup) {
                        activeLyricsLookup = null;
                    }
                    Log.w(TAG, "Lyrics lookup " + generation + " failed", failure);
                    model.setLyricsStatus(PlayModeLyricsStatus.ERROR);
                }));
    }

    private void clearLyricsForNoTrack() {
        stopLyricsLookup();
        lyricsUrl = null;
        model.setTrackUrl(null);
        model.setLyricsStatus(PlayModeLyricsStatus.IDLE);
        model.setLyrics(Collections.emptyList());
    }

    /**
     * Invalidates and cancels outstanding work without touching the displayed lyrics state. The
     * next request gets a fresh generation, so late callbacks from this one are rejected.
     */
    private void stopLyricsLookup() {
        lyricsGeneration++;
        final LyricsRepository.Lookup lookup = activeLyricsLookup;
        activeLyricsLookup = null;
        if (lookup != null) {
            lookup.cancel();
        }
        lyricsLoad.set(null);
    }

    private boolean isCurrentLyrics(final int generation, final String url) {
        if (destroyed || generation != lyricsGeneration) {
            return false;
        }
        final PlayQueueItem item = currentItem();
        return item != null && url.equals(item.getUrl()) && url.equals(lyricsUrl);
    }

    private void applyLyrics(final LyricsRepository.Lyrics lyrics) {
        model.setLyricsStatus(lyrics.getStatus());
        model.setLyrics(lyrics.getLines());
    }

    @Override
    protected void onNewIntent(final Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        attachPlayer(player);
    }

    @Override
    protected void onResume() {
        super.onResume();
        attachPlayer(player);
    }

    @Override
    protected void onStop() {
        if (player != null) {
            player.savePlayModeSession();
        }
        super.onStop();
    }

    private void loadPlaylistsFor(final boolean forSaving) {
        final var database = NewPipeDatabase.getInstance(this);
        final LocalPlaylistManager local = new LocalPlaylistManager(database);
        model.setPlaylists(Collections.emptyList());
        model.setPlaylistsLoading(true);
        playlistLoad.set(null);

        final Single<List<PlayModePlaylist>> request;
        if (forSaving) {
            request = local.getPlaylists()
                    .firstOrError()
                    .map(this::mapLocalPlaylists);
        } else {
            final RemotePlaylistManager remote = new RemotePlaylistManager(database);
            request = MergedPlaylistManager.getMergedOrderedPlaylists(local, remote)
                    .firstOrError()
                    .map(this::mapPlaylists);
        }

        playlistLoad.set(request
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(playlists -> {
                    if (!destroyed) {
                        model.setPlaylistsLoading(false);
                        model.setPlaylists(playlists);
                    }
                }, error -> {
                    if (!destroyed) {
                        model.setPlaylistsLoading(false);
                        Log.e(TAG, "Could not load playlists", error);
                        Toast.makeText(this, org.cleanpipe.ui.R.string.ui_playlists_load_failed,
                                Toast.LENGTH_SHORT).show();
                    }
                }));
    }

    private List<PlayModePlaylist> mapLocalPlaylists(
            final List<PlaylistMetadataEntry> playlists) {
        final List<PlayModePlaylist> result = new ArrayList<>(playlists.size());
        for (final PlaylistMetadataEntry playlist : playlists) {
            if (isLovedPlaylist(playlist.getOrderingName())) {
                continue;
            }
            result.add(new PlayModePlaylist.Local(playlist.getUid(),
                    displayPlaylistName(playlist.getOrderingName()),
                    playlist.getStreamCount()));
        }
        return result;
    }

    private List<PlayModePlaylist> mapPlaylists(final List<PlaylistLocalItem> playlists) {
        final List<PlayModePlaylist> result = new ArrayList<>(playlists.size());
        for (final PlaylistLocalItem playlist : playlists) {
            if (playlist instanceof PlaylistMetadataEntry) {
                final PlaylistMetadataEntry local = (PlaylistMetadataEntry) playlist;
                if (isLovedPlaylist(local.getOrderingName())) {
                    continue;
                }
                result.add(new PlayModePlaylist.Local(local.getUid(),
                        displayPlaylistName(local.getOrderingName()),
                        local.getStreamCount()));
            } else if (playlist instanceof PlaylistRemoteEntity) {
                final PlaylistRemoteEntity remote = (PlaylistRemoteEntity) playlist;
                if (remote.getUrl() == null || remote.getServiceId() != 0
                        || isLovedPlaylist(remote.getOrderingName())) {
                    continue;
                }
                result.add(new PlayModePlaylist.Remote(remote.getServiceId(),
                        remote.getUrl(), displayPlaylistName(remote.getOrderingName())));
            }
        }
        return result;
    }

    private boolean isLovedPlaylist(@Nullable final String name) {
        return name != null
                && name.equals(getString(org.cleanpipe.library.R.string.lb_loved_videos));
    }

    private String displayPlaylistName(@Nullable final String name) {
        return name == null || name.trim().isEmpty()
                ? getString(R.string.play_mode_unnamed_playlist) : name;
    }

    private void openSelectedPlaylist(final PlayModePlaylist playlist) {
        final Single<PlayQueue> queue;
        if (playlist instanceof PlayModePlaylist.Local) {
            final PlayModePlaylist.Local local = (PlayModePlaylist.Local) playlist;
            final LocalPlaylistManager manager =
                    new LocalPlaylistManager(NewPipeDatabase.getInstance(this));
            queue = manager.getPlaylistStreams(local.getUid()).firstOrError()
                    .map(entries -> {
                        final SinglePlayQueue selected = new SinglePlayQueue(
                                entries.stream()
                                        .map(PlaylistStreamEntry::toStreamInfoItem)
                                        .collect(Collectors.toList()), 0);
                        selected.setName(local.getName());
                        return selected;
                    });
        } else if (playlist instanceof PlayModePlaylist.Remote) {
            final PlayModePlaylist.Remote remote = (PlayModePlaylist.Remote) playlist;
            queue = ExtractorHelper.getPlaylistInfo(remote.getServiceId(), remote.getUrl(), false)
                    .subscribeOn(Schedulers.io())
                    .map(info -> new PlaylistPlayQueue(info, 0));
        } else {
            return;
        }

        playlistLoad.set(null);
        playlistLoad.set(queue.observeOn(AndroidSchedulers.mainThread())
                .subscribe(selected -> {
                    if (!destroyed) {
                        if (selected.isEmpty()) {
                            Toast.makeText(this, R.string.play_mode_playlist_empty,
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        selected.setRecovery(0, 0);
                        NavigationHelper.playOnAudioPlayer(this, selected, false, true);
                    }
                }, error -> showPlaylistError()));
    }

    private void showPlaylistError() {
        if (!destroyed) {
            Toast.makeText(this, R.string.play_mode_playlist_failed, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onQueueUpdate(@Nullable final PlayQueue queue) {
        if (destroyed) {
            return;
        }
        updateQueueInfo(queue);
        updatePlaybackState();
    }

    @Override
    public void onPlaybackUpdate(final int state, final int repeatMode, final boolean shuffled,
                                 final PlaybackParameters parameters) {
        if (destroyed) {
            return;
        }
        model.setPlaying(state == Player.STATE_PLAYING);
        model.setEnded(state == Player.STATE_COMPLETED);
        model.setBuffering(state == Player.STATE_BUFFERING);
        model.setShuffled(shuffled);
        model.setRepeatMode(repeatModeOf(repeatMode));
        model.setPlaybackSpeed(parameters.speed);
    }

    @Override
    public void onProgressUpdate(final int currentProgress, final int duration,
                                 final int bufferPercent) {
        if (destroyed) {
            return;
        }
        model.setPositionMs(Math.max(currentProgress, 0));
        model.setDurationMs(Math.max(duration, 0));
    }

    @Override
    public void onMetadataUpdate(final StreamInfo info, final PlayQueue queue) {
        if (info == null || destroyed) {
            return;
        }
        updateQueueInfo(queue);
        model.setHasItem(true);
        model.setTitle(info.getName());
        model.setUploader(info.getUploaderName());
        final String thumbnail =
                ImageStrategy.INSTANCE.choosePreferredImage(info.getThumbnails());
        if (thumbnail != null) {
            model.setThumbnailUrl(thumbnail);
        }
    }

    @Override
    public void onServiceStopped() {
        finish();
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        stopLyricsLookup();
        playlistLoad.dispose();
        playlistWrite.dispose();
        lyricsLoad.dispose();
        if (playerService != null) {
            playerService.removePlayerListener(playerStateListener);
            playerService = null;
        }
        if (player != null) {
            player.removeActivityListener(this);
        }
        if (serviceBound) {
            unbindService(serviceConnection);
            serviceBound = false;
        }
        super.onDestroy();
    }
}
