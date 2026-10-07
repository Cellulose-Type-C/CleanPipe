package org.schabi.newpipe.youtubeaccount

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FilePreprocessedPlayerStoreTest {

    private lateinit var directory: File

    @Before
    fun createDirectory() {
        directory = Files.createTempDirectory("players").toFile()
    }

    @After
    fun deleteDirectory() {
        directory.deleteRecursively()
    }

    private fun store(keep: Int = 2) = FilePreprocessedPlayerStore(File(directory, "cache"), keep)

    @Test
    fun nothingIsStoredAtFirst() {
        assertNull(store().load("abcd1234"))
    }

    @Test
    fun savedPlayerIsLoadedAgain() {
        val store = store()

        store.save("abcd1234", "the preprocessed player")

        assertEquals("the preprocessed player", store.load("abcd1234"))
    }

    @Test
    fun savedPlayerSurvivesANewStore() {
        store().save("abcd1234", "kept")

        assertEquals("kept", store().load("abcd1234"))
    }

    @Test
    fun savingAgainReplacesIt() {
        val store = store()
        store.save("abcd1234", "first")

        store.save("abcd1234", "second")

        assertEquals("second", store.load("abcd1234"))
    }

    @Test
    fun largePlayersAreKeptWhole() {
        val big = "x".repeat(5_000_000) + "é\u2028\u0000end"

        store().save("abcd1234", big)

        assertEquals(big, store().load("abcd1234"))
    }

    @Test
    fun playersAreKeptApart() {
        val store = store()

        store.save("aaaaaaaa", "one")
        store.save("bbbbbbbb", "two")

        assertEquals("one", store.load("aaaaaaaa"))
        assertEquals("two", store.load("bbbbbbbb"))
    }

    @Test
    fun onlyTheLatestPlayersAreKept() {
        val store = store(keep = 2)
        val cache = File(directory, "cache")

        store.save("aaaaaaaa", "one")
        File(cache, "aaaaaaaa.js").setLastModified(1_000)
        store.save("bbbbbbbb", "two")
        File(cache, "bbbbbbbb.js").setLastModified(2_000)
        store.save("cccccccc", "three")

        assertNull(store.load("aaaaaaaa"))
        assertEquals("two", store.load("bbbbbbbb"))
        assertEquals("three", store.load("cccccccc"))
    }

    @Test
    fun theSavedPlayerIsNeverRemovedEvenIfItIsTheOldest() {
        val store = store(keep = 1)
        val cache = File(directory, "cache")
        store.save("aaaaaaaa", "one")
        File(cache, "aaaaaaaa.js").setLastModified(System.currentTimeMillis() + 1_000_000)

        store.save("bbbbbbbb", "two")

        assertEquals("two", store.load("bbbbbbbb"))
        assertNull(store.load("aaaaaaaa"))
    }

    @Test
    fun noTemporaryFilesAreLeft() {
        val store = store()
        store.save("aaaaaaaa", "one")
        store.save("aaaaaaaa", "two")

        val names = File(directory, "cache").listFiles()!!.map { it.name }

        assertEquals(listOf("aaaaaaaa.js"), names)
    }

    @Test
    fun identifierWhichCouldEscapeTheDirectoryIsRefused() {
        val store = store()

        for (id in listOf("../outside", "a/b", "a\\b", "", "a b", "x".repeat(65), "dot.dot", "..")) {
            store.save(id, "evil")
            assertNull(id, store.load(id))
        }
        assertFalse(File(directory, "outside.js").exists())
        assertFalse(File(directory, "cache").exists() && File(directory, "cache").listFiles()!!.isNotEmpty())
    }

    @Test
    fun directoryWhichCanNotBeCreatedIsNotAFailure() {
        val blocker = File(directory, "blocker").apply { writeText("a file, not a directory") }
        val store = FilePreprocessedPlayerStore(File(blocker, "cache"))

        store.save("aaaaaaaa", "one")

        assertNull(store.load("aaaaaaaa"))
    }

    @Test
    fun atLeastOnePlayerMustBeKept() {
        assertThrows(IllegalArgumentException::class.java) { FilePreprocessedPlayerStore(directory, 0) }
    }

    @Test
    fun fileWhichIsADirectoryIsNothing() {
        val cache = File(directory, "cache").apply { mkdirs() }
        File(cache, "aaaaaaaa.js").mkdirs()

        assertNull(store().load("aaaaaaaa"))
        assertTrue(File(cache, "aaaaaaaa.js").isDirectory)
    }
}
