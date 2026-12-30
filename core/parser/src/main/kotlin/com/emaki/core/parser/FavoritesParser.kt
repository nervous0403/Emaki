package com.emaki.core.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Document

object FavoritesParser {
    private const val PAGE_TYPE = "favorites"
    private val FAVCAT_PARAM = Regex("[?&]favcat=(\\d+)")
    private val FAVCAT_URL = Regex("['\"]([^'\"]*favorites\\.php[^'\"]*)['\"]")

    fun parse(html: String): ParseResult<FavoritesPage> {
        if (html.isBlank()) return ParseResult.Failure(PAGE_TYPE, listOf("html"))
        ParserSupport.detectRestrictions(html)?.let { return it }
        val doc = try {
            Jsoup.parse(html)
        } catch (e: Exception) {
            return ParseResult.Failure(PAGE_TYPE, listOf("html"), e.message)
        }
        val folders = parseFolders(doc)
        if (folders.isEmpty()) return ParseResult.Failure(PAGE_TYPE, listOf("folders"))
        val selectedFolder = folders.firstOrNull { it.isSelected }?.index
        val order = parseOrder(doc)
        if (ParserSupport.isEmptyListPage(doc.text())) {
            return ParseResult.Success(FavoritesPage(folders = folders, selectedFolder = selectedFolder, order = order))
        }
        return when (val list = GalleryListParser.parse(html)) {
            is ParseResult.Success -> ParseResult.Success(
                FavoritesPage(
                    folders = folders,
                    selectedFolder = selectedFolder,
                    order = order,
                    galleries = list.value.galleries,
                    pagination = list.value.pagination,
                    resultCount = list.value.resultCount,
                ),
            )
            ParseResult.Empty -> ParseResult.Success(
                FavoritesPage(folders = folders, selectedFolder = selectedFolder, order = order),
            )
            is ParseResult.Restricted -> list
            is ParseResult.Failure -> ParseResult.Failure(PAGE_TYPE, list.missingFields, list.detail)
        }
    }

    private fun parseFolders(doc: Document): List<FavoriteFolder> {
        return doc.select(".fp").mapNotNull { fp ->
            val onclick = fp.attr("onclick")
            val index = FAVCAT_PARAM.find(onclick)?.groupValues?.get(1)?.toIntOrNull() ?: return@mapNotNull null
            val children = fp.children()
            val count = ParserSupport.parseCount(children.getOrNull(0)?.text()) ?: 0
            val name = children.lastOrNull()?.text()?.trim().orEmpty()
            val url = FAVCAT_URL.find(onclick)?.groupValues?.get(1)
            FavoriteFolder(
                index = index,
                name = name,
                count = count,
                isSelected = fp.hasClass("fps"),
                url = url,
            )
        }.distinctBy { it.index }.sortedBy { it.index }
    }

    private fun parseOrder(doc: Document): FavoriteOrder? {
        val select = doc.select(".searchnav select").firstOrNull { it.attr("onchange").contains("inline_set=fs_") }
            ?: return null
        val selected = select.selectFirst("option[selected]") ?: select.selectFirst("option")
        return FavoriteOrder.fromParam(selected?.attr("value"))
    }
}
