package org.cleanpipe.ui

import java.net.URI

/**
 * Whether the address is an ordinary web one. Links inside server-provided texts (descriptions,
 * comments, channel abouts) can carry any scheme, so only http and https links are opened:
 * anything an attacker planted in a page — another app's deep link, tel:, sms:, market://,
 * javascript: — stays closed.
 */
fun isWebUri(url: String?): Boolean {
    if (url.isNullOrBlank()) {
        return false
    }
    return when (runCatching { URI(url.trim()).scheme?.lowercase() }.getOrNull()) {
        "http", "https" -> true
        else -> false
    }
}
