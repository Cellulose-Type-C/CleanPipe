package org.cleanpipe.videopage.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.dash.DefaultDashChunkSource
import androidx.media3.exoplayer.dash.manifest.DashManifest
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleExtractor
import java.io.File
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.services.youtube.YoutubePlayerClient
import org.schabi.newpipe.extractor.services.youtube.YoutubeSafariHls
import org.schabi.newpipe.extractor.services.youtube.dashmanifestcreators.YoutubeOtfDashManifestCreator
import org.schabi.newpipe.extractor.services.youtube.dashmanifestcreators.YoutubePostLiveStreamDvrDashManifestCreator
import org.schabi.newpipe.extractor.services.youtube.dashmanifestcreators.YoutubeProgressiveDashManifestCreator
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.Stream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.SubtitlesStream
import org.schabi.newpipe.extractor.stream.VideoStream

internal class SourceBuildException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Turns a [PlaybackPlan] into a Media3 [MediaSource]. */
@OptIn(UnstableApi::class)
internal class MediaSourceBuilder(context: Context, httpClient: OkHttpClient, userAgent: String) {

    private val appContext = context.applicationContext
    private val http = OkHttpDataSource.Factory(httpClient).setUserAgent(userAgent)

    private val plain: DataSource.Factory = DefaultDataSource.Factory(appContext, http)
    private val cached: DataSource.Factory = cachedFactory(plain)

    // YouTube's /videoplayback endpoint needs its own request style; see YoutubeDataSource.
    private val youtubeDash = cachedFactory(YoutubeDataSource.Factory(http, userAgent, true, true))
    private val youtubeProgressive = cachedFactory(YoutubeDataSource.Factory(http, userAgent, false, true))
    private val youtubeHls = cachedFactory(YoutubeDataSource.Factory(http, userAgent, false, false))
    private val safariHls = cachedFactory(
        OkHttpDataSource.Factory(httpClient)
            .setUserAgent(YoutubePlayerClient.WEB_SAFARI.getUserAgent(null))
            .setDefaultRequestProperties(
                mapOf("Origin" to "https://www.youtube.com", "Referer" to "https://www.youtube.com/")
            )
    )

    init {
        YoutubeProgressiveDashManifestCreator.getCache().setMaximumSize(MAX_MANIFEST_CACHE_SIZE)
        YoutubeOtfDashManifestCreator.getCache().setMaximumSize(MAX_MANIFEST_CACHE_SIZE)
        YoutubePostLiveStreamDvrDashManifestCreator.getCache().setMaximumSize(MAX_MANIFEST_CACHE_SIZE)
    }

    /**
     * Builds the source for [plan]. Only the given [subtitles] are attached: every attached
     * subtitle track is downloaded before playback starts, so the caller passes just what it shows.
     */
    fun build(
        plan: PlaybackPlan,
        metadata: MediaMetadata,
        mediaId: String,
        subtitles: List<SubtitlesStream>
    ): MediaSource {
        val info = plan.info
        plan.live?.let { return buildLive(it, info, metadata, mediaId) }

        val sources = buildList {
            plan.video?.let { add(buildStream(it, info, metadata, mediaId)) }
            plan.audio?.let { add(buildStream(it, info, metadata, mediaId)) }
            if (isEmpty()) throw SourceBuildException("Nothing playable in ${info.url}")
            subtitles.forEach { subtitle -> buildSubtitle(subtitle)?.let(::add) }
        }
        return if (sources.size == 1) {
            sources.single()
        } else {
            MergingMediaSource(true, *sources.toTypedArray())
        }
    }

    private fun item(uri: String, metadata: MediaMetadata, mediaId: String, cacheKey: String?) =
        MediaItem.Builder()
            .setMediaId(mediaId)
            .setUri(uri)
            .setMediaMetadata(metadata)
            .setCustomCacheKey(cacheKey)
            .build()

    private fun buildLive(live: LiveSource, info: StreamInfo, metadata: MediaMetadata, mediaId: String): MediaSource {
        val item = MediaItem.Builder()
            .setMediaId(mediaId)
            .setUri(live.url)
            .setMediaMetadata(metadata)
            .setLiveConfiguration(
                MediaItem.LiveConfiguration.Builder().setTargetOffsetMs(LIVE_EDGE_GAP_MS).build()
            )
            .build()
        return when (live) {
            is LiveSource.Dash -> DashMediaSource.Factory(DefaultDashChunkSource.Factory(plain), plain)
                .apply { if (info.isYoutube) setManifestParser(YoutubeLiveManifestParser()) }
                .createMediaSource(item)
            is LiveSource.Hls -> HlsMediaSource.Factory(
                if (info.videoStreams.any(YoutubeSafariHls::isStream)) safariHls else plain
            )
                .setAllowChunklessPreparation(true)
                .createMediaSource(item)
        }
    }

    private fun buildStream(stream: Stream, info: StreamInfo, metadata: MediaMetadata, mediaId: String): MediaSource {
        val cacheKey = cacheKeyOf(info, stream)
        if (info.isYoutube && YoutubeSafariHls.isStream(stream)) {
            requireUrl(stream)
            return HlsMediaSource.Factory(safariHls)
                .createMediaSource(item(stream.content, metadata, mediaId, cacheKey))
        }
        if (info.isYoutube) return buildYoutubeStream(stream, info, metadata, mediaId, cacheKey)

        return when (stream.deliveryMethod) {
            DeliveryMethod.PROGRESSIVE_HTTP -> {
                requireUrl(stream)
                ProgressiveMediaSource.Factory(cached)
                    .setContinueLoadingCheckIntervalBytes(PROGRESSIVE_LOAD_INTERVAL_BYTES)
                    .createMediaSource(item(stream.content, metadata, mediaId, cacheKey))
            }
            DeliveryMethod.DASH -> {
                val factory = DashMediaSource.Factory(DefaultDashChunkSource.Factory(cached), cached)
                if (stream.isUrl) {
                    factory.createMediaSource(item(stream.content, metadata, mediaId, cacheKey))
                } else {
                    factory.createMediaSource(
                        parseDash(stream.content, stream.manifestUrl.orEmpty()),
                        item(stream.manifestUrl.orEmpty(), metadata, mediaId, cacheKey)
                    )
                }
            }
            DeliveryMethod.HLS -> {
                requireUrl(stream)
                HlsMediaSource.Factory(cached).createMediaSource(item(stream.content, metadata, mediaId, cacheKey))
            }
            else -> throw SourceBuildException("Unsupported delivery method ${stream.deliveryMethod}")
        }
    }

    private fun buildYoutubeStream(
        stream: Stream,
        info: StreamInfo,
        metadata: MediaMetadata,
        mediaId: String,
        cacheKey: String
    ): MediaSource {
        val itag = stream.itagItem
        val manualDash = DashMediaSource.Factory(DefaultDashChunkSource.Factory(youtubeDash), youtubeDash)

        if (info.streamType == StreamType.POST_LIVE_STREAM) {
            // An ended livestream: the content is the last segment, the manifest has to be built.
            requireNotNull(itag) { "Ended livestream without itag" }
            val manifest = runCatching {
                YoutubePostLiveStreamDvrDashManifestCreator.fromPostLiveStreamDvrStreamingUrl(
                    stream.content,
                    itag,
                    itag.targetDurationSec,
                    info.duration
                )
            }.getOrElse { throw SourceBuildException("Could not build the ended livestream manifest", it) }
            return manualDash.createMediaSource(
                parseDash(manifest, stream.content),
                item(stream.content, metadata, mediaId, cacheKey)
            )
        }

        return when (stream.deliveryMethod) {
            DeliveryMethod.PROGRESSIVE_HTTP -> {
                val separateTrack = stream is AudioStream || (stream is VideoStream && stream.isVideoOnly)
                if (separateTrack && itag != null) {
                    // Wrapping single-track streams in a DASH manifest lets the player request
                    // small ranges, which YouTube serves much faster than one long download.
                    runCatching {
                        val manifest = YoutubeProgressiveDashManifestCreator.fromProgressiveStreamingUrl(
                            stream.content,
                            itag,
                            info.duration
                        )
                        manualDash.createMediaSource(
                            parseDash(manifest, stream.content),
                            item(stream.content, metadata, mediaId, cacheKey)
                        )
                    }.getOrNull()?.let { return it }
                }
                ProgressiveMediaSource.Factory(youtubeProgressive)
                    .setContinueLoadingCheckIntervalBytes(PROGRESSIVE_LOAD_INTERVAL_BYTES)
                    .createMediaSource(item(stream.content, metadata, mediaId, cacheKey))
            }
            DeliveryMethod.DASH -> {
                // On-the-fly (OTF) streams: the content is the base URL of the segments.
                requireNotNull(itag) { "OTF stream without itag" }
                val manifest = runCatching {
                    YoutubeOtfDashManifestCreator.fromOtfStreamingUrl(stream.content, itag, info.duration)
                }.getOrElse { throw SourceBuildException("Could not build the OTF manifest", it) }
                manualDash.createMediaSource(
                    parseDash(manifest, stream.content),
                    item(stream.content, metadata, mediaId, cacheKey)
                )
            }
            DeliveryMethod.HLS -> HlsMediaSource.Factory(youtubeHls)
                .createMediaSource(item(stream.content, metadata, mediaId, cacheKey))
            else -> throw SourceBuildException("Unsupported YouTube delivery method ${stream.deliveryMethod}")
        }
    }

    /**
     * Sideloaded subtitles are parsed while they are extracted, the way Media3's own
     * DefaultMediaSourceFactory does it, so no legacy subtitle decoding is needed.
     */
    private fun buildSubtitle(subtitle: SubtitlesStream): MediaSource? {
        val mimeType = subtitle.format?.mimeType ?: return null
        val format = Format.Builder()
            .setId("${subtitle.languageTag}:${subtitle.isAutoGenerated}")
            .setSampleMimeType(mimeType)
            .setLanguage(subtitle.languageTag)
            .setLabel(subtitle.displayLanguageName)
            .setRoleFlags(if (subtitle.isAutoGenerated) C.ROLE_FLAG_DESCRIBES_MUSIC_AND_SOUND else C.ROLE_FLAG_CAPTION)
            .build()
        val parserFactory = DefaultSubtitleParserFactory()
        if (!parserFactory.supportsFormat(format)) return null
        val extractors = ExtractorsFactory { arrayOf(SubtitleExtractor(parserFactory.create(format), format)) }
        return ProgressiveMediaSource.Factory(cached, extractors)
            .createMediaSource(MediaItem.fromUri(subtitle.content))
    }

    private fun parseDash(manifest: String, uri: String): DashManifest =
        DashManifestParser().parse(Uri.parse(uri), manifest.byteInputStream())

    private fun requireUrl(stream: Stream) {
        if (!stream.isUrl || stream.content.isNullOrEmpty()) {
            throw SourceBuildException("Stream content is not a URL")
        }
    }

    /**
     * The cache is read-only: streaming used to be written through it, which put ~0.6 MB/s of
     * cache writes, per-span index updates and LRU eviction on the same flash as the database
     * and the downloads, and showed up as playback hitches. Reopening a video still serves
     * whatever spans are cached, from keys that outlive the expiring URLs.
     */
    private fun cachedFactory(upstream: DataSource.Factory): DataSource.Factory = CacheDataSource.Factory()
        .setCache(cache(appContext))
        .setCacheWriteDataSinkFactory(null)
        .setUpstreamDataSourceFactory(upstream)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    private val StreamInfo.isYoutube get() = serviceId == ServiceList.YouTube.serviceId

    companion object {
        private const val LIVE_EDGE_GAP_MS = 10_000L
        private const val MAX_MANIFEST_CACHE_SIZE = 500
        private const val PROGRESSIVE_LOAD_INTERVAL_BYTES = 256 * 1024
        private const val CACHE_DIR = "videopage-media"
        private const val CACHE_SIZE_BYTES = 128L * 1024 * 1024

        @Volatile
        private var cache: SimpleCache? = null

        /** One cache per process: two SimpleCache instances may not share a folder. */
        private fun cache(context: Context): SimpleCache = cache ?: synchronized(this) {
            cache ?: SimpleCache(
                File(context.externalCacheDir ?: context.cacheDir, CACHE_DIR),
                LeastRecentlyUsedCacheEvictor(CACHE_SIZE_BYTES),
                StandaloneDatabaseProvider(context)
            ).also { cache = it }
        }

        /**
         * A cache key that stays the same when only the (expiring) URL changes, so reopening a
         * video reuses what was already downloaded.
         */
        fun cacheKeyOf(info: StreamInfo, stream: Stream): String = buildString {
            append(info.serviceId).append(' ').append(info.id).append(' ').append(stream.id)
            stream.format?.let { append(' ').append(it.getName()) }
            when (stream) {
                is VideoStream -> append(' ').append(stream.resolution).append(' ').append(stream.isVideoOnly)
                is AudioStream -> {
                    append(' ').append(stream.averageBitrate)
                    stream.audioTrackId?.let { append(' ').append(it) }
                }
            }
        }
    }
}
