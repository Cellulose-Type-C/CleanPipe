package org.cleanpipe.videopage

import org.cleanpipe.videopage.ui.PageController

/** Bridge between the Android host's PiP lifecycle and the shared Compose page layer. */
object PictureInPictureMode {
    fun setActive(active: Boolean) {
        PageController.pictureInPicture.value = active
    }
}
