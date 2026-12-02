package org.cleanpipe.app.download

import org.cleanpipe.ui.downloads.DownloadKind
import org.cleanpipe.ui.downloads.DownloadStatus

object DownloadErrorCode {
    const val ERROR_NOTHING = 0
    const val ERROR_UNKNOWN_HOST = 1003
    const val ERROR_CONNECT_HOST = 1004
    const val ERROR_TIMEOUT = 1006
    const val ERROR_RESOURCE_GONE = 1009
    const val ERROR_PERMISSION_DENIED = 1010
    const val ERROR_INSUFFICIENT_STORAGE = 1011
    const val ERROR_FILE_CREATION = 1012
    const val ERROR_POSTPROCESSING = 1013
    const val ERROR_UNKNOWN_EXCEPTION = 1000
}

object DownloadAlgorithms {
    const val TTML_CONVERTER = "ttml"
    const val WEBM_MUXER = "webm"
    const val MP4_FROM_DASH_MUXER = "mp4D-mp4"
    const val M4A_NO_DASH = "mp4D-m4a"
    const val OGG_FROM_WEBM_DEMUXER = "webm-ogg-d"
}

data class DownloadStreamMetadata(
    val url: String,
    val category: String,
    val uploaderName: String,
    val title: String,
    val uploadDateIso: String?
)

data class DownloadRecord(
    val id: String,
    val title: String,
    val sourceUrl: String,
    val streamUrls: List<String>,
    val storageUri: String,
    val storageParentUri: String?,
    val mimeType: String,
    val kind: DownloadKind,
    val algorithm: String?,
    val algorithmArgs: List<String>,
    val metadata: DownloadStreamMetadata?,
    val status: DownloadStatus,
    val bytesDone: Long,
    val bytesTotal: Long,
    val unknownLength: Boolean,
    val errorCode: Int,
    val createdAtMs: Long
)
