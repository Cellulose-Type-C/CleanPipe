package org.cleanpipe.app.streams.io

import android.content.ActivityNotFoundException
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.activity.result.ActivityResultLauncher
import org.cleanpipe.app.R
import org.cleanpipe.app.settings.SettingsDialogs
import org.cleanpipe.ui.components.InfoboxDoodle

/**
 * Helper for when no file-manager/activity was found.
 */
object NoFileManagerSafeGuard {
    /**
     * Shows an alert dialog when no file-manager is found.
     */
    private fun showActivityNotFoundAlert(context: Context?) {
        requireNotNull(context) {
            "Unable to open no file manager alert dialog: Context is null"
        }

        val message = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Android 10+ only allows SAF
            context.getString(R.string.no_appropriate_file_manager_message_android_10)
        } else {
            context.getString(
                R.string.no_appropriate_file_manager_message,
                context.getString(R.string.downloads_storage_use_saf_title)
            )
        }

        SettingsDialogs.showMessageBox(
            context,
            context.getString(R.string.no_app_to_open_intent),
            message,
            context.getString(R.string.ok),
            InfoboxDoodle.DOWNLOADS
        )
    }

    /**
     * Launches the file manager safely.
     *
     * If no file manager is found (which is normally only the case when the user uninstalled
     * the default file manager or the OS lacks one) an alert dialog shows up, asking the user
     * to fix the situation.
     */
    @JvmStatic
    fun <I> launchSafe(
        activityResultLauncher: ActivityResultLauncher<I>,
        input: I,
        tag: String,
        context: Context
    ) {
        try {
            activityResultLauncher.launch(input)
        } catch (aex: ActivityNotFoundException) {
            Log.w(tag, "Unable to launch file/directory picker", aex)
            showActivityNotFoundAlert(context)
        }
    }
}
