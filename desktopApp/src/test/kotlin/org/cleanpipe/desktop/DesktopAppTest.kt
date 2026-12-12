package org.cleanpipe.desktop

import java.io.File
import java.nio.file.Files
import java.sql.DriverManager
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.cleanpipe.desktop.account.DesktopBrowserLogin
import org.cleanpipe.desktop.account.DesktopYoutubeAccountManager
import org.cleanpipe.desktop.data.AppThemeMode
import org.cleanpipe.desktop.data.DesktopDatabase
import org.cleanpipe.desktop.data.DesktopSettingsStore
import org.cleanpipe.desktop.data.StoredDownload
import org.cleanpipe.desktop.network.DesktopFilePreprocessedPlayerStore
import org.cleanpipe.desktop.network.DesktopQuickJsRuntime
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.downloads.DownloadKind
import org.cleanpipe.ui.downloads.DownloadStatus
import org.cleanpipe.videopage.VideoReaction

class DesktopAppTest {

    @Test
    fun `database persists watch history playlists subscriptions and reactions`() = runBlocking {
        val dir = Files.createTempDirectory("cleanpipe-db-test").toFile()
        try {
            val db = DesktopDatabase(File(dir, "test.db"))
            val video = VideoItem(
                serviceId = 0,
                url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                title = "Test Video",
                channelName = "Test Channel",
                channelUrl = "https://www.youtube.com/channel/UC123456",
                durationSeconds = 212L,
                viewCount = 1_000_000L
            )

            db.markViewed(0, video.url, video = video)
            val history = db.observeHistory().first()
            assertEquals(1, history.size)
            assertEquals("Test Video", history.single().video.title)

            val subId = db.upsertSubscription(0, video.channelUrl!!, video.channelName, null, 42_000L, notify = true)
            assertTrue(subId > 0)
            assertEquals(1, db.listSubscriptions().size)

            db.saveGroup(null, "Tech", setOf(subId))
            val groups = db.observeGroups().first()
            assertEquals(listOf("Tech"), groups.map { it.name })
            assertEquals(setOf(subId), groups.single().channelIds)

            val plId = db.createPlaylist("Favorites")
            db.addToPlaylist(plId, video)
            assertEquals(1, db.observePlaylistVideos(plId).first().size)
            assertEquals("https://www.youtube.com/watch_videos?video_ids=dQw4w9WgXcQ", db.playlistShareLink(plId))

            db.setReaction(0, video.url, VideoReaction.LIKE)
            assertEquals(VideoReaction.LIKE, db.observeReaction(0, video.url).first())

            assertTrue(db.toggleLoved(video))
            assertEquals(1, db.observeLoved().first().size)

            db.upsertDownload(
                StoredDownload(
                    id = "dl-1",
                    name = "Test.mp4",
                    kind = DownloadKind.VIDEO,
                    videoUrl = video.url,
                    mediaUrl = "https://example.com/v.mp4",
                    filePath = File(dir, "Test.mp4").absolutePath,
                    status = DownloadStatus.COMPLETED,
                    progress = 1f,
                    downloadedBytes = 1024L,
                    totalBytes = 1024L
                )
            )
            assertEquals(1, db.listDownloads().size)
            db.close()
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `settings store persists theme and resolution changes`() {
        val dir = Files.createTempDirectory("cleanpipe-settings-test").toFile()
        try {
            val settingsFile = File(dir, "settings.json")
            val cacheFile = File(dir, "homeplays.json")
            val store = DesktopSettingsStore(settingsFile, cacheFile)
            store.update { it.copy(theme = AppThemeMode.BLACK, preferredResolution = "1080p60") }

            val reloaded = DesktopSettingsStore(settingsFile, cacheFile)
            assertEquals(AppThemeMode.BLACK, reloaded.current.theme)
            assertEquals("1080p60", reloaded.current.preferredResolution)
            assertNull(reloaded.loadHomeplaysCache())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `cookie parser handles header and netscape formats`() {
        val header = "Cookie: VISITOR_INFO1_LIVE=abc; SAPISID=xyz123; __Secure-3PAPISID=pqr=456"
        val parsedHeader = DesktopYoutubeAccountManager.parseFlexibleCookies(header)
        assertEquals("xyz123", parsedHeader["SAPISID"])
        assertEquals("pqr=456", parsedHeader["__Secure-3PAPISID"])
        assertTrue(DesktopYoutubeAccountManager.hasSession(parsedHeader))

        val netscape = """
            # Netscape HTTP Cookie File
            .youtube.com	TRUE	/	TRUE	2147483647	SAPISID	netscape_sapisid
            .example.com	TRUE	/	FALSE	2147483647	OTHER	ignored
        """.trimIndent()
        val parsedNetscape = DesktopYoutubeAccountManager.parseFlexibleCookies(netscape)
        assertEquals("netscape_sapisid", parsedNetscape["SAPISID"])
        assertFalse("OTHER" in parsedNetscape)
    }

    @Test
    fun `legacy plaintext account store migrates to encrypted form and round-trips`() {
        val dir = Files.createTempDirectory("cleanpipe-account-test").toFile()
        try {
            // The pre-encryption format: the account as plain JSON.
            val accountFile = File(dir, "youtube_account.json")
            accountFile.writeText(
                """
                {"cookies":{"SAPISID":"test-secret-value"},"authUser":0,"onBehalfOfUser":null,"name":"Tester","handle":null,"avatarUrl":null,"sessionExpired":false}
                """.trimIndent()
            )

            val manager = DesktopYoutubeAccountManager(accountFile) {}
            manager.load()
            val state = manager.state.value
            assertTrue(state is DesktopYoutubeAccountManager.State.SignedIn)
            assertEquals("Tester", (state as DesktopYoutubeAccountManager.State.SignedIn).name)

            // After load the file must be encrypted: no plaintext cookie anywhere.
            val stored = accountFile.readText()
            assertTrue(stored.startsWith("CPA1:"))
            assertFalse(stored.contains("test-secret-value"))

            // A fresh manager decrypts it back to the same session.
            val reloaded = DesktopYoutubeAccountManager(accountFile) {}
            reloaded.load()
            assertEquals("test-secret-value", reloaded.getCookies()?.get("SAPISID"))

            reloaded.signOut()
            assertFalse(accountFile.exists())
            assertFalse(File(dir, "youtube_account.key").exists())
            assertTrue(reloaded.state.value is DesktopYoutubeAccountManager.State.SignedOut)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `quickjs runtime and player store execute on linux jvm`() {
        val dir = Files.createTempDirectory("cleanpipe-qjs-test").toFile()
        try {
            val rt = DesktopQuickJsRuntime()
            val result = rt.evaluate("(() => (20 + 22).toString())()")
            assertEquals("42", result)

            val store = DesktopFilePreprocessedPlayerStore(dir, keep = 2)
            store.save("abc123", "console.log('ready');")
            assertEquals("console.log('ready');", store.load("abc123"))
            assertNotNull(store.load("abc123"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `firefox cookie reader extracts youtube session cookies from sqlite`() {
        val mozillaDir = Files.createTempDirectory("cleanpipe-ff-test").toFile()
        try {
            val profile = File(mozillaDir, "abc123.default-release").apply { mkdirs() }
            val cookiesDb = File(profile, "cookies.sqlite")
            DriverManager.getConnection("jdbc:sqlite:${cookiesDb.absolutePath}").use { conn ->
                conn.createStatement().use { st ->
                    st.execute("CREATE TABLE moz_cookies (host TEXT, name TEXT, value TEXT, expiry INTEGER)")
                    st.execute("INSERT INTO moz_cookies VALUES ('.youtube.com', 'SAPISID', 'ff_sapi', 9999999999)")
                    st.execute("INSERT INTO moz_cookies VALUES ('.google.com', 'SID', 'gg_sid', 9999999999)")
                    st.execute("INSERT INTO moz_cookies VALUES ('.example.com', 'IGNORE', 'nope', 9999999999)")
                }
            }
            val sessions = DesktopBrowserLogin.findFirefoxSessions(mozillaDir)
            assertEquals(1, sessions.size)
            assertEquals("default-release", sessions.single().profileName)
            assertEquals("ff_sapi", sessions.single().cookies["SAPISID"])
            assertEquals("gg_sid", sessions.single().cookies["SID"])
            assertFalse("IGNORE" in sessions.single().cookies)
        } finally {
            mozillaDir.deleteRecursively()
        }
    }
}
