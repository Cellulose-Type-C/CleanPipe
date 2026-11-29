package org.cleanpipe.videopage.playback

/**
 * Lightweight parser for WebVTT and SRT subtitle tracks fetched over HTTP so captions render
 * directly in Compose's overlay and toggle instantly without restarting VLC.
 */
internal object SubtitleParser {
    data class CueEntry(val startMs: Long, val endMs: Long, val lines: List<String>)

    private val TIME_RANGE = Regex(
        """(?:(\d{1,2}):)?(\d{1,2}):(\d{2})[.,](\d{3})\s*-->\s*(?:(\d{1,2}):)?(\d{1,2}):(\d{2})[.,](\d{3}).*"""
    )
    private val HTML_TAG = Regex("<[^>]+>")

    fun parse(raw: String): List<CueEntry> {
        val entries = mutableListOf<CueEntry>()
        val normalized = raw.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        val blocks = normalized.split(Regex("\n{2,}"))
        for (block in blocks) {
            val lines = block.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
            if (lines.isEmpty()) continue
            val first = lines.first()
            if (first.startsWith("WEBVTT") || first.startsWith("NOTE") || first.startsWith("STYLE")) continue
            val timeIdx = lines.indexOfFirst { TIME_RANGE.matches(it.trim()) }
            if (timeIdx < 0) continue
            val match = TIME_RANGE.matchEntire(lines[timeIdx].trim()) ?: continue
            val startMs = toMillis(match.groupValues[1], match.groupValues[2], match.groupValues[3], match.groupValues[4])
            val endMs = toMillis(match.groupValues[5], match.groupValues[6], match.groupValues[7], match.groupValues[8])
            val textLines = lines.drop(timeIdx + 1)
                .map { cleanText(it) }
                .filter { it.isNotEmpty() }
            if (textLines.isNotEmpty() && endMs > startMs) {
                entries += CueEntry(startMs, endMs, textLines)
            }
        }
        return entries.sortedBy { it.startMs }
    }

    fun cuesAt(entries: List<CueEntry>, positionMs: Long): List<String> {
        if (entries.isEmpty() || positionMs < 0) return emptyList()
        return entries.asSequence()
            .filter { positionMs in it.startMs..it.endMs }
            .flatMap { it.lines.asSequence() }
            .toList()
    }

    private fun toMillis(h: String, m: String, s: String, ms: String): Long {
        val hours = h.toLongOrNull() ?: 0L
        val minutes = m.toLongOrNull() ?: 0L
        val seconds = s.toLongOrNull() ?: 0L
        val millis = ms.toLongOrNull() ?: 0L
        return ((hours * 60 + minutes) * 60 + seconds) * 1000L + millis
    }

    private fun cleanText(line: String): String = line
        .replace(HTML_TAG, "")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&nbsp;", " ")
        .trim()
}
