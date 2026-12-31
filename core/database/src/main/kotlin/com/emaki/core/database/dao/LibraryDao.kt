package com.emaki.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.emaki.core.database.entity.BookmarkEntity
import com.emaki.core.database.entity.FavoriteFolderEntity
import com.emaki.core.database.entity.FavoriteGalleryEntity
import com.emaki.core.database.entity.HistoryEntryEntity
import com.emaki.core.database.entity.SubscriptionEntity
import com.emaki.core.database.entity.UploaderBlockEntity
import kotlinx.coroutines.flow.Flow

data class GalleryReadProgressRow(
    val gid: Long,
    @ColumnInfo(name = "read_page") val readPage: Int,
    @ColumnInfo(name = "total_pages") val totalPages: Int,
)

@Dao
abstract class HistoryDao {
    @Query("SELECT * FROM history_entries ORDER BY last_read_at DESC, gid DESC")
    abstract fun observeAll(): Flow<List<HistoryEntryEntity>>

    @Query("SELECT * FROM history_entries ORDER BY last_read_at DESC, gid DESC LIMIT :limit")
    abstract fun observeRecent(limit: Int): Flow<List<HistoryEntryEntity>>

    /** Lightweight read-progress projection for gallery list card markers. */
    @Query("SELECT gid, read_page, total_pages FROM history_entries WHERE read_page > 0 AND total_pages > 0")
    abstract fun observeReadProgress(): Flow<List<GalleryReadProgressRow>>

    @Query("SELECT * FROM history_entries WHERE gid = :gid")
    abstract suspend fun getByGid(gid: Long): HistoryEntryEntity?

    @Query("SELECT * FROM history_entries WHERE gid = :gid")
    abstract fun observeByGid(gid: Long): Flow<HistoryEntryEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsert(entry: HistoryEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertAll(entries: List<HistoryEntryEntity>)

    @Query("DELETE FROM history_entries WHERE gid = :gid")
    abstract suspend fun deleteByGid(gid: Long): Int

    @Query(
        "DELETE FROM history_entries WHERE gid NOT IN " +
            "(SELECT gid FROM history_entries ORDER BY last_read_at DESC, gid DESC LIMIT :limit)",
    )
    abstract suspend fun pruneToLimit(limit: Int): Int

    /** Upserts one entry and trims the oldest rows beyond [maxEntries] in the same transaction. */
    @Transaction
    open suspend fun upsertAndTrim(entry: HistoryEntryEntity, maxEntries: Int) {
        upsert(entry)
        pruneToLimit(maxEntries)
    }

    @Query("DELETE FROM history_entries")
    abstract suspend fun clear()

    @Query("SELECT COUNT(*) FROM history_entries")
    abstract suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM history_entries")
    abstract fun observeCount(): Flow<Int>
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY created_at DESC, gid DESC, page ASC")
    fun observeAll(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE gid = :gid AND page = :page")
    suspend fun getByGidAndPage(gid: Long, page: Int): BookmarkEntity?

    @Query("SELECT * FROM bookmarks WHERE gid = :gid ORDER BY page ASC")
    fun observeByGid(gid: Long): Flow<List<BookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE gid = :gid AND page = :page")
    suspend fun deleteByGidAndPage(gid: Long, page: Int): Int

    @Query("DELETE FROM bookmarks WHERE gid = :gid")
    suspend fun deleteByGid(gid: Long): Int

    @Query("DELETE FROM bookmarks")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM bookmarks")
    fun observeCount(): Flow<Int>
}

data class FolderGalleryCount(
    @ColumnInfo(name = "folder_index") val folderIndex: Int,
    @ColumnInfo(name = "gallery_count") val galleryCount: Int,
)

@Dao
abstract class FavoriteDao {
    @Query("SELECT * FROM favorite_folders ORDER BY folder_index ASC")
    abstract fun observeFolders(): Flow<List<FavoriteFolderEntity>>

    @Query("SELECT * FROM favorite_folders ORDER BY folder_index ASC")
    abstract suspend fun getFolders(): List<FavoriteFolderEntity>

    // Upsert in place: REPLACE deletes the parent row and would trigger ON DELETE SET DEFAULT
    // on favorite_galleries, silently resetting every favorite to folder 0.
    @Upsert
    abstract suspend fun upsertFolders(folders: List<FavoriteFolderEntity>)

    @Query("DELETE FROM favorite_folders WHERE folder_index NOT IN (:folderIndices)")
    abstract suspend fun deleteFoldersNotIn(folderIndices: List<Int>): Int

    /**
     * Replaces the mirrored folder list. Favorites in removed folders fall back to folder 0 via
     * the `favorite_galleries.folder_index` foreign key (`ON DELETE SET DEFAULT`).
     */
    @Transaction
    open suspend fun replaceFolders(folders: List<FavoriteFolderEntity>) {
        val kept = folders.map { it.folderIndex }.distinct()
        if (kept.isEmpty()) return
        deleteFoldersNotIn(kept)
        upsertFolders(folders)
    }

    @Query(
        "SELECT * FROM favorite_galleries WHERE (:folderIndex IS NULL OR folder_index = :folderIndex) " +
            "ORDER BY favorited_at DESC, gid DESC LIMIT :limit OFFSET :offset",
    )
    abstract fun observeGalleries(
        folderIndex: Int?,
        limit: Int,
        offset: Int,
    ): Flow<List<FavoriteGalleryEntity>>

    @Query("SELECT gid FROM favorite_galleries")
    abstract fun observeAllGids(): Flow<List<Long>>

    @Query("SELECT * FROM favorite_galleries WHERE gid = :gid")
    abstract fun observeByGid(gid: Long): Flow<FavoriteGalleryEntity?>

    @Query("SELECT * FROM favorite_galleries WHERE gid = :gid AND token = :token")
    abstract suspend fun getByGidAndToken(gid: Long, token: String): FavoriteGalleryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertGallery(gallery: FavoriteGalleryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertGalleries(galleries: List<FavoriteGalleryEntity>)

    @Query("SELECT * FROM favorite_galleries WHERE gid IN (:gids)")
    abstract suspend fun getGalleriesByGids(gids: List<Long>): List<FavoriteGalleryEntity>

    @Query("DELETE FROM favorite_galleries WHERE gid = :gid AND token = :token")
    abstract suspend fun deleteGallery(gid: Long, token: String): Int

    @Query("DELETE FROM favorite_galleries WHERE gid IN (:gids)")
    abstract suspend fun deleteGalleriesByGids(gids: List<Long>): Int

    @Query(
        "UPDATE favorite_galleries SET folder_index = :targetFolder, synced_at = :syncedAt " +
            "WHERE gid IN (:gids)",
    )
    abstract suspend fun moveGalleriesByGids(gids: List<Long>, targetFolder: Int, syncedAt: Long): Int

    @Query(
        "UPDATE favorite_galleries SET folder_index = :folderIndex, synced_at = :syncedAt " +
            "WHERE gid = :gid AND token = :token",
    )
    abstract suspend fun moveGallery(gid: Long, token: String, folderIndex: Int, syncedAt: Long): Int

    @Query(
        "UPDATE favorite_folders SET gallery_count = MAX(0, gallery_count + :delta) " +
            "WHERE folder_index = :folderIndex",
    )
    abstract suspend fun adjustFolderCount(folderIndex: Int, delta: Int): Int

    @Query("DELETE FROM favorite_galleries WHERE folder_index = :folderIndex")
    abstract suspend fun deleteGalleriesInFolder(folderIndex: Int): Int

    @Query(
        "SELECT folder_index, COUNT(*) AS gallery_count FROM favorite_galleries " +
            "GROUP BY folder_index ORDER BY folder_index ASC",
    )
    abstract fun observeFolderCounts(): Flow<List<FolderGalleryCount>>

    @Query("SELECT COUNT(*) FROM favorite_galleries")
    abstract suspend fun count(): Int

    @Query("DELETE FROM favorite_galleries")
    abstract suspend fun clearGalleries()

    @Query("DELETE FROM favorite_folders")
    abstract suspend fun clearFolders()

    @Transaction
    open suspend fun clearAll() {
        clearGalleries()
        clearFolders()
    }
}

@Dao
abstract class SubscriptionDao {
    @Query("SELECT * FROM subscriptions ORDER BY weight DESC, namespace ASC, tag ASC")
    abstract fun observeAll(): Flow<List<SubscriptionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertAll(items: List<SubscriptionEntity>)

    @Query("DELETE FROM subscriptions WHERE namespace = :namespace AND tag = :tag")
    abstract suspend fun delete(namespace: String, tag: String): Int

    @Query("DELETE FROM subscriptions")
    abstract suspend fun clear()

    @Transaction
    open suspend fun replaceAll(items: List<SubscriptionEntity>) {
        clear()
        upsertAll(items)
    }

    @Query("SELECT COUNT(*) FROM subscriptions")
    abstract suspend fun count(): Int
}

@Dao
interface UploaderBlockDao {
    @Query("SELECT * FROM uploader_blocks ORDER BY created_at DESC, uploader ASC")
    fun observeAll(): Flow<List<UploaderBlockEntity>>

    @Query("SELECT uploader FROM uploader_blocks")
    suspend fun getAllUploaders(): List<String>

    @Query("SELECT EXISTS(SELECT 1 FROM uploader_blocks WHERE uploader = :uploader)")
    suspend fun isBlocked(uploader: String): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM uploader_blocks WHERE uploader = :uploader)")
    fun observeIsBlocked(uploader: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(block: UploaderBlockEntity)

    @Query("DELETE FROM uploader_blocks WHERE uploader = :uploader")
    suspend fun delete(uploader: String): Int

    @Query("DELETE FROM uploader_blocks")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM uploader_blocks")
    suspend fun count(): Int
}
