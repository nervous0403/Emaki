package com.emaki.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.emaki.core.database.entity.BookmarkEntity
import com.emaki.core.database.entity.DownloadLabelEntity
import com.emaki.core.database.entity.DownloadPageEntity
import com.emaki.core.database.entity.DownloadTaskEntity
import com.emaki.core.database.entity.FavoriteFolderEntity
import com.emaki.core.database.entity.FavoriteGalleryEntity
import com.emaki.core.database.entity.HistoryEntryEntity
import com.emaki.core.database.entity.SubscriptionEntity
import com.emaki.core.database.entity.UploaderBlockEntity

data class BackupImportCounts(
    val historyRestored: Int = 0,
    val bookmarksRestored: Int = 0,
    val favoriteFoldersRestored: Int = 0,
    val favoriteGalleriesRestored: Int = 0,
    val subscriptionsRestored: Int = 0,
    val uploaderBlocksRestored: Int = 0,
    val labelsRestored: Int = 0,
    val tasksRestored: Int = 0,
    val pagesRestored: Int = 0,
)

/**
 * Backup read/merge surface. Exports every user-metadata table plus download labels/tasks/pages
 * metadata (never page files or caches). [importSnapshot] runs in one Room transaction: metadata
 * tables merge with backup rows winning on primary-key conflicts; download labels merge by unique
 * name; existing local download tasks (`gid`, `token`) stay authoritative and are not overwritten.
 */
@Dao
abstract class BackupDao {
    // ---- Reads ----

    @Query("SELECT * FROM history_entries ORDER BY last_read_at DESC, gid DESC")
    abstract suspend fun readHistory(): List<HistoryEntryEntity>

    @Query("SELECT * FROM bookmarks ORDER BY created_at DESC, gid DESC, page ASC")
    abstract suspend fun readBookmarks(): List<BookmarkEntity>

    @Query("SELECT * FROM favorite_folders ORDER BY folder_index ASC")
    abstract suspend fun readFavoriteFolders(): List<FavoriteFolderEntity>

    @Query("SELECT * FROM favorite_galleries ORDER BY favorited_at DESC, gid DESC")
    abstract suspend fun readFavoriteGalleries(): List<FavoriteGalleryEntity>

    @Query("SELECT * FROM subscriptions ORDER BY weight DESC, namespace ASC, tag ASC")
    abstract suspend fun readSubscriptions(): List<SubscriptionEntity>

    @Query("SELECT * FROM uploader_blocks ORDER BY created_at DESC, uploader ASC")
    abstract suspend fun readUploaderBlocks(): List<UploaderBlockEntity>

    @Query("SELECT * FROM download_labels ORDER BY sort_order ASC, id ASC")
    abstract suspend fun readDownloadLabels(): List<DownloadLabelEntity>

    @Query("SELECT * FROM download_tasks ORDER BY sort_order ASC, created_at ASC, id ASC")
    abstract suspend fun readDownloadTasks(): List<DownloadTaskEntity>

    @Query("SELECT * FROM download_pages ORDER BY task_id ASC, page_index ASC")
    abstract suspend fun readDownloadPages(): List<DownloadPageEntity>

    // ---- Metadata writes ----

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertHistory(entries: List<HistoryEntryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertBookmarks(entries: List<BookmarkEntity>)

    // Upsert (not REPLACE) so the parent favorite_folders row is not dropped, which would
    // trigger ON DELETE SET DEFAULT on favorite_galleries and reset their folder indexes.
    @Upsert
    abstract suspend fun upsertFavoriteFolders(entries: List<FavoriteFolderEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertFavoriteGalleries(entries: List<FavoriteGalleryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertSubscriptions(entries: List<SubscriptionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertUploaderBlocks(entries: List<UploaderBlockEntity>)

    // ---- Download helpers ----

    @Query("SELECT folder_index FROM favorite_folders")
    abstract suspend fun favoriteFolderIndices(): List<Int>

    @Query("SELECT * FROM download_labels WHERE name = :name LIMIT 1")
    abstract suspend fun findLabelByName(name: String): DownloadLabelEntity?

    @Query("SELECT id FROM download_labels")
    abstract suspend fun downloadLabelIds(): List<Long>

    @Query("SELECT COUNT(*) FROM download_labels WHERE is_default = 1")
    abstract suspend fun defaultLabelCount(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertLabelRow(label: DownloadLabelEntity): Long

    @Query("SELECT * FROM download_tasks WHERE gid = :gid AND token = :token LIMIT 1")
    abstract suspend fun findDownloadTask(gid: Long, token: String): DownloadTaskEntity?

    @Query("SELECT id FROM download_tasks")
    abstract suspend fun downloadTaskIds(): List<Long>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertTaskRow(task: DownloadTaskEntity): Long

    @Query("DELETE FROM download_pages WHERE task_id = :taskId")
    abstract suspend fun deletePagesForTask(taskId: Long)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertPageRows(pages: List<DownloadPageEntity>)

    @Transaction
    open suspend fun importSnapshot(
        history: List<HistoryEntryEntity>,
        bookmarks: List<BookmarkEntity>,
        favoriteFolders: List<FavoriteFolderEntity>,
        favoriteGalleries: List<FavoriteGalleryEntity>,
        subscriptions: List<SubscriptionEntity>,
        uploaderBlocks: List<UploaderBlockEntity>,
        labels: List<DownloadLabelEntity>,
        tasks: List<DownloadTaskEntity>,
        pages: List<DownloadPageEntity>,
    ): BackupImportCounts {
        if (history.isNotEmpty()) upsertHistory(history)
        if (bookmarks.isNotEmpty()) upsertBookmarks(bookmarks)
        if (subscriptions.isNotEmpty()) upsertSubscriptions(subscriptions)
        if (uploaderBlocks.isNotEmpty()) upsertUploaderBlocks(uploaderBlocks)

        if (favoriteFolders.isNotEmpty()) upsertFavoriteFolders(favoriteFolders)
        val availableFolders = favoriteFolderIndices().toMutableSet()
        var foldersRestored = favoriteFolders.size
        val normalizedGalleries = favoriteGalleries.map { gallery ->
            val folder = if (gallery.folderIndex in availableFolders) {
                gallery.folderIndex
            } else {
                if (0 !in availableFolders) {
                    upsertFavoriteFolders(
                        listOf(FavoriteFolderEntity(0, FALLBACK_FOLDER_NAME, 0, 0L)),
                    )
                    availableFolders += 0
                    foldersRestored += 1
                }
                0
            }
            gallery.copy(folderIndex = folder)
        }
        if (normalizedGalleries.isNotEmpty()) upsertFavoriteGalleries(normalizedGalleries)

        val labelIdMap = mutableMapOf<Long, Long>()
        val usedLabelIds = downloadLabelIds().toMutableSet()
        var labelsRestored = 0
        val hasDefaultLabel = defaultLabelCount() > 0
        labels.forEach { label ->
            val byName = findLabelByName(label.name)
            if (byName != null) {
                labelIdMap[label.id] = byName.id
                return@forEach
            }
            val keepDefaultFlag = label.isDefault && !hasDefaultLabel
            val canKeepId = label.id > 0L && label.id !in usedLabelIds
            val insert = label.copy(
                id = if (canKeepId) label.id else 0L,
                isDefault = keepDefaultFlag,
            )
            val newId = insertLabelRow(insert)
            usedLabelIds += newId
            labelIdMap[label.id] = newId
            labelsRestored += 1
        }
        val defaultLabelId = findLabelByName(DownloadLabelEntity.DEFAULT_NAME)?.id
            ?: DownloadLabelEntity.DEFAULT_ID

        val pagesByTask = pages.groupBy { it.taskId }
        val usedTaskIds = downloadTaskIds().toMutableSet()
        var tasksRestored = 0
        var pagesRestored = 0
        tasks.forEach { task ->
            if (findDownloadTask(task.gid, task.token) != null) return@forEach
            val mappedLabel = when {
                labelIdMap.containsKey(task.labelId) -> labelIdMap.getValue(task.labelId)
                task.labelId in usedLabelIds -> task.labelId
                else -> defaultLabelId
            }
            val canKeepId = task.id > 0L && task.id !in usedTaskIds
            val insert = task.copy(
                id = if (canKeepId) task.id else 0L,
                labelId = mappedLabel,
            )
            val newId = insertTaskRow(insert)
            usedTaskIds += newId
            tasksRestored += 1
            val taskPages = pagesByTask[task.id].orEmpty().sortedBy { it.pageIndex }
            if (taskPages.isNotEmpty()) {
                deletePagesForTask(newId)
                insertPageRows(taskPages.map { it.copy(id = 0L, taskId = newId) })
                pagesRestored += taskPages.size
            }
        }

        return BackupImportCounts(
            historyRestored = history.size,
            bookmarksRestored = bookmarks.size,
            favoriteFoldersRestored = foldersRestored,
            favoriteGalleriesRestored = normalizedGalleries.size,
            subscriptionsRestored = subscriptions.size,
            uploaderBlocksRestored = uploaderBlocks.size,
            labelsRestored = labelsRestored,
            tasksRestored = tasksRestored,
            pagesRestored = pagesRestored,
        )
    }

    private companion object {
        const val FALLBACK_FOLDER_NAME = "Favorites 0"
    }
}
