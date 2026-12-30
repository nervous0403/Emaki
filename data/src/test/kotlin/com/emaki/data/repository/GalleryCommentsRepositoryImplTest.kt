package com.emaki.data.repository

import com.emaki.core.common.result.AppError
import com.emaki.data.FakeClock
import com.emaki.data.enqueueHtml
import com.emaki.data.enqueueHtmlBody
import com.emaki.data.enqueueJson
import com.emaki.data.enqueueJsonBody
import com.emaki.data.failureOrThrow
import com.emaki.data.newSiteContentSource
import com.emaki.data.readFixture
import com.emaki.data.successOrThrow
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = android.app.Application::class, sdk = [36])
@Suppress("DEPRECATION")
class GalleryCommentsRepositoryImplTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var clock: FakeClock
    private lateinit var signedRepository: GalleryCommentsRepositoryImpl
    private lateinit var signedOutRepository: GalleryCommentsRepositoryImpl

    @Before
    fun setUp() {
        clock = FakeClock()
        signedRepository = GalleryCommentsRepositoryImpl(
            newSiteContentSource(server, tempFolder, clock, signedIn = true),
        )
        signedOutRepository = GalleryCommentsRepositoryImpl(
            newSiteContentSource(server, tempFolder, clock, signedIn = false),
        )
    }

    @Test
    fun loadsAllCommentsAndSubmitsNewAndEditedComments() = runBlocking {
        server.enqueueHtml("gallery_detail.html")
        val loaded = signedRepository.loadComments(3101249L, "7fb0ea5a0e").successOrThrow()
        assertEquals(28, loaded.comments.size)
        assertEquals("/g/3101249/7fb0ea5a0e/?hc=1", server.takeRequest().path)

        server.enqueueHtml("gallery_detail.html")
        val posted = signedRepository.submitComment(
            gid = 3101249L,
            token = "7fb0ea5a0e",
            text = "  hello comment  ",
        ).successOrThrow()
        assertEquals(28, posted.comments.size)
        val postRequest = server.takeRequest()
        assertEquals("POST", postRequest.method)
        assertEquals("/g/3101249/7fb0ea5a0e/?hc=1", postRequest.path)
        val postBody = postRequest.body.readUtf8()
        assertTrue(postBody, postBody.contains("commenttext_new=hello+comment"))
        assertTrue(postBody, !postBody.contains("edit_comment"))

        server.enqueueHtml("gallery_detail.html")
        signedRepository.submitComment(
            gid = 3101249L,
            token = "7fb0ea5a0e",
            text = "edited text",
            editCommentId = 5277323L,
        ).successOrThrow()
        val editBody = server.takeRequest().body.readUtf8()
        assertTrue(editBody, editBody.contains("commenttext_edit=edited+text"))
        assertTrue(editBody, editBody.contains("edit_comment=5277323"))
        assertTrue(editBody, !editBody.contains("commenttext_new"))
    }

    @Test
    fun validatesInputsRequiresLoginAndMapsSubmitErrors() = runBlocking {
        val notSigned = signedOutRepository.submitComment(1L, "tok", "hello").failureOrThrow()
        assertTrue(notSigned is AppError.AuthRequired)
        assertTrue(signedOutRepository.loadEditableComment(1L, "tok", 5L).failureOrThrow() is AppError.AuthRequired)
        assertTrue(signedOutRepository.voteComment(1L, "tok", 5L, 1).failureOrThrow() is AppError.AuthRequired)
        assertEquals(0, server.requestCount)

        assertTrue(signedRepository.submitComment(1L, "tok", "   ").failureOrThrow() is AppError.Parse)
        assertTrue(
            signedRepository.submitComment(1L, "tok", "x".repeat(2001)).failureOrThrow() is AppError.Parse,
        )
        assertTrue(
            signedRepository.submitComment(1L, "tok", "ok", editCommentId = 0L).failureOrThrow() is AppError.Parse,
        )
        assertTrue(signedRepository.voteComment(1L, "tok", 5L, 0).failureOrThrow() is AppError.Parse)
        assertTrue(signedRepository.voteComment(1L, "tok", 0L, 1).failureOrThrow() is AppError.Parse)
        assertEquals(0, server.requestCount)

        server.enqueueHtml("comment_submit_error.html")
        val loginError = signedRepository.submitComment(1L, "tok", "hello").failureOrThrow()
        assertTrue(loginError is AppError.AuthRequired)

        server.enqueueHtmlBody(
            "<div id=\"cdiv\"><div id=\"chd\">Comments</div><p>You are banned from commenting</p></div>",
        )
        val banned = signedRepository.submitComment(1L, "tok", "hello").failureOrThrow()
        assertEquals(AppError.SiteChallenge(reason = "comment_forbidden"), banned)

        server.enqueueHtmlBody(
            "<div id=\"cdiv\"><div id=\"chd\">Comments</div><p>Comment is too short</p></div>",
        )
        val rejected = signedRepository.submitComment(1L, "tok", "hello").failureOrThrow()
        assertTrue(rejected is AppError.Parse)
        assertEquals("Comment is too short", (rejected as AppError.Parse).detail)
    }

    @Test
    fun loadsEditableCommentAndVotesThroughApiWithCredentials() = runBlocking {
        server.enqueueHtml("gallery_detail.html")
        server.enqueueJson("editable_comment.json")
        val editable = signedRepository.loadEditableComment(3101249L, "7fb0ea5a0e", 1253922L).successOrThrow()
        assertEquals("hello & world", editable)
        assertEquals("/g/3101249/7fb0ea5a0e/", server.takeRequest().path)
        val editApi = server.takeRequest()
        assertEquals("POST", editApi.method)
        assertEquals("/api.php", editApi.path)
        val editBody = editApi.body.readUtf8()
        assertTrue(editBody, editBody.contains("\"method\":\"geteditcomment\""))
        assertTrue(editBody, editBody.contains("\"apiuid\":4596468"))
        assertTrue(editBody, editBody.contains("\"apikey\":\"71ecdd05c929c7fdcd61\""))
        assertTrue(editBody, editBody.contains("\"comment_id\":1253922"))

        server.enqueueHtml("gallery_detail.html")
        server.enqueueJson("comment_vote.json")
        val vote = signedRepository.voteComment(3101249L, "7fb0ea5a0e", 1253922L, 1).successOrThrow()
        assertEquals(1253922L, vote.commentId)
        assertEquals(-19, vote.score)
        assertEquals(0, vote.vote)
        assertEquals("/g/3101249/7fb0ea5a0e/", server.takeRequest().path)
        val voteBody = server.takeRequest().body.readUtf8()
        assertTrue(voteBody, voteBody.contains("\"method\":\"votecomment\""))
        assertTrue(voteBody, voteBody.contains("\"comment_vote\":1"))
        assertTrue(voteBody, voteBody.contains("\"comment_id\":1253922"))

        server.enqueueHtml("gallery_detail.html")
        server.enqueueJsonBody("""{"error":"Invalid API"}""")
        val authError = signedRepository.loadEditableComment(3101249L, "7fb0ea5a0e", 1253922L).failureOrThrow()
        assertTrue(authError is AppError.AuthRequired)

        server.enqueueHtml("gallery_detail.html")
        server.enqueueJsonBody("not json")
        val voteParse = signedRepository.voteComment(3101249L, "7fb0ea5a0e", 1253922L, -1).failureOrThrow()
        assertTrue(voteParse is AppError.Parse)
        assertEquals("comment_vote", (voteParse as AppError.Parse).pageType)
        assertEquals(readFixture("comment_vote.json").isNotBlank(), true)
    }
}
