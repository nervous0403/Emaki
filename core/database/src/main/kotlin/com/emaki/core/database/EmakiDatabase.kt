package com.emaki.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.emaki.core.database.dao.BackupDao
import com.emaki.core.database.dao.BookmarkDao
import com.emaki.core.database.dao.DownloadDao
import com.emaki.core.database.dao.FavoriteDao
import com.emaki.core.database.dao.GalleryDetailDao
import com.emaki.core.database.dao.GallerySummaryDao
import com.emaki.core.database.dao.HistoryDao
import com.emaki.core.database.dao.MaintenanceDao
import com.emaki.core.database.dao.QuickSearchDao
import com.emaki.core.database.dao.SearchHistoryDao
import com.emaki.core.database.dao.SubscriptionDao
import com.emaki.core.database.dao.TagDefinitionDao
import com.emaki.core.database.dao.UploaderBlockDao
import com.emaki.core.database.entity.BookmarkEntity
import com.emaki.core.database.entity.DownloadLabelEntity
import com.emaki.core.database.entity.DownloadPageEntity
import com.emaki.core.database.entity.DownloadTaskEntity
import com.emaki.core.database.entity.FavoriteFolderEntity
import com.emaki.core.database.entity.FavoriteGalleryEntity
import com.emaki.core.database.entity.GalleryDetailEntity
import com.emaki.core.database.entity.GallerySummaryEntity
import com.emaki.core.database.entity.HistoryEntryEntity
import com.emaki.core.database.entity.LocalFavoriteFolderEntity
import com.emaki.core.database.entity.LocalFavoriteGalleryEntity
import com.emaki.core.database.entity.QuickSearchEntity
import com.emaki.core.database.entity.SearchHistoryEntity
import com.emaki.core.database.entity.SubscriptionEntity
import com.emaki.core.database.entity.TagDefinitionEntity
import com.emaki.core.database.entity.UploaderBlockEntity

@Database(
    entities = [
        GallerySummaryEntity::class,
        GalleryDetailEntity::class,
        SearchHistoryEntity::class,
        QuickSearchEntity::class,
        TagDefinitionEntity::class,
        HistoryEntryEntity::class,
        BookmarkEntity::class,
        FavoriteFolderEntity::class,
        FavoriteGalleryEntity::class,
        LocalFavoriteFolderEntity::class,
        LocalFavoriteGalleryEntity::class,
        SubscriptionEntity::class,
        UploaderBlockEntity::class,
        DownloadLabelEntity::class,
        DownloadTaskEntity::class,
        DownloadPageEntity::class,
    ],
    version = EmakiDatabase.VERSION,
    exportSchema = true,
)
abstract class EmakiDatabase : RoomDatabase() {
    abstract fun gallerySummaryDao(): GallerySummaryDao

    abstract fun galleryDetailDao(): GalleryDetailDao

    abstract fun searchHistoryDao(): SearchHistoryDao

    abstract fun quickSearchDao(): QuickSearchDao

    abstract fun tagDefinitionDao(): TagDefinitionDao

    abstract fun historyDao(): HistoryDao

    abstract fun bookmarkDao(): BookmarkDao

    abstract fun favoriteDao(): FavoriteDao

    abstract fun subscriptionDao(): SubscriptionDao

    abstract fun uploaderBlockDao(): UploaderBlockDao

    abstract fun downloadDao(): DownloadDao

    abstract fun maintenanceDao(): MaintenanceDao

    abstract fun backupDao(): BackupDao

    /**
     * Seeds the built-in default download label whenever the schema is created from scratch
     * (fresh install or migration test helper).
     */
    internal object SeedDefaultsCallback : Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            db.execSQL(
                "INSERT OR IGNORE INTO download_labels (id, name, is_default, sort_order, created_at) " +
                    "VALUES (?, ?, ?, ?, ?)",
                arrayOf<Any>(
                    DownloadLabelEntity.DEFAULT_ID,
                    DownloadLabelEntity.DEFAULT_NAME,
                    1,
                    0,
                    0L,
                ),
            )
            db.execSQL(
                "INSERT OR IGNORE INTO local_favorite_folders " +
                    "(id, name, sort_order, created_at, updated_at) VALUES (?, ?, ?, ?, ?)",
                arrayOf<Any>(
                    LocalFavoriteFolderEntity.DEFAULT_ID,
                    LocalFavoriteFolderEntity.DEFAULT_NAME,
                    0,
                    0L,
                    0L,
                ),
            )
        }
    }

    companion object {
        const val NAME = "emaki.db"
        const val VERSION = 7

        /**
         * Production builder: WAL journal mode and no destructive migration fallback.
         * Schema migrations must be registered through [EmakiDatabaseMigrations.ALL].
         */
        fun create(context: Context, name: String = NAME): EmakiDatabase =
            Room.databaseBuilder(context.applicationContext, EmakiDatabase::class.java, name)
                .addCallback(SeedDefaultsCallback)
                .addMigrations(*EmakiDatabaseMigrations.ALL)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .build()
    }
}
