/*
 * Created by beneth <bmauduit@beneth.fr> on 06.12.16.
 *
 * Copyright (C) Christian Schabesberger 2015 <chris.schabesberger@mailbox.org>
 * ReCaptchaActivity.kt is part of NewPipe.
 *
 * NewPipe is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * NewPipe is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with NewPipe.  If not, see <http://www.gnu.org/licenses/>.
 */

package org.cleanpipe.app.error

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.NavUtils
import java.net.URI
import java.net.URISyntaxException
import java.security.GeneralSecurityException
import kotlin.io.encoding.Base64
import org.cleanpipe.app.DownloaderImpl
import org.cleanpipe.app.MainActivity
import org.cleanpipe.app.R
import org.cleanpipe.app.newui.uiTheme
import org.cleanpipe.app.util.ThemeHelper
import org.cleanpipe.app.youtubeaccount.AesGcmSecretBox
import org.cleanpipe.app.youtubeaccount.SecretBox
import org.cleanpipe.app.youtubeaccount.androidKeystoreKey
import org.cleanpipe.extractor.utils.Utils
import org.cleanpipe.ui.theme.UiScreenTheme
import org.cleanpipe.ui.theme.themeAccent

class ReCaptchaActivity : AppCompatActivity() {
    private var webView: WebView? = null
    private var foundCookies: String = ""

    @OptIn(ExperimentalMaterial3Api::class)
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.setTheme(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val sanitized = sanitizeRecaptchaUrl(intent.getStringExtra(RECAPTCHA_URL_EXTRA))
        val url = if (isAllowedWebViewUrl(sanitized)) sanitized else YT_URL
        setResult(RESULT_CANCELED)

        setContent {
            UiScreenTheme(uiTheme(this), themeAccent(this)) {
                BackHandler {
                    saveCookiesAndFinish()
                }
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = {
                                Column {
                                    Text(
                                        text = stringResource(R.string.title_activity_recaptcha),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = stringResource(R.string.subtitle_activity_recaptcha),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            actions = {
                                TextButton(onClick = { saveCookiesAndFinish() }) {
                                    Text(stringResource(R.string.done))
                                }
                            }
                        )
                    }
                ) { innerPadding ->
                    AndroidView(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        factory = { context ->
                            WebView(context).apply {
                                settings.apply {
                                    javaScriptEnabled = true
                                    allowFileAccess = false
                                    allowContentAccess = false
                                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    setSupportMultipleWindows(false)
                                    userAgentString = DownloaderImpl.USER_AGENT
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView,
                                        request: WebResourceRequest
                                    ): Boolean {
                                        val targetUrl = request.url.toString()
                                        // Subresources (scripts/styles of the challenge) only
                                        // need HTTPS; main-frame navigations are confined to
                                        // Google/YouTube hosts, as in isAllowedWebViewUrl.
                                        if (!request.isForMainFrame) {
                                            return request.url.scheme != "https"
                                        }
                                        if (!isAllowedWebViewUrl(targetUrl)) {
                                            return true
                                        }
                                        if (MainActivity.DEBUG) {
                                            Log.d(TAG, "shouldOverrideUrlLoading: url=${redactUrl(targetUrl)}")
                                        }
                                        handleCookiesFromUrl(targetUrl)
                                        return false
                                    }

                                    override fun onPageFinished(view: WebView, finishedUrl: String) {
                                        super.onPageFinished(view, finishedUrl)
                                        handleCookiesFromUrl(finishedUrl)
                                    }
                                }
                                clearCache(true)
                                clearHistory()
                                CookieManager.getInstance().removeAllCookies(null)
                                loadUrl(url)
                                webView = this
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        webView?.destroy()
        webView = null
        // The exemption cookies worth keeping were already copied to the encrypted store;
        // don't leave the WebView's own cookie jar (incl. challenge-session cookies) behind.
        val cookieManager = CookieManager.getInstance()
        cookieManager.removeAllCookies(null)
        cookieManager.flush()
        super.onDestroy()
    }

    private fun saveCookiesAndFinish() {
        handleCookiesFromUrl(webView?.url)
        if (MainActivity.DEBUG) {
            Log.d(TAG, "saveCookiesAndFinish: foundCookies=${cookieNames(foundCookies)}")
        }

        if (foundCookies.isNotEmpty()) {
            saveCookies(applicationContext, foundCookies)

            DownloaderImpl.getInstance().setCookie(RECAPTCHA_COOKIES_KEY, foundCookies)
            setResult(RESULT_OK)
        }

        webView?.loadUrl("about:blank")

        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        NavUtils.navigateUpTo(this, intent)
    }

    private fun handleCookiesFromUrl(url: String?) {
        if (MainActivity.DEBUG) {
            Log.d(TAG, "handleCookiesFromUrl: url=${url?.let(::redactUrl) ?: "null"}")
        }

        if (url == null) {
            return
        }

        if (!DownloaderImpl.isCookieUrl(url)) {
            if (MainActivity.DEBUG) {
                Log.d(TAG, "handleCookiesFromUrl: skipping the cookies of a foreign host")
            }
            return
        }

        val cookies = CookieManager.getInstance().getCookie(url)
        handleCookies(cookies)

        val abuseStart = url.indexOf("google_abuse=")
        if (abuseStart != -1) {
            val abuseEnd = url.indexOf("+path", abuseStart)
            if (abuseEnd > abuseStart + 13) {
                try {
                    handleCookies(Utils.decodeUrlUtf8(url.substring(abuseStart + 13, abuseEnd)))
                } catch (e: StringIndexOutOfBoundsException) {
                    if (MainActivity.DEBUG) {
                        Log.e(
                            TAG,
                            "handleCookiesFromUrl: invalid google abuse starting at $abuseStart and ending at $abuseEnd",
                            e
                        )
                    }
                }
            }
        }
    }

    private fun handleCookies(cookies: String?) {
        if (MainActivity.DEBUG) {
            Log.d(TAG, "handleCookies: cookies=${cookieNames(cookies)}")
        }
        if (cookies == null) {
            return
        }
        addYoutubeCookies(cookies)
    }

    private fun addYoutubeCookies(cookies: String) {
        if (cookies.contains("s_gl=") ||
            cookies.contains("goojf=") ||
            cookies.contains("VISITOR_INFO1_LIVE=") ||
            cookies.contains("GOOGLE_ABUSE_EXEMPTION=")
        ) {
            addCookie(cookies)
        }
    }

    private fun addCookie(cookie: String) {
        if (foundCookies.contains(cookie)) {
            return
        }

        foundCookies = when {
            foundCookies.isEmpty() || foundCookies.endsWith("; ") -> foundCookies + cookie
            foundCookies.endsWith(";") -> "$foundCookies $cookie"
            else -> "$foundCookies; $cookie"
        }
    }

    companion object {
        const val RECAPTCHA_REQUEST = 10
        const val RECAPTCHA_URL_EXTRA = "recaptcha_url_extra"
        val TAG: String = ReCaptchaActivity::class.java.toString()
        const val YT_URL = "https://www.youtube.com"
        const val RECAPTCHA_COOKIES_KEY = "recaptcha_cookies"

        /**
         * The cookies are stored in their own file, out of the default preferences: those go into
         * cloud backups, device transfers and manual exports, from which the cookies are to stay out.
         */
        const val RECAPTCHA_COOKIES_FILE = "recaptcha_cookies"

        private const val ENCRYPTED_PREFIX = "enc1:"
        private const val KEY_ALIAS = "cleanpipe_recaptcha_cookies_key"

        private fun secretBox(): SecretBox = AesGcmSecretBox { androidKeystoreKey(KEY_ALIAS) }

        private fun cookiePrefs(context: Context) = context.getSharedPreferences(RECAPTCHA_COOKIES_FILE, Context.MODE_PRIVATE)

        /**
         * Stores the exemption cookies encrypted (AES-GCM under an AndroidKeystore key), like
         * the YouTube account store: whoever copies the preference file must not be able to
         * replay the exemption. Values written by older builds are migrated on load.
         */
        @JvmStatic
        fun saveCookies(context: Context, cookies: String) {
            val prefs = cookiePrefs(context)
            val key = context.getString(R.string.recaptcha_cookies_key)
            val box = secretBox()
            val encrypted = ENCRYPTED_PREFIX +
                Base64.encode(box.encrypt(cookies.toByteArray(Charsets.UTF_8)))
            prefs.edit().putString(key, encrypted).apply()
        }

        /** The stored exemption cookies, or null when there are none or they no longer decrypt. */
        @JvmStatic
        fun loadCookies(context: Context): String? {
            val prefs = cookiePrefs(context)
            val key = context.getString(R.string.recaptcha_cookies_key)
            val stored = prefs.getString(key, null)?.takeIf { it.isNotEmpty() } ?: return null
            if (!stored.startsWith(ENCRYPTED_PREFIX)) {
                // Legacy plaintext value: migrate it to the encrypted form right away.
                saveCookies(context, stored)
                return stored
            }
            return try {
                secretBox().decrypt(Base64.decode(stored.removePrefix(ENCRYPTED_PREFIX)))
                    .decodeToString()
            } catch (_: GeneralSecurityException) {
                clearCookies(context)
                null
            } catch (_: IllegalArgumentException) {
                clearCookies(context)
                null
            }
        }

        @JvmStatic
        fun clearCookies(context: Context) {
            val prefs = cookiePrefs(context)
            val key = context.getString(R.string.recaptcha_cookies_key)
            prefs.edit().remove(key).apply()
        }

        @JvmStatic
        fun sanitizeRecaptchaUrl(url: String?): String = if (url.isNullOrBlank()) {
            YT_URL
        } else {
            url.replace("&pbj=1", "").replace("pbj=1&", "").replace("?pbj=1", "")
        }

        /**
         * Whether the challenge may be shown from this URL: HTTPS on a host Google operates
         * for the check and YouTube. A foreign HTTPS page can never become the challenge,
         * so its cookies are never harvested as exemption cookies.
         */
        @JvmStatic
        fun isAllowedWebViewUrl(url: String?): Boolean {
            if (url.isNullOrBlank()) {
                return false
            }
            return try {
                val parsed = URI(url)
                val host = parsed.host?.lowercase()
                "https".equals(parsed.scheme, ignoreCase = true) && host != null &&
                    (
                        host == "google.com" || host.endsWith(".google.com") ||
                            host == "youtube.com" || host.endsWith(".youtube.com")
                        )
            } catch (_: URISyntaxException) {
                false
            }
        }

        private fun cookieNames(cookies: String?): String? = cookies?.split(Regex("; *"))
            ?.joinToString("; ") { cookie ->
                val separator = cookie.indexOf('=')
                if (separator < 0) cookie else cookie.substring(0, separator)
            }

        private fun redactUrl(url: String): String {
            val abuseStart = url.indexOf("google_abuse=")
            if (abuseStart == -1) {
                return url
            }
            return url.substring(0, abuseStart + "google_abuse=".length) + "<redacted>"
        }
    }
}
