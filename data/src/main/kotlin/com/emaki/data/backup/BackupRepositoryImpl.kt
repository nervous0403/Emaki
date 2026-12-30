package com.emaki.data.backup

import com.emaki.core.common.result.AppResult
import com.emaki.core.common.time.Clock
import com.emaki.core.common.time.SystemClock
import com.emaki.core.database.dao.BackupDao
import com.emaki.data.support.storageCall
import com.emaki.domain.maintenance.BackupImportOutcome
import com.emaki.domain.maintenance.BackupRepository
import com.emaki.domain.maintenance.BackupRestoreSummary
import com.emaki.domain.settings.SettingsRepository
import kotlinx.coroutines.flow.first

/**
 * Exports/imports the full local backup: settings (via the E7-02 group codec) plus user and
 * download metadata. Validation happens before any write; the Room merge is a single transaction.
 * Settings groups are written after the database transaction (two stores cannot share a
 * transaction). Cookies, uconfig and page files are outside the model and are never touched.
 */
class BackupRepositoryImpl(
    private val backupDao: BackupDao,
    private val settingsRepository: SettingsRepository,
    private val clock: Clock = SystemClock,
) : BackupRepository {
    override suspend fun exportBackup(): AppResult<String> = storageCall {
        val snapshot = BackupSnapshot(
            settings = settingsRepository.settings.first(),
            history = backupDao.readHistory(),
            bookmarks = backupDao.readBookmarks(),
            favoriteFolders = backupDao.readFavoriteFolders(),
            favoriteGalleries = backupDao.readFavoriteGalleries(),
            subscriptions = backupDao.readSubscriptions(),
            uploaderBlocks = backupDao.readUploaderBlocks(),
            downloadLabels = backupDao.readDownloadLabels(),
            downloadTasks = backupDao.readDownloadTasks(),
            downloadPages = backupDao.readDownloadPages(),
        )
        BackupCodec.encode(snapshot, clock.nowEpochMillis())
    }

    override suspend fun importBackup(payload: String): AppResult<BackupImportOutcome> =
        storageCall<BackupImportOutcome> {
            when (val decoded = BackupCodec.decode(payload)) {
                is BackupDecodeResult.Rejected -> BackupImportOutcome.Rejected(decoded.error)
                is BackupDecodeResult.Parsed -> {
                    val snapshot = decoded.snapshot
                    val counts = backupDao.importSnapshot(
                        history = snapshot.history,
                        bookmarks = snapshot.bookmarks,
                        favoriteFolders = snapshot.favoriteFolders,
                        favoriteGalleries = snapshot.favoriteGalleries,
                        subscriptions = snapshot.subscriptions,
                        uploaderBlocks = snapshot.uploaderBlocks,
                        labels = snapshot.downloadLabels,
                        tasks = snapshot.downloadTasks,
                        pages = snapshot.downloadPages,
                    )
                    if (decoded.hasSettings) {
                        val settings = snapshot.settings
                        settingsRepository.updateAppearance { settings.appearance }
                        settingsRepository.updateReading { settings.reading }
                        settingsRepository.updateDownload { settings.download }
                        settingsRepository.updateNetwork { settings.network }
                        settingsRepository.updateAdvanced { settings.advanced }
                    }
                    BackupImportOutcome.Imported(
                        BackupRestoreSummary(
                            settingsRestored = decoded.hasSettings,
                            historyRestored = counts.historyRestored,
                            bookmarksRestored = counts.bookmarksRestored,
                            favoriteFoldersRestored = counts.favoriteFoldersRestored,
                            favoriteGalleriesRestored = counts.favoriteGalleriesRestored,
                            subscriptionsRestored = counts.subscriptionsRestored,
                            uploaderBlocksRestored = counts.uploaderBlocksRestored,
                            labelsRestored = counts.labelsRestored,
                            tasksRestored = counts.tasksRestored,
                            pagesRestored = counts.pagesRestored,
                        ),
                    )
                }
            }
        }
}
