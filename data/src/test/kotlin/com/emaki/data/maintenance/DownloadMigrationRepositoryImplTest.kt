package com.emaki.data.maintenance

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.database.EmakiDatabase
import com.emaki.core.database.entity.DownloadLabelEntity
import com.emaki.core.database.entity.DownloadPageEntity
import com.emaki.core.database.entity.DownloadTaskEntity
import com.emaki.core.testing.FakeSettingsRepository
import com.emaki.data.inMemoryDatabase
import com.emaki.domain.maintenance.DownloadMigrationErrors
import com.emaki.domain.maintenance.DownloadMigrationResult
import com.emaki.domain.maintenance.SafTreeStore
import com.emaki.domain.settings.AppSettings
import com.emaki.domain.settings.DownloadNamingRule
import com.emaki.domain.settings.DownloadSettings
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
class DownloadMigrationRepositoryImplTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var db: EmakiDatabase
    private lateinit var store: FakeSettingsRepository
    private lateinit var tree: FakeSafTreeStore

    private val treeUri = "content://com.android.externalstorage.documents/tree/primary%3AEmaki"

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = inMemoryDatabase(app)
        tree = FakeSafTreeStore()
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
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun repository(namingRule: DownloadNamingRule = DownloadNamingRule.GID_AND_TITLE): DownloadMigrationRepositoryImpl {
        store = FakeSettingsRepository(AppSettings(download = DownloadSettings(namingRule = namingRule)))
        return DownloadMigrationRepositoryImpl(db, store, tree)
    }

    private fun localPage(name: String, bytes: ByteArray): String {
        val file = temp.newFolder("src_${System.nanoTime()}").resolve(name)
        file.writeBytes(bytes)
        return file.absolutePath
    }

    private suspend fun seedTask(
        gid: Long,
        token: String,
        title: String,
        status: String,
        pages: List<DownloadPageEntity>,
    ): Long = db.downloadDao().enqueueTask(
        DownloadTaskEntity(
            gid = gid,
            token = token,
            title = title,
            pageCount = pages.size,
            status = status,
            sortOrder = 0,
            createdAt = 10L,
            updatedAt = 20L,
            completedAt = if (status == "COMPLETED") 20L else null,
        ),
        pages,
    )

    private fun page(index: Int, filePath: String?, status: String = "DONE", size: Long? = null) =
        DownloadPageEntity(
            taskId = 0L,
            pageIndex = index,
            filePath = filePath,
            status = status,
            sizeBytes = size,
            updatedAt = 15L,
        )

    private fun AppResult<*>.failureDetail(): String? =
        ((this as AppResult.Failure).error as AppError.Storage).detail

    @Test
    fun migratesCompletedDownloadsWithNamingRuleVerifiesAndRecordsLocation() = runBlocking {
        val first = localPage("page_0001.jpg", byteArrayOf(1, 2, 3))
        val second = localPage("page_0002.png", byteArrayOf(4, 5, 6, 7))
        val taskId = seedTask(
            gid = 123456L,
            token = "tok-a",
            title = "My: Gallery/Test",
            status = "COMPLETED",
            pages = listOf(page(0, first, size = 3), page(1, second, size = 4)),
        )
        // A queued task and a completed task without DONE pages must be ignored.
        val queuedPage = localPage("page_0001.jpg", byteArrayOf(9))
        seedTask(200001L, "tok-b", "Queued task", "QUEUED", listOf(page(0, queuedPage, status = "PENDING")))
        seedTask(200002L, "tok-c", "Empty completed", "COMPLETED", listOf(page(0, null, status = "FAILED")))
        assertTrue(taskId > 0L)

        val repo = repository(DownloadNamingRule.TITLE_AND_GID)
        val result = repo.migrateCompletedDownloads(treeUri)

        assertTrue(result is AppResult.Success)
        val value = (result as AppResult.Success).value
        assertEquals(DownloadMigrationResult(exportedTasks = 1, exportedFiles = 2, exportedBytes = 7L), value)

        val rootDir = tree.dir(treeUri, "Emaki")
        assertNotNull(rootDir)
        val taskDir = tree.dir(rootDir!!, "My_ Gallery_Test_123456")
        assertNotNull("folder name must follow the naming rule and be sanitized", taskDir)
        val files = tree.files(taskDir!!)
        assertEquals(setOf("page_0001.jpg", "page_0002.png"), files.keys)
        assertArrayEquals(byteArrayOf(1, 2, 3), files.getValue("page_0001.jpg"))
        assertArrayEquals(byteArrayOf(4, 5, 6, 7), files.getValue("page_0002.png"))

        assertEquals(treeUri, store.current.download.storageLocation)
        assertEquals(DownloadNamingRule.TITLE_AND_GID, store.current.download.namingRule)
        // Local files are kept as the active offline store.
        assertTrue(java.io.File(first).isFile)
        assertTrue(java.io.File(second).isFile)
    }

    @Test
    fun writeFailureRollsBackWrittenFoldersAndLeavesLocationUnchanged() = runBlocking {
        seedTask(
            gid = 1L,
            token = "tok-1",
            title = "First",
            status = "COMPLETED",
            pages = listOf(page(0, localPage("a.jpg", byteArrayOf(1, 1)), size = 2)),
        )
        seedTask(
            gid = 2L,
            token = "tok-2",
            title = "Second",
            status = "COMPLETED",
            pages = listOf(page(0, localPage("b.jpg", byteArrayOf(2, 2)), size = 2)),
        )
        tree.failWriteAt = 2

        val result = repository().migrateCompletedDownloads(treeUri)

        assertEquals(DownloadMigrationErrors.WRITE_FAILED, result.failureDetail())
        assertNull(store.current.download.storageLocation)
        assertTrue("all written task folders must be rolled back", tree.allFileNames().isEmpty())
        assertEquals("both the finished and the partially written folder were removed", 2, tree.deletedDirectories.size)
        assertTrue(tree.dir(treeUri, "Emaki") != null)
    }

    @Test
    fun verifyFailureRollsBackAndReportsVerificationError() = runBlocking {
        seedTask(
            gid = 3L,
            token = "tok-3",
            title = "Verify Me",
            status = "COMPLETED",
            pages = listOf(
                page(0, localPage("a.jpg", byteArrayOf(1, 2)), size = 2),
                page(1, localPage("b.jpg", byteArrayOf(3, 4)), size = 2),
            ),
        )
        tree.corruptReadAt = 2

        val result = repository().migrateCompletedDownloads(treeUri)

        assertEquals(DownloadMigrationErrors.VERIFY_FAILED, result.failureDetail())
        assertNull(store.current.download.storageLocation)
        assertTrue(tree.allFileNames().isEmpty())
        assertEquals(1, tree.deletedDirectories.size)
    }

    @Test
    fun missingSourceFileFailsAndRollsBackTheTaskFolder() = runBlocking {
        val existing = localPage("page_0001.jpg", byteArrayOf(1))
        val missing = temp.newFolder("missing_src").resolve("page_0002.jpg").absolutePath
        seedTask(
            gid = 4L,
            token = "tok-4",
            title = "Missing Page",
            status = "COMPLETED",
            pages = listOf(page(0, existing, size = 1), page(1, missing, size = 1)),
        )

        val result = repository().migrateCompletedDownloads(treeUri)

        assertEquals(DownloadMigrationErrors.SOURCE_MISSING, result.failureDetail())
        assertNull(store.current.download.storageLocation)
        assertTrue(tree.allFileNames().isEmpty())
        assertEquals(1, tree.deletedDirectories.size)
    }

    @Test
    fun invalidTreeUriAndNoCompletedDownloadsAreRejectedWithoutTouchingTheStore() = runBlocking {
        val repo = repository()
        assertEquals(
            DownloadMigrationErrors.INVALID_TREE_URI,
            repo.migrateCompletedDownloads("file:///sdcard/emaki").failureDetail(),
        )
        assertEquals(
            DownloadMigrationErrors.INVALID_TREE_URI,
            repo.migrateCompletedDownloads("content://authority/document/1").failureDetail(),
        )
        assertEquals(0, tree.ensureCount)

        assertEquals(
            DownloadMigrationErrors.NO_COMPLETED_DOWNLOADS,
            repo.migrateCompletedDownloads(treeUri).failureDetail(),
        )
        assertEquals(0, tree.ensureCount)
        assertNull(store.current.download.storageLocation)
    }

    @Test
    fun safDirectoryUnavailableAndPostCopyRecordFailureBothFailCleanly() = runBlocking {
        seedTask(
            gid = 5L,
            token = "tok-5",
            title = "Folder Fail",
            status = "COMPLETED",
            pages = listOf(page(0, localPage("c.jpg", byteArrayOf(5)), size = 1)),
        )
        tree.failEnsureAt = 1
        val unavailable = repository().migrateCompletedDownloads(treeUri)
        assertEquals(DownloadMigrationErrors.SAF_UNAVAILABLE, unavailable.failureDetail())
        assertNull(store.current.download.storageLocation)

        tree.failEnsureAt = null
        val repo = repository()
        store.failUpdatesWith = IllegalStateException("disk full")
        val recordFailed = repo.migrateCompletedDownloads(treeUri)
        assertEquals(DownloadMigrationErrors.RECORD_FAILED, recordFailed.failureDetail())
        assertTrue("verified copies are rolled back when recording fails", tree.allFileNames().isEmpty())
        assertNull(store.current.download.storageLocation)
        assertFalse(tree.deletedDirectories.isEmpty())
    }
}

/** In-memory document tree supporting failure/corruption injection for migration tests. */
private class FakeSafTreeStore : SafTreeStore {
    private val directories = mutableMapOf<String, MutableMap<String, ByteArray>>()
    private val childDirs = mutableMapOf<String, MutableMap<String, String>>()
    val deletedDirectories = mutableListOf<String>()
    var failEnsureAt: Int? = null
    var failWriteAt: Int? = null
    var corruptReadAt: Int? = null
    var ensureCount: Int = 0
        private set
    private var writeCount = 0
    private var readCount = 0
    private var nextId = 0

    override suspend fun ensureDirectory(treeUri: String, displayName: String): String? {
        ensureCount += 1
        if (failEnsureAt == ensureCount) return null
        val dirs = childDirs.getOrPut(treeUri) { mutableMapOf() }
        val existing = dirs[displayName]
        if (existing != null) return existing
        nextId += 1
        val uri = "fake://dir/$nextId/$displayName"
        dirs[displayName] = uri
        directories[uri] = mutableMapOf()
        childDirs[uri] = mutableMapOf()
        return uri
    }

    override suspend fun writeFile(
        directoryUri: String,
        displayName: String,
        mimeType: String,
        bytes: ByteArray,
    ): Boolean {
        writeCount += 1
        if (failWriteAt == writeCount) return false
        val files = directories[directoryUri] ?: return false
        files[displayName] = bytes.copyOf()
        return true
    }

    override suspend fun readFile(directoryUri: String, displayName: String): ByteArray? {
        readCount += 1
        val bytes = directories[directoryUri]?.get(displayName) ?: return null
        return if (corruptReadAt == readCount) bytes + byteArrayOf(0) else bytes.copyOf()
    }

    override suspend fun deleteDirectory(directoryUri: String): Boolean {
        deletedDirectories += directoryUri
        directories.remove(directoryUri)
        childDirs.remove(directoryUri)
        childDirs.values.forEach { children -> children.entries.removeAll { it.value == directoryUri } }
        return true
    }

    fun dir(parentUri: String, name: String): String? = childDirs[parentUri]?.get(name)

    fun files(directoryUri: String): Map<String, ByteArray> = directories[directoryUri].orEmpty()

    fun allFileNames(): List<String> = directories.values.flatMap { it.keys }
}
