package org.cleanpipe.app.local.dialog;

import android.app.Dialog;
import android.content.Context;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.cleanpipe.app.NewPipeDatabase;
import org.cleanpipe.app.R;
import org.cleanpipe.app.database.stream.model.StreamEntity;
import org.cleanpipe.app.local.playlist.LocalPlaylistManager;
import org.cleanpipe.app.settings.SettingsDialogs;
import org.cleanpipe.ui.components.InfoboxDoodle;

import java.util.List;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;

public final class PlaylistCreationDialog extends PlaylistDialog {

    /**
     * Create a new instance of {@link PlaylistCreationDialog}.
     *
     * @param streamEntities    a list of {@link StreamEntity} to be added to playlists
     * @return a new instance of {@link PlaylistCreationDialog}
     */
    public static PlaylistCreationDialog newInstance(final List<StreamEntity> streamEntities) {
        final PlaylistCreationDialog dialog = new PlaylistCreationDialog();
        dialog.setStreamEntities(streamEntities);
        return dialog;
    }

    /*//////////////////////////////////////////////////////////////////////////
    // Dialog
    //////////////////////////////////////////////////////////////////////////*/

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable final Bundle savedInstanceState) {
        if (getStreamEntities() == null) {
            return super.onCreateDialog(savedInstanceState);
        }

        final Context appContext = requireContext().getApplicationContext();
        return SettingsDialogs.createTextPromptBox(
                requireContext(),
                getString(R.string.create_playlist),
                "",
                getString(R.string.name),
                null,
                getString(R.string.create),
                getString(R.string.cancel),
                InfoboxDoodle.PLAYLIST,
                false,
                false,
                name -> {
                    final LocalPlaylistManager playlistManager =
                            new LocalPlaylistManager(NewPipeDatabase.getInstance(appContext));
                    final Toast successToast = Toast.makeText(appContext,
                            R.string.playlist_creation_success,
                            Toast.LENGTH_SHORT);

                    playlistManager.createPlaylist(name, getStreamEntities())
                            .observeOn(AndroidSchedulers.mainThread())
                            .subscribe(longs -> successToast.show());
                }
        );
    }
}
