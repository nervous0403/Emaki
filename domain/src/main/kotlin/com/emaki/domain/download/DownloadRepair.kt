package com.emaki.domain.download

data class DownloadRepairReport(
    val tasksCompletedToFailed: Int = 0,
    val tasksCompleted: Int = 0,
    val tasksRequeued: Int = 0,
    val pagesCorrectedDone: Int = 0,
    val pagesResetPending: Int = 0,
    val orphanPagesDeleted: Int = 0,
) {
    val changed: Boolean
        get() = tasksCompletedToFailed > 0 ||
            tasksCompleted > 0 ||
            tasksRequeued > 0 ||
            pagesCorrectedDone > 0 ||
            pagesResetPending > 0 ||
            orphanPagesDeleted > 0

    companion object {
        val EMPTY = DownloadRepairReport()
    }
}

data class DownloadTaskRepair(
    val taskId: Long,
    val status: DownloadTaskStatus,
    val errorMessage: String?,
    val retryCount: Int,
    val completedAt: Long?,
    val updatedAt: Long,
)

data class DownloadPageRepair(
    val pageId: Long,
    val taskId: Long,
    val pageIndex: Int,
    val status: DownloadPageStatus,
    val filePath: String?,
    val sizeBytes: Long?,
    val errorMessage: String?,
    val attemptCount: Int,
    val updatedAt: Long,
)

data class DownloadRepairPlan(
    val taskRepairs: List<DownloadTaskRepair>,
    val pageRepairs: List<DownloadPageRepair>,
    val orphanPageIds: List<Long>,
    val report: DownloadRepairReport,
)

/**
 * Pure startup reconciliation for persisted queue state against the filesystem:
 * - COMPLETED task with missing page files -> FAILED (retryable, retry count reset);
 * - page file present while the page is not DONE -> corrected to DONE with its size;
 * - DONE page whose file vanished -> back to PENDING; interrupted in-flight pages -> PENDING;
 * - active task whose pages are all DONE -> COMPLETED; interrupted RESOLVING/DOWNLOADING -> QUEUED;
 * - orphan page rows (missing parent task or out-of-range index) -> deleted.
 */
object DownloadRepairPlanner {
    fun plan(
        tasks: List<DownloadTask>,
        pages: List<DownloadPage>,
        fileFacts: Map<String, DownloadFileFacts>,
        now: Long,
    ): DownloadRepairPlan {
        val taskById = tasks.associateBy { it.id }
        val orphanIds = LinkedHashSet<Long>()
        pages.forEach { page ->
            val task = taskById[page.taskId]
            val outOfRange = task != null && task.pageCount > 0 && page.pageIndex >= task.pageCount
            if (task == null || page.pageIndex < 0 || outOfRange) {
                orphanIds += page.id
            }
        }
        val pagesByTask = pages
            .filterNot { it.id in orphanIds }
            .groupBy { it.taskId }

        val taskRepairs = mutableListOf<DownloadTaskRepair>()
        val pageRepairs = LinkedHashMap<Long, DownloadPageRepair>()
        var completedToFailed = 0
        var completed = 0
        var requeued = 0
        var correctedDone = 0
        var resetPending = 0

        fun recordPage(original: DownloadPage, updated: DownloadPage) {
            val changed = original.status != updated.status ||
                original.filePath != updated.filePath ||
                original.sizeBytes != updated.sizeBytes ||
                original.errorMessage != updated.errorMessage ||
                original.attemptCount != updated.attemptCount
            if (changed) {
                pageRepairs[updated.id] = DownloadPageRepair(
                    pageId = updated.id,
                    taskId = updated.taskId,
                    pageIndex = updated.pageIndex,
                    status = updated.status,
                    filePath = updated.filePath,
                    sizeBytes = updated.sizeBytes,
                    errorMessage = updated.errorMessage,
                    attemptCount = updated.attemptCount,
                    updatedAt = updated.updatedAt,
                )
            }
        }

        for (task in tasks) {
            if (task.status == DownloadTaskStatus.CANCELED) continue
            val working = pagesByTask[task.id].orEmpty().sortedBy { it.pageIndex }.toMutableList()

            fun applyPageEvent(index: Int, event: DownloadPageEvent): Boolean {
                val page = working[index]
                val transition = DownloadPageStateMachine.transition(
                    DownloadPageMachineState(page.status, page.attemptCount),
                    event,
                ) as? DownloadPageTransition.Accepted ?: return false
                val updated = page.applyTransition(transition, now)
                working[index] = updated
                recordPage(page, updated)
                return true
            }

            fun resetFailedPages(resetAttempts: Boolean) {
                for (index in working.indices) {
                    if (working[index].status != DownloadPageStatus.FAILED) continue
                    val event = if (resetAttempts) DownloadPageEvent.Reset else DownloadPageEvent.Retry
                    if (applyPageEvent(index, event)) resetPending += 1
                }
            }

            fun resetInFlightPages() {
                for (index in working.indices) {
                    if (working[index].status != DownloadPageStatus.DOWNLOADING) continue
                    if (applyPageEvent(index, DownloadPageEvent.Reset)) resetPending += 1
                }
            }

            fun resetPendingAttempts() {
                for (index in working.indices) {
                    val page = working[index]
                    if (page.status != DownloadPageStatus.PENDING) continue
                    if (page.attemptCount == 0 && page.errorMessage == null && page.filePath == null) continue
                    val updated = page.copy(
                        filePath = null,
                        sizeBytes = null,
                        errorMessage = null,
                        attemptCount = 0,
                        updatedAt = now,
                    )
                    working[index] = updated
                    recordPage(page, updated)
                    resetPending += 1
                }
            }

            fun resetAllPages() {
                for (index in working.indices) {
                    val page = working[index]
                    if (page.status == DownloadPageStatus.PENDING) {
                        if (page.attemptCount == 0 && page.errorMessage == null && page.filePath == null) {
                            continue
                        }
                        val updated = page.copy(
                            filePath = null,
                            sizeBytes = null,
                            errorMessage = null,
                            attemptCount = 0,
                            updatedAt = now,
                        )
                        working[index] = updated
                        recordPage(page, updated)
                        resetPending += 1
                    } else if (applyPageEvent(index, DownloadPageEvent.Reset)) {
                        resetPending += 1
                    }
                }
            }

            for (index in working.indices) {
                val page = working[index]
                val path = page.filePath
                val facts = path?.let { fileFacts[it] } ?: DownloadFileFacts(exists = false)
                when {
                    page.status == DownloadPageStatus.DONE && (path.isNullOrBlank() || !facts.exists) -> {
                        if (applyPageEvent(index, DownloadPageEvent.Reset)) resetPending += 1
                    }
                    page.status != DownloadPageStatus.DONE && !path.isNullOrBlank() && facts.exists -> {
                        val size = facts.sizeBytes ?: page.sizeBytes
                        if (applyPageEvent(index, DownloadPageEvent.ReconcileDone(path, size))) {
                            correctedDone += 1
                        }
                    }
                    page.status == DownloadPageStatus.DOWNLOADING -> {
                        if (applyPageEvent(index, DownloadPageEvent.Reset)) resetPending += 1
                    }
                }
            }

            val progress = DownloadProgress.from(task.pageCount, working)
            val expectedPages = maxOf(task.pageCount, working.size)
            val decision = when {
                task.status == DownloadTaskStatus.COMPLETED -> {
                    val missing = expectedPages > 0 &&
                        (working.size < expectedPages || working.any { it.status != DownloadPageStatus.DONE })
                    if (missing) DownloadTaskEvent.ReconcileMissingFiles() else null
                }
                progress.isComplete -> DownloadTaskEvent.ReconcileComplete
                task.status == DownloadTaskStatus.RESOLVING ||
                    task.status == DownloadTaskStatus.DOWNLOADING -> DownloadTaskEvent.ReconcileInterrupted
                else -> null
            } ?: continue

            val transition = DownloadTaskStateMachine.transition(
                DownloadTaskMachineState(task.status, task.retryCount),
                decision,
            ) as? DownloadTaskTransition.Accepted ?: continue

            var updatedTask = task.copy(
                status = transition.to.status,
                retryCount = transition.to.retryCount,
                updatedAt = now,
            )
            transition.effects.forEach { effect ->
                when (effect) {
                    is DownloadTaskEffect.SetErrorMessage ->
                        updatedTask = updatedTask.copy(errorMessage = effect.message)
                    DownloadTaskEffect.SetCompletedAt ->
                        updatedTask = updatedTask.copy(completedAt = now)
                    DownloadTaskEffect.ClearCompletedAt ->
                        updatedTask = updatedTask.copy(completedAt = null)
                    DownloadTaskEffect.ResetInFlightPages -> resetInFlightPages()
                    is DownloadTaskEffect.ResetFailedPages -> resetFailedPages(effect.resetAttempts)
                    DownloadTaskEffect.ResetPendingAttempts -> resetPendingAttempts()
                    DownloadTaskEffect.ResetAllPages -> resetAllPages()
                    is DownloadTaskEffect.CleanupFiles -> Unit
                }
            }

            val taskChanged = updatedTask.status != task.status ||
                updatedTask.errorMessage != task.errorMessage ||
                updatedTask.retryCount != task.retryCount ||
                updatedTask.completedAt != task.completedAt
            if (taskChanged) {
                taskRepairs += DownloadTaskRepair(
                    taskId = task.id,
                    status = updatedTask.status,
                    errorMessage = updatedTask.errorMessage,
                    retryCount = updatedTask.retryCount,
                    completedAt = updatedTask.completedAt,
                    updatedAt = updatedTask.updatedAt,
                )
            }
            when (decision) {
                is DownloadTaskEvent.ReconcileMissingFiles -> completedToFailed += 1
                DownloadTaskEvent.ReconcileComplete -> completed += 1
                DownloadTaskEvent.ReconcileInterrupted -> requeued += 1
                else -> Unit
            }
        }

        return DownloadRepairPlan(
            taskRepairs = taskRepairs,
            pageRepairs = pageRepairs.values.toList(),
            orphanPageIds = orphanIds.toList(),
            report = DownloadRepairReport(
                tasksCompletedToFailed = completedToFailed,
                tasksCompleted = completed,
                tasksRequeued = requeued,
                pagesCorrectedDone = correctedDone,
                pagesResetPending = resetPending,
                orphanPagesDeleted = orphanIds.size,
            ),
        )
    }
}

private fun DownloadPage.applyTransition(
    transition: DownloadPageTransition.Accepted,
    now: Long,
): DownloadPage {
    var updated = copy(
        status = transition.to.status,
        attemptCount = transition.to.attemptCount,
        updatedAt = now,
    )
    transition.effects.forEach { effect ->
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
