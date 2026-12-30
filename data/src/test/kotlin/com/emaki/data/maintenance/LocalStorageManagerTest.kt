package com.emaki.data.maintenance

import com.emaki.domain.download.DownloadStorageNaming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlinx.coroutines.runBlocking
import java.io.File

class LocalStorageManagerTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun file(path: File, size: Int): File {
        path.parentFile?.mkdirs()
        path.writeBytes(ByteArray(size) { 7 })
        return path
    }

    private fun fixture(): Fixture {
        val downloads = temp.newFolder("downloads")
        val cache = temp.newFolder("cache")
        val dbFile = file(File(temp.root, "db/emaki.db"), 1_000)
        val dbWal = file(File(temp.root, "db/emaki.db-wal"), 200)
        val apk = file(File(temp.root, "app.apk"), 5_000)

        val activeTaskPage = file(File(downloads, "task_1/page_0001.jpg"), 300)
        val completedTaskPage = file(File(downloads, "task_2/page_0001.png"), 400)
        val importedPage = file(File(downloads, "import_abc/page_0001.jpg"), 500)
        val cachePage = file(File(cache, "reader_pages/1_0.img"), 700)
        val cacheShare = file(File(cache, "reader_share/share.jpg"), 100)

        val orphanTaskDirPage = file(File(downloads, "task_99/page_0001.jpg"), 250)
        val orphanImportTempPage = file(File(downloads, "import_dead/page_0001.jpg"), 150)
        val orphanDotImportTemp = file(File(downloads, ".import_dead/raw_1.jpg"), 50)
        val staleArchive = file(File(downloads, ".archive_stale.zip"), 600)
        val unknownDirPage = file(File(downloads, "user_notes/keep.txt"), 10)

        return Fixture(
            downloads = downloads,
            cache = cache,
            dbFile = dbFile,
            dbWal = dbWal,
            apk = apk,
            activeTaskPage = activeTaskPage,
            completedTaskPage = completedTaskPage,
            importedPage = importedPage,
            cachePage = cachePage,
            cacheShare = cacheShare,
            orphanTaskDirPage = orphanTaskDirPage,
            orphanImportTempPage = orphanImportTempPage,
            orphanDotImportTemp = orphanDotImportTemp,
            staleArchive = staleArchive,
            unknownDirPage = unknownDirPage,
        )
    }

    private data class Fixture(
        val downloads: File,
        val cache: File,
        val dbFile: File,
        val dbWal: File,
        val apk: File,
        val activeTaskPage: File,
        val completedTaskPage: File,
        val importedPage: File,
        val cachePage: File,
        val cacheShare: File,
        val orphanTaskDirPage: File,
        val orphanImportTempPage: File,
        val orphanDotImportTemp: File,
        val staleArchive: File,
        val unknownDirPage: File,
    )

    private fun manager(
        fixture: Fixture,
        hasActiveArchive: () -> Boolean = { false },
    ): LocalStorageManager = LocalStorageManager(
        downloadsDir = fixture.downloads,
        cacheDir = fixture.cache,
        databaseFiles = { listOf(fixture.dbFile, fixture.dbWal, File(fixture.dbFile.path + "-shm")) },
        apkFile = { fixture.apk },
        hasActiveArchive = hasActiveArchive,
    )

    private val taskIds = setOf(1L, 2L)
    private val referencedFiles = { fixture: Fixture ->
        setOf(
            fixture.activeTaskPage.absolutePath,
            fixture.completedTaskPage.absolutePath,
            fixture.importedPage.absolutePath,
        )
    }

    @Test
    fun storageUsageMatchesRealDirectoriesAndEstimatesOrphans() = runBlocking {
        val f = fixture()
        val usage = manager(f).usage(taskIds, referencedFiles(f))

        val expectedDownloadBytes = listOf(
            f.activeTaskPage, f.completedTaskPage, f.importedPage, f.orphanTaskDirPage,
            f.orphanImportTempPage, f.orphanDotImportTemp, f.staleArchive, f.unknownDirPage,
        ).sumOf { it.length() }
        val expectedOrphanBytes = listOf(
            f.orphanTaskDirPage, f.orphanImportTempPage, f.orphanDotImportTemp, f.staleArchive,
        ).sumOf { it.length() }

        assertEquals(expectedDownloadBytes, usage.downloadBytes)
        assertEquals((f.cachePage.length() + f.cacheShare.length()), usage.cacheBytes)
        assertEquals(f.dbFile.length() + f.dbWal.length(), usage.databaseBytes)
        assertEquals(f.apk.length(), usage.apkBytes)
        assertEquals(
            usage.downloadBytes + usage.cacheBytes + usage.databaseBytes + usage.apkBytes,
            usage.totalBytes,
        )
        assertEquals(4, usage.orphanFiles)
        assertEquals(expectedOrphanBytes, usage.orphanBytes)
    }

    @Test
    fun cleanOrphansRemovesOnlyOrphansAndKeepsActiveCompletedAndImportedDownloads() = runBlocking {
        val f = fixture()
        val expectedFreed = f.orphanTaskDirPage.length() + f.orphanImportTempPage.length() +
            f.orphanDotImportTemp.length() + f.staleArchive.length()
        val result = manager(f).cleanOrphans(taskIds, referencedFiles(f))

        assertEquals(3, result.removedDirs)
        assertEquals(4, result.removedFiles)
        assertEquals(expectedFreed, result.freedBytes)

        assertTrue(f.activeTaskPage.isFile)
        assertTrue(f.completedTaskPage.isFile)
        assertTrue(f.importedPage.isFile)
        assertTrue("unknown user-ish folders stay untouched", f.unknownDirPage.isFile)

        assertFalse(File(f.downloads, "task_99").exists())
        assertFalse(File(f.downloads, "import_dead").exists())
        assertFalse(File(f.downloads, ".import_dead").exists())
        assertFalse(f.staleArchive.exists())

        val after = manager(f).usage(taskIds, referencedFiles(f))
        assertEquals(0, after.orphanFiles)
        assertEquals(0L, after.orphanBytes)
    }

    @Test
    fun cleanOrphansKeepsArchiveTempWhileArchiveDownloadIsActive() = runBlocking {
        val f = fixture()
        val active = manager(f) { true }
        val usage = active.usage(taskIds, referencedFiles(f))
        assertEquals(3, usage.orphanFiles)

        val result = active.cleanOrphans(taskIds, referencedFiles(f))
        assertTrue("active archive temp file must not be deleted", f.staleArchive.isFile)
        assertEquals(3, result.removedDirs)
        assertEquals(3, result.removedFiles)
    }

    @Test
    fun cleanOrphansKeepsTaskDirectoryWhoseTaskStillExistsEvenWithoutReferencedPages() = runBlocking {
        val f = fixture()
        val inFlightPage = file(File(f.downloads, "task_7/page_0001.jpg.tmp"), 123)
        val result = manager(f).cleanOrphans(taskIds = taskIds + 7L, referencedFiles = referencedFiles(f))

        assertTrue("running task directory stays", inFlightPage.isFile)
        assertEquals(3, result.removedDirs)

        val second = manager(f).cleanOrphans(taskIds = taskIds, referencedFiles = referencedFiles(f))
        assertEquals("task_7 is orphan once the task row is gone", 1, second.removedDirs)
        assertEquals(1, second.removedFiles)
        assertFalse(inFlightPage.exists())
    }

    @Test
    fun clearCacheDirectoryRemovesOnlyCacheChildrenAndKeepsDownloadsAndDatabases() = runBlocking {
        val f = fixture()
        manager(f).clearCacheDirectory()

        assertFalse(f.cachePage.exists())
        assertFalse(f.cacheShare.exists())
        assertEquals(emptyList<String>(), f.cache.listFiles()?.map { it.name }.orEmpty())
        assertTrue(f.activeTaskPage.isFile)
        assertTrue(f.completedTaskPage.isFile)
        assertTrue(f.importedPage.isFile)
        assertTrue(f.dbFile.isFile)
    }

    @Test
    fun cleanOrphansRecognizesShortUuidTaskFolders() = runBlocking {
        val downloads = temp.newFolder("shortuuid-downloads")
        val activeName = DownloadStorageNaming.folderName(1L)
        val orphanName = DownloadStorageNaming.folderName(99L)
        val activePage = file(File(downloads, "$activeName/page_0001.jpg"), 100)
        val orphanPage = file(File(downloads, "$orphanName/page_0001.jpg"), 200)
        val manager = LocalStorageManager(downloadsDir = downloads, cacheDir = null)

        val usage = manager.usage(setOf(1L), setOf(activePage.absolutePath))
        assertEquals(1, usage.orphanFiles)
        assertEquals(orphanPage.length(), usage.orphanBytes)

        val result = manager.cleanOrphans(setOf(1L), setOf(activePage.absolutePath))
        assertEquals(1, result.removedDirs)
        assertEquals(1, result.removedFiles)
        assertTrue(activePage.isFile)
        assertFalse(File(downloads, orphanName).exists())

        val noPages = manager.usage(setOf(1L), emptySet())
        assertEquals(0, noPages.orphanFiles)
        assertTrue(activePage.isFile)
    }

    @Test
    fun missingDirectoriesReportZeroAndNoOrphans() = runBlocking {
        val missing = File(temp.root, "nope")
        val manager = LocalStorageManager(
            downloadsDir = File(missing, "downloads"),
            cacheDir = File(missing, "cache"),
            databaseFiles = { listOf(File(missing, "db")) },
            apkFile = { null },
        )
        val usage = manager.usage(emptySet(), emptySet())
        assertEquals(0L, usage.totalBytes)
        assertEquals(0, usage.orphanFiles)
        val cleanup = manager.cleanOrphans(emptySet(), emptySet())
        assertEquals(0, cleanup.removedFiles)
        assertEquals(0, cleanup.removedDirs)
    }
}
