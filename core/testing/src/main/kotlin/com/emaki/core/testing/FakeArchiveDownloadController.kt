package com.emaki.core.testing

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.domain.download.ArchiveDownloadController
import com.emaki.domain.download.ArchiveDownloadRequest
import com.emaki.domain.download.ArchiveDownloadStartResult
import com.emaki.domain.download.ArchiveDownloadStatus
import com.emaki.domain.download.ArchiveDownloadTask
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class FakeArchiveDownloadController : ArchiveDownloadController {
    val tasksFlow = MutableStateFlow<List<ArchiveDownloadTask>>(emptyList())
    override val tasks: StateFlow<List<ArchiveDownloadTask>> = tasksFlow

    val startRequests = mutableListOf<ArchiveDownloadRequest>()
    val cancelCalls = mutableListOf<String>()
    val retryCalls = mutableListOf<String>()
    val dismissCalls = mutableListOf<String>()

    var onStart: (suspend (ArchiveDownloadRequest) -> AppResult<ArchiveDownloadStartResult>)? = null
    var onCancel: (suspend (String) -> AppResult<ArchiveDownloadTask>)? = null
    var onRetry: (suspend (String) -> AppResult<ArchiveDownloadTask>)? = null

    private var sequence = 0L

    override suspend fun start(request: ArchiveDownloadRequest): AppResult<ArchiveDownloadStartResult> {
        startRequests += request
        onStart?.let { return it(request) }
        val active = tasksFlow.value.firstOrNull { it.gid == request.gid && it.status.isActive }
        if (active != null) {
            return AppResult.Success(ArchiveDownloadStartResult(active, alreadyActive = true))
        }
        sequence += 1
        val task = ArchiveDownloadTask(
            id = "archive_${request.gid}_$sequence",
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
            createdAt = 1L,
            updatedAt = 1L,
        )
        tasksFlow.value = tasksFlow.value + task
        return AppResult.Success(ArchiveDownloadStartResult(task, alreadyActive = false))
    }

    override suspend fun cancel(taskId: String): AppResult<ArchiveDownloadTask> {
        cancelCalls += taskId
        onCancel?.let { return it(taskId) }
        val task = tasksFlow.value.firstOrNull { it.id == taskId }
            ?: return AppResult.Failure(AppError.Storage(detail = "download_task_missing"))
        val updated = task.copy(status = ArchiveDownloadStatus.CANCELED, updatedAt = 2L)
        tasksFlow.value = tasksFlow.value.map { if (it.id == taskId) updated else it }
        return AppResult.Success(updated)
    }

    override suspend fun retry(taskId: String): AppResult<ArchiveDownloadTask> {
        retryCalls += taskId
        onRetry?.let { return it(taskId) }
        val task = tasksFlow.value.firstOrNull { it.id == taskId }
            ?: return AppResult.Failure(AppError.Storage(detail = "download_task_missing"))
        val updated = task.copy(
            status = ArchiveDownloadStatus.QUEUED,
            errorCode = null,
            importedTaskId = null,
            downloadedBytes = 0L,
            totalBytes = null,
            updatedAt = 3L,
        )
        tasksFlow.value = tasksFlow.value.map { if (it.id == taskId) updated else it }
        return AppResult.Success(updated)
    }

    override fun dismiss(taskId: String) {
        dismissCalls += taskId
        tasksFlow.value = tasksFlow.value.filterNot { it.id == taskId }
    }
}
