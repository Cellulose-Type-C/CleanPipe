package org.cleanpipe.desktop.account

import java.awt.Desktop
import java.io.File
import java.io.IOException
import java.net.URI
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.sql.DriverManager
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.cleanpipe.desktop.data.DesktopPaths
import org.cleanpipe.ui.platform.PlatformLog

internal data class BrowserLoginResult(
    val cookies: Map<String, String>,
    val dataSyncId: String?
) {
    // Never let a log line dump live session cookies.
    override fun toString(): String = "BrowserLoginResult(cookies=<redacted:${cookies.size}>)"
}

internal data class FirefoxProfileSession(
    val profileName: String,
    val cookies: Map<String, String>
) {
    override fun toString(): String =
        "FirefoxProfileSession(profileName=$profileName, cookies=<redacted:${cookies.size}>)"
}

@Serializable
private data class BrowserLoginPayload(
    val ok: Boolean = false,
    val cancelled: Boolean = false,
    val error: String? = null,
    val cookies: Map<String, String> = emptyMap(),
    val dataSyncId: String? = null
)

internal object DesktopBrowserLogin {
    private const val TAG = "DesktopBrowserLogin"
    private const val RESOURCE_NAME = "/youtube_browser_login.py"
    private val json = Json { ignoreUnknownKeys = true }

    /** Checks if embedded Python browser login (`PySide6` QtWebEngine or `WebKit2` 4.1) is available. */
    fun isEmbeddedBrowserAvailable(): Boolean = runCatching {
        val py = findPython3() ?: return@runCatching false
        val proc = ProcessBuilder(
            py, "-c",
            "import sys\ntry:\n import PySide6.QtWebEngineWidgets; sys.exit(0)\nexcept Exception:\n import gi; gi.require_version('WebKit2', '4.1'); from gi.repository import WebKit2; sys.exit(0)"
        ).redirectErrorStream(true).start()
        proc.waitFor() == 0
    }.getOrDefault(false)

    /**
     * Launches an ephemeral browser window pointed at Google's YouTube login page, returning the
     * captured session cookies and optional `DATASYNC_ID` once the user finishes signing in.
     */
    fun runEmbeddedBrowserLogin(onProcessStarted: (Process) -> Unit): Result<BrowserLoginResult?> = runCatching {
        val py = findPython3() ?: error("python3 not found on PATH")
        val stream = DesktopBrowserLogin::class.java.getResourceAsStream(RESOURCE_NAME)
            ?: error("Missing bundled login helper $RESOURCE_NAME")
        val scriptText = stream.bufferedReader().use { it.readText() }

        val tempScript = Files.createTempFile("cleanpipe-yt-login-", ".py").toFile().apply {
            writeText(scriptText)
            deleteOnExit()
        }
        try {
            val pb = ProcessBuilder(py, tempScript.absolutePath)
                .redirectErrorStream(false)
            val proc = pb.start()
            onProcessStarted(proc)

            val stdout = proc.inputStream.bufferedReader().readText().trim()
            val stderr = proc.errorStream.bufferedReader().readText().trim()
            val exitCode = proc.waitFor()

            if (stdout.isEmpty()) {
                if (exitCode == 143 || exitCode == 137) {
                    return@runCatching null // cancelled by user via dialog
                }
                error(stderr.ifBlank { "Browser login exited unexpectedly (code $exitCode)" })
            }
            val lastLine = stdout.lineSequence().lastOrNull { it.trimStart().startsWith("{") }
                ?: error("Unexpected login helper output: ${stderr.ifBlank { stdout }}")
            val payload = json.decodeFromString<BrowserLoginPayload>(lastLine)
            when {
                payload.ok && payload.cookies.isNotEmpty() ->
                    BrowserLoginResult(payload.cookies, payload.dataSyncId)
                payload.cancelled -> null
                else -> error(payload.error ?: "Browser sign-in failed")
            }
        } finally {
            tempScript.delete()
        }
    }

    /**
     * Scans local Firefox profiles (`~/.mozilla/firefox`) for an active signed-in YouTube session,
     * copying `cookies.sqlite` safely to a temp folder so a running Firefox lock never blocks reads.
     */
    fun findFirefoxSessions(mozillaRoot: File = File(DesktopPaths.homeDir, ".mozilla/firefox")): List<FirefoxProfileSession> {
        if (!mozillaRoot.isDirectory) return emptyList()
        val profileDirs = mozillaRoot.listFiles()
            ?.filter { it.isDirectory && File(it, "cookies.sqlite").isFile }
            .orEmpty()
        if (profileDirs.isEmpty()) return emptyList()

        return profileDirs.mapNotNull { dir ->
            runCatching {
                val cookies = readFirefoxCookiesSqlite(dir)
                if (DesktopYoutubeAccountManager.hasSession(cookies)) {
                    val label = dir.name.substringAfter('.', dir.name)
                    FirefoxProfileSession(profileName = label, cookies = cookies)
                } else null
            }.onFailure {
                PlatformLog.w(TAG, "Skipping Firefox profile ${dir.name}", it)
            }.getOrNull()
        }
    }

    /** Copies `cookies.sqlite` (+ `-wal` / `-shm` if present) and reads `.youtube.com`/`.google.com` cookies. */
    fun readFirefoxCookiesSqlite(profileDir: File): Map<String, String> {
        val dbFile = File(profileDir, "cookies.sqlite")
        if (!dbFile.isFile) return emptyMap()

        // The copy holds every site's cookies (we only read youtube/google rows), so the
        // temp dir must be owner-only from creation where the filesystem supports it.
        val tempDir = runCatching {
            Files.createTempDirectory(
                "cleanpipe-ff-cookies",
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------"))
            )
        }.getOrElse { Files.createTempDirectory("cleanpipe-ff-cookies") }.toFile()
        try {
            val copiedDb = File(tempDir, "cookies.sqlite")
            dbFile.copyTo(copiedDb, overwrite = true)
            for (suffix in listOf("-wal", "-shm")) {
                val extra = File(profileDir, "cookies.sqlite$suffix")
                if (extra.isFile) extra.copyTo(File(tempDir, "cookies.sqlite$suffix"), overwrite = true)
            }

            val result = LinkedHashMap<String, String>()
            DriverManager.getConnection("jdbc:sqlite:${copiedDb.absolutePath}").use { conn ->
                conn.prepareStatement(
                    """
                    SELECT host, name, value
                    FROM moz_cookies
                    WHERE (host LIKE '%youtube.com' OR host LIKE '%google.com')
                      AND value != ''
                    ORDER BY CASE WHEN host LIKE '%youtube.com' THEN 1 ELSE 0 END ASC, expiry DESC
                    """.trimIndent()
                ).use { ps ->
                    ps.executeQuery().use { rs ->
                        while (rs.next()) {
                            val name = rs.getString("name").orEmpty().trim()
                            val value = rs.getString("value").orEmpty()
                            if (name.isNotEmpty() && value.isNotEmpty()) {
                                result[name] = value
                            }
                        }
                    }
                }
            }
            return result
        } finally {
            if (!tempDir.deleteRecursively()) {
                PlatformLog.w(
                    TAG,
                    "Could not delete the temp cookie copy at ${tempDir.absolutePath}; " +
                        "it contains browser cookies and should be removed manually"
                )
            }
        }
    }

    fun openYoutubeInSystemBrowser() {
        val url = "https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26next%3D%252F"
        runCatching {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().browse(URI(url))
                return
            }
        }
        runCatching { ProcessBuilder("xdg-open", url).start() }
    }

    private fun findPython3(): String? {
        for (candidate in listOf("/usr/bin/python3", "/usr/sbin/python3", "python3")) {
            if (candidate == "python3" || File(candidate).canExecute()) return candidate
        }
        return null
    }
}
