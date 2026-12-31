package com.emaki.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.emaki.core.database.entity.DownloadLabelEntity
import com.emaki.core.database.entity.DownloadPageEntity
import com.emaki.core.database.entity.DownloadTaskEntity
import kotlinx.coroutines.flow.Flow

data class TaskStatusCount(
    val status: String,
    @ColumnInfo(name = "task_count") val taskCount: Int,
)

data class TaskProgress(
    @ColumnInfo(name = "total_pages") val totalPages: Int,
    @ColumnInfo(name = "done_pages") val donePages: Int,
    @ColumnInfo(name = "failed_pages") val failedPages: Int,
    @ColumnInfo(name = "done_bytes") val doneBytes: Long,
)

data class TaskSortOrder(
    val taskId: Long,
    val sortOrder: Int,
)

data class LabelSortOrder(
    val labelId: Long,
    val sortOrder: Int,
)

data class TaskPageStats(
    @ColumnInfo(name = "task_id") val taskId: Long,
    @ColumnInfo(name = "page_rows") val pageRows: Int,
    @ColumnInfo(name = "done_pages") val donePages: Int,
    @ColumnInfo(name = "failed_pages") val failedPages: Int,
    @ColumnInfo(name = "pending_pages") val pendingPages: Int,
    @ColumnInfo(name = "downloading_pages") val downloadingPages: Int,
    @ColumnInfo(name = "done_bytes") val doneBytes: Long,
)

data class DownloadPageUrlUpdate(
    val taskId: Long,
    val pageIndex: Int,
    val pageUrl: String?,
    val imageUrl: String?,
    val updatedAt: Long,
)

/** One task row plus the page-side effects of an accepted state-machine transition. */
data class DownloadTaskWrite(
    val task: DownloadTaskEntity,
    val resetInFlightPages: Boolean = false,
    val resetFailedPages: Boolean = false,
    val resetFailedPageAttempts: Boolean = false,
    val resetPendingPageAttempts: Boolean = false,
    val resetAllPages: Boolean = false,
    val pageUpdatedAt: Long = 0L,
)

@Dao
abstract class DownloadDao {
    // ---- Labels ----

    @Query("SELECT * FROM download_labels ORDER BY sort_order ASC, id ASC")
    abstract fun observeLabels(): Flow<List<DownloadLabelEntity>>

    @Query("SELECT * FROM download_labels ORDER BY sort_order ASC, id ASC")
    abstract suspend fun getLabels(): List<DownloadLabelEntity>

    @Query("SELECT * FROM download_labels WHERE id = :id")
    abstract suspend fun getLabel(id: Long): DownloadLabelEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertLabel(label: DownloadLabelEntity): Long

    @Query("UPDATE download_labels SET name = :name WHERE id = :id")
    abstract suspend fun renameLabel(id: Long, name: String): Int

    @Query("SELECT MAX(sort_order) FROM download_labels")
    abstract suspend fun maxLabelSortOrder(): Int?

    @Query("UPDATE download_labels SET sort_order = :sortOrder WHERE id = :labelId")
    abstract suspend fun updateLabelSortOrder(labelId: Long, sortOrder: Int): Int

    @Transaction
    open suspend fun applyLabelSortOrders(orders: List<LabelSortOrder>) {
        orders.forEach { updateLabelSortOrder(it.labelId, it.sortOrder) }
    }

    @Query("DELETE FROM download_labels WHERE id = :id")
    abstract suspend fun deleteLabelRow(id: Long): Int

    @Query("UPDATE download_tasks SET label_id = :toLabelId WHERE label_id = :fromLabelId")
    abstract suspend fun moveTasksToLabel(fromLabelId: Long, toLabelId: Long): Int

    /**
     * Deletes a custom label, moving its tasks to the built-in default label first. Returns false
     * when the label does not exist or is the protected default label.
     */
    @Transaction
    open suspend fun deleteLabel(labelId: Long): Boolean {
        val label = getLabel(labelId) ?: return false
        if (label.isDefault) return false
        moveTasksToLabel(labelId, DownloadLabelEntity.DEFAULT_ID)
        deleteLabelRow(labelId)
        return true
    }

    // ---- Tasks ----

    @Query("SELECT * FROM download_tasks ORDER BY sort_order ASC, created_at ASC, id ASC")
    abstract fun observeTasks(): Flow<List<DownloadTaskEntity>>

    @Query("SELECT DISTINCT gid FROM download_tasks")
    abstract fun observeAllGids(): Flow<List<Long>>

    @Query(
        "SELECT * FROM download_tasks WHERE status = :status " +
            "ORDER BY sort_order ASC, created_at ASC, id ASC",
    )
    abstract fun observeTasksByStatus(status: String): Flow<List<DownloadTaskEntity>>

    @Query(
        "SELECT * FROM download_tasks WHERE label_id = :labelId " +
            "ORDER BY sort_order ASC, created_at ASC, id ASC",
    )
    abstract fun observeTasksByLabel(labelId: Long): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM download_tasks WHERE id = :id")
    abstract fun observeTask(id: Long): Flow<DownloadTaskEntity?>

    @Query("SELECT * FROM download_tasks WHERE id = :id")
    abstract suspend fun getTask(id: Long): DownloadTaskEntity?

    @Query("SELECT * FROM download_tasks ORDER BY sort_order ASC, created_at ASC, id ASC")
    abstract suspend fun getTasksInQueueOrder(): List<DownloadTaskEntity>

    @Query("SELECT * FROM download_tasks")
    abstract suspend fun getAllTasks(): List<DownloadTaskEntity>

    @Query("SELECT * FROM download_tasks WHERE id IN (:ids)")
    abstract suspend fun getTasksByIds(ids: List<Long>): List<DownloadTaskEntity>

    @Query("SELECT * FROM download_tasks WHERE gid = :gid AND token = :token")
    abstract suspend fun findTask(gid: Long, token: String): DownloadTaskEntity?

    @Query(
        "SELECT * FROM download_tasks WHERE source_gid = :sourceGid AND status = 'COMPLETED' " +
            "ORDER BY id ASC LIMIT 1",
    )
    abstract suspend fun findCompletedBySourceGid(sourceGid: Long): DownloadTaskEntity?

    @Query(
        "SELECT * FROM download_tasks WHERE status = 'COMPLETED' AND gid >= :localGidBase " +
            "AND title = :title AND page_count = :pageCount AND total_bytes = :totalBytes " +
            "ORDER BY id ASC LIMIT 1",
    )
    abstract suspend fun findLocalImportFingerprint(
        localGidBase: Long,
        title: String,
        pageCount: Int,
        totalBytes: Long,
    ): DownloadTaskEntity?

    @Query(
        "SELECT * FROM download_tasks WHERE status = :status " +
            "ORDER BY sort_order ASC, created_at ASC, id ASC LIMIT 1",
    )
    abstract suspend fun nextTaskByStatus(status: String): DownloadTaskEntity?

    @Query(
        "SELECT * FROM download_tasks WHERE status = :status AND id NOT IN (:excludeIds) " +
            "ORDER BY sort_order ASC, created_at ASC, id ASC LIMIT 1",
    )
    abstract suspend fun nextTaskByStatusExcluding(
        status: String,
        excludeIds: List<Long>,
    ): DownloadTaskEntity?

    /** Inserts a task unless `(gid, token)` is already queued; returns -1 on duplicate. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertTask(task: DownloadTaskEntity): Long

    @Update
    abstract suspend fun updateTask(task: DownloadTaskEntity): Int

    @Query("DELETE FROM download_tasks WHERE id = :id")
    abstract suspend fun deleteTask(id: Long): Int

    @Query("DELETE FROM download_tasks WHERE id IN (:ids)")
    abstract suspend fun deleteTasks(ids: List<Long>): Int

    @Query("DELETE FROM download_tasks")
    abstract suspend fun clearTasks(): Int

    @Query("SELECT status, COUNT(*) AS task_count FROM download_tasks GROUP BY status")
    abstract fun observeStatusCounts(): Flow<List<TaskStatusCount>>

    @Query("SELECT MAX(sort_order) FROM download_tasks")
    abstract suspend fun maxSortOrder(): Int?

    @Query("SELECT MAX(gid) FROM download_tasks WHERE gid >= :base")
    abstract suspend fun maxGidAtLeast(base: Long): Long?

    /**
     * Inserts a task together with its initial pages in one transaction.
     * Returns -1 when a task with the same `(gid, token)` already exists.
     */
    @Transaction
    open suspend fun enqueueTask(task: DownloadTaskEntity, pages: List<DownloadPageEntity>): Long {
        val taskId = insertTask(task)
        if (taskId == -1L) return -1L
        insertPages(pages.map { it.copy(taskId = taskId) })
        return taskId
    }

    /** Applies one or more accepted task transitions and their page effects atomically. */
    @Transaction
    open suspend fun applyTaskWrites(writes: List<DownloadTaskWrite>) {
        writes.forEach { write ->
            updateTask(write.task)
            if (write.resetInFlightPages) {
                resetDownloadingPages(write.task.id, write.pageUpdatedAt)
            }
            if (write.resetFailedPages) {
                if (write.resetFailedPageAttempts) {
                    resetFailedPagesAndAttempts(write.task.id, write.pageUpdatedAt)
                } else {
                    resetFailedPages(write.task.id, write.pageUpdatedAt)
                }
            }
            if (write.resetPendingPageAttempts) {
                resetPendingPageAttempts(write.task.id, write.pageUpdatedAt)
            }
            if (write.resetAllPages) {
                resetAllPages(write.task.id, write.pageUpdatedAt)
            }
        }
    }

    @Query(
        "UPDATE download_tasks SET label_id = :toLabelId, updated_at = :updatedAt " +
            "WHERE id IN (:taskIds)",
    )
    abstract suspend fun moveTasksToLabelByIds(
        taskIds: List<Long>,
        toLabelId: Long,
        updatedAt: Long,
    ): Int

    @Query(
        "UPDATE download_tasks SET label_id = :toLabelId, label_ids = :labelIdsJson, " +
            "updated_at = :updatedAt WHERE id IN (:taskIds)",
    )
    abstract suspend fun moveTasksToLabelByIdsWithAssignment(
        taskIds: List<Long>,
        toLabelId: Long,
        labelIdsJson: String,
        updatedAt: Long,
    ): Int

    @Query(
        "UPDATE download_tasks SET label_id = :labelId, label_ids = :labelIdsJson, " +
            "updated_at = :updatedAt WHERE id = :taskId",
    )
    abstract suspend fun setTaskLabels(
        taskId: Long,
        labelId: Long,
        labelIdsJson: String,
        updatedAt: Long,
    ): Int

    @Query("UPDATE download_tasks SET title = :title, updated_at = :updatedAt WHERE id = :taskId")
    abstract suspend fun renameTaskTitle(taskId: Long, title: String, updatedAt: Long): Int

    @Query(
        "UPDATE download_tasks SET sort_order = :sortOrder, updated_at = :updatedAt WHERE id = :taskId",
    )
    abstract suspend fun updateSortOrder(taskId: Long, sortOrder: Int, updatedAt: Long): Int

    @Transaction
    open suspend fun applySortOrders(orders: List<TaskSortOrder>, updatedAt: Long) {
        orders.forEach { updateSortOrder(it.taskId, it.sortOrder, updatedAt) }
    }

    // ---- Pages ----

    @Query("SELECT * FROM download_pages WHERE task_id = :taskId ORDER BY page_index ASC")
    abstract fun observePages(taskId: Long): Flow<List<DownloadPageEntity>>

    @Query("SELECT * FROM download_pages WHERE task_id = :taskId ORDER BY page_index ASC")
    abstract suspend fun getPages(taskId: Long): List<DownloadPageEntity>

    @Query("SELECT * FROM download_pages ORDER BY task_id ASC, page_index ASC")
    abstract suspend fun getAllPages(): List<DownloadPageEntity>

    @Query("SELECT * FROM download_pages WHERE task_id IN (:taskIds) ORDER BY task_id ASC, page_index ASC")
    abstract suspend fun getPagesForTasks(taskIds: List<Long>): List<DownloadPageEntity>

    @Query("SELECT * FROM download_pages WHERE task_id = :taskId AND page_index = :pageIndex")
    abstract suspend fun getPage(taskId: Long, pageIndex: Int): DownloadPageEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertPages(pages: List<DownloadPageEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertPagesIgnore(pages: List<DownloadPageEntity>)

    @Update
    abstract suspend fun updatePageEntity(page: DownloadPageEntity): Int

    @Query("UPDATE download_pages SET page_url = :pageUrl, image_url = :imageUrl, updated_at = :updatedAt " +
        "WHERE task_id = :taskId AND page_index = :pageIndex")
    abstract suspend fun updatePageUrls(
        taskId: Long,
        pageIndex: Int,
        pageUrl: String?,
        imageUrl: String?,
        updatedAt: Long,
    ): Int

    @Query("DELETE FROM download_pages WHERE id IN (:ids)")
    abstract suspend fun deletePagesByIds(ids: List<Long>): Int

    @Query(
        "UPDATE download_pages SET status = 'PENDING', file_path = NULL, size_bytes = NULL, " +
            "error_message = NULL, attempt_count = 0, updated_at = :updatedAt " +
            "WHERE task_id = :taskId AND status = 'DOWNLOADING'",
    )
    abstract suspend fun resetDownloadingPages(taskId: Long, updatedAt: Long): Int

    @Query(
        "UPDATE download_pages SET status = 'PENDING', file_path = NULL, size_bytes = NULL, " +
            "error_message = NULL, updated_at = :updatedAt " +
            "WHERE task_id = :taskId AND status = 'FAILED'",
    )
    abstract suspend fun resetFailedPages(taskId: Long, updatedAt: Long): Int

    @Query(
        "UPDATE download_pages SET status = 'PENDING', file_path = NULL, size_bytes = NULL, " +
            "error_message = NULL, attempt_count = 0, updated_at = :updatedAt " +
            "WHERE task_id = :taskId AND status = 'FAILED'",
    )
    abstract suspend fun resetFailedPagesAndAttempts(taskId: Long, updatedAt: Long): Int

    @Query(
        "UPDATE download_pages SET file_path = NULL, size_bytes = NULL, error_message = NULL, " +
            "attempt_count = 0, updated_at = :updatedAt " +
            "WHERE task_id = :taskId AND status = 'PENDING' " +
            "AND (attempt_count != 0 OR error_message IS NOT NULL OR file_path IS NOT NULL)",
    )
    abstract suspend fun resetPendingPageAttempts(taskId: Long, updatedAt: Long): Int

    @Query(
        "UPDATE download_pages SET status = 'PENDING', file_path = NULL, size_bytes = NULL, " +
            "error_message = NULL, attempt_count = 0, updated_at = :updatedAt " +
            "WHERE task_id = :taskId",
    )
    abstract suspend fun resetAllPages(taskId: Long, updatedAt: Long): Int

    /** Updates one page row and optionally its parent task in the same transaction. */
    @Transaction
    open suspend fun applyPageAndTask(page: DownloadPageEntity, task: DownloadTaskEntity?): Int {
        val updated = updatePageEntity(page)
        if (task != null) updateTask(task)
        return updated
    }

    /**
     * Applies a RESOLVED transition: task row update, removal of out-of-range page rows,
     * insertion of newly discovered pages and URL refresh for existing pages.
     */
    @Transaction
    open suspend fun applyResolvedTask(
        task: DownloadTaskEntity,
        newPages: List<DownloadPageEntity>,
        pageUrlUpdates: List<DownloadPageUrlUpdate>,
        deletePageIds: List<Long>,
    ) {
        updateTask(task)
        if (deletePageIds.isNotEmpty()) deletePagesByIds(deletePageIds)
        if (newPages.isNotEmpty()) insertPagesIgnore(newPages)
        pageUrlUpdates.forEach { update ->
            updatePageUrls(
                update.taskId,
                update.pageIndex,
                update.pageUrl,
                update.imageUrl,
                update.updatedAt,
            )
        }
    }

    /** Applies a startup consistency repair plan in one transaction. */
    @Transaction
    open suspend fun applyRepair(
        tasks: List<DownloadTaskEntity>,
        pages: List<DownloadPageEntity>,
        orphanPageIds: List<Long>,
    ) {
        tasks.forEach { updateTask(it) }
        pages.forEach { updatePageEntity(it) }
        if (orphanPageIds.isNotEmpty()) deletePagesByIds(orphanPageIds)
    }

    @Query("SELECT COUNT(*) FROM download_pages WHERE task_id = :taskId")
    abstract suspend fun countPages(taskId: Long): Int

    @Query(
        "UPDATE download_pages SET status = :status, file_path = :filePath, " +
            "size_bytes = :sizeBytes, error_message = :errorMessage, updated_at = :updatedAt " +
            "WHERE task_id = :taskId AND page_index = :pageIndex",
    )
    abstract suspend fun updatePage(
        taskId: Long,
        pageIndex: Int,
        status: String,
        filePath: String?,
        sizeBytes: Long?,
        errorMessage: String?,
        updatedAt: Long,
    ): Int

    @Query(
        "SELECT COUNT(*) AS total_pages, " +
            "COALESCE(SUM(CASE WHEN status = 'DONE' THEN 1 ELSE 0 END), 0) AS done_pages, " +
            "COALESCE(SUM(CASE WHEN status = 'FAILED' THEN 1 ELSE 0 END), 0) AS failed_pages, " +
            "COALESCE(SUM(CASE WHEN status = 'DONE' THEN COALESCE(size_bytes, 0) ELSE 0 END), 0) " +
            "AS done_bytes " +
            "FROM download_pages WHERE task_id = :taskId",
    )
    abstract fun observeProgress(taskId: Long): Flow<TaskProgress>

    @Query(
        "SELECT task_id, COUNT(*) AS page_rows, " +
            "COALESCE(SUM(CASE WHEN status = 'DONE' THEN 1 ELSE 0 END), 0) AS done_pages, " +
            "COALESCE(SUM(CASE WHEN status = 'FAILED' THEN 1 ELSE 0 END), 0) AS failed_pages, " +
            "COALESCE(SUM(CASE WHEN status = 'PENDING' THEN 1 ELSE 0 END), 0) AS pending_pages, " +
            "COALESCE(SUM(CASE WHEN status = 'DOWNLOADING' THEN 1 ELSE 0 END), 0) " +
            "AS downloading_pages, " +
            "COALESCE(SUM(CASE WHEN status = 'DONE' THEN COALESCE(size_bytes, 0) ELSE 0 END), 0) " +
            "AS done_bytes " +
            "FROM download_pages GROUP BY task_id",
    )
    abstract fun observeAllPageStats(): Flow<List<TaskPageStats>>
}
