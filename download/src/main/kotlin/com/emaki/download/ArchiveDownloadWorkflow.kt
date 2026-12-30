package com.emaki.download

import android.util.Log
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.time.Clock
import com.emaki.core.common.time.SystemClock
import com.emaki.domain.download.ArchiveDownloadController
import com.emaki.domain.download.ArchiveDownloadRequest
import com.emaki.domain.download.ArchiveDownloadRules
import com.emaki.domain.download.ArchiveDownloadStartResult
import com.emaki.domain.download.ArchiveDownloadStatus
import com.emaki.domain.download.ArchiveDownloadTask
import com.emaki.domain.download.ArchiveRemoteClient
import com.emaki.domain.download.ArchiveRequestOutcome
import com.emaki.domain.download.DiskSpaceProbe
import com.emaki.domain.download.DownloadArchiveImporter
import com.emaki.domain.download.DownloadErrors
import com.emaki.domain.download.DownloadLabelRules
import com.emaki.domain.download.DownloadRepository
import com.emaki.domain.download.DownloadTaskRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.FileInputStream

/** Receives archive task snapshots so Android can mirror the workflow into notifications. */
interface ArchiveDownloadNotifier {
    fun update(tasks: List<ArchiveDownloadTask>)

    object None : ArchiveDownloadNotifier {
        override fun update(tasks: List<ArchiveDownloadTask>) = Unit
    }
}

/**
 * Independent archive workflow: requests an archive from the site, polls until the download link
 * is ready, streams the archive file, validates free space and imports it through the shared
 * [DownloadArchiveImporter] pipeline into a COMPLETED download task. Task state is kept in memory
 * for the session; finished imports are persisted by the download repository. Temporary archive
 * files are always removed (success, failure, cancellation and stale files on startup).
 */
class ArchiveDownloadWorkflow(
    private val repository: DownloadRepository,
    private val importer: DownloadArchiveImporter,
    private val remoteClient: ArchiveRemoteClient,
    private val diskSpaceProbe: DiskSpaceProbe,
    private val rootDir: File,
    private val clock: Clock = SystemClock,
    private val delayMillis: suspend (Long) -> Unit = { delay(it) },
    private val pollIntervalMillis: Long = DEFAULT_POLL_INTERVAL_MILLIS,
    private val maxPollAttempts: Int = DEFAULT_MAX_POLL_ATTEMPTS,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val notifier: ArchiveDownloadNotifier = ArchiveDownloadNotifier.None,
) : ArchiveDownloadController {
    private val _tasks = MutableStateFlow<List<ArchiveDownloadTask>>(emptyList())
    override val tasks: StateFlow<List<ArchiveDownloadTask>> = _tasks.asStateFlow()

    private val lock = Mutex()
    private val workerGate = Mutex()
    private val jobs = mutableMapOf<String, Job>()
    private var sequence = 0L

    init {
        cleanupStaleTempFiles()
    }

    override suspend fun start(request: ArchiveDownloadRequest): AppResult<ArchiveDownloadStartResult> {
        when (val completed = repository.findCompletedImportBySourceGid(request.gid)) {
            is AppResult.Failure -> return completed
            is AppResult.Success -> if (completed.value != null) {
                return AppResult.Failure(AppError.Storage(detail = DownloadErrors.ARCHIVE_ALREADY_IMPORTED))
            }
        }
        return lock.withLock {
            val active = _tasks.value.firstOrNull { it.gid == request.gid && it.status.isActive }
            if (active != null) {
                return@withLock AppResult.Success(ArchiveDownloadStartResult(active, alreadyActive = true))
            }
            sequence += 1
            val now = clock.nowEpochMillis()
            val task = ArchiveDownloadTask(
                id = "archive_${request.gid}_${now}_$sequence",
                gid = request.gid,
                token = request.token,
                title = request.title,
                optionKey = request.optionKey,
                optionLabel = request.optionLabel,
                optionKind = request.optionKind,
                optionSize = request.optionSize,
                optionCost = request.optionCost,
                labelId = request.labelId,
                labelName = request.labelName,
                status = ArchiveDownloadStatus.QUEUED,
                createdAt = now,
                updatedAt = now,
            )
            publish(_tasks.value + task)
            jobs[task.id] = scope.launch { workerGate.withLock { execute(task.id) } }
            AppResult.Success(ArchiveDownloadStartResult(task, alreadyActive = false))
        }
    }

    override suspend fun cancel(taskId: String): AppResult<ArchiveDownloadTask> {
        var job: Job? = null
        lock.withLock {
            val task = _tasks.value.firstOrNull { it.id == taskId }
                ?: return AppResult.Failure(AppError.Storage(detail = DownloadErrors.TASK_MISSING))
            if (task.status.isTerminal) return AppResult.Success(task)
            publish(
                _tasks.value.map { current ->
                    if (current.id == taskId) {
                        current.copy(
                            status = ArchiveDownloadStatus.CANCELED,
                            errorCode = null,
                            updatedAt = clock.nowEpochMillis(),
                        )
                    } else {
                        current
                    }
                },
            )
            job = jobs.remove(taskId)
        }
        job?.cancel()
        job?.join()
        deleteTemp(taskId)
        val finalTask = _tasks.value.firstOrNull { it.id == taskId }
            ?: return AppResult.Failure(AppError.Storage(detail = DownloadErrors.TASK_MISSING))
        return AppResult.Success(finalTask)
    }

    override suspend fun retry(taskId: String): AppResult<ArchiveDownloadTask> = lock.withLock {
        val task = _tasks.value.firstOrNull { it.id == taskId }
            ?: return@withLock AppResult.Failure(AppError.Storage(detail = DownloadErrors.TASK_MISSING))
        if (task.status != ArchiveDownloadStatus.FAILED && task.status != ArchiveDownloadStatus.CANCELED) {
            return@withLock AppResult.Failure(
                AppError.Storage(detail = "download_task_not_retryable"),
            )
        }
        if (_tasks.value.any { it.gid == task.gid && it.id != task.id && it.status.isActive }) {
            return@withLock AppResult.Failure(
                AppError.Storage(detail = "download_task_not_retryable"),
            )
        }
        val retried = task.copy(
            status = ArchiveDownloadStatus.QUEUED,
            downloadedBytes = 0L,
            totalBytes = null,
            errorCode = null,
            importedTaskId = null,
            updatedAt = clock.nowEpochMillis(),
        )
        publish(_tasks.value.map { if (it.id == taskId) retried else it })
        jobs[taskId] = scope.launch { workerGate.withLock { execute(taskId) } }
        AppResult.Success(retried)
    }

    override fun dismiss(taskId: String) {
        val task = _tasks.value.firstOrNull { it.id == taskId } ?: return
        if (task.status.isActive) return
        publish(_tasks.value.filterNot { it.id == taskId })
    }

    private suspend fun execute(taskId: String) {
        val task = _tasks.value.firstOrNull { it.id == taskId } ?: return
        if (!task.status.isActive || task.status == ArchiveDownloadStatus.CANCELED) return
        val tempFile = tempFile(taskId)
        try {
            when (val duplicate = repository.findCompletedImportBySourceGid(task.gid)) {
                is AppResult.Failure -> {
                    fail(taskId, DownloadErrors.ARCHIVE_REQUEST_FAILED)
                    return
                }
                is AppResult.Success -> if (duplicate.value != null) {
                    fail(taskId, DownloadErrors.ARCHIVE_ALREADY_IMPORTED)
                    return
                }
            }
            if (!hasSpaceFor(task.optionSize)) {
                fail(taskId, DownloadErrors.ARCHIVE_INSUFFICIENT_SPACE)
                return
            }
            setStatus(taskId, ArchiveDownloadStatus.REQUESTING)
            val outcome = when (
                val response = remoteClient.requestArchive(
                    gid = task.gid,
                    token = task.token,
                    kind = task.optionKind,
                    optionKey = task.optionKey,
                    optionLabel = task.optionLabel,
                )
            ) {
                is AppResult.Failure -> {
                    fail(taskId, errorCodeFor(response.error))
                    return
                }
                is AppResult.Success -> response.value
            }
            val downloadUrl = awaitReadyUrl(taskId, task, outcome) ?: return
            setStatus(taskId, ArchiveDownloadStatus.DOWNLOADING)
            val downloadedBytes = when (
                val response = remoteClient.downloadArchive(downloadUrl, tempFile) { downloaded, total ->
                    onDownloadProgress(taskId, downloaded, total)
                }
            ) {
                is AppResult.Failure -> {
                    fail(taskId, errorCodeFor(response.error))
                    return
                }
                is AppResult.Success -> response.value
            }
            if (!hasSpaceForExtraction(downloadedBytes)) {
                fail(taskId, DownloadErrors.ARCHIVE_INSUFFICIENT_SPACE)
                return
            }
            setStatus(taskId, ArchiveDownloadStatus.EXTRACTING, downloadedBytes = downloadedBytes)
            val imported = when (
                val response = importer.importArchiveWithOptions(
                    displayName = archiveDisplayName(task.title),
                    openInput = { FileInputStream(tempFile) },
                    sourceGid = task.gid,
                    labelId = task.labelId,
                )
            ) {
                is AppResult.Failure -> {
                    fail(taskId, errorCodeFor(response.error))
                    return
                }
                is AppResult.Success -> response.value
            }
            complete(taskId, imported.id, downloadedBytes)
        } catch (e: CancellationException) {
            val current = _tasks.value.firstOrNull { it.id == taskId }
            if (current != null && current.status.isActive) {
                setTerminal(taskId, ArchiveDownloadStatus.CANCELED)
            }
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Archive task $taskId failed unexpectedly", e)
            fail(taskId, DownloadErrors.ARCHIVE_DOWNLOAD_FAILED)
        } finally {
            runCatching { if (tempFile.exists()) tempFile.delete() }
            lock.withLock { jobs.remove(taskId) }
        }
    }

    private suspend fun awaitReadyUrl(
        taskId: String,
        task: ArchiveDownloadTask,
        initial: ArchiveRequestOutcome,
    ): String? {
        var outcome = initial
        var attempts = 0
        var consecutiveFailures = 0
        while (true) {
            when (outcome) {
                is ArchiveRequestOutcome.Ready -> return outcome.downloadUrl
                ArchiveRequestOutcome.InsufficientFunds -> {
                    fail(taskId, DownloadErrors.ARCHIVE_INSUFFICIENT_FUNDS)
                    return null
                }
                ArchiveRequestOutcome.LinkExpired -> {
                    fail(taskId, DownloadErrors.ARCHIVE_LINK_EXPIRED)
                    return null
                }
                ArchiveRequestOutcome.HathUnavailable -> {
                    fail(taskId, DownloadErrors.ARCHIVE_HATH_UNAVAILABLE)
                    return null
                }
                is ArchiveRequestOutcome.Preparing,
                ArchiveRequestOutcome.Queued,
                -> {
                    val pollUrl = (outcome as? ArchiveRequestOutcome.Preparing)?.pollUrl
                    setStatus(taskId, ArchiveDownloadStatus.WAITING)
                    if (attempts >= maxPollAttempts) {
                        fail(taskId, DownloadErrors.ARCHIVE_NOT_READY)
                        return null
                    }
                    attempts += 1
                    delayMillis(pollIntervalMillis)
                    outcome = when (val check = remoteClient.checkArchive(task.gid, task.token, pollUrl)) {
                        is AppResult.Success -> {
                            consecutiveFailures = 0
                            check.value
                        }
                        is AppResult.Failure -> {
                            val error = check.error
                            if (error is AppError.Parse && error.pageType == "archive_request") {
                                if (pollUrl != null) {
                                    ArchiveRequestOutcome.Preparing(pollUrl)
                                } else {
                                    ArchiveRequestOutcome.Queued
                                }
                            } else if (error.retryable) {
                                consecutiveFailures += 1
                                if (consecutiveFailures > ArchiveDownloadRules.MAX_RETRYABLE_POLL_FAILURES) {
                                    fail(taskId, errorCodeFor(error))
                                    return null
                                }
                                if (pollUrl != null) {
                                    ArchiveRequestOutcome.Preparing(pollUrl)
                                } else {
                                    ArchiveRequestOutcome.Queued
                                }
                            } else {
                                fail(taskId, errorCodeFor(error))
                                return null
                            }
                        }
                    }
                }
            }
        }
    }

    private fun onDownloadProgress(taskId: String, downloadedBytes: Long, totalBytes: Long?) {
        var changed = false
        _tasks.update { list ->
            list.map { task ->
                if (task.id == taskId && task.status == ArchiveDownloadStatus.DOWNLOADING) {
                    val nextTotal = totalBytes?.takeIf { it > 0 } ?: task.totalBytes
                    if (task.downloadedBytes != downloadedBytes || task.totalBytes != nextTotal) {
                        changed = true
                        task.copy(
                            downloadedBytes = downloadedBytes,
                            totalBytes = nextTotal,
                            updatedAt = clock.nowEpochMillis(),
                        )
                    } else {
                        task
                    }
                } else {
                    task
                }
            }
        }
        if (changed) notifier.update(_tasks.value)
    }

    private fun hasSpaceFor(optionSize: String?): Boolean =
        diskSpaceProbe.availableBytes(rootDir) >= ArchiveDownloadRules.requiredSpaceBytes(optionSize)

    private fun hasSpaceForExtraction(archiveBytes: Long): Boolean =
        diskSpaceProbe.availableBytes(rootDir) >= ArchiveDownloadRules.requiredExtractSpaceBytes(archiveBytes)

    private suspend fun setStatus(
        taskId: String,
        status: ArchiveDownloadStatus,
        downloadedBytes: Long? = null,
    ) {
        lock.withLock {
            publish(
                _tasks.value.map { task ->
                    if (task.id == taskId) {
                        task.copy(
                            status = status,
                            downloadedBytes = downloadedBytes ?: task.downloadedBytes,
                            updatedAt = clock.nowEpochMillis(),
                        )
                    } else {
                        task
                    }
                },
            )
        }
    }

    private suspend fun complete(taskId: String, importedTaskId: Long, downloadedBytes: Long) {
        lock.withLock {
            publish(
                _tasks.value.map { task ->
                    if (task.id == taskId) {
                        task.copy(
                            status = ArchiveDownloadStatus.COMPLETED,
                            importedTaskId = importedTaskId,
                            downloadedBytes = downloadedBytes,
                            errorCode = null,
                            updatedAt = clock.nowEpochMillis(),
                        )
                    } else {
                        task
                    }
                },
            )
        }
    }

    private suspend fun fail(taskId: String, errorCode: String) {
        setTerminal(taskId, ArchiveDownloadStatus.FAILED, errorCode = errorCode)
    }

    private suspend fun setTerminal(
        taskId: String,
        status: ArchiveDownloadStatus,
        errorCode: String? = null,
    ) {
        lock.withLock {
            val current = _tasks.value.firstOrNull { it.id == taskId } ?: return
            if (current.status.isTerminal) return
            publish(
                _tasks.value.map { task ->
                    if (task.id == taskId) {
                        task.copy(
                            status = status,
                            errorCode = errorCode,
                            updatedAt = clock.nowEpochMillis(),
                        )
                    } else {
                        task
                    }
                },
            )
        }
    }

    private fun publish(tasks: List<ArchiveDownloadTask>) {
        _tasks.value = tasks
        notifier.update(tasks)
    }

    private fun errorCodeFor(error: AppError): String = when (error) {
        is AppError.Storage -> error.detail?.takeIf { it.isNotBlank() } ?: DownloadErrors.ARCHIVE_DOWNLOAD_FAILED
        else -> error.messageKey
    }

    private fun tempFile(taskId: String): File = File(rootDir, "$TEMP_PREFIX$taskId.zip")

    private fun deleteTemp(taskId: String) {
        runCatching {
            val file = tempFile(taskId)
            if (file.exists()) file.delete()
        }
    }

    private fun cleanupStaleTempFiles() {
        runCatching {
            rootDir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.startsWith(TEMP_PREFIX) && file.name.endsWith(".zip")) {
                    file.delete()
                }
            }
        }
    }

    private fun archiveDisplayName(title: String): String {
        val clean = title.replace('/', '_').replace('\\', '_').trim().ifBlank { "archive" }
        val truncated = clean.take(DownloadTaskRules.MAX_TITLE_LENGTH)
        return "$truncated.zip"
    }

    private companion object {
        const val TAG = "EmakiDownload"
        const val TEMP_PREFIX = ".archive_"
        const val DEFAULT_POLL_INTERVAL_MILLIS = 5_000L
        const val DEFAULT_MAX_POLL_ATTEMPTS = 60
    }
}
