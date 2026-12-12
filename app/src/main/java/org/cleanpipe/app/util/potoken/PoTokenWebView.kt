package org.cleanpipe.app.util.potoken

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.MainThread
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.grack.nanojson.JsonWriter
import java.time.Instant
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import org.cleanpipe.app.BuildConfig
import org.cleanpipe.app.DownloaderImpl

class PoTokenWebView private constructor(
    context: Context,
    // to be used exactly once only during initialization!
    private val generatorFuture: CompletableFuture<PoTokenGenerator>
) : PoTokenGenerator {
    private val webView = WebView(context)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val poTokenFutures = mutableListOf<Pair<String, CompletableFuture<String>>>()

    @Volatile
    private var closed = false
    private lateinit var expirationInstant: Instant

    // The JavaScript bridge is callable by whatever code runs in the WebView (the fetched
    // BotGuard VM included), so each initialization step may run exactly once, in order,
    // and nothing runs after close(). Without this, a compromised or buggy challenge
    // script could re-trigger service requests or tear down a ready generator at will.
    private val botguardStarted = AtomicBoolean(false)
    private val botguardResultReceived = AtomicBoolean(false)
    private val initialized = AtomicBoolean(false)

    //region Initialization
    init {
        val webViewSettings = webView.settings
        //noinspection SetJavaScriptEnabled we want to use JavaScript!
        webViewSettings.javaScriptEnabled = true
        if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
            // Off deliberately: this WebView only ever loads the bundled local asset with
            // network loads and navigation blocked, so there is no URL left for Safe
            // Browsing to check, and the youtube.com base URL must not be flagged.
            WebSettingsCompat.setSafeBrowsingEnabled(webViewSettings, false)
        }
        webViewSettings.userAgentString = USER_AGENT
        webViewSettings.blockNetworkLoads = true // the WebView does not need internet access
        webViewSettings.allowFileAccess = false
        webViewSettings.allowContentAccess = false
        webViewSettings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        webViewSettings.setSupportMultipleWindows(false)

        // Block any scripted/clicked navigation inside the isolated BotGuard WebView.
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true
        }

        // so that we can run async functions and get back the result
        webView.addJavascriptInterface(this, JS_INTERFACE)

        webView.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                if (m.message().contains("Uncaught")) {
                    // There should not be any uncaught errors while executing the code, because
                    // everything that can fail is guarded by try-catch. Therefore, this likely
                    // indicates that there was a syntax error in the code, i.e. the WebView only
                    // supports a really old version of JS.

                    val fmt = "\"${m.message()}\", source: ${m.sourceId()} (${m.lineNumber()})"
                    val exception = BadWebViewException(fmt)
                    Log.e(TAG, "This WebView implementation is broken: $fmt")

                    onInitializationErrorCloseAndCancel(exception)
                    popAllPoTokenFutures().forEach { (_, future) -> future.completeExceptionally(exception) }
                }
                return super.onConsoleMessage(m)
            }
        }
    }

    /**
     * Must be called right after instantiating [PoTokenWebView] to perform the actual
     * initialization. This will asynchronously go through all the steps needed to load BotGuard,
     * run it, and obtain an `integrityToken`.
     */
    private fun loadHtmlAndObtainBotguard(context: Context) {
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "loadHtmlAndObtainBotguard() called")
        }

        IO_EXECUTOR.execute {
            try {
                val html = context.assets.open("po_token.html").bufferedReader()
                    .use { it.readText() }
                mainHandler.post {
                    if (closed) return@post
                    webView.loadDataWithBaseURL(
                        "https://www.youtube.com",
                        html.replaceFirst(
                            "</script>",
                            // calls downloadAndRunBotguard() when the page has finished loading
                            "\n$JS_INTERFACE.downloadAndRunBotguard()</script>"
                        ),
                        "text/html",
                        "utf-8",
                        null
                    )
                }
            } catch (t: Throwable) {
                onInitializationErrorCloseAndCancel(t)
            }
        }
    }

    /**
     * Called during initialization by the JavaScript snippet appended to the HTML page content in
     * [loadHtmlAndObtainBotguard] after the WebView content has been loaded.
     */
    @JavascriptInterface
    fun downloadAndRunBotguard() {
        if (closed || !botguardStarted.compareAndSet(false, true)) {
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "downloadAndRunBotguard() ignored: already started or closed")
            }
            return
        }
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "downloadAndRunBotguard() called")
        }

        makeBotguardServiceRequest(
            "https://www.youtube.com/api/jnn/v1/Create",
            "[ \"$REQUEST_KEY\" ]"
        ) { responseBody ->
            val parsedChallengeData = parseChallengeData(responseBody)
            webView.evaluateJavascript(
                """try {
                    data = $parsedChallengeData
                    runBotGuard(data).then(function (result) {
                        this.webPoSignalOutput = result.webPoSignalOutput
                        $JS_INTERFACE.onRunBotguardResult(result.botguardResponse)
                    }, function (error) {
                        $JS_INTERFACE.onJsInitializationError(error + "\n" + error.stack)
                    })
                } catch (error) {
                    $JS_INTERFACE.onJsInitializationError(error + "\n" + error.stack)
                }""",
                null
            )
        }
    }

    /**
     * Called during initialization by the JavaScript snippets from either
     * [downloadAndRunBotguard] or [onRunBotguardResult].
     */
    @JavascriptInterface
    fun onJsInitializationError(error: String) {
        if (BuildConfig.DEBUG) {
            Log.e(TAG, "Initialization error from JavaScript: $error")
        }
        // After initialization this callback has no legitimate caller; letting it close a
        // ready generator would hand the challenge script a denial-of-service on demand.
        if (closed || initialized.get()) return
        onInitializationErrorCloseAndCancel(buildExceptionForJsError(error))
    }

    /**
     * Called during initialization by the JavaScript snippet from [downloadAndRunBotguard] after
     * obtaining the BotGuard execution output [botguardResponse].
     */
    @JavascriptInterface
    fun onRunBotguardResult(botguardResponse: String) {
        if (closed || !botguardStarted.get() || !botguardResultReceived.compareAndSet(false, true)) {
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "onRunBotguardResult() ignored: out of order or closed")
            }
            return
        }
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "BotGuard challenge completed")
        }
        makeBotguardServiceRequest(
            "https://www.youtube.com/api/jnn/v1/GenerateIT",
            JsonWriter.string(listOf(REQUEST_KEY, botguardResponse))
        ) { responseBody ->
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Integrity response received")
            }
            val (integrityToken, expirationTimeInSeconds) = parseIntegrityTokenData(responseBody)

            // leave 10 minutes of margin just to be sure
            expirationInstant = Instant.now().plusSeconds(expirationTimeInSeconds - 600)

            webView.evaluateJavascript(
                "this.integrityToken = $integrityToken"
            ) {
                if (BuildConfig.DEBUG) {
                    Log.d(TAG, "initialization finished, expiration=${expirationTimeInSeconds}s")
                }
                initialized.set(true)
                generatorFuture.complete(this)
            }
        }
    }
    //endregion

    //region Obtaining poTokens
    override fun generatePoToken(identifier: String): CompletableFuture<String> {
        val future = CompletableFuture<String>()
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Playback proof requested")
        }
        if (closed || !initialized.get()) {
            future.completeExceptionally(
                PoTokenException("PoToken WebView is not ready (closed=$closed)")
            )
            return future
        }
        runOnMainThread(future) {
            addPoTokenFuture(identifier, future)
            val u8Identifier = stringToU8(identifier)
            val quotedIdentifier = JsonWriter.string(identifier)
            webView.evaluateJavascript(
                """try {
                        identifier = $quotedIdentifier
                        u8Identifier = $u8Identifier
                        poTokenU8 = obtainPoToken(webPoSignalOutput, integrityToken, u8Identifier)
                        poTokenU8String = ""
                        for (i = 0; i < poTokenU8.length; i++) {
                            if (i != 0) poTokenU8String += ","
                            poTokenU8String += poTokenU8[i]
                        }
                        $JS_INTERFACE.onObtainPoTokenResult(identifier, poTokenU8String)
                    } catch (error) {
                        $JS_INTERFACE.onObtainPoTokenError(identifier, error + "\n" + error.stack)
                    }"""
            ) {}
        }
        return future
    }

    /**
     * Called by the JavaScript snippet from [generatePoToken] when an error occurs in calling the
     * JavaScript `obtainPoToken()` function.
     */
    @JavascriptInterface
    fun onObtainPoTokenError(identifier: String, error: String) {
        if (BuildConfig.DEBUG) {
            Log.e(TAG, "obtainPoToken error from JavaScript: $error")
        }
        popPoTokenFuture(identifier)?.completeExceptionally(buildExceptionForJsError(error))
    }

    private fun failPoTokenFutureIfNotReady(identifier: String): Boolean {
        if (!closed && initialized.get()) return false
        popPoTokenFuture(identifier)?.completeExceptionally(
            PoTokenException("PoToken WebView is closed or not initialized")
        )
        return true
    }

    /**
     * Called by the JavaScript snippet from [generatePoToken] with the original identifier and the
     * result of the JavaScript `obtainPoToken()` function.
     */
    @JavascriptInterface
    fun onObtainPoTokenResult(identifier: String, poTokenU8: String) {
        if (failPoTokenFutureIfNotReady(identifier)) return
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Playback proof received")
        }
        val poToken = try {
            u8ToBase64(poTokenU8)
        } catch (t: Throwable) {
            popPoTokenFuture(identifier)?.completeExceptionally(t)
            return
        }

        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Playback proof decoded")
        }
        popPoTokenFuture(identifier)?.complete(poToken)
    }

    override fun isExpired(): Boolean {
        return Instant.now().isAfter(expirationInstant)
    }
    //endregion

    //region Handling multiple futures

    private fun addPoTokenFuture(identifier: String, future: CompletableFuture<String>) {
        synchronized(poTokenFutures) {
            poTokenFutures.add(Pair(identifier, future))
        }
    }

    private fun popPoTokenFuture(identifier: String): CompletableFuture<String>? {
        return synchronized(poTokenFutures) {
            poTokenFutures.indexOfFirst { it.first == identifier }.takeIf { it >= 0 }?.let {
                poTokenFutures.removeAt(it).second
            }
        }
    }

    private fun popAllPoTokenFutures(): List<Pair<String, CompletableFuture<String>>> {
        return synchronized(poTokenFutures) {
            val result = poTokenFutures.toList()
            poTokenFutures.clear()
            result
        }
    }
    //endregion

    //region Utils

    private fun makeBotguardServiceRequest(
        url: String,
        data: String,
        handleResponseBody: (String) -> Unit
    ) {
        IO_EXECUTOR.execute {
            try {
                val response = DownloaderImpl.getInstance()!!.post(
                    url,
                    mapOf(
                        // replace the downloader user agent
                        "User-Agent" to listOf(USER_AGENT),
                        "Accept" to listOf("application/json"),
                        "Content-Type" to listOf("application/json+protobuf"),
                        "x-goog-api-key" to listOf(GOOGLE_API_KEY),
                        "x-user-agent" to listOf("grpc-web-javascript/0.1")
                    ),
                    data.toByteArray()
                )
                mainHandler.post {
                    if (closed) return@post
                    val httpCode = response.responseCode()
                    if (httpCode != 200) {
                        onInitializationErrorCloseAndCancel(
                            PoTokenException("Invalid response code: $httpCode")
                        )
                        return@post
                    }
                    handleResponseBody(response.responseBody())
                }
            } catch (t: Throwable) {
                onInitializationErrorCloseAndCancel(t)
            }
        }
    }

    /**
     * Handles any error happening during initialization, releasing resources and sending the error
     * to [generatorFuture].
     */
    private fun onInitializationErrorCloseAndCancel(error: Throwable) {
        runOnMainThread(generatorFuture) {
            close()
            generatorFuture.completeExceptionally(error)
        }
    }

    /**
     * Releases all [webView] resources.
     */
    @MainThread
    override fun close() {
        closed = true

        // The WebView shares the app's cookie store; the fetched challenge script must
        // not find cookies (e.g. from a sign-in) left behind for it, or leave its own.
        val cookieManager = CookieManager.getInstance()
        cookieManager.removeAllCookies(null)
        cookieManager.flush()

        webView.clearHistory()
        // clears RAM cache and disk cache (globally for all WebViews)
        webView.clearCache(true)

        // ensures that the WebView isn't doing anything when destroying it
        webView.loadUrl("about:blank")

        webView.onPause()
        webView.removeAllViews()
        webView.destroy()
    }
    //endregion

    companion object : PoTokenGenerator.Factory {
        private val TAG = PoTokenWebView::class.simpleName
        private val IO_EXECUTOR: ExecutorService = Executors.newCachedThreadPool()

        // Public API key used by BotGuard, which has been got by looking at BotGuard requests
        private const val GOOGLE_API_KEY = "AIzaSyDyT5W0Jh49F30Pqqtyfdf7pDLFKLJoAnw" // NOSONAR
        private const val REQUEST_KEY = "O43z0dpjhgX20SCx4KAo"
        private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.3"
        private const val JS_INTERFACE = "PoTokenWebView"

        override fun newPoTokenGenerator(context: Context): CompletableFuture<PoTokenGenerator> {
            val future = CompletableFuture<PoTokenGenerator>()
            runOnMainThread(future) {
                val potWv = PoTokenWebView(context, future)
                potWv.loadHtmlAndObtainBotguard(context)
            }
            return future
        }

        /**
         * Runs [runnable] on the main thread using `Handler(Looper.getMainLooper()).post()`, and
         * if the `post` fails completes [futureIfPostFails] exceptionally.
         */
        private fun runOnMainThread(
            futureIfPostFails: CompletableFuture<out Any>,
            runnable: Runnable
        ) {
            if (!Handler(Looper.getMainLooper()).post(runnable)) {
                futureIfPostFails.completeExceptionally(PoTokenException("Could not run on main thread"))
            }
        }
    }
}
