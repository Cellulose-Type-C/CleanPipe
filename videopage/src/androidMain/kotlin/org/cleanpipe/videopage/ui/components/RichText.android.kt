package org.cleanpipe.videopage.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.fromHtml
import androidx.core.text.HtmlCompat

internal actual fun htmlToAnnotatedString(
    html: String,
    styles: TextLinkStyles,
    listener: LinkInteractionListener
): AnnotatedString = AnnotatedString.fromHtml(html, styles, listener)

internal actual fun htmlToPlainText(html: String): String =
    HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_LEGACY).toString().trim()
