package org.schabi.newpipe.youtubeaccount

import java.io.IOException
import java.util.concurrent.Executor
import javax.crypto.KeyGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.exceptions.NotSignedInException
import org.schabi.newpipe.extractor.services.youtube.YoutubeAccountInfo

class YoutubeAccountManagerTest {

    private val preferences = FakeSharedPreferences()
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val store = YoutubeAccountStore(preferences, AesGcmSecretBox { key })

    private var accountChanges = 0
    private var webSessionsCleared = 0
    private var infoRequests = 0
    private var info: () -> YoutubeAccountInfo = { YoutubeAccountInfo("Test User", "@test", "x@example.org", "https://a") }
    private val pending = mutableListOf<Runnable>()
    private val background = Executor { pending += it }

    private fun manager(): YoutubeAccountManager = YoutubeAccountManager(
        store = store,
        accountChanged = { accountChanges++ },
        clearWebSession = { webSessionsCleared++ },
        fetchAccountInfo = {
            infoRequests++
            info()
        },
        background = background
    )

    private fun runBackground() {
        while (pending.isNotEmpty()) pending.removeAt(0).run()
    }

    private val cookies = mapOf("SAPISID" to "sapisid", "SID" to "sid")

    // Signing in

    @Test
    fun nobodyIsSignedInAtFirst() {
        val manager = manager().apply { load() }

        assertFalse(manager.isSignedIn)
        assertNull(manager.cookies)
        assertEquals(YoutubeAccountManager.State.SignedOut, manager.state.value)
    }

    @Test
    fun signingInKeepsTheAccountWhichYouTubeAccepts() {
        val manager = manager().apply { load() }

        manager.signIn(cookies, null)

        assertTrue(manager.isSignedIn)
        assertEquals(cookies, manager.cookies)
        assertEquals(
            YoutubeAccountManager.State.SignedIn("Test User", "@test", "https://a"),
            manager.state.value
        )
        // And it is still there after the app restarts
        val restarted = manager().apply { load() }
        assertEquals(cookies, restarted.cookies)
        assertEquals("Test User", (restarted.state.value as YoutubeAccountManager.State.SignedIn).name)
    }

    @Test
    fun theExtractorIsToldWhenTheAccountChanges() {
        manager().apply { load() }.signIn(cookies, null)

        // Once to be able to ask YouTube
        assertEquals(1, accountChanges)
        assertEquals(1, infoRequests)
    }

    @Test
    fun accountWhichYouTubeRefusesIsNotKept() {
        info = { throw NotSignedInException("refused") }
        val manager = manager().apply { load() }

        assertThrows(NotSignedInException::class.java) { manager.signIn(cookies, null) }

        assertFalse(manager.isSignedIn)
        assertNull(manager.cookies)
        assertNull(store.load())
        assertTrue(preferences.values.isEmpty())
        // The cookies were removed from the requests again
        assertEquals(2, accountChanges)
    }

    @Test
    fun accountWhichCouldNotBeCheckedIsNotKept() {
        info = { throw IOException("offline") }
        val manager = manager().apply { load() }

        assertThrows(IOException::class.java) { manager.signIn(cookies, null) }

        assertFalse(manager.isSignedIn)
        assertNull(store.load())
    }

    @Test
    fun otherFailuresOfTheCheckAreIoErrors() {
        info = { throw org.schabi.newpipe.extractor.exceptions.ParsingException("unexpected") }
        val manager = manager().apply { load() }

        assertThrows(IOException::class.java) { manager.signIn(cookies, null) }

        assertFalse(manager.isSignedIn)
    }

    @Test
    fun failedSignInKeepsThePreviousAccount() {
        val manager = manager().apply { load() }
        manager.signIn(cookies, null)
        info = { throw NotSignedInException("refused") }

        assertThrows(NotSignedInException::class.java) {
            manager.signIn(mapOf("SAPISID" to "other"), null)
        }

        assertEquals(cookies, manager.cookies)
        assertEquals(cookies, store.load()?.cookies)
    }

    @Test
    fun brandAccountIsTakenFromTheDataSyncId() {
        val manager = manager().apply { load() }

        manager.signIn(cookies, "1234567890||987654321")

        assertEquals("1234567890", manager.onBehalfOfUser)
        assertEquals("1234567890", store.load()?.onBehalfOfUser)
    }

    @Test
    fun googleAccountHasNoBrandAccount() {
        val manager = manager().apply { load() }

        manager.signIn(cookies, "987654321||")

        assertNull(manager.onBehalfOfUser)
        assertEquals(0, manager.authUser)
    }

    // Signing out

    @Test
    fun signingOutRemovesEverything() {
        val manager = manager().apply { load() }
        manager.signIn(cookies, null)

        manager.signOut()

        assertFalse(manager.isSignedIn)
        assertNull(manager.cookies)
        assertNull(store.load())
        assertTrue(preferences.values.isEmpty())
        assertEquals(YoutubeAccountManager.State.SignedOut, manager.state.value)
        assertEquals(1, webSessionsCleared)
    }

    // A session which ends

    @Test
    fun rejectedSessionWhichYouTubeConfirmsIsOver() {
        val manager = manager().apply { load() }
        manager.signIn(cookies, null)
        infoRequests = 0
        info = { throw NotSignedInException("refused") }

        manager.onSessionRejected()
        runBackground()

        assertEquals(1, infoRequests)
        assertFalse(manager.isSignedIn)
        // The requests are anonymous from now on
        assertNull(manager.cookies)
        assertEquals(YoutubeAccountManager.State.SessionExpired("Test User"), manager.state.value)
        // And it is remembered
        assertTrue(store.load()!!.sessionExpired)
        assertEquals(YoutubeAccountManager.State.SessionExpired("Test User"), manager().apply { load() }.state.value)
    }

    @Test
    fun rejectedSessionWhichYouTubeAcceptsIsKept() {
        val manager = manager().apply { load() }
        manager.signIn(cookies, null)

        manager.onSessionRejected()
        runBackground()

        assertTrue(manager.isSignedIn)
        assertEquals(cookies, manager.cookies)
    }

    @Test
    fun rejectionWhichCouldNotBeCheckedKeepsTheSession() {
        val manager = manager().apply { load() }
        manager.signIn(cookies, null)
        info = { throw IOException("offline") }

        manager.onSessionRejected()
        runBackground()

        assertTrue(manager.isSignedIn)
    }

    @Test
    fun rejectionsWhileCheckingAreChecked() {
        val manager = manager().apply { load() }
        manager.signIn(cookies, null)
        infoRequests = 0

        manager.onSessionRejected()
        manager.onSessionRejected()
        manager.onSessionRejected()

        // One check, whatever the number of requests which were refused in the meantime
        assertEquals(1, pending.size)
        runBackground()
        assertEquals(1, infoRequests)
    }

    @Test
    fun checkCanBeRepeatedAfterItFinished() {
        val manager = manager().apply { load() }
        manager.signIn(cookies, null)
        infoRequests = 0

        manager.onSessionRejected()
        runBackground()
        manager.onSessionRejected()
        runBackground()

        assertEquals(2, infoRequests)
    }

    @Test
    fun rejectionWithoutAnAccountIsIgnored() {
        val manager = manager().apply { load() }

        manager.onSessionRejected()

        assertTrue(pending.isEmpty())
    }

    @Test
    fun rejectionDuringTheCheckOfASignInIsIgnored() {
        lateinit var manager: YoutubeAccountManager
        info = {
            // What the extractor does when YouTube answers the check as signed out
            manager.onSessionRejected()
            YoutubeAccountInfo("Test User", null, null, null)
        }
        manager = manager().apply { load() }

        manager.signIn(cookies, null)

        assertTrue(pending.isEmpty())
        assertTrue(manager.isSignedIn)
    }

    @Test
    fun expiredSessionCanBeReplacedBySigningInAgain() {
        val manager = manager().apply { load() }
        manager.signIn(cookies, null)
        info = { throw NotSignedInException("refused") }
        manager.onSessionRejected()
        runBackground()
        assertFalse(manager.isSignedIn)

        info = { YoutubeAccountInfo("Test User", null, null, null) }
        manager.signIn(mapOf("SAPISID" to "new"), null)

        assertTrue(manager.isSignedIn)
        assertEquals(mapOf("SAPISID" to "new"), manager.cookies)
        assertFalse(store.load()!!.sessionExpired)
    }

    // Helpers

    @Test
    fun delegatedSessionIdFollowsTheDataSyncId() {
        assertEquals("123", YoutubeAccountManager.delegatedSessionId("123||456"))
        assertNull(YoutubeAccountManager.delegatedSessionId("456||"))
        assertNull(YoutubeAccountManager.delegatedSessionId("||456"))
        assertNull(YoutubeAccountManager.delegatedSessionId("456"))
        assertNull(YoutubeAccountManager.delegatedSessionId(""))
        assertNull(YoutubeAccountManager.delegatedSessionId("   "))
        assertNull(YoutubeAccountManager.delegatedSessionId(null))
    }

    @Test
    fun cookiesAreParsedFromTheHeaderOfTheWebView() {
        assertEquals(
            mapOf("SAPISID" to "a/b-c", "LOGIN_INFO" to "x:y=z==", "PREF" to "f1=2&f6=3"),
            YoutubeAccountManager.parseCookies("SAPISID=a/b-c; LOGIN_INFO=x:y=z==;PREF=f1=2&f6=3")
        )
        assertEquals(mapOf("A" to ""), YoutubeAccountManager.parseCookies("A="))
    }

    @Test
    fun noCookiesAreParsedFromNothing() {
        assertEquals(emptyMap<String, String>(), YoutubeAccountManager.parseCookies(null))
        assertEquals(emptyMap<String, String>(), YoutubeAccountManager.parseCookies(""))
        assertEquals(emptyMap<String, String>(), YoutubeAccountManager.parseCookies("garbage; =x"))
    }

    @Test
    fun sessionNeedsOneOfTheCookiesOfASignedInUser() {
        assertTrue(YoutubeAccountManager.hasSession(mapOf("SAPISID" to "x")))
        assertTrue(YoutubeAccountManager.hasSession(mapOf("__Secure-3PAPISID" to "x")))
        assertFalse(YoutubeAccountManager.hasSession(mapOf("SID" to "x", "PREF" to "y")))
        assertFalse(YoutubeAccountManager.hasSession(emptyMap()))
    }
}
