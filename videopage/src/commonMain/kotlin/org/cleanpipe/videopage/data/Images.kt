package org.cleanpipe.videopage.data

import kotlin.concurrent.Volatile
import org.schabi.newpipe.extractor.Image

/** Picks image URLs of a sensible size out of the lists the extractor returns. */
object Images {
    @Volatile
    var loadImages: Boolean = true

    @Volatile
    var defaultMaxHeight: Int = 720

    /** The largest image up to [maxHeight] pixels high (or the largest one if none is that small). */
    fun best(images: List<Image>?, maxHeight: Int = defaultMaxHeight): String? =
        if (!loadImages) null else pick(images, maxHeight)

    /** For avatars and other small images. */
    fun small(images: List<Image>?): String? =
        if (!loadImages) null else pick(images, 176)

    private fun pick(images: List<Image>?, maxHeight: Int): String? {
        if (images.isNullOrEmpty()) return null
        val known = images.filter { it.height != Image.HEIGHT_UNKNOWN }
        if (known.isEmpty()) return images.first().url
        return (known.filter { it.height <= maxHeight }.maxByOrNull { it.height } ?: known.minBy { it.height }).url
    }
}
