package org.schabi.newpipe.youtubeaccount

import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

/**
 * The last lines of what the YouTube extractor said it was doing, which the user can look at and
 * copy to say why a video does not play. They hold names of clients, statuses and counts, and
 * nothing of the account of the user, which the extractor guarantees. They are only kept in
 * memory.
 *
 * @param capacity how many lines are kept
 * @param now the current time in milliseconds since the epoch
 */
class YoutubeDiagnosticsLog(
    private val capacity: Int = DEFAULT_CAPACITY,
    private val now: () -> Long = System::currentTimeMillis
) {
    init {
        require(capacity >= 1) { "At least one line has to be kept" }
    }

    private val lines = ArrayDeque<String>()
    private val format = SimpleDateFormat("HH:mm:ss", Locale.ROOT)

    fun add(line: String) {
        val stamped = synchronized(format) { format.format(Date(now())) } + " " + line
        synchronized(lines) {
            if (lines.size == capacity) lines.removeFirst()
            lines.addLast(stamped)
        }
    }

    /** The lines, the oldest first. */
    fun lines(): List<String> = synchronized(lines) { lines.toList() }

    fun text(): String = lines().joinToString("\n")

    fun clear() = synchronized(lines) { lines.clear() }

    companion object {
        const val DEFAULT_CAPACITY = 300

        /** The one of the app. */
        val instance = YoutubeDiagnosticsLog()
    }
}
