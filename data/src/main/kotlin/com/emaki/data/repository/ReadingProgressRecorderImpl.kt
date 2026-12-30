package com.emaki.data.repository

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.domain.library.HistoryRepository
import com.emaki.domain.library.ReadingProgress
import com.emaki.domain.library.ReadingProgressRecorder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Coalesces rapid page turns per gallery: each [record] replaces the pending position and
 * restarts that gallery's debounce timer, so only the final page is written. [flush] cancels
 * pending timers and writes every buffered position immediately; failed writes stay buffered
 * until a later flush retries, so a tracked position is never silently dropped.
 */
class ReadingProgressRecorderImpl(
    private val historyRepository: HistoryRepository,
    private val scope: CoroutineScope,
    private val debounceMillis: Long = DEFAULT_DEBOUNCE_MILLIS,
    private val writeDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ReadingProgressRecorder {
    private data class PendingWrite(val progress: ReadingProgress, val generation: Long)

    private val mutex = Mutex()
    private val pending = LinkedHashMap<Long, PendingWrite>()
    private val timers = HashMap<Long, Job>()
    private var generation = 0L

    init {
        require(debounceMillis >= 0) { "debounceMillis must be >= 0" }
    }

    override suspend fun record(progress: ReadingProgress) {
        val gid = progress.gid
        val (gen, previousTimer) = mutex.withLock {
            val nextGen = ++generation
            pending[gid] = PendingWrite(progress, nextGen)
            nextGen to timers.remove(gid)
        }
        previousTimer?.cancel()
        val timer = scope.launch(writeDispatcher) {
            delay(debounceMillis)
            persist(gid, gen)
        }
        mutex.withLock {
            if (pending[gid]?.generation == gen) {
                timers[gid] = timer
            } else {
                timer.cancel()
            }
        }
    }

    override suspend fun flush(): AppResult<Unit> = withContext(writeDispatcher) {
        mutex.withLock {
            timers.values.forEach { it.cancel() }
            timers.clear()
            var firstFailure: AppError? = null
            val iterator = pending.entries.iterator()
            while (iterator.hasNext()) {
                val buffered = iterator.next().value
                val result = withContext(NonCancellable) {
                    historyRepository.recordProgress(buffered.progress)
                }
                when (result) {
                    is AppResult.Success -> iterator.remove()
                    is AppResult.Failure -> if (firstFailure == null) firstFailure = result.error
                }
            }
            firstFailure?.let { AppResult.Failure(it) } ?: AppResult.Success(Unit)
        }
    }

    private suspend fun persist(gid: Long, expectedGeneration: Long) {
        mutex.withLock {
            val current = pending[gid] ?: return
            if (current.generation != expectedGeneration) return
            val result = withContext(NonCancellable) {
                historyRepository.recordProgress(current.progress)
            }
            if (result is AppResult.Success) {
                pending.remove(gid)
                timers.remove(gid)
            }
        }
    }

    companion object {
        const val DEFAULT_DEBOUNCE_MILLIS = 500L
    }
}
