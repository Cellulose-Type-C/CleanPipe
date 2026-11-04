package org.schabi.newpipe.util.potoken

import android.os.Handler
import android.os.Looper
import android.util.Log
import org.schabi.newpipe.App
import org.schabi.newpipe.BuildConfig
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.services.youtube.InnertubeClientRequestInfo
import org.schabi.newpipe.extractor.services.youtube.PoTokenProvider
import org.schabi.newpipe.extractor.services.youtube.PoTokenResult
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.util.DeviceUtils

object PoTokenProviderImpl : PoTokenProvider {
    val TAG = PoTokenProviderImpl::class.simpleName
    private val webViewSupported by lazy { DeviceUtils.supportsWebView() }
    private var webViewBadImpl = false // whether the system has a bad WebView implementation

    private object WebPoTokenGenLock
    private var webPoTokenVisitorData: String? = null
    private var webPoTokenStreamingPot: String? = null
    private var webPoTokenGenerator: PoTokenGenerator? = null

    override fun getWebClientPoToken(videoId: String): PoTokenResult? = synchronized(WebPoTokenGenLock) {
        if (!webViewSupported || webViewBadImpl) {
            return@synchronized null
        }

        try {
            getWebClientPoToken(videoId = videoId, forceRecreate = false)
        } catch (e: RuntimeException) {
            // RxJava wraps provider errors. Preserve the older anonymous API's behavior.
            when (val cause = e.cause) {
                is BadWebViewException -> {
                    Log.e(TAG, "Could not obtain poToken because WebView is broken", e)
                    webViewBadImpl = true
                    null
                }

                null -> throw e

                else -> throw cause
            }
        }
    }

    /** Uses the binding from the signed-in client instead of an anonymous visitor. */
    override fun getWebClientPoToken(
        videoId: String,
        visitorData: String,
        streamingIdentifier: String
    ): PoTokenResult? {
        if (!webViewSupported || webViewBadImpl) return null
        // Serialize generation too: two requests with the same identifier must not overwrite
        // one another's WebView callback. Never return a cached anonymous streaming token here.
        return synchronized(WebPoTokenGenLock) {
            getSessionTokens(videoId, visitorData, streamingIdentifier, forceRecreate = false)
        }
    }

    private fun getSessionTokens(
        videoId: String,
        visitorData: String,
        streamingIdentifier: String,
        forceRecreate: Boolean
    ): PoTokenResult {
        try {
            if (forceRecreate || webPoTokenGenerator == null || webPoTokenGenerator!!.isExpired()) {
                webPoTokenGenerator?.let { Handler(Looper.getMainLooper()).post { it.close() } }
                webPoTokenGenerator = null
                webPoTokenVisitorData = null
                webPoTokenStreamingPot = null
                webPoTokenGenerator = PoTokenWebView
                    .newPoTokenGenerator(App.instance).blockingGet()
            }
            // Initialize streaming proof first, as required by this generator. The binding
            // comes from the account's client configuration, never an anonymous visitor.
            val streamingPot = webPoTokenGenerator!!
                .generatePoToken(streamingIdentifier).blockingGet()
            val playerPot = webPoTokenGenerator!!.generatePoToken(videoId).blockingGet()
            return PoTokenResult(visitorData, playerPot, streamingPot)
        } catch (e: RuntimeException) {
            if (e.cause is BadWebViewException) {
                webViewBadImpl = true
                throw e
            }
            if (forceRecreate || Thread.currentThread().isInterrupted) throw e
            return getSessionTokens(videoId, visitorData, streamingIdentifier, forceRecreate = true)
        }
    }

    /**
     * @param forceRecreate whether to force the recreation of [webPoTokenGenerator], to be used in
     * case the current [webPoTokenGenerator] threw an error last time
     * [PoTokenGenerator.generatePoToken] was called
     */
    private fun getWebClientPoToken(videoId: String, forceRecreate: Boolean): PoTokenResult {
        // just a helper class since Kotlin does not have builtin support for 4-tuples
        data class Quadruple<T1, T2, T3, T4>(val t1: T1, val t2: T2, val t3: T3, val t4: T4)

        val (poTokenGenerator, visitorData, streamingPot, hasBeenRecreated) =
            synchronized(WebPoTokenGenLock) {
                val shouldRecreate = webPoTokenGenerator == null || forceRecreate ||
                    webPoTokenStreamingPot == null || webPoTokenGenerator!!.isExpired()

                if (shouldRecreate) {
                    val innertubeClientRequestInfo = InnertubeClientRequestInfo.ofWebClient()
                    innertubeClientRequestInfo.clientInfo.clientVersion =
                        YoutubeParsingHelper.getClientVersion()

                    webPoTokenVisitorData = YoutubeParsingHelper.getVisitorDataFromInnertube(
                        innertubeClientRequestInfo,
                        NewPipe.getPreferredLocalization(),
                        NewPipe.getPreferredContentCountry(),
                        YoutubeParsingHelper.getYouTubeHeaders(),
                        YoutubeParsingHelper.YOUTUBEI_V1_URL,
                        null,
                        false
                    )
                    // close the current webPoTokenGenerator on the main thread
                    webPoTokenGenerator?.let { Handler(Looper.getMainLooper()).post { it.close() } }

                    // create a new webPoTokenGenerator
                    webPoTokenGenerator = PoTokenWebView
                        .newPoTokenGenerator(App.instance).blockingGet()

                    // The streaming poToken needs to be generated exactly once before generating
                    // any other (player) tokens.
                    webPoTokenStreamingPot = webPoTokenGenerator!!
                        .generatePoToken(webPoTokenVisitorData!!).blockingGet()
                }

                return@synchronized Quadruple(
                    webPoTokenGenerator!!,
                    webPoTokenVisitorData!!,
                    webPoTokenStreamingPot!!,
                    shouldRecreate
                )
            }

        val playerPot = try {
            // The public entry point holds the generation lock so requests for the same
            // identifier cannot overwrite each other's WebView callbacks.
            poTokenGenerator.generatePoToken(videoId).blockingGet()
        } catch (throwable: Throwable) {
            if (hasBeenRecreated) {
                // the poTokenGenerator has just been recreated (and possibly this is already the
                // second time we try), so there is likely nothing we can do
                throw throwable
            } else {
                // retry, this time recreating the [webPoTokenGenerator] from scratch;
                // this might happen for example if NewPipe goes in the background and the WebView
                // content is lost
                Log.e(TAG, "Failed to obtain poToken, retrying", throwable)
                return getWebClientPoToken(videoId = videoId, forceRecreate = true)
            }
        }

        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Playback proof generated")
        }

        return PoTokenResult(visitorData, playerPot, streamingPot)
    }
}
