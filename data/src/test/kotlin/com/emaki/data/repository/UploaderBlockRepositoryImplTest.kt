package com.emaki.data.repository

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.common.result.AppError
import com.emaki.core.database.EmakiDatabase
import com.emaki.data.FakeClock
import com.emaki.data.failureOrThrow
import com.emaki.data.inMemoryDatabase
import com.emaki.data.successOrThrow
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
class UploaderBlockRepositoryImplTest {
    private lateinit var db: EmakiDatabase
    private lateinit var clock: FakeClock
    private lateinit var repository: UploaderBlockRepositoryImpl

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = inMemoryDatabase(app)
        clock = FakeClock()
        repository = UploaderBlockRepositoryImpl(db.uploaderBlockDao(), clock)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun blocksObservesAndUnblocksUploaders() = runBlocking {
        repository.block("  Alice  ").successOrThrow()
        clock.advanceBy(1_000L)
        repository.block("Bob").successOrThrow()

        assertTrue(db.uploaderBlockDao().isBlocked("Alice"))
        assertEquals(setOf("Alice", "Bob"), repository.observeBlocked().first().toSet())
        assertEquals(clock.nowMillis, db.uploaderBlockDao().observeAll().first().first().createdAt)

        repository.unblock("Alice").successOrThrow()
        assertFalse(db.uploaderBlockDao().isBlocked("Alice"))
        assertEquals(listOf("Bob"), repository.observeBlocked().first())
    }

    @Test
    fun blankUploaderFailsAndStorageFailuresAreMapped() = runBlocking {
        val blank = repository.block("  ").failureOrThrow()
        assertTrue(blank is AppError.Parse)
        assertTrue(repository.observeBlocked().first().isEmpty())

        db.close()
        val storage = repository.block("Alice").failureOrThrow()
        assertTrue(storage is AppError.Storage)
    }
}
