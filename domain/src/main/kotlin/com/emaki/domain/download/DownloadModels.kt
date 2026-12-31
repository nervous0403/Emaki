package com.emaki.domain.download

import com.emaki.core.common.result.AppResult
import com.emaki.domain.gallery.GalleryCategory
import kotlinx.coroutines.flow.Flow

data class DownloadRequest(
    val gid: Long,
    val token: String,
    val title: String,
    val titleJpn: String? = null,
    val category: GalleryCategory = GalleryCategory.UNKNOWN,
    val uploader: String? = null,
    val postedAt: String? = null,
    val thumbUrl: String? = null,
    val pageCount: Int = 0,
    val totalBytes: Long? = null,
    val labelId: Long = 1L,
    val saveDir: String? = null,
    val tags: List<String> = emptyList(),
) {
    init {
        require(gid > 0) { "gid must be > 0" }
        require(token.isNotBlank()) { "token must not be blank" }
        require(title.isNotBlank()) { "title must not be blank" }
        require(pageCount >= 0) { "pageCount must be >= 0" }
        require(labelId > 0) { "labelId must be > 0" }
    }
}

data class DownloadEnqueueResult(
    val taskId: Long,
    val alreadyQueued: Boolean,
)

data class DownloadLabel(
    val id: Long,
    val name: String,
    val isDefault: Boolean = false,
)

enum class DownloadTaskStatus {
    QUEUED,
    RESOLVING,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELED,
}

enum class DownloadPageStatus {
    PENDING,
    DOWNLOADING,
    DONE,
    FAILED,
}

data class DownloadTask(
    val id: Long,
    val gid: Long,
    val token: String,
    val title: String,
    val titleJpn: String? = null,
    val category: GalleryCategory = GalleryCategory.UNKNOWN,
    val uploader: String? = null,
    val postedAt: String? = null,
    val thumbUrl: String? = null,
    val tags: List<String> = emptyList(),
    val pageCount: Int = 0,
    val totalBytes: Long? = null,
    val labelId: Long = DownloadLabelRules.DEFAULT_LABEL_ID,
    val labelIds: Set<Long> = setOf(labelId),
    val status: DownloadTaskStatus = DownloadTaskStatus.QUEUED,
    val sortOrder: Int = 0,
    val saveDir: String? = null,
    val errorMessage: String? = null,
    val retryCount: Int = 0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val completedAt: Long? = null,
    val sourceGid: Long? = null,
)

data class DownloadPage(
    val id: Long,
    val taskId: Long,
    val pageIndex: Int,
    val pageUrl: String? = null,
    val imageUrl: String? = null,
    val filePath: String? = null,
    val status: DownloadPageStatus = DownloadPageStatus.PENDING,
    val sizeBytes: Long? = null,
    val errorMessage: String? = null,
    val attemptCount: Int = 0,
    val updatedAt: Long = 0L,
)

/** Resolved page addresses handed to the queue when a task finishes its RESOLVING step. */
data class DownloadPageSpec(
    val pageIndex: Int,
    val pageUrl: String? = null,
    val imageUrl: String? = null,
) {
    init {
        require(pageIndex >= 0) { "pageIndex must be >= 0" }
    }
}

/** Progress is always derived from page rows; the queue never keeps a separate counter. */
data class DownloadProgress(
    val totalPages: Int,
    val donePages: Int,
    val failedPages: Int,
    val pendingPages: Int,
    val downloadingPages: Int,
    val doneBytes: Long,
) {
    val isComplete: Boolean
        get() = totalPages > 0 && donePages >= totalPages && failedPages == 0

    val fraction: Float
        get() = if (totalPages <= 0) 0f else donePages.coerceIn(0, totalPages).toFloat() / totalPages

    companion object {
        fun from(pageCount: Int, pages: List<DownloadPage>): DownloadProgress {
            val total = maxOf(pageCount, pages.size)
            var done = 0
            var failed = 0
            var pending = 0
            var downloading = 0
            var bytes = 0L
            pages.forEach { page ->
                when (page.status) {
                    DownloadPageStatus.PENDING -> pending += 1
                    DownloadPageStatus.DOWNLOADING -> downloading += 1
                    DownloadPageStatus.DONE -> {
                        done += 1
                        bytes += (page.sizeBytes ?: 0L).coerceAtLeast(0L)
                    }
                    DownloadPageStatus.FAILED -> failed += 1
                }
            }
            return DownloadProgress(
                totalPages = total,
                donePages = done,
                failedPages = failed,
                pendingPages = pending,
                downloadingPages = downloading,
                doneBytes = bytes,
            )
        }
    }
}

data class DownloadDeleteResult(
    val deletedTaskIds: List<Long>,
    val deletedFiles: List<String>,
)

/**
 * Download queue contract. E3-04 enqueues through [enqueue]; every state change after that goes
 * through the domain state machines exposed by [transitionTask]/[resolveTaskPages] and the page
 * operations. DAO writes are only reachable from the repository and the download engine.
 */
interface DownloadRepository {
    fun observeLabels(): Flow<List<DownloadLabel>>

    suspend fun enqueue(request: DownloadRequest): AppResult<DownloadEnqueueResult>

    fun observeTasks(): Flow<List<DownloadTask>>

    fun observeTask(taskId: Long): Flow<DownloadTask?>

    fun observePages(taskId: Long): Flow<List<DownloadPage>>

    fun observeProgress(taskId: Long): Flow<DownloadProgress>

    /** Progress for every task keyed by task id, aggregated from persisted page rows. */
    fun observeTaskProgress(): Flow<Map<Long, DownloadProgress>>

    /** Renames legacy `task_<id>` storage folders to short-UUID names and rewrites page paths. */
    suspend fun migrateLegacyStorage(): AppResult<Int> = AppResult.Success(0)

    fun observeStatusCounts(): Flow<Map<DownloadTaskStatus, Int>>

    suspend fun getTask(taskId: Long): AppResult<DownloadTask?>

    suspend fun getPages(taskId: Long): AppResult<List<DownloadPage>>

    /** Renames a task locally; only the task title changes, never the gallery identity. */
    suspend fun renameTask(taskId: Long, title: String): AppResult<DownloadTask>

    /** Creates a custom label after validating and normalizing its name. */
    suspend fun createLabel(name: String): AppResult<DownloadLabel>

    /** Renames a custom label; the built-in default label cannot be renamed. */
    suspend fun renameLabel(labelId: Long, name: String): AppResult<DownloadLabel>

    /** Reorders custom labels; built-in default labels stay first. */
    suspend fun reorderLabels(orderedLabelIds: List<Long>): AppResult<List<Long>>

    /** Next `QUEUED` task ordered by `sort_order`, then creation time and id. */
    suspend fun nextTask(): AppResult<DownloadTask?>

    /**
     * Next runnable task for the single-active-task queue without loading the whole task table:
     * an in-flight `DOWNLOADING` task to resume first, otherwise the head of the `QUEUED` queue
     * (ordered by `sort_order`, then creation time and id). Tasks in [excludeIds] (held by engine
     * control commands) are skipped at the query level.
     */
    suspend fun nextRunnableTask(excludeIds: Set<Long> = emptySet()): AppResult<DownloadTask?>

    suspend fun transitionTask(taskId: Long, event: DownloadTaskEvent): AppResult<DownloadTaskUpdate>

    /** Applies the same event to every existing task in [taskIds] inside one Room transaction. */
    suspend fun transitionTasks(taskIds: List<Long>, event: DownloadTaskEvent): AppResult<List<DownloadTaskUpdate>>

    /** Persists resolved page addresses and moves the task from RESOLVING to DOWNLOADING. */
    suspend fun resolveTaskPages(taskId: Long, pages: List<DownloadPageSpec>): AppResult<DownloadTaskUpdate>

    suspend fun startPage(taskId: Long, pageIndex: Int): AppResult<DownloadPageUpdate>

    suspend fun completePage(
        taskId: Long,
        pageIndex: Int,
        filePath: String,
        sizeBytes: Long? = null,
    ): AppResult<DownloadPageUpdate>

    suspend fun failPage(taskId: Long, pageIndex: Int, reason: String): AppResult<DownloadPageUpdate>

    suspend fun resetPage(taskId: Long, pageIndex: Int): AppResult<DownloadPageUpdate>

    suspend fun deleteTasks(taskIds: List<Long>): AppResult<DownloadDeleteResult>

    suspend fun deleteLabel(labelId: Long): AppResult<Boolean>

    suspend fun moveTasksToLabel(taskIds: List<Long>, labelId: Long): AppResult<Int>

    /** Replaces the complete label assignment for one task (multi-label edit from detail). */
    suspend fun setTaskLabels(taskId: Long, labelIds: Set<Long>): AppResult<DownloadTask>

    /** Reorders queued tasks among the positions they already occupy; other tasks stay put. */
    suspend fun reorderQueuedTasks(orderedTaskIds: List<Long>): AppResult<List<Long>>

    /**
     * Persists an already-extracted local import as a COMPLETED task with DONE pages.
     * Local imports receive a synthetic positive gid/token so the reader pipeline can open them.
     */
    suspend fun importCompletedTask(request: DownloadImportRequest): AppResult<DownloadTask>

    /** Returns an existing COMPLETED import for a site gallery, used to detect duplicate imports. */
    suspend fun findCompletedImportBySourceGid(sourceGid: Long): AppResult<DownloadTask?>

    /** Startup consistency repair: missing files, page/file mismatches and orphan pages. */
    suspend fun repairOnStartup(): AppResult<DownloadRepairReport>
}
