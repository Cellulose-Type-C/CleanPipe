package org.cleanpipe.app.settings;

import android.os.Bundle;
import android.widget.Toast;

import androidx.core.app.ActivityCompat;
import androidx.preference.Preference;

import org.cleanpipe.app.R;
import org.cleanpipe.app.util.Constants;
import org.cleanpipe.app.util.ThemeHelper;
import org.cleanpipe.app.util.image.ImageStrategy;
import org.cleanpipe.app.util.image.PreferredImageQuality;
import org.cleanpipe.ui.theme.ColorfulMode;

import coil3.SingletonImageLoader;

public class AppearanceSettingsFragment extends BasePreferenceFragment {

    @Override
    public void onCreatePreferences(final Bundle savedInstanceState, final String rootKey) {
        addPreferencesFromResourceRegistry();

        final String themeKey = getString(R.string.theme_key);
        // the key of the active theme when settings were opened (or recreated after theme change)
        final String startThemeKey = defaultPreferences
                .getString(themeKey, getString(R.string.default_theme_value));
        final String autoDeviceThemeKey = getString(R.string.auto_device_theme_key);
        findPreference(themeKey).setOnPreferenceChangeListener((preference, newValue) -> {
            if (newValue.toString().equals(autoDeviceThemeKey)) {
                Toast.makeText(getContext(), getString(R.string.select_night_theme_toast),
                        Toast.LENGTH_LONG).show();
            }

            applyThemeChange(startThemeKey, themeKey, newValue);
            return false;
        });

        final String nightThemeKey = getString(R.string.night_theme_key);
        if (startThemeKey.equals(autoDeviceThemeKey)) {
            final String startNightThemeKey = defaultPreferences
                    .getString(nightThemeKey, getString(R.string.default_night_theme_value));

            findPreference(nightThemeKey).setOnPreferenceChangeListener((preference, newValue) -> {
                applyThemeChange(startNightThemeKey, nightThemeKey, newValue);
                return false;
            });
        } else {
            // disable the night theme selection
            final Preference preference = findPreference(nightThemeKey);
            if (preference != null) {
                preference.setEnabled(false);
                preference.setSummary(getString(R.string.night_theme_available,
                        getString(R.string.auto_device_theme_title)));
            }
        }

        final String accentColorKey = getString(R.string.accent_color_key);
        findPreference(accentColorKey).setOnPreferenceChangeListener((preference, newValue) -> {
            defaultPreferences.edit()
                    .putString(accentColorKey, newValue.toString())
                    .putBoolean(Constants.KEY_THEME_CHANGE, true)
                    .apply();
            if (getActivity() != null) {
                ActivityCompat.recreate(getActivity());
            }
            return false;
        });

        final Preference colorfulModePref = findPreference(getString(R.string.colorful_mode_key));
        if (colorfulModePref != null) {
            colorfulModePref.setOnPreferenceChangeListener((preference, newValue) -> {
                ColorfulMode.INSTANCE.setEnabled(Boolean.TRUE.equals(newValue));
                return true;
            });
        }

        setupImageQualityPref();
    }

    private void setupImageQualityPref() {
        requirePreference(R.string.image_quality_key).setOnPreferenceChangeListener(
                (preference, newValue) -> {
                    ImageStrategy.setPreferredImageQuality(PreferredImageQuality
                            .fromPreferenceKey(requireContext(), (String) newValue));
                    final var loader = SingletonImageLoader.get(preference.getContext());
                    loader.getMemoryCache().clear();
                    loader.getDiskCache().clear();
                    Toast.makeText(preference.getContext(),
                                    R.string.thumbnail_cache_wipe_complete_notice,
                                    Toast.LENGTH_SHORT)
                            .show();
                    return true;
                });
    }

    private void applyThemeChange(final String beginningThemeKey,
                                  final String themeKey,
                                  final Object newValue) {
        defaultPreferences.edit().putBoolean(Constants.KEY_THEME_CHANGE, true).apply();
        defaultPreferences.edit().putString(themeKey, newValue.toString()).apply();

        ThemeHelper.setDayNightMode(requireContext(), newValue.toString());

        if (!newValue.equals(beginningThemeKey) && getActivity() != null) {
            // if it's not the current theme
            ActivityCompat.recreate(getActivity());
        }
    }
}
