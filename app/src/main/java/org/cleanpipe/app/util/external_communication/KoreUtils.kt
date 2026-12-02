package org.cleanpipe.app.util.external_communication

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.preference.PreferenceManager
import org.cleanpipe.app.R
import org.cleanpipe.app.settings.SettingsDialogs
import org.cleanpipe.app.util.external_communication.ShareUtils.installApp
import org.cleanpipe.app.util.external_communication.ShareUtils.tryOpenIntentInApp
import org.cleanpipe.extractor.ServiceList
import org.cleanpipe.ui.components.InfoboxDoodle

/**
 * Util class that provides methods which are related to the Kodi Media Center and its Kore app.
 */
object KoreUtils {
    @JvmStatic
    fun isServiceSupportedByKore(serviceId: Int): Boolean = serviceId == ServiceList.YouTube.serviceId

    @JvmStatic
    fun shouldShowPlayWithKore(context: Context, serviceId: Int): Boolean = isServiceSupportedByKore(serviceId) &&
        PreferenceManager.getDefaultSharedPreferences(context)
            .getBoolean(context.getString(R.string.show_play_with_kodi_key), false)

    @JvmStatic
    fun installKore(context: Context) {
        installApp(context, context.getString(R.string.kore_package))
    }

    @JvmStatic
    fun playWithKore(context: Context, streamUrl: Uri) {
        val intent = Intent(Intent.ACTION_VIEW)
            .setPackage(context.getString(R.string.kore_package))
            .setData(streamUrl)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        if (!tryOpenIntentInApp(context, intent)) {
            SettingsDialogs.showConfirmBox(
                context = context,
                title = context.getString(R.string.kore_not_found),
                message = null,
                primaryLabel = context.getString(R.string.install),
                secondaryLabel = context.getString(R.string.cancel),
                doodle = InfoboxDoodle.PLAYBACK,
                dismissible = true,
                onPrimary = { installKore(context) }
            )
        }
    }
}
