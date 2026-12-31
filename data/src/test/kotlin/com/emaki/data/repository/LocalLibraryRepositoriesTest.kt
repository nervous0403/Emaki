package com.emaki.data.repository

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.common.result.AppError
import com.emaki.core.database.EmakiDatabase
import com.emaki.data.failureOrThrow
import com.emaki.data.inMemoryDatabase
import com.emaki.data.successOrThrow
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.library.Bookmark
import com.emaki.domain.library.BookmarkColor
import com.emaki.domain.library.HistoryEntry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
class LocalLibraryRepositoriesTest {
    private lateinit var db: EmakiDatabase
    private lateinit var historyRepository: HistoryRepositoryImpl
    private lateinit var bookmarksRepository: BookmarksRepositoryImpl

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = inMemoryDatabase(app)
        historyRepository = HistoryRepositoryImpl(db.historyDao())
        bookmarksRepository = BookmarksRepositoryImpl(db.bookmarkDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun historyWorksWithoutNetworkAndPersistsAcrossRepositoryInstances() = runBlocking {
        val entry = HistoryEntry(
            gid = 1001L,
            token = "tok",
            title = "History One",
            titleJpn = "履歴一",
            category = GalleryCategory.MANGA,
            uploader = "artist",
            postedAt = "2024-01-01 10:00",
            thumbUrl = "https://ehgt.org/t.jpg",
            rating = 4.5,
            language = "chinese",
            readPage = 3,
            totalPages = 24,
            lastReadAt = 5_000L,
        )
        historyRepository.save(entry).successOrThrow()

        assertEquals(entry, historyRepository.get(1001L).successOrThrow())
        val recreated = HistoryRepositoryImpl(db.historyDao())
        assertEquals(listOf(entry), recreated.observeAll().first())

        val updated = entry.copy(readPage = 12, lastReadAt = 6_000L)
        recreated.save(updated).successOrThrow()
        assertEquals(updated, recreated.get(1001L).successOrThrow())

        assertTrue(recreated.remove(1001L).successOrThrow())
        assertEquals(false, recreated.remove(1001L).successOrThrow())
        assertNull(recreated.get(1001L).successOrThrow())

        recreated.save(entry).successOrThrow()
        recreated.clear().successOrThrow()
        assertTrue(recreated.observeAll().first().isEmpty())
    }

    @Test
    fun historyMapsStorageFailures() = runBlocking {
        db.close()

        val error = historyRepository.save(
            HistoryEntry(gid = 1L, title = "x", lastReadAt = 1L),
        ).failureOrThrow()

        assertTrue(error is AppError.Storage)
    }

    @Test
    fun bookmarksWorkWithoutNetworkAndPersistAcrossRepositoryInstances() = runBlocking {
        val bookmark = Bookmark(
            gid = 2002L,
            token = "tok-b",
            title = "Bookmarked",
            titleJpn = "ブックマーク",
            category = GalleryCategory.DOUJINSHI,
            uploader = "artist",
            postedAt = "2024-02-02 12:00",
            thumbUrl = "https://ehgt.org/b.jpg",
            rating = 4.0,
            language = "japanese",
            page = 7,
            note = "read later",
            createdAt = 1_000L,
            updatedAt = 1_000L,
        )
        bookmarksRepository.save(bookmark).successOrThrow()

        assertEquals(bookmark, bookmarksRepository.get(2002L, 7).successOrThrow())
        val recreated = BookmarksRepositoryImpl(db.bookmarkDao())
        assertEquals(listOf(bookmark), recreated.observeAll().first())

        val updated = bookmark.copy(note = "updated", color = BookmarkColor.PLUM, updatedAt = 2_000L)
        recreated.save(updated).successOrThrow()
        assertEquals(updated, recreated.get(2002L, 7).successOrThrow())

        val secondPage = bookmark.copy(page = 9, note = "page two", createdAt = 2_000L, updatedAt = 2_000L)
        recreated.save(secondPage).successOrThrow()
        assertEquals(listOf(7, 9), recreated.observeAll().first().map { it.page }.sorted())
        assertTrue(recreated.remove(2002L, 7).successOrThrow())
        assertEquals(listOf(secondPage), recreated.observeAll().first())
        assertEquals(false, recreated.remove(2002L, 7).successOrThrow())
        assertTrue(recreated.remove(2002L, 9).successOrThrow())
        assertTrue(recreated.observeAll().first().isEmpty())

        recreated.save(bookmark).successOrThrow()
        recreated.clear().successOrThrow()
        assertTrue(recreated.observeAll().first().isEmpty())
    }

    @Test
    fun bookmarksMapStorageFailures() = runBlocking {
        db.close()

        val error = bookmarksRepository.save(
            Bookmark(gid = 1L, title = "x", createdAt = 1L, updatedAt = 1L),
        ).failureOrThrow()

        assertTrue(error is AppError.Storage)
    }
}
