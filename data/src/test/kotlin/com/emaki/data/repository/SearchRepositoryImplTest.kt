package com.emaki.data.repository

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.common.result.AppError
import com.emaki.core.database.EmakiDatabase
import com.emaki.core.database.entity.SearchHistoryEntity
import com.emaki.data.FakeClock
import com.emaki.data.enqueueHtml
import com.emaki.data.enqueueHtmlBody
import com.emaki.data.enqueueJson
import com.emaki.data.enqueueStatus
import com.emaki.data.failureOrThrow
import com.emaki.data.inMemoryDatabase
import com.emaki.data.newSiteContentSource
import com.emaki.data.readFixture
import com.emaki.data.remote.SiteContentSource
import com.emaki.data.successOrThrow
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.search.SearchFlag
import com.emaki.domain.search.SearchQuery
import com.emaki.domain.search.SearchResultSort
import com.emaki.domain.search.TagSuggestion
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
class SearchRepositoryImplTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: EmakiDatabase
    private lateinit var clock: FakeClock
    private lateinit var source: SiteContentSource
    private lateinit var repository: SearchRepositoryImpl

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = inMemoryDatabase(app)
        clock = FakeClock()
        source = newSiteContentSource(server, tempFolder, clock)
        repository = SearchRepositoryImpl(
            source = source,
            searchHistoryDao = db.searchHistoryDao(),
            tagDefinitionDao = db.tagDefinitionDao(),
            quickSearchDao = db.quickSearchDao(),
            clock = clock,
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun searchBuildsUrlParsesPageAndRecordsDeduplicatedHistoryWithoutLongTermCache() = runBlocking {
        val query = SearchQuery(
            keyword = "female:mother female:cheating",
            hiddenCategories = setOf(GalleryCategory.ASIAN_PORN),
            page = 1,
            resultSort = SearchResultSort.RATING,
            advanceFlags = setOf(SearchFlag.SNAME, SearchFlag.STAGS),
            minRating = 4,
            pageFrom = 10,
            pageTo = 100,
        )
        server.enqueueHtml("gallery_list_search_new.html")

        val page = repository.search(query).successOrThrow()

        assertEquals(25, page.galleries.size)
        assertEquals("1,000+", page.resultCount)
        assertEquals(2426224L, page.galleries.first().gid)
        assertTrue(page.pagination.hasNext)
        val path = server.takeRequest().path.orEmpty()
        assertTrue(path, path.contains("f_cats=128"))
        assertTrue(path, path.contains("f_search=female%3Amother+female%3Acheating"))
        assertFalse(path, path.contains("sort="))
        assertTrue(path, path.contains("page=1"))
        assertTrue(path, path.contains("advsearch=1"))
        assertTrue(path, path.contains("f_sname=on"))
        assertTrue(path, path.contains("f_stags=on"))
        assertTrue(path, path.contains("f_sr=on"))
        assertTrue(path, path.contains("f_srdd=4"))
        assertTrue(path, path.contains("f_sp=on"))
        assertTrue(path, path.contains("f_spf=10"))
        assertTrue(path, path.contains("f_spt=100"))

        assertEquals(0, db.gallerySummaryDao().count())
        val history = repository.observeSearchHistory(10).first()
        assertEquals(1, history.size)
        assertEquals("female:mother female:cheating", history.single().keyword)
        val savedFilters = requireNotNull(history.single().filters)
        assertEquals(setOf(GalleryCategory.ASIAN_PORN), savedFilters.hiddenCategories)
        assertEquals(SearchResultSort.RATING, savedFilters.resultSort)
        assertEquals(setOf(SearchFlag.SNAME, SearchFlag.STAGS), savedFilters.advanceFlags)
        assertEquals(4, savedFilters.minRating)
        assertEquals(10, savedFilters.pageFrom)
        assertEquals(100, savedFilters.pageTo)
        assertNull(savedFilters.dateJump)
        assertEquals(clock.nowMillis, history.single().searchedAt)

        clock.advanceBy(5_000L)
        server.enqueueHtml("gallery_list_empty.html")
        val secondPage = repository.search(query.copy(page = 2)).successOrThrow()
        assertTrue(secondPage.galleries.isEmpty())
        val updatedHistory = repository.observeSearchHistory(10).first()
        assertEquals(1, updatedHistory.size)
        assertEquals(clock.nowMillis, updatedHistory.single().searchedAt)
    }

    @Test
    fun searchEmptyRestrictedAndFailureMapping() = runBlocking {
        server.enqueueHtml("gallery_list_empty.html")
        val empty = repository.search(SearchQuery(keyword = "nothing")).successOrThrow()
        assertTrue(empty.galleries.isEmpty())
        assertTrue(empty.pagination.isLastPage)

        server.enqueueHtml("restricted_login.html")
        assertEquals(
            AppError.AuthRequired("LOGIN_REQUIRED"),
            repository.search(SearchQuery(keyword = "x")).failureOrThrow(),
        )

        server.enqueueHtml("restricted_captcha.html")
        val captcha = repository.search(SearchQuery(keyword = "x")).failureOrThrow()
        assertEquals(AppError.SiteChallenge("CAPTCHA"), captcha)

        server.enqueueStatus(503)
        val http = repository.search(SearchQuery(keyword = "x")).failureOrThrow()
        assertTrue(http is AppError.Http && (http as AppError.Http).code == 503)
        assertTrue(http.retryable)

        server.enqueueHtmlBody("<html><body>not a gallery list</body></html>")
        val parse = repository.search(SearchQuery(keyword = "x")).failureOrThrow()
        assertTrue(parse is AppError.Parse)
    }

    @Test
    fun suggestionsPostFormCachesTagsAndFallsBackToLocalCache() = runBlocking {
        server.enqueueJson("search_suggestions.json")

        val suggestions = repository.suggestions("gla").successOrThrow()

        assertEquals(
            listOf("female:glasses", "language:chinese", "mosaic censorship"),
            suggestions.map { it.fullTag },
        )
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api.php", request.path)
        assertEquals("method=tagsuggest&text=gla", request.body.readUtf8())
        assertEquals(3, db.tagDefinitionDao().count())

        server.enqueueStatus(500)
        val cached = repository.suggestions("gla").successOrThrow()
        assertEquals(listOf(TagSuggestion("female", "glasses")), cached)

        server.enqueueStatus(503)
        val uncached = repository.suggestions("zzz").failureOrThrow()
        assertTrue(uncached is AppError.Http && (uncached as AppError.Http).code == 503)

        server.enqueueJson("search_suggestions_error.json")
        val parseFailure = repository.suggestions("unmatched").failureOrThrow()
        assertTrue(parseFailure is AppError.Parse)
        assertEquals("search_suggestions", (parseFailure as AppError.Parse).pageType)
        assertEquals(listOf("tags"), parseFailure.missingFields)

        assertTrue(repository.suggestions("   ").successOrThrow().isEmpty())
    }

    @Test
    fun searchHistoryRemoveAndClear() = runBlocking {
        server.enqueueHtml("gallery_list_empty.html")
        repository.search(SearchQuery(keyword = "alpha")).successOrThrow()
        server.enqueueHtml("gallery_list_empty.html")
        repository.search(SearchQuery(keyword = "beta")).successOrThrow()
        assertEquals(2, repository.observeSearchHistory(10).first().size)

        val alphaKey = repository.observeSearchHistory(10).first().first { it.keyword == "alpha" }.queryKey
        repository.removeSearchHistory(alphaKey).successOrThrow()
        assertEquals(listOf("beta"), repository.observeSearchHistory(10).first().map { it.keyword })

        repository.clearSearchHistory().successOrThrow()
        assertTrue(repository.observeSearchHistory(10).first().isEmpty())
    }

    @Test
    fun quickSearchImportReplacesPresetsAndRejectsMalformedJson() = runBlocking {
        val imported = repository.importQuickSearches(readFixture("quick_search_presets.json")).successOrThrow()
        assertEquals(2, imported)
        val presets = repository.observeQuickSearches().first()
        assertEquals(listOf("Chinese Doujinshi", "Tag: artist:foo"), presets.map { it.name })
        assertEquals("language:chinese", presets[0].keyword)
        assertEquals(4, presets[0].minRating)
        assertEquals(10, presets[0].pageFrom)
        assertEquals(50, presets[0].pageTo)
        assertNull(presets[1].minRating)
        assertEquals("artist:foo", presets[1].toSearchQuery().keyword)

        val replaced = repository.importQuickSearches(readFixture("quick_search_backup.json")).successOrThrow()
        assertEquals(1, replaced)
        assertEquals("Wrapped Preset", repository.observeQuickSearches().first().single().name)

        assertEquals(0, repository.importQuickSearches("[]").successOrThrow())
        assertEquals("Wrapped Preset", repository.observeQuickSearches().first().single().name)

        val failure = repository.importQuickSearches("{").failureOrThrow()
        assertTrue(failure is AppError.Parse)
        assertEquals("quick_search", (failure as AppError.Parse).pageType)
    }

    @Test
    fun searchWithDateJumpAppendsJumpParametersToUrl() = runBlocking {
        server.enqueueHtml("gallery_list_empty.html")
        repository.search(
            SearchQuery(keyword = "x", page = 1, dateJump = "seek=2026-12-21"),
        ).successOrThrow()
        val path = server.takeRequest().path.orEmpty()
        assertTrue(path, path.contains("f_search=x"))
        assertTrue(path, path.contains("page=1"))
        assertTrue(path, path.contains("seek=2026-12-21"))
        assertEquals("seek=2026-12-21", repository.observeSearchHistory(10).first().single().filters?.dateJump)
    }

    @Test
    fun searchFiltersBlockedUploadersAndIgnoresMalformedHistoryFilters() = runBlocking {
        val blockedRepository = SearchRepositoryImpl(
            source = source,
            searchHistoryDao = db.searchHistoryDao(),
            tagDefinitionDao = db.tagDefinitionDao(),
            quickSearchDao = db.quickSearchDao(),
            clock = clock,
            blockedUploaders = { setOf("maverih345456") },
        )
        server.enqueueHtml("gallery_list_e_minimal.html")

        val page = blockedRepository.search(SearchQuery(keyword = "x")).successOrThrow()

        assertEquals(23, page.galleries.size)
        assertTrue(page.galleries.none { it.uploader == "maverih345456" })

        db.searchHistoryDao().upsert(
            SearchHistoryEntity(
                queryKey = "broken",
                keyword = "broken",
                filtersJson = "{not-json",
                searchedAt = 1L,
            ),
        )
        val broken = repository.observeSearchHistory(10).first().first { it.queryKey == "broken" }
        assertNull(broken.filters)
    }

    @Test
    fun localResultSortStaysOutOfUrlPersistsInHistoryAndIgnoresLegacySortField() = runBlocking {
        server.enqueueHtml("gallery_list_empty.html")
        repository.search(
            SearchQuery(keyword = "sorted", resultSort = SearchResultSort.PAGES),
        ).successOrThrow()
        val path = server.takeRequest().path.orEmpty()
        assertTrue(path, path.contains("f_search=sorted"))
        assertFalse(path, path.contains("sort="))
        assertEquals(
            SearchResultSort.PAGES,
            repository.observeSearchHistory(10).first().single().filters?.resultSort,
        )

        // Local ordering is not part of the site query key: re-running the same search with another
        // order updates the single history row instead of creating a duplicate chip.
        server.enqueueHtml("gallery_list_empty.html")
        repository.search(
            SearchQuery(keyword = "sorted", resultSort = SearchResultSort.RATING),
        ).successOrThrow()
        val history = repository.observeSearchHistory(10).first()
        assertEquals(1, history.size)
        assertEquals(SearchResultSort.RATING, history.single().filters?.resultSort)

        // rc.x rows stored a site `sort` string that the live site never honored; they still parse.
        db.searchHistoryDao().upsert(
            SearchHistoryEntity(
                queryKey = "legacy-sort",
                keyword = "legacy",
                filtersJson = "{\"sort\":\"recent\"}",
                searchedAt = 1L,
            ),
        )
        val legacy = repository.observeSearchHistory(10).first().first { it.queryKey == "legacy-sort" }
        assertNull(legacy.filters)
    }

    @Test
    fun unblockedUploaderGalleriesReappearOnNextLoadWithoutClearingCaches() = runBlocking {
        var blocked = setOf("maverih345456")
        val dynamicRepository = SearchRepositoryImpl(
            source = source,
            searchHistoryDao = db.searchHistoryDao(),
            tagDefinitionDao = db.tagDefinitionDao(),
            quickSearchDao = db.quickSearchDao(),
            clock = clock,
            blockedUploaders = { blocked },
        )
        server.enqueueHtml("gallery_list_e_minimal.html")
        val filtered = dynamicRepository.search(SearchQuery(keyword = "x")).successOrThrow()
        assertEquals(23, filtered.galleries.size)
        assertTrue(filtered.galleries.none { it.uploader == "maverih345456" })

        blocked = emptySet()
        server.enqueueHtml("gallery_list_e_minimal.html")
        val restored = dynamicRepository.search(SearchQuery(keyword = "x")).successOrThrow()
        assertEquals(25, restored.galleries.size)
        assertTrue(restored.galleries.any { it.uploader == "maverih345456" })
    }
}
