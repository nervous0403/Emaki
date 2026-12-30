package com.emaki.core.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Element

object GalleryCommentsParser {
    private const val PAGE_TYPE = "gallery_comments"

    fun parse(html: String): ParseResult<GalleryCommentsPage> {
        if (html.isBlank()) return ParseResult.Failure(PAGE_TYPE, listOf("html"))
        ParserSupport.detectRestrictions(html)?.let { return it }
        val doc = try {
            Jsoup.parse(html)
        } catch (e: Exception) {
            return ParseResult.Failure(PAGE_TYPE, listOf("html"), e.message)
        }
        val cdiv = doc.getElementById("cdiv")
            ?: return ParseResult.Failure(PAGE_TYPE, listOf("cdiv"))
        val c1Elements = cdiv.select(".c1")
        val comments = c1Elements.mapNotNull { parseComment(it) }
        if (c1Elements.isNotEmpty() && comments.isEmpty()) {
            return ParseResult.Failure(PAGE_TYPE, listOf("comments"), detail = "Comment blocks could not be parsed")
        }
        val header = cdiv.getElementById("chd") ?: doc.getElementById("chd")
        val hasMore = header != null && header.text().contains("click to show all", ignoreCase = true)
        if (comments.isEmpty() && !hasMore) return ParseResult.Empty
        return ParseResult.Success(GalleryCommentsPage(comments = comments, hasMore = hasMore))
    }

    private fun parseComment(element: Element): GalleryCommentDto? {
        val c6 = element.selectFirst(".c6") ?: return null
        val c3 = element.selectFirst(".c3")
        val c4 = element.selectFirst(".c4")
        val id = Regex("c(\\d+)").find(element.previousElementSibling()?.attr("name").orEmpty())
            ?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val c3Text = c3?.text()?.replace('\u00A0', ' ')?.trim().orEmpty()
        val postedAt = parsePostedAt(c3Text)
        val anchorText = c3?.selectFirst("a")?.text()?.trim().orEmpty()
        val byText = c3Text.substringAfter("by:", "").trim()
        val c4Text = c4?.text()?.trim().orEmpty()
        val user = listOf(anchorText, byText, c4Text).firstOrNull { it.isNotEmpty() } ?: ""
        val isUploader = id == 0L || c4Text.contains("Uploader Comment", ignoreCase = true)

        var voteUpAble = false
        var voteUpEd = false
        var voteDownAble = false
        var voteDownEd = false
        var editable = false
        if (c4 != null) {
            for (action in c4.select("a")) {
                when (action.text().trim()) {
                    "Vote+" -> {
                        voteUpAble = true
                        voteUpEd = action.attr("style").trim().isNotEmpty()
                    }
                    "Vote-" -> {
                        voteDownAble = true
                        voteDownEd = action.attr("style").trim().isNotEmpty()
                    }
                    "Edit" -> editable = true
                }
            }
        }

        val score = element.selectFirst(".c5 span")?.text()?.trim()
            ?.replace("+", "")?.toIntOrNull() ?: 0
        val voteState = element.selectFirst(".c7")?.text()?.trim()?.takeIf { it.isNotEmpty() }
        val lastEditedAt = element.selectFirst(".c8")?.let { edited ->
            edited.selectFirst("strong")?.text()?.trim()?.takeIf { it.isNotEmpty() }
                ?: edited.text().replace("Last edited on", "", ignoreCase = true)
                    .trim().trimEnd('.').takeIf { it.isNotEmpty() }
        }
        return GalleryCommentDto(
            id = id,
            user = user,
            postedAt = postedAt.orEmpty(),
            postedAtMillis = ParserSupport.parseCommentTimeMillis(postedAt),
            contentHtml = c6.html().trim(),
            contentText = c6.text().trim(),
            score = score,
            isUploaderComment = isUploader,
            voteUpAble = voteUpAble,
            voteUpEd = voteUpEd,
            voteDownAble = voteDownAble,
            voteDownEd = voteDownEd,
            voteState = voteState,
            editable = editable,
            lastEditedAt = lastEditedAt,
            lastEditedAtMillis = ParserSupport.parseCommentTimeMillis(lastEditedAt),
        )
    }

    private fun parsePostedAt(c3Text: String): String? {
        val start = c3Text.indexOf("Posted on ", ignoreCase = true)
        if (start < 0) return null
        val rest = c3Text.substring(start + "Posted on ".length).trim()
        val byIndex = rest.indexOf(" by:", ignoreCase = true)
        val raw = (if (byIndex >= 0) rest.substring(0, byIndex) else rest).trim().trimEnd('.')
        return raw.takeIf { it.isNotEmpty() }
    }
}
