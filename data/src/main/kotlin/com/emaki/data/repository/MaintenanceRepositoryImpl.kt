package com.emaki.data.repository

import com.emaki.core.common.result.AppResult
import com.emaki.core.common.time.Clock
import com.emaki.core.common.time.SystemClock
import com.emaki.core.database.dao.MaintenanceDao
import com.emaki.data.maintenance.LocalStorageManager
import com.emaki.data.support.storageCall
import com.emaki.domain.maintenance.CachePruneResult
import com.emaki.domain.maintenance.CacheRetentionPolicy
import com.emaki.domain.maintenance.MaintenanceRepository
import com.emaki.domain.maintenance.OrphanCleanupResult
import com.emaki.domain.maintenance.StorageUsage

class MaintenanceRepositoryImpl(
    private val maintenanceDao: MaintenanceDao,
    private val clock: Clock = SystemClock,
    private val policy: CacheRetentionPolicy = CacheRetentionPolicy(),
    private val storageManager: LocalStorageManager? = null,
) : MaintenanceRepository {
    /** Clears cache-class tables and the cache directory; downloads and user data stay intact. */
    override suspend fun clearCache(): AppResult<Unit> = storageCall {
        maintenanceDao.clearCache()
        storageManager?.clearCacheDirectory()
    }

    override suspend fun clearHistory(): AppResult<Unit> =
        storageCall { maintenanceDao.clearHistoryEntries() }

    override suspend fun clearAllData(): AppResult<Unit> =
        storageCall { maintenanceDao.clearAllData() }

    override suspend fun pruneCache(): AppResult<CachePruneResult> = storageCall {
        val now = clock.nowEpochMillis()
        val counts = maintenanceDao.pruneCache(
            summaryCutoff = now - policy.summaryMaxAgeMillis,
            detailCutoff = now - policy.detailMaxAgeMillis,
            tagDefinitionCutoff = now - policy.tagDefinitionMaxAgeMillis,
            maxSearchHistory = policy.maxSearchHistoryEntries,
        )
        CachePruneResult(
            summariesRemoved = counts.summariesRemoved,
            detailsRemoved = counts.detailsRemoved,
            tagDefinitionsRemoved = counts.tagDefinitionsRemoved,
            searchHistoryRemoved = counts.searchHistoryRemoved,
        )
    }

    override suspend fun storageUsage(): AppResult<StorageUsage> = storageCall {
        val manager = storageManager ?: return@storageCall StorageUsage()
        manager.usage(
            taskIds = maintenanceDao.downloadTaskIds().toSet(),
            referencedFiles = maintenanceDao.downloadPageFilePaths().toSet(),
        )
    }

    override suspend fun cleanOrphanDownloads(): AppResult<OrphanCleanupResult> = storageCall {
        val manager = storageManager ?: return@storageCall OrphanCleanupResult()
        manager.cleanOrphans(
            taskIds = maintenanceDao.downloadTaskIds().toSet(),
            referencedFiles = maintenanceDao.downloadPageFilePaths().toSet(),
        )
    }
}
