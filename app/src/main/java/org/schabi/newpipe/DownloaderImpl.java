package org.schabi.newpipe;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;

import org.schabi.newpipe.error.ReCaptchaActivity;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException;
import org.schabi.newpipe.util.InfoCache;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import okhttp3.Cache;
import okhttp3.CompressionInterceptor;
import okhttp3.Gzip;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import okhttp3.brotli.Brotli;

public final class DownloaderImpl extends Downloader {
    public static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0";
    public static final String YOUTUBE_RESTRICTED_MODE_COOKIE_KEY =
            "youtube_restricted_mode_key";
    public static final String YOUTUBE_RESTRICTED_MODE_COOKIE = "PREF=f2=8000000";
    public static final String YOUTUBE_DOMAIN = "youtube.com";
    public static final String GOOGLE_DOMAIN = "google.com";

    private static DownloaderImpl instance;
    private final Map<String, String> mCookies;
    private final OkHttpClient client;

    private DownloaderImpl(final OkHttpClient.Builder builder) {
        this.client = builder
                .readTimeout(30, TimeUnit.SECONDS)
                // A wall-clock limit per request: without it a request on a connection that
                // stalls (common right after a VPN or network change) can hang for the full
                // read timeout per retry, several times over, while the user watches a
                // spinner. Thirty seconds still fits the largest fetch (a ~2 MB player file
                // on a slow connection).
                .callTimeout(30, TimeUnit.SECONDS)
                .addNetworkInterceptor(chain -> {
                    // Strip account/session credentials if an HTTP redirect ever leaves
                    // YouTube/Google HTTPS origins.
                    final okhttp3.Request wireRequest = chain.request();
                    if (isCookieUrl(wireRequest.url().toString())) {
                        return chain.proceed(wireRequest);
                    }
                    final okhttp3.Request stripped = wireRequest.newBuilder()
                            .removeHeader("Cookie")
                            .removeHeader("Authorization")
                            .removeHeader("X-Goog-AuthUser")
                            .removeHeader("X-Goog-PageId")
                            .build();
                    return chain.proceed(stripped);
                })
                .addInterceptor(new CompressionInterceptor(
                        Brotli.INSTANCE,
                        Gzip.INSTANCE))
                .build();
        // Read by every request, which can run in parallel, and written when settings change
        this.mCookies = new ConcurrentHashMap<>();
    }

    @NonNull
    public OkHttpClient getClient() {
        return client;
    }

    /**
     * It's recommended to call exactly once in the entire lifetime of the application.
     *
     * @param builder if null, default builder will be used
     * @return a new instance of {@link DownloaderImpl}
     */
    public static DownloaderImpl init(@Nullable final OkHttpClient.Builder builder) {
        instance = new DownloaderImpl(
                builder != null ? builder : new OkHttpClient.Builder());
        return instance;
    }

    public static DownloaderImpl getInstance() {
        return instance;
    }

    /**
     * Creates the disk cache of extraction responses, such as the JavaScript player files, the
     * pages and the feeds. The requests of the InnerTube API are POSTs, which no HTTP cache
     * stores, and every stored response obeys the cache headers the server sent.
     *
     * @param cacheDir the cache directory of the application, the cache goes into a subfolder of it
     * @return a cache to install on a client builder with {@code .cache(...)}
     */
    @NonNull
    public static Cache createCache(@NonNull final File cacheDir) {
        return new Cache(new File(cacheDir, "okhttp"), 32 * 1024 * 1024);
    }

    public String getCookies(final String url) {
        // The app-managed cookies are for the hosts the reCAPTCHA challenges happen on only;
        // every other host, such as the ones of the other services, is sent none of them.
        if (!isCookieUrl(url)) {
            return "";
        }

        final HttpUrl parsed = HttpUrl.parse(url);
        final String host = parsed != null ? parsed.host() : null;
        final String youtubeCookie = isYoutubeHost(host)
                ? getCookie(YOUTUBE_RESTRICTED_MODE_COOKIE_KEY) : null;

        // Recaptcha cookie is always added TODO: not sure if this is necessary
        return Stream.of(youtubeCookie, getCookie(ReCaptchaActivity.RECAPTCHA_COOKIES_KEY))
                .filter(Objects::nonNull)
                .flatMap(cookies -> Arrays.stream(cookies.split("; *")))
                .filter(cookie -> !cookie.trim().isEmpty())
                .distinct()
                .collect(Collectors.joining("; "));
    }

    /**
     * Whether the host of the URL is youtube.com or google.com, with their subdomains: the only
     * hosts whose cookies the app manages, because the reCAPTCHA challenges it solves happen on
     * them.
     *
     * @param url the url to check
     * @return whether the url points to one of the cookie hosts
     */
    public static boolean isCookieUrl(@Nullable final String url) {
        if (url == null) {
            return false;
        }
        final HttpUrl parsed = HttpUrl.parse(url);
        if (parsed == null || !parsed.isHttps()) {
            return false;
        }
        final String host = parsed.host();
        return isYoutubeHost(host) || isGoogleHost(host);
    }

    private static boolean isYoutubeHost(@Nullable final String host) {
        if (host == null) {
            return false;
        }
        final String lower = host.toLowerCase(Locale.ROOT);
        return lower.equals(YOUTUBE_DOMAIN) || lower.endsWith("." + YOUTUBE_DOMAIN);
    }

    private static boolean isGoogleHost(@Nullable final String host) {
        if (host == null) {
            return false;
        }
        final String lower = host.toLowerCase(Locale.ROOT);
        return lower.equals(GOOGLE_DOMAIN) || lower.endsWith("." + GOOGLE_DOMAIN);
    }

    public String getCookie(final String key) {
        return mCookies.get(key);
    }

    /**
     * Sets a cookie, or removes it if there is none, as a preference which was never set is
     * {@code null} and a {@link ConcurrentHashMap} does not accept {@code null} values.
     *
     * @param key    the name the app knows the cookie by
     * @param cookie the value of the cookie, or {@code null} for none
     */
    public void setCookie(final String key, @Nullable final String cookie) {
        if (cookie == null) {
            mCookies.remove(key);
        } else {
            mCookies.put(key, cookie);
        }
    }

    public void removeCookie(final String key) {
        mCookies.remove(key);
    }

    public void updateYoutubeRestrictedModeCookies(final Context context) {
        final String restrictedModeEnabledKey =
                context.getString(R.string.youtube_restricted_mode_enabled);
        final boolean restrictedModeEnabled = PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(restrictedModeEnabledKey, false);
        updateYoutubeRestrictedModeCookies(restrictedModeEnabled);
    }

    public void updateYoutubeRestrictedModeCookies(final boolean youtubeRestrictedModeEnabled) {
        if (youtubeRestrictedModeEnabled) {
            setCookie(YOUTUBE_RESTRICTED_MODE_COOKIE_KEY,
                    YOUTUBE_RESTRICTED_MODE_COOKIE);
        } else {
            removeCookie(YOUTUBE_RESTRICTED_MODE_COOKIE_KEY);
        }
        InfoCache.getInstance().clearCache();
    }

    /**
     * Get the size of the content that the url is pointing by firing a HEAD request.
     *
     * @param url an url pointing to the content
     * @return the size of the content, in bytes
     */
    public long getContentLength(final String url) throws IOException {
        try {
            final Response response = head(url);
            return Long.parseLong(response.getHeader("Content-Length"));
        } catch (final NumberFormatException e) {
            throw new IOException("Invalid content length", e);
        } catch (final ReCaptchaException e) {
            throw new IOException(e);
        }
    }

    /**
     * Merges the cookies of the app with the values of a {@code Cookie} header, in which a cookie
     * is a {@code name=value} pair and pairs are separated by {@code "; "}.
     *
     * <p>
     * If a cookie is in both, the one of the header is used.
     * </p>
     *
     * @param appCookies         the cookies of the app, which can be empty
     * @param cookieHeaderValues the values of the header of the request
     * @return the cookies without duplicates, in the form of a {@code Cookie} header value
     */
    @NonNull
    static String mergeCookies(@NonNull final String appCookies,
                               @NonNull final List<String> cookieHeaderValues) {
        final Map<String, String> cookiesByName = new LinkedHashMap<>();
        Stream.concat(Stream.of(appCookies), cookieHeaderValues.stream())
                .flatMap(cookies -> Arrays.stream(cookies.split("; *")))
                .filter(cookie -> !cookie.isEmpty())
                .forEach(cookie -> {
                    final int separator = cookie.indexOf('=');
                    final String name = separator < 0 ? cookie : cookie.substring(0, separator);
                    cookiesByName.put(name, cookie);
                });
        return String.join("; ", cookiesByName.values());
    }

    @Override
    public Response execute(@NonNull final Request request)
            throws IOException, ReCaptchaException {
        final String httpMethod = request.httpMethod();
        final String url = request.url();
        final Map<String, List<String>> headers = request.headers();
        final byte[] dataToSend = request.dataToSend();

        RequestBody requestBody = null;
        if (dataToSend != null) {
            requestBody = RequestBody.create(dataToSend);
        }

        final okhttp3.Request.Builder requestBuilder = new okhttp3.Request.Builder()
                .method(httpMethod, requestBody)
                .url(url)
                .addHeader("User-Agent", USER_AGENT);

        final String cookies = getCookies(url);
        if (!cookies.isEmpty()) {
            requestBuilder.addHeader("Cookie", cookies);
        }

        headers.forEach((headerName, headerValueList) -> {
            if ("Cookie".equalsIgnoreCase(headerName)) {
                // Keep the cookies of the app, such as the restricted mode one, which would be
                // lost if the header was replaced by the one of the extractor
                requestBuilder.header("Cookie", mergeCookies(cookies, headerValueList));
                return;
            }
            requestBuilder.removeHeader(headerName);
            headerValueList.forEach(headerValue ->
                    requestBuilder.addHeader(headerName, headerValue));
        });

        try (
                okhttp3.Response response = client.newCall(requestBuilder.build()).execute()
        ) {
            if (response.code() == 429) {
                throw new ReCaptchaException("reCaptcha Challenge requested", url);
            }

            String responseBodyToReturn = null;
            try (ResponseBody body = response.body()) {
                responseBodyToReturn = body.string();
            }

            final String latestUrl = response.request().url().toString();
            return new Response(
                    response.code(),
                    response.message(),
                    response.headers().toMultimap(),
                    responseBodyToReturn,
                    latestUrl);
        }
    }
}
