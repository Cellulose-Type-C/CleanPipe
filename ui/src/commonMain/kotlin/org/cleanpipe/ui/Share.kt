package org.cleanpipe.ui

import org.cleanpipe.ui.platform.PlatformContext

/** Lets the user send [text] (usually a link) to another app. */
fun shareText(context: PlatformContext, subject: String, text: String) {
    org.cleanpipe.ui.platform.shareText(context, subject, text, "Share")
}
