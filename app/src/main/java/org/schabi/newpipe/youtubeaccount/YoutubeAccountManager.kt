package org.schabi.newpipe.youtubeaccount

import java.io.IOException
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import org.schabi.newpipe.extractor.exceptions.NotSignedInException
import org.schabi.newpipe.extractor.services.youtube.YoutubeAccountInfo
import org.schabi.newpipe.extractor.services.youtube.YoutubeAuthProvider

/**
 * The account which the user signed in to YouTube with, which the extractor uses for its requests
 * if there is one.
 *
 * @param store where the account is kept
 * @param accountChanged called after the user signed in or out, so that what was learnt about
 * the previous account is forgotten
 * @param clearWebSession removes the session which the sign in left in the web view, so that the
 * account only lives in the encrypted [store]
 * @param fetchAccountInfo asks YouTube who is signed in, which is also how it is known to accept
 * the session. It throws a [NotSignedInException] if it does not.
 * @param background runs what must not block the thread which a request is made on
 */
class YoutubeAccountManager(
    private val store: YoutubeAccountStore,
    private val accountChanged: () -> Unit,
    private val clearWebSession: () -> Unit,
    private val fetchAccountInfo: () -> YoutubeAccountInfo,
    private val background: Executor
) : YoutubeAuthProvider {

    /** What the user sees: whether, and as whom, they are signed in. */
    sealed interface State {
        data object SignedOut : State

        data class SignedIn(val name: String?, val handle: String?, val avatarUrl: String?) : State

        /** YouTube stopped accepting the session, so the user has to sign in again. */
        data class SessionExpired(val name: String?) : State
    }

    /**
     * Read for every request, so it is kept in memory. It is only changed by [setAccount].
     */
    @Volatile
    private var account: YoutubeAccount? = null

    private val mutableState = MutableStateFlow<State>(State.SignedOut)
    val state: StateFlow<State> = mutableState.asStateFlow()

    private val validating = AtomicBoolean(false)

    /** Reads the account which was kept. Call it once, before anything is requested. */
    fun load() {
        setAccount(store.load())
    }

    val isSignedIn: Boolean get() = account?.takeUnless { it.sessionExpired } != null

    // What the extractor asks for

    override fun getCookies(): Map<String, String>? = account?.takeUnless { it.sessionExpired }?.cookies

    override fun getAuthUser(): Int = account?.authUser ?: 0

    override fun getOnBehalfOfUser(): String? = account?.onBehalfOfUser

    /**
     * YouTube answered a request of the account as if nobody was signed in. This is also what a
     * request which is refused for another reason looks like, so ask YouTube who is signed in
     * before deciding that the session is over.
     */
    override fun onSessionRejected() {
        if (account == null || !validating.compareAndSet(false, true)) {
            return
        }
        background.execute {
            try {
                // The extractor reports a rejection while this runs too, which is ignored
                fetchAccountInfo()
            } catch (e: NotSignedInException) {
                markExpired()
            } catch (e: IOException) {
                // Not known, try again at the next rejection
            } catch (e: ExtractionException) {
                // The same
            } finally {
                validating.set(false)
            }
        }
    }

    // What the user does

    /**
     * Uses the cookies which signing in in the web view produced, if YouTube accepts them. It
     * makes a request, so it must not be called from the main thread.
     *
     * @param cookies the cookies of the session by name
     * @param dataSyncId the `DATASYNC_ID` of the page, which says if a brand account is used
     * @throws NotSignedInException if YouTube does not accept the session
     * @throws IOException if YouTube could not be reached to check it
     */
    @Throws(NotSignedInException::class, IOException::class)
    fun signIn(cookies: Map<String, String>, dataSyncId: String?) {
        val previous = account
        val candidate = YoutubeAccount(
            cookies = cookies,
            onBehalfOfUser = delegatedSessionId(dataSyncId)
        )
        // Installed to be able to ask YouTube, and removed if it does not accept it
        account = candidate
        accountChanged()

        val info = try {
            validating.set(true)
            fetchAccountInfo()
        } catch (e: Exception) {
            account = previous
            accountChanged()
            when (e) {
                is NotSignedInException, is IOException -> throw e
                else -> throw IOException("Could not check the account", e)
            }
        } finally {
            validating.set(false)
        }

        val signedIn = candidate.copy(name = info.name(), handle = info.handle(), avatarUrl = info.avatarUrl())
        store.save(signedIn)
        setAccount(signedIn)
    }

    fun signOut() {
        store.clear()
        setAccount(null)
        clearWebSession()
        accountChanged()
    }

    private fun markExpired() {
        val expired = account?.copy(sessionExpired = true) ?: return
        store.save(expired)
        setAccount(expired)
        accountChanged()
    }

    private fun setAccount(newAccount: YoutubeAccount?) {
        account = newAccount
        mutableState.value = when {
            newAccount == null -> State.SignedOut
            newAccount.sessionExpired -> State.SessionExpired(newAccount.name)
            else -> State.SignedIn(newAccount.name, newAccount.handle, newAccount.avatarUrl)
        }
    }

    companion object {
        /**
         * Which brand account is used, from the `DATASYNC_ID` which the website knows it by.
         *
         * It is `"<account>||<user>"` when a brand account is used, and `"<user>||"` for the
         * Google account itself, which needs no identifier.
         *
         * @return the identifier of the brand account, or `null` if there is none
         */
        fun delegatedSessionId(dataSyncId: String?): String? {
            if (dataSyncId.isNullOrBlank() || "||" !in dataSyncId) {
                return null
            }
            val (first, second) = dataSyncId.split("||", limit = 2)
            return first.takeIf { second.isNotEmpty() && it.isNotEmpty() }
        }

        /**
         * Parses what `CookieManager.getCookie()` returns: `name=value` pairs separated by `; `.
         * Values can contain `=`.
         */
        fun parseCookies(cookieHeader: String?): Map<String, String> {
            if (cookieHeader.isNullOrBlank()) {
                return emptyMap()
            }
            val cookies = LinkedHashMap<String, String>()
            for (pair in cookieHeader.split(';')) {
                val trimmed = pair.trim()
                val separator = trimmed.indexOf('=')
                // A cookie without a name is not one
                if (separator > 0) {
                    cookies[trimmed.substring(0, separator).trim()] = trimmed.substring(separator + 1).trim()
                }
            }
            return cookies
        }

        /** Whether the cookies are those of a signed in session. */
        fun hasSession(cookies: Map<String, String>): Boolean = "SAPISID" in cookies || "__Secure-3PAPISID" in cookies
    }
}
