package org.schabi.newpipe

import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.schabi.newpipe.extractor.exceptions.ParsingException

/**
 * Keeps the YouTube extractor up to date with what YouTube changes, by giving it the document
 * which is published at [url]: the versions of the player clients it pretends to be, and which of
 * them are used. See `YoutubeRemoteConfig` in the extractor for what it says and how to publish
 * it.
 *
 * The last valid document is kept, and given to the extractor at each start, so that a failure to
 * download a newer one costs nothing. Nothing is downloaded if [url] is blank, in which case the
 * extractor uses the values it was built with.
 *
 * @param url where the document is published, which must be an HTTPS address
 * @param minimumIntervalMillis how long to wait before looking for a newer document again
 * @param now the current time in milliseconds since the epoch
 * @param fetch downloads the document at an address
 * @param apply gives a document to the extractor, and tells whether it is in use now, which it is
 * not if it is not newer than the one in use. It throws if the document is not valid.
 * @param onProblem tells what went wrong, which is never fatal
 */
class YoutubeRemoteConfigUpdater(
    private val storage: Storage,
    private val url: String,
    private val minimumIntervalMillis: Long,
    private val now: () -> Long,
    private val fetch: (String) -> String,
    private val apply: (String) -> Boolean,
    private val onProblem: (String, Throwable) -> Unit
) {

    /** Where the document and the time it was looked for are kept. */
    interface Storage {
        fun loadDocument(): String?
        fun saveDocument(document: String)
        fun clearDocument()

        /** The time of the last successful look for a document, or 0. */
        fun loadCheckedAt(): Long
        fun saveCheckedAt(millis: Long)
    }

    /**
     * Gives the extractor the document which was kept. It is quick and does not use the network,
     * so it can be done before the first extraction.
     */
    fun applyKept() {
        val document = storage.loadDocument() ?: return
        try {
            apply(document)
        } catch (e: ParsingException) {
            // Not valid for this version of the extractor, for instance after a downgrade
            onProblem("The kept YouTube remote config is not valid, dropping it", e)
            storage.clearDocument()
        }
    }

    /**
     * Downloads the document if it is time to, and keeps it if the extractor takes it. It blocks
     * for as long as the download does.
     */
    fun fetchNewer() {
        if (url.isBlank()) {
            return
        }

        val elapsed = now() - storage.loadCheckedAt()
        // A negative time is a clock which was set back, so it is time to look
        if (elapsed in 0 until minimumIntervalMillis) {
            return
        }

        try {
            val document = fetch(url)
            if (apply(document)) {
                storage.saveDocument(document)
            }
            storage.saveCheckedAt(now())
        } catch (e: IOException) {
            onProblem("Could not download the YouTube remote config", e)
        } catch (e: ParsingException) {
            // Looked for again at the next start, as whoever publishes it may be fixing it
            onProblem("The downloaded YouTube remote config is not valid", e)
        }
    }

    companion object {
        /** The size above which a document is not read, as it can't be right. */
        const val MAX_DOCUMENT_BYTES = 64L * 1024
        private const val TIMEOUT_SECONDS = 15L

        /** Downloads a document over HTTPS, refusing one which is too big. */
        fun download(client: OkHttpClient, url: String): String {
            val httpUrl = try {
                url.toHttpUrl()
            } catch (e: IllegalArgumentException) {
                throw IOException("Not an address: $url", e)
            }
            if (!httpUrl.isHttps) {
                throw IOException("The remote config must be served over HTTPS")
            }

            val request = Request.Builder()
                .url(httpUrl)
                // A copy which something along the way kept is what a newer document replaces
                .header("Cache-Control", "no-cache")
                .build()
            val timeoutClient = client.newBuilder()
                .callTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build()

            timeoutClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code}")
                }
                val source = response.body.source()
                source.request(MAX_DOCUMENT_BYTES + 1)
                if (source.buffer.size > MAX_DOCUMENT_BYTES) {
                    throw IOException("The remote config is too big")
                }
                return source.buffer.readUtf8()
            }
        }
    }
}
