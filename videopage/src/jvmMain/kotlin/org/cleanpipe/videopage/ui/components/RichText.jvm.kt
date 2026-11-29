package org.cleanpipe.videopage.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

internal actual fun htmlToAnnotatedString(
    html: String,
    styles: TextLinkStyles,
    listener: LinkInteractionListener
): AnnotatedString {
    val doc = Jsoup.parseBodyFragment(html)
    return buildAnnotatedString {
        fun walk(node: Node) {
            when (node) {
                is TextNode -> append(node.text())
                is Element -> {
                    val tag = node.tagName().lowercase()
                    when (tag) {
                        "br" -> append('\n')
                        "p", "div", "li" -> {
                            if (length > 0 && !toAnnotatedString().text.endsWith("\n")) append('\n')
                            node.childNodes().forEach(::walk)
                            if (!toAnnotatedString().text.endsWith("\n")) append('\n')
                        }
                        "a" -> {
                            val href = node.attr("href")
                            if (href.isNotEmpty()) {
                                pushLink(LinkAnnotation.Url(href, styles, listener))
                                node.childNodes().forEach(::walk)
                                pop()
                            } else {
                                node.childNodes().forEach(::walk)
                            }
                        }
                        "b", "strong" -> {
                            pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                            node.childNodes().forEach(::walk)
                            pop()
                        }
                        "i", "em" -> {
                            pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                            node.childNodes().forEach(::walk)
                            pop()
                        }
                        "u" -> {
                            pushStyle(SpanStyle(textDecoration = TextDecoration.Underline))
                            node.childNodes().forEach(::walk)
                            pop()
                        }
                        "s", "strike", "del" -> {
                            pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                            node.childNodes().forEach(::walk)
                            pop()
                        }
                        else -> node.childNodes().forEach(::walk)
                    }
                }
            }
        }
        doc.body().childNodes().forEach(::walk)
    }
}

internal actual fun htmlToPlainText(html: String): String =
    Jsoup.parse(html).text().trim()
