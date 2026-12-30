package com.emaki.data.repository

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.database.EmakiDatabase
import com.emaki.core.database.entity.DownloadLabelEntity
import com.emaki.data.FakeClock
import com.emaki.data.inMemoryDatabase
import com.emaki.data.successOrThrow
import com.emaki.domain.download.DownloadPageSpec
import com.emaki.domain.download.DownloadRequest
import com.emaki.domain.download.DownloadStorageNaming
import com.emaki.domain.download.DownloadTaskEvent
import com.emaki.domain.gallery.GalleryCategory
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
class DownloadLegacyStorageMigrationTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: EmakiDatabase
    private lateinit var repository: DownloadRepositoryImpl
    private lateinit var root: File

    @Before
    fun setUp() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = inMemoryDatabase(app)
        db.downloadDao().insertLabel(
            DownloadLabelEntity(
                id = DownloadLabelEntity.DEFAULT_ID,
                name = DownloadLabelEntity.DEFAULT_NAME,
                isDefault = true,
                sortOrder = 0,
                createdAt = 0L,
            ),
        )
        root = tempFolder.newFolder("downloads")
        repository = DownloadRepositoryImpl(
            downloadDao = db.downloadDao(),
            clock = FakeClock(),
            ioDispatcher = Dispatchers.Unconfined,
            storageRoot = root,
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun migratesLegacyTaskFolderAndRewritesPageAndSaveDirPaths() = runBlocking {        val taskId = repository.enqueue(
            DownloadRequest(
                gid = 301L,
                token = "tok-301",
                title = "Legacy Gallery",
                category = GalleryCategory.MANGA,
                pageCount = 1,
            ),
        ).successOrThrow().taskId
        repository.transitionTask(taskId, DownloadTaskEvent.Start).successOrThrow()
        repository.resolveTaskPages(taskId, listOf(DownloadPageSpec(0))).successOrThrow()
        repository.startPage(taskId, 0).successOrThrow()
        val legacyDir = File(root, "task_$taskId").apply { mkdirs() }
        val legacyPage = File(legacyDir, "page_0001.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        repository.completePage(taskId, 0, legacyPage.absolutePath, legacyPage.length()).successOrThrow()
        val storedTask = db.downloadDao().getTask(taskId)!!
        db.downloadDao().updateTask(storedTask.copy(saveDir = legacyDir.absolutePath))

        val migrated = repository.migrateLegacyStorage().successOrThrow()
        assertEquals(1, migrated)

        val targetName = DownloadStorageNaming.folderName(taskId)
        val targetPage = File(root, "$targetName/page_0001.jpg")
        assertFalse(legacyDir.exists())
        assertTrue(targetPage.isFile)
        assertEquals(targetPage.absolutePath, repository.getPages(taskId).successOrThrow().single().filePath)
        assertEquals(
            File(root, targetName).absolutePath,
            repository.getTask(taskId).successOrThrow()!!.saveDir,
        )

        assertEquals(0, repository.migrateLegacyStorage().successOrThrow())
        assertTrue(targetPage.isFile)
    }
}
