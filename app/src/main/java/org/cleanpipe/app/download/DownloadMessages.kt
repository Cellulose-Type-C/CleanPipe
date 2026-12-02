package org.cleanpipe.app.download

import android.content.Context
import org.cleanpipe.app.R
import org.cleanpipe.ui.R as UiR

/** What to tell a person about why a download stopped. */
internal fun downloadErrorMessage(context: Context, errCode: Int): String = context.getString(
    when (errCode) {
        403 -> UiR.string.dl_access_error

        410, DownloadErrorCode.ERROR_RESOURCE_GONE -> UiR.string.dl_expired_error

        DownloadErrorCode.ERROR_INSUFFICIENT_STORAGE -> R.string.error_insufficient_storage_left

        DownloadErrorCode.ERROR_PERMISSION_DENIED, DownloadErrorCode.ERROR_FILE_CREATION ->
            UiR.string.dl_location_error

        DownloadErrorCode.ERROR_UNKNOWN_HOST,
        DownloadErrorCode.ERROR_CONNECT_HOST,
        DownloadErrorCode.ERROR_TIMEOUT -> UiR.string.dl_network_error

        else -> UiR.string.dl_retry_hint
    }
)
