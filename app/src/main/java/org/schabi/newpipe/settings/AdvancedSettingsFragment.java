package org.schabi.newpipe.settings;

import android.os.Bundle;

/**
 * Entry point for the grouped advanced settings branches.
 * The individual controls stay in their existing fragments so their behaviour and preference
 * keys are unchanged.
 */
public class AdvancedSettingsFragment extends BasePreferenceFragment {
    @Override
    public void onCreatePreferences(final Bundle savedInstanceState, final String rootKey) {
        addPreferencesFromResourceRegistry();
    }
}
