package com.emaki.feature.gallery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentHtmlParserTest {
    private fun List<CommentBlock>.plainText(): String = joinToString("|") { block ->
        when (block) {
            is CommentBlock.Text -> block.spans.joinToString("") { it.text }
            is CommentBlock.Image -> "[img:${block.url}]"
        }
    }

    private fun List<CommentBlock>.allSpans(): List<CommentSpan> =
        filterIsInstance<CommentBlock.Text>().flatMap { it.spans }

    @Test
    fun parsesLineBreaksEntitiesAndParagraphs() {
        val blocks = CommentHtmlParser.parse("Line one<br/>Line two &amp; more")
        assertEquals("Line one\nLine two & more", blocks.plainText())

        val paragraphs = CommentHtmlParser.parse("<p>First</p><p>Second</p>")
        assertEquals("First\nSecond", paragraphs.plainText())
    }

    @Test
    fun keepsInlineFormattingAndEntityCharacters() {
        val blocks = CommentHtmlParser.parse("<b>bold</b> <i>italic</i> <u>under</u> &#039;q&#039;")
        val spans = blocks.allSpans()
        assertEquals("bold italic under 'q'", blocks.plainText())
        assertTrue(spans.first { it.text == "bold" }.bold)
        assertTrue(spans.first { it.text == "italic" }.italic)
        assertTrue(spans.first { it.text == "under" }.underline)
    }

    @Test
    fun parsesAnchorsAndAutoLinksBareUrls() {
        val html = """Check <a href="https://example.com/path?a=1&amp;b=2">this link</a> or https://foo.test/y."""
        val blocks = CommentHtmlParser.parse(html)
        val spans = blocks.allSpans()
        assertEquals("Check this link or https://foo.test/y.", blocks.plainText())
        assertEquals("https://example.com/path?a=1&b=2", spans.first { it.text == "this link" }.href)
        assertEquals("https://foo.test/y", spans.first { it.text == "https://foo.test/y" }.href)
        assertTrue(spans.last().text == "." && spans.last().href == null)
    }

    @Test
    fun resolvesRelativeLinksAndRejectsUnsafeSchemes() {
        val blocks = CommentHtmlParser.parse(
            """<a href="/g/123/abc/">relative</a> <a href="javascript:alert(1)">bad</a>""",
        )
        val spans = blocks.allSpans()
        assertEquals("https://e-hentai.org/g/123/abc/", spans.first { it.text == "relative" }.href)
        assertTrue(spans.any { it.text.contains("bad") })
        assertTrue(spans.filter { it.text.contains("bad") }.all { it.href == null })
    }

    @Test
    fun parsesImagesAsSeparateBlocksAndResolvesRelativeSources() {
        val blocks = CommentHtmlParser.parse(
            """<p>hello</p><img src="https://img.example/a.jpg" /><img src="//img.example/b.png"><p>world</p>""",
        )
        assertEquals(
            "hello|[img:https://img.example/a.jpg]|[img:https://img.example/b.png]|world",
            blocks.plainText(),
        )
        val withCaption = CommentHtmlParser.parse("""before <img src="/img/c.png"> after""")
        assertEquals("before|[img:https://e-hentai.org/img/c.png]|after", withCaption.plainText())
    }

    @Test
    fun dropsBlankImagesAndFallsBackToPlainText() {
        val blankImage = CommentHtmlParser.parse("""text <img src=" "> more""")
        assertEquals("text more", blankImage.plainText())

        val fallback = CommentHtmlParser.parse("", "fallback https://example.com/x")
        val spans = fallback.allSpans()
        assertEquals("fallback https://example.com/x", fallback.plainText())
        assertEquals("https://example.com/x", spans.first { it.text == "https://example.com/x" }.href)
    }
}
