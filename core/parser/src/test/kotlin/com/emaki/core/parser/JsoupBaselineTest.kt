package com.emaki.core.parser

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JsoupBaselineTest {
    @Test
    fun parsesAndSelectsHtml() {
        val doc = Jsoup.parse("<div class='it'><a href='/g/1' title='Sample'>Title</a></div>")
        val link = doc.selectFirst("div.it a")!!
        assertEquals("Sample", link.attr("title"))
        assertEquals("/g/1", link.attr("href"))
        assertEquals("Title", link.text())
    }

    @Test
    fun toleratesMalformedHtml() {
        val doc = Jsoup.parse("<table><tr><td>one<td>two</table><p>tail")
        assertEquals(listOf("one", "two"), doc.select("td").map { it.text() })
        assertTrue(doc.text().contains("tail"))
    }
}
