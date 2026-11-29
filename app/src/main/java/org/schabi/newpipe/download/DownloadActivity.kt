package org.schabi.newpipe.download

import android.content.ClipData
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.text.format.Formatter
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.cleanpipe.ui.R as UiR
import org.cleanpipe.ui.downloads.DownloadAction
import org.cleanpipe.ui.downloads.DownloadKind
import org.cleanpipe.ui.downloads.DownloadRow
import org.cleanpipe.ui.downloads.DownloadStatus
import org.cleanpipe.ui.downloads.DownloadViews
import org.cleanpipe.ui.downloads.DownloadsState
import org.schabi.newpipe.BuildConfig
import org.schabi.newpipe.R
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.newui.uiTheme
import org.schabi.newpipe.util.ThemeHelper
import us.shandian.giga.get.DownloadMission
import us.shandian.giga.get.FinishedMission
import us.shandian.giga.get.Mission
import us.shandian.giga.service.DownloadManagerService

/** CleanPipe's downloads page, also reached by existing download notifications. */
class DownloadActivity : AppCompatActivity() {
    private val model = MutableStateFlow(DownloadsState())
    private var binder: DownloadManagerService.DownloadManagerBinder? = null
    private var bound = false
    private var missions = emptyMap<String, Mission>()
    private var refreshJob: Job? = null
    private val actionsInProgress = mutableSetOf<String>()
    private val events = Handler.Callback {
        if (!isDestroyed) refresh()
        true
    }
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            if (isDestroyed) return
            binder = service as DownloadManagerService.DownloadManagerBinder
            binder?.addMissionEventListener(events)
            binder?.clearDownloadNotifications()
            refresh()
        }
        override fun onServiceDisconnected(name: ComponentName) {
            binder = null
            model.value = model.value.copy(loading = true)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.setTheme(this)
        super.onCreate(savedInstanceState)
        // An older APK may have saved the former downloads fragment in this activity.
        supportFragmentManager.findFragmentByTag("fragment_tag")?.let {
            supportFragmentManager.beginTransaction().remove(it).commitNow()
        }
        setContentView(DownloadViews.downloads(this, uiTheme(this), model, { finish() }, ::act))
        bound = bindService(Intent(this, DownloadManagerService::class.java), connection, BIND_AUTO_CREATE)
        if (!bound) model.value = DownloadsState(loading = false)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    refresh()
                    delay(1000)
                }
            }
        }
    }

    private fun refresh() {
        val manager = binder?.downloadManager ?: return
        if (refreshJob?.isActive == true) return
        refreshJob = lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                val snapshot = manager.missions.associateBy { System.identityHashCode(it).toString() }
                snapshot to snapshot.map { (id, mission) -> row(id, mission) }
            }
            if (binder?.downloadManager === manager) {
                missions = result.first
                model.value = DownloadsState(result.second, loading = false)
            }
        }
    }

    private fun row(id: String, mission: Mission): DownloadRow {
        val pending = mission as? DownloadMission
        val status = when {
            mission is FinishedMission -> DownloadStatus.COMPLETED
            pending == null -> DownloadStatus.FAILED
            pending.errCode != DownloadMission.ERROR_NOTHING -> DownloadStatus.FAILED
            pending.isPsRunning -> DownloadStatus.PROCESSING
            pending.running -> DownloadStatus.DOWNLOADING
            pending.enqueued -> DownloadStatus.WAITING
            else -> DownloadStatus.PAUSED
        }
        val length = mission.length.coerceAtLeast(0)
        val total = runCatching { pending?.getLength()?.coerceAtLeast(length) ?: length }.getOrDefault(length)
        val done = pending?.done?.coerceAtLeast(0) ?: total
        val progress = if (pending?.unknownLength == true || total <= 0 || status == DownloadStatus.PROCESSING) {
            null
        } else {
            (done.toDouble() / total).toFloat().coerceIn(0f, 1f)
        }
        val size = if (pending == null) {
            Formatter.formatShortFileSize(this, total)
        } else if (total > 0) {
            "${Formatter.formatShortFileSize(this, done)} / ${Formatter.formatShortFileSize(this, total)}"
        } else {
            Formatter.formatShortFileSize(this, done)
        }
        val kind = when (mission.kind) {
            'a' -> DownloadKind.AUDIO
            's' -> DownloadKind.SUBTITLES
            else -> DownloadKind.VIDEO
        }
        val error = if (status != DownloadStatus.FAILED || pending == null) {
            null
        } else {
            downloadErrorMessage(this, pending.errCode)
        }
        return DownloadRow(
            id,
            runCatching { mission.storage?.name }.getOrNull() ?: getString(R.string.download),
            kind,
            status,
            progress,
            size,
            pending != null && !pending.isPsRunning,
            error
        )
    }

    private fun act(id: String, action: DownloadAction) {
        val mission = missions[id] ?: return
        val manager = binder?.downloadManager ?: return
        if (!actionsInProgress.add(id)) return
        lifecycleScope.launch {
            try {
                if (action == DownloadAction.RETRY && mission is DownloadMission &&
                    withContext(Dispatchers.IO) { mission.hasInvalidStorage() }
                ) {
                    // Resolve the service from the url instead of assuming this fork's only one.
                    val serviceId = runCatching { NewPipe.getServiceByUrl(mission.source).serviceId }.getOrDefault(0)
                    DownloadDialogLauncher.show(this@DownloadActivity, serviceId, mission.source)
                    return@launch
                }
                when (action) {
                    DownloadAction.OPEN, DownloadAction.SHARE -> openFile(mission, action == DownloadAction.SHARE)

                    else -> withContext(Dispatchers.IO) {
                        val pending = mission as? DownloadMission
                        when (action) {
                            DownloadAction.TOGGLE -> if (pending != null && !pending.isPsRunning) {
                                if (pending.running || pending.enqueued) {
                                    pending.setEnqueued(false)
                                    manager.pauseMission(pending)
                                } else {
                                    pending.setEnqueued(true)
                                    manager.resumeMission(pending)
                                }
                            }

                            DownloadAction.RETRY -> if (pending != null) {
                                if (pending.errCode == DownloadMission.ERROR_POSTPROCESSING_HOLD) {
                                    pending.psContinue(true)
                                } else {
                                    check(!pending.isPsRunning)
                                    manager.tryRecover(pending)
                                    check(!pending.hasInvalidStorage())
                                    if (pending.isPsFailed) {
                                        pending.resetState(true, true, DownloadMission.ERROR_NOTHING)
                                        pending.psState = 0
                                    }
                                    pending.setEnqueued(true)
                                    manager.resumeMission(pending)
                                }
                            }

                            DownloadAction.REMOVE -> if (mission is FinishedMission) manager.deleteMission(mission, false)

                            DownloadAction.DELETE -> {
                                check(pending?.isPsRunning != true)
                                if (pending != null) {
                                    pending.setEnqueued(false)
                                    manager.pauseMission(pending)
                                }
                                manager.deleteMission(mission, true)
                            }

                            else -> Unit
                        }
                    }
                }
                refresh()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Toast.makeText(this@DownloadActivity, UiR.string.dl_action_error, Toast.LENGTH_LONG).show()
            } finally {
                actionsInProgress.remove(id)
            }
        }
    }

    private suspend fun openFile(mission: Mission, share: Boolean) {
        val storage = mission.storage ?: error("Missing download file")
        val exists = withContext(Dispatchers.IO) { storage.existsAsFile() }
        if (!exists) {
            Toast.makeText(this, R.string.missing_file, Toast.LENGTH_LONG).show()
            return
        }
        val uri = if (storage.isDirect) {
            FileProvider.getUriForFile(
                this,
                BuildConfig.APPLICATION_ID + ".provider",
                File(java.net.URI(storage.uri.toString()))
            )
        } else {
            storage.uri
        }
        val mime = storage.type?.takeUnless { it == "application/octet-stream" }
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(storage.name.substringAfterLast('.', ""))
            ?: "application/octet-stream"
        val intent = if (share) {
            Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
        } else {
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
        }
        intent.clipData = ClipData.newRawUri(storage.name, uri)
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }

    override fun onDestroy() {
        binder?.removeMissionEventListener(events)
        binder = null
        if (bound) {
            unbindService(connection)
            bound = false
        }
        super.onDestroy()
    }
}
