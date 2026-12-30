package com.emaki.core.parser

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jsoup.Jsoup

data class CommentVoteResult(
    val commentId: Long,
    val score: Int,
    val vote: Int,
)

/** Parses `api.php method=votecomment` JSON: `{"comment_id":..,"comment_score":..,"comment_vote":..}`. */
object CommentVoteParser {
    private const val PAGE_TYPE = "comment_vote"

    fun parse(json: String): ParseResult<CommentVoteResult> {
        if (json.isBlank()) return ParseResult.Failure(PAGE_TYPE, listOf("json"))
        val root = try {
            Json.parseToJsonElement(json)
        } catch (e: Exception) {
            return ParseResult.Failure(PAGE_TYPE, listOf("json"), e.message)
        }
        val obj = root as? JsonObject ?: return ParseResult.Failure(PAGE_TYPE, listOf("json"))
        val error = obj.string("error")?.takeIf { it.isNotBlank() }
        if (error != null) return ParseResult.Failure(PAGE_TYPE, listOf("error"), error)
        val id = obj.long("comment_id") ?: return ParseResult.Failure(PAGE_TYPE, listOf("comment_id"))
        val score = obj.int("comment_score") ?: return ParseResult.Failure(PAGE_TYPE, listOf("comment_score"))
        val vote = obj.int("comment_vote") ?: 0
        return ParseResult.Success(CommentVoteResult(commentId = id, score = score, vote = vote))
    }
}

/** Parses `api.php method=geteditcomment` JSON and extracts the editable comment textarea text. */
object EditableCommentParser {
    private const val PAGE_TYPE = "edit_comment"

    fun parse(json: String): ParseResult<String> {
        if (json.isBlank()) return ParseResult.Failure(PAGE_TYPE, listOf("json"))
        val root = try {
            Json.parseToJsonElement(json)
        } catch (e: Exception) {
            return ParseResult.Failure(PAGE_TYPE, listOf("json"), e.message)
        }
        val obj = root as? JsonObject ?: return ParseResult.Failure(PAGE_TYPE, listOf("json"))
        val error = obj.string("error")?.takeIf { it.isNotBlank() }
        if (error != null) return ParseResult.Failure(PAGE_TYPE, listOf("error"), error)
        val html = obj.string("editable_comment")
            ?: return ParseResult.Failure(PAGE_TYPE, listOf("editable_comment"))
        val textarea = try {
            Jsoup.parseBodyFragment(html).selectFirst("textarea[name=commenttext_edit]")
        } catch (e: Exception) {
            return ParseResult.Failure(PAGE_TYPE, listOf("editable_comment"), e.message)
        } ?: return ParseResult.Failure(PAGE_TYPE, listOf("commenttext_edit"))
        return ParseResult.Success(textarea.wholeText())
    }
}

/** Detects the server-side error paragraph rendered next to `#chd` on comment submit responses. */
object CommentSubmitParser {
    fun parseError(html: String): String? {
        if (html.isBlank()) return null
        val doc = try {
            Jsoup.parse(html)
        } catch (_: Exception) {
            return null
        }
        val header = doc.getElementById("chd") ?: return null
        val next = header.nextElementSibling()
        if (next != null && next.tagName().equals("p", ignoreCase = true)) {
            return next.text().trim().takeIf { it.isNotEmpty() }
        }
        val restricted = ParserSupport.detectRestrictions(html)
        return (restricted as? ParseResult.Restricted)?.let { "restricted:${it.reason.name}" }
    }
}
