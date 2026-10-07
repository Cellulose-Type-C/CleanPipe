package org.schabi.newpipe.youtubeaccount

import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class YoutubeDiagnosticsLogTest {

    private var time = 0L

    init {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    private fun log(capacity: Int = 3) = YoutubeDiagnosticsLog(capacity) { time }

    @Test
    fun linesAreKeptInOrderWithTheTime() {
        val log = log()
        time = 3_723_000 // 01:02:03
        log.add("first")
        time = 3_724_000
        log.add("second")

        assertEquals(listOf("01:02:03 first", "01:02:04 second"), log.lines())
        assertEquals("01:02:03 first\n01:02:04 second", log.text())
    }

    @Test
    fun onlyTheLatestLinesAreKept() {
        val log = log(capacity = 3)

        (1..5).forEach { log.add("line $it") }

        assertEquals(listOf("line 3", "line 4", "line 5"), log.lines().map { it.substringAfter(' ') })
    }

    @Test
    fun clearEmptiesIt() {
        val log = log()
        log.add("something")

        log.clear()

        assertTrue(log.lines().isEmpty())
        assertEquals("", log.text())
    }

    @Test
    fun linesCanBeAddedFromManyThreads() {
        val log = YoutubeDiagnosticsLog(1000) { time }

        val threads = (1..8).map { t -> Thread { repeat(100) { log.add("thread $t line $it") } } }
        threads.forEach(Thread::start)
        threads.forEach(Thread::join)

        assertEquals(800, log.lines().size)
    }

    @Test
    fun atLeastOneLineMustBeKept() {
        assertThrows(IllegalArgumentException::class.java) { YoutubeDiagnosticsLog(0) }
    }
}
