package org.cleanpipe.videopage.data

import org.schabi.newpipe.extractor.Image

/** Picks image URLs of a sensible size out of the lists the extractor returns. */
internal object Images {
    /** The largest image up to [maxHeight] pixels high (or the largest one if none is that small). */
    fun best(images: List<Image>?, maxHeight: Int = 720): String? = pick(images, maxHeight)

    /** For avatars and other small images. */
    fun small(images: List<Image>?): String? = pick(images, 176)

    private fun pick(images: List<Image>?, maxHeight: Int): String? {
        if (images.isNullOrEmpty()) return null
        val known = images.filter { it.height != Image.HEIGHT_UNKNOWN }
        if (known.isEmpty()) return images.first().url
        return (known.filter { it.height <= maxHeight }.maxByOrNull { it.height } ?: known.minBy { it.height }).url
    }
}
