package com.emaki.data.repository

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.domain.library.HistoryEntry
import com.emaki.domain.library.HistoryRepository
import com.emaki.domain.library.ReadingProgress
import java.util.Collections
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingProgressRecorderTest {
    private class FakeHistoryRepository : HistoryRepository {
        val saved = LinkedHashMap<Long, HistoryEntry>()
        val writes = mutableListOf<ReadingProgress>()
        val writeThreads: MutableList<String> = Collections.synchronizedList(mutableListOf())
        var failNextWrites = 0
        private var now = 1_000L

        override fun observeAll(): Flow<List<HistoryEntry>> = MutableStateFlow(saved.values.toList())

        override suspend fun get(gid: Long): AppResult<HistoryEntry?> = AppResult.Success(saved[gid])

        override suspend fun save(entry: HistoryEntry): AppResult<Unit> {
            writes += ReadingProgress(
                gid = entry.gid,
                title = entry.title,
                readPage = entry.readPage,
                totalPages = entry.totalPages,
            )
            saved[entry.gid] = entry
            return AppResult.Success(Unit)
        }

        override suspend fun recordProgress(progress: ReadingProgress): AppResult<HistoryEntry> {
            if (failNextWrites > 0) {
                failNextWrites--
                return AppResult.Failure(AppError.Storage("simulated"))
            }
            writeThreads += Thread.currentThread().name
            writes += progress
            val entry = HistoryEntry(
                gid = progress.gid,
                token = progress.token,
                title = progress.title,
                category = progress.category,
                readPage = progress.readPage,
                totalPages = progress.totalPages,
                lastReadAt = ++now,
            )
            saved[progress.gid] = entry
            return AppResult.Success(entry)
        }

        override suspend fun remove(gid: Long): AppResult<Boolean> =
            AppResult.Success(saved.remove(gid) != null)

        override suspend fun clear(): AppResult<Unit> {
            saved.clear()
            return AppResult.Success(Unit)
        }
    }

    private fun progress(gid: Long, page: Int, total: Int = 24) = ReadingProgress(
        gid = gid,
        title = "Gallery $gid",
        readPage = page,
        totalPages = total,
    )

    @Test
    fun rapidPageTurnsCoalesceIntoOnlyTheFinalPage() = runTest {
        val repository = FakeHistoryRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val recorder = ReadingProgressRecorderImpl(
            historyRepository = repository,
            scope = CoroutineScope(dispatcher),
            debounceMillis = 500L,
            writeDispatcher = dispatcher,
        )

        for (page in 1..10) {
            recorder.record(progress(100L, page))
            advanceTimeBy(100L)
        }

        // Every turn restarted the debounce window: nothing written yet. The last turn happened
        // at t=900ms, so its timer fires at t=1400ms.
        assertEquals(0, repository.writes.size)
        advanceTimeBy(399L)
        runCurrent()
        assertEquals(0, repository.writes.size)

        advanceTimeBy(1L)
        runCurrent()
        assertEquals(1, repository.writes.size)
        assertEquals(10, repository.saved.getValue(100L).readPage)
        assertEquals(10, repository.writes.single().readPage)
    }

    @Test
    fun debounceTimerPersistsLatestProgressWithoutFlush() = runTest {
        val repository = FakeHistoryRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val recorder = ReadingProgressRecorderImpl(
            historyRepository = repository,
            scope = CoroutineScope(dispatcher),
            debounceMillis = 500L,
            writeDispatcher = dispatcher,
        )

        recorder.record(progress(7L, 4))
        advanceTimeBy(500L)
        runCurrent()

        assertEquals(1, repository.writes.size)
        assertEquals(4, repository.saved.getValue(7L).readPage)
    }

    @Test
    fun flushWritesPendingImmediatelyAndCancelsDebounceTimer() = runTest {
        val repository = FakeHistoryRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val recorder = ReadingProgressRecorderImpl(
            historyRepository = repository,
            scope = CoroutineScope(dispatcher),
            debounceMillis = 500L,
            writeDispatcher = dispatcher,
        )

        recorder.record(progress(1L, 3))
        recorder.record(progress(1L, 6))
        val result = recorder.flush()

        assertTrue(result is AppResult.Success)
        assertEquals(1, repository.writes.size)
        assertEquals(6, repository.saved.getValue(1L).readPage)

        // The cancelled timer must not write a duplicate.
        advanceTimeBy(5_000L)
        runCurrent()
        assertEquals(1, repository.writes.size)
    }

    @Test
    fun pendingProgressIsTrackedPerGallery() = runTest {
        val repository = FakeHistoryRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val recorder = ReadingProgressRecorderImpl(
            historyRepository = repository,
            scope = CoroutineScope(dispatcher),
            debounceMillis = 500L,
            writeDispatcher = dispatcher,
        )

        recorder.record(progress(1L, 2))
        recorder.record(progress(2L, 5))
        recorder.record(progress(1L, 9))
        val result = recorder.flush()

        assertTrue(result is AppResult.Success)
        assertEquals(setOf(1L, 2L), repository.saved.keys)
        assertEquals(9, repository.saved.getValue(1L).readPage)
        assertEquals(5, repository.saved.getValue(2L).readPage)
        assertEquals(2, repository.writes.size)
    }

    @Test
    fun concurrentRecordsAcrossGalleriesAreAllFlushedWithoutLoss() = runTest {
        val repository = FakeHistoryRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val recorder = ReadingProgressRecorderImpl(
            historyRepository = repository,
            scope = CoroutineScope(dispatcher),
            debounceMillis = 500L,
            writeDispatcher = dispatcher,
        )

        coroutineScope {
            (1L..20L).map { gid ->
                launch { recorder.record(progress(gid, gid.toInt())) }
            }.joinAll()
        }
        val result = recorder.flush()

        assertTrue(result is AppResult.Success)
        assertEquals(20, repository.saved.size)
        for (gid in 1L..20L) {
            assertEquals(gid.toInt(), repository.saved.getValue(gid).readPage)
        }
    }

    @Test
    fun failedFlushKeepsPendingProgressForRetry() = runTest {
        val repository = FakeHistoryRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val recorder = ReadingProgressRecorderImpl(
            historyRepository = repository,
            scope = CoroutineScope(dispatcher),
            debounceMillis = 500L,
            writeDispatcher = dispatcher,
        )

        repository.failNextWrites = 1
        recorder.record(progress(9L, 8))

        val first = recorder.flush()
        assertTrue(first is AppResult.Failure)
        assertTrue(repository.saved.isEmpty())

        val second = recorder.flush()
        assertTrue(second is AppResult.Success)
        assertEquals(8, repository.saved.getValue(9L).readPage)
    }

    @Test
    fun failedTimerWriteStaysBufferedUntilFlushRetries() = runTest {
        val repository = FakeHistoryRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val recorder = ReadingProgressRecorderImpl(
            historyRepository = repository,
            scope = CoroutineScope(dispatcher),
            debounceMillis = 500L,
            writeDispatcher = dispatcher,
        )

        repository.failNextWrites = 1
        recorder.record(progress(5L, 3))
        advanceTimeBy(500L)
        runCurrent()
        assertTrue(repository.saved.isEmpty())
        assertTrue(repository.writes.isEmpty())

        val result = recorder.flush()
        assertTrue(result is AppResult.Success)
        assertEquals(3, repository.saved.getValue(5L).readPage)
    }

    @Test
    fun flushWithoutPendingProgressIsNoOp() = runTest {
        val repository = FakeHistoryRepository()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val recorder = ReadingProgressRecorderImpl(
            historyRepository = repository,
            scope = CoroutineScope(dispatcher),
            debounceMillis = 500L,
            writeDispatcher = dispatcher,
        )

        val result = recorder.flush()

        assertTrue(result is AppResult.Success)
        assertTrue(repository.writes.isEmpty())
    }

    @Test
    fun writesRunOnTheInjectedWriteDispatcherNotTheCallerThread() = runBlocking {
        val repository = FakeHistoryRepository()
        val scope = CoroutineScope(Dispatchers.Default)
        try {
            val recorder = ReadingProgressRecorderImpl(
                historyRepository = repository,
                scope = scope,
                debounceMillis = 60_000L,
                writeDispatcher = Dispatchers.IO,
            )
            val callerThread = Thread.currentThread().name

            recorder.record(progress(11L, 2))
            val result = recorder.flush()

            assertTrue(result is AppResult.Success)
            assertEquals(2, repository.saved.getValue(11L).readPage)
            assertTrue(repository.writeThreads.isNotEmpty())
            assertTrue(
                "writes must not run on caller thread $callerThread: ${repository.writeThreads}",
                repository.writeThreads.none { it == callerThread },
            )
        } finally {
            scope.cancel()
        }
    }
}
