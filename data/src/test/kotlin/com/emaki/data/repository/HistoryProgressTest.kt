package com.emaki.data.repository

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.database.EmakiDatabase
import com.emaki.data.FakeClock
import com.emaki.data.inMemoryDatabase
import com.emaki.data.successOrThrow
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.library.HistoryEntry
import com.emaki.domain.library.ReadingProgress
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

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
class HistoryProgressTest {
    private lateinit var db: EmakiDatabase
    private lateinit var clock: FakeClock

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = inMemoryDatabase(app)
        clock = FakeClock(1_700_000_000_000L)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun recordProgressStampsClockClampsPageAndMarksCompletion() = runBlocking {
        val repository = HistoryRepositoryImpl(db.historyDao(), clock)

        val saved = repository.recordProgress(
            ReadingProgress(
                gid = 100L,
                token = "tok",
                title = "Title",
                category = GalleryCategory.MANGA,
                readPage = 30,
                totalPages = 24,
            ),
        ).successOrThrow()

        assertEquals(24, saved.readPage)
        assertEquals(24, saved.totalPages)
        assertEquals(clock.nowMillis, saved.lastReadAt)
        assertTrue(saved.isCompleted)
        assertEquals(saved, repository.get(100L).successOrThrow())
        assertEquals(listOf(saved), repository.observeAll().first())
    }

    @Test
    fun recordProgressMergesMissingMetadataFromExistingEntry() = runBlocking {
        val repository = HistoryRepositoryImpl(db.historyDao(), clock)
        clock.nowMillis = 1_000L
        repository.save(
            HistoryEntry(
                gid = 200L,
                token = "old-token",
                title = "Original",
                titleJpn = "原作",
                category = GalleryCategory.DOUJINSHI,
                uploader = "artist",
                postedAt = "2024-01-01 00:00",
                thumbUrl = "https://ehgt.org/t.jpg",
                rating = 4.5,
                language = "chinese",
                readPage = 5,
                totalPages = 20,
                lastReadAt = 1_000L,
            ),
        ).successOrThrow()

        clock.nowMillis = 2_000L
        val merged = repository.recordProgress(
            ReadingProgress(gid = 200L, readPage = 8, totalPages = 0),
        ).successOrThrow()

        assertEquals("old-token", merged.token)
        assertEquals("Original", merged.title)
        assertEquals("原作", merged.titleJpn)
        assertEquals(GalleryCategory.DOUJINSHI, merged.category)
        assertEquals("artist", merged.uploader)
        assertEquals("2024-01-01 00:00", merged.postedAt)
        assertEquals("https://ehgt.org/t.jpg", merged.thumbUrl)
        assertEquals(4.5, merged.rating!!, 0.0)
        assertEquals("chinese", merged.language)
        assertEquals(8, merged.readPage)
        assertEquals(20, merged.totalPages)
        assertEquals(2_000L, merged.lastReadAt)
        assertFalse(merged.isCompleted)
        assertEquals(listOf(merged), repository.observeAll().first())
    }

    @Test
    fun recordProgressOverridesProvidedMetadata() = runBlocking {
        val repository = HistoryRepositoryImpl(db.historyDao(), clock)
        clock.nowMillis = 10L
        repository.save(
            HistoryEntry(
                gid = 300L,
                title = "Old",
                category = GalleryCategory.MANGA,
                readPage = 10,
                totalPages = 24,
                lastReadAt = 10L,
            ),
        ).successOrThrow()

        clock.nowMillis = 20L
        val updated = repository.recordProgress(
            ReadingProgress(
                gid = 300L,
                title = "New",
                category = GalleryCategory.DOUJINSHI,
                readPage = 24,
                totalPages = 24,
            ),
        ).successOrThrow()

        assertEquals("New", updated.title)
        assertEquals(GalleryCategory.DOUJINSHI, updated.category)
        assertTrue(updated.isCompleted)
        assertEquals(20L, updated.lastReadAt)
    }

    @Test
    fun saveAndRecordProgressTrimOldestEntriesBeyondCapacity() = runBlocking {
        val repository = HistoryRepositoryImpl(db.historyDao(), clock, maxEntries = 3)

        for (gid in 1L..5L) {
            clock.nowMillis = gid * 1_000L
            repository.save(
                HistoryEntry(gid = gid, title = "G$gid", lastReadAt = clock.nowMillis),
            ).successOrThrow()
        }
        assertEquals(listOf(5L, 4L, 3L), repository.observeAll().first().map { it.gid })

        clock.nowMillis = 9_000L
        repository.recordProgress(
            ReadingProgress(gid = 2L, title = "G2 again", readPage = 1, totalPages = 10),
        ).successOrThrow()

        assertEquals(listOf(2L, 5L, 4L), repository.observeAll().first().map { it.gid })
        assertEquals(3, db.historyDao().count())
    }

    @Test
    fun capacityRejectsNonPositiveLimit() {
        val error = runCatching { HistoryRepositoryImpl(db.historyDao(), clock, maxEntries = 0) }
            .exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }
}
