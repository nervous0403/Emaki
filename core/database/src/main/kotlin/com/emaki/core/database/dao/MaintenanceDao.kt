package com.emaki.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.emaki.core.database.entity.DownloadLabelEntity
import com.emaki.core.database.entity.LocalFavoriteFolderEntity

data class CachePruneCounts(
    @ColumnInfo(name = "summaries_removed") val summariesRemoved: Int,
    @ColumnInfo(name = "details_removed") val detailsRemoved: Int,
    @ColumnInfo(name = "tag_definitions_removed") val tagDefinitionsRemoved: Int,
    @ColumnInfo(name = "search_history_removed") val searchHistoryRemoved: Int,
)

/**
 * Central cleanup entry points. Cache, user-data and download cleanup are physically separated:
 * clearing cache never touches user data or downloads, clearing downloads never touches user data.
 * Cache pruning only ever deletes cache-class rows.
 */
@Dao
abstract class MaintenanceDao {
    @Query("DELETE FROM gallery_summaries")
    abstract suspend fun clearGallerySummaries()

    @Query("DELETE FROM gallery_details")
    abstract suspend fun clearGalleryDetails()

    @Query("DELETE FROM search_history")
    abstract suspend fun clearSearchHistory()

    @Query("DELETE FROM quick_search")
    abstract suspend fun clearQuickSearch()

    @Query("DELETE FROM tag_definitions")
    abstract suspend fun clearTagDefinitions()

    @Query("DELETE FROM history_entries")
    abstract suspend fun clearHistoryEntries()

    @Query("DELETE FROM bookmarks")
    abstract suspend fun clearBookmarks()

    @Query("DELETE FROM favorite_galleries")
    abstract suspend fun clearFavoriteGalleries()

    @Query("DELETE FROM favorite_folders")
    abstract suspend fun clearFavoriteFolders()

    @Query("DELETE FROM local_favorite_galleries")
    abstract suspend fun clearLocalFavoriteGalleries()

    @Query("DELETE FROM local_favorite_folders")
    abstract suspend fun clearLocalFavoriteFolders()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertLocalFavoriteFolder(folder: LocalFavoriteFolderEntity)

    @Query("DELETE FROM subscriptions")
    abstract suspend fun clearSubscriptions()

    @Query("DELETE FROM uploader_blocks")
    abstract suspend fun clearUploaderBlocks()

    @Query("DELETE FROM download_pages")
    abstract suspend fun clearDownloadPages()

    @Query("DELETE FROM download_tasks")
    abstract suspend fun clearDownloadTasks()

    @Query("DELETE FROM download_labels WHERE is_default = 0")
    abstract suspend fun clearCustomDownloadLabels()

    @Query("DELETE FROM download_labels")
    abstract suspend fun clearAllDownloadLabels()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertDownloadLabel(label: DownloadLabelEntity)

    @Query("DELETE FROM gallery_summaries WHERE cached_at < :cutoff")
    abstract suspend fun deleteGallerySummariesOlderThan(cutoff: Long): Int

    @Query("SELECT id FROM download_tasks")
    abstract suspend fun downloadTaskIds(): List<Long>

    @Query("SELECT file_path FROM download_pages WHERE file_path IS NOT NULL AND file_path != ''")
    abstract suspend fun downloadPageFilePaths(): List<String>

    @Query("DELETE FROM gallery_details WHERE cached_at < :cutoff")
    abstract suspend fun deleteGalleryDetailsOlderThan(cutoff: Long): Int

    @Query("DELETE FROM tag_definitions WHERE cached_at < :cutoff")
    abstract suspend fun deleteTagDefinitionsOlderThan(cutoff: Long): Int

    @Query(
        "DELETE FROM search_history WHERE id NOT IN " +
            "(SELECT id FROM search_history ORDER BY searched_at DESC, id DESC LIMIT :limit)",
    )
    abstract suspend fun trimSearchHistoryTo(limit: Int): Int

    /** Clears only cache-class tables. */
    @Transaction
    open suspend fun clearCache() {
        clearGallerySummaries()
        clearGalleryDetails()
        clearSearchHistory()
        clearQuickSearch()
        clearTagDefinitions()
    }

    /** Clears user-data tables (history, bookmarks, favorites, subscriptions, blocked uploaders). */
    @Transaction
    open suspend fun clearUserData() {
        clearHistoryEntries()
        clearBookmarks()
        clearFavoriteGalleries()
        clearFavoriteFolders()
        clearLocalFavoriteGalleries()
        clearLocalFavoriteFolders()
        clearSubscriptions()
        clearUploaderBlocks()
    }

    /** Clears download tasks/pages and custom labels, keeping the built-in default label. */
    @Transaction
    open suspend fun clearDownloadData() {
        clearDownloadPages()
        clearDownloadTasks()
        clearCustomDownloadLabels()
    }

    /**
     * Full app-data wipe equivalent to uninstalling / clearing app storage: every table is
     * emptied and the built-in default download label is re-seeded.
     */
    @Transaction
    open suspend fun clearAllData() {
        clearCache()
        clearUserData()
        clearDownloadData()
        clearAllDownloadLabels()
        insertDownloadLabel(
            DownloadLabelEntity(
                id = DownloadLabelEntity.DEFAULT_ID,
                name = DownloadLabelEntity.DEFAULT_NAME,
                isDefault = true,
                sortOrder = 0,
                createdAt = 0L,
            ),
        )
        insertLocalFavoriteFolder(
            LocalFavoriteFolderEntity(
                id = LocalFavoriteFolderEntity.DEFAULT_ID,
                name = LocalFavoriteFolderEntity.DEFAULT_NAME,
                sortOrder = 0,
                createdAt = 0L,
                updatedAt = 0L,
            ),
        )
    }

    /**
     * Enforces cache capacity limits on cache-class tables only: age-based eviction for
     * summaries/details/tag definitions and a row cap for search history.
     */
    @Transaction
    open suspend fun pruneCache(
        summaryCutoff: Long,
        detailCutoff: Long,
        tagDefinitionCutoff: Long,
        maxSearchHistory: Int,
    ): CachePruneCounts = CachePruneCounts(
        summariesRemoved = deleteGallerySummariesOlderThan(summaryCutoff),
        detailsRemoved = deleteGalleryDetailsOlderThan(detailCutoff),
        tagDefinitionsRemoved = deleteTagDefinitionsOlderThan(tagDefinitionCutoff),
        searchHistoryRemoved = trimSearchHistoryTo(maxSearchHistory),
    )
}
