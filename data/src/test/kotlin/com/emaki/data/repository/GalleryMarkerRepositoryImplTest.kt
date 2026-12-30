package com.emaki.data.repository

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.database.EmakiDatabase
import com.emaki.core.database.entity.DownloadLabelEntity
import com.emaki.core.database.entity.DownloadTaskEntity
import com.emaki.core.database.entity.FavoriteFolderEntity
import com.emaki.core.database.entity.FavoriteGalleryEntity
import com.emaki.core.database.entity.GalleryDetailEntity
import com.emaki.core.database.entity.HistoryEntryEntity
import com.emaki.data.inMemoryDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class GalleryMarkerRepositoryImplTest {
    private lateinit var db: EmakiDatabase
    private lateinit var repository: GalleryMarkerRepositoryImpl

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = inMemoryDatabase(app)
        repository = GalleryMarkerRepositoryImpl(
            favoriteDao = db.favoriteDao(),
            detailDao = db.galleryDetailDao(),
            downloadDao = db.downloadDao(),
            historyDao = db.historyDao(),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun markersCombineFavoriteMirrorCachedFavoritesAndDownloadTasks() = runBlocking {
        db.favoriteDao().upsertFolders(
            listOf(FavoriteFolderEntity(folderIndex = 0, name = "默认", galleryCount = 1, updatedAt = 1L)),
        )
        db.favoriteDao().upsertGallery(
            FavoriteGalleryEntity(
                gid = 1L,
                token = "t1",
                folderIndex = 0,
                title = "收藏镜像",
                syncedAt = 1L,
            ),
        )
        db.galleryDetailDao().upsert(
            GalleryDetailEntity(gid = 2L, token = "t2", title = "详情已收藏", isFavorited = true, cachedAt = 1L),
        )
        db.galleryDetailDao().upsert(
            GalleryDetailEntity(gid = 3L, token = "t3", title = "详情未收藏", isFavorited = false, cachedAt = 1L),
        )
        db.downloadDao().insertLabel(
            DownloadLabelEntity(id = 1L, name = "默认", isDefault = true, createdAt = 1L),
        )
        db.downloadDao().insertTask(
            DownloadTaskEntity(
                gid = 4L,
                token = "t4",
                title = "已下载画廊",
                labelId = 1L,
                createdAt = 1L,
                updatedAt = 1L,
            ),
        )

        db.historyDao().upsert(
            HistoryEntryEntity(
                gid = 5L,
                token = "t5",
                title = "在读画廊",
                readPage = 12,
                totalPages = 24,
                lastReadAt = 2L,
            ),
        )
        db.historyDao().upsert(
            HistoryEntryEntity(
                gid = 6L,
                token = "t6",
                title = "读完画廊",
                readPage = 30,
                totalPages = 30,
                lastReadAt = 2L,
            ),
        )
        db.historyDao().upsert(
            HistoryEntryEntity(
                gid = 7L,
                token = "t7",
                title = "无进度",
                readPage = 0,
                totalPages = 0,
                lastReadAt = 2L,
            ),
        )

        val markers = repository.observeMarkers().first()

        assertEquals(setOf(1L, 2L), markers.favoritedGids)
        assertEquals(setOf(4L), markers.downloadedGids)
        assertEquals(setOf(5L, 6L), markers.readProgress.keys)
        val inProgress = markers.readProgress.getValue(5L)
        assertEquals(0.5f, inProgress.fraction, 0.0001f)
        assertFalse(inProgress.isCompleted)
        assertTrue(markers.readProgress.getValue(6L).isCompleted)
        assertEquals(1f, markers.readProgress.getValue(6L).fraction, 0.0001f)
    }
}
