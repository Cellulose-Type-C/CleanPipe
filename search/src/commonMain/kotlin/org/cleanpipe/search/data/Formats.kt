package org.cleanpipe.search.data

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import org.schabi.newpipe.extractor.Image

/** Text formatting for the result rows. Matches the video page's, so counts read the same. */
internal object Formats {
    /** 950 -> "950", 48_200 -> "48K", 2_140_000 -> "2.1M". */
    fun compactCount(value: Long): String {
        val absolute = abs(value)
        val (divisor, suffix) = when {
            absolute >= 1_000_000_000 -> 1_000_000_000.0 to "B"
            absolute >= 1_000_000 -> 1_000_000.0 to "M"
            absolute >= 1_000 -> 1_000.0 to "K"
            else -> return value.toString()
        }
        val scaled = absolute / divisor
        // One decimal below 10 (2.1M), none above (48K), rounded down the way YouTube shows counts.
        val text = if (scaled < 10) {
            String.format(Locale.getDefault(), "%.1f", floor(scaled * 10) / 10)
                .removeSuffix(".0").removeSuffix(",0")
        } else {
            floor(scaled).toLong().toString()
        }
        return (if (value < 0) "-" else "") + text + suffix
    }

    /** 75 -> "1:15", 3725 -> "1:02:05". */
    fun duration(seconds: Long): String {
        if (seconds < 0) return ""
        val h = seconds / 3600
        val m = seconds % 3600 / 60
        val s = seconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}

/** Picks image URLs of a sensible size out of the lists the extractor returns. */
internal object Images {
    /** For thumbnails in the result rows. */
    fun thumbnail(images: List<Image>?): String? = pick(images, maxHeight = 360)

    /** For avatars. */
    fun avatar(images: List<Image>?): String? = pick(images, maxHeight = 176)

    private fun pick(images: List<Image>?, maxHeight: Int): String? {
        if (images.isNullOrEmpty()) return null
        val known = images.filter { it.height != Image.HEIGHT_UNKNOWN }
        if (known.isEmpty()) return images.first().url
        return (known.filter { it.height <= maxHeight }.maxByOrNull { it.height } ?: known.minBy { it.height }).url
    }
}
