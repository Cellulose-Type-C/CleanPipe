package org.cleanpipe.desktop.network

import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import okhttp3.Cache
import okhttp3.CompressionInterceptor
import okhttp3.Gzip
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.brotli.Brotli
import org.cleanpipe.desktop.data.DesktopPaths
import org.cleanpipe.extractor.downloader.Downloader
import org.cleanpipe.extractor.downloader.Request
import org.cleanpipe.extractor.downloader.Response
import org.cleanpipe.extractor.exceptions.ReCaptchaException

internal object DesktopDownloader : Downloader() {
    const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
    private const val YOUTUBE_RESTRICTED_MODE_KEY = "youtube_restricted_mode_key"
    private const val YOUTUBE_RESTRICTED_MODE_COOKIE = "PREF=f2=8000000"
    private const val RECAPTCHA_COOKIES_KEY = "recaptcha_cookies"

    /** Account/session headers that must never leave the cookie hosts. */
    private val CREDENTIAL_HEADERS = setOf(
        "authorization",
        "x-goog-authuser",
        "x-goog-pageid",
        "x-goog-visitor-id"
    )

    private val cookies = ConcurrentHashMap<String, String>()

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cache(Cache(DesktopPaths.httpCacheDir, 32L * 1024 * 1024))
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .addNetworkInterceptor { chain ->
                val wireRequest = chain.request()
                if (isCookieUrl(wireRequest.url.toString())) {
                    chain.proceed(wireRequest)
                } else {
                    chain.proceed(
                        wireRequest.newBuilder()
                            .removeHeader("Cookie")
                            .removeHeader("Authorization")
                            .removeHeader("X-Goog-AuthUser")
                            .removeHeader("X-Goog-PageId")
                            .build()
                    )
                }
            }
            .addInterceptor(CompressionInterceptor(Brotli, Gzip))
            .build()
    }

    private fun isCookieUrl(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        return host == "youtube.com" || host.endsWith(".youtube.com") ||
            host == "google.com" || host.endsWith(".google.com")
    }

    fun updateYoutubeRestrictedMode(enabled: Boolean) {
        if (enabled) cookies[YOUTUBE_RESTRICTED_MODE_KEY] = YOUTUBE_RESTRICTED_MODE_COOKIE
        else cookies.remove(YOUTUBE_RESTRICTED_MODE_KEY)
    }

    fun setRecaptchaCookies(value: String?) {
        if (value.isNullOrBlank()) cookies.remove(RECAPTCHA_COOKIES_KEY)
        else cookies[RECAPTCHA_COOKIES_KEY] = value
    }

    private fun getCookiesForUrl(url: String): String {
        // Same rule as Android: app-managed cookies only ever go to YouTube/Google HTTPS.
        if (!isCookieUrl(url)) return ""
        val host = runCatching { URI(url).host?.lowercase(Locale.ROOT) }.getOrNull() ?: return ""
        val isYt = host == "youtube.com" || host.endsWith(".youtube.com")
        val isGoogle = host == "google.com" || host.endsWith(".google.com")
        if (!isYt && !isGoogle) return ""
        val yt = if (isYt) cookies[YOUTUBE_RESTRICTED_MODE_KEY] else null
        val recaptcha = cookies[RECAPTCHA_COOKIES_KEY]
        return listOfNotNull(yt, recaptcha)
            .flatMap { it.split(Regex("; *")) }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString("; ")
    }

    private fun mergeCookies(appCookies: String, headerValues: List<String>): String {
        val map = LinkedHashMap<String, String>()
        (sequenceOf(appCookies) + headerValues.asSequence())
            .flatMap { it.split(Regex("; *")).asSequence() }
            .filter { it.isNotEmpty() }
            .forEach { cookie ->
                val eq = cookie.indexOf('=')
                val name = if (eq < 0) cookie else cookie.substring(0, eq)
                map[name] = cookie
            }
        return map.values.joinToString("; ")
    }

    override fun execute(request: Request): Response {
        val reqBody = request.dataToSend()?.toRequestBody()
        val builder = okhttp3.Request.Builder()
            .method(request.httpMethod(), reqBody)
            .url(request.url())
            .addHeader("User-Agent", USER_AGENT)

        val appCookies = getCookiesForUrl(request.url())
        if (appCookies.isNotEmpty()) builder.addHeader("Cookie", appCookies)

        // Credentials only to YouTube/Google HTTPS, as on Android (see DownloaderImpl).
        val sendCredentials = isCookieUrl(request.url())
        request.headers().forEach { (name, values) ->
            if (name.equals("Cookie", ignoreCase = true)) {
                if (sendCredentials) {
                    builder.header("Cookie", mergeCookies(appCookies, values))
                }
            } else if (sendCredentials || name.lowercase(Locale.ROOT) !in CREDENTIAL_HEADERS) {
                builder.removeHeader(name)
                values.forEach { v -> builder.addHeader(name, v) }
            }
        }

        client.newCall(builder.build()).execute().use { resp ->
            if (resp.code == 429) {
                throw ReCaptchaException("reCaptcha Challenge requested", request.url())
            }
            val bodyText = resp.body.string()
            return Response(
                resp.code,
                resp.message,
                resp.headers.toMultimap(),
                bodyText,
                resp.request.url.toString()
            )
        }
    }
}
