package com.emaki.core.database

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.database.entity.BookmarkEntity
import com.emaki.core.database.entity.DownloadLabelEntity
import com.emaki.core.database.entity.DownloadPageEntity
import com.emaki.core.database.entity.DownloadTaskEntity
import com.emaki.core.database.entity.FavoriteFolderEntity
import com.emaki.core.database.entity.FavoriteGalleryEntity
import com.emaki.core.database.entity.GalleryDetailEntity
import com.emaki.core.database.entity.GallerySummaryEntity
import com.emaki.core.database.entity.HistoryEntryEntity
import com.emaki.core.database.entity.QuickSearchEntity
import com.emaki.core.database.entity.SearchHistoryEntity
import com.emaki.core.database.entity.SubscriptionEntity
import com.emaki.core.database.entity.TagDefinitionEntity
import com.emaki.core.database.entity.UploaderBlockEntity

/**
 * Shared builders for database tests. Future migration tests should reuse [inMemory] for DAO
 * behaviour and `MigrationTestHelper` for schema/migration validation.
 */
internal object DatabaseTestSupport {
    fun context(): Context = ApplicationProvider.getApplicationContext<Application>()

    fun inMemory(context: Context = context()): EmakiDatabase =
        Room.inMemoryDatabaseBuilder(context, EmakiDatabase::class.java)
            .allowMainThreadQueries()
            .addCallback(EmakiDatabase.SeedDefaultsCallback)
            .build()

    suspend fun seedAllTables(db: EmakiDatabase, timestamp: Long = 1_000L) {
        val now = timestamp

        // Cache class
        db.gallerySummaryDao().upsert(
            GallerySummaryEntity(
                gid = 1001L,
                token = "tok-a",
                title = "Cached summary",
                category = "MANGA",
                uploader = "artist",
                pageCount = 24,
                rating = 4.5,
                tagsJson = "[\"artist:foo\"]",
                cachedAt = now,
            ),
        )
        db.galleryDetailDao().upsert(
            GalleryDetailEntity(
                gid = 1001L,
                token = "tok-a",
                title = "Cached detail",
                category = "MANGA",
                pageCount = 24,
                rating = 4.5,
                isFavorited = true,
                favoriteName = "Favorites 0",
                cachedAt = now,
            ),
        )
        db.searchHistoryDao().upsert(
            SearchHistoryEntity(
                queryKey = "keyword:foo",
                keyword = "foo",
                searchedAt = now,
            ),
        )
        db.quickSearchDao().insert(
            QuickSearchEntity(name = "Preset A", keyword = "foo", sortOrder = 0),
        )
        db.tagDefinitionDao().upsertAll(
            listOf(TagDefinitionEntity(namespace = "artist", tag = "foo", cachedAt = now)),
        )

        // User data
        db.historyDao().upsert(
            HistoryEntryEntity(
                gid = 2001L,
                token = "tok-h",
                title = "History gallery",
                readPage = 5,
                totalPages = 24,
                lastReadAt = now,
            ),
        )
        db.bookmarkDao().upsert(
            BookmarkEntity(
                gid = 2002L,
                token = "tok-b",
                title = "Bookmarked gallery",
                page = 3,
                createdAt = now,
                updatedAt = now,
            ),
        )
        db.favoriteDao().upsertFolders(
            listOf(
                FavoriteFolderEntity(folderIndex = 0, name = "Favorites 0", galleryCount = 1, updatedAt = now),
            ),
        )
        db.favoriteDao().upsertGallery(
            FavoriteGalleryEntity(
                gid = 2003L,
                token = "tok-f",
                folderIndex = 0,
                title = "Favorite gallery",
                syncedAt = now,
            ),
        )
        db.subscriptionDao().upsertAll(
            listOf(
                SubscriptionEntity(
                    namespace = "artist",
                    tag = "watched",
                    name = "Watched artist",
                    updatedAt = now,
                ),
            ),
        )
        db.uploaderBlockDao().upsert(
            UploaderBlockEntity(uploader = "blocked-uploader", createdAt = now),
        )

        // Downloads
        val labelId = db.downloadDao().insertLabel(
            DownloadLabelEntity(
                name = "Custom label",
                isDefault = false,
                sortOrder = 1,
                createdAt = now,
            ),
        )
        val taskId = db.downloadDao().enqueueTask(
            DownloadTaskEntity(
                gid = 3001L,
                token = "tok-d",
                title = "Download task",
                category = "DOUJINSHI",
                pageCount = 2,
                labelId = labelId,
                createdAt = now,
                updatedAt = now,
            ),
            listOf(
                DownloadPageEntity(pageIndex = 0, updatedAt = now),
                DownloadPageEntity(pageIndex = 1, updatedAt = now),
            ),
        )
        check(taskId > 0)
    }

    /**
     * Room 2.8.5's `SupportSQLiteDriver` compares the open helper's database name against the
     * requested absolute path using `/` separators only, which breaks on Windows test hosts.
     * Reporting the resolved absolute path as the helper name keeps the check satisfied on every
     * platform while delegating the actual open to the framework helper.
     */
    class PathSafeOpenHelperFactory(
        private val delegate: SupportSQLiteOpenHelper.Factory = FrameworkSQLiteOpenHelperFactory(),
    ) : SupportSQLiteOpenHelper.Factory {
        override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper {
            val helper = delegate.create(configuration)
            val resolvedName = configuration.name
                ?.let { configuration.context.getDatabasePath(it).absolutePath }
                ?: helper.databaseName
            return object : SupportSQLiteOpenHelper by helper {
                override val databaseName: String? get() = resolvedName
            }
        }
    }
}
