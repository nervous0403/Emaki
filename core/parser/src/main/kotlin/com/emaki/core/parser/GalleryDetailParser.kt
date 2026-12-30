package com.emaki.core.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.util.Locale

object GalleryDetailParser {
    private const val PAGE_TYPE = "gallery_detail"
    private const val OFFENSIVE_MARKER =
        "(And if you choose to ignore this warning, you lose all rights to complain about it in the future.)"
    private const val PINING_MARKER = "This gallery is pining for the fjords."
    private const val UNAVAILABLE_MARKER = "This gallery is unavailable"
    private val GID_PATTERN = Regex("var\\s+gid\\s*=\\s*(\\d+)\\s*;")
    private val TOKEN_PATTERN = Regex("var\\s+token\\s*=\\s*\"([^\"]+)\"")
    private val API_UID_PATTERN = Regex("var\\s+apiuid\\s*=\\s*(-?\\d+)\\s*;")
    private val API_KEY_PATTERN = Regex("var\\s+apikey\\s*=\\s*\"([^\"]*)\"")
    private val ERROR_DIV_PATTERN = Regex("<div class=\"d\"[^>]*>\\s*<p>([^<]+)</p>", RegexOption.DOT_MATCHES_ALL)
    private val LENGTH_PATTERN = Regex("([\\d,]+)\\s+pages?")

    fun parse(html: String): ParseResult<GalleryDetailDto> {
        if (html.isBlank()) return ParseResult.Failure(PAGE_TYPE, listOf("html"))
        ParserSupport.detectRestrictions(html)?.let { return it }
        if (html.contains(OFFENSIVE_MARKER, ignoreCase = true)) {
            return ParseResult.Restricted(RestrictionReason.CONTENT_RESTRICTED)
        }
        if (html.contains(PINING_MARKER, ignoreCase = true) || html.contains(UNAVAILABLE_MARKER, ignoreCase = true)) {
            return ParseResult.Restricted(RestrictionReason.GALLERY_UNAVAILABLE)
        }
        val gid = GID_PATTERN.find(html)?.groupValues?.get(1)?.toLongOrNull()
        val token = TOKEN_PATTERN.find(html)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
        if (gid == null || token == null) {
            val missing = buildList {
                if (gid == null) add("gid")
                if (token == null) add("token")
            }
            val detail = ERROR_DIV_PATTERN.find(html)?.groupValues?.get(1)?.trim()
            return ParseResult.Failure(PAGE_TYPE, missing, detail)
        }
        val doc = try {
            Jsoup.parse(html)
        } catch (e: Exception) {
            return ParseResult.Failure(PAGE_TYPE, listOf("html"), e.message)
        }

        val info = parseInfoTable(doc)
        val rating = parseRating(doc.getElementById("rating_label")?.text())
        val favoriteText = doc.getElementById("gdf")?.text()?.trim()?.replace(Regex("\\s+"), " ")
        val isFavorited = !favoriteText.isNullOrEmpty() && !favoriteText.equals("Add to Favorites", ignoreCase = true)
        val previewResult = GalleryPreviewParser.parseDocument(doc, html)
        val preview = (previewResult as? ParseResult.Success)?.value
        val previewPages = preview?.pagination?.totalPages ?: ParserSupport.parsePagination(doc, html).totalPages

        return ParseResult.Success(
            GalleryDetailDto(
                gid = gid,
                token = token,
                title = doc.getElementById("gn")?.text()?.trim().orEmpty(),
                titleJpn = doc.getElementById("gj")?.text()?.trim()?.takeIf { it.isNotEmpty() },
                category = GalleryCategory.fromSiteText(doc.selectFirst("#gdc .cn, #gdc .cs")?.text()),
                uploader = doc.selectFirst("#gdn a[href*=/uploader/]")?.text()?.trim()?.takeIf { it.isNotEmpty() }
                    ?: doc.getElementById("gdn")?.text()?.trim()?.takeIf { it.isNotEmpty() },
                postedAt = info["posted"]?.text()?.trim()?.takeIf { it.isNotEmpty() },
                parentUrl = info["parent"]?.selectFirst("a[href]")?.attr("href")?.trim()?.takeIf { it.isNotEmpty() },
                visible = info["visible"]?.text()?.trim()?.takeIf { it.isNotEmpty() },
                language = info["language"]?.text()?.trim()?.takeIf { it.isNotEmpty() },
                fileSize = info["file size"]?.text()?.trim()?.takeIf { it.isNotEmpty() },
                pageCount = info["length"]?.text()?.let { text ->
                    LENGTH_PATTERN.find(text)?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull()
                },
                favoriteCount = parseFavoriteCount(info["favorited"]?.text()),
                rating = rating,
                ratingCount = ParserSupport.parseCount(doc.getElementById("rating_count")?.text()),
                isFavorited = isFavorited,
                favoriteName = favoriteText?.takeIf { isFavorited },
                thumbUrl = parseThumbUrl(doc),
                tags = parseTagGroups(doc),
                previewPages = previewPages,
                preview = preview,
                apiUid = API_UID_PATTERN.find(html)?.groupValues?.get(1)?.toLongOrNull(),
                apiKey = API_KEY_PATTERN.find(html)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() },
            ),
        )
    }

    private fun parseInfoTable(doc: Document): Map<String, Element> {
        val result = LinkedHashMap<String, Element>()
        for (row in doc.select("#gdd tr")) {
            val cells = row.select("td")
            if (cells.size < 2) continue
            val key = cells[0].text().trim().trimEnd(':').trim().lowercase(Locale.ROOT)
            if (key.isNotEmpty()) result[key] = cells[1]
        }
        return result
    }

    private fun parseFavoriteCount(text: String?): Int? {
        val value = text?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() } ?: return null
        return when {
            value.startsWith("never") -> 0
            value.startsWith("once") -> 1
            else -> value.substringBefore(' ').replace(",", "").toIntOrNull()
        }
    }

    private fun parseRating(label: String?): Double? {
        val text = label?.trim().orEmpty()
        if (text.isEmpty() || text.contains("Not Yet Rated", ignoreCase = true)) return null
        return Regex("([0-9]+(?:\\.[0-9]+)?)\\s*$").find(text)?.groupValues?.get(1)?.toDoubleOrNull()
    }

    private fun parseThumbUrl(doc: Document): String? {
        val holder = doc.getElementById("gd1") ?: return null
        val element = holder.selectFirst("[style*=url]") ?: return null
        return ParserSupport.findBackgroundUrl(element.attr("style"))
    }

    private fun parseTagGroups(doc: Document): List<GalleryTagGroup> =
        doc.select("#taglist tr").mapNotNull { row ->
            val cells = row.select("td")
            if (cells.size < 2) return@mapNotNull null
            val namespace = cells[0].text().trim().trimEnd(':').trim()
            val tags = cells[1].select("a").mapNotNull { anchor ->
                anchor.text().trim().substringBefore('|').trim().takeIf { it.isNotEmpty() }
            }
            if (namespace.isEmpty() || tags.isEmpty()) null else GalleryTagGroup(namespace, tags)
        }
}
