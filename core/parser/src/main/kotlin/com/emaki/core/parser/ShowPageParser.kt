package com.emaki.core.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Document

/**
 * Parses a gallery showpage into the original image address, full-size download link and
 * navigation metadata. Mirrors the E1-04 parser conventions: blank HTML is a failure and
 * login/captcha markers are surfaced as [ShowPageParseResult.Restricted].
 */
object ShowPageParser {
    private const val UNAVAILABLE_MARKER = "This gallery is unavailable"
    private const val PINING_MARKER = "This gallery is pining for the fjords."
    private const val OFFENSIVE_MARKER =
        "(And if you choose to ignore this warning, you lose all rights to complain about it in the future.)"
    private val SHOW_KEY_PATTERN = Regex("var\\s+showkey\\s*=\\s*[\"']([0-9a-zA-Z_-]+)[\"']")
    private val SKIP_HATH_PATTERN = Regex("nl\\('([^']+)'\\)")
    private val PAGE_COUNTER_PATTERN = Regex("<span>(\\d+)</span>\\s*/\\s*<span>(\\d+)</span>")
    private val IMAGE_TAG_PATTERN = Regex("<img[^>]*src=\"([^\"]+)\"[^>]*style=")
    private val ORIGINAL_LINK_PATTERN = Regex("<a[^>]*href=\"([^\"]+)fullimg([^\"]+)\"")
    private val FILE_INFO_PATTERN = Regex("^(.+?)\\s+::\\s+(\\d+)\\s+x\\s+(\\d+)\\s+::\\s+(.+)$")
    private val XRES_PATTERN = Regex("var\\s+xres\\s*=\\s*(\\d+)")
    private val YRES_PATTERN = Regex("var\\s+yres\\s*=\\s*(\\d+)")
    private val QUOTA_PLACEHOLDER_PATTERN = Regex("/509s?\\.gif(\\?.*)?$", RegexOption.IGNORE_CASE)
    private val LOADING_PLACEHOLDER_PATTERN = Regex("/loading\\.gif(\\?.*)?$", RegexOption.IGNORE_CASE)
    private val LOADING_MARKERS = listOf(
        "load_image(",
        "loadfail",
        "if the image fails loading",
        "please wait",
    )

    fun parse(html: String): ShowPageParseResult {
        if (html.isBlank()) return ShowPageParseResult.Failure(listOf("html"))
        ParserSupport.detectRestrictions(html)?.let { restricted ->
            return ShowPageParseResult.Restricted(restricted.reason, restricted.detail)
        }
        if (html.contains(OFFENSIVE_MARKER, ignoreCase = true)) {
            return ShowPageParseResult.Restricted(RestrictionReason.CONTENT_RESTRICTED)
        }
        if (html.contains(PINING_MARKER, ignoreCase = true) || html.contains(UNAVAILABLE_MARKER, ignoreCase = true)) {
            return ShowPageParseResult.Restricted(RestrictionReason.GALLERY_UNAVAILABLE)
        }
        val doc = try {
            Jsoup.parse(html)
        } catch (e: Exception) {
            return ShowPageParseResult.Failure(listOf("html"), e.message)
        }
        val imgElement = doc.selectFirst("img#img")
            ?: doc.selectFirst("#i3 img")
            ?: doc.selectFirst("img[src][style]")
        val imageUrl = usableUrl(imgElement?.attr("src"))
            ?: IMAGE_TAG_PATTERN.find(html)?.groupValues?.get(1)?.let(::decodeEntities)
                ?.trim()
                ?.takeIf { it.isNotEmpty() && !it.startsWith("data:", ignoreCase = true) }
        if (imageUrl == null) {
            return if (looksLikeLoadingPage(html)) ShowPageParseResult.Loading
            else ShowPageParseResult.Failure(listOf("image"))
        }
        if (QUOTA_PLACEHOLDER_PATTERN.containsMatchIn(imageUrl)) return ShowPageParseResult.QuotaExceeded
        if (LOADING_PLACEHOLDER_PATTERN.containsMatchIn(imageUrl)) return ShowPageParseResult.Loading

        val fileInfo = parseFileInfo(doc)
        val style = imgElement?.attr("style").orEmpty()
        val width = ParserSupport.parseCssPx(style, "width")
            ?: fileInfo?.width
            ?: imgElement?.attr("width")?.toIntOrNull()
            ?: XRES_PATTERN.find(html)?.groupValues?.get(1)?.toIntOrNull()
        val height = ParserSupport.parseCssPx(style, "height")
            ?: fileInfo?.height
            ?: imgElement?.attr("height")?.toIntOrNull()
            ?: YRES_PATTERN.find(html)?.groupValues?.get(1)?.toIntOrNull()
        val counter = PAGE_COUNTER_PATTERN.find(html)
        val pageNumber = counter?.groupValues?.get(1)?.toIntOrNull()
        val totalPages = counter?.groupValues?.get(2)?.toIntOrNull()
        return ShowPageParseResult.Image(
            ShowPageDto(
                imageUrl = imageUrl,
                originalImageUrl = parseOriginalImageUrl(doc, html),
                showKey = SHOW_KEY_PATTERN.find(html)?.groupValues?.get(1)?.takeIf { it.isNotBlank() },
                skipHathKey = SKIP_HATH_PATTERN.find(html)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() },
                pageNumber = pageNumber,
                totalPages = totalPages,
                width = width,
                height = height,
                fileName = fileInfo?.fileName,
                fileSize = fileInfo?.fileSize,
            ),
        )
    }

    private fun usableUrl(raw: String?): String? =
        raw?.let(::decodeEntities)
            ?.trim()
            ?.takeIf { it.isNotEmpty() && !it.startsWith("data:", ignoreCase = true) }

    private fun decodeEntities(value: String): String =
        value.replace("&amp;", "&").replace("&#38;", "&").replace("&#x26;", "&")

    private fun looksLikeLoadingPage(html: String): Boolean {
        val lower = html.lowercase()
        return LOADING_MARKERS.any { lower.contains(it) }
    }

    private fun parseOriginalImageUrl(doc: Document, html: String): String? {
        val linked = doc.select("a[href]")
            .map { it.attr("href").trim() }
            .firstOrNull { it.contains("fullimg", ignoreCase = true) }
        if (!linked.isNullOrBlank()) return decodeEntities(linked)
        val match = ORIGINAL_LINK_PATTERN.find(html) ?: return null
        return decodeEntities(match.groupValues[1] + "fullimg" + match.groupValues[2]).trim()
    }

    private data class FileInfo(
        val fileName: String?,
        val width: Int?,
        val height: Int?,
        val fileSize: String?,
    )

    private fun parseFileInfo(doc: Document): FileInfo? {
        val container = doc.selectFirst("#i4") ?: doc.selectFirst("#i1") ?: return null
        val text = container.select("div")
            .map { it.ownText().trim() }
            .firstOrNull { it.contains("::") }
            ?: container.ownText().trim().takeIf { it.contains("::") }
            ?: return null
        val match = FILE_INFO_PATTERN.find(text) ?: return null
        return FileInfo(
            fileName = match.groupValues[1].trim().takeIf { it.isNotEmpty() },
            width = match.groupValues[2].toIntOrNull(),
            height = match.groupValues[3].toIntOrNull(),
            fileSize = match.groupValues[4].trim().takeIf { it.isNotEmpty() },
        )
    }
}
