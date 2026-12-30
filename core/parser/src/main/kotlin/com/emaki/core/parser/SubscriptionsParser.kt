package com.emaki.core.parser

import org.jsoup.Jsoup

object SubscriptionsParser {
    private const val PAGE_TYPE = "subscriptions"
    private const val NO_WATCHED_MARKER = "You do not have any watched tags"

    fun parse(html: String): ParseResult<SubscriptionsPage> {
        if (html.isBlank()) return ParseResult.Failure(PAGE_TYPE, listOf("html"))
        ParserSupport.detectRestrictions(html)?.let { return it }
        val doc = try {
            Jsoup.parse(html)
        } catch (e: Exception) {
            return ParseResult.Failure(PAGE_TYPE, listOf("html"), e.message)
        }
        if (doc.text().contains(NO_WATCHED_MARKER, ignoreCase = true)) {
            return ParseResult.Success(SubscriptionsPage(hasWatchedTags = false))
        }
        return when (val list = GalleryListParser.parse(html)) {
            is ParseResult.Success -> ParseResult.Success(
                SubscriptionsPage(
                    galleries = list.value.galleries,
                    pagination = list.value.pagination,
                    hasWatchedTags = true,
                    resultCount = list.value.resultCount,
                ),
            )
            ParseResult.Empty -> ParseResult.Empty
            is ParseResult.Restricted -> list
            is ParseResult.Failure -> ParseResult.Failure(PAGE_TYPE, list.missingFields, list.detail)
        }
    }
}
