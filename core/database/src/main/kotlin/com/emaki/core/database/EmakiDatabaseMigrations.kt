package com.emaki.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Registry of explicit schema migrations. Every schema change must bump [EmakiDatabase.VERSION]
 * and register a contiguous [Migration] step here (v1 -> v2, v2 -> v3, ...). Destructive
 * migration fallback is intentionally never configured.
 */
object EmakiDatabaseMigrations {
    /** Adds retry/attempt counters required by the download state machine (E6-01). */
    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE download_tasks ADD COLUMN retry_count INTEGER NOT NULL DEFAULT 0",
            )
            db.execSQL(
                "ALTER TABLE download_pages ADD COLUMN attempt_count INTEGER NOT NULL DEFAULT 0",
            )
        }
    }

    /** Records the source gallery gid of site-archive imports for duplicate detection (E7-03). */
    private val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE download_tasks ADD COLUMN source_gid INTEGER")
        }
    }

    /** Stores the gallery upload time shown on the download detail page. */
    private val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE download_tasks ADD COLUMN posted_at TEXT")
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
}
