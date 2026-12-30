package com.emaki.core.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.util.Locale

object GalleryListParser {
    private const val PAGE_TYPE = "gallery_list"
    private val PAGES_PATTERN = Regex("(\\d[\\d,]*)\\s+pages?\\b")
    private val PX_PATTERN = Regex("(\\d+)px")
    private val RESULT_COUNT_PATTERN = Regex("Found\\s+(.+?)\\s+results?", RegexOption.IGNORE_CASE)

    fun parse(html: String): ParseResult<GalleryListPage> {
        if (html.isBlank()) return ParseResult.Failure(PAGE_TYPE, listOf("html"))
        ParserSupport.detectRestrictions(html)?.let { return it }
        val doc = try {
            Jsoup.parse(html)
        } catch (e: Exception) {
            return ParseResult.Failure(PAGE_TYPE, listOf("html"), e.message)
        }
        if (ParserSupport.isEmptyListPage(doc.text())) return ParseResult.Empty
        val container = doc.selectFirst("table.itg") ?: doc.selectFirst("div.itg")
            ?: return ParseResult.Failure(PAGE_TYPE, listOf("itg"))
        val items = collectItems(container)
        val galleries = items.mapNotNull { parseSummary(it) }
        if (galleries.isEmpty()) {
            if (items.none { it.selectFirst("td") != null }) return ParseResult.Empty
            return ParseResult.Failure(PAGE_TYPE, listOf("galleries"), detail = "No gallery links found")
        }
        return ParseResult.Success(
            GalleryListPage(
                galleries = galleries,
                pagination = ParserSupport.parsePagination(doc, html),
                resultCount = parseResultCount(doc),
            ),
        )
    }

    internal fun collectItems(container: Element): List<Element> {
        if (container.tagName() != "table") return container.children()
        return container.children().flatMap { child ->
            if (child.tagName() in TABLE_SECTIONS) child.children() else listOf(child)
        }
    }

    internal fun parseSummary(item: Element): GallerySummary? {
        val classes = item.classNames().map { it.lowercase(Locale.ROOT) }
        if (classes.any { it in AD_CLASSES }) return null
        val linkElement = ParserSupport.findFirstGalleryLink(item) ?: return null
        val (gid, token) = ParserSupport.parseGalleryLink(linkElement.attr("href")) ?: return null
        val title = extractTitle(item) ?: return null
        val img = item.selectFirst("img")
        val (thumbWidth, thumbHeight) = parseThumbSize(img, item)
        val pinned = item.hasClass("pinned") || item.hasClass("sticky") ||
            item.attr("data-pinned") == "1" || item.selectFirst(".pinned, .sticky") != null
        return GallerySummary(
            gid = gid,
            token = token,
            title = title,
            category = GalleryCategory.fromSiteText(item.selectFirst(".cn, .cs")?.text()),
            uploader = item.selectFirst("a[href*=/uploader/]")?.text()?.trim()?.takeIf { it.isNotEmpty() },
            postedAt = (
                item.selectFirst("[id^=postedpop_]") ?: item.selectFirst("[id^=posted_]")
                )?.text()?.trim()?.takeIf { it.isNotEmpty() },
            pageCount = PAGES_PATTERN.find(item.text())?.groupValues?.get(1)
                ?.replace(",", "")?.toIntOrNull(),
            rating = parseRating(item.selectFirst(".ir")?.attr("style")),
            thumbUrl = img?.let { imageSrc(it) },
            thumbWidth = thumbWidth,
            thumbHeight = thumbHeight,
            tags = parseTags(item),
            isPinned = pinned,
        )
    }

    private fun extractTitle(item: Element): String? {
        item.selectFirst(".glink")?.text()?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        val glname = item.selectFirst(".glname")
        if (glname != null) {
            val clone = glname.clone()
            clone.select("table").remove()
            clone.text().trim().takeIf { it.isNotEmpty() }?.let { return it }
        }
        return item.selectFirst("a[title]")?.attr("title")?.trim()?.takeIf { it.isNotEmpty() }
            ?: item.selectFirst("img")?.attr("title")?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun imageSrc(img: Element): String? {
        fun usable(value: String?): String? =
            value?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("data:", ignoreCase = true) }

        return usable(img.attr("data-src")) ?: usable(img.attr("src"))
    }

    private fun parseThumbSize(img: Element?, item: Element): Pair<Int?, Int?> {
        val style = img?.attr("style").orEmpty()
        var width = ParserSupport.parseCssPx(style, "width")
        var height = ParserSupport.parseCssPx(style, "height")
        if (width == null || height == null) {
            val holderStyle = item.selectFirst(".gl3t, .gl3c, .glthumb")?.attr("style").orEmpty()
            width = width ?: ParserSupport.parseCssPx(holderStyle, "width")
            height = height ?: ParserSupport.parseCssPx(holderStyle, "height")
        }
        return width to height
    }

    private fun parseRating(style: String?): Double? {
        if (style.isNullOrBlank()) return null
        val matches = PX_PATTERN.findAll(style).take(2).map { it.groupValues[1].toIntOrNull() ?: 0 }.toList()
        if (matches.size < 2) return null
        val fullStars = 5 - matches[0] / 16
        val rating = if (matches[1] == 21) fullStars - 1 + 0.5 else fullStars.toDouble()
        return rating.coerceIn(0.0, 5.0)
    }

    private fun parseTags(item: Element): List<String> =
        item.select(".gt, .gtl").mapNotNull { element ->
            element.attr("title").trim().takeIf { it.isNotEmpty() }
                ?: element.text().trim().takeIf { it.isNotEmpty() }
        }.distinct()

    private fun parseResultCount(doc: Document): String? {
        val text = doc.selectFirst(".searchtext")?.text() ?: return null
        val raw = RESULT_COUNT_PATTERN.find(text)?.groupValues?.get(1)?.trim()?.lowercase(Locale.ROOT) ?: return null
        return when {
            raw.contains("thousands") -> "1,000+"
            raw.startsWith("about ") -> raw.removePrefix("about ").trim().replace(" ", "") + "+"
            else -> raw.replace(" ", "")
        }
    }

    private val TABLE_SECTIONS = setOf("tbody", "thead", "tfoot")
    private val AD_CLASSES = setOf("ad", "ads", "advertisement", "advert")
}
