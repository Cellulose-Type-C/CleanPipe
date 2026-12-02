package org.cleanpipe.app.download

import android.content.Context
import org.cleanpipe.app.streams.io.StoredFileHelper
import org.cleanpipe.extractor.MediaFormat
import org.cleanpipe.extractor.stream.AudioStream
import org.cleanpipe.extractor.stream.Stream
import org.cleanpipe.extractor.stream.StreamInfo
import org.cleanpipe.extractor.stream.SubtitlesStream
import org.cleanpipe.ui.downloads.DownloadKind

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

/** Hands a download to the WorkManager download coordinator. */
object DownloadStarter {
    fun start(
        app: Context,
        info: StreamInfo,
        selection: DownloadSelection,
        storage: StoredFileHelper
    ): String {
        val stream = selection.stream
        var algorithm: String? = null
        var args: Array<String>? = null
        if (selection.audio != null) {
            algorithm = if (stream.format == MediaFormat.MPEG_4) {
                DownloadAlgorithms.MP4_FROM_DASH_MUXER
            } else {
                DownloadAlgorithms.WEBM_MUXER
            }
        } else if (stream is AudioStream) {
            algorithm = when (stream.format) {
                MediaFormat.M4A -> DownloadAlgorithms.M4A_NO_DASH
                MediaFormat.WEBMA_OPUS -> DownloadAlgorithms.OGG_FROM_WEBM_DEMUXER
                else -> null
            }
        } else if (stream is SubtitlesStream && stream.format == MediaFormat.TTML) {
            algorithm = DownloadAlgorithms.TTML_CONVERTER
            args = arrayOf(stream.format!!.suffix, "false")
        }
        return DownloadCoordinator.enqueue(app, info, selection, storage, algorithm, args)
    }
}
