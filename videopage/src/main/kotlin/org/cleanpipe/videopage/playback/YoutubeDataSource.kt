package org.cleanpipe.videopage.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.extractor.services.youtube.YoutubePlayerClient

/**
 * Wraps an [HttpDataSource] so requests to YouTube's `/videoplayback` endpoint look like the ones
 * YouTube's own clients make, which avoids throttling and 403s:
 *
 * - every request is a POST with the body `x\0`,
 * - a request counter is appended as `&rn=`,
 * - byte ranges are sent as a `&range=` URL parameter instead of a `Range` header (when enabled),
 * - web client URLs get the browser's Origin/Referer/Sec-Fetch headers,
 * - visionOS client URLs get the visionOS user agent.
 *
 * Any other URL (manifests, subtitles, thumbnails) passes through unchanged.
 */
@OptIn(UnstableApi::class)
internal class YoutubeDataSource(
    private val upstream: HttpDataSource,
    private val userAgent: String,
    private val useRangeParameter: Boolean,
    private val useRequestNumber: Boolean
) : DataSource by upstream {

    private var requestNumber = 0L

    override fun open(dataSpec: DataSpec): Long {
        if (dataSpec.uri.path?.startsWith(VIDEO_PLAYBACK_PATH) != true) {
            return upstream.open(dataSpec)
        }

        var url = dataSpec.uri.toString()
        if (useRequestNumber && !url.contains(RN_PARAMETER)) {
            url += RN_PARAMETER + requestNumber++
        }

        var position = dataSpec.position
        var length = dataSpec.length
        if (useRangeParameter && (position != 0L || length != C.LENGTH_UNSET.toLong())) {
            url += "&range=$position-" + if (length != C.LENGTH_UNSET.toLong()) position + length - 1 else ""
            // The range now lives in the URL, so no Range header must be sent on top of it.
            position = 0
            length = C.LENGTH_UNSET.toLong()
        }

        val headers = HashMap(dataSpec.httpRequestHeaders)
        headers["TE"] = "trailers"
        if (YoutubeParsingHelper.isWebStreamingUrl(url)) {
            headers["Origin"] = YOUTUBE_BASE_URL
            headers["Referer"] = YOUTUBE_BASE_URL
            headers["Sec-Fetch-Dest"] = "empty"
            headers["Sec-Fetch-Mode"] = "cors"
            headers["Sec-Fetch-Site"] = "cross-site"
        }
        // The streaming URLs of a client are requested with the user agent of that client, except
        // for the browsers, which use the one of the application
        val client = YoutubePlayerClient.ofStreamingUrl(url).orElse(null)
        headers["User-Agent"] = if (client != null && !client.usesBrowserUserAgent()) {
            client.getUserAgent(null)
        } else {
            userAgent
        }

        val rewritten = dataSpec.buildUpon()
            .setUri(url)
            .setPosition(position)
            .setLength(length)
            .setHttpMethod(DataSpec.HTTP_METHOD_POST)
            .setHttpBody(POST_BODY)
            .setHttpRequestHeaders(headers)
            .build()
        // When the range moved into the URL, the server answers with exactly the requested bytes,
        // so the length it reports is the length the caller asked for.
        return upstream.open(rewritten)
    }

    class Factory(
        private val upstreamFactory: HttpDataSource.Factory,
        private val userAgent: String,
        private val useRangeParameter: Boolean,
        private val useRequestNumber: Boolean
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = YoutubeDataSource(
            upstreamFactory.createDataSource(),
            userAgent,
            useRangeParameter,
            useRequestNumber
        )
    }

    private companion object {
        const val VIDEO_PLAYBACK_PATH = "/videoplayback"
        const val RN_PARAMETER = "&rn="
        const val YOUTUBE_BASE_URL = "https://www.youtube.com"
        val POST_BODY = byteArrayOf(0x78, 0)
    }
}
