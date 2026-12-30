package com.emaki.core.testing

import com.emaki.core.common.result.AppResult
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.library.HistoryEntry
import com.emaki.domain.library.HistoryRepository
import com.emaki.domain.library.ReadingProgress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class FakeHistoryRepository(
    initial: List<HistoryEntry> = emptyList(),
    private val clock: () -> Long = { System.currentTimeMillis() },
) : HistoryRepository {
    val entries = MutableStateFlow(initial.sortedWith(HISTORY_ORDER))
    var onSave: suspend (HistoryEntry) -> AppResult<Unit> = { AppResult.Success(Unit) }
    var onClear: suspend () -> AppResult<Unit> = { AppResult.Success(Unit) }
    var onRemove: suspend (Long) -> AppResult<Boolean> = { gid ->
        AppResult.Success(entries.value.any { it.gid == gid })
    }
    var clearCalls: Int = 0
        private set

    override fun observeAll(): Flow<List<HistoryEntry>> = entries

    override suspend fun get(gid: Long): AppResult<HistoryEntry?> =
        AppResult.Success(entries.value.firstOrNull { it.gid == gid })

    override suspend fun save(entry: HistoryEntry): AppResult<Unit> {
        val result = onSave(entry)
        if (result is AppResult.Success) upsert(entry)
        return result
    }

    override suspend fun recordProgress(progress: ReadingProgress): AppResult<HistoryEntry> {
        val existing = entries.value.firstOrNull { it.gid == progress.gid }
        val totalPages = if (progress.totalPages > 0) progress.totalPages else existing?.totalPages ?: 0
        val readPage = if (totalPages > 0) {
            progress.readPage.coerceIn(0, totalPages)
        } else {
            progress.readPage.coerceAtLeast(0)
        }
        val merged = HistoryEntry(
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
            lastReadAt = clock(),
        )
        upsert(merged)
        return AppResult.Success(merged)
    }

    override suspend fun remove(gid: Long): AppResult<Boolean> {
        val result = onRemove(gid)
        if (result is AppResult.Success) {
            entries.value = entries.value.filterNot { it.gid == gid }
        }
        return result
    }

    override suspend fun clear(): AppResult<Unit> {
        clearCalls += 1
        val result = onClear()
        if (result is AppResult.Success) entries.value = emptyList()
        return result
    }

    private fun upsert(entry: HistoryEntry) {
        entries.value = (entries.value.filterNot { it.gid == entry.gid } + entry).sortedWith(HISTORY_ORDER)
    }

    private companion object {
        val HISTORY_ORDER: Comparator<HistoryEntry> =
            compareByDescending<HistoryEntry> { it.lastReadAt }.thenByDescending { it.gid }
    }
}
