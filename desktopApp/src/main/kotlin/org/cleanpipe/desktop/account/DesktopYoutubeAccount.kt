package org.cleanpipe.desktop.account

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.cleanpipe.desktop.data.DesktopPaths
import org.cleanpipe.extractor.ServiceList
import org.cleanpipe.extractor.exceptions.ExtractionException
import org.cleanpipe.extractor.exceptions.NotSignedInException
import org.cleanpipe.extractor.services.youtube.YoutubeAuthProvider
import org.cleanpipe.ui.platform.PlatformLog

@Serializable
data class DesktopYoutubeAccount(
    val cookies: Map<String, String>,
    val authUser: Int = 0,
    val onBehalfOfUser: String? = null,
    val name: String? = null,
    val handle: String? = null,
    val avatarUrl: String? = null,
    val sessionExpired: Boolean = false
) {
    // Never let a log line dump live session cookies (mirrors the Android store).
    override fun toString(): String =
        "DesktopYoutubeAccount(name=$name, sessionExpired=$sessionExpired, cookies=<redacted:${cookies.size}>)"
}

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
    private val random = SecureRandom()
    private val accountKeyFile: File =
        File(accountFile.parentFile, accountFile.nameWithoutExtension + ".key")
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
        setAccount(decodeStoredAccount())
    }

    private fun decodeStoredAccount(): DesktopYoutubeAccount? {
        if (!accountFile.isFile) return null
        val text = runCatching { accountFile.readText() }.getOrNull() ?: return null
        if (text.startsWith(ENCRYPTED_PREFIX)) {
            val decoded = runCatching { decryptAccount(text) }.getOrNull()
            if (decoded == null) {
                // Undecryptable (key lost/corrupt file): wipe it, as the Android store does,
                // rather than retrying a value that can never be read back.
                runCatching { accountFile.delete() }
            }
            return decoded
        }
        // Legacy plaintext JSON store: read once, then immediately re-save encrypted.
        val legacy = runCatching {
            json.decodeFromString<DesktopYoutubeAccount>(text)
        }.getOrNull() ?: return null
        save(legacy)
        PlatformLog.w(TAG, "Migrated plaintext YouTube account store to the encrypted format")
        return legacy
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
        runCatching { accountKeyFile.delete() }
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

    /**
     * Writes the account encrypted with AES-256-GCM under a random key kept in a separate
     * owner-only key file, mirroring the Android app's encrypted store. The plaintext is
     * never written: if no key can be established, nothing is saved at all.
     */
    private fun save(acc: DesktopYoutubeAccount) {
        runCatching {
            val dir = accountFile.parentFile ?: return@runCatching
            dir.mkdirs()
            restrictDirectory(dir)
            val key = loadOrCreateKey(dir) ?: return@runCatching
            val iv = ByteArray(GCM_IV_BYTES).also(random::nextBytes)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            val encrypted = cipher.doFinal(json.encodeToString(acc).toByteArray(Charsets.UTF_8))
            val content = ENCRYPTED_PREFIX +
                Base64.getEncoder().encodeToString(iv + encrypted)
            writeAtomically(dir, accountFile, content)
        }.onFailure { PlatformLog.w(TAG, "Could not save the YouTube account", it) }
    }

    private fun decryptAccount(text: String): DesktopYoutubeAccount {
        val key = loadKey() ?: throw IOException("No account key to decrypt the stored account")
        val payload = Base64.getDecoder().decode(text.removePrefix(ENCRYPTED_PREFIX).trim())
        require(payload.size > GCM_IV_BYTES) { "Stored account is truncated" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"),
            GCMParameterSpec(GCM_TAG_BITS, payload.copyOfRange(0, GCM_IV_BYTES))
        )
        val plain = cipher.doFinal(payload, GCM_IV_BYTES, payload.size - GCM_IV_BYTES)
        return json.decodeFromString<DesktopYoutubeAccount>(plain.decodeToString())
    }

    private fun loadKey(): ByteArray? {
        if (!accountKeyFile.isFile) return null
        val decoded = runCatching {
            Base64.getDecoder().decode(accountKeyFile.readText().trim())
        }.getOrNull() ?: return null
        return decoded.takeIf { it.size == KEY_BYTES }
    }

    private fun loadOrCreateKey(dir: File): ByteArray? {
        loadKey()?.let { return it }
        if (accountKeyFile.exists()) return null // present but unreadable/invalid: fail closed
        val key = ByteArray(KEY_BYTES).also(random::nextBytes)
        val encoded = Base64.getEncoder().encodeToString(key)
        val created = runCatching {
            Files.createFile(
                accountKeyFile.toPath(),
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"))
            )
        }.isSuccess || runCatching {
            // Non-POSIX filesystems (Windows): create, then tighten permissions best-effort.
            Files.createFile(accountKeyFile.toPath())
            restrictToOwner(accountKeyFile)
        }.isSuccess
        if (!created) {
            PlatformLog.w(TAG, "Could not create the YouTube account key file")
            return null
        }
        restrictToOwner(accountKeyFile)
        return runCatching {
            Files.write(accountKeyFile.toPath(), encoded.toByteArray(Charsets.UTF_8))
            key
        }.getOrElse {
            // Never leave a partially written key behind: it would fail closed forever.
            runCatching { accountKeyFile.delete() }
            PlatformLog.w(TAG, "Could not write the YouTube account key file", it)
            null
        }
    }

    private fun writeAtomically(dir: File, target: File, content: String) {
        val temp = Files.createTempFile(dir.toPath(), "youtube_account", ".tmp").toFile()
        try {
            restrictToOwner(temp)
            Files.write(temp.toPath(), content.toByteArray(Charsets.UTF_8))
            runCatching {
                Files.move(
                    temp.toPath(), target.toPath(),
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING
                )
            }.getOrElse {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            restrictToOwner(target)
        } finally {
            runCatching { temp.delete() }
        }
    }

    private fun restrictDirectory(dir: File) {
        runCatching {
            Files.setPosixFilePermissions(dir.toPath(), PosixFilePermissions.fromString("rwx------"))
        }
    }

    private fun restrictToOwner(file: File) {
        runCatching {
            Files.setPosixFilePermissions(file.toPath(), PosixFilePermissions.fromString("rw-------"))
        }
    }

    companion object {
        private const val TAG = "DesktopYoutubeAccount"
        private const val ENCRYPTED_PREFIX = "CPA1:"
        private const val KEY_BYTES = 32
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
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
