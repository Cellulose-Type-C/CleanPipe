package org.cleanpipe.app.youtubeaccount

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YoutubeLoginActivityTest {

    @Test
    fun webViewMarkersAreRemovedFromTheUserAgent() {
        val webView = "Mozilla/5.0 (Linux; Android 13; Pixel 6 Build/TQ3A.230901.001; wv) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/120.0.6099.230 Mobile Safari/537.36"

        assertEquals(
            "Mozilla/5.0 (Linux; Android 13; Pixel 6 Build/TQ3A.230901.001) " +
                "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.6099.230 Mobile Safari/537.36",
            YoutubeLoginActivity.browserUserAgent(webView)
        )
    }

    @Test
    fun userAgentWithoutMarkersIsNotChanged() {
        val browser = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/120.0.0.0 Safari/537.36"

        assertEquals(browser, YoutubeLoginActivity.browserUserAgent(browser))
    }

    @Test
    fun landingPagesOfYouTubeEndTheSignIn() {
        assertTrue(YoutubeLoginActivity.isSignedInLandingPage("https://www.youtube.com/"))
        assertTrue(YoutubeLoginActivity.isSignedInLandingPage("https://m.youtube.com/?noapp=1"))
        assertTrue(YoutubeLoginActivity.isSignedInLandingPage("https://youtube.com/feed/you"))
    }

    @Test
    fun pagesOnTheWayDoNot() {
        assertFalse(YoutubeLoginActivity.isSignedInLandingPage("https://accounts.google.com/v3/signin/identifier"))
        assertFalse(YoutubeLoginActivity.isSignedInLandingPage("https://accounts.youtube.com/accounts/SetSID"))
        assertFalse(YoutubeLoginActivity.isSignedInLandingPage("https://www.youtube.com/signin?action_handle_signin=true"))
        assertFalse(YoutubeLoginActivity.isSignedInLandingPage("https://myaccount.google.com/"))
    }

    @Test
    fun otherSitesNeverDo() {
        assertFalse(YoutubeLoginActivity.isSignedInLandingPage("https://evil.example/www.youtube.com/"))
        assertFalse(YoutubeLoginActivity.isSignedInLandingPage("https://www.youtube.com.evil.example/"))
        assertFalse(YoutubeLoginActivity.isSignedInLandingPage("https://notyoutube.com/"))
        assertFalse(YoutubeLoginActivity.isSignedInLandingPage("http://www.youtube.com/"))
        assertFalse(YoutubeLoginActivity.isSignedInLandingPage("javascript:alert(1)"))
        assertFalse(YoutubeLoginActivity.isSignedInLandingPage("not a url"))
        assertFalse(YoutubeLoginActivity.isSignedInLandingPage(""))
    }

    @Test
    fun loginNavigationStaysOnGoogleAndYouTubeHosts() {
        assertTrue(YoutubeLoginActivity.isAllowedLoginNavigation("https://accounts.google.com/v3/signin/identifier"))
        assertTrue(YoutubeLoginActivity.isAllowedLoginNavigation("https://consent.google.com/"))
        assertTrue(YoutubeLoginActivity.isAllowedLoginNavigation("https://www.youtube.com/"))
        assertFalse(YoutubeLoginActivity.isAllowedLoginNavigation("https://evil.example/signin"))
        assertFalse(YoutubeLoginActivity.isAllowedLoginNavigation("https://google.com.evil.example/"))
        assertFalse(YoutubeLoginActivity.isAllowedLoginNavigation("https://notgoogle.com/"))
        assertFalse(YoutubeLoginActivity.isAllowedLoginNavigation("http://accounts.google.com/"))
        assertFalse(YoutubeLoginActivity.isAllowedLoginNavigation(null))
    }

    @Test
    fun javascriptResultsAreDecoded() {
        assertEquals("123||456", YoutubeLoginActivity.parseJavascriptString("\"123||456\""))
        assertEquals("a\"b", YoutubeLoginActivity.parseJavascriptString("\"a\\\"b\""))
    }

    @Test
    fun javascriptResultsWhichAreNotStringsAreNothing() {
        assertNull(YoutubeLoginActivity.parseJavascriptString("null"))
        assertNull(YoutubeLoginActivity.parseJavascriptString(null))
        assertNull(YoutubeLoginActivity.parseJavascriptString(""))
        assertNull(YoutubeLoginActivity.parseJavascriptString("\"\""))
        assertNull(YoutubeLoginActivity.parseJavascriptString("42"))
        assertNull(YoutubeLoginActivity.parseJavascriptString("true"))
        assertNull(YoutubeLoginActivity.parseJavascriptString("{\"a\":1}"))
        assertNull(YoutubeLoginActivity.parseJavascriptString("not json"))
    }
}
