package com.emaki.download

import android.util.Log
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.domain.download.DownloadController
import com.emaki.domain.download.DownloadDeleteResult
import com.emaki.domain.download.DownloadErrors
import com.emaki.domain.download.DownloadPage
import com.emaki.domain.download.DownloadPageSpec
import com.emaki.domain.download.DownloadPageStatus
import com.emaki.domain.download.DownloadPageUpdate
import com.emaki.domain.download.DownloadProgress
import com.emaki.domain.download.DownloadRejectionReason
import com.emaki.domain.download.DownloadRepository
import com.emaki.domain.download.DownloadRetryPolicy
import com.emaki.domain.download.DownloadTask
import com.emaki.domain.download.DownloadTaskEvent
import com.emaki.domain.download.DownloadTaskStatus
import com.emaki.domain.download.DownloadTaskUpdate
import com.emaki.domain.reader.PageBytesFetcher
import com.emaki.domain.reader.ReaderGalleryRef
import com.emaki.domain.reader.ReaderPage
import com.emaki.domain.reader.ReaderPageAddress
import com.emaki.domain.reader.ReaderPageSource
import com.emaki.domain.settings.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

enum class DownloadEnginePhase {
    IDLE,
    RUNNING,
    WAITING_FOR_NETWORK,
    PAUSED,
}

/** Observable snapshot used by the foreground service to render an accurate notification. */
data class DownloadEngineState(
    val phase: DownloadEnginePhase = DownloadEnginePhase.IDLE,
    val taskId: Long? = null,
    val title: String? = null,
    val taskStatus: DownloadTaskStatus? = null,
    val progress: DownloadProgress? = null,
    val retryCount: Int = 0,
) {
    val active: Boolean
        get() = phase == DownloadEnginePhase.RUNNING || phase == DownloadEnginePhase.WAITING_FOR_NETWORK
}

/**
 * The single download queue owner. It picks runnable tasks from Room, resolves page addresses
 * through [ReaderPageSource], downloads page bytes through [PageBytesFetcher] with bounded
 * concurrency, persists files via [DownloadPageStorage] and updates task/page state only through
 * the domain state machines exposed by [DownloadRepository].
 */
class DownloadEngine(
    private val repository: DownloadRepository,
    private val pageSource: ReaderPageSource,
    private val bytesFetcher: PageBytesFetcher,
    private val pageStorage: DownloadPageStorage,
    private val settingsRepository: SettingsRepository,
    private val networkMonitor: DownloadNetworkMonitor,
    private val delayMillis: suspend (Long) -> Unit = { delay(it) },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : DownloadController {
    private val _state = MutableStateFlow(DownloadEngineState())
    val state: StateFlow<DownloadEngineState> = _state.asStateFlow()

    private val commandMutex = Mutex()
    private val stateLock = Any()
    private val heldTaskIds: MutableSet<Long> = ConcurrentHashMap.newKeySet()
    private val pauseAfterResolve: MutableSet<Long> = ConcurrentHashMap.newKeySet()

    @Volatile
    private var repairDone = false

    @Volatile
    private var stopRequested = false

    @Volatile
    private var restartRequested = false

    @Volatile
    private var loopJob: Job? = null
    private var activeTaskId: Long? = null
    private var activeTaskJob: Job? = null
    private var activeTaskStatus: DownloadTaskStatus? = null

    override fun start() {
        requestStart()
    }

    /** Non-suspending start used by service callbacks and controllers. */
    fun requestStart() {
        scope.launch { startQueue() }
    }

    fun requestStop() {
        scope.launch { stop() }
    }

    /**
     * Checkpoint used when the service is destroyed unexpectedly: interrupted tasks return to
     * QUEUED (keeping completed pages) so the next service start automatically continues them.
     */
    fun requestRequeueActiveForRestart() {
        scope.launch {
            commandMutex.withLock { stopInternal(pauseActive = false) }
        }
    }

    /** Runs startup repair once per engine instance, then processes runnable tasks until idle. */
    suspend fun startQueue() {
        commandMutex.withLock {
            stopRequested = false
            ensureLoopLocked()
        }
    }

    private suspend fun ensureLoopLocked() {
        if (loopJob?.isActive == true) {
            // The loop may already have observed an empty queue and be about to exit; ask it to
            // re-check once more so a task resumed/retried concurrently is never left behind.
            restartRequested = true
            return
        }
        restartRequested = false
        if (!repairDone) {
            runCatching { repository.repairOnStartup() }
                .onFailure { Log.w(TAG, "repairOnStartup failed", it) }
            repairDone = true
        }
        val current = _state.value
        _state.value = current.copy(phase = DownloadEnginePhase.RUNNING)
        loopJob = scope.launch { runLoop() }
    }

    private suspend fun runLoop() {
        while (currentCoroutineContext().isActive && !stopRequested) {
            while (currentCoroutineContext().isActive && !stopRequested) {
                val task = pickNextTask() ?: break
                val job = scope.launch(start = CoroutineStart.LAZY) { processTask(task) }
                val accepted = synchronized(stateLock) {
                    if (stopRequested || task.id in heldTaskIds) {
                        false
                    } else {
                        activeTaskId = task.id
                        activeTaskJob = job
                        activeTaskStatus = task.status
                        true
                    }
                }
                if (!accepted) {
                    delay(10)
                    continue
                }
                job.start()
                try {
                    job.join()
                } finally {
                    synchronized(stateLock) {
                        if (activeTaskJob === job) {
                            activeTaskId = null
                            activeTaskJob = null
                            activeTaskStatus = null
                        }
                    }
                }
            }
            if (stopRequested || !currentCoroutineContext().isActive) return
            val exiting = commandMutex.withLock {
                if (restartRequested && !stopRequested) {
                    restartRequested = false
                    false
                } else {
                    loopJob = null
                    if (!stopRequested) publishIdleOrPaused()
                    true
                }
            }
            if (exiting) return
        }
    }

    private suspend fun pickNextTask(): DownloadTask? {
        val result = repository.nextRunnableTask(heldTaskIds.toSet())
        if (result is AppResult.Failure) Log.w(TAG, "nextRunnableTask failed: ${result.error.messageKey}")
        return result.getOrNull()
    }

    private suspend fun processTask(initial: DownloadTask) {
        var task = initial
        try {
            if (task.status == DownloadTaskStatus.QUEUED) {
                val started = repository.transitionTask(task.id, DownloadTaskEvent.Start).applied() ?: return
                task = started.task
                synchronized(stateLock) { activeTaskStatus = DownloadTaskStatus.RESOLVING }
                publishTask(task)
                val resolved = resolvePages(task) ?: return
                task = resolved
                val pauseNow = synchronized(stateLock) {
                    activeTaskStatus = DownloadTaskStatus.DOWNLOADING
                    pauseAfterResolve.remove(task.id)
                }
                if (pauseNow) {
                    val paused = repository.transitionTask(task.id, DownloadTaskEvent.Pause).applied()
                    if (paused != null) publishPaused(paused.task)
                    return
                }
                publishTask(task)
            }
            downloadPages(task)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Download task ${initial.id} failed unexpectedly", e)
            val reason = AppError.Storage(e.message ?: "download_engine_error").messageKey
            repository.transitionTask(initial.id, DownloadTaskEvent.Fail(reason))
        }
    }

    private suspend fun resolvePages(task: DownloadTask): DownloadTask? {
        val gallery = ReaderGalleryRef(gid = task.gid, token = task.token, title = task.title)
        while (true) {
            currentCoroutineContext().ensureActive()
            awaitOnline(task)
            when (val result = pageSource.getPageList(gallery)) {
                is AppResult.Success -> {
                    val pageList = result.value
                    if (pageList.pages.isEmpty()) {
                        val error = AppError.Parse(
                            pageType = "download_pages",
                            missingFields = listOf("page_count"),
                        )
                        failTask(task.id, error.messageKey, retryable = false)
                        return null
                    }
                    val specs = pageList.pages.map { page ->
                        DownloadPageSpec(
                            pageIndex = page.index,
                            pageUrl = page.pageUrl,
                            imageUrl = page.imageUrl,
                        )
                    }
                    val resolved = repository.resolveTaskPages(task.id, specs).applied()
                    if (resolved == null) {
                        Log.w(TAG, "resolveTaskPages rejected for task ${task.id}")
                        return null
                    }
                    return resolved.task
                }
                is AppResult.Failure -> {
                    val error = result.error
                    if (error == AppError.Offline) {
                        awaitOnlineOrDelay(task)
                        continue
                    }
                    failTask(task.id, error.messageKey, retryable = error.retryable)
                    return null
                }
            }
        }
    }

    private suspend fun downloadPages(task: DownloadTask) {
        val gallery = ReaderGalleryRef(gid = task.gid, token = task.token, title = task.title)
        var pass = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            val latestTask = repository.getTask(task.id).getOrNull() ?: return
            if (latestTask.status != DownloadTaskStatus.DOWNLOADING) return
            val pages = repository.getPages(task.id).getOrNull().orEmpty()
            if (pages.any { it.status == DownloadPageStatus.DOWNLOADING }) {
                // Stale in-flight rows (e.g. recovered without repair): reset them via a requeue.
                repository.transitionTask(task.id, DownloadTaskEvent.ReconcileInterrupted)
                return
            }
            val failedPages = pages.filter { it.status == DownloadPageStatus.FAILED }
            if (failedPages.isNotEmpty()) {
                val first = failedPages.first()
                val reason = first.errorMessage?.takeIf { it.isNotBlank() } ?: DownloadErrors.PAGE_FAILED
                failTask(
                    task.id,
                    reason,
                    retryable = failedPages.all { DownloadRetryPolicy.canAttemptPage(it.attemptCount) },
                )
                return
            }
            val pending = pages.filter { it.status == DownloadPageStatus.PENDING }
            if (pending.isEmpty()) {
                val progress = DownloadProgress.from(latestTask.pageCount, pages)
                if (progress.isComplete) {
                    repository.transitionTask(task.id, DownloadTaskEvent.Complete)
                }
                return
            }
            if (pass >= MAX_DOWNLOAD_PASSES) {
                failTask(task.id, DownloadErrors.PAGE_FAILED, retryable = true)
                return
            }
            pass += 1
            val concurrency = settingsRepository.download.first().concurrentTasks.coerceIn(1, 8)
            val semaphore = Semaphore(concurrency)
            val failures = Collections.synchronizedList(mutableListOf<PageFailure>())
            coroutineScope {
                pending.forEach { page ->
                    launch {
                        semaphore.withPermit { downloadSinglePage(task, gallery, page, failures) }
                    }
                }
            }
            val failureEntries = failures.toList()
            if (failureEntries.isNotEmpty()) {
                val reason = failureEntries.first().reason
                val retryable = failureEntries.all { it.retryable }
                failTask(task.id, reason, retryable)
                return
            }
        }
    }

    private suspend fun downloadSinglePage(
        task: DownloadTask,
        gallery: ReaderGalleryRef,
        page: DownloadPage,
        failures: MutableList<PageFailure>,
    ) {
        awaitOnline(task)
        val startResult = repository.startPage(task.id, page.pageIndex)
        val started = startResult.appliedPage()
        if (started == null) {
            val rejection = (startResult as? AppResult.Success)?.value as? DownloadPageUpdate.Rejected
            val rejected = rejection?.rejection
            val reason = when (rejected?.reason) {
                DownloadRejectionReason.RETRY_LIMIT_REACHED -> DownloadErrors.RETRY_LIMIT_REACHED
                else -> rejected?.detail ?: "page_start_rejected"
            }
            failures += PageFailure(page.pageIndex, reason, retryable = true)
            return
        }
        val address = resolvePageAddress(task, gallery, page, failures) ?: return
        val bytes = fetchPageBytes(task, page, address, failures) ?: return
        val fallbackUrl = (address as? ReaderPageAddress.Remote)?.imageUrl
        val written = try {
            pageStorage.writePage(task.id, page.pageIndex, bytes, fallbackUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val reason = AppError.Storage(e.message ?: "write_failed").messageKey
            failures += PageFailure(page.pageIndex, reason, retryable = false)
            repository.failPage(task.id, page.pageIndex, reason)
            return
        }
        try {
            currentCoroutineContext().ensureActive()
            val completed = repository.completePage(task.id, page.pageIndex, written.path, written.sizeBytes)
            if (completed.appliedPage() == null) {
                failures += PageFailure(page.pageIndex, "page_complete_rejected", retryable = false)
                runCatching { pageStorage.deleteFile(written.path) }
            } else {
                publishProgress(task)
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                val row = repository.getPages(task.id).getOrNull().orEmpty()
                    .firstOrNull { it.pageIndex == page.pageIndex }
                if (row?.status != DownloadPageStatus.DONE || row.filePath != written.path) {
                    runCatching { pageStorage.deleteFile(written.path) }
                }
            }
            throw e
        }
    }

    private suspend fun resolvePageAddress(
        task: DownloadTask,
        gallery: ReaderGalleryRef,
        page: DownloadPage,
        failures: MutableList<PageFailure>,
    ): ReaderPageAddress? {
        val readerPage = ReaderPage(
            index = page.pageIndex,
            pageUrl = page.pageUrl,
            imageUrl = page.imageUrl,
        )
        while (true) {
            currentCoroutineContext().ensureActive()
            when (val result = pageSource.resolvePage(gallery, readerPage)) {
                is AppResult.Success -> return result.value
                is AppResult.Failure -> {
                    val error = result.error
                    if (error == AppError.Offline) {
                        awaitOnlineOrDelay(task)
                        continue
                    }
                    val reason = error.messageKey
                    failures += PageFailure(page.pageIndex, reason, retryable = error.retryable)
                    repository.failPage(task.id, page.pageIndex, reason)
                    return null
                }
            }
        }
    }

    private suspend fun fetchPageBytes(
        task: DownloadTask,
        page: DownloadPage,
        address: ReaderPageAddress,
        failures: MutableList<PageFailure>,
    ): ByteArray? {
        while (true) {
            currentCoroutineContext().ensureActive()
            when (val result = bytesFetcher.fetch(address)) {
                is AppResult.Success -> return result.value
                is AppResult.Failure -> {
                    val error = result.error
                    if (error == AppError.Offline) {
                        awaitOnlineOrDelay(task)
                        continue
                    }
                    val reason = error.messageKey
                    failures += PageFailure(page.pageIndex, reason, retryable = error.retryable)
                    repository.failPage(task.id, page.pageIndex, reason)
                    return null
                }
            }
        }
    }

    private suspend fun failTask(taskId: Long, reason: String, retryable: Boolean) {
        repository.transitionTask(taskId, DownloadTaskEvent.Fail(reason)).applied() ?: return
        if (!retryable) return
        val auto = repository.transitionTask(taskId, DownloadTaskEvent.AutoRetry).applied() ?: return
        val retryTask = auto.task
        synchronized(stateLock) { activeTaskStatus = DownloadTaskStatus.QUEUED }
        val pages = repository.getPages(taskId).getOrNull().orEmpty()
        _state.value = DownloadEngineState(
            phase = DownloadEnginePhase.RUNNING,
            taskId = retryTask.id,
            title = retryTask.title,
            taskStatus = retryTask.status,
            progress = DownloadProgress.from(retryTask.pageCount, pages),
            retryCount = retryTask.retryCount,
        )
        delayMillis(DownloadRetryPolicy.backoffMillis(retryTask.retryCount.coerceAtLeast(1)))
    }

    private suspend fun awaitOnline(task: DownloadTask) {
        if (networkMonitor.isOnline.value) return
        updateWaitingForNetwork(task, waiting = true)
        networkMonitor.isOnline.first { it }
        updateWaitingForNetwork(task, waiting = false)
    }

    private suspend fun awaitOnlineOrDelay(task: DownloadTask) {
        if (!networkMonitor.isOnline.value) {
            updateWaitingForNetwork(task, waiting = true)
            networkMonitor.isOnline.first { it }
            updateWaitingForNetwork(task, waiting = false)
        } else {
            delay(ONLINE_RETRY_DELAY_MILLIS)
        }
    }

    private fun updateWaitingForNetwork(task: DownloadTask, waiting: Boolean) {
        _state.update { current ->
            current.copy(
                phase = if (waiting) {
                    DownloadEnginePhase.WAITING_FOR_NETWORK
                } else {
                    DownloadEnginePhase.RUNNING
                },
                taskId = current.taskId ?: task.id,
                title = current.title ?: task.title,
                taskStatus = current.taskStatus ?: task.status,
            )
        }
    }

    private suspend fun publishTask(task: DownloadTask) {
        val pages = repository.getPages(task.id).getOrNull().orEmpty()
        _state.value = DownloadEngineState(
            phase = DownloadEnginePhase.RUNNING,
            taskId = task.id,
            title = task.title,
            taskStatus = task.status,
            progress = DownloadProgress.from(task.pageCount, pages),
            retryCount = task.retryCount,
        )
    }

    private suspend fun publishProgress(task: DownloadTask) {
        val pages = repository.getPages(task.id).getOrNull().orEmpty()
        _state.update { current ->
            if (current.taskId != null && current.taskId != task.id) {
                current
            } else {
                current.copy(
                    phase = if (current.phase == DownloadEnginePhase.WAITING_FOR_NETWORK) {
                        DownloadEnginePhase.WAITING_FOR_NETWORK
                    } else {
                        DownloadEnginePhase.RUNNING
                    },
                    taskId = task.id,
                    title = task.title,
                    taskStatus = task.status,
                    progress = DownloadProgress.from(task.pageCount, pages),
                )
            }
        }
    }

    private suspend fun publishPaused(task: DownloadTask) {
        val pages = repository.getPages(task.id).getOrNull().orEmpty()
        _state.value = DownloadEngineState(
            phase = DownloadEnginePhase.PAUSED,
            taskId = task.id,
            title = task.title,
            taskStatus = task.status,
            progress = DownloadProgress.from(task.pageCount, pages),
            retryCount = task.retryCount,
        )
    }

    private suspend fun publishIdleOrPaused() {
        val tasks = repository.observeTasks().first()
        val paused = tasks.lastOrNull { it.status == DownloadTaskStatus.PAUSED }
        if (paused != null) {
            publishPaused(paused)
        } else {
            _state.value = DownloadEngineState()
        }
    }

    private suspend fun cancelActiveTask(taskId: Long) {
        val job = synchronized(stateLock) {
            if (activeTaskId == taskId) activeTaskJob else null
        } ?: return
        job.cancelAndJoin()
        synchronized(stateLock) {
            if (activeTaskJob === job) {
                activeTaskId = null
                activeTaskJob = null
                activeTaskStatus = null
            }
        }
    }

    // ---- Control commands ----

    override suspend fun stop(): AppResult<Unit> = commandMutex.withLock {
        stopInternal(pauseActive = true)
        AppResult.Success(Unit)
    }

    private suspend fun stopInternal(pauseActive: Boolean) {
        stopRequested = true
        val activeId = synchronized(stateLock) { activeTaskId }
        if (activeId != null) {
            heldTaskIds += activeId
            try {
                cancelActiveTask(activeId)
                val task = repository.getTask(activeId).getOrNull()
                when (task?.status) {
                    DownloadTaskStatus.DOWNLOADING -> {
                        if (pauseActive) {
                            val paused = repository.transitionTask(activeId, DownloadTaskEvent.Pause).applied()
                            if (paused != null) publishPaused(paused.task)
                        } else {
                            repository.transitionTask(activeId, DownloadTaskEvent.ReconcileInterrupted)
                        }
                    }
                    DownloadTaskStatus.RESOLVING -> {
                        repository.transitionTask(activeId, DownloadTaskEvent.ReconcileInterrupted)
                    }
                    else -> Unit
                }
            } finally {
                heldTaskIds -= activeId
            }
        }
        val loop = loopJob
        loop?.cancelAndJoin()
        loopJob = null
        publishIdleOrPaused()
    }

    /**
     * Android 15+ `dataSync` timeout checkpoint: interrupted tasks return to QUEUED (completed
     * pages kept) and the engine reports the remaining work so the service can show a paused
     * notification and schedule a WorkManager restart.
     */
    suspend fun handleTimeout(): DownloadEngineState {
        commandMutex.withLock { stopInternal(pauseActive = false) }
        val tasks = repository.observeTasks().first()
        val display = DownloadTimeoutPolicy.timeoutDisplayTask(tasks)
        val state = if (display != null) {
            val pages = repository.getPages(display.id).getOrNull().orEmpty()
            DownloadEngineState(
                phase = DownloadEnginePhase.PAUSED,
                taskId = display.id,
                title = display.title,
                taskStatus = display.status,
                progress = DownloadProgress.from(display.pageCount, pages),
                retryCount = display.retryCount,
            )
        } else {
            DownloadEngineState()
        }
        _state.value = state
        return state
    }

    override suspend fun pause(taskId: Long): AppResult<DownloadTaskUpdate> = commandMutex.withLock {
        val task = repository.getTask(taskId).getOrNull()
            ?: return@withLock AppResult.Failure(AppError.Storage(detail = "download_task_not_found"))
        heldTaskIds += taskId
        try {
            val activeStatus = synchronized(stateLock) {
                if (activeTaskId == taskId) activeTaskStatus else null
            }
            if (activeStatus == DownloadTaskStatus.QUEUED || activeStatus == DownloadTaskStatus.RESOLVING) {
                pauseAfterResolve += taskId
                val job = synchronized(stateLock) { if (activeTaskId == taskId) activeTaskJob else null }
                job?.join()
                pauseAfterResolve -= taskId
                val after = repository.getTask(taskId).getOrNull()
                if (after?.status == DownloadTaskStatus.PAUSED) {
                    publishPaused(after)
                    return@withLock AppResult.Success(DownloadTaskUpdate.Applied(after, emptyList()))
                }
            }
            val result = repository.transitionTask(taskId, DownloadTaskEvent.Pause)
            val applied = result.applied()
            if (applied != null) {
                cancelActiveTask(taskId)
                publishPaused(applied.task)
            }
            result
        } finally {
            heldTaskIds -= taskId
            pauseAfterResolve -= taskId
        }
    }

    override suspend fun resume(taskId: Long): AppResult<DownloadTaskUpdate> = commandMutex.withLock {
        val result = repository.transitionTask(taskId, DownloadTaskEvent.Resume)
        val applied = result.applied()
        if (applied != null) {
            stopRequested = false
            ensureLoopLocked()
        }
        result
    }

    override suspend fun cancel(taskId: Long): AppResult<DownloadTaskUpdate> = commandMutex.withLock {
        heldTaskIds += taskId
        try {
            val result = repository.transitionTask(taskId, DownloadTaskEvent.Cancel)
            val applied = result.applied()
            if (applied != null) {
                cancelActiveTask(taskId)
                if (_state.value.taskId == taskId && synchronized(stateLock) { activeTaskId == null }) {
                    publishIdleOrPaused()
                }
            }
            result
        } finally {
            heldTaskIds -= taskId
        }
    }

    override suspend fun retry(taskId: Long): AppResult<DownloadTaskUpdate> = commandMutex.withLock {
        val result = repository.transitionTask(taskId, DownloadTaskEvent.Retry)
        val applied = result.applied()
        if (applied != null) {
            stopRequested = false
            ensureLoopLocked()
        }
        result
    }

    override suspend fun retryPage(taskId: Long, pageIndex: Int): AppResult<DownloadPageUpdate> {
        var shouldStartLoop = false
        val result = commandMutex.withLock {
            val task = repository.getTask(taskId).getOrNull()
                ?: return@withLock AppResult.Failure(AppError.Storage(detail = "download_task_not_found"))
            if (task.status == DownloadTaskStatus.CANCELED || task.status == DownloadTaskStatus.COMPLETED) {
                return@withLock AppResult.Failure(AppError.Storage(detail = "download_task_not_retryable"))
            }
            val knownPages = repository.getPages(taskId).getOrNull().orEmpty()
            if (knownPages.none { it.pageIndex == pageIndex }) {
                return@withLock AppResult.Failure(AppError.Storage(detail = "download_page_not_found"))
            }
            heldTaskIds += taskId
            try {
                val wasActive = synchronized(stateLock) { activeTaskId == taskId }
                if (wasActive) {
                    cancelActiveTask(taskId)
                    val afterCancel = repository.getTask(taskId).getOrNull()
                    if (afterCancel?.status == DownloadTaskStatus.DOWNLOADING ||
                        afterCancel?.status == DownloadTaskStatus.RESOLVING
                    ) {
                        repository.transitionTask(taskId, DownloadTaskEvent.ReconcileInterrupted)
                    }
                }
                val latest = repository.getTask(taskId).getOrNull()
                    ?: return@withLock AppResult.Failure(AppError.Storage(detail = "download_task_not_found"))
                when (latest.status) {
                    DownloadTaskStatus.FAILED -> {
                        val applied = repository.transitionTask(taskId, DownloadTaskEvent.Retry).applied()
                            ?: return@withLock AppResult.Failure(
                                AppError.Storage(detail = "download_task_retry_rejected"),
                            )
                        val page = repository.getPages(taskId).getOrNull().orEmpty()
                            .firstOrNull { it.pageIndex == pageIndex }
                            ?: return@withLock AppResult.Failure(
                                AppError.Storage(detail = "download_page_not_found"),
                            )
                        shouldStartLoop = true
                        AppResult.Success(DownloadPageUpdate.Applied(page, applied.task, emptyList()))
                    }
                    DownloadTaskStatus.PAUSED -> {
                        val pageResult = resetPageIfNeeded(taskId, pageIndex, latest)
                        val pageApplied = pageResult.appliedPage() ?: return@withLock pageResult
                        val resumedApplied = repository.transitionTask(taskId, DownloadTaskEvent.Resume).applied()
                        if (resumedApplied != null) {
                            shouldStartLoop = true
                            AppResult.Success(pageApplied.copy(task = resumedApplied.task))
                        } else {
                            AppResult.Success(pageApplied)
                        }
                    }
                    DownloadTaskStatus.QUEUED,
                    DownloadTaskStatus.RESOLVING,
                    DownloadTaskStatus.DOWNLOADING,
                    -> {
                        val pageResult = resetPageIfNeeded(taskId, pageIndex, latest)
                        val pageApplied = pageResult.appliedPage() ?: return@withLock pageResult
                        shouldStartLoop = true
                        AppResult.Success(pageApplied)
                    }
                    DownloadTaskStatus.CANCELED,
                    DownloadTaskStatus.COMPLETED,
                    -> AppResult.Failure(AppError.Storage(detail = "download_task_not_retryable"))
                }
            } finally {
                heldTaskIds -= taskId
            }
        }
        if (shouldStartLoop && result is AppResult.Success) {
            commandMutex.withLock {
                stopRequested = false
                ensureLoopLocked()
            }
        }
        return result
    }

    private suspend fun resetPageIfNeeded(
        taskId: Long,
        pageIndex: Int,
        task: DownloadTask,
    ): AppResult<DownloadPageUpdate> {
        val page = repository.getPages(taskId).getOrNull().orEmpty()
            .firstOrNull { it.pageIndex == pageIndex }
            ?: return AppResult.Failure(AppError.Storage(detail = "download_page_not_found"))
        return if (page.status == DownloadPageStatus.PENDING) {
            AppResult.Success(DownloadPageUpdate.Applied(page, task, emptyList()))
        } else {
            repository.resetPage(taskId, pageIndex)
        }
    }

    override suspend fun delete(taskIds: List<Long>): AppResult<DownloadDeleteResult> = commandMutex.withLock {
        val unique = taskIds.distinct()
        if (unique.isEmpty()) {
            return@withLock AppResult.Success(DownloadDeleteResult(emptyList(), emptyList()))
        }
        unique.forEach { heldTaskIds += it }
        try {
            unique.forEach { id ->
                if (synchronized(stateLock) { activeTaskId == id }) {
                    cancelActiveTask(id)
                }
            }
            val result = repository.deleteTasks(unique)
            val state = _state.value
            if (result is AppResult.Success && state.taskId in unique &&
                synchronized(stateLock) { activeTaskId == null }
            ) {
                publishIdleOrPaused()
            }
            result
        } finally {
            unique.forEach { heldTaskIds -= it }
        }
    }

    private data class PageFailure(
        val pageIndex: Int,
        val reason: String,
        val retryable: Boolean,
    )

    private companion object {
        const val TAG = "EmakiDownload"
        const val MAX_DOWNLOAD_PASSES = 3
        const val ONLINE_RETRY_DELAY_MILLIS = 250L
    }
}

private fun AppResult<DownloadTaskUpdate>.applied(): DownloadTaskUpdate.Applied? =
    ((this as? AppResult.Success)?.value as? DownloadTaskUpdate.Applied)

private fun AppResult<DownloadPageUpdate>.appliedPage(): DownloadPageUpdate.Applied? =
    ((this as? AppResult.Success)?.value as? DownloadPageUpdate.Applied)
