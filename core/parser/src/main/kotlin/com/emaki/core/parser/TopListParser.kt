package com.emaki.core.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Element

object TopListParser {
    private const val OVERVIEW_TYPE = "toplist"
    private const val GALLERY_TYPE = "toplist_gallery"
    private val TL_PARAM = Regex("[?&]tl=(\\d+)")
    private val RANK_PATTERN = Regex("#(\\d+)")

    fun parse(html: String): ParseResult<TopListPage> {
        if (html.isBlank()) return ParseResult.Failure(OVERVIEW_TYPE, listOf("html"))
        ParserSupport.detectRestrictions(html)?.let { return it }
        val doc = try {
            Jsoup.parse(html)
        } catch (e: Exception) {
            return ParseResult.Failure(OVERVIEW_TYPE, listOf("html"), e.message)
        }
        val ido = doc.selectFirst(".ido") ?: return ParseResult.Failure(OVERVIEW_TYPE, listOf("ido"))
        val boards = ido.select("div.tdo").mapNotNull { board -> parseBoard(board) }
        if (boards.isEmpty()) return ParseResult.Failure(OVERVIEW_TYPE, listOf("boards"))
        val title = ido.selectFirst("h1")?.text()?.trim()?.takeIf { it.isNotEmpty() }
        return ParseResult.Success(TopListPage(title = title, boards = boards))
    }

    fun parseRankedGalleries(html: String): ParseResult<TopListGalleryPage> {
        if (html.isBlank()) return ParseResult.Failure(GALLERY_TYPE, listOf("html"))
        ParserSupport.detectRestrictions(html)?.let { return it }
        val doc = try {
            Jsoup.parse(html)
        } catch (e: Exception) {
            return ParseResult.Failure(GALLERY_TYPE, listOf("html"), e.message)
        }
        if (ParserSupport.isEmptyListPage(doc.text())) return ParseResult.Empty
        val container = doc.selectFirst("table.itg") ?: doc.selectFirst("div.itg")
            ?: return ParseResult.Failure(GALLERY_TYPE, listOf("itg"))
        val rows = GalleryListParser.collectItems(container)
        val rankings = rows.mapNotNull { row ->
            val gallery = GalleryListParser.parseSummary(row) ?: return@mapNotNull null
            val rankCell = row.selectFirst("td")?.text().orEmpty()
            val rankMatch = RANK_PATTERN.find(rankCell)
            val rank = rankMatch?.groupValues?.get(1)?.toIntOrNull()
            val score = if (rankMatch != null) {
                ParserSupport.parseLongCount(rankCell.removeRange(rankMatch.range))
            } else {
                null
            }
            TopListRankedGallery(rank = rank, score = score, gallery = gallery)
        }
        if (rankings.isEmpty()) {
            if (rows.none { it.selectFirst("td") != null }) return ParseResult.Empty
            return ParseResult.Failure(GALLERY_TYPE, listOf("galleries"), detail = "No gallery links found")
        }
        val title = doc.selectFirst("h1")?.text()?.trim()?.takeIf { it.isNotEmpty() }
        return ParseResult.Success(
            TopListGalleryPage(
                title = title,
                rankings = rankings,
                pagination = ParserSupport.parsePagination(doc, html),
            ),
        )
    }

    private fun parseBoard(board: Element): TopListBoard? {
        val header = board.selectFirst("p a[href]") ?: return null
        val topListId = TL_PARAM.find(header.attr("href"))?.groupValues?.get(1)?.toIntOrNull() ?: return null
        val entries = board.select("table tr").mapNotNull { row ->
            val rank = row.selectFirst("td.pso")?.text()?.trim()?.removePrefix("#")?.toIntOrNull()
                ?: return@mapNotNull null
            val link = row.selectFirst("div.tun a[href]") ?: return@mapNotNull null
            val url = link.attr("href").trim()
            val gallery = ParserSupport.parseGalleryLink(url)
            TopListEntry(
                rank = rank,
                title = link.text().trim(),
                url = url,
                gid = gallery?.first,
                token = gallery?.second,
            )
        }
        return TopListBoard(
            topListId = topListId,
            title = header.text().trim(),
            category = TopListCategory.fromTopListId(topListId),
            period = TopListPeriod.fromTopListId(topListId),
            entries = entries,
        )
    }
}
