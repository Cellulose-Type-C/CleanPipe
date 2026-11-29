package org.schabi.newpipe.settings;

import android.os.Bundle;

/**
 * Power-user and low-level options: external player integration, link-open actions,
 * hardware media button handling, and ExoPlayer settings.
 */
public class AdvancedOptionsFragment extends BasePreferenceFragment {
    @Override
    public void onCreatePreferences(final Bundle savedInstanceState, final String rootKey) {
        addPreferencesFromResourceRegistry();
    }
}
