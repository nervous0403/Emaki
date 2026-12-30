package com.emaki.core.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

object GalleryPreviewParser {
    private const val PAGE_TYPE = "gallery_preview"

    fun parse(html: String): ParseResult<GalleryPreviewDto> {
        if (html.isBlank()) return ParseResult.Failure(PAGE_TYPE, listOf("html"))
        ParserSupport.detectRestrictions(html)?.let { return it }
        val doc = try {
            Jsoup.parse(html)
        } catch (e: Exception) {
            return ParseResult.Failure(PAGE_TYPE, listOf("html"), e.message)
        }
        return parseDocument(doc, html)
    }

    internal fun parseDocument(doc: Document, html: String): ParseResult<GalleryPreviewDto> {
        val pagination = ParserSupport.parsePagination(doc, html)
        val modernContainer = doc.selectFirst(".gt200, .gt100")
        if (modernContainer != null) {
            val items = parseModernItems(modernContainer)
            return if (items.isEmpty()) ParseResult.Empty
            else ParseResult.Success(GalleryPreviewDto(items, PreviewMode.NORMAL, pagination))
        }
        val legacyNormal = doc.select(".gdtm")
        if (legacyNormal.isNotEmpty()) {
            val items = legacyNormal.mapNotNull { parseLegacyNormalItem(it) }.distinctBy { it.pageNumber }
                .sortedBy { it.pageNumber }
            return if (items.isEmpty()) ParseResult.Empty
            else ParseResult.Success(GalleryPreviewDto(items, PreviewMode.NORMAL, pagination))
        }
        val largeItems = doc.select(".gdtl")
        if (largeItems.isNotEmpty()) {
            val items = largeItems.mapNotNull { parseLargeItem(it) }.distinctBy { it.pageNumber }
                .sortedBy { it.pageNumber }
            return if (items.isEmpty()) ParseResult.Empty
            else ParseResult.Success(GalleryPreviewDto(items, PreviewMode.LARGE, pagination))
        }
        if (doc.selectFirst(".gdt, #gdt") != null) return ParseResult.Empty
        return ParseResult.Failure(PAGE_TYPE, listOf("preview"))
    }

    private fun parseModernItems(container: Element): List<GalleryPreviewItem> {
        val items = ArrayList<GalleryPreviewItem>()
        for (anchor in container.select("a[href]")) {
            val pageUrl = anchor.attr("href").trim().takeIf { it.isNotEmpty() } ?: continue
            val holder = anchor.selectFirst("div[title], div[style*=url]") ?: continue
            val pageTitle = ParserSupport.parsePageTitle(holder.attr("title")) ?: continue
            val style = holder.attr("style")
            val imageUrl = ParserSupport.findBackgroundUrl(style) ?: continue
            val (xOffset, yOffset) = ParserSupport.parseStyleOffsets(style)
            items += GalleryPreviewItem(
                pageNumber = pageTitle.first,
                pageUrl = pageUrl,
                imageUrl = imageUrl,
                width = ParserSupport.parseCssPx(style, "width") ?: 0,
                height = ParserSupport.parseCssPx(style, "height") ?: 0,
                xOffset = xOffset,
                yOffset = yOffset,
                title = pageTitle.second,
            )
        }
        return items.distinctBy { it.pageNumber }.sortedBy { it.pageNumber }
    }

    private fun parseLegacyNormalItem(element: Element): GalleryPreviewItem? {
        val anchor = element.selectFirst("a[href]") ?: return null
        val pageUrl = anchor.attr("href").trim().takeIf { it.isNotEmpty() } ?: return null
        val styleHolder = element.selectFirst("div[style*=url]")
            ?: element.takeIf { it.attr("style").contains("url(") }
            ?: return null
        val style = styleHolder.attr("style")
        val imageUrl = ParserSupport.findBackgroundUrl(style) ?: return null
        val img = element.selectFirst("img")
        val titleSource = img?.attr("title")?.takeIf { it.isNotBlank() }
            ?: styleHolder.attr("title").takeIf { it.isNotBlank() }
        val parsedTitle = ParserSupport.parsePageTitle(titleSource)
        val pageNumber = parsedTitle?.first
            ?: img?.attr("alt")?.trim()?.toIntOrNull()
            ?: anchor.text().trim().toIntOrNull()
            ?: return null
        val (xOffset, yOffset) = ParserSupport.parseStyleOffsets(style)
        return GalleryPreviewItem(
            pageNumber = pageNumber,
            pageUrl = pageUrl,
            imageUrl = imageUrl,
            width = ParserSupport.parseCssPx(style, "width") ?: 0,
            height = ParserSupport.parseCssPx(style, "height") ?: 0,
            xOffset = xOffset,
            yOffset = yOffset,
            title = parsedTitle?.second,
        )
    }

    private fun parseLargeItem(element: Element): GalleryPreviewItem? {
        val anchor = element.selectFirst("a[href]") ?: return null
        val img = element.selectFirst("img") ?: return null
        val pageUrl = anchor.attr("href").trim().takeIf { it.isNotEmpty() } ?: return null
        val imageUrl = usableImageUrl(img.attr("data-src")) ?: usableImageUrl(img.attr("src")) ?: return null
        val parsedTitle = ParserSupport.parsePageTitle(img.attr("title"))
        val pageNumber = parsedTitle?.first ?: img.attr("alt").trim().toIntOrNull() ?: return null
        return GalleryPreviewItem(
            pageNumber = pageNumber,
            pageUrl = pageUrl,
            imageUrl = imageUrl,
            width = ParserSupport.parseCssPx(img.attr("style"), "width") ?: img.attr("width").toIntOrNull() ?: 0,
            height = ParserSupport.parseCssPx(img.attr("style"), "height") ?: img.attr("height").toIntOrNull() ?: 0,
            title = parsedTitle?.second,
        )
    }

    private fun usableImageUrl(value: String?): String? =
        value?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("data:", ignoreCase = true) }
}
