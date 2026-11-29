package org.schabi.newpipe.download

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.text.format.Formatter
import android.util.Log
import android.widget.Toast
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.cleanpipe.ui.R as UiR
import org.cleanpipe.ui.downloads.DownloadFooterState
import org.cleanpipe.ui.downloads.FooterPhase
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.streams.io.StoredDirectoryHelper
import org.schabi.newpipe.streams.io.StoredFileHelper
import us.shandian.giga.get.DownloadMission
import us.shandian.giga.get.FinishedMission
import us.shandian.giga.get.Mission
import us.shandian.giga.service.DownloadManager
import us.shandian.giga.service.DownloadManagerService

/**
 * The box in the footer. A download is not started when a format is picked: the box asks first, and
 * once it is confirmed the same box follows the download, from the first byte to the saved file.
 *
 * Only one download is followed at a time. The others carry on, and are all in the Downloads page.
 */
object DownloadFooter {
    private const val TAG = "DownloadFooter"
    private const val POLL_MS = 500L
    private const val DONE_SHOWN_MS = 6000L

    /** The mission is created by the service, so it takes a moment to be found. */
    private const val MISSION_WAIT_MS = 15_000L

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

    /** Creates the file, hands the download to the service and follows it. */
    fun confirm(context: Context) {
        val download = pending ?: return
        pending = null
        val app = context.applicationContext
        val title = download.info.name
        tracking?.cancel()
        _state.value = DownloadFooterState(FooterPhase.DOWNLOADING, title, download.detail)
        tracking = scope.launch {
            val storage = try {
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
            follow(app, title, storage)
        }
    }

    private fun startDownload(app: Context, download: Pending): StoredFileHelper {
        check(download.directory.mkdirs()) { "The folder cannot be created" }
        // A name already in use gets a number, so a confirmed download never needs a second question
        val storage = checkNotNull(
            download.directory.createUniqueFile(download.fileName, download.selection.outputFormat.mimeType)
        ) { "The file cannot be created" }
        check(storage.canWrite()) { "The file cannot be written" }
        DownloadStarter.start(app, download.info, download.selection, storage)
        return storage
    }

    /** Shows the progress of the mission that saves in [storage], until it ends. */
    private suspend fun follow(app: Context, title: String, storage: StoredFileHelper) {
        val connected = connect(app)
        if (connected == null) {
            // The download goes on in the service; only the box cannot follow it
            _state.value = DownloadFooterState(FooterPhase.DOWNLOADING, title)
            return
        }
        val (connection, manager) = connected
        val target = storage.uri.toString()
        try {
            var waited = 0L
            var seen = false
            while (true) {
                val mission = withContext(Dispatchers.IO) {
                    manager.missions.firstOrNull { runCatching { it.storage?.uri?.toString() }.getOrNull() == target }
                }
                if (mission == null) {
                    if (seen || waited >= MISSION_WAIT_MS) {
                        // The person removed it in the Downloads page
                        _state.value = null
                        return
                    }
                    waited += POLL_MS
                } else {
                    seen = true
                    val next = describe(app, title, mission)
                    _state.value = next
                    if (next.phase == FooterPhase.DONE) {
                        delay(DONE_SHOWN_MS)
                        if (_state.value == next) _state.value = null
                        return
                    }
                    // A failed download is over, and a paused one could sit forever: stop polling
                    // and release the service binding; the paused box keeps its Close button and
                    // the download itself is still in the Downloads page.
                    if (next.phase == FooterPhase.FAILED || next.phase == FooterPhase.PAUSED) return
                }
                delay(POLL_MS)
            }
        } finally {
            runCatching { app.unbindService(connection) }
        }
    }

    private fun describe(app: Context, title: String, mission: Mission): DownloadFooterState {
        if (mission is FinishedMission) return DownloadFooterState(FooterPhase.DONE, title)
        val active = mission as? DownloadMission ?: return DownloadFooterState(FooterPhase.FAILED, title)
        if (active.errCode != DownloadMission.ERROR_NOTHING) {
            return DownloadFooterState(FooterPhase.FAILED, title, message = downloadErrorMessage(app, active.errCode))
        }
        if (active.isPsRunning) return DownloadFooterState(FooterPhase.PROCESSING, title)

        val total = runCatching { active.getLength().coerceAtLeast(mission.length) }.getOrDefault(mission.length)
        val done = active.done.coerceAtLeast(0)
        val progress = if (active.unknownLength || total <= 0) {
            null
        } else {
            (done.toDouble() / total).toFloat().coerceIn(0f, 1f)
        }
        val size = if (total > 0) {
            "${Formatter.formatShortFileSize(app, done)} / ${Formatter.formatShortFileSize(app, total)}"
        } else {
            Formatter.formatShortFileSize(app, done)
        }
        val paused = !active.running && !active.enqueued
        return DownloadFooterState(
            if (paused) FooterPhase.PAUSED else FooterPhase.DOWNLOADING,
            title,
            if (paused) "${app.getString(UiR.string.dl_paused)} · $size" else size,
            progress
        )
    }

    private suspend fun connect(app: Context): Pair<ServiceConnection, DownloadManager>? = suspendCancellableCoroutine { continuation ->
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) {
                val manager = (service as? DownloadManagerService.DownloadManagerBinder)?.downloadManager
                if (continuation.isActive) {
                    continuation.resume(manager?.let { this to it })
                }
            }

            override fun onServiceDisconnected(name: ComponentName) = Unit
        }
        val bound = try {
            app.bindService(Intent(app, DownloadManagerService::class.java), connection, Context.BIND_AUTO_CREATE)
        } catch (error: SecurityException) {
            false
        }
        if (!bound) continuation.resume(null)
        continuation.invokeOnCancellation { runCatching { app.unbindService(connection) } }
    }
}
