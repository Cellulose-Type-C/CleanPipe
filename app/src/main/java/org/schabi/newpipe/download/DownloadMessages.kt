package org.schabi.newpipe.download

import android.content.Context
import org.cleanpipe.ui.R as UiR
import org.schabi.newpipe.R
import us.shandian.giga.get.DownloadMission

/** What to tell a person about why a download stopped. */
internal fun downloadErrorMessage(context: Context, errCode: Int): String = context.getString(
    when (errCode) {
        403 -> UiR.string.dl_access_error
        410, DownloadMission.ERROR_RESOURCE_GONE -> UiR.string.dl_expired_error
        DownloadMission.ERROR_INSUFFICIENT_STORAGE -> R.string.error_insufficient_storage_left
        DownloadMission.ERROR_PERMISSION_DENIED, DownloadMission.ERROR_FILE_CREATION -> UiR.string.dl_location_error
        DownloadMission.ERROR_UNKNOWN_HOST, DownloadMission.ERROR_CONNECT_HOST, DownloadMission.ERROR_TIMEOUT -> UiR.string.dl_network_error
        else -> UiR.string.dl_retry_hint
    }
)
