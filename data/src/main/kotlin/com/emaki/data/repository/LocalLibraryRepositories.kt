package com.emaki.data.repository

import com.emaki.core.common.result.AppResult
import com.emaki.core.common.time.Clock
import com.emaki.core.common.time.SystemClock
import com.emaki.core.database.dao.BookmarkDao
import com.emaki.core.database.dao.HistoryDao
import com.emaki.data.mapper.toDomain
import com.emaki.data.mapper.toEntity
import com.emaki.data.support.storageCall
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.library.Bookmark
import com.emaki.domain.library.BookmarksRepository
import com.emaki.domain.library.HistoryEntry
import com.emaki.domain.library.HistoryRepository
import com.emaki.domain.library.ReadingProgress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class HistoryRepositoryImpl(
    private val historyDao: HistoryDao,
    private val clock: Clock = SystemClock,
    private val maxEntries: Int = DEFAULT_HISTORY_MAX_ENTRIES,
) : HistoryRepository {
    init {
        require(maxEntries > 0) { "maxEntries must be > 0" }
    }

    override fun observeAll(): Flow<List<HistoryEntry>> =
        historyDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun get(gid: Long): AppResult<HistoryEntry?> =
        storageCall { historyDao.getByGid(gid)?.toDomain() }

    override suspend fun save(entry: HistoryEntry): AppResult<Unit> =
        storageCall {
            historyDao.upsertAndTrim(entry.toEntity(), maxEntries)
            Unit
        }

    override suspend fun recordProgress(progress: ReadingProgress): AppResult<HistoryEntry> =
        storageCall {
            val existing = historyDao.getByGid(progress.gid)?.toDomain()
            val merged = mergeHistory(existing, progress, clock.nowEpochMillis())
            historyDao.upsertAndTrim(merged.toEntity(), maxEntries)
            merged
        }

    override suspend fun remove(gid: Long): AppResult<Boolean> =
        storageCall { historyDao.deleteByGid(gid) > 0 }

    override suspend fun clear(): AppResult<Unit> =
        storageCall { historyDao.clear() }

    private fun mergeHistory(
        existing: HistoryEntry?,
        progress: ReadingProgress,
        nowMillis: Long,
    ): HistoryEntry {
        val totalPages = if (progress.totalPages > 0) progress.totalPages else existing?.totalPages ?: 0
        val readPage = if (totalPages > 0) {
            progress.readPage.coerceIn(0, totalPages)
        } else {
            progress.readPage.coerceAtLeast(0)
        }
        return HistoryEntry(
            gid = progress.gid,
            token = progress.token ?: existing?.token,
            title = progress.title ?: existing?.title,
            titleJpn = progress.titleJpn ?: existing?.titleJpn,
            category = if (progress.category != GalleryCategory.UNKNOWN) {
                progress.category
            } else {
                existing?.category ?: GalleryCategory.UNKNOWN
            },
            uploader = progress.uploader ?: existing?.uploader,
            postedAt = progress.postedAt ?: existing?.postedAt,
            thumbUrl = progress.thumbUrl ?: existing?.thumbUrl,
            rating = progress.rating ?: existing?.rating,
            language = progress.language ?: existing?.language,
            readPage = readPage,
            totalPages = totalPages,
            lastReadAt = nowMillis,
        )
    }

    companion object {
        const val DEFAULT_HISTORY_MAX_ENTRIES = 500
    }
}

class BookmarksRepositoryImpl(
    private val bookmarkDao: BookmarkDao,
) : BookmarksRepository {
    override fun observeAll(): Flow<List<Bookmark>> =
        bookmarkDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun get(gid: Long, page: Int): AppResult<Bookmark?> =
        storageCall { bookmarkDao.getByGidAndPage(gid, page)?.toDomain() }

    override suspend fun save(bookmark: Bookmark): AppResult<Unit> =
        storageCall {
            bookmarkDao.upsert(bookmark.toEntity())
            Unit
        }

    override suspend fun remove(gid: Long, page: Int): AppResult<Boolean> =
        storageCall { bookmarkDao.deleteByGidAndPage(gid, page) > 0 }

    override suspend fun clear(): AppResult<Unit> =
        storageCall { bookmarkDao.clear() }
}
