package com.emaki.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.emaki.core.database.entity.GalleryDetailEntity
import com.emaki.core.database.entity.GallerySummaryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface GallerySummaryDao {
    @Query(
        "SELECT * FROM gallery_summaries ORDER BY cached_at DESC, gid DESC LIMIT :limit OFFSET :offset",
    )
    suspend fun page(limit: Int, offset: Int): List<GallerySummaryEntity>

    @Query(
        "SELECT * FROM gallery_summaries ORDER BY cached_at DESC, gid DESC LIMIT :limit OFFSET :offset",
    )
    fun observePage(limit: Int, offset: Int): Flow<List<GallerySummaryEntity>>

    @Query("SELECT * FROM gallery_summaries WHERE gid = :gid ORDER BY cached_at DESC LIMIT 1")
    suspend fun getByGid(gid: Long): GallerySummaryEntity?

    @Query("SELECT * FROM gallery_summaries WHERE gid = :gid ORDER BY cached_at DESC LIMIT 1")
    fun observeByGid(gid: Long): Flow<GallerySummaryEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: GallerySummaryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<GallerySummaryEntity>)

    @Query("DELETE FROM gallery_summaries WHERE gid = :gid")
    suspend fun deleteByGid(gid: Long): Int

    @Query("DELETE FROM gallery_summaries WHERE cached_at < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long): Int

    @Query("DELETE FROM gallery_summaries")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM gallery_summaries")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM gallery_summaries")
    fun observeCount(): Flow<Int>
}

@Dao
interface GalleryDetailDao {
    @Query("SELECT * FROM gallery_details WHERE gid = :gid ORDER BY cached_at DESC LIMIT 1")
    suspend fun getByGid(gid: Long): GalleryDetailEntity?

    @Query("SELECT * FROM gallery_details WHERE gid = :gid ORDER BY cached_at DESC LIMIT 1")
    fun observeByGid(gid: Long): Flow<GalleryDetailEntity?>

    @Query("SELECT DISTINCT gid FROM gallery_details WHERE is_favorited = 1")
    fun observeFavoritedGids(): Flow<List<Long>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: GalleryDetailEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<GalleryDetailEntity>)

    @Query("DELETE FROM gallery_details WHERE gid = :gid")
    suspend fun deleteByGid(gid: Long): Int

    @Query("DELETE FROM gallery_details WHERE cached_at < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long): Int

    @Query("DELETE FROM gallery_details")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM gallery_details")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM gallery_details")
    fun observeCount(): Flow<Int>
}
