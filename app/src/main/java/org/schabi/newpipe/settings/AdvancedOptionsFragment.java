package org.schabi.newpipe.settings;

import android.os.Bundle;

/**
 * Less-used options: content toggles, the feed engine, and options of the external and
 * background/popup players.
 */
public class AdvancedOptionsFragment extends BasePreferenceFragment {
    @Override
    public void onCreatePreferences(final Bundle savedInstanceState, final String rootKey) {
        addPreferencesFromResourceRegistry();
    }
}
