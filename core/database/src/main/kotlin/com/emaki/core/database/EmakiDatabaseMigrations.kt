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

    /** Rebuilds bookmarks for per-page bookmarks with color; legacy gallery rows map to page 1. */
    private val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `bookmarks_new` (" +
                    "`gid` INTEGER NOT NULL, " +
                    "`page` INTEGER NOT NULL, " +
                    "`token` TEXT, " +
                    "`title` TEXT, " +
                    "`title_jpn` TEXT, " +
                    "`category` TEXT NOT NULL, " +
                    "`uploader` TEXT, " +
                    "`posted_at` TEXT, " +
                    "`thumb_url` TEXT, " +
                    "`rating` REAL, " +
                    "`language` TEXT, " +
                    "`note` TEXT, " +
                    "`color` TEXT NOT NULL, " +
                    "`created_at` INTEGER NOT NULL, " +
                    "`updated_at` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`gid`, `page`))",
            )
            db.execSQL(
                "INSERT INTO `bookmarks_new` " +
                    "(`gid`, `page`, `token`, `title`, `title_jpn`, `category`, `uploader`, " +
                    "`posted_at`, `thumb_url`, `rating`, `language`, `note`, `color`, " +
                    "`created_at`, `updated_at`) " +
                    "SELECT `gid`, CASE WHEN `page` > 0 THEN `page` ELSE 1 END, `token`, `title`, " +
                    "`title_jpn`, `category`, `uploader`, `posted_at`, `thumb_url`, `rating`, " +
                    "`language`, `note`, 'PRIMARY', `created_at`, `updated_at` FROM `bookmarks`",
            )
            db.execSQL("DROP TABLE `bookmarks`")
            db.execSQL("ALTER TABLE `bookmarks_new` RENAME TO `bookmarks`")
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_bookmarks_created_at` ON `bookmarks` (`created_at`)",
            )
        }
    }

    /** Stores the multi-label assignment of a download task as a JSON array of label ids. */
    private val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE download_tasks ADD COLUMN label_ids TEXT")
            db.execSQL(
                "UPDATE download_tasks SET label_ids = '[' || label_id || ']' " +
                    "WHERE label_ids IS NULL",
            )
        }
    }

    /** Adds device-local favorite folders/galleries and seeds the default local folder. */
    private val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `local_favorite_folders` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`name` TEXT NOT NULL, " +
                    "`sort_order` INTEGER NOT NULL, " +
                    "`created_at` INTEGER NOT NULL, " +
                    "`updated_at` INTEGER NOT NULL)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `local_favorite_galleries` (" +
                    "`gid` INTEGER NOT NULL, " +
                    "`token` TEXT NOT NULL, " +
                    "`folder_id` INTEGER NOT NULL, " +
                    "`title` TEXT NOT NULL, " +
                    "`title_jpn` TEXT, " +
                    "`category` TEXT NOT NULL, " +
                    "`uploader` TEXT, " +
                    "`posted_at` TEXT, " +
                    "`thumb_url` TEXT, " +
                    "`page_count` INTEGER, " +
                    "`rating` REAL, " +
                    "`tags_json` TEXT, " +
                    "`favorited_at` INTEGER NOT NULL, " +
                    "`updated_at` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`gid`))",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_local_favorite_galleries_folder_id` " +
                    "ON `local_favorite_galleries` (`folder_id`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_local_favorite_galleries_favorited_at` " +
                    "ON `local_favorite_galleries` (`favorited_at`)",
            )
            db.execSQL(
                "INSERT OR IGNORE INTO local_favorite_folders " +
                    "(id, name, sort_order, created_at, updated_at) VALUES (1, '本地收藏夹', 0, 0, 0)",
            )
        }
    }

    val ALL: Array<Migration> = arrayOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6,
        MIGRATION_6_7,
    )
}
