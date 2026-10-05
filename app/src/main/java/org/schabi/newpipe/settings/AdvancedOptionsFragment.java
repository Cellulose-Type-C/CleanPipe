package org.schabi.newpipe.settings;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Toast;

import androidx.preference.Preference;

import org.schabi.newpipe.DownloaderImpl;
import org.schabi.newpipe.R;
import org.schabi.newpipe.error.ReCaptchaActivity;
import org.schabi.newpipe.local.feed.notifications.NotificationWorker;
import org.schabi.newpipe.local.feed.notifications.ScheduleOptions;
import org.schabi.newpipe.local.history.HistoryRecordManager;
import org.schabi.newpipe.util.InfoCache;

import io.reactivex.rxjava3.disposables.CompositeDisposable;

/**
 * Holds specialised settings which are useful in specific situations but do not belong in the
 * everyday settings branches.
 */
public class AdvancedOptionsFragment extends BasePreferenceFragment {
    private HistoryRecordManager recordManager;
    private CompositeDisposable disposables;
    private SharedPreferences.OnSharedPreferenceChangeListener preferenceChangeListener;
    private String youtubeRestrictedModeEnabledKey;

    @Override
    public void onCreatePreferences(final Bundle savedInstanceState, final String rootKey) {
        addPreferencesFromResourceRegistry();
        youtubeRestrictedModeEnabledKey = getString(R.string.youtube_restricted_mode_enabled);

        recordManager = new HistoryRecordManager(requireContext());
        disposables = new CompositeDisposable();
        preferenceChangeListener = (sharedPreferences, key) -> {
            if (getString(R.string.streams_notifications_interval_key).equals(key)
                    || getString(R.string.streams_notifications_network_key).equals(key)) {
                NotificationWorker.schedule(requireContext(),
                        ScheduleOptions.Companion.from(requireContext()), true);
            }
        };

        final Preference clearCookiePreference =
                findPreference(getString(R.string.clear_cookie_key));
        if (clearCookiePreference != null && defaultPreferences
                .getString(getString(R.string.recaptcha_cookies_key), "").isEmpty()) {
            clearCookiePreference.setEnabled(false);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        defaultPreferences.registerOnSharedPreferenceChangeListener(preferenceChangeListener);
    }

    @Override
    public void onPause() {
        defaultPreferences.unregisterOnSharedPreferenceChangeListener(preferenceChangeListener);
        super.onPause();
    }

    @Override
    public boolean onPreferenceTreeClick(final Preference preference) {
        final String key = preference.getKey();
        if (key == null) {
            return super.onPreferenceTreeClick(preference);
        }
        if (key.equals(getString(R.string.caption_settings_key))) {
            openCaptionSettings();
            return true;
        }
        if (key.equals(youtubeRestrictedModeEnabledKey)) {
            DownloaderImpl.getInstance().updateYoutubeRestrictedModeCookies(requireContext());
            return super.onPreferenceTreeClick(preference);
        }
        if (key.equals(getString(R.string.storage_use_saf))) {
            updateStorageFramework();
            return true;
        }
        if (key.equals(getString(R.string.metadata_cache_wipe_key))) {
            InfoCache.getInstance().clearCache();
            Toast.makeText(requireContext(), R.string.metadata_cache_wipe_complete_notice,
                    Toast.LENGTH_SHORT).show();
            return true;
        }
        if (key.equals(getString(R.string.clear_playback_states_key))) {
            HistorySettingsFragment.openDeletePlaybackStatesDialog(requireContext(), recordManager,
                    disposables);
            return true;
        }
        if (key.equals(getString(R.string.clear_cookie_key))) {
            defaultPreferences.edit().putString(getString(R.string.recaptcha_cookies_key), "")
                    .apply();
            DownloaderImpl.getInstance().setCookie(ReCaptchaActivity.RECAPTCHA_COOKIES_KEY, "");
            Toast.makeText(requireContext(), R.string.recaptcha_cookies_cleared,
                    Toast.LENGTH_SHORT).show();
            preference.setEnabled(false);
            return true;
        }
        return super.onPreferenceTreeClick(preference);
    }

    @Override
    public void onDestroy() {
        if (disposables != null) {
            disposables.dispose();
        }
        super.onDestroy();
    }

    private void openCaptionSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_CAPTIONING_SETTINGS));
        } catch (final ActivityNotFoundException e) {
            Toast.makeText(requireContext(), R.string.general_error, Toast.LENGTH_SHORT).show();
        }
    }

    private void updateStorageFramework() {
        if (!NewPipeSettings.useStorageAccessFramework(requireContext())) {
            NewPipeSettings.saveDefaultVideoDownloadDirectory(requireContext());
            NewPipeSettings.saveDefaultAudioDownloadDirectory(requireContext());
        } else {
            defaultPreferences.edit()
                    .putString(getString(R.string.download_path_video_key), null)
                    .putString(getString(R.string.download_path_audio_key), null)
                    .apply();
        }
    }
}
