package com.emaki.core.testing

import com.emaki.core.common.result.AppResult
import com.emaki.domain.gallery.GalleryCommentVote
import com.emaki.domain.gallery.GalleryCommentsPage
import com.emaki.domain.gallery.GalleryCommentsRepository

class FakeGalleryCommentsRepository(
    var onLoad: suspend (Long, String) -> AppResult<GalleryCommentsPage> = { _, _ ->
        AppResult.Success(GalleryCommentsPage(comments = emptyList()))
    },
    var onSubmit: suspend (Long, String, String, Long?) -> AppResult<GalleryCommentsPage> = { _, _, _, _ ->
        AppResult.Success(GalleryCommentsPage(comments = emptyList()))
    },
    var onEditable: suspend (Long, String, Long) -> AppResult<String> = { _, _, _ ->
        AppResult.Success("")
    },
    var onVote: suspend (Long, String, Long, Int) -> AppResult<GalleryCommentVote> = { _, _, id, _ ->
        AppResult.Success(GalleryCommentVote(commentId = id, score = 0, vote = 0))
    },
) : GalleryCommentsRepository {
    data class SubmitRequest(val gid: Long, val token: String, val text: String, val editCommentId: Long?)

    data class VoteRequest(val gid: Long, val token: String, val commentId: Long, val vote: Int)

    val loadRequests = mutableListOf<Pair<Long, String>>()
    val submitRequests = mutableListOf<SubmitRequest>()
    val editableRequests = mutableListOf<Triple<Long, String, Long>>()
    val voteRequests = mutableListOf<VoteRequest>()

    override suspend fun loadComments(gid: Long, token: String): AppResult<GalleryCommentsPage> {
        loadRequests += gid to token
        return onLoad(gid, token)
    }

    override suspend fun submitComment(
        gid: Long,
        token: String,
        text: String,
        editCommentId: Long?,
    ): AppResult<GalleryCommentsPage> {
        submitRequests += SubmitRequest(gid, token, text, editCommentId)
        return onSubmit(gid, token, text, editCommentId)
    }

    override suspend fun loadEditableComment(
        gid: Long,
        token: String,
        commentId: Long,
    ): AppResult<String> {
        editableRequests += Triple(gid, token, commentId)
        return onEditable(gid, token, commentId)
    }

    override suspend fun voteComment(
        gid: Long,
        token: String,
        commentId: Long,
        vote: Int,
    ): AppResult<GalleryCommentVote> {
        voteRequests += VoteRequest(gid, token, commentId, vote)
        return onVote(gid, token, commentId, vote)
    }
}
