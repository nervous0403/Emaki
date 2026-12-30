package com.emaki.data.maintenance

import com.emaki.domain.download.DownloadStorageNaming
import com.emaki.domain.maintenance.OrphanCleanupResult
import com.emaki.domain.maintenance.StorageUsage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Real on-disk storage accounting and safe orphan cleanup for app-private storage:
 * - downloads live under [downloadsDir] (short-UUID task folders, legacy `task_<id>`, `import_*`,
 *   `.import_*`, `.archive_*.zip`);
 * - children of [cacheDir] are disposable cache (reader page cache, share temp files);
 * - database files and the installed APK are measured for reporting only.
 *
 * Orphan cleanup only removes entries that cannot belong to an existing task: short-UUID task
 * folders not matching any queued task, legacy `task_<id>` directories whose id is not in the
 * queue, leftover `.import_*` temp directories, `import_*` directories containing no referenced
 * page file, and `.archive_*.zip` temp archives while no archive download is active. Directories
 * of existing tasks and every referenced page file are always kept, so running or completed
 * downloads are never affected.
 */
class LocalStorageManager(
    private val downloadsDir: File?,
    private val cacheDir: File?,
    private val databaseFiles: () -> List<File> = { emptyList() },
    private val apkFile: () -> File? = { null },
    private val hasActiveArchive: () -> Boolean = { false },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun usage(taskIds: Set<Long>, referencedFiles: Set<String>): StorageUsage =
        withContext(ioDispatcher) {
            val orphans = scanOrphans(taskIds, referencedFiles)
            StorageUsage(
                downloadBytes = downloadsDir?.let(::treeBytes) ?: 0L,
                cacheBytes = cacheDir?.let(::treeBytes) ?: 0L,
                databaseBytes = databaseFiles().filter { it.isFile }.sumOf { it.length() },
                apkBytes = apkFile()?.takeIf { it.isFile }?.length() ?: 0L,
                orphanFiles = orphans.sumOf { it.files },
                orphanBytes = orphans.sumOf { it.bytes },
            )
        }

    suspend fun cleanOrphans(taskIds: Set<Long>, referencedFiles: Set<String>): OrphanCleanupResult =
        withContext(ioDispatcher) {
            val orphans = scanOrphans(taskIds, referencedFiles)
            var removedFiles = 0
            var removedDirs = 0
            var freedBytes = 0L
            orphans.forEach { orphan ->
                val file = File(orphan.absolutePath)
                if (!file.exists()) return@forEach
                if (orphan.directory) {
                    val stats = treeStats(file)
                    runCatching { file.deleteRecursively() }
                    if (!file.exists()) {
                        removedDirs += 1
                        removedFiles += stats.files
                        freedBytes += stats.bytes
                    }
                } else if (runCatching { file.delete() }.getOrDefault(false)) {
                    removedFiles += 1
                    freedBytes += orphan.bytes
                }
            }
            OrphanCleanupResult(
                removedFiles = removedFiles,
                removedDirs = removedDirs,
                freedBytes = freedBytes,
            )
        }

    /** Removes every child of [cacheDir]; downloads and user data live elsewhere and stay intact. */
    suspend fun clearCacheDirectory() {
        withContext(ioDispatcher) {
            val root = cacheDir ?: return@withContext
            root.listFiles()?.forEach { child -> runCatching { child.deleteRecursively() } }
        }
    }

    private data class OrphanEntry(
        val absolutePath: String,
        val directory: Boolean,
        val files: Int,
        val bytes: Long,
    )

    private data class TreeStats(val files: Int, val bytes: Long)

    private fun scanOrphans(taskIds: Set<Long>, referencedFiles: Set<String>): List<OrphanEntry> {
        val root = downloadsDir ?: return emptyList()
        if (!root.isDirectory) return emptyList()
        val referencedPaths = referencedFiles.map { File(it).absolutePath }.toSet()
        val referencedDirs = referencedPaths.mapNotNull { File(it).parentFile?.absolutePath }.toSet()
        val expectedTaskDirs = taskIds.map { DownloadStorageNaming.folderName(it) }.toSet()
        val children = root.listFiles()?.sortedBy { it.name }.orEmpty()
        val result = mutableListOf<OrphanEntry>()
        children.forEach { child ->
            val path = child.absolutePath
            if (child.isDirectory) {
                val name = child.name
                val orphan = when {
                    name.startsWith(TASK_DIR_PREFIX) -> {
                        val id = name.removePrefix(TASK_DIR_PREFIX).toLongOrNull()
                        id == null || id !in taskIds
                    }
                    DownloadStorageNaming.isFolderName(name) -> name !in expectedTaskDirs
                    name.startsWith(IMPORT_TEMP_PREFIX) -> true
                    name.startsWith(IMPORT_DIR_PREFIX) -> path !in referencedDirs
                    else -> false
                }
                if (orphan) {
                    val stats = treeStats(child)
                    result += OrphanEntry(path, directory = true, files = stats.files, bytes = stats.bytes)
                }
            } else if (child.name.startsWith(ARCHIVE_TEMP_PREFIX) &&
                child.name.endsWith(ARCHIVE_TEMP_SUFFIX) &&
                !hasActiveArchive() &&
                path !in referencedPaths
            ) {
                result += OrphanEntry(path, directory = false, files = 1, bytes = child.length())
            }
        }
        return result
    }

    private fun treeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun treeStats(file: File): TreeStats {
        if (!file.exists()) return TreeStats(0, 0L)
        if (file.isFile) return TreeStats(1, file.length())
        var files = 0
        var bytes = 0L
        file.walkTopDown().forEach { child ->
            if (child.isFile) {
                files += 1
                bytes += child.length()
            }
        }
        return TreeStats(files, bytes)
    }

    private companion object {
        const val TASK_DIR_PREFIX = "task_"
        const val IMPORT_TEMP_PREFIX = ".import_"
        const val IMPORT_DIR_PREFIX = "import_"
        const val ARCHIVE_TEMP_PREFIX = ".archive_"
        const val ARCHIVE_TEMP_SUFFIX = ".zip"
    }
}
