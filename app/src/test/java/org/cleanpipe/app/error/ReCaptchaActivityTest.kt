package org.cleanpipe.app.error

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReCaptchaActivityTest {
    private fun assertSanitized(expected: String, actual: String?) {
        assertEquals(expected, ReCaptchaActivity.sanitizeRecaptchaUrl(actual))
    }

    @Test fun `null, empty or blank url is sanitized correctly`() {
        assertSanitized(ReCaptchaActivity.YT_URL, null)
        assertSanitized(ReCaptchaActivity.YT_URL, "")
        assertSanitized(ReCaptchaActivity.YT_URL, "  \n \t ")
    }

    @Test fun `YouTube url containing pbj=1 is sanitized correctly`() {
        val sanitizedUrl = "https://m.youtube.com/results?search_query=test"
        assertSanitized(sanitizedUrl, "https://m.youtube.com/results?search_query=test")
        assertSanitized(sanitizedUrl, "https://m.youtube.com/results?search_query=test&pbj=1&pbj=1")
        assertSanitized(sanitizedUrl, "https://m.youtube.com/results?pbj=1&search_query=test")
        assertSanitized("pbj://pbj.pbj.pbj/pbj", "pbj://pbj.pbj.pbj/pbj?pbj=1")
        assertSanitized("http://www.host.com/b?p1=7&p2=9", "http://www.host.com/b?p1=7&pbj=1&p2=9")
        assertSanitized("http://www.host.com/a?pbj=0", "http://www.host.com/a?pbj=0")
    }

    @Test fun `WebView allows only https urls with a host`() {
        assertTrue(ReCaptchaActivity.isAllowedWebViewUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(ReCaptchaActivity.isAllowedWebViewUrl("https://accounts.google.com/v3/signin"))
        assertTrue(ReCaptchaActivity.isAllowedWebViewUrl("https://www.google.com/sorry/index"))
        assertFalse(ReCaptchaActivity.isAllowedWebViewUrl("https://evil.example/recaptcha"))
        assertFalse(ReCaptchaActivity.isAllowedWebViewUrl("https://google.com.evil.example/"))
        assertFalse(ReCaptchaActivity.isAllowedWebViewUrl("http://www.youtube.com/"))
        assertFalse(ReCaptchaActivity.isAllowedWebViewUrl("javascript:alert(1)"))
        assertFalse(ReCaptchaActivity.isAllowedWebViewUrl("file:///data/local/tmp/test.html"))
        assertFalse(ReCaptchaActivity.isAllowedWebViewUrl("intent://scan/#Intent;end"))
        assertFalse(ReCaptchaActivity.isAllowedWebViewUrl("https:///missing-host"))
        assertFalse(ReCaptchaActivity.isAllowedWebViewUrl(""))
        assertFalse(ReCaptchaActivity.isAllowedWebViewUrl(null))
    }
}
