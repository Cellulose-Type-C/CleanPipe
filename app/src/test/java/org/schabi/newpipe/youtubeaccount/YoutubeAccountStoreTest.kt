package org.schabi.newpipe.youtubeaccount

import javax.crypto.KeyGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YoutubeAccountStoreTest {

    private val preferences = FakeSharedPreferences()
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val store = YoutubeAccountStore(preferences, AesGcmSecretBox { key })

    private val account = YoutubeAccount(
        cookies = mapOf("SAPISID" to "secret-sapisid-value", "SID" to "secret-sid-value"),
        authUser = 1,
        onBehalfOfUser = "1234567890",
        name = "Test User",
        handle = "@test",
        avatarUrl = "https://yt3.ggpht.com/a",
        sessionExpired = false
    )

    @Test
    fun nothingIsStoredAtFirst() {
        assertNull(store.load())
    }

    @Test
    fun savedAccountIsLoadedAgain() {
        store.save(account)

        assertEquals(account, store.load())
    }

    @Test
    fun savingAgainReplacesTheAccount() {
        store.save(account)
        val expired = account.copy(sessionExpired = true)

        store.save(expired)

        assertEquals(expired, store.load())
    }

    @Test
    fun cookiesAreNotInTheFileInPlainText() {
        store.save(account)

        val stored = preferences.values.values.joinToString { it.toString() }
        assertFalse(stored.contains("secret-sapisid-value"))
        assertFalse(stored.contains("secret-sid-value"))
        assertFalse(stored.contains("Test User"))
    }

    @Test
    fun clearRemovesTheAccount() {
        store.save(account)

        store.clear()

        assertNull(store.load())
        assertTrue(preferences.values.isEmpty())
    }

    @Test
    fun accountWhichCannotBeDecryptedIsRemoved() {
        store.save(account)
        val otherKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val otherStore = YoutubeAccountStore(preferences, AesGcmSecretBox { otherKey })

        assertNull(otherStore.load())
        assertTrue(preferences.values.isEmpty())
    }

    @Test
    fun garbageIsRemovedAndIsNoAccount() {
        preferences.values["account"] = "not base64 at all !!!"
        assertNull(store.load())
        assertTrue(preferences.values.isEmpty())

        preferences.values["account"] = "AAAAAAAAAAAAAAAAAAAAAAAAAAAA"
        assertNull(store.load())
        assertTrue(preferences.values.isEmpty())
    }

    @Test
    fun accountWhichIsNotWhatIsExpectedIsRemoved() {
        // Properly encrypted, but not an account
        val box = AesGcmSecretBox { key }
        preferences.values["account"] = kotlin.io.encoding.Base64.encode(box.encrypt("[1,2".encodeToByteArray()))

        assertNull(store.load())
        assertTrue(preferences.values.isEmpty())
    }

    @Test
    fun accountIsNotPrintedWithItsCookies() {
        val printed = account.toString()

        assertFalse(printed.contains("secret-sapisid-value"))
        assertFalse(printed.contains("secret-sid-value"))
    }
}
