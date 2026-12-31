package com.emaki.core.database

import android.app.Application
import android.content.Context
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.emaki.core.database.entity.DownloadLabelEntity
import com.emaki.core.database.entity.HistoryEntryEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class DatabaseMigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        EmakiDatabase::class.java,
        emptyList(),
        DatabaseTestSupport.PathSafeOpenHelperFactory(),
    )

    private val createdDatabases = mutableListOf<String>()

    @After
    fun tearDown() {
        createdDatabases.forEach { context.deleteDatabase(it) }
    }

    private fun newDbName(prefix: String): String =
        "$prefix-${System.nanoTime()}.db".also { createdDatabases += it }

    @Test
    fun exportedV1SchemaCreatesAllTables() {
        val db = helper.createDatabase(newDbName("v1-schema"), 1)
        try {
            val tables = mutableSetOf<String>()
            db.query(
                "SELECT name FROM sqlite_master WHERE type = 'table' " +
                    "AND name NOT LIKE 'sqlite_%' " +
                    "AND name != 'android_metadata' AND name != 'room_master_table'",
            ).use { cursor ->
                while (cursor.moveToNext()) tables += cursor.getString(0)
            }
            assertEquals(EXPECTED_TABLES, tables)
        } finally {
            db.close()
        }
    }

    @Test
    fun databaseCreatedFromExportedSchemaOpensWithProductionBuilder() = runBlocking {
        val dbName = newDbName("v1-open")
        helper.createDatabase(dbName, 1).close()

        val db = EmakiDatabase.create(context, dbName)
        try {
            assertTrue(db.downloadDao().getLabels().isEmpty())
            db.maintenanceDao().clearCache()
        } finally {
            db.close()
        }
    }

    @Test
    fun productionBuilderSeedsDefaultLabelAndPersistsDataAcrossReopen() = runBlocking {
        val dbName = newDbName("reopen")
        val first = EmakiDatabase.create(context, dbName)
        try {
            val labels = first.downloadDao().getLabels()
            assertEquals(1, labels.size)
            assertEquals(DownloadLabelEntity.DEFAULT_ID, labels.single().id)
            assertEquals(DownloadLabelEntity.DEFAULT_NAME, labels.single().name)
            assertTrue(labels.single().isDefault)
            first.historyDao().upsert(
                HistoryEntryEntity(
                    gid = 42L,
                    title = "Persisted",
                    readPage = 3,
                    totalPages = 10,
                    lastReadAt = 5_000L,
                ),
            )
        } finally {
            first.close()
        }

        val second = EmakiDatabase.create(context, dbName)
        try {
            val entry = second.historyDao().getByGid(42L)
            assertEquals("Persisted", entry?.title)
            assertEquals(3, entry?.readPage)
            assertEquals(1, second.downloadDao().getLabels().count { it.isDefault })
            val journalMode = second.openHelper.readableDatabase
                .query("PRAGMA journal_mode")
                .use { cursor ->
                    cursor.moveToFirst()
                    cursor.getString(0)
                }
            assertEquals("wal", journalMode.lowercase())
        } finally {
            second.close()
        }
    }

    @Test
    fun migrationRegistryCoversEveryVersionStepContiguously() {
        val registered = EmakiDatabaseMigrations.ALL.map { it.startVersion to it.endVersion }
        val expected = (1 until EmakiDatabase.VERSION).map { it to it + 1 }
        assertEquals(
            "Every schema version step needs one Migration in EmakiDatabaseMigrations.ALL",
            expected,
            registered,
        )
    }

    @Test
    fun migration1To2PreservesDownloadsAndAddsRetryCounters() {
        val dbName = newDbName("migrate-1-2")
        helper.createDatabase(dbName, 1).use { db ->
            db.execSQL(
                "INSERT INTO download_labels (id, name, is_default, sort_order, created_at) " +
                    "VALUES (1, '默认', 1, 0, 0)",
            )
            db.execSQL(
                "INSERT INTO download_tasks " +
                    "(id, gid, token, title, category, page_count, label_id, status, sort_order, " +
                    "created_at, updated_at) " +
                    "VALUES (10, 123, 'tok', 'Legacy task', 'MANGA', 2, 1, 'DOWNLOADING', 0, 100, 100)",
            )
            db.execSQL(
                "INSERT INTO download_pages (id, task_id, page_index, status, updated_at) " +
                    "VALUES (20, 10, 0, 'DONE', 100), (21, 10, 1, 'DOWNLOADING', 100)",
            )
        }

        helper.runMigrationsAndValidate(
            dbName,
            2,
            true,
            *EmakiDatabaseMigrations.ALL,
        ).use { db ->
            db.query(
                "SELECT id, gid, token, title, status, retry_count FROM download_tasks WHERE id = 10",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(10L, cursor.getLong(0))
                assertEquals(123L, cursor.getLong(1))
                assertEquals("tok", cursor.getString(2))
                assertEquals("Legacy task", cursor.getString(3))
                assertEquals("DOWNLOADING", cursor.getString(4))
                assertEquals(0, cursor.getInt(5))
            }
            db.query(
                "SELECT id, status, attempt_count FROM download_pages WHERE task_id = 10 ORDER BY id",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("DONE", cursor.getString(1))
                assertEquals(0, cursor.getInt(2))
                assertTrue(cursor.moveToNext())
                assertEquals("DOWNLOADING", cursor.getString(1))
                assertEquals(0, cursor.getInt(2))
            }
        }
    }

    @Test
    fun migration2To3AddsNullableSourceGidAndPreservesTasks() {
        val dbName = newDbName("migrate-2-3")
        helper.createDatabase(dbName, 2).use { db ->
            db.execSQL(
                "INSERT INTO download_labels (id, name, is_default, sort_order, created_at) " +
                    "VALUES (1, '默认', 1, 0, 0)",
            )
            db.execSQL(
                "INSERT INTO download_tasks " +
                    "(id, gid, token, title, category, page_count, label_id, status, sort_order, " +
                    "retry_count, created_at, updated_at) " +
                    "VALUES (10, 123, 'tok', 'Imported task', 'MANGA', 2, 1, 'COMPLETED', 0, 0, 100, 100)",
            )
        }

        helper.runMigrationsAndValidate(
            dbName,
            3,
            true,
            *EmakiDatabaseMigrations.ALL,
        ).use { db ->
            db.query(
                "SELECT id, title, status, source_gid FROM download_tasks WHERE id = 10",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(10L, cursor.getLong(0))
                assertEquals("Imported task", cursor.getString(1))
                assertEquals("COMPLETED", cursor.getString(2))
                assertTrue(cursor.isNull(3))
            }
            db.execSQL("UPDATE download_tasks SET source_gid = 4373431 WHERE id = 10")
            db.query("SELECT source_gid FROM download_tasks WHERE id = 10").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(4373431L, cursor.getLong(0))
            }
        }
    }

    @Test
    fun migration3To4AddsNullablePostedAtAndPreservesTasks() {
        val dbName = newDbName("migrate-3-4")
        helper.createDatabase(dbName, 3).use { db ->
            db.execSQL(
                "INSERT INTO download_labels (id, name, is_default, sort_order, created_at) " +
                    "VALUES (1, '默认', 1, 0, 0)",
            )
            db.execSQL(
                "INSERT INTO download_tasks " +
                    "(id, gid, token, title, category, page_count, label_id, status, sort_order, " +
                    "retry_count, created_at, updated_at, source_gid) " +
                    "VALUES (10, 123, 'tok', 'Timed task', 'MANGA', 2, 1, 'COMPLETED', 0, 0, 100, 100, 4373431)",
            )
        }

        helper.runMigrationsAndValidate(
            dbName,
            4,
            true,
            *EmakiDatabaseMigrations.ALL,
        ).use { db ->
            db.query(
                "SELECT id, title, source_gid, posted_at FROM download_tasks WHERE id = 10",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(10L, cursor.getLong(0))
                assertEquals("Timed task", cursor.getString(1))
                assertEquals(4373431L, cursor.getLong(2))
                assertTrue(cursor.isNull(3))
            }
            db.execSQL("UPDATE download_tasks SET posted_at = '2026-12-21 22:10' WHERE id = 10")
            db.query("SELECT posted_at FROM download_tasks WHERE id = 10").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("2026-12-21 22:10", cursor.getString(0))
            }
        }
    }

    @Test
    fun migration4To5RebuildsBookmarksPerPageWithColor() {
        val dbName = newDbName("migrate-4-5")
        helper.createDatabase(dbName, 4).use { db ->
            db.execSQL(
                "INSERT INTO bookmarks " +
                    "(gid, token, title, title_jpn, category, uploader, posted_at, thumb_url, rating, " +
                    "language, page, note, created_at, updated_at) " +
                    "VALUES (2002, 'tok', 'Gallery bookmark', NULL, 'MANGA', '@a', '2026-01-01', NULL, 4.5, " +
                    "'chinese', 0, 'legacy note', 10, 20), " +
                    "(2003, 'tok2', 'Page bookmark', NULL, 'DOUJINSHI', NULL, NULL, NULL, NULL, NULL, 7, NULL, 30, 40)",
            )
        }

        helper.runMigrationsAndValidate(
            dbName,
            5,
            true,
            *EmakiDatabaseMigrations.ALL,
        ).use { db ->
            db.query(
                "SELECT gid, page, title, note, color, created_at, updated_at FROM bookmarks ORDER BY gid",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(2002L, cursor.getLong(0))
                assertEquals(1, cursor.getInt(1))
                assertEquals("Gallery bookmark", cursor.getString(2))
                assertEquals("legacy note", cursor.getString(3))
                assertEquals("PRIMARY", cursor.getString(4))
                assertEquals(10L, cursor.getLong(5))
                assertEquals(20L, cursor.getLong(6))
                assertTrue(cursor.moveToNext())
                assertEquals(2003L, cursor.getLong(0))
                assertEquals(7, cursor.getInt(1))
                assertEquals("PRIMARY", cursor.getString(4))
            }
        }
    }


    @Test
    fun migration5To6AddsLabelIdsColumnAndBackfillsPrimaryLabel() {
        val dbName = newDbName("migrate-5-6")
        helper.createDatabase(dbName, 5).use { db ->
            db.execSQL(
                "INSERT INTO download_labels (id, name, is_default, sort_order, created_at) " +
                    "VALUES (1, '默认', 1, 0, 0), (2, '画集', 0, 1, 0)",
            )
            db.execSQL(
                "INSERT INTO download_tasks " +
                    "(id, gid, token, title, category, page_count, label_id, status, sort_order, " +
                    "retry_count, created_at, updated_at) " +
                    "VALUES (10, 123, 'tok', 'Labeled task', 'MANGA', 2, 2, 'COMPLETED', 0, 0, 100, 100)",
            )
        }

        helper.runMigrationsAndValidate(
            dbName,
            6,
            true,
            *EmakiDatabaseMigrations.ALL,
        ).use { db ->
            db.query("SELECT id, label_id, label_ids FROM download_tasks WHERE id = 10").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(10L, cursor.getLong(0))
                assertEquals(2L, cursor.getLong(1))
                assertEquals("[2]", cursor.getString(2))
            }
        }
    }

    @Test
    fun migration6To7CreatesLocalFavoriteTablesAndSeedsDefaultFolder() {
        val dbName = newDbName("migrate-6-7")
        helper.createDatabase(dbName, 6).use { db ->
            db.execSQL(
                "INSERT INTO favorite_folders (folder_index, name, gallery_count, updated_at) " +
                    "VALUES (0, 'Favorites 0', 1, 100)",
            )
        }

        helper.runMigrationsAndValidate(
            dbName,
            7,
            true,
            *EmakiDatabaseMigrations.ALL,
        ).use { db ->
            db.query("SELECT folder_index, name FROM favorite_folders").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
                assertEquals("Favorites 0", cursor.getString(1))
                assertTrue(!cursor.moveToNext())
            }
            db.query(
                "SELECT id, name, sort_order, created_at, updated_at FROM local_favorite_folders",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1L, cursor.getLong(0))
                assertEquals("本地收藏夹", cursor.getString(1))
                assertEquals(0, cursor.getInt(2))
                assertEquals(0L, cursor.getLong(3))
                assertEquals(0L, cursor.getLong(4))
                assertTrue(!cursor.moveToNext())
            }
            db.execSQL(
                "INSERT INTO local_favorite_galleries " +
                    "(gid, token, folder_id, title, category, favorited_at, updated_at) " +
                    "VALUES (42, 'tok42', 1, 'Local gallery', 'MANGA', 100, 100)",
            )
            db.query("SELECT COUNT(*) FROM local_favorite_galleries WHERE folder_id = 1").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
        }
    }

    private companion object {
        val EXPECTED_TABLES = setOf(
            "gallery_summaries",
            "gallery_details",
            "search_history",
            "quick_search",
            "tag_definitions",
            "history_entries",
            "bookmarks",
            "favorite_folders",
            "favorite_galleries",
            "subscriptions",
            "uploader_blocks",
            "download_labels",
            "download_tasks",
            "download_pages",
        )
    }
}
