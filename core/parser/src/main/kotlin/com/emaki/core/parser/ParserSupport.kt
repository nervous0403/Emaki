package com.emaki.core.parser

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

internal object ParserSupport {
    val GALLERY_LINK = Regex("/g/(\\d+)/([0-9a-fA-F]+)")

    private val LOGIN_MARKERS = listOf(
        "you must be logged in",
        "you are not logged in",
        "you need to be logged in",
        "this page requires you to log on",
    )
    private val CAPTCHA_MARKERS = listOf(
        "you must prove you are human",
        "prove you are not a robot",
    )
    private val EMPTY_LIST_MARKERS = listOf(
        "No unfiltered results in this page range",
        "No hits found",
        "You have no favorites",
        "No favorites found",
    )
    private val COMMENT_DATE_FORMAT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd MMMM yyyy, HH:mm", Locale.ENGLISH)
    private val PREV_URL_JS = Regex("var\\s+prevurl\\s*=\\s*\"([^\"]*)\"")
    private val NEXT_URL_JS = Regex("var\\s+nexturl\\s*=\\s*\"([^\"]*)\"")

    fun detectRestrictions(html: String): ParseResult.Restricted? {
        val lower = html.lowercase(Locale.ROOT)
        if (LOGIN_MARKERS.any { lower.contains(it) }) {
            return ParseResult.Restricted(RestrictionReason.LOGIN_REQUIRED)
        }
        if (CAPTCHA_MARKERS.any { lower.contains(it) }) {
            return ParseResult.Restricted(RestrictionReason.CAPTCHA)
        }
        return null
    }

    fun isEmptyListPage(text: String): Boolean =
        EMPTY_LIST_MARKERS.any { text.contains(it, ignoreCase = true) }

    fun parseGalleryLink(href: String?): Pair<Long, String>? {
        val match = GALLERY_LINK.find(href ?: return null) ?: return null
        val gid = match.groupValues[1].toLongOrNull() ?: return null
        return gid to match.groupValues[2]
    }

    fun findFirstGalleryLink(element: Element): Element? {
        if (element.tagName() == "a" && GALLERY_LINK.containsMatchIn(element.attr("href"))) return element
        return element.select("a[href]").firstOrNull { GALLERY_LINK.containsMatchIn(it.attr("href")) }
    }

    fun parsePagination(doc: Document, html: String): PageInfo {
        val ptt = doc.selectFirst("table.ptt") ?: doc.selectFirst(".ptt")
        if (ptt != null) {
            val cells = ptt.select("td")
            if (cells.isNotEmpty()) {
                val currentPage = cells.firstOrNull { it.hasClass("ptds") }?.text()?.trim()?.toIntOrNull()
                val totalPages = cells.getOrNull(cells.size - 2)?.text()?.trim()?.toIntOrNull()
                val prevUrl = cells.firstOrNull()?.selectFirst("a[href]")?.attr("href")?.trim()?.takeIf { it.isNotEmpty() }
                val nextUrl = cells.lastOrNull()?.selectFirst("a[href]")?.attr("href")?.trim()?.takeIf { it.isNotEmpty() }
                return PageInfo(
                    currentPage = currentPage,
                    totalPages = totalPages,
                    prevUrl = prevUrl,
                    nextUrl = nextUrl,
                )
            }
        }
        val searchNav = doc.selectFirst(".searchnav")
        if (searchNav != null) {
            fun navHref(vararg ids: String): String? =
                ids.firstNotNullOfOrNull { id ->
                    searchNav.getElementById(id)?.attr("href")?.trim()?.takeIf { it.isNotEmpty() }
                }

            val first = navHref("ufirst", "uFirst")
            val prev = navHref("uprev")
            val next = navHref("unext")
            val last = navHref("ulast", "uLast")
            if (first != null || prev != null || next != null || last != null) {
                return PageInfo(firstUrl = first, prevUrl = prev, nextUrl = next, lastUrl = last)
            }
        }
        val prev = PREV_URL_JS.find(html)?.groupValues?.get(1)?.takeIf { it.isNotBlank() }
        val next = NEXT_URL_JS.find(html)?.groupValues?.get(1)?.takeIf { it.isNotBlank() }
        if (prev != null || next != null) return PageInfo(prevUrl = prev, nextUrl = next)
        return PageInfo()
    }

    fun findBackgroundUrl(style: String): String? =
        Regex("url\\(([^)]+)\\)").find(style)?.groupValues?.get(1)?.trim()?.trim('"', '\'')

    fun parseCssPx(style: String, property: String): Int? =
        Regex("${Regex.escape(property)}\\s*:\\s*(\\d+)\\s*px").find(style)?.groupValues?.get(1)?.toIntOrNull()

    /** Parses CSS `background-position` style offsets after `url(...)`; returns absolute offsets. */
    fun parseStyleOffsets(style: String): Pair<Int, Int> {
        val urlMatch = Regex("url\\(([^)]+)\\)").find(style) ?: return 0 to 0
        val rest = style.substring(urlMatch.range.last + 1)
        val offsetMatch = Regex("(-?\\d+)(?:px)?\\s+(-?\\d+)(?:px)?").find(rest) ?: return 0 to 0
        val x = offsetMatch.groupValues[1].toIntOrNull() ?: 0
        val y = offsetMatch.groupValues[2].toIntOrNull() ?: 0
        return abs(x) to abs(y)
    }

    fun parsePageTitle(raw: String?): Pair<Int, String?>? {
        if (raw.isNullOrBlank()) return null
        val match = Regex("Page\\s+(\\d+)(?:\\s*:\\s*(.*))?").find(raw.trim()) ?: return null
        val number = match.groupValues[1].toIntOrNull() ?: return null
        val title = match.groupValues.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() }
        return number to title
    }

    fun parseCommentTimeMillis(text: String?): Long? {
        val trimmed = text?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        return try {
            LocalDateTime.parse(trimmed, COMMENT_DATE_FORMAT).toInstant(ZoneOffset.UTC).toEpochMilli()
        } catch (e: Exception) {
            null
        }
    }

    fun parseCount(text: String?): Int? =
        text?.replace(",", "")?.trim()?.toIntOrNull()

    fun parseLongCount(text: String?): Long? =
        text?.replace(",", "")?.trim()?.toLongOrNull()

    fun queryParam(url: String?, name: String): String? =
        url?.let { Regex("[?&]${Regex.escape(name)}=([^&#]*)").find(it)?.groupValues?.get(1) }
}
