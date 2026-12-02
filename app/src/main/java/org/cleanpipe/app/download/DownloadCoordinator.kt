package org.cleanpipe.app.download

import android.content.Context
import android.net.Uri
import androidx.core.app.NotificationManagerCompat
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import java.io.File
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.cleanpipe.app.streams.io.StoredFileHelper
import org.cleanpipe.extractor.stream.StreamInfo
import org.cleanpipe.ui.downloads.DownloadStatus

object DownloadCoordinator {
    const val TAG_AUDIO = "audio"
    const val TAG_VIDEO = "video"

    private val lock = Any()
    private var store: DownloadRecordStore? = null
    private val _records = MutableStateFlow<List<DownloadRecord>>(emptyList())
    val records: StateFlow<List<DownloadRecord>> = _records.asStateFlow()

    fun initialize(context: Context) {
        synchronized(lock) {
            if (store != null) return
            val created = DownloadRecordStore(context.applicationContext)
            store = created
            _records.value = created.loadAll()
        }
    }

    private fun requireStore(context: Context): DownloadRecordStore {
        initialize(context)
        return store!!
    }

    fun getRecord(context: Context, id: String): DownloadRecord? {
        initialize(context)
        return _records.value.firstOrNull { it.id == id }
    }

    fun enqueue(
        context: Context,
        info: StreamInfo,
        selection: DownloadSelection,
        storage: StoredFileHelper,
        algorithm: String?,
        args: Array<String>?
    ): String {
        val app = context.applicationContext
        val recordStore = requireStore(app)
        val streams = listOfNotNull(selection.stream, selection.audio)
        val id = UUID.randomUUID().toString()
        val metadata = DownloadStreamMetadata(
            url = info.url,
            category = info.category,
            uploaderName = info.uploaderName,
            title = info.name,
            uploadDateIso = info.uploadDate?.localDateTime?.format(DateTimeFormatter.ISO_DATE)
        )
        val record = DownloadRecord(
            id = id,
            title = storage.name ?: info.name,
            sourceUrl = info.url,
            streamUrls = streams.map { it.content },
            storageUri = storage.uri.toString(),
            storageParentUri = runCatching { storage.parentUri?.toString() }.getOrNull(),
            mimeType = storage.type ?: selection.outputFormat.mimeType,
            kind = selection.kind,
            algorithm = algorithm,
            algorithmArgs = args?.toList() ?: emptyList(),
            metadata = metadata,
            status = DownloadStatus.WAITING,
            bytesDone = 0L,
            bytesTotal = 0L,
            unknownLength = false,
            errorCode = DownloadErrorCode.ERROR_NOTHING,
            createdAtMs = System.currentTimeMillis()
        )
        synchronized(lock) {
            recordStore.upsert(record)
            _records.value = listOf(record) + _records.value
        }
        scheduleWorker(app, id)
        return id
    }

    fun pause(context: Context, id: String) {
        val app = context.applicationContext
        WorkManager.getInstance(app).cancelUniqueWork(workName(id))
        updateRecord(app, id) { current ->
            if (current.status == DownloadStatus.DOWNLOADING ||
                current.status == DownloadStatus.WAITING
            ) {
                current.copy(status = DownloadStatus.PAUSED, errorCode = DownloadErrorCode.ERROR_NOTHING)
            } else {
                current
            }
        }
    }

    fun resume(context: Context, id: String) {
        val app = context.applicationContext
        val record = getRecord(app, id) ?: return
        if (record.status == DownloadStatus.COMPLETED || record.status == DownloadStatus.PROCESSING) {
            return
        }
        updateRecord(app, id) { current ->
            current.copy(status = DownloadStatus.WAITING, errorCode = DownloadErrorCode.ERROR_NOTHING)
        }
        scheduleWorker(app, id)
    }

    fun delete(context: Context, id: String, deleteFile: Boolean) {
        val app = context.applicationContext
        WorkManager.getInstance(app).cancelUniqueWork(workName(id))
        val record = getRecord(app, id)
        if (record != null) {
            cleanupTempFiles(app, record)
            if (deleteFile) {
                runCatching {
                    val parentUri = record.storageParentUri?.let(Uri::parse)
                    StoredFileHelper(app, parentUri, Uri.parse(record.storageUri), null).delete()
                }
            }
        }
        val recordStore = requireStore(app)
        synchronized(lock) {
            recordStore.delete(id)
            _records.value = _records.value.filterNot { it.id == id }
        }
        NotificationManagerCompat.from(app).cancel(id.hashCode())
    }

    internal fun updateRecord(
        context: Context,
        id: String,
        transform: (DownloadRecord) -> DownloadRecord
    ) {
        val app = context.applicationContext
        val recordStore = requireStore(app)
        synchronized(lock) {
            val current = _records.value.firstOrNull { it.id == id } ?: return
            val updated = transform(current)
            if (updated == current) return
            recordStore.upsert(updated)
            _records.value = _records.value.map { if (it.id == id) updated else it }
        }
    }

    fun clearNotifications(context: Context) {
        val manager = NotificationManagerCompat.from(context.applicationContext)
        _records.value.forEach { manager.cancel(it.id.hashCode()) }
    }

    internal fun partFile(context: Context, id: String, index: Int): File {
        val dir = File(context.applicationContext.cacheDir, "downloads")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return File(dir, "${id}_$index.part")
    }

    internal fun cleanupTempFiles(context: Context, record: DownloadRecord) {
        for (i in record.streamUrls.indices) {
            partFile(context, record.id, i).delete()
        }
    }

    private fun scheduleWorker(context: Context, id: String) {
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(Data.Builder().putString(DownloadWorker.KEY_DOWNLOAD_ID, id).build())
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            workName(id),
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    private fun workName(id: String): String = "cleanpipe_download_$id"
}
