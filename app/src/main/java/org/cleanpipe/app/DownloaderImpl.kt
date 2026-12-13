package org.cleanpipe.app

import android.content.Context
import androidx.preference.PreferenceManager
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import okhttp3.Cache
import okhttp3.CompressionInterceptor
import okhttp3.Gzip
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.brotli.Brotli
import org.cleanpipe.app.error.ReCaptchaActivity
import org.cleanpipe.app.util.InfoCache
import org.cleanpipe.extractor.downloader.Downloader
import org.cleanpipe.extractor.downloader.Request
import org.cleanpipe.extractor.downloader.Response
import org.cleanpipe.extractor.exceptions.ReCaptchaException

class DownloaderImpl private constructor(builder: OkHttpClient.Builder) : Downloader() {
    val client: OkHttpClient = builder
        .readTimeout(30, TimeUnit.SECONDS)
        // A wall-clock limit per request: without it a request on a connection that
        // stalls (common right after a VPN or network change) can hang for the full
        // read timeout per retry, several times over, while the user watches a
        // spinner. Thirty seconds still fits the largest fetch (a ~2 MB player file
        // on a slow connection).
        .callTimeout(30, TimeUnit.SECONDS)
        .addNetworkInterceptor { chain ->
            // Strip account/session credentials if an HTTP redirect ever leaves
            // YouTube/Google HTTPS origins.
            val wireRequest = chain.request()
            if (isCookieUrl(wireRequest.url.toString())) {
                return@addNetworkInterceptor chain.proceed(wireRequest)
            }
            val stripped = wireRequest.newBuilder()
                .removeHeader("Cookie")
                .removeHeader("Authorization")
                .removeHeader("X-Goog-AuthUser")
                .removeHeader("X-Goog-PageId")
                .removeHeader("X-Goog-Visitor-Id")
                .removeHeader("X-Youtube-Bootstrap-Logged-In")
                .build()
            chain.proceed(stripped)
        }
        .addInterceptor(CompressionInterceptor(Brotli, Gzip))
        .build()

    // Read by every request, which can run in parallel, and written when settings change
    private val mCookies = ConcurrentHashMap<String, String>()

    fun getCookies(url: String): String {
        // The app-managed cookies are for the hosts the reCAPTCHA challenges happen on only;
        // every other host, such as the ones of the other services, is sent none of them.
        if (!isCookieUrl(url)) {
            return ""
        }

        val parsed = url.toHttpUrlOrNull()
        val host = parsed?.host
        val youtubeCookie = if (isYoutubeHost(host)) {
            getCookie(YOUTUBE_RESTRICTED_MODE_COOKIE_KEY)
        } else {
            null
        }

        // Recaptcha cookie is always added TODO: not sure if this is necessary
        return sequenceOf(youtubeCookie, getCookie(ReCaptchaActivity.RECAPTCHA_COOKIES_KEY))
            .filterNotNull()
            .flatMap { it.split(COOKIE_SPLIT_REGEX).asSequence() }
            .filter { it.trim().isNotEmpty() }
            .distinct()
            .joinToString("; ")
    }

    fun getCookie(key: String): String? = mCookies[key]

    /**
     * Sets a cookie, or removes it if there is none, as a preference which was never set is
     * `null` and a [ConcurrentHashMap] does not accept `null` values.
     *
     * @param key    the name the app knows the cookie by
     * @param cookie the value of the cookie, or `null` for none
     */
    fun setCookie(key: String, cookie: String?) {
        if (cookie == null) {
            mCookies.remove(key)
        } else {
            mCookies[key] = cookie
        }
    }

    fun removeCookie(key: String) {
        mCookies.remove(key)
    }

    fun updateYoutubeRestrictedModeCookies(context: Context) {
        val restrictedModeEnabledKey = context.getString(R.string.youtube_restricted_mode_enabled)
        val restrictedModeEnabled = PreferenceManager.getDefaultSharedPreferences(context)
            .getBoolean(restrictedModeEnabledKey, false)
        updateYoutubeRestrictedModeCookies(restrictedModeEnabled)
    }

    fun updateYoutubeRestrictedModeCookies(youtubeRestrictedModeEnabled: Boolean) {
        if (youtubeRestrictedModeEnabled) {
            setCookie(YOUTUBE_RESTRICTED_MODE_COOKIE_KEY, YOUTUBE_RESTRICTED_MODE_COOKIE)
        } else {
            removeCookie(YOUTUBE_RESTRICTED_MODE_COOKIE_KEY)
        }
        InfoCache.getInstance().clearCache()
    }

    /**
     * Get the size of the content that the url is pointing by firing a HEAD request.
     *
     * @param url an url pointing to the content
     * @return the size of the content, in bytes
     */
    @Throws(IOException::class)
    fun getContentLength(url: String): Long = try {
        val response = head(url)
        response.getHeader("Content-Length")?.toLong()
            ?: throw IOException("Invalid content length")
    } catch (e: NumberFormatException) {
        throw IOException("Invalid content length", e)
    } catch (e: ReCaptchaException) {
        throw IOException(e)
    }

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: Request): Response {
        val httpMethod = request.httpMethod()
        val url = request.url()
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        val requestBody: RequestBody? = dataToSend?.toRequestBody()

        val requestBuilder = okhttp3.Request.Builder()
            .method(httpMethod, requestBody)
            .url(url)
            .addHeader("User-Agent", USER_AGENT)

        val cookies = getCookies(url)
        if (cookies.isNotEmpty()) {
            requestBuilder.addHeader("Cookie", cookies)
        }

        // Credentials are only ever sent to YouTube/Google HTTPS origins. This is the same
        // rule the network interceptor applies per redirect leg; enforcing it here too
        // means the protection does not depend on the interceptor chain being intact.
        val sendCredentials = isCookieUrl(url)
        headers.forEach { (headerName, headerValueList) ->
            if ("Cookie".equals(headerName, ignoreCase = true)) {
                if (sendCredentials) {
                    // Keep the cookies of the app, such as the restricted mode one, which would be
                    // lost if the header was replaced by the one of the extractor
                    requestBuilder.header("Cookie", mergeCookies(cookies, headerValueList))
                }
                return@forEach
            }
            if (!sendCredentials && headerName.lowercase(Locale.ROOT) in CREDENTIAL_HEADERS) {
                return@forEach
            }
            requestBuilder.removeHeader(headerName)
            headerValueList.forEach { headerValue ->
                requestBuilder.addHeader(headerName, headerValue)
            }
        }

        client.newCall(requestBuilder.build()).execute().use { response ->
            if (response.code == 429) {
                throw ReCaptchaException("reCaptcha Challenge requested", url)
            }

            val responseBodyToReturn = response.body.use { it.string() }
            val latestUrl = response.request.url.toString()
            return Response(
                response.code,
                response.message,
                response.headers.toMultimap(),
                responseBodyToReturn,
                latestUrl
            )
        }
    }

    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
        const val YOUTUBE_RESTRICTED_MODE_COOKIE_KEY = "youtube_restricted_mode_key"
        const val YOUTUBE_RESTRICTED_MODE_COOKIE = "PREF=f2=8000000"
        const val YOUTUBE_DOMAIN = "youtube.com"
        const val GOOGLE_DOMAIN = "google.com"
        private val COOKIE_SPLIT_REGEX = Regex("; *")

        /** Account/session headers that must never leave the cookie hosts (see [execute]). */
        private val CREDENTIAL_HEADERS = setOf(
            "authorization",
            "x-goog-authuser",
            "x-goog-pageid",
            "x-goog-visitor-id"
        )

        private var instance: DownloaderImpl? = null

        /**
         * It's recommended to call exactly once in the entire lifetime of the application.
         *
         * @param builder if null, default builder will be used
         * @return a new instance of [DownloaderImpl]
         */
        @JvmStatic
        fun init(builder: OkHttpClient.Builder?): DownloaderImpl = DownloaderImpl(builder ?: OkHttpClient.Builder()).also { instance = it }

        @JvmStatic
        fun getInstance(): DownloaderImpl = instance!!

        /**
         * Creates the disk cache of extraction responses, such as the JavaScript player files, the
         * pages and the feeds. The requests of the InnerTube API are POSTs, which no HTTP cache
         * stores, and every stored response obeys the cache headers the server sent.
         *
         * @param cacheDir the cache directory of the application, the cache goes into a subfolder of it
         * @return a cache to install on a client builder with `.cache(...)`
         */
        @JvmStatic
        fun createCache(cacheDir: File): Cache = Cache(File(cacheDir, "okhttp"), 32L * 1024 * 1024)

        /**
         * Whether the host of the URL is youtube.com or google.com, with their subdomains: the only
         * hosts whose cookies the app manages, because the reCAPTCHA challenges it solves happen on
         * them.
         *
         * @param url the url to check
         * @return whether the url points to one of the cookie hosts
         */
        @JvmStatic
        fun isCookieUrl(url: String?): Boolean {
            if (url == null) {
                return false
            }
            val parsed = url.toHttpUrlOrNull()
            if (parsed == null || !parsed.isHttps) {
                return false
            }
            val host = parsed.host
            return isYoutubeHost(host) || isGoogleHost(host)
        }

        private fun isYoutubeHost(host: String?): Boolean {
            if (host == null) {
                return false
            }
            val lower = host.lowercase(Locale.ROOT)
            return lower == YOUTUBE_DOMAIN || lower.endsWith(".$YOUTUBE_DOMAIN")
        }

        private fun isGoogleHost(host: String?): Boolean {
            if (host == null) {
                return false
            }
            val lower = host.lowercase(Locale.ROOT)
            return lower == GOOGLE_DOMAIN || lower.endsWith(".$GOOGLE_DOMAIN")
        }

        /**
         * Merges the cookies of the app with the values of a `Cookie` header, in which a cookie
         * is a `name=value` pair and pairs are separated by `"; "`.
         *
         * If a cookie is in both, the one of the header is used.
         *
         * @param appCookies         the cookies of the app, which can be empty
         * @param cookieHeaderValues the values of the header of the request
         * @return the cookies without duplicates, in the form of a `Cookie` header value
         */
        @JvmStatic
        fun mergeCookies(
            appCookies: String,
            cookieHeaderValues: List<String>
        ): String {
            val cookiesByName = LinkedHashMap<String, String>()
            (sequenceOf(appCookies) + cookieHeaderValues.asSequence())
                .flatMap { it.split(COOKIE_SPLIT_REGEX).asSequence() }
                .filter { it.isNotEmpty() }
                .forEach { cookie ->
                    val separator = cookie.indexOf('=')
                    val name = if (separator < 0) cookie else cookie.substring(0, separator)
                    cookiesByName[name] = cookie
                }
            return cookiesByName.values.joinToString("; ")
        }
    }
}
