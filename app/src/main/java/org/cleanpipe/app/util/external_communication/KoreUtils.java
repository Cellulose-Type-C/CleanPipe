package org.cleanpipe.app.util.external_communication;

import static org.cleanpipe.app.util.external_communication.ShareUtils.installApp;
import static org.cleanpipe.app.util.external_communication.ShareUtils.tryOpenIntentInApp;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.preference.PreferenceManager;

import org.cleanpipe.app.R;
import org.cleanpipe.app.settings.SettingsDialogs;
import org.cleanpipe.extractor.ServiceList;
import org.cleanpipe.ui.components.InfoboxDoodle;

/**
 * Util class that provides methods which are related to the Kodi Media Center and its Kore app.
 * @see <a href="https://kodi.tv/">Kodi website</a>
 */
public final class KoreUtils {
    private KoreUtils() { }

    public static boolean isServiceSupportedByKore(final int serviceId) {
        return serviceId == ServiceList.YouTube.getServiceId();
    }

    public static boolean shouldShowPlayWithKodi(@NonNull final Context context,
                                                 final int serviceId) {
        return isServiceSupportedByKore(serviceId)
                && PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(context.getString(R.string.show_play_with_kodi_key), false);
    }

    /**
     * Start an activity to install Kore.
     *
     * @param context the context to use
     */
    public static void installKore(final Context context) {
        installApp(context, context.getString(R.string.kore_package));
    }

    /**
     * Start Kore app to show a video on Kodi, and if the app is not installed ask the user to
     * install it.
     * <p>
     * For a list of supported urls see the
     * <a href="https://github.com/xbmc/Kore/blob/master/app/src/main/AndroidManifest.xml">
     * Kore source code
     * </a>.
     *
     * @param context   the context to use
     * @param streamUrl the url to the stream to play
     */
    public static void playWithKore(final Context context, final Uri streamUrl) {
        final Intent intent = new Intent(Intent.ACTION_VIEW)
                .setPackage(context.getString(R.string.kore_package))
                .setData(streamUrl)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

        if (!tryOpenIntentInApp(context, intent)) {
            SettingsDialogs.showConfirmBox(
                    context,
                    context.getString(R.string.kore_not_found),
                    null,
                    context.getString(R.string.install),
                    context.getString(R.string.cancel),
                    InfoboxDoodle.PLAYBACK,
                    true,
                    () -> installKore(context)
            );
        }
    }
}
