package org.cleanpipe.desktop.downloads

import java.awt.Desktop
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import okhttp3.Request
import org.cleanpipe.desktop.data.DesktopDatabase
import org.cleanpipe.desktop.data.DesktopMetadataCache
import org.cleanpipe.desktop.data.DesktopSettingsStore
import org.cleanpipe.desktop.data.StoredDownload
import org.cleanpipe.desktop.network.DesktopDownloader
import org.cleanpipe.ui.downloads.DownloadAction
import org.cleanpipe.ui.downloads.DownloadChoice
import org.cleanpipe.ui.downloads.DownloadFooterState
import org.cleanpipe.ui.downloads.DownloadKind
import org.cleanpipe.ui.downloads.DownloadSetupState
import org.cleanpipe.ui.downloads.DownloadStatus
import org.cleanpipe.ui.downloads.DownloadsState
import org.cleanpipe.ui.downloads.FooterPhase
import org.cleanpipe.ui.platform.PlatformContext
import org.cleanpipe.ui.platform.PlatformLog
import org.cleanpipe.ui.platform.copyToClipboard
import org.cleanpipe.ui.platform.showToast
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.SubtitlesStream
import org.schabi.newpipe.extractor.stream.VideoStream

internal class DesktopDownloadManager(
    private val db: DesktopDatabase,
    private val settings: DesktopSettingsStore,
    private val metadata: DesktopMetadataCache
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()

    private val _setupState = MutableStateFlow<DownloadSetupState?>(null)
    val setupState: StateFlow<DownloadSetupState?> = _setupState.asStateFlow()

    private var setupTarget: Pair<Int, String>? = null
    private var setupInfo: StreamInfo? = null
    private var resolvedOptions: Map<Int, ResolvedOption> = emptyMap()

    val downloadsState: StateFlow<DownloadsState> = db.observeDownloads()
        .map { list -> DownloadsState(rows = list.map(StoredDownload::toRow), loading = false) }
        .stateIn(scope, SharingStarted.Eagerly, DownloadsState(loading = true))

    private val _footerState = MutableStateFlow<DownloadFooterState?>(null)
    val footerState: StateFlow<DownloadFooterState?> = _footerState.asStateFlow()

    private sealed interface ResolvedOption {
        data class Video(val stream: VideoStream, val audio: AudioStream?) : ResolvedOption
        data class Audio(val stream: AudioStream) : ResolvedOption
        data class Subtitle(val stream: SubtitlesStream) : ResolvedOption
    }

    fun openSetup(serviceId: Int, url: String, titleHint: String = "") {
        setupTarget = serviceId to url
        setupInfo = null
        resolvedOptions = emptyMap()
        _setupState.value = DownloadSetupState(title = titleHint, loading = true)
        scope.launch {
            runCatching { metadata.getStreamInfo(serviceId, url) }
                .onSuccess { info ->
                    if (setupTarget != serviceId to url) return@onSuccess
                    setupInfo = info
                    val (choices, map) = buildChoices(info)
                    resolvedOptions = map
                    _setupState.value = DownloadSetupState(
                        title = info.name.ifBlank { titleHint },
                        choices = choices,
                        loading = false,
                        error = choices.isEmpty()
                    )
                }
                .onFailure {
                    if (setupTarget == serviceId to url) {
                        _setupState.value = DownloadSetupState(title = titleHint, loading = false, error = true)
                    }
                }
        }
    }

    fun openSetup(info: StreamInfo) {
        setupTarget = info.serviceId to info.url
        setupInfo = info
        val (choices, map) = buildChoices(info)
        resolvedOptions = map
        _setupState.value = DownloadSetupState(
            title = info.name,
            choices = choices,
            loading = false,
            error = choices.isEmpty()
        )
    }

    fun retrySetup() {
        val target = setupTarget ?: return
        openSetup(target.first, target.second, _setupState.value?.title.orEmpty())
    }

    fun closeSetup() {
        setupTarget = null
        setupInfo = null
        resolvedOptions = emptyMap()
        _setupState.value = null
    }

    fun startSelected(choiceId: Int, fileNameInput: String) {
        val info = setupInfo ?: return
        val option = resolvedOptions[choiceId] ?: return
        val cleanName = sanitizeFileName(fileNameInput.ifBlank { info.name }.trim())
        val dir = File(settings.current.downloadDirectory).apply { mkdirs() }

        val record = when (option) {
            is ResolvedOption.Video -> {
                val ext = if (option.audio != null && option.stream.isVideoOnly) {
                    if (option.stream.format?.suffix == "webm" && option.audio.format?.suffix == "webm") "mkv" else "mp4"
                } else {
                    option.stream.format?.suffix ?: "mp4"
                }
                val file = uniqueFile(dir, cleanName, ext)
                StoredDownload(
                    id = UUID.randomUUID().toString(),
                    name = file.name,
                    kind = DownloadKind.VIDEO,
                    videoUrl = info.url,
                    mediaUrl = option.stream.content,
                    secondaryMediaUrl = option.audio?.takeIf { option.stream.isVideoOnly }?.content,
                    filePath = file.absolutePath,
                    status = DownloadStatus.WAITING,
                    progress = 0f,
                    downloadedBytes = 0L,
                    totalBytes = 0L
                )
            }
            is ResolvedOption.Audio -> {
                val ext = option.stream.format?.suffix ?: "m4a"
                val file = uniqueFile(dir, cleanName, ext)
                StoredDownload(
                    id = UUID.randomUUID().toString(),
                    name = file.name,
                    kind = DownloadKind.AUDIO,
                    videoUrl = info.url,
                    mediaUrl = option.stream.content,
                    filePath = file.absolutePath,
                    status = DownloadStatus.WAITING,
                    progress = 0f,
                    downloadedBytes = 0L,
                    totalBytes = 0L
                )
            }
            is ResolvedOption.Subtitle -> {
                val ext = option.stream.format?.suffix ?: "vtt"
                val file = uniqueFile(dir, cleanName, ext)
                StoredDownload(
                    id = UUID.randomUUID().toString(),
                    name = file.name,
                    kind = DownloadKind.SUBTITLES,
                    videoUrl = info.url,
                    mediaUrl = option.stream.content,
                    filePath = file.absolutePath,
                    status = DownloadStatus.WAITING,
                    progress = 0f,
                    downloadedBytes = 0L,
                    totalBytes = 0L
                )
            }
        }
        closeSetup()
        enqueueAndRun(record)
    }

    fun handleAction(context: PlatformContext, id: String, action: DownloadAction) {
        val item = db.listDownloads().firstOrNull { it.id == id } ?: return
        when (action) {
            DownloadAction.TOGGLE -> {
                if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.WAITING) {
                    jobs.remove(id)?.cancel()
                    db.upsertDownload(item.copy(status = DownloadStatus.PAUSED))
                } else {
                    enqueueAndRun(item.copy(status = DownloadStatus.WAITING, error = null))
                }
            }
            DownloadAction.RETRY -> {
                enqueueAndRun(item.copy(status = DownloadStatus.WAITING, error = null, progress = 0f, downloadedBytes = 0L))
            }
            DownloadAction.OPEN -> {
                val file = File(item.filePath)
                if (!file.exists()) {
                    showToast(context, "File no longer exists")
                    return
                }
                runCatching {
                    if (Desktop.isDesktopSupported()) {
                        Desktop.getDesktop().open(file)
                    } else {
                        ProcessBuilder("xdg-open", file.absolutePath).start()
                    }
                }.onFailure {
                    runCatching { ProcessBuilder("xdg-open", file.absolutePath).start() }
                        .onFailure { err -> showToast(context, err.message ?: "Could not open file") }
                }
            }
            DownloadAction.SHARE -> {
                copyToClipboard(context, "File path", item.filePath)
                showToast(context, "Copied file path: ${item.filePath}")
            }
            DownloadAction.REMOVE -> {
                jobs.remove(id)?.cancel()
                db.deleteDownloadRecord(id)
            }
            DownloadAction.DELETE -> {
                jobs.remove(id)?.cancel()
                runCatching { File(item.filePath).delete() }
                db.deleteDownloadRecord(id)
            }
        }
    }

    fun dismissFooter() {
        _footerState.value = null
    }

    private fun enqueueAndRun(record: StoredDownload) {
        db.upsertDownload(record)
        jobs[record.id]?.cancel()
        jobs[record.id] = scope.launch {
            var current = record.copy(status = DownloadStatus.DOWNLOADING, error = null)
            db.upsertDownload(current)
            _footerState.value = DownloadFooterState(FooterPhase.DOWNLOADING, current.name, "", 0f)
            try {
                val targetFile = File(current.filePath)
                targetFile.parentFile?.mkdirs()

                if (current.secondaryMediaUrl == null) {
                    val temp = File(targetFile.parentFile, "${targetFile.name}.part")
                    downloadFile(current.mediaUrl, temp) { done, total ->
                        val frac = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null
                        current = current.copy(downloadedBytes = done, totalBytes = total, progress = frac)
                        db.upsertDownload(current)
                        _footerState.value = DownloadFooterState(FooterPhase.DOWNLOADING, current.name, current.toRow().size, frac)
                    }
                    if (!temp.renameTo(targetFile)) {
                        temp.copyTo(targetFile, overwrite = true)
                        temp.delete()
                    }
                } else {
                    val videoPart = File(targetFile.parentFile, "${targetFile.name}.v.part")
                    val audioPart = File(targetFile.parentFile, "${targetFile.name}.a.part")
                    try {
                        downloadFile(current.mediaUrl, videoPart) { done, total ->
                            val frac = if (total > 0) (done.toFloat() / total * 0.8f).coerceIn(0f, 0.8f) else null
                            current = current.copy(downloadedBytes = done, totalBytes = total, progress = frac)
                            db.upsertDownload(current)
                            _footerState.value = DownloadFooterState(FooterPhase.DOWNLOADING, current.name, current.toRow().size, frac)
                        }
                        downloadFile(current.secondaryMediaUrl!!, audioPart) { done, total ->
                            val frac = if (total > 0) (0.8f + done.toFloat() / total * 0.18f).coerceIn(0.8f, 0.98f) else null
                            current = current.copy(progress = frac)
                            db.upsertDownload(current)
                            _footerState.value = DownloadFooterState(FooterPhase.DOWNLOADING, current.name, "Audio...", frac)
                        }
                        current = current.copy(status = DownloadStatus.PROCESSING, progress = null)
                        db.upsertDownload(current)
                        _footerState.value = DownloadFooterState(FooterPhase.PROCESSING, current.name)
                        muxWithFfmpeg(videoPart, audioPart, targetFile)
                    } finally {
                        videoPart.delete()
                        audioPart.delete()
                    }
                }

                val finalSize = targetFile.length()
                val done = current.copy(
                    status = DownloadStatus.COMPLETED,
                    progress = 1f,
                    downloadedBytes = finalSize,
                    totalBytes = finalSize
                )
                db.upsertDownload(done)
                _footerState.value = DownloadFooterState(FooterPhase.DONE, done.name)
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                PlatformLog.w(TAG, "Download failed for ${record.name}", e)
                val failed = current.copy(status = DownloadStatus.FAILED, error = e.message ?: "Download failed")
                db.upsertDownload(failed)
                _footerState.value = DownloadFooterState(FooterPhase.FAILED, failed.name, message = failed.error)
            } finally {
                jobs.remove(record.id)
            }
        }
    }

    private fun downloadFile(url: String, dest: File, onProgress: (Long, Long) -> Unit) {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", DesktopDownloader.USER_AGENT)
            .header("Referer", "https://www.youtube.com/")
            .build()
        DesktopDownloader.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            val body = resp.body
            val total = body.contentLength()
            body.byteStream().use { input ->
                FileOutputStream(dest).use { output ->
                    val buf = ByteArray(64 * 1024)
                    var readTotal = 0L
                    var lastEmit = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        readTotal += n
                        val now = System.currentTimeMillis()
                        if (now - lastEmit > 250L) {
                            lastEmit = now
                            onProgress(readTotal, total)
                        }
                    }
                    onProgress(readTotal, total.takeIf { it > 0 } ?: readTotal)
                }
            }
        }
    }

    private fun muxWithFfmpeg(videoFile: File, audioFile: File, outputFile: File) {
        val ffmpeg = listOf("/usr/sbin/ffmpeg", "/usr/bin/ffmpeg", "ffmpeg").firstOrNull { path ->
            path == "ffmpeg" || File(path).canExecute()
        } ?: error("ffmpeg binary not found")
        val process = ProcessBuilder(
            ffmpeg, "-y",
            "-i", videoFile.absolutePath,
            "-i", audioFile.absolutePath,
            "-c", "copy",
            outputFile.absolutePath
        ).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        val exit = process.waitFor()
        if (exit != 0) {
            outputFile.delete()
            error("ffmpeg mux failed (exit $exit): ${output.takeLast(300)}")
        }
    }

    private fun buildChoices(info: StreamInfo): Pair<List<DownloadChoice>, Map<Int, ResolvedOption>> {
        val choices = mutableListOf<DownloadChoice>()
        val map = LinkedHashMap<Int, ResolvedOption>()
        var nextId = 1

        val bestAudio = info.audioStreams.filter { it.isUrl }.maxByOrNull { it.averageBitrate }
        val videos = (info.videoStreams + info.videoOnlyStreams)
            .filter { it.isUrl }
            .distinctBy { "${it.resolution}:${it.format?.name}:${it.isVideoOnly}" }
            .sortedByDescending { it.resolution.replace(Regex("[^\\d]"), "").toIntOrNull() ?: 0 }

        for (v in videos) {
            val id = nextId++
            val audioForVideo = bestAudio.takeIf { v.isVideoOnly }
            val estSize = estimateSize(info.duration, v.bitrate + (audioForVideo?.averageBitrate ?: 0))
            choices += DownloadChoice(
                id = id,
                kind = DownloadKind.VIDEO,
                title = "${v.resolution} (${v.format?.name ?: "MP4"})",
                detail = if (v.isVideoOnly) "Muxed with best audio" else "Direct muxed stream",
                size = estSize
            )
            map[id] = ResolvedOption.Video(v, audioForVideo)
        }

        for (a in info.audioStreams.filter { it.isUrl }.sortedByDescending { it.averageBitrate }) {
            val id = nextId++
            choices += DownloadChoice(
                id = id,
                kind = DownloadKind.AUDIO,
                title = "${a.format?.name ?: "AUDIO"} · ${a.averageBitrate} kbps",
                detail = a.audioTrackName ?: a.audioLocale?.displayLanguage.orEmpty().ifBlank { "Audio" },
                size = estimateSize(info.duration, a.averageBitrate * 1000)
            )
            map[id] = ResolvedOption.Audio(a)
        }

        for (s in info.subtitles.filter { it.isUrl }) {
            val id = nextId++
            choices += DownloadChoice(
                id = id,
                kind = DownloadKind.SUBTITLES,
                title = "${s.displayLanguageName} (${s.format?.name ?: "VTT"})",
                detail = if (s.isAutoGenerated) "Auto-generated" else "Manual captions"
            )
            map[id] = ResolvedOption.Subtitle(s)
        }

        return choices to map
    }

    private fun estimateSize(durationSec: Long, bitsPerSec: Int): String {
        if (durationSec <= 0 || bitsPerSec <= 0) return ""
        val bytes = (durationSec * bitsPerSec.toLong()) / 8L
        return if (bytes > 0) "~${formatApproxSize(bytes)}" else ""
    }

    private fun formatApproxSize(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) "%.1f GB".format(mb / 1024.0) else "%.0f MB".format(mb)
    }

    private fun sanitizeFileName(raw: String): String =
        raw.replace(Regex("""[/\\?%*:|"<>]"""), "_").take(120).ifBlank { "video" }

    private fun uniqueFile(dir: File, base: String, ext: String): File {
        var candidate = File(dir, "$base.$ext")
        var n = 1
        while (candidate.exists()) {
            candidate = File(dir, "$base ($n).$ext")
            n++
        }
        return candidate
    }

    private companion object {
        const val TAG = "DesktopDownloads"
    }
}
