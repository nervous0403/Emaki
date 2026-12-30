package com.emaki.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.emaki.core.database.entity.QuickSearchEntity
import com.emaki.core.database.entity.SearchHistoryEntity
import com.emaki.core.database.entity.TagDefinitionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY searched_at DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<SearchHistoryEntity>>

    @Query("SELECT * FROM search_history WHERE query_key = :queryKey LIMIT 1")
    suspend fun getByQueryKey(queryKey: String): SearchHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: SearchHistoryEntity): Long

    @Query("DELETE FROM search_history WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM search_history WHERE query_key = :queryKey")
    suspend fun deleteByQueryKey(queryKey: String): Int

    @Query("DELETE FROM search_history")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM search_history")
    suspend fun count(): Int
}

@Dao
abstract class QuickSearchDao {
    @Query("SELECT * FROM quick_search ORDER BY sort_order ASC, id ASC")
    abstract fun observeAll(): Flow<List<QuickSearchEntity>>

    @Query("SELECT * FROM quick_search ORDER BY sort_order ASC, id ASC")
    abstract suspend fun getAll(): List<QuickSearchEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insert(item: QuickSearchEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertAll(items: List<QuickSearchEntity>)

    @Query("DELETE FROM quick_search WHERE id = :id")
    abstract suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM quick_search WHERE name = :name")
    abstract suspend fun deleteByName(name: String): Int

    @Query("DELETE FROM quick_search")
    abstract suspend fun clear()

    @Transaction
    open suspend fun replaceAll(items: List<QuickSearchEntity>) {
        clear()
        insertAll(items)
    }

    @Query("SELECT COUNT(*) FROM quick_search")
    abstract suspend fun count(): Int
}

@Dao
interface TagDefinitionDao {
    @Query(
        "SELECT * FROM tag_definitions WHERE namespace = :namespace ORDER BY tag ASC LIMIT :limit",
    )
    fun observeByNamespace(namespace: String, limit: Int): Flow<List<TagDefinitionEntity>>

    @Query(
        "SELECT * FROM tag_definitions WHERE tag LIKE :prefix || '%' " +
            "ORDER BY namespace ASC, tag ASC LIMIT :limit",
    )
    fun observeByTagPrefix(prefix: String, limit: Int): Flow<List<TagDefinitionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<TagDefinitionEntity>)

    @Query("DELETE FROM tag_definitions")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM tag_definitions")
    suspend fun count(): Int
}
