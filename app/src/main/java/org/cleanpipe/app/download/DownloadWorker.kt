package org.cleanpipe.app.download

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.PendingIntentCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.cleanpipe.app.DownloaderImpl
import org.cleanpipe.app.R
import org.cleanpipe.app.streams.Mp4DashReader
import org.cleanpipe.app.streams.Mp4FromDashWriter
import org.cleanpipe.app.streams.OggFromWebMWriter
import org.cleanpipe.app.streams.SrtFromTtmlWriter
import org.cleanpipe.app.streams.WebMWriter
import org.cleanpipe.app.streams.io.FileStream
import org.cleanpipe.app.streams.io.SharpOutputStream
import org.cleanpipe.app.streams.io.SharpStream
import org.cleanpipe.app.streams.io.StoredFileHelper
import org.cleanpipe.extractor.localization.DateWrapper
import org.cleanpipe.extractor.services.youtube.YoutubeParsingHelper
import org.cleanpipe.extractor.services.youtube.YoutubePlayerClient
import org.cleanpipe.extractor.stream.StreamInfo
import org.cleanpipe.ui.downloads.DownloadStatus

class DownloadWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val id = inputData.getString(KEY_DOWNLOAD_ID).orEmpty()
        val title = DownloadCoordinator.getRecord(applicationContext, id)?.title
            ?: applicationContext.getString(R.string.download)
        return buildForegroundInfo(id.hashCode(), title, 0, true)
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val id = inputData.getString(KEY_DOWNLOAD_ID) ?: return@withContext Result.failure()
        val record = DownloadCoordinator.getRecord(applicationContext, id)
            ?: return@withContext Result.failure()

        if (record.streamUrls.isEmpty()) {
            return@withContext Result.failure()
        }

        val notificationId = id.hashCode()
        runCatching { setForeground(buildForegroundInfo(notificationId, record.title, 0, true)) }

        DownloadCoordinator.updateRecord(applicationContext, id) { current ->
            current.copy(
                status = DownloadStatus.DOWNLOADING,
                errorCode = DownloadErrorCode.ERROR_NOTHING
            )
        }

        try {
            val partFiles = downloadStreams(record, notificationId)

            DownloadCoordinator.updateRecord(applicationContext, id) { current ->
                current.copy(status = DownloadStatus.PROCESSING)
            }
            runCatching {
                setForeground(buildForegroundInfo(notificationId, record.title, 0, true))
            }

            val storage = openStorage(record)
            storage.openAndTruncateStream().use { out ->
                runPostprocessing(record, partFiles, out)
            }

            val finalSize = storage.length()
            DownloadCoordinator.cleanupTempFiles(applicationContext, record)
            DownloadCoordinator.updateRecord(applicationContext, id) { current ->
                current.copy(
                    status = DownloadStatus.COMPLETED,
                    bytesDone = finalSize,
                    bytesTotal = finalSize,
                    unknownLength = false,
                    errorCode = DownloadErrorCode.ERROR_NOTHING
                )
            }
            postCompletionNotification(notificationId, record.title)
            Result.success()
        } catch (cancelled: CancellationException) {
            DownloadCoordinator.updateRecord(applicationContext, id) { current ->
                if (current.status == DownloadStatus.DOWNLOADING ||
                    current.status == DownloadStatus.WAITING
                ) {
                    current.copy(status = DownloadStatus.PAUSED)
                } else {
                    current
                }
            }
            throw cancelled
        } catch (error: DownloadHttpException) {
            Log.e(TAG, "HTTP error downloading ${record.title}", error)
            DownloadCoordinator.updateRecord(applicationContext, id) { current ->
                current.copy(status = DownloadStatus.FAILED, errorCode = error.code)
            }
            Result.failure()
        } catch (error: Exception) {
            Log.e(TAG, "Error downloading ${record.title}", error)
            val errCode = mapExceptionToErrorCode(error)
            DownloadCoordinator.updateRecord(applicationContext, id) { current ->
                current.copy(status = DownloadStatus.FAILED, errorCode = errCode)
            }
            Result.failure()
        }
    }

    private suspend fun downloadStreams(
        record: DownloadRecord,
        notificationId: Int
    ): List<File> {
        val client = DownloaderImpl.getInstance().client
        val parts = record.streamUrls.indices.map { idx ->
            DownloadCoordinator.partFile(applicationContext, record.id, idx)
        }

        val knownLengths = LongArray(record.streamUrls.size) { idx ->
            parts[idx].length()
        }
        val totalLengths = LongArray(record.streamUrls.size) { -1L }
        var lastUiUpdateMs = 0L

        for ((idx, url) in record.streamUrls.withIndex()) {
            val partFile = parts[idx]
            var existingBytes = partFile.length()

            val requestBuilder = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    YoutubePlayerClient.ofStreamingUrl(url)
                        .map { it.getUserAgent(null) }
                        .orElse(DownloaderImpl.USER_AGENT)
                )
            if (YoutubeParsingHelper.isWebStreamingUrl(url)) {
                requestBuilder
                    .header("Origin", "https://www.youtube.com")
                    .header("Referer", "https://www.youtube.com")
            }
            if (existingBytes > 0L) {
                requestBuilder.header("Range", "bytes=$existingBytes-")
            }

            client.newCall(requestBuilder.build()).execute().use { response ->
                if (response.code == 416 && existingBytes > 0L) {
                    // Already downloaded completely
                    totalLengths[idx] = existingBytes
                    knownLengths[idx] = existingBytes
                    return@use
                }

                if (!response.isSuccessful) {
                    throw DownloadHttpException(response.code)
                }

                val body = response.body ?: throw IOException("Empty response body")
                val append = response.code == 206 && existingBytes > 0L
                if (!append) {
                    existingBytes = 0L
                }

                val contentLength = body.contentLength()
                val streamTotal = if (contentLength >= 0L) existingBytes + contentLength else -1L
                totalLengths[idx] = streamTotal
                knownLengths[idx] = existingBytes

                FileOutputStream(partFile, append).use { fos ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(32 * 1024)
                        var bytesCopied = existingBytes
                        while (true) {
                            if (isStopped) {
                                throw CancellationException("Worker stopped")
                            }
                            val read = input.read(buffer)
                            if (read < 0) break
                            fos.write(buffer, 0, read)
                            bytesCopied += read
                            knownLengths[idx] = bytesCopied

                            val now = SystemClock.elapsedRealtime()
                            if (now - lastUiUpdateMs >= 250L) {
                                lastUiUpdateMs = now
                                val doneSum = knownLengths.sum()
                                val hasUnknown = totalLengths.any { it < 0L }
                                val totalSum = if (hasUnknown) 0L else totalLengths.sum()
                                DownloadCoordinator.updateRecord(applicationContext, record.id) { cur ->
                                    cur.copy(
                                        bytesDone = doneSum,
                                        bytesTotal = totalSum,
                                        unknownLength = hasUnknown
                                    )
                                }
                                val pct = if (totalSum > 0L) {
                                    ((doneSum * 100) / totalSum).toInt().coerceIn(0, 100)
                                } else {
                                    0
                                }
                                runCatching {
                                    setForeground(
                                        buildForegroundInfo(
                                            notificationId,
                                            record.title,
                                            pct,
                                            hasUnknown
                                        )
                                    )
                                }
                            }
                        }
                        fos.flush()
                    }
                }
            }
        }

        return parts
    }

    private fun openStorage(record: DownloadRecord): StoredFileHelper {
        val parentUri = record.storageParentUri?.let(Uri::parse)
        val storage = StoredFileHelper(
            applicationContext,
            parentUri,
            Uri.parse(record.storageUri),
            null
        )
        if (storage.isInvalid || !storage.canWrite()) {
            throw IOException("Storage is not writable: ${record.storageUri}")
        }
        return storage
    }

    private fun runPostprocessing(
        record: DownloadRecord,
        parts: List<File>,
        out: SharpStream
    ) {
        when (record.algorithm) {
            null -> {
                FileInputStream(parts[0]).use { input ->
                    SharpOutputStream(out).use { output ->
                        input.copyTo(output, bufferSize = 32 * 1024)
                        output.flush()
                    }
                }
            }

            DownloadAlgorithms.TTML_CONVERTER -> {
                val format = record.algorithmArgs.getOrNull(0)
                val ignoreEmpty = (record.algorithmArgs.getOrNull(1) ?: "true") == "true"
                FileStream(parts[0]).use { src ->
                    if (format == null || format == "ttml") {
                        SrtFromTtmlWriter(out, ignoreEmpty).build(src)
                    } else {
                        SharpOutputStream(out).use { output ->
                            val buffer = ByteArray(8 * 1024)
                            while (true) {
                                val read = src.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                            }
                            output.flush()
                        }
                    }
                }
            }

            DownloadAlgorithms.WEBM_MUXER -> {
                WebMWriter(FileStream(parts[0]), FileStream(parts[1])).use { writer ->
                    writer.parseSources()
                    writer.selectTracks(0, 0)
                    writer.build(out)
                }
            }

            DownloadAlgorithms.MP4_FROM_DASH_MUXER -> {
                Mp4FromDashWriter(FileStream(parts[0]), FileStream(parts[1])).use { writer ->
                    writer.parseSources()
                    writer.selectTracks(0, 0)
                    writer.build(out)
                }
            }

            DownloadAlgorithms.M4A_NO_DASH -> {
                val isDash = FileStream(parts[0]).use { src ->
                    val reader = Mp4DashReader(src)
                    reader.parse()
                    val brand = reader.brands[0]
                    brand == 0x64617368 || brand == 0x69736F35
                }
                if (isDash) {
                    Mp4FromDashWriter(FileStream(parts[0])).use { writer ->
                        writer.setMainBrand(0x4D344120) // "M4A "
                        writer.parseSources()
                        writer.selectTracks(0)
                        writer.build(out)
                    }
                } else {
                    FileInputStream(parts[0]).use { input ->
                        SharpOutputStream(out).use { output ->
                            input.copyTo(output, bufferSize = 32 * 1024)
                            output.flush()
                        }
                    }
                }
            }

            DownloadAlgorithms.OGG_FROM_WEBM_DEMUXER -> {
                val streamInfo = record.metadata?.let { meta ->
                    StreamInfo(0, meta.url, meta.title, null, null, null, 0).apply {
                        category = meta.category
                        uploaderName = meta.uploaderName
                        meta.uploadDateIso?.let { iso ->
                            runCatching {
                                uploadDate = DateWrapper(
                                    LocalDate.parse(iso).atStartOfDay().atOffset(ZoneOffset.UTC)
                                )
                            }
                        }
                    }
                }
                OggFromWebMWriter(FileStream(parts[0]), out, streamInfo).use { writer ->
                    writer.parseSource()
                    writer.selectTrack(0)
                    writer.build()
                }
            }

            else -> throw UnsupportedOperationException(
                "Unsupported post-processing algorithm: ${record.algorithm}"
            )
        }
    }

    private fun buildForegroundInfo(
        notificationId: Int,
        title: String,
        progressPct: Int,
        indeterminate: Boolean
    ): ForegroundInfo {
        val intent = Intent(applicationContext, DownloadActivity::class.java)
        val pendingIntent = PendingIntentCompat.getActivity(
            applicationContext,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT,
            false
        )
        val notification = NotificationCompat.Builder(
            applicationContext,
            applicationContext.getString(R.string.notification_channel_id)
        )
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progressPct, indeterminate)
            .setContentIntent(pendingIntent)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    private fun postCompletionNotification(notificationId: Int, title: String) {
        val intent = Intent(applicationContext, DownloadActivity::class.java)
        val pendingIntent = PendingIntentCompat.getActivity(
            applicationContext,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT,
            false
        )
        val notification = NotificationCompat.Builder(
            applicationContext,
            applicationContext.getString(R.string.notification_channel_id)
        )
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(applicationContext.getString(R.string.download))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(notificationId, notification)
        }
    }

    private fun mapExceptionToErrorCode(error: Exception): Int {
        return when (error) {
            is UnknownHostException -> DownloadErrorCode.ERROR_UNKNOWN_HOST

            is SocketTimeoutException -> DownloadErrorCode.ERROR_TIMEOUT

            is ConnectException -> DownloadErrorCode.ERROR_CONNECT_HOST

            is SecurityException -> DownloadErrorCode.ERROR_PERMISSION_DENIED

            is IOException -> {
                val msg = error.message.orEmpty().lowercase()
                when {
                    msg.contains("space") || msg.contains("enospc") ->
                        DownloadErrorCode.ERROR_INSUFFICIENT_STORAGE

                    msg.contains("permission") -> DownloadErrorCode.ERROR_PERMISSION_DENIED

                    else -> DownloadErrorCode.ERROR_FILE_CREATION
                }
            }

            else -> DownloadErrorCode.ERROR_UNKNOWN_EXCEPTION
        }
    }

    private class DownloadHttpException(val code: Int) : IOException("HTTP $code")

    companion object {
        private const val TAG = "DownloadWorker"
        const val KEY_DOWNLOAD_ID = "download_id"
    }
}
