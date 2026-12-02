package org.cleanpipe.app.streams

import java.io.ByteArrayInputStream
import java.io.IOException
import java.nio.charset.StandardCharsets
import org.cleanpipe.app.streams.io.SharpStream
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser

/**
 * Converts TTML subtitles to SRT format.
 */
class SrtFromTtmlWriter(
    private val out: SharpStream?,
    private val ignoreEmptyFrames: Boolean
) {
    private val charset = StandardCharsets.UTF_8

    // According to the SubRip (.srt) specification, subtitle numbering must start from 1.
    private var frameIndex = 1

    private fun getTimestamp(frame: Element, attr: String): String {
        return frame.attr(attr).replace('.', ',')
    }

    @Throws(IOException::class)
    private fun writeFrame(begin: String, end: String, text: StringBuilder) {
        writeString(frameIndex.toString())
        frameIndex += 1
        writeString(NEW_LINE)
        writeString(begin)
        writeString(" --> ")
        writeString(end)
        writeString(NEW_LINE)
        writeString(text.toString())
        writeString(NEW_LINE)
        writeString(NEW_LINE)
    }

    @Throws(IOException::class)
    private fun writeString(text: String) {
        out?.write(text.toByteArray(charset))
    }

    private fun decodeXmlEntities(encodedEntities: String): String {
        return Parser.unescapeEntities(encodedEntities, true)
    }

    private fun normalizeLineBreakForSrt(text: String): String {
        return text.replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace("\n", NEW_LINE)
    }

    private fun normalizeForSrt(actualText: String): String {
        var cleaned = actualText
            .replace('\u00A0', ' ')
            .replace('\u202F', ' ')
            .replace('\u205F', ' ')
            .replace('\u3000', ' ')
            .replace(WHITESPACE_REGEX, " ")
            .replace(NON_SPACING_REGEX, "")
            .replace(CONTROL_CHARS_REGEX, "")
            .replace('\t', ' ')

        cleaned = normalizeLineBreakForSrt(cleaned)
        return cleaned
    }

    private fun sanitizeFragment(raw: String?): String {
        if (raw == null) {
            return ""
        }
        val actualCharacters = decodeXmlEntities(raw)
        return normalizeForSrt(actualCharacters)
    }

    private fun traverseChildNodesForNestedTags(parent: Node, text: StringBuilder) {
        for (child in parent.childNodes()) {
            extractText(child, text)
        }
    }

    private fun extractText(node: Node, text: StringBuilder) {
        if (node is TextNode) {
            val rawTtmlFragment = node.wholeText
            val srtContent = sanitizeFragment(rawTtmlFragment)
            text.append(srtContent)
        } else if (node is Element) {
            if (node.tagName().equals("br", ignoreCase = true)) {
                text.append(NEW_LINE)
            }
        }

        traverseChildNodesForNestedTags(node, text)
    }

    @Throws(IOException::class)
    fun build(ttml: SharpStream) {
        val buffer = ByteArray(ttml.available().toInt())
        ttml.read(buffer)
        val doc = Jsoup.parse(ByteArrayInputStream(buffer), "UTF-8", "", Parser.xmlParser())

        val text = StringBuilder(128)
        val paragraphList = doc.select("body > div > p")

        if (paragraphList.isEmpty()) {
            return
        }

        for (paragraph in paragraphList) {
            text.setLength(0)
            extractText(paragraph, text)

            if (ignoreEmptyFrames && text.isEmpty()) {
                continue
            }

            val begin = getTimestamp(paragraph, "begin")
            val end = getTimestamp(paragraph, "end")
            writeFrame(begin, end, text)
        }
    }

    companion object {
        private const val NEW_LINE = "\r\n"
        private val WHITESPACE_REGEX = Regex("[\\u2000-\\u200A]")
        private val NON_SPACING_REGEX = Regex("[\\u200B-\\u200F]")
        private val CONTROL_CHARS_REGEX = Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]")
    }
}
