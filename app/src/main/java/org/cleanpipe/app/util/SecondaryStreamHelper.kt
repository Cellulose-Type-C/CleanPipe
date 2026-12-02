package org.cleanpipe.app.util

import android.content.Context
import org.cleanpipe.extractor.MediaFormat
import org.cleanpipe.extractor.stream.AudioStream
import org.cleanpipe.extractor.stream.VideoStream

object SecondaryStreamHelper {
    /**
     * Finds an audio stream compatible with the provided video-only stream, so that the two streams
     * can be combined in a single file by the downloader.
     */
    @JvmStatic
    fun getAudioStreamFor(
        context: Context,
        audioStreams: List<AudioStream>,
        videoStream: VideoStream
    ): AudioStream? {
        val comparator = ListHelper.getAudioFormatComparator(context)
        return when (videoStream.format) {
            MediaFormat.WEBM ->
                audioStreams
                    .filter { it.format == MediaFormat.WEBMA || it.format == MediaFormat.WEBMA_OPUS }
                    .maxWithOrNull(comparator)

            MediaFormat.MPEG_4 ->
                audioStreams
                    .filter { it.format == MediaFormat.M4A }
                    .maxWithOrNull(comparator)

            else -> null
        }
    }
}
