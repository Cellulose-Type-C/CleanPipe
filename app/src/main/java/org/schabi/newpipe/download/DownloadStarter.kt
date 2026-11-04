package org.schabi.newpipe.download

import android.content.Context
import org.cleanpipe.ui.downloads.DownloadKind
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.Stream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.SubtitlesStream
import org.schabi.newpipe.streams.io.StoredFileHelper
import us.shandian.giga.get.MissionRecoveryInfo
import us.shandian.giga.postprocessing.Postprocessing
import us.shandian.giga.service.DownloadManagerService

/** What is saved: a stream, and the audio that is merged into it when the stream has none. */
data class DownloadSelection(val stream: Stream, val audio: AudioStream? = null) {
    val kind: DownloadKind
        get() = when (stream) {
            is AudioStream -> DownloadKind.AUDIO
            is SubtitlesStream -> DownloadKind.SUBTITLES
            else -> DownloadKind.VIDEO
        }

    /** The format of the saved file, which is not always the one of the stream. */
    val outputFormat: MediaFormat
        get() = when (stream.format) {
            MediaFormat.TTML -> MediaFormat.SRT
            MediaFormat.WEBMA_OPUS -> MediaFormat.OGG
            else -> stream.format!!
        }

    /** The name of the saved file for [name], with the extension of its format. */
    fun fileName(name: String): String {
        val suffix = outputFormat.suffix
        return if (name.endsWith(".$suffix", true)) name else "$name.$suffix"
    }
}

/** Hands a download to the download service. */
object DownloadStarter {
    fun start(app: Context, info: StreamInfo, selection: DownloadSelection, storage: StoredFileHelper) {
        val stream = selection.stream
        val streams = listOfNotNull(stream, selection.audio)
        var algorithm: String? = null
        var args: Array<String>? = null
        if (selection.audio != null) {
            algorithm = if (stream.format == MediaFormat.MPEG_4) {
                Postprocessing.ALGORITHM_MP4_FROM_DASH_MUXER
            } else {
                Postprocessing.ALGORITHM_WEBM_MUXER
            }
        } else if (stream is AudioStream) {
            algorithm = when (stream.format) {
                MediaFormat.M4A -> Postprocessing.ALGORITHM_M4A_NO_DASH
                MediaFormat.WEBMA_OPUS -> Postprocessing.ALGORITHM_OGG_FROM_WEBM_DEMUXER
                else -> null
            }
        } else if (stream is SubtitlesStream && stream.format == MediaFormat.TTML) {
            algorithm = Postprocessing.ALGORITHM_TTML_CONVERTER
            args = arrayOf(stream.format!!.suffix, "false")
        }
        val kind = when (selection.kind) {
            DownloadKind.VIDEO -> 'v'
            DownloadKind.AUDIO -> 'a'
            DownloadKind.SUBTITLES -> 's'
        }
        DownloadManagerService.startMission(
            app, streams.map { it.content }.toTypedArray(), storage,
            kind, if (kind == 's') 1 else 3, info, algorithm, args, 0, ArrayList(streams.map { MissionRecoveryInfo(it) })
        )
    }
}
