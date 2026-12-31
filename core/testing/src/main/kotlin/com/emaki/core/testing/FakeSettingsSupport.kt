package com.emaki.core.testing

import com.emaki.core.common.result.AppResult
import com.emaki.domain.diagnostics.DiagnosticsPackageRepository
import com.emaki.domain.maintenance.BackupImportOutcome
import com.emaki.domain.maintenance.BackupRepository
import com.emaki.domain.maintenance.BackupRestoreSummary
import com.emaki.domain.maintenance.CachePruneResult
import com.emaki.domain.maintenance.DownloadMigrationRepository
import com.emaki.domain.maintenance.DownloadMigrationResult
import com.emaki.domain.maintenance.MaintenanceRepository
import com.emaki.domain.maintenance.OrphanCleanupResult
import com.emaki.domain.maintenance.StorageUsage
import com.emaki.domain.network.NetworkDiagnostics
import com.emaki.domain.network.NetworkDiagnosticsRepository
import com.emaki.domain.settings.SettingsImportOutcome
import com.emaki.domain.settings.SettingsTransferRepository
import com.emaki.domain.update.AppReleaseInfo
import com.emaki.domain.update.AppUpdateRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** In-memory [NetworkDiagnosticsRepository] for settings/feature tests. */
class FakeNetworkDiagnosticsRepository(
    initial: NetworkDiagnostics = NetworkDiagnostics(),
) : NetworkDiagnosticsRepository {
    val diagnosticsFlow = MutableStateFlow(initial)

    override val diagnostics: Flow<NetworkDiagnostics> = diagnosticsFlow

    var refreshCount: Int = 0
        private set

    fun setDiagnostics(value: NetworkDiagnostics) {
        diagnosticsFlow.value = value
    }

    override suspend fun refresh() {
        refreshCount += 1
    }
}

/** In-memory [DiagnosticsPackageRepository] for settings tests. */
class FakeDiagnosticsPackageRepository(
    var exportResult: AppResult<String> = AppResult.Success("{\"format\":\"emaki.diagnostics\",\"version\":1}"),
) : DiagnosticsPackageRepository {
    var exportCalls: Int = 0
        private set

    override suspend fun export(): AppResult<String> {
        exportCalls += 1
        return exportResult
    }
}

/** In-memory [AppUpdateRepository] with a controllable GitHub release response. */
class FakeAppUpdateRepository(
    var result: AppResult<AppReleaseInfo> = AppResult.Success(
        AppReleaseInfo(version = "1.0.0", tagName = "v1.0.0"),
    ),
) : AppUpdateRepository {
    var checkCalls: Int = 0
        private set

    override suspend fun checkLatestRelease(): AppResult<AppReleaseInfo> {
        checkCalls += 1
        return result
    }
}

/** In-memory [SettingsTransferRepository] with controllable export payload and import outcome. */
class FakeSettingsTransferRepository(
    var exportResult: AppResult<String> = AppResult.Success("{}"),
    var importOutcome: AppResult<SettingsImportOutcome> = AppResult.Success(SettingsImportOutcome.Imported),
) : SettingsTransferRepository {
    var exportCalls: Int = 0
        private set
    val importedPayloads = mutableListOf<String>()

    override suspend fun exportSettings(): AppResult<String> {
        exportCalls += 1
        return exportResult
    }

    override suspend fun importSettings(payload: String): AppResult<SettingsImportOutcome> {
        importedPayloads += payload
        return importOutcome
    }
}

/** In-memory [BackupRepository] with controllable export payload and import outcome. */
class FakeBackupRepository(
    var exportResult: AppResult<String> = AppResult.Success("{}"),
    var importOutcome: AppResult<BackupImportOutcome> = AppResult.Success(
        BackupImportOutcome.Imported(BackupRestoreSummary()),
    ),
) : BackupRepository {
    var exportCalls: Int = 0
        private set
    val importedPayloads = mutableListOf<String>()

    override suspend fun exportBackup(): AppResult<String> {
        exportCalls += 1
        return exportResult
    }

    override suspend fun importBackup(payload: String): AppResult<BackupImportOutcome> {
        importedPayloads += payload
        return importOutcome
    }
}

/** In-memory [DownloadMigrationRepository] recording requested SAF tree URIs. */
class FakeDownloadMigrationRepository(
    var result: AppResult<DownloadMigrationResult> = AppResult.Success(DownloadMigrationResult()),
) : DownloadMigrationRepository {
    val requestedTreeUris = mutableListOf<String>()

    override suspend fun migrateCompletedDownloads(treeUri: String): AppResult<DownloadMigrationResult> {
        requestedTreeUris += treeUri
        return result
    }
}

/** In-memory [MaintenanceRepository] recording clear calls and returning controllable results. */
class FakeMaintenanceRepository : MaintenanceRepository {
    var clearCacheResult: AppResult<Unit> = AppResult.Success(Unit)
    var clearHistoryResult: AppResult<Unit> = AppResult.Success(Unit)
    var clearAllResult: AppResult<Unit> = AppResult.Success(Unit)
    var pruneResult: AppResult<CachePruneResult> = AppResult.Success(CachePruneResult())
    var storageUsageResult: AppResult<StorageUsage> = AppResult.Success(StorageUsage())
    var orphanCleanupResult: AppResult<OrphanCleanupResult> = AppResult.Success(OrphanCleanupResult())

    var clearCacheCalls: Int = 0
        private set
    var clearHistoryCalls: Int = 0
        private set
    var storageUsageCalls: Int = 0
        private set
    var cleanOrphanCalls: Int = 0
        private set

    override suspend fun clearCache(): AppResult<Unit> {
        clearCacheCalls += 1
        return clearCacheResult
    }

    override suspend fun clearHistory(): AppResult<Unit> {
        clearHistoryCalls += 1
        return clearHistoryResult
    }

    override suspend fun clearAllData(): AppResult<Unit> = clearAllResult

    override suspend fun pruneCache(): AppResult<CachePruneResult> = pruneResult

    override suspend fun storageUsage(): AppResult<StorageUsage> {
        storageUsageCalls += 1
        return storageUsageResult
    }

    override suspend fun cleanOrphanDownloads(): AppResult<OrphanCleanupResult> {
        cleanOrphanCalls += 1
        return orphanCleanupResult
    }
}
