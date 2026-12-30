package com.emaki.data.repository

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.common.result.AppError
import com.emaki.core.database.EmakiDatabase
import com.emaki.core.database.entity.DownloadLabelEntity
import com.emaki.core.database.entity.DownloadTaskStatus
import com.emaki.data.FakeClock
import com.emaki.data.failureOrThrow
import com.emaki.data.inMemoryDatabase
import com.emaki.data.mapper.JsonFields
import com.emaki.data.successOrThrow
import com.emaki.domain.download.DownloadRequest
import com.emaki.domain.gallery.GalleryCategory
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
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
class DownloadRepositoryImplTest {
    private lateinit var db: EmakiDatabase
    private lateinit var clock: FakeClock
    private lateinit var repository: DownloadRepositoryImpl

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = inMemoryDatabase(app)
        clock = FakeClock()
        runBlocking {
            db.downloadDao().insertLabel(
                DownloadLabelEntity(
                    id = DownloadLabelEntity.DEFAULT_ID,
                    name = DownloadLabelEntity.DEFAULT_NAME,
                    isDefault = true,
                    sortOrder = 0,
                    createdAt = 0L,
                ),
            )
        }
        repository = DownloadRepositoryImpl(db.downloadDao(), clock)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun request(
        gid: Long = 123L,
        token: String = "tok",
        labelId: Long = DownloadLabelEntity.DEFAULT_ID,
    ) = DownloadRequest(
        gid = gid,
        token = token,
        title = "Gallery $gid",
        titleJpn = "ギャラリー",
        category = GalleryCategory.MANGA,
        uploader = "artist",
        postedAt = "2026-12-21 22:10",
        thumbUrl = "https://ehgt.org/t.jpg",
        pageCount = 24,
        totalBytes = 1_000L,
        labelId = labelId,
        saveDir = "/storage/emulated/0/Emaki",
        tags = listOf("artist:foo", "language:chinese"),
    )

    @Test
    fun enqueueWritesQueuedTaskAndDuplicateReturnsExisting() = runBlocking {
        val first = repository.enqueue(request()).successOrThrow()

        assertFalse(first.alreadyQueued)
        assertTrue(first.taskId > 0)
        val task = db.downloadDao().getTask(first.taskId)!!
        assertEquals(123L, task.gid)
        assertEquals("tok", task.token)
        assertEquals("Gallery 123", task.title)
        assertEquals("ギャラリー", task.titleJpn)
        assertEquals(GalleryCategory.MANGA.name, task.category)
        assertEquals("artist", task.uploader)
        assertEquals("2026-12-21 22:10", task.postedAt)
        assertEquals(24, task.pageCount)
        assertEquals(1_000L, task.totalBytes)
        assertEquals(DownloadLabelEntity.DEFAULT_ID, task.labelId)
        assertEquals(DownloadTaskStatus.QUEUED, task.status)
        assertEquals(0, task.sortOrder)
        assertEquals("/storage/emulated/0/Emaki", task.saveDir)
        assertEquals(clock.nowMillis, task.createdAt)
        assertEquals(clock.nowMillis, task.updatedAt)
        assertEquals(listOf("artist:foo", "language:chinese"), JsonFields.decodeStringList(task.tagsJson))
        assertEquals("2026-12-21 22:10", repository.observeTasks().first().single().postedAt)

        val duplicate = repository.enqueue(request()).successOrThrow()
        assertEquals(first.taskId, duplicate.taskId)
        assertTrue(duplicate.alreadyQueued)
        assertEquals(1, db.downloadDao().observeTasks().first().size)

        val second = repository.enqueue(request(gid = 124L, token = "tok2")).successOrThrow()
        assertFalse(second.alreadyQueued)
        assertTrue(second.taskId > first.taskId)
        assertEquals(1, db.downloadDao().getTask(second.taskId)!!.sortOrder)
        assertEquals(2, db.downloadDao().observeTasks().first().size)
    }

    @Test
    fun enqueueUsesCustomLabelAndFallsBackToDefaultWhenMissing() = runBlocking {
        val customId = db.downloadDao().insertLabel(
            DownloadLabelEntity(name = "待读", sortOrder = 1, createdAt = 1L),
        )

        val custom = repository.enqueue(request(gid = 201L, token = "a", labelId = customId)).successOrThrow()
        assertEquals(customId, db.downloadDao().getTask(custom.taskId)!!.labelId)

        val fallback = repository.enqueue(request(gid = 202L, token = "b", labelId = 9_999L)).successOrThrow()
        assertEquals(DownloadLabelEntity.DEFAULT_ID, db.downloadDao().getTask(fallback.taskId)!!.labelId)
    }

    @Test
    fun enqueueFollowsConfiguredDefaultLabelAndFallsBackWhenMissing() = runBlocking {
        db.downloadDao().insertLabel(
            DownloadLabelEntity(id = 2L, name = "画集", isDefault = false, sortOrder = 1, createdAt = 1L),
        )
        db.downloadDao().insertLabel(
            DownloadLabelEntity(id = 3L, name = "待读", isDefault = false, sortOrder = 2, createdAt = 2L),
        )
        var configuredLabelId = 2L
        val configuredRepository = DownloadRepositoryImpl(
            db.downloadDao(),
            clock,
            configuredDefaultLabelId = { configuredLabelId },
        )

        val first = configuredRepository.enqueue(request(gid = 501L, token = "cfg-1")).successOrThrow()
        assertEquals(2L, db.downloadDao().getTask(first.taskId)!!.labelId)

        val explicit = configuredRepository
            .enqueue(request(gid = 502L, token = "cfg-2", labelId = 3L))
            .successOrThrow()
        assertEquals(3L, db.downloadDao().getTask(explicit.taskId)!!.labelId)

        configuredLabelId = 99L
        val fallback = configuredRepository.enqueue(request(gid = 503L, token = "cfg-3")).successOrThrow()
        assertEquals(DownloadLabelEntity.DEFAULT_ID, db.downloadDao().getTask(fallback.taskId)!!.labelId)
    }

    @Test
    fun enqueueMapsStorageFailures() = runBlocking {
        db.close()

        val error = repository.enqueue(request()).failureOrThrow()

        assertTrue(error is AppError.Storage)
    }

    @Test
    fun observeLabelsReturnsDefaultAndCustomLabelsInOrder() = runBlocking {
        db.downloadDao().insertLabel(DownloadLabelEntity(name = "待读", sortOrder = 1, createdAt = 2L))

        val labels = repository.observeLabels().first()

        assertEquals(2, labels.size)
        assertEquals(DownloadLabelEntity.DEFAULT_ID, labels[0].id)
        assertEquals(DownloadLabelEntity.DEFAULT_NAME, labels[0].name)
        assertTrue(labels[0].isDefault)
        assertEquals("待读", labels[1].name)
        assertFalse(labels[1].isDefault)
    }
}
