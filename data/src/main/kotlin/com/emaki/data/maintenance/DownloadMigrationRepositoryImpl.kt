package com.emaki.data.maintenance

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.database.EmakiDatabase
import com.emaki.domain.download.DownloadPageStatus
import com.emaki.domain.download.DownloadTaskStatus
import com.emaki.domain.maintenance.DownloadMigrationErrors
import com.emaki.domain.maintenance.DownloadMigrationRepository
import com.emaki.domain.maintenance.DownloadMigrationResult
import com.emaki.domain.maintenance.DownloadMigrationRules
import com.emaki.domain.maintenance.MigrationFolderTarget
import com.emaki.domain.maintenance.SafTreeStore
import com.emaki.domain.settings.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Copies every completed download's page files into a user-chosen SAF tree:
 * `<chosen>/Emaki/<task folder per naming rule>/page_0001.<ext>`. Each written document is read
 * back and compared byte-for-byte before the task counts as migrated. On any failure every folder
 * written by this run is deleted (best effort) and the recorded storage location is left untouched;
 * local app-private files are never deleted, so offline reading keeps working. On success the tree
 * URI is recorded in `DownloadSettings.storageLocation`.
 */
class DownloadMigrationRepositoryImpl(
    private val database: EmakiDatabase,
    private val settingsRepository: SettingsRepository,
    private val treeStore: SafTreeStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : DownloadMigrationRepository {
    override suspend fun migrateCompletedDownloads(treeUri: String): AppResult<DownloadMigrationResult> {
        if (!isTreeUri(treeUri)) return failure(DownloadMigrationErrors.INVALID_TREE_URI)
        return withContext(ioDispatcher) {
            try {
                migrate(treeUri.trim())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppResult.Failure(AppError.Storage(detail = e::class.simpleName))
            }
        }
    }

    private suspend fun migrate(treeUri: String): AppResult<DownloadMigrationResult> {
        val tasks = database.downloadDao().getAllTasks()
        val pagesByTask = database.downloadDao().getAllPages().groupBy { it.taskId }
        val migratable = tasks.filter { task ->
            task.status == DownloadTaskStatus.COMPLETED.name &&
                pagesByTask[task.id].orEmpty().any {
                    it.status == DownloadPageStatus.DONE.name && !it.filePath.isNullOrBlank()
                }
        }
        if (migratable.isEmpty()) return failure(DownloadMigrationErrors.NO_COMPLETED_DOWNLOADS)
        val namingRule = settingsRepository.download.first().namingRule
        val targets = migratable.map { MigrationFolderTarget(it.id, it.gid, it.title) }
        val folderNames = DownloadMigrationRules.assignDirectoryNames(namingRule, targets)
        val rootDirUri = treeStore.ensureDirectory(treeUri, DownloadMigrationRules.SAF_ROOT_FOLDER)
            ?: return failure(DownloadMigrationErrors.SAF_UNAVAILABLE)

        val writtenTaskDirs = mutableListOf<String>()
        var exportedTasks = 0
        var exportedFiles = 0
        var exportedBytes = 0L
        try {
            migratable.forEach { task ->
                val folderName = folderNames.getValue(task.id)
                val taskDirUri = treeStore.ensureDirectory(rootDirUri, folderName)
                    ?: throw MigrationFailure(DownloadMigrationErrors.SAF_UNAVAILABLE)
                writtenTaskDirs += taskDirUri
                val donePages = pagesByTask[task.id].orEmpty()
                    .filter { it.status == DownloadPageStatus.DONE.name && !it.filePath.isNullOrBlank() }
                    .sortedBy { it.pageIndex }
                donePages.forEach { page ->
                    val source = File(page.filePath.orEmpty())
                    if (!source.isFile) throw MigrationFailure(DownloadMigrationErrors.SOURCE_MISSING)
                    val bytes = source.readBytes()
                    val fileName = DownloadMigrationRules.pageFileName(page.pageIndex, source.name)
                    val mimeType = DownloadMigrationRules.mimeTypeFor(fileName)
                    if (!treeStore.writeFile(taskDirUri, fileName, mimeType, bytes)) {
                        throw MigrationFailure(DownloadMigrationErrors.WRITE_FAILED)
                    }
                    val verify = treeStore.readFile(taskDirUri, fileName)
                    if (verify == null || !verify.contentEquals(bytes)) {
                        throw MigrationFailure(DownloadMigrationErrors.VERIFY_FAILED)
                    }
                    exportedFiles += 1
                    exportedBytes += bytes.size.toLong()
                }
                exportedTasks += 1
            }
        } catch (e: MigrationFailure) {
            rollback(writtenTaskDirs)
            return failure(e.code)
        } catch (e: CancellationException) {
            rollback(writtenTaskDirs)
            throw e
        } catch (e: Exception) {
            rollback(writtenTaskDirs)
            return AppResult.Failure(AppError.Storage(detail = e::class.simpleName))
        }

        val recorded = runCatching {
            settingsRepository.updateDownload { it.copy(storageLocation = treeUri) }
        }.isSuccess
        if (!recorded) {
            rollback(writtenTaskDirs)
            return failure(DownloadMigrationErrors.RECORD_FAILED)
        }
        return AppResult.Success(
            DownloadMigrationResult(
                exportedTasks = exportedTasks,
                exportedFiles = exportedFiles,
                exportedBytes = exportedBytes,
            ),
        )
    }

    private suspend fun rollback(directoryUris: List<String>) {
        directoryUris.reversed().distinct().forEach { uri ->
            runCatching { treeStore.deleteDirectory(uri) }
        }
    }

    private fun isTreeUri(uri: String): Boolean {
        val trimmed = uri.trim()
        return trimmed.startsWith("content://") && trimmed.contains("/tree/")
    }

    private fun failure(code: String): AppResult.Failure = AppResult.Failure(AppError.Storage(detail = code))

    private class MigrationFailure(val code: String) : Exception(code)
}
