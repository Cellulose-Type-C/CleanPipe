package org.cleanpipe.app.settings;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.preference.Preference;

import org.cleanpipe.app.DownloaderImpl;
import org.cleanpipe.app.R;
import org.cleanpipe.app.error.ErrorInfo;
import org.cleanpipe.app.error.ErrorUtil;
import org.cleanpipe.app.error.ReCaptchaActivity;
import org.cleanpipe.app.error.UserAction;
import org.cleanpipe.app.local.history.HistoryRecordManager;
import org.cleanpipe.app.util.InfoCache;
import org.cleanpipe.ui.components.InfoboxDoodle;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.disposables.Disposable;

public class HistorySettingsFragment extends BasePreferenceFragment {
    private String cacheWipeKey;
    private String viewsHistoryClearKey;
    private String playbackStatesClearKey;
    private String searchHistoryClearKey;
    private HistoryRecordManager recordManager;
    private CompositeDisposable disposables;

    @Override
    public void onCreatePreferences(final Bundle savedInstanceState, final String rootKey) {
        addPreferencesFromResourceRegistry();

        cacheWipeKey = getString(R.string.metadata_cache_wipe_key);
        viewsHistoryClearKey = getString(R.string.clear_views_history_key);
        playbackStatesClearKey = getString(R.string.clear_playback_states_key);
        searchHistoryClearKey = getString(R.string.clear_search_history_key);
        recordManager = new HistoryRecordManager(getActivity());
        disposables = new CompositeDisposable();

        final Preference clearCookiePref = findPreference(getString(R.string.clear_cookie_key));
        if (clearCookiePref != null) {
            // The cookies live in their own file (see ReCaptchaActivity), out of the default
            // preferences which get backed up and exported.
            final SharedPreferences cookiePrefs = requireContext().getSharedPreferences(
                    ReCaptchaActivity.RECAPTCHA_COOKIES_FILE, Context.MODE_PRIVATE);
            final String cookieKey = getString(R.string.recaptcha_cookies_key);
            clearCookiePref.setOnPreferenceClickListener(preference -> {
                cookiePrefs.edit().remove(cookieKey).apply();
                DownloaderImpl.getInstance()
                        .setCookie(ReCaptchaActivity.RECAPTCHA_COOKIES_KEY, null);
                Toast.makeText(getActivity(), R.string.recaptcha_cookies_cleared,
                        Toast.LENGTH_SHORT).show();
                clearCookiePref.setEnabled(false);
                return true;
            });

            if (cookiePrefs.getString(cookieKey, "").isEmpty()) {
                clearCookiePref.setEnabled(false);
            }
        }
    }

    @Override
    public boolean onPreferenceTreeClick(final Preference preference) {
        if (preference.getKey().equals(cacheWipeKey)) {
            InfoCache.getInstance().clearCache();
            Toast.makeText(requireContext(),
                    R.string.metadata_cache_wipe_complete_notice, Toast.LENGTH_SHORT).show();
        } else if (preference.getKey().equals(viewsHistoryClearKey)) {
            openDeleteWatchHistoryDialog(requireContext(), recordManager, disposables);
        } else if (preference.getKey().equals(playbackStatesClearKey)) {
            openDeletePlaybackStatesDialog(requireContext(), recordManager, disposables);
        } else if (preference.getKey().equals(searchHistoryClearKey)) {
            openDeleteSearchHistoryDialog(requireContext(), recordManager, disposables);
        } else {
            return super.onPreferenceTreeClick(preference);
        }
        return true;
    }

    private static Disposable getDeletePlaybackStatesDisposable(
            @NonNull final Context context, final HistoryRecordManager recordManager) {
        return recordManager.deleteCompleteStreamStateHistory()
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                        howManyDeleted -> Toast.makeText(context,
                                R.string.watch_history_states_deleted,  Toast.LENGTH_SHORT).show(),
                        throwable -> ErrorUtil.openActivity(context,
                                new ErrorInfo(throwable, UserAction.DELETE_FROM_HISTORY,
                                        "Delete playback states")));
    }

    private static Disposable getWholeStreamHistoryDisposable(
            @NonNull final Context context, final HistoryRecordManager recordManager) {
        return recordManager.deleteWholeStreamHistory()
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                        howManyDeleted -> Toast.makeText(context,
                                R.string.watch_history_deleted, Toast.LENGTH_SHORT).show(),
                        throwable -> ErrorUtil.openActivity(context,
                                new ErrorInfo(throwable, UserAction.DELETE_FROM_HISTORY,
                                        "Delete from history")));
    }

    private static Disposable getRemoveOrphanedRecordsDisposable(
            @NonNull final Context context, final HistoryRecordManager recordManager) {
        return recordManager.removeOrphanedRecords()
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                        howManyDeleted -> { },
                        throwable -> ErrorUtil.openActivity(context,
                                new ErrorInfo(throwable, UserAction.DELETE_FROM_HISTORY,
                                        "Clear orphaned records")));
    }

    private static Disposable getDeleteSearchHistoryDisposable(
            @NonNull final Context context, final HistoryRecordManager recordManager) {
        return recordManager.deleteCompleteSearchHistory()
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                        howManyDeleted -> Toast.makeText(context,
                                R.string.search_history_deleted, Toast.LENGTH_SHORT).show(),
                        throwable -> ErrorUtil.openActivity(context,
                                new ErrorInfo(throwable, UserAction.DELETE_FROM_HISTORY,
                                        "Delete search history")));
    }

    public static void openDeleteWatchHistoryDialog(@NonNull final Context context,
                                                    final HistoryRecordManager recordManager,
                                                    final CompositeDisposable disposables) {
        SettingsDialogs.showConfirmBox(
                context,
                context.getString(R.string.delete_view_history_alert),
                null,
                context.getString(R.string.delete),
                context.getString(R.string.cancel),
                InfoboxDoodle.HISTORY,
                true,
                () -> {
                    disposables.add(getDeletePlaybackStatesDisposable(context, recordManager));
                    disposables.add(getWholeStreamHistoryDisposable(context, recordManager));
                    disposables.add(getRemoveOrphanedRecordsDisposable(context, recordManager));
                }
        );
    }

    public static void openDeletePlaybackStatesDialog(@NonNull final Context context,
                                                      final HistoryRecordManager recordManager,
                                                      final CompositeDisposable disposables) {
        SettingsDialogs.showConfirmBox(
                context,
                context.getString(R.string.delete_playback_states_alert),
                null,
                context.getString(R.string.delete),
                context.getString(R.string.cancel),
                InfoboxDoodle.HISTORY,
                true,
                () -> disposables.add(getDeletePlaybackStatesDisposable(context, recordManager))
        );
    }

    public static void openDeleteSearchHistoryDialog(@NonNull final Context context,
                                                     final HistoryRecordManager recordManager,
                                                     final CompositeDisposable disposables) {
        SettingsDialogs.showConfirmBox(
                context,
                context.getString(R.string.delete_search_history_alert),
                null,
                context.getString(R.string.delete),
                context.getString(R.string.cancel),
                InfoboxDoodle.HISTORY,
                true,
                () -> disposables.add(getDeleteSearchHistoryDisposable(context, recordManager))
        );
    }
}
