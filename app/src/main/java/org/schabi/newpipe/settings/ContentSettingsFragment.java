package org.schabi.newpipe.settings;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceManager;

import org.cleanpipe.ui.CountryOption;
import org.schabi.newpipe.DownloaderImpl;
import org.schabi.newpipe.R;
import org.schabi.newpipe.localization.CountryLocationManager;
import org.schabi.newpipe.player.helper.PlayerHelper;

import java.util.List;
import java.util.Locale;

public class ContentSettingsFragment extends BasePreferenceFragment {
    private String youtubeRestrictedModeEnabledKey;
    private String contentCountryKey;
    private String contentLanguageKey;
    private String countryPickerEnabledKey;
    private String countryFilterModeKey;
    private String countryMatchLanguageKey;
    private String countryAnonymousSearchKey;

    private final SharedPreferences.OnSharedPreferenceChangeListener locationPrefListener =
            (prefs, key) -> {
                if (key == null) {
                    return;
                }
                final Context context = getContext();
                if (context == null) {
                    return;
                }
                if (key.equals(contentCountryKey)
                        || key.equals(contentLanguageKey)
                        || key.equals(countryPickerEnabledKey)
                        || key.equals(countryMatchLanguageKey)
                        || key.equals(countryAnonymousSearchKey)) {
                    CountryLocationManager.getInstance(context).onPreferencesChanged(true);
                } else if (key.equals(countryFilterModeKey)) {
                    CountryLocationManager.getInstance(context).onPreferencesChanged(false);
                }
            };

    @Override
    public void onCreatePreferences(final Bundle savedInstanceState, final String rootKey) {
        youtubeRestrictedModeEnabledKey = getString(R.string.youtube_restricted_mode_enabled);
        contentCountryKey = getString(R.string.content_country_key);
        contentLanguageKey = getString(R.string.content_language_key);
        countryPickerEnabledKey = getString(R.string.country_picker_enabled_key);
        countryFilterModeKey = getString(R.string.country_filter_mode_key);
        countryMatchLanguageKey = getString(R.string.country_match_language_key);
        countryAnonymousSearchKey = getString(R.string.country_anonymous_search_key);

        addPreferencesFromResourceRegistry();

        setupAppLanguagePreferences();
        setupContentCountryPreference();
    }

    @Override
    public void onResume() {
        super.onResume();
        PreferenceManager.getDefaultSharedPreferences(requireContext())
                .registerOnSharedPreferenceChangeListener(locationPrefListener);
    }

    @Override
    public void onPause() {
        PreferenceManager.getDefaultSharedPreferences(requireContext())
                .unregisterOnSharedPreferenceChangeListener(locationPrefListener);
        super.onPause();
    }

    private void setupContentCountryPreference() {
        final Preference pref = findPreference(contentCountryKey);
        if (!(pref instanceof ListPreference)) {
            return;
        }
        final ListPreference countryPref = (ListPreference) pref;
        final List<CountryOption> options = CountryLocationManager.getInstance(requireContext())
                .getCountryState().getValue().getOptions();
        if (options.isEmpty()) {
            return;
        }
        final CharSequence[] entries = new CharSequence[options.size()];
        final CharSequence[] values = new CharSequence[options.size()];
        final String systemKey = getString(R.string.default_localization_key);
        for (int i = 0; i < options.size(); i++) {
            final CountryOption option = options.get(i);
            if (option.isSystem()) {
                entries[i] = getString(R.string.country_system_default, option.getName());
                values[i] = systemKey;
            } else {
                entries[i] = option.getFlagEmoji() + " " + option.getName();
                values[i] = option.getCode();
            }
        }
        countryPref.setEntries(entries);
        countryPref.setEntryValues(values);
    }

    private void setupAppLanguagePreferences() {
        final Preference appLanguagePref = requirePreference(R.string.app_language_key);
        // Android 13+ allows to set app specific languages
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appLanguagePref.setVisible(false);

            final Preference newAppLanguagePref =
                    requirePreference(R.string.app_language_android_13_and_up_key);
            newAppLanguagePref.setSummaryProvider(preference -> {
                final Locale loc = AppCompatDelegate.getApplicationLocales().get(0);
                return loc != null ? loc.getDisplayName() : getString(R.string.systems_language);
            });
            newAppLanguagePref.setOnPreferenceClickListener(preference -> {
                final Intent intent = new Intent(Settings.ACTION_APP_LOCALE_SETTINGS)
                        .setData(Uri.fromParts("package", requireContext().getPackageName(), null));
                startActivity(intent);
                return true;
            });
            newAppLanguagePref.setVisible(true);
            return;
        }

        appLanguagePref.setOnPreferenceChangeListener((preference, newValue) -> {
            final String language = (String) newValue;
            final String systemLang = getString(R.string.default_localization_key);
            final String tag = systemLang.equals(language) ? null : language;
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag));
            return true;
        });
    }

    @Override
    public boolean onPreferenceTreeClick(final Preference preference) {
        if (preference.getKey().equals(youtubeRestrictedModeEnabledKey)) {
            final Context context = getContext();
            if (context != null) {
                DownloaderImpl.getInstance().updateYoutubeRestrictedModeCookies(context);
            } else {
                Log.w(TAG, "onPreferenceTreeClick: null context");
            }
        }

        return super.onPreferenceTreeClick(preference);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        final Context context = requireContext();
        CountryLocationManager.syncFromPreferences(context);
        PlayerHelper.resetFormat();
    }
}
