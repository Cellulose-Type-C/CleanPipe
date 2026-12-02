package org.cleanpipe.app.download

import android.content.Context
import android.text.format.Formatter
import android.util.Log
import android.widget.Toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.cleanpipe.app.streams.io.StoredDirectoryHelper
import org.cleanpipe.extractor.stream.StreamInfo
import org.cleanpipe.ui.R as UiR
import org.cleanpipe.ui.downloads.DownloadFooterState
import org.cleanpipe.ui.downloads.DownloadStatus
import org.cleanpipe.ui.downloads.FooterPhase

/**
 * The box in the footer. A download is not started when a format is picked: the box asks first, and
 * once it is confirmed the same box follows the download, from the first byte to the saved file.
 */
object DownloadFooter {
    private const val TAG = "DownloadFooter"
    private const val DONE_SHOWN_MS = 6000L

    /** A download that waits for its confirmation. */
    class Pending(
        val info: StreamInfo,
        val selection: DownloadSelection,
        val directory: StoredDirectoryHelper,
        val fileName: String,
        /** The format and folder, as shown when asking. */
        val detail: String
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow<DownloadFooterState?>(null)
    val state: StateFlow<DownloadFooterState?> = _state.asStateFlow()

    private var pending: Pending? = null
    private var tracking: Job? = null

    /** How many screens show the box. When there is none, nothing could ask for a confirmation. */
    @Volatile
    private var hosts = 0

    fun attachHost() {
        hosts++
    }

    fun detachHost() {
        hosts = (hosts - 1).coerceAtLeast(0)
    }

    /** Asks to confirm [download], or starts it at once when no screen shows the box. */
    fun request(app: Context, download: Pending) {
        tracking?.cancel()
        pending = download
        if (hosts == 0) {
            confirm(app)
            return
        }
        _state.value = DownloadFooterState(FooterPhase.CONFIRM, download.info.name, download.detail)
    }

    fun cancel() {
        pending = null
        _state.value = null
    }

    fun dismiss() {
        if (pending == null) {
            tracking?.cancel()
            _state.value = null
        }
    }

    /** Creates the file, hands the download to the coordinator and follows it. */
    fun confirm(context: Context) {
        val download = pending ?: return
        pending = null
        val app = context.applicationContext
        val title = download.info.name
        tracking?.cancel()
        _state.value = DownloadFooterState(FooterPhase.DOWNLOADING, title, download.detail)
        tracking = scope.launch {
            val downloadId = try {
                withContext(Dispatchers.IO) { startDownload(app, download) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e(TAG, "Could not start the download", error)
                _state.value = DownloadFooterState(
                    FooterPhase.FAILED,
                    title,
                    message = app.getString(UiR.string.dl_start_error)
                )
                return@launch
            }
            if (hosts == 0) {
                Toast.makeText(app, UiR.string.dl_started, Toast.LENGTH_LONG).show()
                _state.value = null
                return@launch
            }
            follow(app, title, downloadId)
        }
    }

    private fun startDownload(app: Context, download: Pending): String {
        check(download.directory.mkdirs()) { "The folder cannot be created" }
        val storage = checkNotNull(
            download.directory.createUniqueFile(
                download.fileName,
                download.selection.outputFormat.mimeType
            )
        ) { "The file cannot be created" }
        check(storage.canWrite()) { "The file cannot be written" }
        return DownloadStarter.start(app, download.info, download.selection, storage)
    }

    private suspend fun follow(app: Context, title: String, downloadId: String) {
        DownloadCoordinator.initialize(app)
        DownloadCoordinator.records.collectLatest { list ->
            val record = list.firstOrNull { it.id == downloadId }
            if (record == null) {
                _state.value = null
                tracking?.cancel()
                return@collectLatest
            }
            val next = describe(app, title, record)
            _state.value = next
            when (next.phase) {
                FooterPhase.DONE -> {
                    delay(DONE_SHOWN_MS)
                    if (_state.value == next) _state.value = null
                    tracking?.cancel()
                }

                FooterPhase.FAILED, FooterPhase.PAUSED -> {
                    tracking?.cancel()
                }

                else -> Unit
            }
        }
    }

    private fun describe(app: Context, title: String, record: DownloadRecord): DownloadFooterState {
        return when (record.status) {
            DownloadStatus.COMPLETED -> DownloadFooterState(FooterPhase.DONE, title)

            DownloadStatus.FAILED -> DownloadFooterState(
                FooterPhase.FAILED,
                title,
                message = downloadErrorMessage(app, record.errorCode)
            )

            DownloadStatus.PROCESSING -> DownloadFooterState(FooterPhase.PROCESSING, title)

            DownloadStatus.PAUSED, DownloadStatus.DOWNLOADING, DownloadStatus.WAITING -> {
                val total = record.bytesTotal.coerceAtLeast(0L)
                val done = record.bytesDone.coerceAtLeast(0L)
                val progress = if (record.unknownLength || total <= 0L) {
                    null
                } else {
                    (done.toDouble() / total).toFloat().coerceIn(0f, 1f)
                }
                val size = if (total > 0L) {
                    "${Formatter.formatShortFileSize(app, done)} / " +
                        Formatter.formatShortFileSize(app, total)
                } else {
                    Formatter.formatShortFileSize(app, done)
                }
                val paused = record.status == DownloadStatus.PAUSED
                DownloadFooterState(
                    if (paused) FooterPhase.PAUSED else FooterPhase.DOWNLOADING,
                    title,
                    if (paused) "${app.getString(UiR.string.dl_paused)} · $size" else size,
                    progress
                )
            }
        }
    }
}
