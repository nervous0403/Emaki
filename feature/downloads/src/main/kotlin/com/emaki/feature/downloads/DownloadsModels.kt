package com.emaki.feature.downloads

import androidx.compose.runtime.Immutable
import com.emaki.core.common.result.AppError
import com.emaki.domain.download.DownloadLabel
import com.emaki.domain.download.DownloadPage
import com.emaki.domain.download.DownloadPageStatus
import com.emaki.domain.download.DownloadProgress
import com.emaki.domain.download.DownloadTask
import com.emaki.domain.download.DownloadTaskStatus

enum class DownloadStatusTab {
    ALL,
    ACTIVE,
    COMPLETED,
    FAILED,
}

enum class DownloadSort {
    QUEUE,
    NEWEST,
    TITLE,
    SIZE,
}

enum class LabelNameError {
    EMPTY,
    TOO_LONG,
    DUPLICATE,
}

enum class TaskTitleError {
    EMPTY,
    TOO_LONG,
}

@Immutable
data class DownloadListEntry(
    val task: DownloadTask,
    val progress: DownloadProgress,
    val label: DownloadLabel?,
)

object DownloadListFilter {
    fun tabOf(status: DownloadTaskStatus): DownloadStatusTab = when (status) {
        DownloadTaskStatus.QUEUED,
        DownloadTaskStatus.RESOLVING,
        DownloadTaskStatus.DOWNLOADING,
        DownloadTaskStatus.PAUSED,
        -> DownloadStatusTab.ACTIVE
        DownloadTaskStatus.COMPLETED -> DownloadStatusTab.COMPLETED
        DownloadTaskStatus.FAILED,
        DownloadTaskStatus.CANCELED,
        -> DownloadStatusTab.FAILED
    }

    fun isActive(status: DownloadTaskStatus): Boolean = tabOf(status) == DownloadStatusTab.ACTIVE

    fun matchesTab(status: DownloadTaskStatus, tab: DownloadStatusTab): Boolean =
        tab == DownloadStatusTab.ALL || tabOf(status) == tab

    fun matchesLabel(task: DownloadTask, labelId: Long?): Boolean =
        labelId == null || task.labelId == labelId

    fun matchesKeyword(task: DownloadTask, labelName: String?, keyword: String): Boolean {
        val query = keyword.trim()
        if (query.isEmpty()) return true
        return task.title.contains(query, ignoreCase = true) ||
            task.titleJpn?.contains(query, ignoreCase = true) == true ||
            task.uploader?.contains(query, ignoreCase = true) == true ||
            task.tags.any { it.contains(query, ignoreCase = true) } ||
            labelName?.contains(query, ignoreCase = true) == true
    }

    fun filter(
        entries: List<DownloadListEntry>,
        labelId: Long?,
        keyword: String,
    ): List<DownloadListEntry> = entries.filter { entry ->
        matchesLabel(entry.task, labelId) &&
            matchesKeyword(entry.task, entry.label?.name, keyword)
    }

    fun tabCounts(entries: List<DownloadListEntry>): Map<DownloadStatusTab, Int> {
        val counts = mutableMapOf(
            DownloadStatusTab.ALL to entries.size,
            DownloadStatusTab.ACTIVE to 0,
            DownloadStatusTab.COMPLETED to 0,
            DownloadStatusTab.FAILED to 0,
        )
        entries.forEach { entry ->
            val tab = tabOf(entry.task.status)
            counts[tab] = (counts[tab] ?: 0) + 1
        }
        return counts
    }

    fun applySort(entries: List<DownloadListEntry>, sort: DownloadSort): List<DownloadListEntry> =
        when (sort) {
            DownloadSort.QUEUE -> entries
            DownloadSort.NEWEST -> entries.sortedWith(
                compareByDescending<DownloadListEntry> { it.task.createdAt }.thenBy { it.task.id },
            )
            DownloadSort.TITLE -> entries.sortedWith(
                compareBy(String.CASE_INSENSITIVE_ORDER) { it.task.title },
            )
            DownloadSort.SIZE -> entries.sortedWith(
                compareByDescending<DownloadListEntry> { it.progress.doneBytes }
                    .thenByDescending { it.task.createdAt },
            )
        }

    fun visible(
        entries: List<DownloadListEntry>,
        tab: DownloadStatusTab,
        sort: DownloadSort,
    ): List<DownloadListEntry> = applySort(entries.filter { matchesTab(it.task.status, tab) }, sort)
}

object DownloadReorder {
    fun move(ids: List<Long>, from: Int, to: Int): List<Long> {
        if (from == to || from !in ids.indices || to !in ids.indices) return ids
        return ids.toMutableList().apply { add(to, removeAt(from)) }
    }
}

@Immutable
data class DownloadPageItem(
    val pageIndex: Int,
    val pageNumber: Int,
    val status: DownloadPageStatus,
    val filePath: String? = null,
    val sizeBytes: Long? = null,
    val errorMessage: String? = null,
) {
    val retryable: Boolean get() = status == DownloadPageStatus.FAILED
}

/** Pure presentation helpers for the Expanded task detail pane (page grid, info card, offline read). */
object DownloadDetailPresenter {
    /**
     * Page cells for the detail grid: persisted page rows win; when the task has not resolved
     * its pages yet (or has no rows), `pageCount` PENDING placeholders are shown instead.
     */
    fun pageItems(task: DownloadTask, pages: List<DownloadPage>): List<DownloadPageItem> {
        if (pages.isNotEmpty()) {
            return pages.sortedBy { it.pageIndex }.map { page ->
                DownloadPageItem(
                    pageIndex = page.pageIndex,
                    pageNumber = page.pageIndex + 1,
                    status = page.status,
                    filePath = page.filePath,
                    sizeBytes = page.sizeBytes,
                    errorMessage = page.errorMessage,
                )
            }
        }
        return (0 until task.pageCount.coerceAtLeast(0)).map { index ->
            DownloadPageItem(
                pageIndex = index,
                pageNumber = index + 1,
                status = DownloadPageStatus.PENDING,
            )
        }
    }

    /** Reading is offered for completed tasks and for unfinished tasks with at least one downloaded page. */
    fun canRead(task: DownloadTask, progress: DownloadProgress): Boolean =
        task.status == DownloadTaskStatus.COMPLETED || progress.donePages > 0

    /** Downloaded page files in page order, ready for sharing. */
    fun shareableFiles(pages: List<DownloadPage>): List<String> =
        pages.filter { it.status == DownloadPageStatus.DONE }
            .sortedBy { it.pageIndex }
            .mapNotNull { it.filePath?.takeIf { path -> path.isNotBlank() } }

    /** Persisted save location (directory of the first downloaded page when `saveDir` is empty). */
    fun saveLocation(task: DownloadTask, pages: List<DownloadPage>): String? =
        task.saveDir?.takeIf { it.isNotBlank() }
            ?: parentDirectory(shareableFiles(pages).firstOrNull())

    private fun parentDirectory(path: String?): String? {
        val value = path?.trim().orEmpty()
        if (value.isEmpty()) return null
        val index = maxOf(value.lastIndexOf('/'), value.lastIndexOf('\\'))
        if (index <= 0) return null
        return value.substring(0, index).takeIf { it.isNotBlank() }
    }

    fun elapsedMillis(task: DownloadTask, now: Long): Long? {
        val start = task.createdAt
        if (start <= 0L) return null
        val end = when (task.status) {
            DownloadTaskStatus.COMPLETED -> task.completedAt ?: task.updatedAt
            DownloadTaskStatus.FAILED,
            DownloadTaskStatus.CANCELED,
            DownloadTaskStatus.PAUSED,
            -> task.updatedAt
            else -> now
        }.let { if (it <= 0L) now else it }
        if (end < start) return null
        return end - start
    }

    /** Average throughput derived from persisted bytes and elapsed time (no instantaneous speed). */
    fun averageBytesPerSecond(task: DownloadTask, progress: DownloadProgress, now: Long): Long? {
        if (progress.doneBytes <= 0L) return null
        val elapsed = elapsedMillis(task, now) ?: return null
        if (elapsed <= 0L) return null
        return progress.doneBytes * 1000L / elapsed
    }
}

@Immutable
data class LabelManagerState(
    val creating: Boolean = false,
    val editingLabelId: Long? = null,
    val draft: String = "",
    val error: LabelNameError? = null,
    val submitting: Boolean = false,
    val submitError: AppError? = null,
    val deleteConfirmLabelId: Long? = null,
) {
    val editorActive: Boolean
        get() = creating || editingLabelId != null
}

@Immutable
data class TaskRenameDialogState(
    val taskId: Long,
    val originalTitle: String,
    val draft: String,
    val error: TaskTitleError? = null,
    val submitting: Boolean = false,
    val serverError: AppError? = null,
)

sealed interface DownloadNotice {
    data class Started(val count: Int) : DownloadNotice
    data class Paused(val count: Int) : DownloadNotice
    data class Deleted(val count: Int) : DownloadNotice
    data class Moved(val count: Int, val labelName: String) : DownloadNotice
    data object Shuffled : DownloadNotice
    data object QueueReordered : DownloadNotice
    data object NoEligible : DownloadNotice
    data object NoQueuedTasks : DownloadNotice
    data class LabelCreated(val name: String) : DownloadNotice
    data class LabelRenamed(val name: String) : DownloadNotice
    data class LabelDeleted(val name: String, val movedTasks: Int) : DownloadNotice
    data class TaskRenamed(val title: String) : DownloadNotice
    data class Imported(val title: String, val pageCount: Int) : DownloadNotice
    data class ImportFailed(val error: AppError) : DownloadNotice
    data class FilesShared(val count: Int) : DownloadNotice
    data object ShareUnavailable : DownloadNotice
    data class StoragePath(val path: String) : DownloadNotice
    data class PageRetried(val pageNumber: Int) : DownloadNotice
    data object Stopped : DownloadNotice
    data object NotificationPermissionDenied : DownloadNotice
    data class ActionFailed(val error: AppError) : DownloadNotice

    val isError: Boolean
        get() = this is ActionFailed || this is ImportFailed
}

@Immutable
data class DownloadsUiState(
    val tasks: List<DownloadTask> = emptyList(),
    val progress: Map<Long, DownloadProgress> = emptyMap(),
    val labels: List<DownloadLabel> = emptyList(),
    val entries: List<DownloadListEntry> = emptyList(),
    val tabCounts: Map<DownloadStatusTab, Int> = emptyMap(),
    val labelCounts: Map<Long, Int> = emptyMap(),
    val activeCount: Int = 0,
    val completedCount: Int = 0,
    val usedBytes: Long = 0L,
    val selectedTab: DownloadStatusTab = DownloadStatusTab.ALL,
    val selectedLabelId: Long? = null,
    val keywordInput: String = "",
    val activeKeyword: String = "",
    val sort: DownloadSort = DownloadSort.NEWEST,
    val selectionMode: Boolean = false,
    val selectedTaskIds: Set<Long> = emptySet(),
    val focusedTaskId: Long? = null,
    val detailClosed: Boolean = false,
    val detailOpen: Boolean = false,
    val mutating: Boolean = false,
    val sortMenuOpen: Boolean = false,
    val moreOpen: Boolean = false,
    val labelManagerOpen: Boolean = false,
    val labelManager: LabelManagerState = LabelManagerState(),
    val moveDialogOpen: Boolean = false,
    val moveTargetLabelId: Long? = null,
    val deleteConfirmOpen: Boolean = false,
    val reorderOpen: Boolean = false,
    val reorderIds: List<Long> = emptyList(),
    val taskRename: TaskRenameDialogState? = null,
    val detailPages: List<DownloadPage> = emptyList(),
    val singleDeleteTaskId: Long? = null,
    val importing: Boolean = false,
    val nowMillis: Long = 0L,
    val notice: DownloadNotice? = null,
) {
    val allSelected: Boolean
        get() = entries.isNotEmpty() && entries.all { it.task.id in selectedTaskIds }

    val filtering: Boolean
        get() = activeKeyword.isNotBlank() || selectedLabelId != null

    val hasTasks: Boolean
        get() = tasks.isNotEmpty()

    fun focusedEntry(): DownloadListEntry? =
        if (detailClosed) {
            null
        } else {
            entries.firstOrNull { it.task.id == focusedTaskId } ?: entries.firstOrNull()
        }

    fun openedDetailEntry(): DownloadListEntry? =
        if (detailOpen && !detailClosed) {
            entries.firstOrNull { it.task.id == focusedTaskId }
        } else {
            null
        }
}

data class DownloadsActions(
    val onOpenSort: () -> Unit = {},
    val onDismissSort: () -> Unit = {},
    val onSelectSort: (DownloadSort) -> Unit = {},
    val onOpenMore: () -> Unit = {},
    val onDismissMore: () -> Unit = {},
    val onSelectTab: (DownloadStatusTab) -> Unit = {},
    val onSelectLabel: (Long?) -> Unit = {},
    val onKeywordChange: (String) -> Unit = {},
    val onSearchSubmit: () -> Unit = {},
    val onSearchClear: () -> Unit = {},
    val onTaskClick: (DownloadTask) -> Unit = {},
    val onTaskActionClick: (DownloadTask) -> Unit = {},
    val onTaskLongPress: (DownloadTask) -> Unit = {},
    val onEnterSelection: () -> Unit = {},
    val onExitSelection: () -> Unit = {},
    val onSelectAll: () -> Unit = {},
    val onClearSelection: () -> Unit = {},
    val onStartSelected: () -> Unit = {},
    val onPauseSelected: () -> Unit = {},
    val onRequestDeleteSelected: () -> Unit = {},
    val onDismissDeleteConfirm: () -> Unit = {},
    val onConfirmDeleteSelected: () -> Unit = {},
    val onRequestMoveSelected: () -> Unit = {},
    val onDismissMove: () -> Unit = {},
    val onSelectMoveTarget: (Long) -> Unit = {},
    val onConfirmMoveSelected: () -> Unit = {},
    val onShuffleQueued: () -> Unit = {},
    val onOpenReorder: () -> Unit = {},
    val onCancelReorder: () -> Unit = {},
    val onMoveReorder: (Int, Int) -> Unit = { _, _ -> },
    val onConfirmReorder: () -> Unit = {},
    val onOpenLabelManager: () -> Unit = {},
    val onDismissLabelManager: () -> Unit = {},
    val onStartCreateLabel: () -> Unit = {},
    val onStartRenameLabel: (Long) -> Unit = {},
    val onLabelDraftChange: (String) -> Unit = {},
    val onCancelLabelEditor: () -> Unit = {},
    val onSubmitLabelEditor: () -> Unit = {},
    val onRequestDeleteLabel: (Long) -> Unit = {},
    val onDismissDeleteLabel: () -> Unit = {},
    val onConfirmDeleteLabel: () -> Unit = {},
    val onMoveLabelUp: (Long) -> Unit = {},
    val onMoveLabelDown: (Long) -> Unit = {},
    val onOpenRenameTask: (Long) -> Unit = {},
    val onTaskRenameDraftChange: (String) -> Unit = {},
    val onDismissTaskRename: () -> Unit = {},
    val onSubmitTaskRename: () -> Unit = {},
    val onOpenGallery: (DownloadTask) -> Unit = {},
    val onDetailBack: () -> Unit = {},
    val onDetailOpenReader: (DownloadTask) -> Unit = {},
    val onDetailOpenReaderAtPage: (DownloadTask, Int) -> Unit = { _, _ -> },
    val onDetailStop: (DownloadTask) -> Unit = {},
    val onDetailOpenDirectory: (DownloadTask) -> Unit = {},
    val onDetailShare: (DownloadTask) -> Unit = {},
    val onDetailDelete: (DownloadTask) -> Unit = {},
    val onDetailRetryPage: (Long, Int) -> Unit = { _, _ -> },
    val onDismissSingleDelete: () -> Unit = {},
    val onConfirmSingleDelete: () -> Unit = {},
    val onOpenImport: () -> Unit = {},
    val onDismissNotice: () -> Unit = {},
)
