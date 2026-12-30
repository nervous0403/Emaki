package com.emaki.domain.maintenance

/** Error detail codes carried by [com.emaki.core.common.result.AppError.Storage] for migrations. */
object DownloadMigrationErrors {
    const val INVALID_TREE_URI = "invalid_tree_uri"
    const val NO_COMPLETED_DOWNLOADS = "no_completed_downloads"
    const val SAF_UNAVAILABLE = "saf_unavailable"
    const val SOURCE_MISSING = "source_missing"
    const val WRITE_FAILED = "saf_write_failed"
    const val VERIFY_FAILED = "verify_failed"
    const val RECORD_FAILED = "record_storage_location_failed"
}
