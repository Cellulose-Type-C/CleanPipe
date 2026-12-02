package org.cleanpipe.videopage.playback

import org.cleanpipe.extractor.MediaFormat
import org.cleanpipe.extractor.ServiceList
import org.cleanpipe.extractor.stream.AudioStream
import org.cleanpipe.extractor.stream.AudioTrackType
import org.cleanpipe.extractor.stream.DeliveryMethod
import org.cleanpipe.extractor.stream.Stream
import org.cleanpipe.extractor.stream.StreamInfo
import org.cleanpipe.extractor.stream.StreamType
import org.cleanpipe.extractor.stream.SubtitlesStream
import org.cleanpipe.extractor.stream.VideoStream

/** One entry of the quality menu. */
internal data class QualityOption(val label: String, val stream: VideoStream)

internal sealed interface LiveSource {
    val url: String

    data class Dash(override val url: String) : LiveSource
    data class Hls(override val url: String) : LiveSource
}

/** The streams chosen to play a [StreamInfo], plus what the menus can offer. */
internal data class PlaybackPlan(
    val info: StreamInfo,
    val video: VideoStream?,
    /** Separate audio, used with video-only streams and for audio-only content. */
    val audio: AudioStream?,
    val subtitles: List<SubtitlesStream>,
    val qualities: List<QualityOption>,
    /** Label of [video] in [qualities], or null for live and audio-only content. */
    val selectedQuality: String?,
    /** Whether the quality was picked by the user rather than from the defaults. */
    val qualityChosenByUser: Boolean,
    val live: LiveSource?
) {
    val isPlayable: Boolean get() = live != null || video != null || audio != null
}

internal data class SelectionPreferences(
    /** Like "720p60"; null means the best available. */
    val preferredResolution: String?,
    val preferredFormat: MediaFormat?,
    val showHigherResolutions: Boolean
)

/**
 * Picks the streams to play. The rules follow what users of the old player are used to: the
 * preferred resolution (or the closest one below it), video-only streams merged with the best
 * audio track, and the preferred container when two streams have the same resolution.
 */
internal object StreamSelector {

    fun select(
        info: StreamInfo,
        preferences: SelectionPreferences,
        requestedQuality: String? = null,
        audioOnly: Boolean = false
    ): PlaybackPlan {
        val subtitles = selectSubtitles(info.subtitles)

        if (info.streamType == StreamType.LIVE_STREAM || info.streamType == StreamType.AUDIO_LIVE_STREAM) {
            val live = when {
                info.dashMpdUrl.isNotEmpty() -> LiveSource.Dash(info.dashMpdUrl)
                info.hlsUrl.isNotEmpty() -> LiveSource.Hls(info.hlsUrl)
                else -> null
            }
            if (live != null) {
                return PlaybackPlan(info, null, null, subtitles, emptyList(), null, false, live)
            }
        }

        val qualities = sortedVideoStreams(info, preferences)
            .map { QualityOption(it.resolution, it) }
        val chosen = requestedQuality?.let { label -> qualities.firstOrNull { it.label == label } }
        val dedicatedAudio = bestAudio(info.audioStreams, info.serviceId)
        val video = when {
            audioOnly && dedicatedAudio != null -> null
            audioOnly -> qualities.lastOrNull { !it.stream.isVideoOnly }?.stream ?: defaultVideo(qualities, preferences)
            else -> chosen?.stream ?: defaultVideo(qualities, preferences)
        }
        val audio = dedicatedAudio
            ?.takeIf { video == null || video.isVideoOnly }

        return PlaybackPlan(
            info = info,
            video = video,
            audio = audio,
            subtitles = subtitles,
            qualities = qualities,
            selectedQuality = video?.resolution,
            qualityChosenByUser = chosen != null && !audioOnly,
            live = null
        )
    }

    private fun sortedVideoStreams(info: StreamInfo, preferences: SelectionPreferences): List<VideoStream> {
        // Video-only streams come last, so they win over muxed ones at the same resolution.
        val candidates = (playable(info.videoStreams, info.serviceId) + playable(info.videoOnlyStreams, info.serviceId))
            .filter { preferences.showHigherResolutions || stripFrameRate(it.resolution) !in HIGH_RESOLUTIONS }

        // One stream per resolution. Without a preferred container, MP4 (H.264) beats WebM (VP9):
        // phones decode H.264 in hardware, while many cheaper ones decode VP9 in software and stutter.
        val byResolution = candidates.groupBy { it.resolution }.mapValues { (_, streams) ->
            streams.maxWith(
                compareBy<VideoStream> { it.format == preferences.preferredFormat && preferences.preferredFormat != null }
                    .thenBy { it.isVideoOnly }
                    .thenBy { VIDEO_FORMAT_RANKING.indexOf(it.format) }
            )
        }

        return byResolution.values.sortedWith(
            compareByDescending<VideoStream> { resolutionRank(it.resolution) }
                .thenByDescending { VIDEO_FORMAT_RANKING.indexOf(it.format) }
        )
    }

    private fun defaultVideo(qualities: List<QualityOption>, preferences: SelectionPreferences): VideoStream? {
        if (qualities.isEmpty()) return null
        val target = preferences.preferredResolution ?: return qualities.first().stream
        val targetNoFps = stripFrameRate(target)

        qualities.firstOrNull { it.label == target }?.let { return it.stream }
        qualities.firstOrNull { stripFrameRate(it.label) == targetNoFps }?.let { return it.stream }
        // Nothing at the preferred resolution: take the closest one below it, else the lowest.
        return qualities.firstOrNull { resolutionRank(stripFrameRate(it.label)) < resolutionRank(targetNoFps) }?.stream
            ?: qualities.last().stream
    }

    private fun bestAudio(streams: List<AudioStream>?, serviceId: Int): AudioStream? {
        val usable = playable(streams, serviceId)
        if (usable.isEmpty()) return null
        return usable.maxWithOrNull(
            // Streams without a track type are the only track there is, so rank them as original.
            compareBy<AudioStream> { AUDIO_TRACK_RANKING.indexOf(it.audioTrackType ?: AudioTrackType.ORIGINAL) }
                .thenBy { AUDIO_FORMAT_RANKING.indexOf(it.format) }
                .thenBy { it.averageBitrate }
        )
    }

    /**
     * One subtitle stream per language (and per auto-generated flag), in a format the player can
     * parse. YouTube offers each track in several formats; WebVTT is the most reliable.
     */
    private fun selectSubtitles(streams: List<SubtitlesStream>?): List<SubtitlesStream> {
        if (streams.isNullOrEmpty()) return emptyList()
        return streams
            .filter { it.isUrl && it.deliveryMethod != DeliveryMethod.TORRENT && it.format in SUBTITLE_FORMATS }
            .groupBy { it.languageTag to it.isAutoGenerated }
            .values
            .map { group -> group.minBy { SUBTITLE_FORMATS.indexOf(it.format) } }
    }

    private fun <S : Stream> playable(streams: List<S>?, serviceId: Int): List<S> {
        if (streams == null) return emptyList()
        val isYoutube = serviceId == ServiceList.YouTube.serviceId
        return streams.filter { stream ->
            stream.deliveryMethod != DeliveryMethod.TORRENT &&
                stream.deliveryMethod != DeliveryMethod.SS &&
                !(stream.deliveryMethod == DeliveryMethod.HLS && stream.format == MediaFormat.OPUS) &&
                // Non-URL content is only supported where we know how to build a manifest for it.
                (stream.isUrl || isYoutube || stream.deliveryMethod == DeliveryMethod.DASH) &&
                (!isYoutube || stream.itagItem == null || stream.itagItem!!.id in SUPPORTED_ITAGS)
        }
    }

    /** "720p" -> 720, "720p60" -> 721, so higher frame rates sort just above the same height. */
    fun resolutionRank(resolution: String): Int = resolution
        .replace(FRAME_RATE_SUFFIX_ZERO, "1")
        .replace(NON_DIGITS, "")
        .toIntOrNull() ?: 0

    private fun stripFrameRate(resolution: String) = resolution.replace(FRAME_RATE_SUFFIX, "p")

    private val FRAME_RATE_SUFFIX_ZERO = Regex("0p\\d+$")
    private val FRAME_RATE_SUFFIX = Regex("p\\d+$")
    private val NON_DIGITS = Regex("[^\\d]")

    private val HIGH_RESOLUTIONS = setOf("1440p", "2160p")

    // Lowest to highest preference.
    private val VIDEO_FORMAT_RANKING = listOf(MediaFormat.v3GPP, MediaFormat.WEBM, MediaFormat.MPEG_4)
    private val AUDIO_FORMAT_RANKING = listOf(MediaFormat.MP3, MediaFormat.WEBMA, MediaFormat.M4A)
    private val AUDIO_TRACK_RANKING = listOf(
        AudioTrackType.DESCRIPTIVE,
        AudioTrackType.SECONDARY,
        AudioTrackType.DUBBED,
        AudioTrackType.ORIGINAL
    )

    // Most to least preferred.
    private val SUBTITLE_FORMATS = listOf(MediaFormat.VTT, MediaFormat.TTML, MediaFormat.SRT)

    /** YouTube itags the player can handle; others are dropped before selection. */
    private val SUPPORTED_ITAGS = setOf(
        17, 36, // 3GPP
        18, 34, 35, 59, 78, 22, 37, 38, // MPEG-4
        43, 44, 45, 46, // WebM
        171, 172, 139, 140, 141, 249, 250, 251, // audio
        160, 133, 134, 135, 212, 136, 298, 137, 299, 266, // video-only MPEG-4
        278, 242, 243, 244, 245, 246, 247, 248, 271, 272, 302, 303, 308, 313, 315 // video-only WebM
    )
}
