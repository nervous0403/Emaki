package com.emaki.data.repository

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.time.Clock
import com.emaki.core.common.time.SystemClock
import com.emaki.core.database.dao.DownloadDao
import com.emaki.core.database.dao.DownloadPageUrlUpdate
import com.emaki.core.database.dao.DownloadTaskWrite
import com.emaki.core.database.dao.LabelSortOrder
import com.emaki.core.database.dao.TaskSortOrder
import com.emaki.core.database.entity.DownloadLabelEntity
import com.emaki.core.database.entity.DownloadPageEntity
import com.emaki.core.database.entity.DownloadTaskEntity
import com.emaki.data.download.LocalDownloadFileCleaner
import com.emaki.data.download.LocalDownloadFileProbe
import com.emaki.data.mapper.JsonFields
import com.emaki.data.support.storageCall
import com.emaki.domain.download.DownloadCleanupPolicy
import com.emaki.domain.download.DownloadCleanupScope
import com.emaki.domain.download.DownloadDeleteResult
import com.emaki.domain.download.DownloadEnqueueResult
import com.emaki.domain.download.DownloadErrors
import com.emaki.domain.download.DownloadFileCleaner
import com.emaki.domain.download.DownloadFileProbe
import com.emaki.domain.download.DownloadImportRequest
import com.emaki.domain.download.ArchiveImportRules
import com.emaki.domain.download.DownloadLabel
import com.emaki.domain.download.DownloadLabelRules
import com.emaki.domain.download.DownloadPage
import com.emaki.domain.download.DownloadPageEffect
import com.emaki.domain.download.DownloadPageEvent
import com.emaki.domain.download.DownloadPageMachineState
import com.emaki.domain.download.DownloadPageRejection
import com.emaki.domain.download.DownloadPageSpec
import com.emaki.domain.download.DownloadPageStateMachine
import com.emaki.domain.download.DownloadPageStatus
import com.emaki.domain.download.DownloadPageTransition
import com.emaki.domain.download.DownloadPageUpdate
import com.emaki.domain.download.DownloadProgress
import com.emaki.domain.download.DownloadQueueRules
import com.emaki.domain.download.DownloadRejectionRecord
import com.emaki.domain.download.DownloadRejectionReason
import com.emaki.domain.download.DownloadRepairPlanner
import com.emaki.domain.download.DownloadRepairReport
import com.emaki.domain.download.DownloadRequest
import com.emaki.domain.download.DownloadRepository
import com.emaki.domain.download.DownloadStorageNaming
import com.emaki.domain.download.DownloadTask
import com.emaki.domain.download.DownloadTaskEffect
import com.emaki.domain.download.DownloadTaskEvent
import com.emaki.domain.download.DownloadTaskMachineState
import com.emaki.domain.download.DownloadTaskRules
import com.emaki.domain.download.DownloadTaskStateMachine
import com.emaki.domain.download.DownloadTaskStatus
import com.emaki.domain.download.DownloadTaskTransition
import com.emaki.domain.download.DownloadTaskUpdate
import com.emaki.domain.download.toRecord
import com.emaki.domain.gallery.GalleryCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

class DownloadRepositoryImpl(
    private val downloadDao: DownloadDao,
    private val clock: Clock = SystemClock,
    private val fileProbe: DownloadFileProbe = LocalDownloadFileProbe(),
    private val fileCleaner: DownloadFileCleaner = LocalDownloadFileCleaner(),
    private val rejectionRecorder: (DownloadRejectionRecord) -> Unit = {},
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val configuredDefaultLabelId: suspend () -> Long = { DownloadLabelRules.DEFAULT_LABEL_ID },
    private val storageRoot: File? = null,
) : DownloadRepository {
    override fun observeLabels(): Flow<List<DownloadLabel>> =
        downloadDao.observeLabels().map { rows ->
            rows.map { DownloadLabel(id = it.id, name = it.name, isDefault = it.isDefault) }
        }

    override fun observeTasks(): Flow<List<DownloadTask>> =
        downloadDao.observeTasks().map { rows -> rows.map { it.toDomain() } }

    override fun observeTask(taskId: Long): Flow<DownloadTask?> =
        downloadDao.observeTask(taskId).map { it?.toDomain() }

    override fun observePages(taskId: Long): Flow<List<DownloadPage>> =
        downloadDao.observePages(taskId).map { rows -> rows.map { it.toDomain() } }

    override fun observeProgress(taskId: Long): Flow<DownloadProgress> =
        combine(
            downloadDao.observeTask(taskId),
            downloadDao.observePages(taskId),
        ) { task, pages ->
            DownloadProgress.from(task?.pageCount ?: 0, pages.map { it.toDomain() })
        }

    override fun observeTaskProgress(): Flow<Map<Long, DownloadProgress>> =
        combine(
            downloadDao.observeTasks(),
            downloadDao.observeAllPageStats(),
        ) { tasks, stats ->
            val statsByTask = stats.associateBy { it.taskId }
            tasks.associate { task ->
                val row = statsByTask[task.id]
                task.id to DownloadProgress(
                    totalPages = maxOf(task.pageCount, row?.pageRows ?: 0),
                    donePages = row?.donePages ?: 0,
                    failedPages = row?.failedPages ?: 0,
                    pendingPages = row?.pendingPages ?: 0,
                    downloadingPages = row?.downloadingPages ?: 0,
                    doneBytes = row?.doneBytes ?: 0L,
                )
            }
        }

    override fun observeStatusCounts(): Flow<Map<DownloadTaskStatus, Int>> =
        downloadDao.observeStatusCounts().map { rows ->
            buildMap {
                rows.forEach { row ->
                    val status = DownloadTaskStatus.entries.firstOrNull { it.name == row.status } ?: return@forEach
                    put(status, row.taskCount)
                }
            }
        }

    override suspend fun enqueue(request: DownloadRequest): AppResult<DownloadEnqueueResult> =
        storageCall {
            downloadDao.findTask(request.gid, request.token)?.let { existing ->
                return@storageCall DownloadEnqueueResult(existing.id, alreadyQueued = true)
            }
            val labelId = resolveEnqueueLabelId(request.labelId)
            val now = clock.nowEpochMillis()
            val task = DownloadTaskEntity(
                gid = request.gid,
                token = request.token,
                title = request.title,
                titleJpn = request.titleJpn,
                category = request.category.name,
                uploader = request.uploader,
                postedAt = request.postedAt,
                thumbUrl = request.thumbUrl,
                tagsJson = JsonFields.encodeStringList(request.tags),
                pageCount = request.pageCount,
                totalBytes = request.totalBytes,
                labelId = labelId,
                labelIdsJson = JsonFields.encodeLongList(listOf(labelId)),
                status = DownloadTaskStatus.QUEUED.name,
                sortOrder = (downloadDao.maxSortOrder() ?: -1) + 1,
                saveDir = request.saveDir,
                createdAt = now,
                updatedAt = now,
            )
            val insertedId = downloadDao.enqueueTask(task, emptyList())
            if (insertedId == -1L) {
                val existing = downloadDao.findTask(request.gid, request.token)
                    ?: error("download_task_enqueue_failed")
                DownloadEnqueueResult(existing.id, alreadyQueued = true)
            } else {
                DownloadEnqueueResult(insertedId, alreadyQueued = false)
            }
        }

    override suspend fun getTask(taskId: Long): AppResult<DownloadTask?> =
        storageCall { downloadDao.getTask(taskId)?.toDomain() }

    override suspend fun getPages(taskId: Long): AppResult<List<DownloadPage>> =
        storageCall { downloadDao.getPages(taskId).map { it.toDomain() } }

    override suspend fun renameTask(taskId: Long, title: String): AppResult<DownloadTask> {
        val normalized = DownloadTaskRules.normalizeTitle(title)
        if (!DownloadTaskRules.isValidTitle(normalized)) {
            return AppResult.Failure(AppError.Storage(detail = DownloadErrors.TASK_INVALID_TITLE))
        }
        val taskResult = storageCall { downloadDao.getTask(taskId) }
        val entity = when (taskResult) {
            is AppResult.Failure -> return AppResult.Failure(taskResult.error)
            is AppResult.Success -> taskResult.value
        } ?: return AppResult.Failure(AppError.Storage(detail = DownloadErrors.TASK_MISSING))
        return storageCall {
            val now = clock.nowEpochMillis()
            val updated = downloadDao.renameTaskTitle(taskId, normalized, now)
            if (updated != 1) error("download_task_missing")
            entity.copy(title = normalized, updatedAt = now).toDomain()
        }
    }

    override suspend fun createLabel(name: String): AppResult<DownloadLabel> {
        val normalized = DownloadLabelRules.normalizeName(name)
        if (!DownloadLabelRules.isValidName(normalized)) {
            return AppResult.Failure(AppError.Storage(detail = DownloadErrors.LABEL_INVALID_NAME))
        }
        val labelsResult = storageCall { downloadDao.getLabels() }
        val labels = when (labelsResult) {
            is AppResult.Failure -> return AppResult.Failure(labelsResult.error)
            is AppResult.Success -> labelsResult.value
        }
        if (labels.any { it.name == normalized }) {
            return AppResult.Failure(AppError.Storage(detail = DownloadErrors.LABEL_DUPLICATE))
        }
        return storageCall {
            val sortOrder = (downloadDao.maxLabelSortOrder() ?: -1) + 1
            val id = downloadDao.insertLabel(
                DownloadLabelEntity(
                    name = normalized,
                    isDefault = false,
                    sortOrder = sortOrder,
                    createdAt = clock.nowEpochMillis(),
                ),
            )
            DownloadLabel(id = id, name = normalized, isDefault = false)
        }
    }

    override suspend fun renameLabel(labelId: Long, name: String): AppResult<DownloadLabel> {
        val normalized = DownloadLabelRules.normalizeName(name)
        if (!DownloadLabelRules.isValidName(normalized)) {
            return AppResult.Failure(AppError.Storage(detail = DownloadErrors.LABEL_INVALID_NAME))
        }
        val labelsResult = storageCall { downloadDao.getLabels() }
        val labels = when (labelsResult) {
            is AppResult.Failure -> return AppResult.Failure(labelsResult.error)
            is AppResult.Success -> labelsResult.value
        }
        val target = labels.firstOrNull { it.id == labelId }
            ?: return AppResult.Failure(AppError.Storage(detail = DownloadErrors.LABEL_MISSING))
        if (!DownloadLabelRules.canRename(DownloadLabel(id = target.id, name = target.name, isDefault = target.isDefault))) {
            return AppResult.Failure(AppError.Storage(detail = DownloadErrors.LABEL_PROTECTED))
        }
        if (labels.any { it.id != labelId && it.name == normalized }) {
            return AppResult.Failure(AppError.Storage(detail = DownloadErrors.LABEL_DUPLICATE))
        }
        return storageCall {
            val updated = downloadDao.renameLabel(labelId, normalized)
            if (updated != 1) error("download_label_missing")
            DownloadLabel(id = labelId, name = normalized, isDefault = false)
        }
    }

    override suspend fun reorderLabels(orderedLabelIds: List<Long>): AppResult<List<Long>> = storageCall {
        val current = downloadDao.getLabels().map {
            DownloadLabel(id = it.id, name = it.name, isDefault = it.isDefault)
        }
        if (current.isEmpty()) return@storageCall emptyList()
        val order = DownloadLabelRules.reorderLabels(current, orderedLabelIds)
        downloadDao.applyLabelSortOrders(
            order.mapIndexed { index, labelId -> LabelSortOrder(labelId, index) },
        )
        order
    }

    override suspend fun nextTask(): AppResult<DownloadTask?> =
        storageCall { downloadDao.nextTaskByStatus(DownloadTaskStatus.QUEUED.name)?.toDomain() }

    override suspend fun nextRunnableTask(excludeIds: Set<Long>): AppResult<DownloadTask?> = storageCall {
        // Two primary-key-bounded LIMIT 1 lookups replace a full observeTasks() read per pick.
        val excluded = excludeIds.toList()
        val inFlight = if (excluded.isEmpty()) {
            downloadDao.nextTaskByStatus(DownloadTaskStatus.DOWNLOADING.name)
        } else {
            downloadDao.nextTaskByStatusExcluding(DownloadTaskStatus.DOWNLOADING.name, excluded)
        }
        val entity = inFlight ?: if (excluded.isEmpty()) {
            downloadDao.nextTaskByStatus(DownloadTaskStatus.QUEUED.name)
        } else {
            downloadDao.nextTaskByStatusExcluding(DownloadTaskStatus.QUEUED.name, excluded)
        }
        entity?.toDomain()
    }

    override suspend fun transitionTask(
        taskId: Long,
        event: DownloadTaskEvent,
    ): AppResult<DownloadTaskUpdate> = storageCall {
        val entity = downloadDao.getTask(taskId) ?: error("download_task_not_found")
        val prepared = prepareTaskTransition(taskId, entity, event, clock.nowEpochMillis())
        if (prepared.write != null) {
            downloadDao.applyTaskWrites(listOf(prepared.write))
        }
        deleteFiles(prepared.cleanupFiles)
        prepared.update
    }

    override suspend fun transitionTasks(
        taskIds: List<Long>,
        event: DownloadTaskEvent,
    ): AppResult<List<DownloadTaskUpdate>> = storageCall {
        val uniqueIds = taskIds.distinct()
        if (uniqueIds.isEmpty()) return@storageCall emptyList()
        val entitiesById = downloadDao.getTasksByIds(uniqueIds).associateBy { it.id }
        val now = clock.nowEpochMillis()
        val prepared = uniqueIds.mapNotNull { id ->
            entitiesById[id]?.let { entity -> prepareTaskTransition(id, entity, event, now) }
        }
        val writes = prepared.mapNotNull { it.write }
        if (writes.isNotEmpty()) {
            downloadDao.applyTaskWrites(writes)
        }
        deleteFiles(prepared.flatMap { it.cleanupFiles }.distinct())
        prepared.map { it.update }
    }

    override suspend fun resolveTaskPages(
        taskId: Long,
        pages: List<DownloadPageSpec>,
    ): AppResult<DownloadTaskUpdate> = storageCall {
        require(pages.map { it.pageIndex }.toSet().size == pages.size) { "duplicate_page_index" }
        val entity = downloadDao.getTask(taskId) ?: error("download_task_not_found")
        val transition = DownloadTaskStateMachine.transition(
            DownloadTaskMachineState(entity.toDomainTaskStatus(), entity.retryCount),
            DownloadTaskEvent.Resolved,
        )
        if (transition is DownloadTaskTransition.Rejected) {
            rejectionRecorder(transition.rejection.toRecord(taskId))
            return@storageCall DownloadTaskUpdate.Rejected(transition.rejection)
        }
        val accepted = transition as DownloadTaskTransition.Accepted
        val now = clock.nowEpochMillis()
        val build = buildTaskTransition(entity, accepted, now)
        val newPageCount = if (pages.isNotEmpty()) {
            maxOf(pages.size, pages.maxOf { it.pageIndex } + 1)
        } else {
            entity.pageCount
        }
        val updatedTask = build.entity.copy(pageCount = newPageCount)
        val existingPages = downloadDao.getPages(taskId)
        val existingByIndex = existingPages.associateBy { it.pageIndex }
        val newPages = mutableListOf<DownloadPageEntity>()
        val urlUpdates = mutableListOf<DownloadPageUrlUpdate>()
        pages.forEach { spec ->
            val existing = existingByIndex[spec.pageIndex]
            if (existing == null) {
                newPages += DownloadPageEntity(
                    taskId = taskId,
                    pageIndex = spec.pageIndex,
                    pageUrl = spec.pageUrl,
                    imageUrl = spec.imageUrl,
                    status = DownloadPageStatus.PENDING.name,
                    updatedAt = now,
                )
            } else if (existing.pageUrl != spec.pageUrl || existing.imageUrl != spec.imageUrl) {
                urlUpdates += DownloadPageUrlUpdate(
                    taskId = taskId,
                    pageIndex = spec.pageIndex,
                    pageUrl = spec.pageUrl,
                    imageUrl = spec.imageUrl,
                    updatedAt = now,
                )
            }
        }
        val deleteIds = if (pages.isNotEmpty()) {
            existingPages.filter { it.pageIndex >= newPageCount }.map { it.id }
        } else {
            emptyList()
        }
        downloadDao.applyResolvedTask(updatedTask, newPages, urlUpdates, deleteIds)
        DownloadTaskUpdate.Applied(updatedTask.toDomain(), accepted.effects)
    }

    override suspend fun startPage(taskId: Long, pageIndex: Int): AppResult<DownloadPageUpdate> =
        storageCall {
            val taskEntity = downloadDao.getTask(taskId) ?: error("download_task_not_found")
            val pageEntity = downloadDao.getPage(taskId, pageIndex) ?: error("download_page_not_found")
            val event = DownloadPageEvent.Start
            if (taskEntity.status != DownloadTaskStatus.DOWNLOADING.name) {
                val rejection = DownloadPageRejection(
                    from = pageEntity.toDomainPageStatus(),
                    event = event,
                    reason = DownloadRejectionReason.ILLEGAL_TRANSITION,
                    detail = "${DownloadErrors.TASK_NOT_DOWNLOADING}: ${taskEntity.status}",
                )
                rejectionRecorder(rejection.toRecord(taskId, pageIndex))
                return@storageCall DownloadPageUpdate.Rejected(rejection)
            }
            val transition = DownloadPageStateMachine.transition(
                DownloadPageMachineState(pageEntity.toDomainPageStatus(), pageEntity.attemptCount),
                event,
            )
            if (transition is DownloadPageTransition.Rejected) {
                rejectionRecorder(transition.rejection.toRecord(taskId, pageIndex))
                return@storageCall DownloadPageUpdate.Rejected(transition.rejection)
            }
            val accepted = transition as DownloadPageTransition.Accepted
            val updated = applyPageTransition(pageEntity, accepted, clock.nowEpochMillis())
            check(downloadDao.applyPageAndTask(updated, null) == 1) { "download_page_update_failed" }
            DownloadPageUpdate.Applied(updated.toDomain(), taskEntity.toDomain(), accepted.effects)
        }

    override suspend fun completePage(
        taskId: Long,
        pageIndex: Int,
        filePath: String,
        sizeBytes: Long?,
    ): AppResult<DownloadPageUpdate> = storageCall {
        val taskEntity = downloadDao.getTask(taskId) ?: error("download_task_not_found")
        val pageEntity = downloadDao.getPage(taskId, pageIndex) ?: error("download_page_not_found")
        val now = clock.nowEpochMillis()
        val transition = DownloadPageStateMachine.transition(
            DownloadPageMachineState(pageEntity.toDomainPageStatus(), pageEntity.attemptCount),
            DownloadPageEvent.Complete(filePath, sizeBytes),
        )
        if (transition is DownloadPageTransition.Rejected) {
            rejectionRecorder(transition.rejection.toRecord(taskId, pageIndex))
            return@storageCall DownloadPageUpdate.Rejected(transition.rejection)
        }
        val accepted = transition as DownloadPageTransition.Accepted
        val updatedPage = applyPageTransition(pageEntity, accepted, now)
        var updatedTask: DownloadTaskEntity? = null
        var taskCompleted = false
        if (taskEntity.status == DownloadTaskStatus.DOWNLOADING.name) {
            val pagesAfter = downloadDao.getPages(taskId).map { page ->
                if (page.pageIndex == pageIndex) updatedPage else page
            }
            val progress = DownloadProgress.from(taskEntity.pageCount, pagesAfter.map { it.toDomain() })
            if (progress.isComplete) {
                val taskTransition = DownloadTaskStateMachine.transition(
                    DownloadTaskMachineState(taskEntity.toDomainTaskStatus(), taskEntity.retryCount),
                    DownloadTaskEvent.Complete,
                )
                if (taskTransition is DownloadTaskTransition.Accepted) {
                    updatedTask = buildTaskTransition(taskEntity, taskTransition, now).entity
                    taskCompleted = true
                }
            }
        }
        check(downloadDao.applyPageAndTask(updatedPage, updatedTask) == 1) {
            "download_page_update_failed"
        }
        DownloadPageUpdate.Applied(
            page = updatedPage.toDomain(),
            task = (updatedTask ?: taskEntity).toDomain(),
            effects = accepted.effects,
            taskCompleted = taskCompleted,
        )
    }

    override suspend fun failPage(
        taskId: Long,
        pageIndex: Int,
        reason: String,
    ): AppResult<DownloadPageUpdate> = storageCall {
        val taskEntity = downloadDao.getTask(taskId) ?: error("download_task_not_found")
        val pageEntity = downloadDao.getPage(taskId, pageIndex) ?: error("download_page_not_found")
        val transition = DownloadPageStateMachine.transition(
            DownloadPageMachineState(pageEntity.toDomainPageStatus(), pageEntity.attemptCount),
            DownloadPageEvent.Fail(reason),
        )
        if (transition is DownloadPageTransition.Rejected) {
            rejectionRecorder(transition.rejection.toRecord(taskId, pageIndex))
            return@storageCall DownloadPageUpdate.Rejected(transition.rejection)
        }
        val accepted = transition as DownloadPageTransition.Accepted
        val updated = applyPageTransition(pageEntity, accepted, clock.nowEpochMillis())
        check(downloadDao.applyPageAndTask(updated, null) == 1) { "download_page_update_failed" }
        DownloadPageUpdate.Applied(updated.toDomain(), taskEntity.toDomain(), accepted.effects)
    }

    override suspend fun resetPage(taskId: Long, pageIndex: Int): AppResult<DownloadPageUpdate> =
        storageCall {
            val taskEntity = downloadDao.getTask(taskId) ?: error("download_task_not_found")
            val pageEntity = downloadDao.getPage(taskId, pageIndex) ?: error("download_page_not_found")
            val transition = DownloadPageStateMachine.transition(
                DownloadPageMachineState(pageEntity.toDomainPageStatus(), pageEntity.attemptCount),
                DownloadPageEvent.Reset,
            )
            if (transition is DownloadPageTransition.Rejected) {
                rejectionRecorder(transition.rejection.toRecord(taskId, pageIndex))
                return@storageCall DownloadPageUpdate.Rejected(transition.rejection)
            }
            val accepted = transition as DownloadPageTransition.Accepted
            val updated = applyPageTransition(pageEntity, accepted, clock.nowEpochMillis())
            check(downloadDao.applyPageAndTask(updated, null) == 1) { "download_page_update_failed" }
            DownloadPageUpdate.Applied(updated.toDomain(), taskEntity.toDomain(), accepted.effects)
        }

    override suspend fun deleteTasks(taskIds: List<Long>): AppResult<DownloadDeleteResult> =
        storageCall {
            val uniqueIds = taskIds.distinct()
            if (uniqueIds.isEmpty()) return@storageCall DownloadDeleteResult(emptyList(), emptyList())
            val entities = downloadDao.getTasksByIds(uniqueIds).sortedBy { uniqueIds.indexOf(it.id) }
            if (entities.isEmpty()) return@storageCall DownloadDeleteResult(emptyList(), emptyList())
            val existingIds = entities.map { it.id }
            val pagesByTask = downloadDao.getPagesForTasks(existingIds).groupBy { it.taskId }
            val files = existingIds.flatMap { taskId ->
                DownloadCleanupPolicy.plan(
                    DownloadCleanupScope.DELETE,
                    pagesByTask[taskId].orEmpty().map { it.toDomain() },
                ).deleteFiles
            }.distinct()
            downloadDao.deleteTasks(existingIds)
            deleteFiles(files)
            DownloadDeleteResult(deletedTaskIds = existingIds, deletedFiles = files)
        }

    override suspend fun deleteLabel(labelId: Long): AppResult<Boolean> =
        storageCall {
            val label = downloadDao.getLabel(labelId) ?: return@storageCall false
            if (label.isDefault) return@storageCall false
            val now = clock.nowEpochMillis()
            downloadDao.getAllTasks().forEach { task ->
                val current = JsonFields.decodeLongList(task.labelIdsJson)
                    .ifEmpty { listOf(task.labelId) }
                    .toSet()
                if (labelId !in current) return@forEach
                val remaining = (current - labelId).ifEmpty {
                    setOf(DownloadLabelRules.DEFAULT_LABEL_ID)
                }
                val primary = when {
                    task.labelId != labelId && task.labelId in remaining -> task.labelId
                    DownloadLabelRules.DEFAULT_LABEL_ID in remaining ->
                        DownloadLabelRules.DEFAULT_LABEL_ID
                    else -> remaining.first()
                }
                downloadDao.setTaskLabels(
                    taskId = task.id,
                    labelId = primary,
                    labelIdsJson = JsonFields.encodeLongList(
                        if (primary in remaining) remaining else remaining + primary,
                    ),
                    updatedAt = now,
                )
            }
            downloadDao.deleteLabel(labelId)
        }

    override suspend fun moveTasksToLabel(
        taskIds: List<Long>,
        labelId: Long,
    ): AppResult<Int> {
        val labelResult = storageCall { downloadDao.getLabel(labelId) }
        val label = when (labelResult) {
            is AppResult.Failure -> return AppResult.Failure(labelResult.error)
            is AppResult.Success -> labelResult.value
        } ?: return AppResult.Failure(AppError.Storage(detail = "download_label_missing"))
        val uniqueIds = taskIds.distinct()
        if (uniqueIds.isEmpty()) return AppResult.Success(0)
        return storageCall {
            downloadDao.moveTasksToLabelByIdsWithAssignment(
                taskIds = uniqueIds,
                toLabelId = label.id,
                labelIdsJson = JsonFields.encodeLongList(listOf(label.id)),
                updatedAt = clock.nowEpochMillis(),
            )
        }
    }

    override suspend fun setTaskLabels(
        taskId: Long,
        labelIds: Set<Long>,
    ): AppResult<DownloadTask> {
        val labelsResult = storageCall { downloadDao.getLabels() }
        val labels = when (labelsResult) {
            is AppResult.Failure -> return AppResult.Failure(labelsResult.error)
            is AppResult.Success -> labelsResult.value
        }
        val selected = labels.filter { it.id in labelIds }.map { it.id }
        if (selected.isEmpty()) {
            return AppResult.Failure(AppError.Storage(detail = "download_label_missing"))
        }
        val taskResult = storageCall { downloadDao.getTask(taskId) }
        val task = when (taskResult) {
            is AppResult.Failure -> return AppResult.Failure(taskResult.error)
            is AppResult.Success -> taskResult.value
        } ?: return AppResult.Failure(AppError.Storage(detail = "download_task_missing"))
        return storageCall {
            val primary = if (task.labelId in selected) task.labelId else selected.first()
            val json = JsonFields.encodeLongList(selected)
            val now = clock.nowEpochMillis()
            downloadDao.setTaskLabels(taskId, primary, json, now)
            task.copy(labelId = primary, labelIdsJson = json, updatedAt = now).toDomain()
        }
    }

    override suspend fun reorderQueuedTasks(orderedTaskIds: List<Long>): AppResult<List<Long>> =
        storageCall {
            val current = downloadDao.getTasksInQueueOrder().map { it.toDomain() }
            if (current.isEmpty()) return@storageCall emptyList()
            val newOrder = DownloadQueueRules.reorderQueued(current, orderedTaskIds)
            downloadDao.applySortOrders(
                orders = newOrder.mapIndexed { index, taskId -> TaskSortOrder(taskId, index) },
                updatedAt = clock.nowEpochMillis(),
            )
            newOrder
        }

    override suspend fun importCompletedTask(request: DownloadImportRequest): AppResult<DownloadTask> {
        val title = DownloadTaskRules.normalizeTitle(request.title)
        if (!DownloadTaskRules.isValidTitle(title)) {
            return AppResult.Failure(AppError.Storage(detail = DownloadErrors.TASK_INVALID_TITLE))
        }
        if (request.pages.isEmpty() || request.pageCount <= 0) {
            return AppResult.Failure(AppError.Storage(detail = DownloadErrors.ARCHIVE_EMPTY))
        }
        val indices = request.pages.map { it.pageIndex }.sorted()
        if (indices != (0 until request.pageCount).toList()) {
            return AppResult.Failure(AppError.Storage(detail = DownloadErrors.IMPORT_INVALID_PAGES))
        }
        val totalBytes = request.totalBytes.takeIf { it > 0 } ?: request.pages.sumOf { it.sizeBytes }
        val sourceGid = request.sourceGid
        val duplicate = storageCall {
            if (sourceGid != null) {
                downloadDao.findCompletedBySourceGid(sourceGid)
            } else {
                downloadDao.findLocalImportFingerprint(
                    localGidBase = ArchiveImportRules.LOCAL_GID_BASE,
                    title = title,
                    pageCount = request.pageCount,
                    totalBytes = totalBytes,
                )
            }
        }
        when (duplicate) {
            is AppResult.Failure -> return duplicate
            is AppResult.Success -> if (duplicate.value != null) {
                return AppResult.Failure(AppError.Storage(detail = DownloadErrors.ARCHIVE_ALREADY_IMPORTED))
            }
        }
        val saved = storageCall {
            val labelId = resolveEnqueueLabelId(request.labelId)
            val now = clock.nowEpochMillis()
            val previousGid = downloadDao.maxGidAtLeast(ArchiveImportRules.LOCAL_GID_BASE)
                ?: (ArchiveImportRules.LOCAL_GID_BASE - 1)
            val gid = previousGid + 1
            val firstPagePath = request.pages.minByOrNull { it.pageIndex }?.filePath.orEmpty()
            val entity = DownloadTaskEntity(
                gid = gid,
                token = ArchiveImportRules.LOCAL_TOKEN_PREFIX + gid,
                title = title,
                titleJpn = request.titleJpn,
                category = GalleryCategory.UNKNOWN.name,
                uploader = request.uploader,
                thumbUrl = firstPagePath.takeIf { it.isNotBlank() },
                tagsJson = JsonFields.encodeStringList(request.tags),
                pageCount = request.pageCount,
                totalBytes = totalBytes,
                labelId = labelId,
                labelIdsJson = JsonFields.encodeLongList(listOf(labelId)),
                status = DownloadTaskStatus.COMPLETED.name,
                sortOrder = (downloadDao.maxSortOrder() ?: -1) + 1,
                saveDir = ArchiveImportRules.parentDirectory(firstPagePath),
                createdAt = now,
                updatedAt = now,
                completedAt = now,
                sourceGid = request.sourceGid,
            )
            val pages = request.pages.sortedBy { it.pageIndex }.map { page ->
                DownloadPageEntity(
                    taskId = 0L,
                    pageIndex = page.pageIndex,
                    filePath = page.filePath,
                    status = DownloadPageStatus.DONE.name,
                    sizeBytes = page.sizeBytes,
                    updatedAt = now,
                )
            }
            val insertedId = downloadDao.enqueueTask(entity, pages)
            if (insertedId == -1L) null else entity.copy(id = insertedId).toDomain()
        }
        return when (saved) {
            is AppResult.Failure -> saved
            is AppResult.Success -> saved.value?.let { AppResult.Success(it) }
                ?: AppResult.Failure(AppError.Storage(detail = DownloadErrors.IMPORT_FAILED))
        }
    }

    override suspend fun findCompletedImportBySourceGid(sourceGid: Long): AppResult<DownloadTask?> {
        if (sourceGid <= 0) return AppResult.Success(null)
        return storageCall { downloadDao.findCompletedBySourceGid(sourceGid)?.toDomain() }
    }

    /**
     * Requests that leave the label at its built-in default follow the user's configured default
     * download label; missing labels fall back to the seeded built-in default.
     */
    private suspend fun resolveEnqueueLabelId(requestedLabelId: Long): Long {
        val preferred = if (requestedLabelId == DownloadLabelRules.DEFAULT_LABEL_ID) {
            configuredDefaultLabelId().takeIf { it > 0 } ?: DownloadLabelRules.DEFAULT_LABEL_ID
        } else {
            requestedLabelId
        }
        return downloadDao.getLabel(preferred)?.id
            ?: downloadDao.getLabel(DownloadLabelEntity.DEFAULT_ID)?.id
            ?: error("default_download_label_missing")
    }

    override suspend fun migrateLegacyStorage(): AppResult<Int> = storageCall {
        val root = storageRoot ?: return@storageCall 0
        val taskEntities = downloadDao.getAllTasks()
        val pagesByTask = downloadDao.getAllPages().groupBy { it.taskId }
        val updatedTasks = mutableListOf<DownloadTaskEntity>()
        val updatedPages = mutableListOf<DownloadPageEntity>()
        withContext(ioDispatcher) {
            taskEntities.forEach { task ->
                if (task.status == DownloadTaskStatus.DOWNLOADING.name ||
                    task.status == DownloadTaskStatus.RESOLVING.name
                ) {
                    return@forEach
                }
                val legacyDir = File(root, "task_${task.id}")
                if (!legacyDir.isDirectory) return@forEach
                val targetDir = File(root, DownloadStorageNaming.folderName(task.id))
                if (targetDir.exists()) return@forEach
                val moved = runCatching {
                    if (legacyDir.renameTo(targetDir)) {
                        true
                    } else {
                        legacyDir.copyRecursively(targetDir, overwrite = false)
                        legacyDir.deleteRecursively()
                        targetDir.isDirectory
                    }
                }.getOrDefault(false)
                if (!moved) return@forEach
                val oldPrefix = legacyDir.absolutePath + File.separator
                val newPrefix = targetDir.absolutePath + File.separator
                pagesByTask[task.id].orEmpty().forEach { page ->
                    val path = page.filePath ?: return@forEach
                    if (path.startsWith(oldPrefix)) {
                        updatedPages += page.copy(filePath = newPrefix + path.removePrefix(oldPrefix))
                    }
                }
                val saveDir = task.saveDir
                if (saveDir != null && saveDir.startsWith(oldPrefix)) {
                    updatedTasks += task.copy(saveDir = newPrefix + saveDir.removePrefix(oldPrefix))
                } else if (saveDir == legacyDir.absolutePath) {
                    updatedTasks += task.copy(saveDir = targetDir.absolutePath)
                }
            }
        }
        if (updatedTasks.isNotEmpty() || updatedPages.isNotEmpty()) {
            downloadDao.applyRepair(updatedTasks, updatedPages, emptyList())
        }
        updatedPages.size
    }

    override suspend fun repairOnStartup(): AppResult<DownloadRepairReport> {
        migrateLegacyStorage()
        return storageCall {
        val taskEntities = downloadDao.getAllTasks()
        val pageEntities = downloadDao.getAllPages()
        val tasks = taskEntities.map { it.toDomain() }
        val pages = pageEntities.map { it.toDomain() }
        val paths = pages.mapNotNull { it.filePath }.filter { it.isNotBlank() }.distinct()
        val facts = if (paths.isEmpty()) {
            emptyMap()
        } else {
            withContext(ioDispatcher) { fileProbe.inspect(paths) }
        }
        val plan = DownloadRepairPlanner.plan(
            tasks = tasks,
            pages = pages,
            fileFacts = facts,
            now = clock.nowEpochMillis(),
        )
        if (!plan.report.changed) return@storageCall plan.report
        val taskEntitiesById = taskEntities.associateBy { it.id }
        val pageEntitiesById = pageEntities.associateBy { it.id }
        val updatedTasks = plan.taskRepairs.mapNotNull { repair ->
            taskEntitiesById[repair.taskId]?.copy(
                status = repair.status.name,
                errorMessage = repair.errorMessage,
                retryCount = repair.retryCount,
                completedAt = repair.completedAt,
                updatedAt = repair.updatedAt,
            )
        }
        val updatedPages = plan.pageRepairs.mapNotNull { repair ->
            pageEntitiesById[repair.pageId]?.copy(
                status = repair.status.name,
                filePath = repair.filePath,
                sizeBytes = repair.sizeBytes,
                errorMessage = repair.errorMessage,
                attemptCount = repair.attemptCount,
                updatedAt = repair.updatedAt,
            )
        }
        downloadDao.applyRepair(updatedTasks, updatedPages, plan.orphanPageIds)
        plan.report
        }
    }

    private suspend fun prepareTaskTransition(
        taskId: Long,
        entity: DownloadTaskEntity,
        event: DownloadTaskEvent,
        now: Long,
    ): PreparedTaskTransition {
        val transition = DownloadTaskStateMachine.transition(
            DownloadTaskMachineState(entity.toDomainTaskStatus(), entity.retryCount),
            event,
        )
        if (transition is DownloadTaskTransition.Rejected) {
            rejectionRecorder(transition.rejection.toRecord(taskId))
            return PreparedTaskTransition(
                update = DownloadTaskUpdate.Rejected(transition.rejection),
                write = null,
                cleanupFiles = emptyList(),
            )
        }
        val accepted = transition as DownloadTaskTransition.Accepted
        val build = buildTaskTransition(entity, accepted, now)
        val cleanupFiles = if (build.cleanupScopes.isEmpty()) {
            emptyList()
        } else {
            val pages = downloadDao.getPages(taskId).map { it.toDomain() }
            build.cleanupScopes.flatMap { scope ->
                DownloadCleanupPolicy.plan(scope, pages).deleteFiles
            }.distinct()
        }
        return PreparedTaskTransition(
            update = DownloadTaskUpdate.Applied(build.entity.toDomain(), accepted.effects),
            write = DownloadTaskWrite(
                task = build.entity,
                resetInFlightPages = build.resetInFlightPages,
                resetFailedPages = build.resetFailedPages,
                resetFailedPageAttempts = build.resetFailedPageAttempts,
                resetPendingPageAttempts = build.resetPendingPageAttempts,
                resetAllPages = build.resetAllPages,
                pageUpdatedAt = now,
            ),
            cleanupFiles = cleanupFiles,
        )
    }

    private fun buildTaskTransition(
        entity: DownloadTaskEntity,
        accepted: DownloadTaskTransition.Accepted,
        now: Long,
    ): TaskTransitionBuild {
        var updated = entity.copy(
            status = accepted.to.status.name,
            retryCount = accepted.to.retryCount,
            updatedAt = now,
        )
        var resetInFlight = false
        var resetFailed = false
        var resetFailedAttempts = false
        var resetPendingAttempts = false
        var resetAll = false
        var setCompletedAt = false
        var clearCompletedAt = false
        val cleanupScopes = mutableListOf<DownloadCleanupScope>()
        accepted.effects.forEach { effect ->
            when (effect) {
                is DownloadTaskEffect.SetErrorMessage ->
                    updated = updated.copy(errorMessage = effect.message)
                DownloadTaskEffect.SetCompletedAt -> setCompletedAt = true
                DownloadTaskEffect.ClearCompletedAt -> clearCompletedAt = true
                DownloadTaskEffect.ResetInFlightPages -> resetInFlight = true
                is DownloadTaskEffect.ResetFailedPages -> {
                    resetFailed = true
                    if (effect.resetAttempts) resetFailedAttempts = true
                }
                DownloadTaskEffect.ResetPendingAttempts -> resetPendingAttempts = true
                DownloadTaskEffect.ResetAllPages -> resetAll = true
                is DownloadTaskEffect.CleanupFiles -> cleanupScopes += effect.scope
            }
        }
        if (setCompletedAt) updated = updated.copy(completedAt = now)
        if (clearCompletedAt) updated = updated.copy(completedAt = null)
        return TaskTransitionBuild(
            entity = updated,
            resetInFlightPages = resetInFlight,
            resetFailedPages = resetFailed,
            resetFailedPageAttempts = resetFailedAttempts,
            resetPendingPageAttempts = resetPendingAttempts,
            resetAllPages = resetAll,
            cleanupScopes = cleanupScopes,
        )
    }

    private fun applyPageTransition(
        entity: DownloadPageEntity,
        accepted: DownloadPageTransition.Accepted,
        now: Long,
    ): DownloadPageEntity {
        var updated = entity.copy(
            status = accepted.to.status.name,
            attemptCount = accepted.to.attemptCount,
            updatedAt = now,
        )
        accepted.effects.forEach { effect ->
            when (effect) {
                is DownloadPageEffect.SetErrorMessage ->
                    updated = updated.copy(errorMessage = effect.message)
                is DownloadPageEffect.AttachFile ->
                    updated = updated.copy(filePath = effect.filePath, sizeBytes = effect.sizeBytes)
                DownloadPageEffect.ClearFile ->
                    updated = updated.copy(filePath = null, sizeBytes = null)
            }
        }
        return updated
    }

    private suspend fun deleteFiles(paths: List<String>) {
        if (paths.isEmpty()) return
        withContext(ioDispatcher) {
            try {
                fileCleaner.deleteFiles(paths)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // File cleanup is best-effort; orphan files are handled by later maintenance.
            }
        }
    }

    private data class PreparedTaskTransition(
        val update: DownloadTaskUpdate,
        val write: DownloadTaskWrite?,
        val cleanupFiles: List<String>,
    )

    private data class TaskTransitionBuild(
        val entity: DownloadTaskEntity,
        val resetInFlightPages: Boolean,
        val resetFailedPages: Boolean,
        val resetFailedPageAttempts: Boolean,
        val resetPendingPageAttempts: Boolean,
        val resetAllPages: Boolean,
        val cleanupScopes: List<DownloadCleanupScope>,
    )

    private fun DownloadTaskEntity.toDomain(): DownloadTask = DownloadTask(
        id = id,
        gid = gid,
        token = token,
        title = title,
        titleJpn = titleJpn,
        category = GalleryCategory.entries.firstOrNull { it.name == category } ?: GalleryCategory.UNKNOWN,
        uploader = uploader,
        postedAt = postedAt,
        thumbUrl = thumbUrl,
        tags = JsonFields.decodeStringList(tagsJson),
        pageCount = pageCount,
        totalBytes = totalBytes,
        labelId = labelId,
        labelIds = (JsonFields.decodeLongList(labelIdsJson) + labelId).toSet(),
        status = toDomainTaskStatus(),
        sortOrder = sortOrder,
        saveDir = saveDir,
        errorMessage = errorMessage,
        retryCount = retryCount,
        createdAt = createdAt,
        updatedAt = updatedAt,
        completedAt = completedAt,
        sourceGid = sourceGid,
    )

    private fun DownloadTaskEntity.toDomainTaskStatus(): DownloadTaskStatus =
        DownloadTaskStatus.entries.firstOrNull { it.name == status } ?: DownloadTaskStatus.FAILED

    private fun DownloadPageEntity.toDomain(): DownloadPage = DownloadPage(
        id = id,
        taskId = taskId,
        pageIndex = pageIndex,
        pageUrl = pageUrl,
        imageUrl = imageUrl,
        filePath = filePath,
        status = toDomainPageStatus(),
        sizeBytes = sizeBytes,
        errorMessage = errorMessage,
        attemptCount = attemptCount,
        updatedAt = updatedAt,
    )

    private fun DownloadPageEntity.toDomainPageStatus(): DownloadPageStatus =
        DownloadPageStatus.entries.firstOrNull { it.name == status } ?: DownloadPageStatus.PENDING
}
