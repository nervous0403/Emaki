package com.emaki.domain.maintenance

import com.emaki.core.common.result.AppResult

/**
 * Cache capacity policy applied by [MaintenanceRepository.pruneCache]. Only cache-class tables
 * are affected; user data and downloads are never pruned.
 */
data class CacheRetentionPolicy(
    val summaryMaxAgeMillis: Long = DEFAULT_SUMMARY_MAX_AGE_MILLIS,
    val detailMaxAgeMillis: Long = DEFAULT_DETAIL_MAX_AGE_MILLIS,
    val tagDefinitionMaxAgeMillis: Long = DEFAULT_TAG_DEFINITION_MAX_AGE_MILLIS,
    val maxSearchHistoryEntries: Int = DEFAULT_MAX_SEARCH_HISTORY_ENTRIES,
) {
    init {
        require(summaryMaxAgeMillis >= 0) { "summaryMaxAgeMillis must be >= 0" }
        require(detailMaxAgeMillis >= 0) { "detailMaxAgeMillis must be >= 0" }
        require(tagDefinitionMaxAgeMillis >= 0) { "tagDefinitionMaxAgeMillis must be >= 0" }
        require(maxSearchHistoryEntries >= 0) { "maxSearchHistoryEntries must be >= 0" }
    }

    companion object {
        const val DAY_MILLIS = 24L * 60 * 60 * 1000
        const val DEFAULT_SUMMARY_MAX_AGE_MILLIS = 7 * DAY_MILLIS
        const val DEFAULT_DETAIL_MAX_AGE_MILLIS = 7 * DAY_MILLIS
        const val DEFAULT_TAG_DEFINITION_MAX_AGE_MILLIS = 30 * DAY_MILLIS
        const val DEFAULT_MAX_SEARCH_HISTORY_ENTRIES = 20
    }
}

data class CachePruneResult(
    val summariesRemoved: Int = 0,
    val detailsRemoved: Int = 0,
    val tagDefinitionsRemoved: Int = 0,
    val searchHistoryRemoved: Int = 0,
) {
    val totalRemoved: Int
        get() = summariesRemoved + detailsRemoved + tagDefinitionsRemoved + searchHistoryRemoved
}

/** Storage breakdown for the storage management page; byte counts come from real directories. */
data class StorageUsage(
    val downloadBytes: Long = 0L,
    val cacheBytes: Long = 0L,
    val databaseBytes: Long = 0L,
    val apkBytes: Long = 0L,
    val orphanFiles: Int = 0,
    val orphanBytes: Long = 0L,
) {
    val totalBytes: Long
        get() = downloadBytes + cacheBytes + databaseBytes + apkBytes
}

data class OrphanCleanupResult(
    val removedFiles: Int = 0,
    val removedDirs: Int = 0,
    val freedBytes: Long = 0L,
)

data class DownloadMigrationResult(
    val exportedTasks: Int = 0,
    val exportedFiles: Int = 0,
    val exportedBytes: Long = 0L,
)

/**
 * Minimal document-tree surface needed to write verified copies into a user-chosen SAF directory.
 * Production uses `DocumentsContract`; tests inject an in-memory implementation.
 */
interface SafTreeStore {
    /** Finds or creates a child directory named [displayName] under [treeUri]; null on failure. */
    suspend fun ensureDirectory(treeUri: String, displayName: String): String?

    /** Writes [bytes] as a document named [displayName] inside the directory; true on success. */
    suspend fun writeFile(directoryUri: String, displayName: String, mimeType: String, bytes: ByteArray): Boolean

    /** Reads back a named document from the directory; null when absent or unreadable. */
    suspend fun readFile(directoryUri: String, displayName: String): ByteArray?

    /** Deletes a directory written by a migration (best effort, used for rollback). */
    suspend fun deleteDirectory(directoryUri: String): Boolean
}

/** Copies completed downloads into a custom SAF tree with per-file verification. */
interface DownloadMigrationRepository {
    suspend fun migrateCompletedDownloads(treeUri: String): AppResult<DownloadMigrationResult>
}

/**
 * Data cleanup entry points with disjoint responsibilities:
 * - [clearCache]: only cache-class tables and cache directories; history/favorites/downloads/labels stay intact.
 * - [clearHistory]: only reading history.
 * - [clearAllData]: wipes every table and restores the built-in default download label
 *   (equivalent to clearing app storage / uninstalling).
 * - [pruneCache]: enforces cache capacity limits on cache-class tables only.
 * - [storageUsage]: real on-disk breakdown (downloads/cache/database/APK) plus orphan estimate.
 * - [cleanOrphanDownloads]: removes orphan download directories and stale archive temp files;
 *   never touches directories of existing tasks or referenced page files.
 */
interface MaintenanceRepository {
    suspend fun clearCache(): AppResult<Unit>

    suspend fun clearHistory(): AppResult<Unit>

    suspend fun clearAllData(): AppResult<Unit>

    suspend fun pruneCache(): AppResult<CachePruneResult>

    suspend fun storageUsage(): AppResult<StorageUsage>

    suspend fun cleanOrphanDownloads(): AppResult<OrphanCleanupResult>
}
