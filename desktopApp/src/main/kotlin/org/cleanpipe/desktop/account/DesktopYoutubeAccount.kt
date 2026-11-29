package org.cleanpipe.desktop.account

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.cleanpipe.desktop.data.DesktopPaths
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import org.schabi.newpipe.extractor.exceptions.NotSignedInException
import org.schabi.newpipe.extractor.services.youtube.YoutubeAuthProvider

@Serializable
data class DesktopYoutubeAccount(
    val cookies: Map<String, String>,
    val authUser: Int = 0,
    val onBehalfOfUser: String? = null,
    val name: String? = null,
    val handle: String? = null,
    val avatarUrl: String? = null,
    val sessionExpired: Boolean = false
)

internal object DesktopDiagnosticsLog {
    private const val MAX_LINES = 500
    private val entries = CopyOnWriteArrayList<String>()
    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines: StateFlow<List<String>> = _lines.asStateFlow()

    fun add(line: String) {
        entries.add(line)
        while (entries.size > MAX_LINES) {
            entries.removeAt(0)
        }
        _lines.value = entries.toList()
    }

    fun clear() {
        entries.clear()
        _lines.value = emptyList()
    }
}

internal class DesktopYoutubeAccountManager(
    private val accountFile: File = DesktopPaths.accountFile,
    private val onAccountChanged: () -> Unit
) : YoutubeAuthProvider {

    sealed interface State {
        data object SignedOut : State
        data class SignedIn(val name: String?, val handle: String?, val avatarUrl: String?) : State
        data class SessionExpired(val name: String?) : State
    }

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val background = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YouTubeAccount").apply { isDaemon = true }
    }
    private val validating = AtomicBoolean(false)

    @Volatile
    private var account: DesktopYoutubeAccount? = null

    private val _state = MutableStateFlow<State>(State.SignedOut)
    val state: StateFlow<State> = _state.asStateFlow()

    val isSignedIn: Boolean get() = account?.takeUnless { it.sessionExpired } != null

    fun load() {
        val loaded = if (accountFile.isFile) {
            runCatching { json.decodeFromString<DesktopYoutubeAccount>(accountFile.readText()) }.getOrNull()
        } else null
        setAccount(loaded)
    }

    override fun getCookies(): Map<String, String>? = account?.takeUnless { it.sessionExpired }?.cookies
    override fun getAuthUser(): Int = account?.authUser ?: 0
    override fun getOnBehalfOfUser(): String? = account?.onBehalfOfUser

    override fun onSessionRejected() {
        if (account == null || !validating.compareAndSet(false, true)) return
        background.execute {
            try {
                ServiceList.YouTube.getAccountInfo()
            } catch (_: NotSignedInException) {
                markExpired()
            } catch (_: IOException) {
            } catch (_: ExtractionException) {
            } finally {
                validating.set(false)
            }
        }
    }

    @Throws(NotSignedInException::class, IOException::class)
    fun signInWithCookies(cookieInput: String, dataSyncId: String? = null) {
        val parsed = parseFlexibleCookies(cookieInput)
        signIn(parsed, dataSyncId)
    }

    @Throws(NotSignedInException::class, IOException::class)
    fun signIn(cookies: Map<String, String>, dataSyncId: String? = null) {
        require(hasSession(cookies)) { "Missing SAPISID or __Secure-3PAPISID cookie from youtube.com" }
        val previous = account
        val candidate = DesktopYoutubeAccount(
            cookies = cookies,
            onBehalfOfUser = delegatedSessionId(dataSyncId)
        )
        account = candidate
        onAccountChanged()
        val info = try {
            validating.set(true)
            ServiceList.YouTube.getAccountInfo()
        } catch (e: Exception) {
            account = previous
            onAccountChanged()
            when (e) {
                is NotSignedInException, is IOException -> throw e
                else -> throw IOException("Could not validate YouTube session", e)
            }
        } finally {
            validating.set(false)
        }
        val signedIn = candidate.copy(name = info.name(), handle = info.handle(), avatarUrl = info.avatarUrl())
        save(signedIn)
        setAccount(signedIn)
    }

    fun signOut() {
        runCatching { accountFile.delete() }
        setAccount(null)
        onAccountChanged()
    }

    private fun markExpired() {
        val expired = account?.copy(sessionExpired = true) ?: return
        save(expired)
        setAccount(expired)
        onAccountChanged()
    }

    private fun setAccount(newAccount: DesktopYoutubeAccount?) {
        account = newAccount
        _state.value = when {
            newAccount == null -> State.SignedOut
            newAccount.sessionExpired -> State.SessionExpired(newAccount.name)
            else -> State.SignedIn(newAccount.name, newAccount.handle, newAccount.avatarUrl)
        }
    }

    private fun save(acc: DesktopYoutubeAccount) {
        runCatching {
            accountFile.parentFile?.mkdirs()
            accountFile.writeText(json.encodeToString(acc))
            runCatching {
                Files.setPosixFilePermissions(accountFile.toPath(), PosixFilePermissions.fromString("rw-------"))
            }
        }
    }

    companion object {
        fun delegatedSessionId(dataSyncId: String?): String? {
            if (dataSyncId.isNullOrBlank() || "||" !in dataSyncId) return null
            val (first, second) = dataSyncId.split("||", limit = 2)
            return first.takeIf { second.isNotEmpty() && it.isNotEmpty() }
        }

        /** Parses either a browser `Cookie` header (`a=1; b=2`) or a Netscape `cookies.txt` file. */
        fun parseFlexibleCookies(input: String): Map<String, String> {
            val trimmed = input.trim()
            if (trimmed.isEmpty()) return emptyMap()
            val lines = trimmed.lines()
            if (lines.any { !it.startsWith("#") && it.count { ch -> ch == '\t' } >= 6 }) {
                val map = LinkedHashMap<String, String>()
                for (line in lines) {
                    if (line.isBlank() || line.startsWith("#")) continue
                    val cols = line.split('\t')
                    if (cols.size >= 7) {
                        val domain = cols[0].lowercase()
                        if ("youtube.com" in domain || "google.com" in domain) {
                            map[cols[5].trim()] = cols[6].trim()
                        }
                    }
                }
                if (map.isNotEmpty()) return map
            }
            val map = LinkedHashMap<String, String>()
            val header = trimmed.removePrefix("Cookie:").removePrefix("cookie:").trim()
            for (pair in header.split(';')) {
                val p = pair.trim()
                val eq = p.indexOf('=')
                if (eq > 0) map[p.substring(0, eq).trim()] = p.substring(eq + 1).trim()
            }
            return map
        }

        fun hasSession(cookies: Map<String, String>): Boolean =
            "SAPISID" in cookies || "__Secure-3PAPISID" in cookies
    }
}
