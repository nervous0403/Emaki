package com.emaki.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Download-class table: user-defined labels plus the built-in, non-deletable "默认" label.
 * The built-in row is seeded by [com.emaki.core.database.EmakiDatabase] on first creation.
 */
@Entity(
    tableName = "download_labels",
    indices = [
        Index(value = ["name"], unique = true, name = "index_download_labels_name"),
    ],
)
data class DownloadLabelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    @ColumnInfo(name = "is_default") val isDefault: Boolean = false,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long,
) {
    companion object {
        const val DEFAULT_ID = 1L
        const val DEFAULT_NAME = "默认"
    }
}

object DownloadTaskStatus {
    const val QUEUED = "QUEUED"
    const val RESOLVING = "RESOLVING"
    const val DOWNLOADING = "DOWNLOADING"
    const val PAUSED = "PAUSED"
    const val COMPLETED = "COMPLETED"
    const val FAILED = "FAILED"
    const val CANCELED = "CANCELED"
}

object DownloadPageStatus {
    const val PENDING = "PENDING"
    const val DOWNLOADING = "DOWNLOADING"
    const val DONE = "DONE"
    const val FAILED = "FAILED"
}

/**
 * Download-class table: one row per queued gallery.
 * `label_id` uses `ON DELETE RESTRICT`; deleting a label must reassign its tasks to the default
 * label in the same transaction (see [com.emaki.core.database.dao.DownloadDao.deleteLabel]).
 */
@Entity(
    tableName = "download_tasks",
    foreignKeys = [
        ForeignKey(
            entity = DownloadLabelEntity::class,
            parentColumns = ["id"],
            childColumns = ["label_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["gid", "token"], unique = true, name = "index_download_tasks_gid_token"),
        Index(value = ["label_id"], name = "index_download_tasks_label_id"),
        Index(value = ["status"], name = "index_download_tasks_status"),
        Index(
            value = ["sort_order", "created_at"],
            name = "index_download_tasks_sort_order_created_at",
        ),
    ],
)
data class DownloadTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val gid: Long,
    val token: String,
    val title: String,
    @ColumnInfo(name = "title_jpn") val titleJpn: String? = null,
    val category: String = "UNKNOWN",
    val uploader: String? = null,
    @ColumnInfo(name = "posted_at") val postedAt: String? = null,
    @ColumnInfo(name = "thumb_url") val thumbUrl: String? = null,
    @ColumnInfo(name = "tags_json") val tagsJson: String? = null,
    @ColumnInfo(name = "page_count") val pageCount: Int = 0,
    @ColumnInfo(name = "total_bytes") val totalBytes: Long? = null,
    @ColumnInfo(name = "label_id") val labelId: Long = DownloadLabelEntity.DEFAULT_ID,
    @ColumnInfo(name = "label_ids") val labelIdsJson: String? = null,
    val status: String = DownloadTaskStatus.QUEUED,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "save_dir") val saveDir: String? = null,
    @ColumnInfo(name = "error_message") val errorMessage: String? = null,
    @ColumnInfo(name = "retry_count", defaultValue = "0") val retryCount: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "completed_at") val completedAt: Long? = null,
    @ColumnInfo(name = "source_gid") val sourceGid: Long? = null,
)

/**
 * Download-class table: per-page state and file bookkeeping for a task.
 * Deleting a task cascades to its pages; task progress is aggregated from these rows.
 */
@Entity(
    tableName = "download_pages",
    foreignKeys = [
        ForeignKey(
            entity = DownloadTaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["task_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(
            value = ["task_id", "page_index"],
            unique = true,
            name = "index_download_pages_task_id_page_index",
        ),
    ],
)
data class DownloadPageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "task_id") val taskId: Long = 0L,
    @ColumnInfo(name = "page_index") val pageIndex: Int,
    @ColumnInfo(name = "page_url") val pageUrl: String? = null,
    @ColumnInfo(name = "image_url") val imageUrl: String? = null,
    @ColumnInfo(name = "file_path") val filePath: String? = null,
    val status: String = DownloadPageStatus.PENDING,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long? = null,
    @ColumnInfo(name = "error_message") val errorMessage: String? = null,
    @ColumnInfo(name = "attempt_count", defaultValue = "0") val attemptCount: Int = 0,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)
