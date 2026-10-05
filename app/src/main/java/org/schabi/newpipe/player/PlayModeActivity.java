package org.schabi.newpipe.player;

import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.IBinder;
import android.provider.Settings;
import android.view.View;
import android.widget.SeekBar;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.exoplayer2.PlaybackParameters;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import org.schabi.newpipe.NewPipeDatabase;
import org.schabi.newpipe.R;
import org.schabi.newpipe.database.playlist.PlaylistStreamEntry;
import org.schabi.newpipe.databinding.ActivityPlayModeBinding;
import org.schabi.newpipe.databinding.PlayModeQueueBinding;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.local.playlist.LocalPlaylistManager;
import org.schabi.newpipe.player.event.PlayerEventListener;
import org.schabi.newpipe.player.playqueue.PlayQueue;
import org.schabi.newpipe.player.playqueue.PlayQueueAdapter;
import org.schabi.newpipe.player.playqueue.PlayQueueItem;
import org.schabi.newpipe.player.playqueue.PlayQueueItemBuilder;
import org.schabi.newpipe.player.playqueue.PlayQueueItemHolder;
import org.schabi.newpipe.player.playqueue.PlayQueueItemTouchCallback;
import org.schabi.newpipe.player.playqueue.SinglePlayQueue;
import org.schabi.newpipe.util.Localization;
import org.schabi.newpipe.util.NavigationHelper;
import org.schabi.newpipe.util.PlayModeHelper;
import org.schabi.newpipe.util.ServiceHelper;
import org.schabi.newpipe.util.ThemeHelper;
import org.schabi.newpipe.util.image.CoilHelper;

import java.util.stream.Collectors;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.CompositeDisposable;

/** A compact controller for the existing audio/background player. */
public final class PlayModeActivity extends AppCompatActivity
        implements PlayerEventListener, SeekBar.OnSeekBarChangeListener, View.OnClickListener {
    /**
     * Intent extra: the screen was opened by a "Play mode" button that already started playing.
     * Without it (e.g. from the toolbar icon) the screen only shows what is in the player and
     * never starts playback by itself.
     */
    public static final String EXTRA_PLAYBACK_STARTED = "playback_started";

    private Player player;
    private boolean serviceBound;
    private ServiceConnection serviceConnection;
    private boolean seeking;
    private boolean destroyed;
    /** Whether the current queue was started from the library by this screen. */
    private boolean playingLibraryQueue;
    private boolean launchedWithPlayback;
    @Nullable
    private BottomSheetDialog queueDialog;
    private ActivityPlayModeBinding binding;
    private final CompositeDisposable disposables = new CompositeDisposable();

    @Override
    protected void onCreate(@Nullable final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ThemeHelper.setTheme(this, ServiceHelper.getSelectedServiceId(this));

        binding = ActivityPlayModeBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        binding.toolbar.setNavigationOnClickListener(v -> finish());
        binding.settingsButton.setOnClickListener(v -> NavigationHelper.openSettings(this));
        binding.libraryOnlySwitch.setChecked(PlayModeHelper.isLibraryOnly(this));
        binding.libraryOnlySwitch.setOnCheckedChangeListener((button, checked) ->
                PlayModeHelper.setLibraryOnly(this, checked));
        binding.exitButton.setOnClickListener(this);
        binding.previousButton.setOnClickListener(this);
        binding.playPauseButton.setOnClickListener(this);
        binding.nextButton.setOnClickListener(this);
        binding.outputButton.setOnClickListener(this);
        binding.openLibraryButton.setOnClickListener(v -> loadLibraryQueue());
        binding.queueButton.setOnClickListener(v -> showQueue());
        launchedWithPlayback = getIntent().getBooleanExtra(EXTRA_PLAYBACK_STARTED, false);
        binding.seekBar.setOnSeekBarChangeListener(this);

        serviceConnection = getServiceConnection();
        bind();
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
                if (destroyed || binding == null) {
                    return;
                }
                if (service instanceof PlayerService.LocalBinder) {
                    final PlayerService playerService =
                            ((PlayerService.LocalBinder) service).getService();
                    player = playerService == null ? null : playerService.getPlayer();
                }
                if (player == null || player.getPlayQueue() == null || player.exoPlayerIsNull()
                        || (PlayModeHelper.isLibraryOnly(PlayModeActivity.this)
                        && !playingLibraryQueue && !launchedWithPlayback)) {
                    // with "only play library videos", Play Mode does not take over whatever
                    // else is in the player; it offers to start the library instead
                    showEmpty(true);
                    return;
                }
                // Opening Play Mode never starts playback by itself: whatever is in the player
                // is only shown, and moves to the audio player when play is pressed.
                player.setActivityListener(PlayModeActivity.this);
                showEmpty(false);
            }

            @Override
            public void onServiceDisconnected(final ComponentName name) {
                player = null;
                if (!destroyed) {
                    showEmpty(true);
                }
            }
        };
    }

    private void showEmpty(final boolean empty) {
        if (destroyed || binding == null) {
            return;
        }
        binding.emptyText.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.openLibraryButton.setVisibility(empty ? View.VISIBLE : View.GONE);
        final int visibility = empty ? View.INVISIBLE : View.VISIBLE;
        binding.artwork.setVisibility(visibility);
        binding.title.setVisibility(visibility);
        binding.uploader.setVisibility(visibility);
        binding.seekBar.setVisibility(visibility);
        binding.currentTime.setVisibility(visibility);
        binding.endTime.setVisibility(visibility);
        binding.exitButton.setVisibility(visibility);
        binding.queueButton.setVisibility(empty ? View.GONE : View.VISIBLE);
        binding.previousButton.setVisibility(visibility);
        binding.playPauseButton.setVisibility(visibility);
        binding.nextButton.setVisibility(visibility);
        binding.outputButton.setVisibility(visibility);
    }

    private void loadLibraryQueue() {
        final LocalPlaylistManager manager =
                new LocalPlaylistManager(NewPipeDatabase.getInstance(this));
        disposables.add(manager.getAllPlaylistStreams()
                .firstOrError()
                .map(entries -> entries.stream().map(PlaylistStreamEntry::toStreamInfoItem)
                        .collect(Collectors.toList()))
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(items -> {
                    if (destroyed || binding == null) {
                        return;
                    }
                    if (items.isEmpty()) {
                        binding.emptyText.setText(R.string.play_mode_empty);
                        return;
                    }
                    // load the library paused: Play Mode only plays when play is pressed
                    playingLibraryQueue = true;
                    NavigationHelper.playOnAudioPlayer(this,
                            new SinglePlayQueue(items, 0), false, false);
                    if (serviceBound) {
                        unbindService(serviceConnection);
                        serviceBound = false;
                    }
                    bind();
                }, error -> {
                    if (!destroyed && binding != null) {
                        binding.emptyText.setText(R.string.play_mode_empty);
                    }
                }));
    }

    @Override
    public void onClick(final View view) {
        if (player == null) {
            return;
        }
        if (view == binding.exitButton) {
            finish();
        } else if (view == binding.previousButton) {
            player.playPrevious();
        } else if (view == binding.playPauseButton) {
            if (!player.audioPlayerSelected() && !player.isPlaying()) {
                // the queue is still in the video or popup player: continue it as audio
                player.setRecovery();
                NavigationHelper.playOnAudioPlayer(this, player.getPlayQueue(), true);
            } else {
                player.playPause();
            }
        } else if (view == binding.nextButton) {
            player.playNext();
        } else if (view == binding.outputButton) {
            startActivity(new Intent(Settings.ACTION_SOUND_SETTINGS));
        }
    }

    @Override
    public void onProgressChanged(final SeekBar seekBar, final int progress,
                                  final boolean fromUser) {
        if (fromUser && !destroyed && binding != null) {
            binding.currentTime.setText(Localization.getDurationString(progress / 1000));
        }
    }

    @Override
    public void onStartTrackingTouch(final SeekBar seekBar) {
        seeking = true;
    }

    @Override
    public void onStopTrackingTouch(final SeekBar seekBar) {
        if (player != null) {
            player.seekTo(seekBar.getProgress());
        }
        seeking = false;
    }

    @Override
    public void onQueueUpdate(@Nullable final PlayQueue queue) {
        updateQueueButton();
    }

    private void updateQueueButton() {
        if (destroyed || binding == null) {
            return;
        }
        final int size = player == null || player.getPlayQueue() == null
                ? 0 : player.getPlayQueue().size();
        binding.queueButton.setText(getString(R.string.play_mode_in_queue_count, size));
    }

    /** Shows the queue in a bottom sheet: tap to jump, drag to reorder, swipe to remove. */
    private void showQueue() {
        if (player == null || player.getPlayQueue() == null) {
            return;
        }
        final PlayQueue queue = player.getPlayQueue();
        final PlayModeQueueBinding queueBinding =
                PlayModeQueueBinding.inflate(getLayoutInflater());
        final PlayQueueAdapter adapter = new PlayQueueAdapter(this, queue);
        final ItemTouchHelper touchHelper = new ItemTouchHelper(new PlayQueueItemTouchCallback() {
            @Override
            public void onMove(final int sourceIndex, final int targetIndex) {
                queue.move(sourceIndex, targetIndex);
            }

            @Override
            public void onSwiped(final int index) {
                if (index != -1) {
                    queue.remove(index);
                }
            }
        });
        adapter.setSelectedListener(new PlayQueueItemBuilder.OnSelectedListener() {
            @Override
            public void selected(final PlayQueueItem item, final View view) {
                if (player != null) {
                    player.selectQueueItem(item);
                }
            }

            @Override
            public void held(final PlayQueueItem item, final View view) { }

            @Override
            public void onStartDrag(final PlayQueueItemHolder viewHolder) {
                touchHelper.startDrag(viewHolder);
            }
        });
        queueBinding.queueList.setLayoutManager(new LinearLayoutManager(this));
        queueBinding.queueList.setAdapter(adapter);
        touchHelper.attachToRecyclerView(queueBinding.queueList);
        queueBinding.queueList.scrollToPosition(Math.max(queue.getIndex(), 0));

        queueDialog = new BottomSheetDialog(this);
        queueDialog.setContentView(queueBinding.getRoot());
        queueDialog.setOnDismissListener(dialog -> {
            queueBinding.queueList.setAdapter(null);
            adapter.unsetSelectedListener();
            adapter.dispose();
            queueDialog = null;
        });
        queueDialog.show();
    }

    @Override
    public void onPlaybackUpdate(final int state, final int repeatMode, final boolean shuffled,
                                 final PlaybackParameters parameters) {
        if (destroyed || binding == null) {
            return;
        }
        if (state == Player.STATE_PLAYING) {
            binding.playPauseButton.setImageResource(R.drawable.ic_pause);
            binding.playPauseButton.setContentDescription(getString(R.string.pause));
        } else if (state == Player.STATE_COMPLETED) {
            binding.playPauseButton.setImageResource(R.drawable.ic_replay);
            binding.playPauseButton.setContentDescription(getString(R.string.replay));
        } else {
            binding.playPauseButton.setImageResource(R.drawable.ic_play_arrow);
            binding.playPauseButton.setContentDescription(getString(R.string.play));
        }
    }

    @Override
    public void onProgressUpdate(final int currentProgress, final int duration,
                                 final int bufferPercent) {
        if (destroyed || binding == null) {
            return;
        }
        binding.seekBar.setMax(Math.max(duration, 0));
        binding.seekBar.setSecondaryProgress(
                (int) (binding.seekBar.getMax() * (bufferPercent / 100f)));
        if (!seeking) {
            binding.seekBar.setProgress(Math.max(currentProgress, 0));
            binding.currentTime.setText(Localization.getDurationString(currentProgress / 1000));
        }
        binding.endTime.setText(Localization.getDurationString(Math.max(duration, 0) / 1000));
    }

    @Override
    public void onMetadataUpdate(final StreamInfo info, final PlayQueue queue) {
        if (info == null || destroyed || binding == null) {
            return;
        }
        binding.title.setText(info.getName());
        updateQueueButton();
        binding.uploader.setText(info.getUploaderName());
        CoilHelper.INSTANCE.loadDetailsThumbnail(binding.artwork, info.getThumbnails());
        showEmpty(false);
    }

    @Override
    public void onServiceStopped() {
        finish();
    }

    @Override
    protected void onDestroy() {
        if (queueDialog != null) {
            queueDialog.dismiss();
        }
        destroyed = true;
        disposables.clear();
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
