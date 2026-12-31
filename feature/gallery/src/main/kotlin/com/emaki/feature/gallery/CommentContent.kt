package com.emaki.feature.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.hairlineBorder
import com.emaki.domain.gallery.GalleryComment
import com.emaki.domain.gallery.GalleryLinkParser
import java.net.URI

internal sealed interface CommentBlock {
    data class Text(val spans: List<CommentSpan>) : CommentBlock
    data class Image(val url: String) : CommentBlock
}

internal data class CommentSpan(
    val text: String,
    val href: String? = null,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
)

/**
 * Lightweight comment HTML parser: keeps inline text styling/links, turns `<img>` into image
 * blocks and preserves `<br>`/block-tag line breaks while decoding entities. Mirrors the
 * rendering EhViewer performs through `Html.fromHtml` + image getter for e-hentai comment bodies.
 */
internal object CommentHtmlParser {
    private const val BASE_URL = "https://e-hentai.org/"
    private val BLOCK_TAGS = setOf("p", "div", "li", "blockquote", "section", "ul", "ol")
    private val BOLD_TAGS = setOf("b", "strong")
    private val ITALIC_TAGS = setOf("i", "em")
    private val UNDERLINE_TAGS = setOf("u", "ins")
    private val FORMAT_TAGS = BOLD_TAGS + ITALIC_TAGS + UNDERLINE_TAGS + BLOCK_TAGS + setOf("a", "font", "span")
    private val WHITESPACE_REGEX = Regex("[\\s\\u00A0]+")
    private val URL_REGEX = Regex("""(?i)(?:https?://|www\.)[^\s<>"']+""")
    private val ENTITY_REGEX = Regex("&(#x[0-9a-fA-F]+|#\\d+|[a-zA-Z]+);")
    private const val TRAILING_PUNCTUATION = ".,;:!?)]}>"

    fun parse(html: String, fallbackText: String = ""): List<CommentBlock> {
        if (html.isBlank()) {
            val plain = fallbackText.trim()
            if (plain.isEmpty()) return emptyList()
            return Builder().apply { appendTextWithLinks(plain, Format()) }.build()
        }
        val builder = Builder()
        val formats = ArrayDeque<Format>()
        formats.addLast(Format())
        var index = 0
        while (index < html.length) {
            val lt = html.indexOf('<', index)
            if (lt < 0) {
                builder.appendTextWithLinks(html.substring(index), formats.last())
                break
            }
            if (lt > index) {
                builder.appendTextWithLinks(html.substring(index, lt), formats.last())
            }
            val gt = findTagEnd(html, lt + 1)
            if (gt < 0) {
                builder.appendTextWithLinks(html.substring(lt), formats.last())
                break
            }
            val rawTag = html.substring(lt + 1, gt).trim()
            index = gt + 1
            if (rawTag.isEmpty()) continue
            if (rawTag.startsWith("!--")) {
                val end = html.indexOf("-->", lt + 4)
                index = if (end < 0) html.length else end + 3
                continue
            }
            if (rawTag.startsWith("!") || rawTag.startsWith("?")) continue
            val closing = rawTag.startsWith("/")
            val body = if (closing) rawTag.substring(1).trimStart() else rawTag
            val selfClosing = body.endsWith("/")
            val cleanBody = body.removeSuffix("/").trim()
            val name = cleanBody.takeWhile { it.isLetterOrDigit() }.lowercase()
            if (name.isEmpty()) continue
            val attrs = if (closing) emptyMap() else parseAttributes(cleanBody.substring(name.length))

            if (closing) {
                if (name in FORMAT_TAGS && formats.size > 1) {
                    formats.removeLast()
                }
                if (name in BLOCK_TAGS) builder.newLine()
                continue
            }
            when {
                name == "br" -> builder.newLine()
                name == "img" -> resolveUrl(attrs["src"], allowMailto = false)?.let(builder::addImage)
                name == "a" -> {
                    val href = resolveUrl(attrs["href"], allowMailto = true)
                    if (!selfClosing) formats.addLast(formats.last().copy(href = href))
                }
                name in BOLD_TAGS -> if (!selfClosing) formats.addLast(formats.last().copy(bold = true))
                name in ITALIC_TAGS -> if (!selfClosing) formats.addLast(formats.last().copy(italic = true))
                name in UNDERLINE_TAGS -> if (!selfClosing) formats.addLast(formats.last().copy(underline = true))
                name in BLOCK_TAGS -> {
                    builder.newLine()
                    if (!selfClosing) formats.addLast(formats.last())
                }
                name in FORMAT_TAGS && !selfClosing -> formats.addLast(formats.last())
            }
        }
        return builder.build()
    }

    private data class Format(
        val href: String? = null,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
    )

    private class Builder {
        private val blocks = mutableListOf<CommentBlock>()
        private val spans = mutableListOf<CommentSpan>()

        fun appendTextWithLinks(raw: String, format: Format) {
            val decoded = decodeEntities(raw)
            var text = WHITESPACE_REGEX.replace(decoded, " ")
            if (text.isEmpty()) return
            if (endsWithNewline()) text = text.trimStart(' ')
            if (text.isEmpty()) return
            if (spans.lastOrNull()?.text?.endsWith(" ") == true && text.startsWith(" ")) {
                text = text.drop(1)
                if (text.isEmpty()) return
            }
            if (format.href != null) {
                appendSpan(text, format)
                return
            }
            var cursor = 0
            for (match in URL_REGEX.findAll(text)) {
                if (match.range.first > cursor) {
                    appendSpan(text.substring(cursor, match.range.first), format)
                }
                val matched = match.value
                val linkText = matched.trimEnd { it in TRAILING_PUNCTUATION }
                if (linkText.isNotEmpty()) {
                    val href = if (linkText.startsWith("www.", ignoreCase = true)) {
                        "https://$linkText"
                    } else {
                        linkText
                    }
                    appendSpan(linkText, format.copy(href = resolveUrl(href, allowMailto = false)))
                    if (linkText.length < matched.length) {
                        appendSpan(matched.substring(linkText.length), format)
                    }
                } else {
                    appendSpan(matched, format)
                }
                cursor = match.range.last + 1
            }
            if (cursor < text.length) appendSpan(text.substring(cursor), format)
        }

        fun newLine() {
            trimTrailingSpaces()
            if (spans.isEmpty() || endsWithNewline()) return
            spans.add(CommentSpan("\n"))
        }

        fun addImage(url: String) {
            flushText()
            blocks.add(CommentBlock.Image(url))
        }

        fun build(): List<CommentBlock> {
            flushText()
            return blocks.toList()
        }

        private fun appendSpan(text: String, format: Format) {
            if (text.isEmpty()) return
            val last = spans.lastOrNull()
            if (last != null &&
                last.href == format.href &&
                last.bold == format.bold &&
                last.italic == format.italic &&
                last.underline == format.underline
            ) {
                spans[spans.lastIndex] = last.copy(text = last.text + text)
            } else {
                spans.add(
                    CommentSpan(
                        text = text,
                        href = format.href,
                        bold = format.bold,
                        italic = format.italic,
                        underline = format.underline,
                    ),
                )
            }
        }

        private fun trimTrailingSpaces() {
            while (spans.isNotEmpty()) {
                val last = spans.last()
                val trimmed = last.text.trimEnd(' ')
                if (trimmed.isEmpty()) {
                    spans.removeAt(spans.lastIndex)
                } else {
                    if (trimmed != last.text) spans[spans.lastIndex] = last.copy(text = trimmed)
                    break
                }
            }
        }

        private fun flushText() {
            trimEdge(leading = true)
            trimEdge(leading = false)
            if (spans.isNotEmpty() && spans.any { it.text.isNotBlank() }) {
                blocks.add(CommentBlock.Text(spans.toList()))
            }
            spans.clear()
        }

        private fun trimEdge(leading: Boolean) {
            if (leading) {
                while (spans.isNotEmpty()) {
                    val first = spans.first()
                    val trimmed = first.text.trimStart { it == ' ' || it == '\n' || it == '\t' }
                    if (trimmed.isEmpty()) {
                        spans.removeAt(0)
                    } else {
                        if (trimmed != first.text) spans[0] = first.copy(text = trimmed)
                        break
                    }
                }
            } else {
                while (spans.isNotEmpty()) {
                    val last = spans.last()
                    val trimmed = last.text.trimEnd { it == ' ' || it == '\n' || it == '\t' }
                    if (trimmed.isEmpty()) {
                        spans.removeAt(spans.lastIndex)
                    } else {
                        if (trimmed != last.text) spans[spans.lastIndex] = last.copy(text = trimmed)
                        break
                    }
                }
            }
        }

        private fun endsWithNewline(): Boolean = spans.lastOrNull()?.text?.endsWith("\n") == true
    }

    private fun findTagEnd(source: String, start: Int): Int {
        var i = start
        var quote: Char? = null
        while (i < source.length) {
            val c = source[i]
            if (quote != null) {
                if (c == quote) quote = null
            } else if (c == '"' || c == '\'') {
                quote = c
            } else if (c == '>') {
                return i
            }
            i++
        }
        return -1
    }

    private fun parseAttributes(raw: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        var i = 0
        while (i < raw.length) {
            while (i < raw.length && (raw[i].isWhitespace() || raw[i] == '/')) i++
            val nameStart = i
            while (i < raw.length && !raw[i].isWhitespace() && raw[i] != '=') i++
            if (i == nameStart) {
                i++
                continue
            }
            val name = raw.substring(nameStart, i).lowercase()
            while (i < raw.length && raw[i].isWhitespace()) i++
            if (i < raw.length && raw[i] == '=') {
                i++
                while (i < raw.length && raw[i].isWhitespace()) i++
                val value = if (i < raw.length && (raw[i] == '"' || raw[i] == '\'')) {
                    val quote = raw[i]
                    i++
                    val start = i
                    while (i < raw.length && raw[i] != quote) i++
                    val text = raw.substring(start, minOf(i, raw.length))
                    if (i < raw.length) i++
                    text
                } else {
                    val start = i
                    while (i < raw.length && !raw[i].isWhitespace()) i++
                    raw.substring(start, i)
                }
                result[name] = decodeEntities(value)
            } else {
                result[name] = ""
            }
        }
        return result
    }

    private fun decodeEntities(raw: String): String = ENTITY_REGEX.replace(raw) { match ->
        when (val entity = match.groupValues[1]) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos" -> "'"
            "nbsp" -> " "
            else -> when {
                entity.startsWith("#x", ignoreCase = true) ->
                    entity.substring(2).toIntOrNull(16)?.let(::codePointToString) ?: match.value
                entity.startsWith("#") ->
                    entity.substring(1).toIntOrNull()?.let(::codePointToString) ?: match.value
                else -> match.value
            }
        }
    }

    private fun codePointToString(codePoint: Int): String =
        if (Character.isValidCodePoint(codePoint)) String(Character.toChars(codePoint)) else ""

    private fun resolveUrl(raw: String?, allowMailto: Boolean): String? {
        val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val lower = value.lowercase()
        if (lower.startsWith("javascript:") || value.startsWith("#")) return null
        if (lower.startsWith("mailto:")) return if (allowMailto) value else null
        val candidate = if (value.startsWith("//")) "https:$value" else value
        val resolved = runCatching {
            val uri = URI(candidate)
            if (uri.isAbsolute) uri.toString() else URI(BASE_URL).resolve(candidate).toString()
        }.getOrNull() ?: return null
        val scheme = resolved.substringBefore(':', missingDelimiterValue = "").lowercase()
        return if (scheme == "http" || scheme == "https" || (allowMailto && scheme == "mailto")) resolved else null
    }
}

@Composable
internal fun CommentRichContent(
    comment: GalleryComment,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int? = null,
    imageMaxHeight: Dp = 240.dp,
    onOpenGallery: ((Long, String) -> Unit)? = null,
) {
    val blocks = remember(comment.contentHtml, comment.contentText) {
        CommentHtmlParser.parse(comment.contentHtml, comment.contentText)
    }
    if (blocks.isEmpty()) {
        Text(
            text = comment.contentText,
            style = style,
            color = color,
            maxLines = maxLines ?: Int.MAX_VALUE,
            overflow = if (maxLines != null) TextOverflow.Ellipsis else TextOverflow.Clip,
            modifier = modifier,
        )
        return
    }
    val linkColor = FolioTheme.colors.primary
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        blocks.forEachIndexed { index, block ->
            when (block) {
                is CommentBlock.Text -> {
                    val annotated = remember(block, linkColor, onOpenGallery) {
                        block.toAnnotatedString(linkColor, onOpenGallery)
                    }
                    Text(
                        text = annotated,
                        style = style,
                        color = color,
                        maxLines = maxLines ?: Int.MAX_VALUE,
                        overflow = if (maxLines != null) TextOverflow.Ellipsis else TextOverflow.Clip,
                    )
                }
                is CommentBlock.Image -> {
                    val colors = FolioTheme.colors
                    AsyncImage(
                        model = block.url,
                        contentDescription = stringResource(R.string.comments_image_description),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .widthIn(max = 260.dp)
                            .heightIn(max = imageMaxHeight)
                            .clip(FolioShapes.Sm)
                            .hairlineBorder(colors.border, FolioShapes.Sm)
                            .testTag("comment_image_$index"),
                    )
                }
            }
        }
    }
}

private fun CommentBlock.Text.toAnnotatedString(
    linkColor: Color,
    onOpenGallery: ((Long, String) -> Unit)?,
): AnnotatedString =
    buildAnnotatedString {
        spans.forEach { span ->
            val start = length
            append(span.text)
            val end = length
            if (start == end) return@forEach
            val underline = span.href != null || span.underline
            val spanStyle = SpanStyle(
                color = if (span.href != null) linkColor else Color.Unspecified,
                fontWeight = if (span.bold) FontWeight.Bold else null,
                fontStyle = if (span.italic) FontStyle.Italic else null,
                textDecoration = if (underline) TextDecoration.Underline else null,
            )
            addStyle(spanStyle, start, end)
            val href = span.href
            if (href != null) {
                val linkStyle = TextLinkStyles(
                    style = spanStyle.copy(
                        color = linkColor,
                        textDecoration = TextDecoration.Underline,
                    ),
                )
                val galleryLink = onOpenGallery?.let { GalleryLinkParser.parseGalleryLink(href) }
                if (galleryLink != null) {
                    addLink(
                        LinkAnnotation.Clickable(
                            tag = href,
                            styles = linkStyle,
                            linkInteractionListener = {
                                onOpenGallery(galleryLink.gid, galleryLink.token)
                            },
                        ),
                        start = start,
                        end = end,
                    )
                } else {
                    addLink(
                        LinkAnnotation.Url(
                            url = href,
                            styles = linkStyle,
                        ),
                        start = start,
                        end = end,
                    )
                }
            }
        }
    }
