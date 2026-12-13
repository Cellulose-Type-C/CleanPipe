package org.cleanpipe.app.youtubeaccount

import android.annotation.SuppressLint
import android.os.Bundle
import android.os.CountDownTimer
import android.view.MenuItem
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.net.URI
import java.net.URISyntaxException
import java.util.concurrent.Executors
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import org.cleanpipe.app.R
import org.cleanpipe.app.databinding.ActivityYoutubeLoginBinding
import org.cleanpipe.app.newui.uiTheme
import org.cleanpipe.app.util.ThemeHelper
import org.cleanpipe.extractor.exceptions.NotSignedInException
import org.cleanpipe.ui.components.AndroidInfoDialogHandle
import org.cleanpipe.ui.components.InfoboxDoodle
import org.cleanpipe.ui.components.showInfoBoxDialog

/**
 * Lets the user sign in to YouTube on the page of Google, and keeps the session which results.
 *
 * The password is typed on the page of Google and never reaches the app: all the app gets are the
 * cookies of the session, which are only given to [YoutubeAccountManager] if YouTube accepts them.
 */
class YoutubeLoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityYoutubeLoginBinding
    private val background = Executors.newSingleThreadExecutor()
    private var checking = false
    private var warningTimer: CountDownTimer? = null
    private var warningDialog: AndroidInfoDialogHandle? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.setTheme(this)
        super.onCreate(savedInstanceState)
        binding = ActivityYoutubeLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            setTitle(R.string.youtube_account_login_title)
        }
        setResult(RESULT_CANCELED)

        with(binding.webView.settings) {
            // The page of Google needs both
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportMultipleWindows(false)
            // Google refuses to sign in in a web view of an app, which it recognizes by the
            // "wv" in the user agent. This makes it the same as the one of the browser.
            userAgentString = browserUserAgent(userAgentString)
        }
        binding.webView.webViewClient = LoginClient()
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(binding.webView, true)

        if (savedInstanceState == null) {
            showWarningDialog()
        }
    }

    private fun showWarningDialog() {
        val handle = showInfoBoxDialog(
            context = this,
            theme = uiTheme(this),
            title = getString(R.string.youtube_account_warning_title),
            message = getText(R.string.youtube_account_warning_message),
            primaryLabel = getString(R.string.youtube_account_continue_countdown, WARNING_COUNTDOWN_SECONDS),
            onPrimary = ::startLogin,
            doodle = InfoboxDoodle.CAUTION,
            primaryEnabled = false,
            secondaryLabel = getString(R.string.youtube_account_not_now),
            onSecondary = ::finish,
            onCancel = ::finish,
            onDismiss = {
                warningTimer?.cancel()
                warningTimer = null
                warningDialog = null
            }
        )
        warningDialog = handle

        warningTimer?.cancel()
        val timer = object : CountDownTimer(WARNING_COUNTDOWN_SECONDS * 1000L, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                val secondsLeft = ((millisUntilFinished + 999L) / 1000L).toInt().coerceAtLeast(1)
                handle.primaryLabel = getString(R.string.youtube_account_continue_countdown, secondsLeft)
            }

            override fun onFinish() {
                handle.primaryLabel = getString(R.string.youtube_account_continue)
                handle.primaryEnabled = true
            }
        }
        warningTimer = timer
        timer.start()
    }

    /** Starts from nothing, so that no session which was in the web view is taken for the user's. */
    private fun startLogin() {
        checking = false
        binding.checking.visibility = View.GONE
        CookieManager.getInstance().removeAllCookies {
            binding.webView.loadUrl(LOGIN_URL)
        }
    }

    private inner class LoginClient : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            // Only HTTPS, and main-frame navigations only on Google/YouTube hosts: a page
            // linked from YouTube must not be able to navigate this sign-in screen to a
            // look-alike sign-in page on an attacker host. Subresources keep the plain
            // HTTPS rule (they cannot show a fake sign-in form).
            if (!request.isForMainFrame) {
                return request.url.scheme != "https"
            }
            return !isAllowedLoginNavigation(request.url.toString())
        }

        override fun onPageFinished(view: WebView, url: String) {
            if (!checking && isSignedInLandingPage(url)) {
                completeIfSignedIn(view)
            }
        }
    }

    private fun completeIfSignedIn(view: WebView) {
        val cookies = YoutubeAccountManager.parseCookies(CookieManager.getInstance().getCookie(YOUTUBE_URL))
        if (!YoutubeAccountManager.hasSession(cookies)) {
            return
        }

        checking = true
        binding.checking.visibility = View.VISIBLE
        // Asking the page for what it knows about the account which is used. A brand account is
        // identified by it.
        view.evaluateJavascript(DATASYNC_ID_SCRIPT) { result ->
            signIn(cookies, parseJavascriptString(result))
        }
    }

    private fun signIn(cookies: Map<String, String>, dataSyncId: String?) {
        background.execute {
            val failure: Exception? = try {
                YoutubeAccounts.manager.signIn(cookies, dataSyncId)
                null
            } catch (e: Exception) {
                e
            }
            runOnUiThread { onSignInFinished(failure) }
        }
    }

    private fun onSignInFinished(failure: Exception?) {
        if (isFinishing || isDestroyed) {
            return
        }
        if (failure == null) {
            val state = YoutubeAccounts.manager.state.value as? YoutubeAccountManager.State.SignedIn
            val name = state?.name
            Toast.makeText(
                this,
                if (name != null) getString(R.string.youtube_account_signed_in_as_toast, name) else getString(R.string.youtube_account_signed_in_toast),
                Toast.LENGTH_SHORT
            ).show()
            setResult(RESULT_OK)
            // So that the first age restricted video does not wait for it
            YoutubeAccounts.prepareJavaScriptInBackground()
            finish()
            return
        }

        val rejected = failure is NotSignedInException
        showInfoBoxDialog(
            context = this,
            theme = uiTheme(this),
            title = getString(if (rejected) R.string.youtube_account_rejected_title else R.string.youtube_account_network_title),
            message = getString(if (rejected) R.string.youtube_account_rejected_message else R.string.youtube_account_network_message),
            primaryLabel = getString(R.string.youtube_account_try_again),
            onPrimary = ::startLogin,
            doodle = InfoboxDoodle.OFFLINE,
            secondaryLabel = getString(R.string.youtube_account_close),
            onSecondary = ::finish,
            onCancel = ::finish
        )
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (binding.webView.canGoBack() && !checking) {
            binding.webView.goBack()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onDestroy() {
        warningTimer?.cancel()
        warningTimer = null
        warningDialog?.dismiss()
        warningDialog = null
        // Leave nothing of the session in the web view: it is kept in the encrypted store only
        YoutubeAccounts.clearWebSession()
        binding.webView.apply {
            stopLoading()
            clearHistory()
            clearCache(true)
            destroy()
        }
        background.shutdown()
        super.onDestroy()
    }

    companion object {
        private const val YOUTUBE_URL = "https://www.youtube.com"
        private const val WARNING_COUNTDOWN_SECONDS = 5

        /** The sign in of Google, which goes on to YouTube and signs in there too. */
        private const val LOGIN_URL = "https://accounts.google.com/ServiceLogin?service=youtube&continue=" +
            "https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26next%3D%252F"

        /** Returns what the website calls the account which is used, or null. */
        private const val DATASYNC_ID_SCRIPT =
            "(function(){try{var c=window.ytcfg;var v=c&&c.get?c.get('DATASYNC_ID'):null;" +
                "return v?String(v):null;}catch(e){return null;}})()"

        private val WEB_VIEW_MARKERS = Regex("; wv|\\sVersion/\\d+\\.\\d+")

        /** The user agent of the web view, as the browser which it is made from has it. */
        fun browserUserAgent(webViewUserAgent: String): String = webViewUserAgent.replace(WEB_VIEW_MARKERS, "")

        /**
         * Whether the sign-in flow may navigate to this page: HTTPS on a host Google operates
         * for sign-in and YouTube. Attackers cannot register subdomains of these, so a
         * look-alike sign-in page cannot be swapped in through a link.
         */
        fun isAllowedLoginNavigation(url: String?): Boolean {
            if (url.isNullOrBlank()) return false
            val parsed = try {
                URI(url)
            } catch (e: URISyntaxException) {
                return false
            }
            val host = parsed.host?.lowercase() ?: return false
            return parsed.scheme.equals("https", ignoreCase = true) &&
                (
                    host == "google.com" || host.endsWith(".google.com") ||
                        host == "youtube.com" || host.endsWith(".youtube.com")
                    )
        }

        /**
         * Whether a page is where signing in ends up, on YouTube and not on one of the pages on
         * the way, which have not got all the cookies yet.
         */
        fun isSignedInLandingPage(url: String): Boolean {
            val parsed = try {
                URI(url)
            } catch (e: URISyntaxException) {
                return false
            }
            val host = parsed.host?.lowercase() ?: return false
            return parsed.scheme == "https" && host in LANDING_HOSTS &&
                parsed.path?.startsWith("/signin") != true
        }

        private val LANDING_HOSTS = setOf("youtube.com", "www.youtube.com", "m.youtube.com")

        /** Decodes what `evaluateJavascript` returns, which is JSON, to the string it holds. */
        fun parseJavascriptString(result: String?): String? {
            if (result.isNullOrBlank()) return null
            return try {
                when (val element = Json.parseToJsonElement(result)) {
                    is JsonNull -> null
                    is JsonPrimitive -> element.takeIf { it.isString }?.content?.takeIf { it.isNotEmpty() }
                    else -> null
                }
            } catch (e: kotlinx.serialization.SerializationException) {
                null
            }
        }
    }
}
