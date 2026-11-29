package org.cleanpipe.videopage.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import org.cleanpipe.ui.isWebUri
import org.cleanpipe.videopage.ui.theme.LocalPageColors

/**
 * Comment or description text with working links. A link to a moment in the video that is
 * playing ("…watch?v=ID&t=400s") seeks the player instead of leaving the app.
 */
@Composable
internal fun rememberRichText(
    text: String,
    isHtml: Boolean,
    currentVideoUrl: String?,
    onSeekTo: (Long) -> Unit
): AnnotatedString {
    val colors = LocalPageColors.current
    val uriHandler = LocalUriHandler.current
    val seek by rememberUpdatedState(onSeekTo)
    val videoUrl by rememberUpdatedState(currentVideoUrl)

    return remember(text, isHtml, colors.link) {
        val styles = TextLinkStyles(SpanStyle(color = colors.link))
        val listener = LinkInteractionListener { link ->
            val url = (link as? LinkAnnotation.Url)?.url ?: return@LinkInteractionListener
            val seconds = Timestamps.secondsInto(url, videoUrl)
            // Server-provided HTML can carry links with any scheme; only web ones are opened.
            if (seconds != null) {
                seek(seconds * 1000)
            } else if (isWebUri(url)) {
                runCatching { uriHandler.openUri(url) }
            }
        }
        if (isHtml) {
            htmlToAnnotatedString(text, styles, listener)
        } else {
            linkify(text, styles, listener)
        }
    }
}

internal expect fun htmlToAnnotatedString(
    html: String,
    styles: TextLinkStyles,
    listener: LinkInteractionListener
): AnnotatedString

internal expect fun htmlToPlainText(html: String): String

private val URL_PATTERN = Regex("""https?://[^\s<>"]+[^\s<>".,;:!?)\]]""")

private fun linkify(text: String, styles: TextLinkStyles, listener: LinkInteractionListener) = buildAnnotatedString {
    var last = 0
    for (match in URL_PATTERN.findAll(text)) {
        append(text.substring(last, match.range.first))
        pushLink(LinkAnnotation.Url(match.value, styles, listener))
        append(match.value)
        pop()
        last = match.range.last + 1
    }
    append(text.substring(last))
}

internal object Timestamps {
    /**
     * The start time in seconds of [link] when it points into the video at [videoUrl], else null.
     * Understands "t=400", "t=400s" and "t=6m40s" in YouTube watch and youtu.be links.
     */
    fun secondsInto(link: String, videoUrl: String?): Long? {
        if (videoUrl == null) return null
        val linkUri = runCatching { URI(link) }.getOrNull() ?: return null
        val linkId = videoIdOf(linkUri) ?: return null
        val currentId = runCatching { videoIdOf(URI(videoUrl)) }.getOrNull() ?: return null
        if (linkId != currentId) return null
        val t = queryParam(linkUri, "t") ?: queryParam(linkUri, "start") ?: return null
        return parseTime(t)
    }

    private fun videoIdOf(uri: URI): String? = when {
        uri.host?.endsWith("youtu.be") == true -> lastPathSegment(uri.path)
        uri.path?.startsWith("/watch") == true -> queryParam(uri, "v")
        uri.path?.startsWith("/shorts/") == true || uri.path?.startsWith("/live/") == true -> lastPathSegment(uri.path)
        else -> null
    }

    private fun lastPathSegment(path: String?): String? =
        path?.trimEnd('/')?.substringAfterLast('/')?.takeIf { it.isNotEmpty() }

    private fun queryParam(uri: URI, name: String): String? {
        val raw = uri.rawQuery ?: return null
        for (part in raw.split('&')) {
            val eq = part.indexOf('=')
            val key = if (eq >= 0) part.substring(0, eq) else part
            if (decode(key) == name) {
                return if (eq >= 0) decode(part.substring(eq + 1)) else ""
            }
        }
        return null
    }

    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value, StandardCharsets.UTF_8.name()) }.getOrDefault(value)

    private fun parseTime(value: String): Long? {
        value.toLongOrNull()?.let { return it }
        val match = Regex("""^(?:(\d+)h)?(?:(\d+)m)?(?:(\d+)s)?$""").matchEntire(value) ?: return null
        val (h, m, s) = match.destructured
        if (h.isEmpty() && m.isEmpty() && s.isEmpty()) return null
        return (h.toLongOrNull() ?: 0) * 3600 + (m.toLongOrNull() ?: 0) * 60 + (s.toLongOrNull() ?: 0)
    }
}
