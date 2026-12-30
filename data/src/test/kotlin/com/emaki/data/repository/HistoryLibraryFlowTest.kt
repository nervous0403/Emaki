package com.emaki.data.repository

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.database.EmakiDatabase
import com.emaki.data.FakeClock
import com.emaki.data.inMemoryDatabase
import com.emaki.data.successOrThrow
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.library.Bookmark
import com.emaki.domain.library.HistoryGroupKind
import com.emaki.domain.library.HistoryGrouping
import com.emaki.domain.library.ReadingProgress
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Verifies the Room-backed history/bookmark flows consumed by the Library tabs. */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
class HistoryLibraryFlowTest {
    private lateinit var db: EmakiDatabase
    private lateinit var clock: FakeClock
    private val shanghai = ZoneId.of("Asia/Shanghai")

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = inMemoryDatabase(app)
        clock = FakeClock()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun recordedProgressMatchesHistorySnapshotAndGroupsAcrossLocalMidnight() = runBlocking {
        val repository = HistoryRepositoryImpl(db.historyDao(), clock)
        clock.nowMillis = Instant.parse("2026-12-23T15:00:00Z").toEpochMilli() // 12-23 23:00 Shanghai
        repository.recordProgress(
            ReadingProgress(
                gid = 101L,
                token = "tok101",
                title = "昨日作品",
                category = GalleryCategory.MANGA,
                uploader = "@artist",
                readPage = 12,
                totalPages = 24,
            ),
        ).successOrThrow()
        clock.nowMillis = Instant.parse("2026-12-23T16:30:00Z").toEpochMilli() // 12-24 00:30 Shanghai
        repository.recordProgress(
            ReadingProgress(
                gid = 102L,
                token = "tok102",
                title = "今日作品",
                category = GalleryCategory.DOUJINSHI,
                uploader = "@artist2",
                readPage = 18,
                totalPages = 18,
            ),
        ).successOrThrow()

        val observed = repository.observeAll().first()
        assertEquals(listOf(102L, 101L), observed.map { it.gid })
        val progressEntry = observed.last()
        assertEquals(12, progressEntry.readPage)
        assertEquals(24, progressEntry.totalPages)
        assertEquals(0.5f, progressEntry.progressFraction, 0f)

        val groups = HistoryGrouping.group(observed, clock.nowMillis, shanghai)
        assertEquals(listOf(HistoryGroupKind.TODAY, HistoryGroupKind.YESTERDAY), groups.map { it.kind })
        assertEquals(listOf(102L), groups[0].entries.map { it.gid })
        assertTrue(groups[0].entries.single().isCompleted)
        assertEquals(listOf(101L), groups[1].entries.map { it.gid })

        repository.clear().successOrThrow()
        assertTrue(repository.observeAll().first().isEmpty())
        assertEquals(0, db.historyDao().count())
    }

    @Test
    fun bookmarkClearDoesNotAffectHistoryOrFavoritesMirror() = runBlocking {
        val historyRepository = HistoryRepositoryImpl(db.historyDao(), clock)
        val bookmarksRepository = BookmarksRepositoryImpl(db.bookmarkDao())
        historyRepository.recordProgress(
            ReadingProgress(gid = 201L, title = "历史记录", readPage = 5, totalPages = 10),
        ).successOrThrow()
        bookmarksRepository.save(
            Bookmark(
                gid = 201L,
                token = "tok201",
                title = "书签记录",
                category = GalleryCategory.MANGA,
                createdAt = 1_000L,
                updatedAt = 1_000L,
            ),
        ).successOrThrow()

        bookmarksRepository.clear().successOrThrow()

        assertTrue(bookmarksRepository.observeAll().first().isEmpty())
        assertFalse(historyRepository.observeAll().first().isEmpty())
        assertEquals(5, historyRepository.get(201L).successOrThrow()?.readPage)
        assertTrue(db.favoriteDao().getFolders().isEmpty())
        assertTrue(db.favoriteDao().observeGalleries(null, 50, 0).first().isEmpty())
    }
}
