package com.emaki.data.repository

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.time.Clock
import com.emaki.core.common.time.SystemClock
import com.emaki.core.database.dao.UploaderBlockDao
import com.emaki.core.database.entity.UploaderBlockEntity
import com.emaki.data.support.storageCall
import com.emaki.domain.library.UploaderBlockRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class UploaderBlockRepositoryImpl(
    private val uploaderBlockDao: UploaderBlockDao,
    private val clock: Clock = SystemClock,
) : UploaderBlockRepository {
    override fun observeBlocked(): Flow<List<String>> =
        uploaderBlockDao.observeAll().map { rows -> rows.map { it.uploader } }

    override suspend fun block(uploader: String): AppResult<Unit> {
        val clean = uploader.trim()
        if (clean.isEmpty()) {
            return AppResult.Failure(
                AppError.Parse(pageType = "uploader_block", missingFields = listOf("uploader")),
            )
        }
        return storageCall {
            uploaderBlockDao.upsert(
                UploaderBlockEntity(uploader = clean, createdAt = clock.nowEpochMillis()),
            )
            Unit
        }
    }

    override suspend fun unblock(uploader: String): AppResult<Unit> =
        storageCall {
            uploaderBlockDao.delete(uploader.trim())
            Unit
        }
}
