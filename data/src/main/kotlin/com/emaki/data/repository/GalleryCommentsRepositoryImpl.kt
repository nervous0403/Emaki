package com.emaki.data.repository

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.parser.CommentSubmitParser
import com.emaki.core.parser.CommentVoteParser
import com.emaki.core.parser.EditableCommentParser
import com.emaki.core.parser.GalleryCommentsParser
import com.emaki.core.parser.ParseResult
import com.emaki.data.mapper.toDomain
import com.emaki.data.remote.SiteContentSource
import com.emaki.data.remote.loadApiCredentials
import com.emaki.data.remote.toAppError
import com.emaki.domain.gallery.GalleryCommentVote
import com.emaki.domain.gallery.GalleryCommentsPage
import com.emaki.domain.gallery.GalleryCommentsRepository
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class GalleryCommentsRepositoryImpl(
    private val source: SiteContentSource,
) : GalleryCommentsRepository {
    override suspend fun loadComments(gid: Long, token: String): AppResult<GalleryCommentsPage> {
        val cleanToken = token.trim()
        if (gid <= 0 || cleanToken.isEmpty()) {
            return AppResult.Failure(AppError.Parse(PAGE_TYPE, listOf("token")))
        }
        val html = when (
            val content = source.getText(source.urlBuilder.galleryDetail(gid, cleanToken, allComments = true))
        ) {
            is AppResult.Failure -> return content
            is AppResult.Success -> content.value
        }
        return parseCommentsHtml(html)
    }

    override suspend fun submitComment(
        gid: Long,
        token: String,
        text: String,
        editCommentId: Long?,
    ): AppResult<GalleryCommentsPage> {
        val cleanToken = token.trim()
        if (gid <= 0 || cleanToken.isEmpty()) {
            return AppResult.Failure(AppError.Parse(PAGE_TYPE, listOf("token")))
        }
        val body = text.trim()
        if (body.isEmpty()) {
            return AppResult.Failure(AppError.Parse(PAGE_TYPE, listOf("comment")))
        }
        if (body.length > MAX_COMMENT_LENGTH) {
            return AppResult.Failure(AppError.Parse(PAGE_TYPE, listOf("comment_too_long")))
        }
        if (editCommentId != null && editCommentId <= 0) {
            return AppResult.Failure(AppError.Parse(PAGE_TYPE, listOf("edit_comment")))
        }
        if (!source.isSignedIn()) {
            return AppResult.Failure(AppError.AuthRequired(reason = "comment"))
        }
        val form = if (editCommentId == null) {
            linkedMapOf("commenttext_new" to body)
        } else {
            linkedMapOf(
                "commenttext_edit" to body,
                "edit_comment" to editCommentId.toString(),
            )
        }
        val url = source.urlBuilder.galleryDetail(gid, cleanToken, allComments = true)
        val html = when (val result = source.postFormText(url, form)) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.value
        }
        CommentSubmitParser.parseError(html)?.let { message ->
            return mapCommentFailure(message)
        }
        return parseCommentsHtml(html)
    }

    override suspend fun loadEditableComment(
        gid: Long,
        token: String,
        commentId: Long,
    ): AppResult<String> {
        if (commentId <= 0) {
            return AppResult.Failure(AppError.Parse(EDIT_TYPE, listOf("comment_id")))
        }
        if (!source.isSignedIn()) {
            return AppResult.Failure(AppError.AuthRequired(reason = "edit"))
        }
        val cleanToken = token.trim()
        val credentials = when (
            val loaded = source.loadApiCredentials(gid, cleanToken, pageType = EDIT_TYPE)
        ) {
            is AppResult.Failure -> return loaded
            is AppResult.Success -> loaded.value
        }
        val requestBody = buildJsonObject {
            put("method", "geteditcomment")
            put("apiuid", credentials.uid)
            put("apikey", credentials.key)
            put("gid", gid)
            put("token", cleanToken)
            put("comment_id", commentId)
        }.toString()
        val response = when (val result = source.postJsonText(source.apiUrl, requestBody)) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.value
        }
        return when (val parsed = EditableCommentParser.parse(response)) {
            is ParseResult.Success -> AppResult.Success(parsed.value)
            ParseResult.Empty -> AppResult.Failure(AppError.Parse(EDIT_TYPE, listOf("editable_comment")))
            is ParseResult.Restricted -> AppResult.Failure(parsed.toAppError())
            is ParseResult.Failure -> mapApiFailure(parsed, EDIT_TYPE)
        }
    }

    override suspend fun voteComment(
        gid: Long,
        token: String,
        commentId: Long,
        vote: Int,
    ): AppResult<GalleryCommentVote> {
        if (commentId <= 0 || vote !in setOf(-1, 1)) {
            return AppResult.Failure(AppError.Parse(VOTE_TYPE, listOf("vote")))
        }
        if (!source.isSignedIn()) {
            return AppResult.Failure(AppError.AuthRequired(reason = "vote"))
        }
        val cleanToken = token.trim()
        val credentials = when (
            val loaded = source.loadApiCredentials(gid, cleanToken, pageType = VOTE_TYPE)
        ) {
            is AppResult.Failure -> return loaded
            is AppResult.Success -> loaded.value
        }
        val requestBody = buildJsonObject {
            put("method", "votecomment")
            put("apiuid", credentials.uid)
            put("apikey", credentials.key)
            put("gid", gid)
            put("token", cleanToken)
            put("comment_id", commentId)
            put("comment_vote", vote)
        }.toString()
        val response = when (val result = source.postJsonText(source.apiUrl, requestBody)) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.value
        }
        return when (val parsed = CommentVoteParser.parse(response)) {
            is ParseResult.Success -> AppResult.Success(
                GalleryCommentVote(
                    commentId = parsed.value.commentId,
                    score = parsed.value.score,
                    vote = parsed.value.vote,
                ),
            )
            ParseResult.Empty -> AppResult.Failure(AppError.Parse(VOTE_TYPE, listOf("comment_id")))
            is ParseResult.Restricted -> AppResult.Failure(parsed.toAppError())
            is ParseResult.Failure -> mapApiFailure(parsed, VOTE_TYPE)
        }
    }

    private suspend fun parseCommentsHtml(html: String): AppResult<GalleryCommentsPage> =
        when (val parsed = GalleryCommentsParser.parse(html)) {
            is ParseResult.Success -> AppResult.Success(parsed.value.toDomain())
            ParseResult.Empty -> AppResult.Success(GalleryCommentsPage(comments = emptyList(), hasMore = false))
            is ParseResult.Restricted -> AppResult.Failure(parsed.toAppError())
            is ParseResult.Failure -> AppResult.Failure(parsed.toAppError())
        }

    private fun mapCommentFailure(message: String): AppResult.Failure {
        val lower = message.lowercase()
        val error = when {
            lower.contains("logged in") || lower.contains("log in") ||
                lower.contains("login") || lower.contains("sign in") ->
                AppError.AuthRequired(reason = "comment")
            lower.contains("ban") || lower.contains("block") || lower.contains("forbid") ||
                lower.contains("permission") || lower.contains("not allowed") ->
                AppError.SiteChallenge(reason = COMMENT_FORBIDDEN)
            else -> AppError.Parse(
                pageType = PAGE_TYPE,
                missingFields = listOf("error"),
                detail = message,
            )
        }
        return AppResult.Failure(error)
    }

    private fun mapApiFailure(parsed: ParseResult.Failure, pageType: String): AppResult.Failure {
        val detail = parsed.detail.orEmpty().lowercase()
        val error = when {
            parsed.missingFields.contains("error") &&
                (detail.contains("log") || detail.contains("api") || detail.contains("key")) ->
                AppError.AuthRequired(reason = pageType)
            parsed.missingFields.contains("error") &&
                (detail.contains("ban") || detail.contains("forbid") || detail.contains("permission")) ->
                AppError.SiteChallenge(reason = COMMENT_FORBIDDEN)
            else -> AppError.Parse(
                pageType = pageType,
                missingFields = parsed.missingFields,
                detail = parsed.detail,
            )
        }
        return AppResult.Failure(error)
    }

    companion object {
        const val MAX_COMMENT_LENGTH = 2000
        const val COMMENT_FORBIDDEN = "comment_forbidden"
        private const val PAGE_TYPE = "gallery_comments"
        private const val EDIT_TYPE = "edit_comment"
        private const val VOTE_TYPE = "comment_vote"
    }
}
