package org.cleanpipe.app.download

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.format.Formatter
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import java.io.File
import java.net.URI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.cleanpipe.app.BuildConfig
import org.cleanpipe.app.R
import org.cleanpipe.app.newui.uiTheme
import org.cleanpipe.app.streams.io.StoredFileHelper
import org.cleanpipe.app.util.ThemeHelper
import org.cleanpipe.extractor.NewPipe
import org.cleanpipe.ui.R as UiR
import org.cleanpipe.ui.downloads.DownloadAction
import org.cleanpipe.ui.downloads.DownloadRow
import org.cleanpipe.ui.downloads.DownloadStatus
import org.cleanpipe.ui.downloads.DownloadViews
import org.cleanpipe.ui.downloads.DownloadsState

/** CleanPipe's downloads page, also reached by download notifications. */
class DownloadActivity : AppCompatActivity() {
    private val model = MutableStateFlow(DownloadsState())
    private var recordsById = emptyMap<String, DownloadRecord>()
    private val actionsInProgress = mutableSetOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.setTheme(this)
        super.onCreate(savedInstanceState)
        // An older APK may have saved the former downloads fragment in this activity.
        supportFragmentManager.findFragmentByTag("fragment_tag")?.let {
            supportFragmentManager.beginTransaction().remove(it).commitNow()
        }
        setContentView(DownloadViews.downloads(this, uiTheme(this), model, { finish() }, ::act))

        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                DownloadCoordinator.initialize(this@DownloadActivity)
            }
            DownloadCoordinator.clearNotifications(this@DownloadActivity)
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                DownloadCoordinator.records.collect { records ->
                    recordsById = records.associateBy { it.id }
                    model.value = DownloadsState(records.map(::row), loading = false)
                }
            }
        }
    }

    private fun row(record: DownloadRecord): DownloadRow {
        val total = record.bytesTotal.coerceAtLeast(0L)
        val done = record.bytesDone.coerceAtLeast(0L)
        val progress = if (record.unknownLength ||
            total <= 0L ||
            record.status == DownloadStatus.PROCESSING
        ) {
            null
        } else {
            (done.toDouble() / total).toFloat().coerceIn(0f, 1f)
        }
        val size = if (record.status == DownloadStatus.COMPLETED) {
            Formatter.formatShortFileSize(this, total)
        } else if (total > 0L) {
            "${Formatter.formatShortFileSize(this, done)} / ${Formatter.formatShortFileSize(this, total)}"
        } else {
            Formatter.formatShortFileSize(this, done)
        }
        val error = if (record.status == DownloadStatus.FAILED) {
            downloadErrorMessage(this, record.errorCode)
        } else {
            null
        }
        return DownloadRow(
            id = record.id,
            name = record.title.ifBlank { getString(R.string.download) },
            kind = record.kind,
            status = record.status,
            progress = progress,
            size = size,
            canToggle = record.status != DownloadStatus.COMPLETED &&
                record.status != DownloadStatus.PROCESSING,
            error = error
        )
    }

    private fun act(id: String, action: DownloadAction) {
        val record = recordsById[id] ?: return
        if (!actionsInProgress.add(id)) return
        lifecycleScope.launch {
            try {
                if (action == DownloadAction.RETRY &&
                    withContext(Dispatchers.IO) { hasInvalidStorage(record) }
                ) {
                    val serviceId =
                        runCatching { NewPipe.getServiceByUrl(record.sourceUrl).serviceId }
                            .getOrDefault(0)
                    DownloadDialogLauncher.show(this@DownloadActivity, serviceId, record.sourceUrl)
                    return@launch
                }
                when (action) {
                    DownloadAction.OPEN, DownloadAction.SHARE ->
                        openFile(record, action == DownloadAction.SHARE)

                    DownloadAction.TOGGLE -> withContext(Dispatchers.IO) {
                        when (record.status) {
                            DownloadStatus.DOWNLOADING, DownloadStatus.WAITING ->
                                DownloadCoordinator.pause(this@DownloadActivity, id)

                            DownloadStatus.PAUSED, DownloadStatus.FAILED ->
                                DownloadCoordinator.resume(this@DownloadActivity, id)

                            else -> Unit
                        }
                    }

                    DownloadAction.RETRY -> withContext(Dispatchers.IO) {
                        DownloadCoordinator.resume(this@DownloadActivity, id)
                    }

                    DownloadAction.REMOVE -> withContext(Dispatchers.IO) {
                        DownloadCoordinator.delete(this@DownloadActivity, id, deleteFile = false)
                    }

                    DownloadAction.DELETE -> withContext(Dispatchers.IO) {
                        DownloadCoordinator.delete(this@DownloadActivity, id, deleteFile = true)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Toast.makeText(
                    this@DownloadActivity,
                    UiR.string.dl_action_error,
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                actionsInProgress.remove(id)
            }
        }
    }

    private fun hasInvalidStorage(record: DownloadRecord): Boolean {
        if (record.streamUrls.isEmpty()) return true
        return runCatching {
            val parentUri = record.storageParentUri?.let(Uri::parse)
            val storage = StoredFileHelper(this, parentUri, Uri.parse(record.storageUri), null)
            storage.isInvalid || !storage.canWrite()
        }.getOrDefault(true)
    }

    private suspend fun openFile(record: DownloadRecord, share: Boolean) {
        val storage = withContext(Dispatchers.IO) {
            val parentUri = record.storageParentUri?.let(Uri::parse)
            StoredFileHelper(this@DownloadActivity, parentUri, Uri.parse(record.storageUri), null)
        }
        val exists = withContext(Dispatchers.IO) { storage.existsAsFile() }
        if (!exists) {
            Toast.makeText(this, R.string.missing_file, Toast.LENGTH_LONG).show()
            return
        }
        val uri = if (storage.isDirect) {
            FileProvider.getUriForFile(
                this,
                "${BuildConfig.APPLICATION_ID}.provider",
                File(URI(storage.uri.toString()))
            )
        } else {
            storage.uri
        }
        val fileName = storage.name ?: record.title
        val mime = storage.type?.takeUnless { it == "application/octet-stream" }
            ?: MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(fileName.substringAfterLast('.', ""))
            ?: "application/octet-stream"
        val intent = if (share) {
            Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
        } else {
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
        }
        intent.clipData = ClipData.newRawUri(fileName, uri)
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(
            Intent.createChooser(intent, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )
    }
}
