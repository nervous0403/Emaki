package com.emaki.domain.maintenance

import com.emaki.core.common.result.AppResult

/** Versioned plain-JSON full backup format. Never contains cookies, uconfig or page files. */
object BackupFormat {
    const val ID: String = "emaki.backup"
    const val CURRENT_VERSION: Int = 1
    const val CHECKSUM_PREFIX: String = "sha256:"
}

enum class BackupError {
    EMPTY,
    MALFORMED,
    UNSUPPORTED_VERSION,
    CHECKSUM_MISMATCH,
    NO_DATA,
    INVALID_VALUES,
}

data class BackupRestoreSummary(
    val settingsRestored: Boolean = false,
    val historyRestored: Int = 0,
    val bookmarksRestored: Int = 0,
    val favoriteFoldersRestored: Int = 0,
    val favoriteGalleriesRestored: Int = 0,
    val subscriptionsRestored: Int = 0,
    val uploaderBlocksRestored: Int = 0,
    val labelsRestored: Int = 0,
    val tasksRestored: Int = 0,
    val pagesRestored: Int = 0,
) {
    val totalRecords: Int
        get() = historyRestored + bookmarksRestored + favoriteFoldersRestored +
            favoriteGalleriesRestored + subscriptionsRestored + uploaderBlocksRestored +
            labelsRestored + tasksRestored + pagesRestored
}

sealed interface BackupImportOutcome {
    data class Imported(val summary: BackupRestoreSummary) : BackupImportOutcome

    data class Rejected(val error: BackupError) : BackupImportOutcome
}

/**
 * Full local backup of settings and user metadata (favorites/history/bookmarks/subscriptions,
 * blocked uploaders, download labels and task metadata). Deliberately excludes cookies, uconfig
 * and page files. Import validates format, version and checksum before writing anything and
 * merges by natural keys: existing local download tasks stay authoritative, backup rows fill in
 * missing entries and win conflicts on metadata tables.
 */
interface BackupRepository {
    suspend fun exportBackup(): AppResult<String>

    suspend fun importBackup(payload: String): AppResult<BackupImportOutcome>
}
