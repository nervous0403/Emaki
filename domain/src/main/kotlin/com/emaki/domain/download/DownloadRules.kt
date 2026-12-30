package com.emaki.domain.download

import kotlin.random.Random

object DownloadLabelRules {
    const val DEFAULT_LABEL_ID = 1L
    const val MAX_NAME_LENGTH = 20

    fun normalizeName(raw: String): String = raw.trim()

    fun isValidName(raw: String): Boolean {
        val name = normalizeName(raw)
        return name.isNotEmpty() && name.length <= MAX_NAME_LENGTH
    }

    /** The built-in default label is protected from deletion and rename. */
    fun canDelete(label: DownloadLabel): Boolean = !label.isDefault

    fun canRename(label: DownloadLabel): Boolean = !label.isDefault

    /**
     * Applies [requestedOrder] to custom labels only; built-in default labels stay at the front
     * in their original relative order. Unknown/duplicate ids are ignored and custom labels
     * missing from the request keep their previous relative order.
     */
    fun reorderLabels(current: List<DownloadLabel>, requestedOrder: List<Long>): List<Long> {
        if (current.isEmpty()) return emptyList()
        val defaultIds = current.filter { it.isDefault }.map { it.id }
        val customIds = current.filterNot { it.isDefault }.map { it.id }
        val customSet = customIds.toSet()
        val desired = requestedOrder.filter { it in customSet }.distinct()
        val desiredSet = desired.toSet()
        return defaultIds + desired + customIds.filterNot { it in desiredSet }
    }
}

object DownloadTaskRules {
    const val MAX_TITLE_LENGTH = 120

    fun normalizeTitle(raw: String): String = raw.trim()

    fun isValidTitle(raw: String): Boolean {
        val title = normalizeTitle(raw)
        return title.isNotEmpty() && title.length <= MAX_TITLE_LENGTH
    }
}

object DownloadQueueRules {
    /**
     * Applies [requestedQueuedOrder] to the positions currently occupied by `QUEUED` tasks and
     * leaves every other task at its relative position. Unknown/duplicate ids are ignored and
     * queued tasks missing from the request keep their previous relative order.
     */
    fun reorderQueued(currentQueue: List<DownloadTask>, requestedQueuedOrder: List<Long>): List<Long> {
        if (currentQueue.isEmpty()) return emptyList()
        val queuedIds = currentQueue.filter { it.status == DownloadTaskStatus.QUEUED }.map { it.id }
        if (queuedIds.isEmpty()) return currentQueue.map { it.id }
        val queuedSet = queuedIds.toSet()
        val desired = requestedQueuedOrder.filter { it in queuedSet }.distinct()
        val desiredSet = desired.toSet()
        val completeQueued = desired + queuedIds.filterNot { it in desiredSet }
        var cursor = 0
        return currentQueue.map { task ->
            if (task.status == DownloadTaskStatus.QUEUED) completeQueued[cursor++] else task.id
        }
    }

    fun shuffledQueued(currentQueue: List<DownloadTask>, random: Random): List<Long> {
        val queuedIds = currentQueue.filter { it.status == DownloadTaskStatus.QUEUED }.map { it.id }
        return reorderQueued(currentQueue, queuedIds.shuffled(random))
    }
}

/** File/row cleanup policy: pause keeps files, cancel resets the task, delete removes the row. */
data class DownloadCleanupPlan(
    val deleteFiles: List<String>,
    val resetPages: Boolean,
    val deleteTaskRow: Boolean,
)

object DownloadCleanupPolicy {
    fun plan(scope: DownloadCleanupScope, pages: List<DownloadPage>): DownloadCleanupPlan {
        val files = pages.mapNotNull { it.filePath }.filter { it.isNotBlank() }.distinct()
        return when (scope) {
            DownloadCleanupScope.CANCEL -> DownloadCleanupPlan(
                deleteFiles = files,
                resetPages = true,
                deleteTaskRow = false,
            )
            DownloadCleanupScope.DELETE -> DownloadCleanupPlan(
                deleteFiles = files,
                resetPages = false,
                deleteTaskRow = true,
            )
        }
    }
}

fun interface DownloadFileCleaner {
    suspend fun deleteFiles(paths: List<String>)
}

data class DownloadFileFacts(
    val exists: Boolean,
    val sizeBytes: Long? = null,
)

fun interface DownloadFileProbe {
    fun inspect(paths: List<String>): Map<String, DownloadFileFacts>
}
