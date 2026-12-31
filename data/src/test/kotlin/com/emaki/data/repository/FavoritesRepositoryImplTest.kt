package com.emaki.data.repository

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.common.result.AppError
import com.emaki.core.database.EmakiDatabase
import com.emaki.core.database.entity.FavoriteFolderEntity
import com.emaki.core.database.entity.FavoriteGalleryEntity
import com.emaki.data.FakeClock
import com.emaki.data.FakeConnectivity
import com.emaki.data.enqueueHtml
import com.emaki.data.enqueueHtmlBody
import com.emaki.data.enqueueStatus
import com.emaki.data.failureOrThrow
import com.emaki.data.inMemoryDatabase
import com.emaki.data.newSiteContentSource
import com.emaki.data.successOrThrow
import com.emaki.domain.library.FavoriteFolderRules
import com.emaki.domain.library.FavoriteOrder
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.gallery.GallerySummary
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
@Config(application = Application::class, sdk = [36])
@Suppress("DEPRECATION")
class FavoritesRepositoryImplTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: EmakiDatabase
    private lateinit var clock: FakeClock
    private lateinit var repository: FavoritesRepositoryImpl

    private fun signedRepository(connectivity: FakeConnectivity = FakeConnectivity(online = true)): FavoritesRepositoryImpl =
        FavoritesRepositoryImpl(
            newSiteContentSource(server, tempFolder, clock, connectivity = connectivity, signedIn = true),
            db.favoriteDao(),
            clock,
        )

    private fun favoritesFoldersPageHtml(
        counts: List<Int>,
        names: List<String> = (0..9).map { "Favorites $it" },
        selectedFolder: Int = 0,
    ): String = buildString {
        append("<html><body><div class=\"ido\"><div class=\"nosel\">")
        counts.forEachIndexed { index, count ->
            append(
                "<div class=\"fp${if (index == selectedFolder) " fps" else ""}\" " +
                    "onclick=\"document.location='https://e-hentai.org/favorites.php?favcat=$index'\">" +
                    "<div>$count</div><div class=\"i\"></div><div>${names[index]}</div></div>",
            )
        }
        append("</div>")
        append(
            "<div class=\"searchnav\"><select " +
                "onchange=\"document.location='https://e-hentai.org/favorites.php?favcat=0&amp;inline_set=fs_'+this.value\">" +
                "<option value=\"p\">Published Time</option>" +
                "<option value=\"f\" selected=\"selected\">Favorited Time</option></select></div>",
        )
        append("<table class=\"itg gltc\"><tr><td colspan=\"4\">No unfiltered results in this page range.</td></tr></table>")
        append("</div></body></html>")
    }

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = inMemoryDatabase(app)
        clock = FakeClock()
        val source = newSiteContentSource(server, tempFolder, clock)
        repository = FavoritesRepositoryImpl(source, db.favoriteDao(), clock)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun refreshFavoritesSyncsFoldersAndMirror() = runBlocking {
        server.enqueueHtml("favorites_list.html")

        val page = repository.refreshFavorites(folderIndex = 0, order = FavoriteOrder.FAVORITED).successOrThrow()

        assertEquals(10, page.folders.size)
        assertEquals(0, page.selectedFolder)
        assertEquals(FavoriteOrder.FAVORITED, page.order)
        assertEquals(50, page.galleries.size)
        assertEquals(2954138L, page.galleries.first().gid)
        assertEquals("d6acae440f", page.galleries.first().token)
        assertTrue(page.pagination.hasNext)
        assertEquals("2301191-1622386290", page.nextCursor)
        assertNull(page.prevCursor)
        assertEquals("/favorites.php?favcat=0&inline_set=fs_f", server.takeRequest().path)

        val folders = repository.observeFolders().first()
        assertEquals(11, folders.size)
        assertEquals("Favorites 0", folders.first().name)
        assertEquals(67, folders.first().count)
        val mirrored = repository.observeFavorites(folderIndex = 0, limit = 50).first()
        assertEquals(50, mirrored.size)
        val first = mirrored.first { it.gid == 2954138L }
        assertEquals("d6acae440f", first.token)
        assertTrue(first.title.startsWith("Baalbuddy"))
        assertEquals(39, first.pageCount)
        assertEquals(4.5, first.rating!!, 0.0001)
        assertTrue(first.tags.contains("language:chinese"))
        assertEquals(50, db.favoriteDao().count())
        assertEquals(10, db.favoriteDao().getFolders().size)
    }

    @Test
    fun refreshFailureKeepsMirrorAndMapsErrors() = runBlocking {
        server.enqueueHtml("favorites_list.html")
        repository.refreshFavorites(folderIndex = 0).successOrThrow()

        server.enqueueStatus(500)
        val http = repository.refreshFavorites(folderIndex = 0).failureOrThrow()
        assertTrue(http is AppError.Http && (http as AppError.Http).code == 500)
        assertTrue(http.retryable)
        assertEquals(11, repository.observeFolders().first().size)
        assertEquals(50, repository.observeFavorites(0, 50).first().size)
        assertEquals(50, db.favoriteDao().count())

        server.enqueueHtml("favorites_login_required.html")
        assertTrue(repository.refreshFavorites(folderIndex = 0).failureOrThrow() is AppError.AuthRequired)
        assertEquals(50, db.favoriteDao().count())

        server.enqueueHtmlBody("<html><body>not favorites</body></html>")
        val parse = repository.refreshFavorites(folderIndex = 0).failureOrThrow()
        assertTrue(parse is AppError.Parse)
        assertEquals("favorites", (parse as AppError.Parse).pageType)
        assertEquals(50, db.favoriteDao().count())
    }

    @Test
    fun firstPageRefreshReplacesFolderMirrorWhenRemoteBecomesEmpty() = runBlocking {
        server.enqueueHtml("favorites_list.html")
        repository.refreshFavorites(folderIndex = 0).successOrThrow()
        assertEquals(50, repository.observeFavorites(0, 100).first().size)

        server.enqueueHtml("favorites_empty.html")
        val emptyPage = repository.refreshFavorites(folderIndex = 0).successOrThrow()

        assertTrue(emptyPage.galleries.isEmpty())
        assertFalse(emptyPage.pagination.hasNext)
        assertTrue(repository.observeFavorites(0, 100).first().isEmpty())
        assertEquals(0, db.favoriteDao().count())
        assertEquals(10, db.favoriteDao().getFolders().size)
    }

    @Test
    fun cursorPageAppendsWithoutClearingExistingMirror() = runBlocking {
        db.favoriteDao().upsertFolders(
            listOf(FavoriteFolderEntity(folderIndex = 0, name = "Favorites 0", galleryCount = 1, updatedAt = 1L)),
        )
        db.favoriteDao().upsertGallery(
            FavoriteGalleryEntity(
                gid = 999L,
                token = "extra",
                folderIndex = 0,
                title = "Existing favorite",
                syncedAt = 1L,
            ),
        )
        server.enqueueHtml("favorites_list.html")

        val page = repository.refreshFavorites(
            folderIndex = 0,
            nextCursor = "2301191-1622386290",
        ).successOrThrow()

        assertEquals(50, page.galleries.size)
        val path = server.takeRequest().path.orEmpty()
        assertTrue(path, path.contains("favcat=0"))
        assertTrue(path, path.contains("next=2301191-1622386290"))
        assertEquals(51, db.favoriteDao().count())
        assertTrue(repository.observeFavorites(0, 100).first().any { it.gid == 999L })
    }

    @Test
    fun addFavoritePostsFormAndChecksSessionAndInputs() = runBlocking {
        val signedRepo = FavoritesRepositoryImpl(
            newSiteContentSource(server, tempFolder, clock, signedIn = true),
            db.favoriteDao(),
            clock,
        )
        server.enqueueHtmlBody("<html>ok</html>")

        signedRepo.addFavorite(
            gid = 3101249L,
            token = "7fb0ea5a0e",
            folderIndex = 3,
            note = "  read later  ",
        ).successOrThrow()

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/gallerypopups.php?gid=3101249&t=7fb0ea5a0e&act=addfav", request.path)
        val body = request.body.readUtf8()
        assertTrue(body, body.contains("favcat=3"))
        assertTrue(body, body.contains("favnote=read+later"))
        assertTrue(body, body.contains("submit=Apply+Changes"))
        assertTrue(body, body.contains("update=1"))

        val notSigned = repository.addFavorite(1L, "tok", 0).failureOrThrow()
        assertTrue(notSigned is AppError.AuthRequired)
        assertEquals(1, server.requestCount)

        server.enqueueHtmlBody("<html><body>You are not logged in</body></html>")
        val expired = signedRepo.addFavorite(1L, "tok", 0).failureOrThrow()
        assertTrue(expired is AppError.AuthRequired)

        val invalidFolder = signedRepo.addFavorite(1L, "tok", 10).failureOrThrow()
        assertTrue(invalidFolder is AppError.Parse)
        val blankToken = signedRepo.addFavorite(1L, " ", 0).failureOrThrow()
        assertTrue(blankToken is AppError.Parse)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun addFavoriteMovesExistingMirrorRowAndAdjustsCounts() = runBlocking {
        val repo = signedRepository()
        server.enqueueHtml("favorites_list.html")
        repo.refreshFavorites(folderIndex = 0).successOrThrow()
        server.takeRequest()

        server.enqueueHtmlBody("<html>ok</html>")
        repo.addFavorite(2954138L, "d6acae440f", folderIndex = 4).successOrThrow()
        server.takeRequest()

        assertEquals(4, db.favoriteDao().getByGidAndToken(2954138L, "d6acae440f")?.folderIndex)
        val folders = repo.observeFolders().first().associateBy { it.index }
        assertEquals(66, folders.getValue(0).count)
        assertEquals(1, folders.getValue(4).count)
        assertEquals(50, db.favoriteDao().count())
    }

    @Test
    fun addFavoriteInsertsMissingMirrorRowWhenSummaryProvided() = runBlocking {
        val repo = signedRepository()
        server.enqueueHtml("favorites_list.html")
        repo.refreshFavorites(folderIndex = 0).successOrThrow()
        server.takeRequest()
        val beforeCount = repo.observeFolders().first().first { it.index == 0 }.count

        server.enqueueHtmlBody("<html>ok</html>")
        val summary = GallerySummary(
            gid = 424242L,
            token = "tok-424242",
            title = "新收藏的画廊",
            category = GalleryCategory.MANGA,
            uploader = "@aoi",
            thumbUrl = "https://example.invalid/thumb.jpg",
            pageCount = 24,
            rating = 4.6,
            tags = listOf("language:chinese"),
        )
        repo.addFavorite(424242L, "tok-424242", folderIndex = 0, summary = summary).successOrThrow()
        server.takeRequest()

        val stored = db.favoriteDao().getByGidAndToken(424242L, "tok-424242")
        assertEquals("新收藏的画廊", stored?.title)
        assertEquals(0, stored?.folderIndex)
        assertEquals(beforeCount + 1, repo.observeFolders().first().first { it.index == 0 }.count)
        val mirrored = repo.observeFavorites(folderIndex = 0, limit = 60).first()
        val inserted = mirrored.first { it.gid == 424242L }
        assertEquals("新收藏的画廊", inserted.title)
        assertEquals("@aoi", inserted.uploader)
        assertEquals(24, inserted.pageCount)
    }

    @Test
    fun dateJumpAndKeywordSearchStayTransient() = runBlocking {
        server.enqueueHtml("favorites_list.html")
        repository.refreshFavorites(folderIndex = 0, order = FavoriteOrder.FAVORITED).successOrThrow()
        server.takeRequest()

        server.enqueueHtml("favorites_empty.html")
        val search = repository.refreshFavorites(
            folderIndex = 0,
            order = FavoriteOrder.PUBLISHED,
            keyword = "halo",
            dateJump = "seek=2024-01-02",
        ).successOrThrow()
        assertEquals(
            "/favorites.php?favcat=0&f_search=halo&inline_set=fs_p&seek=2024-01-02",
            server.takeRequest().path,
        )
        assertTrue(search.galleries.isEmpty())
        assertEquals(50, db.favoriteDao().count())
        assertEquals(67, repository.observeFolders().first().first { it.index == 0 }.count)

        server.enqueueHtml("favorites_list.html")
        val jumped = repository.refreshFavorites(
            folderIndex = 0,
            order = FavoriteOrder.FAVORITED,
            dateJump = "jump=1d",
        ).successOrThrow()
        assertEquals("/favorites.php?favcat=0&inline_set=fs_f&jump=1d", server.takeRequest().path)
        assertEquals(50, jumped.galleries.size)
        assertTrue(jumped.pagination.hasNext)
        assertEquals(clock.nowMillis, repository.observeFolders().first().first { it.index == 0 }.updatedAt)
    }

    @Test
    fun refreshFavoritesSwitchesFolderWithoutLosingOtherFolderMirror() = runBlocking {
        server.enqueueHtml("favorites_list.html")
        repository.refreshFavorites(folderIndex = 0).successOrThrow()
        assertEquals("/favorites.php?favcat=0&inline_set=fs_f", server.takeRequest().path)

        server.enqueueHtmlBody(favoritesFoldersPageHtml(listOf(67, 0, 0, 0, 0, 0, 0, 0, 0, 2), selectedFolder = 1))
        val page = repository.refreshFavorites(folderIndex = 1).successOrThrow()
        assertEquals("/favorites.php?favcat=1&inline_set=fs_f", server.takeRequest().path)
        assertEquals(1, page.selectedFolder)
        assertTrue(page.galleries.isEmpty())

        val folders = repository.observeFolders().first().associateBy { it.index }
        assertEquals(67, folders.getValue(0).count)
        assertEquals(0, folders.getValue(1).count)
        assertEquals(50, db.favoriteDao().count())
        assertEquals(50, repository.observeFavorites(0, 100).first().size)
        assertTrue(repository.observeFavorites(1, 100).first().isEmpty())
    }

    @Test
    fun modifyFavoritesDeletesSelectedAndSyncsFolderCounts() = runBlocking {
        val repo = signedRepository()
        server.enqueueHtml("favorites_list.html")
        repo.refreshFavorites(folderIndex = 0).successOrThrow()
        server.takeRequest()

        server.enqueueHtmlBody(favoritesFoldersPageHtml(listOf(65, 9, 0, 0, 0, 0, 0, 0, 0, 2)))
        repo.modifyFavorites(
            folderIndex = 0,
            gids = listOf(2954138L, 2735339L),
            targetFolder = null,
        ).successOrThrow()

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/favorites.php?favcat=0", request.path)
        val body = request.body.readUtf8()
        assertTrue(body, body.contains("ddact=delete"))
        assertTrue(body, body.contains("modifygids%5B%5D=2954138"))
        assertTrue(body, body.contains("modifygids%5B%5D=2735339"))
        assertTrue(body, body.contains("apply=Apply"))

        val folders = repo.observeFolders().first().associateBy { it.index }
        assertEquals(65, folders.getValue(0).count)
        assertEquals(9, folders.getValue(1).count)
        assertEquals(2, folders.getValue(9).count)
        assertEquals(clock.nowMillis, folders.getValue(0).updatedAt)
        assertEquals(48, db.favoriteDao().count())
        assertNull(db.favoriteDao().getByGidAndToken(2954138L, "d6acae440f"))
        assertEquals(48, repo.observeFavorites(0, 100).first().size)

        val beforeUnsigned = server.requestCount
        assertTrue(repository.modifyFavorites(0, listOf(1L), null).failureOrThrow() is AppError.AuthRequired)
        assertTrue(repo.modifyFavorites(0, emptyList(), null).failureOrThrow() is AppError.Parse)
        assertTrue(repo.modifyFavorites(0, listOf(1L), 10).failureOrThrow() is AppError.Parse)
        assertEquals(beforeUnsigned, server.requestCount)

        server.enqueueHtml("favorites_login_required.html")
        assertTrue(repo.modifyFavorites(0, listOf(1L), null).failureOrThrow() is AppError.AuthRequired)
        assertEquals(48, db.favoriteDao().count())

        val offline = signedRepository(FakeConnectivity(online = false))
        val beforeOffline = server.requestCount
        assertTrue(offline.modifyFavorites(0, listOf(1L), null).failureOrThrow() is AppError.Offline)
        assertEquals(beforeOffline, server.requestCount)
        assertEquals(48, db.favoriteDao().count())
    }

    @Test
    fun modifyFavoritesMovesSelectedToTargetFolderAndUpdatesMirror() = runBlocking {
        val repo = signedRepository()
        server.enqueueHtml("favorites_list.html")
        repo.refreshFavorites(folderIndex = 0).successOrThrow()
        server.takeRequest()

        server.enqueueHtmlBody(favoritesFoldersPageHtml(listOf(65, 9, 0, 0, 0, 2, 0, 0, 0, 2)))
        repo.modifyFavorites(
            folderIndex = 0,
            gids = listOf(2954138L, 2735339L),
            targetFolder = 5,
        ).successOrThrow()

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/favorites.php?favcat=0", request.path)
        val body = request.body.readUtf8()
        assertTrue(body, body.contains("ddact=fav5"))
        assertFalse(body, body.contains("ddact=delete"))
        assertTrue(body, body.contains("modifygids%5B%5D=2954138"))
        assertTrue(body, body.contains("modifygids%5B%5D=2735339"))

        val moved = db.favoriteDao().getByGidAndToken(2954138L, "d6acae440f")
        assertEquals(5, moved?.folderIndex)
        assertEquals(clock.nowMillis, moved?.syncedAt)
        assertEquals(50, db.favoriteDao().count())
        val folders = repo.observeFolders().first().associateBy { it.index }
        assertEquals(65, folders.getValue(0).count)
        assertEquals(2, folders.getValue(5).count)
        assertEquals(2, repo.observeFavorites(5, 100).first().size)
        assertEquals(48, repo.observeFavorites(0, 100).first().size)
    }

    @Test
    fun modifyFavoritesFallsBackToLocalCountsWhenResponseIsNotFavoritesPage() = runBlocking {
        val repo = signedRepository()
        server.enqueueHtml("favorites_list.html")
        repo.refreshFavorites(folderIndex = 0).successOrThrow()
        server.takeRequest()

        server.enqueueHtmlBody("<html><body>ok</body></html>")
        repo.modifyFavorites(
            folderIndex = 0,
            gids = listOf(2954138L, 2735339L),
            targetFolder = null,
        ).successOrThrow()
        server.takeRequest()

        val folders = repo.observeFolders().first().associateBy { it.index }
        assertEquals(65, folders.getValue(0).count)
        assertEquals(9, folders.getValue(1).count)
        assertEquals(2, folders.getValue(9).count)
        assertEquals(48, db.favoriteDao().count())
    }

    @Test
    fun removeFavoritePostsFavdelAndUpdatesMirror() = runBlocking {
        val repo = signedRepository()
        server.enqueueHtml("favorites_list.html")
        repo.refreshFavorites(folderIndex = 0).successOrThrow()
        server.takeRequest()

        server.enqueueHtmlBody("<html>ok</html>")
        repo.removeFavorite(2954138L, "d6acae440f").successOrThrow()
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/gallerypopups.php?gid=2954138&t=d6acae440f&act=addfav", request.path)
        val body = request.body.readUtf8()
        assertTrue(body, body.contains("favcat=favdel"))
        assertTrue(body, body.contains("favnote="))
        assertTrue(body, body.contains("submit=Apply+Changes"))
        assertTrue(body, body.contains("update=1"))
        assertNull(db.favoriteDao().getByGidAndToken(2954138L, "d6acae440f"))
        assertEquals(49, db.favoriteDao().count())
        assertEquals(66, repo.observeFolders().first().first { it.index == 0 }.count)

        server.enqueueHtmlBody("<html><body>You are not logged in</body></html>")
        assertTrue(repo.removeFavorite(1L, "tok").failureOrThrow() is AppError.AuthRequired)
        assertEquals(49, db.favoriteDao().count())
        assertTrue(repository.removeFavorite(2954138L, " ").failureOrThrow() is AppError.Parse)
    }

    @Test
    fun renameFolderSubmitsFullUConfigFormAndUpdatesMirrorNames() = runBlocking {
        val repo = signedRepository()
        server.enqueueHtml("favorites_list.html")
        repo.refreshFavorites(folderIndex = 0).successOrThrow()
        server.takeRequest()

        server.enqueueHtml("uconfig_page.html")
        server.enqueueHtml("uconfig_page.html")
        repo.renameFolder(3, "  待读  ").successOrThrow()

        val getRequest = server.takeRequest()
        assertEquals("GET", getRequest.method)
        assertEquals("/uconfig.php", getRequest.path)
        val postRequest = server.takeRequest()
        assertEquals("POST", postRequest.method)
        assertEquals("/uconfig.php", postRequest.path)
        val body = postRequest.body.readUtf8()
        assertEquals(1, Regex("(^|&)favorite_3=").findAll(body).count())
        assertTrue(body, body.contains("favorite_3=%E5%BE%85%E8%AF%BB"))
        assertTrue(body, body.contains("favorite_0=Favorites+0"))
        assertTrue(body, body.contains("favorite_9=Favorites+9"))
        assertTrue(body, body.contains("uh=0"))
        assertTrue(body, body.contains("xn_0=on"))
        assertTrue(body, body.endsWith("apply=Apply"))
        assertFalse(body, body.contains("profile_action"))
        assertFalse(body, body.contains("xl_1024"))

        val folders = repo.observeFolders().first().associateBy { it.index }
        assertEquals("待读", folders.getValue(3).name)
        assertEquals(0, folders.getValue(3).count)
        assertEquals(clock.nowMillis, folders.getValue(3).updatedAt)
        assertEquals("Favorites 0", folders.getValue(0).name)
        assertEquals(67, folders.getValue(0).count)
        assertEquals(9, folders.getValue(1).count)
        assertEquals(2, folders.getValue(9).count)
    }

    @Test
    fun renameFolderOnFreshMirrorCreatesFolderSlotsAndValidatesInput() = runBlocking {
        val repo = signedRepository()
        server.enqueueHtml("uconfig_page.html")
        server.enqueueHtml("uconfig_page.html")
        repo.renameFolder(1, "画集").successOrThrow()
        server.takeRequest()
        server.takeRequest()

        val folders = repo.observeFolders().first()
        assertEquals(11, folders.size)
        assertEquals("画集", folders.first { it.index == 1 }.name)
        assertEquals(0, folders.first { it.index == 1 }.count)
        assertEquals("Favorites 0", folders.first { it.index == 0 }.name)

        val empty = repo.renameFolder(1, "   ").failureOrThrow()
        assertTrue(empty is AppError.Parse)
        val emptyParse = empty as AppError.Parse
        assertEquals("favorite_folder", emptyParse.pageType)
        assertEquals(listOf("name"), emptyParse.missingFields)
        val tooLong = repo.renameFolder(1, "a".repeat(21)).failureOrThrow()
        assertTrue(tooLong is AppError.Parse)
        val badIndex = repo.renameFolder(10, "x").failureOrThrow() as AppError.Parse
        assertEquals(listOf("folder"), badIndex.missingFields)
        assertTrue(repository.renameFolder(1, "x").failureOrThrow() is AppError.AuthRequired)
        assertEquals(2, server.requestCount)

        server.enqueueHtml("restricted_login.html")
        assertTrue(repo.renameFolder(1, "x").failureOrThrow() is AppError.AuthRequired)

        val offline = signedRepository(FakeConnectivity(online = false))
        val beforeOffline = server.requestCount
        assertTrue(offline.renameFolder(1, "x").failureOrThrow() is AppError.Offline)
        assertEquals(beforeOffline, server.requestCount)
    }

    @Test
    fun localFavoriteFoldersSeedDefaultCreateAddMoveRenameAndRemoveWithoutNetwork() = runBlocking {
        val folders = repository.observeFolders().first()
        val defaultLocal = folders.single { it.isLocal }
        assertEquals(FavoriteFolderRules.localKey(1L), defaultLocal.index)
        assertEquals(FavoriteFolderRules.DEFAULT_LOCAL_NAME, defaultLocal.name)
        assertEquals(0, defaultLocal.count)
        assertTrue(defaultLocal.isLocal)

        val created = repository.createLocalFolder("  本地画集  ").successOrThrow()
        assertTrue(created.isLocal)
        assertEquals(FavoriteFolderRules.localKey(2L), created.index)
        assertEquals("本地画集", created.name)
        assertTrue(repository.createLocalFolder("本地收藏夹").failureOrThrow() is AppError.Parse)
        assertTrue(repository.createLocalFolder("   ").failureOrThrow() is AppError.Parse)

        val summary = GallerySummary(
            gid = 10L,
            token = "tok10",
            title = "本地作品",
            category = GalleryCategory.MANGA,
            uploader = "@local",
            pageCount = 12,
            rating = 4.2,
            tags = listOf("language:chinese"),
        )
        repository.addLocalFavorite(10L, "tok10", created.index, summary).successOrThrow()
        repository.addLocalFavorite(
            11L,
            "tok11",
            defaultLocal.index,
            summary.copy(gid = 11L, token = "tok11", title = "默认本地"),
        ).successOrThrow()

        val localFolders = repository.observeFolders().first().filter { it.isLocal }
        assertEquals(2, localFolders.size)
        assertEquals(1, localFolders.first { it.index == created.index }.count)
        assertEquals(1, localFolders.first { it.index == defaultLocal.index }.count)
        assertEquals(listOf(10L), repository.observeFavorites(created.index, 50).first().map { it.gid })
        assertEquals("本地画集", repository.observeLocalFavorite(10L).first())
        assertEquals(FavoriteFolderRules.DEFAULT_LOCAL_NAME, repository.observeLocalFavorite(11L).first())
        assertNull(repository.observeLocalFavorite(99L).first())

        repository.modifyLocalFavorites(listOf(10L), defaultLocal.index).successOrThrow()
        assertEquals(FavoriteFolderRules.DEFAULT_LOCAL_NAME, repository.observeLocalFavorite(10L).first())
        assertTrue(repository.observeFavorites(created.index, 50).first().isEmpty())
        assertEquals(
            setOf(10L, 11L),
            repository.observeFavorites(defaultLocal.index, 50).first().map { it.gid }.toSet(),
        )

        repository.renameFolder(created.index, "改名本地").successOrThrow()
        val renamed = repository.observeFolders().first().first { it.index == created.index }
        assertEquals("改名本地", renamed.name)
        assertTrue(repository.renameFolder(created.index, "   ").failureOrThrow() is AppError.Parse)
        assertTrue(repository.renameFolder(created.index, "本地收藏夹").failureOrThrow() is AppError.Parse)

        repository.modifyLocalFavorites(listOf(10L), null).successOrThrow()
        assertEquals(setOf(11L), repository.observeFavorites(defaultLocal.index, 50).first().map { it.gid }.toSet())
        repository.removeLocalFavorite(11L).successOrThrow()
        assertTrue(repository.observeFavorites(defaultLocal.index, 50).first().isEmpty())
        assertEquals(0, server.requestCount)
    }
}
