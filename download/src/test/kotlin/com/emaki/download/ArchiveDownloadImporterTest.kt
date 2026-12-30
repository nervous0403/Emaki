package com.emaki.download

import android.app.Application
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.database.EmakiDatabase
import com.emaki.core.testing.FakeDownloadRepository
import com.emaki.domain.download.ArchiveImportLimits
import com.emaki.domain.download.ArchiveImportRules
import com.emaki.domain.download.DownloadArchiveImporter
import com.emaki.domain.download.DownloadErrors
import com.emaki.domain.download.DownloadPageStatus
import com.emaki.domain.download.DownloadRepository
import com.emaki.domain.download.DownloadTaskStatus
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
class ArchiveDownloadImporterTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: EmakiDatabase
    private lateinit var clock: FakeClock
    private lateinit var repository: DownloadRepository
    private lateinit var rootDir: File

    private val jpegOne = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + "page-one".toByteArray()
    private val jpegTwo = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE1.toByte()) + "page-two".toByteArray()
    private val jpegTen = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE2.toByte()) + "page-ten".toByteArray()
    private val pngOne = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00) + "png-one".toByteArray()

    @Before
    fun setUp() = runBlocking {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        db = testDatabase(app)
        seedDefaultLabel(db)
        clock = FakeClock()
        repository = testRepository(db, clock)
        rootDir = tempFolder.newFolder("downloads")
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun importer(
        repo: DownloadRepository = repository,
        limits: ArchiveImportLimits = ArchiveImportLimits(),
    ): DownloadArchiveImporter = ArchiveDownloadImporter(
        repository = repo,
        rootDir = rootDir,
        limits = limits,
    )

    private fun zipBytes(entries: List<Pair<String, ByteArray>>, directoryEntries: List<String> = emptyList()): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            directoryEntries.forEach { name ->
                zip.putNextEntry(ZipEntry(name))
                zip.closeEntry()
            }
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    private fun errorDetail(result: AppResult<*>): String? {
        val failure = result as? AppResult.Failure ?: return null
        return (failure.error as? AppError.Storage)?.detail
    }

    private fun residualFiles(): List<File> =
        rootDir.listFiles()?.flatMap { file ->
            if (file.isFile) listOf(file) else listOf(file) + file.listFiles().orEmpty().toList()
        }.orEmpty()

    @Test
    fun importsCbzWithMetadataNaturalPageOrderAndCleanTempDirectory() = runBlocking {
        val comicInfo = """
            <?xml version="1.0" encoding="utf-8"?>
            <ComicInfo>
              <Title>Moon &amp; Library</Title>
              <Writer>Aoi</Writer>
              <Genre>Romance, Fantasy</Genre>
            </ComicInfo>
        """.trimIndent().toByteArray()
        val bytes = zipBytes(
            entries = listOf(
                "page_10.jpg" to jpegTen,
                "ComicInfo.xml" to comicInfo,
                "page_2.jpg" to jpegTwo,
                "page_1.png" to pngOne,
                "notes.txt" to "ignored".toByteArray(),
            ),
            directoryEntries = listOf("pages/"),
        )

        val task = (importer().importArchive("[Group] Moon Library.cbz") { bytes.inputStream() } as AppResult.Success).value

        assertEquals("Moon & Library", task.title)
        assertEquals("Aoi", task.uploader)
        assertEquals(listOf("Romance", "Fantasy"), task.tags)
        assertEquals(3, task.pageCount)
        assertEquals((pngOne.size + jpegTwo.size + jpegTen.size).toLong(), task.totalBytes)
        assertEquals(DownloadTaskStatus.COMPLETED, task.status)
        assertTrue(task.gid >= ArchiveImportRules.LOCAL_GID_BASE)
        assertEquals("local_${task.gid}", task.token)
        assertEquals(clock.nowMillis, task.completedAt)
        assertNotNull(task.saveDir)

        val pages = db.downloadDao().getPages(task.id)
        assertEquals(3, pages.size)
        assertEquals(listOf(0, 1, 2), pages.map { it.pageIndex })
        assertTrue(pages.all { it.status == DownloadPageStatus.DONE.name })
        assertEquals(
            listOf("page_0001.png", "page_0002.jpg", "page_0003.jpg"),
            pages.map { File(it.filePath!!).name },
        )
        // Natural ordering: page_1 < page_2 < page_10.
        assertTrue(File(pages[0].filePath!!).readBytes().contentEquals(pngOne))
        assertTrue(File(pages[1].filePath!!).readBytes().contentEquals(jpegTwo))
        assertTrue(File(pages[2].filePath!!).readBytes().contentEquals(jpegTen))
        pages.forEach { page ->
            val file = File(page.filePath!!)
            assertTrue(file.isFile)
            assertTrue(file.parentFile!!.parentFile == rootDir)
            assertEquals(file.length(), page.sizeBytes)
        }
        val directories = rootDir.listFiles().orEmpty().map { it.name }
        assertEquals(1, directories.size)
        assertTrue(directories.single().startsWith("import_"))
        assertTrue("temporary import directory must be cleaned", directories.none { it.startsWith(".import_") })
    }

    @Test
    fun fallsBackToFileNameMetaWhenComicInfoIsAbsent() = runBlocking {
        val bytes = zipBytes(
            entries = listOf(
                "001.jpg" to jpegOne,
                "002.jpg" to jpegTwo,
            ),
        )
        val task = (importer().importArchive("C:/downloads/雨后的城市与猫.cbz") { bytes.inputStream() } as AppResult.Success).value
        assertEquals("雨后的城市与猫", task.title)
        assertNull(task.uploader)
        assertTrue(task.tags.isEmpty())
        assertEquals(2, task.pageCount)
        assertEquals(listOf("page_0001.jpg", "page_0002.jpg"), db.downloadDao().getPages(task.id).map { File(it.filePath!!).name })
    }

    @Test
    fun rejectsUnsupportedFormatsWithoutReadingInput() = runBlocking {
        var opened = false
        val result = importer().importArchive("book.7z") {
            opened = true
            error("should not read")
        }
        assertEquals(DownloadErrors.ARCHIVE_UNSUPPORTED_FORMAT, errorDetail(result))
        assertEquals(false, opened)

        val rarResult = importer().importArchive("book.rar") { ByteArray(0).inputStream() }
        assertEquals(DownloadErrors.ARCHIVE_UNSUPPORTED_FORMAT, errorDetail(rarResult))
        assertTrue(residualFiles().isEmpty())
    }

    @Test
    fun rejectsPathTraversalEntriesAndLeavesNoResidualFiles() = runBlocking {
        val bytes = zipBytes(
            entries = listOf(
                "page_1.jpg" to jpegOne,
                "../evil.jpg" to jpegTwo,
            ),
        )
        val result = importer().importArchive("evil.cbz") { bytes.inputStream() }
        assertEquals(DownloadErrors.ARCHIVE_PATH_TRAVERSAL, errorDetail(result))
        assertTrue(residualFiles().isEmpty())
        assertEquals(0, db.downloadDao().getAllTasks().size)
        assertEquals(0, db.downloadDao().getAllPages().size)

        val nestedBytes = zipBytes(entries = listOf("a/../../evil.jpg" to jpegTwo))
        assertEquals(
            DownloadErrors.ARCHIVE_PATH_TRAVERSAL,
            errorDetail(importer().importArchive("evil2.cbz") { nestedBytes.inputStream() }),
        )
        assertTrue(residualFiles().isEmpty())
    }

    @Test
    fun rejectsTooManyEntries() = runBlocking {
        val entries = (0 until 4).map { index -> "page_$index.jpg" to jpegOne }
        val bytes = zipBytes(entries = entries)
        val result = importer(limits = ArchiveImportLimits(maxEntries = 3)).importArchive("many.cbz") { bytes.inputStream() }
        assertEquals(DownloadErrors.ARCHIVE_TOO_MANY_ENTRIES, errorDetail(result))
        assertTrue(residualFiles().isEmpty())
    }

    @Test
    fun rejectsOversizedEntryAndOversizedTotal() = runBlocking {
        val bigEntry = zipBytes(entries = listOf("page_1.jpg" to (jpegOne + ByteArray(128))))
        val entryResult = importer(
            limits = ArchiveImportLimits(maxEntries = 10, maxEntryBytes = 64, maxTotalBytes = 1024),
        ).importArchive("big.cbz") { bigEntry.inputStream() }
        assertEquals(DownloadErrors.ARCHIVE_TOO_LARGE, errorDetail(entryResult))
        assertTrue(residualFiles().isEmpty())

        val totalBytes = zipBytes(
            entries = listOf(
                "page_1.jpg" to jpegOne,
                "page_2.jpg" to jpegTwo,
                "page_3.jpg" to jpegTen,
            ),
        )
        val totalLimit = (jpegOne.size * 2 + 1).toLong()
        val totalResult = importer(
            limits = ArchiveImportLimits(maxEntries = 10, maxEntryBytes = 1024, maxTotalBytes = totalLimit),
        ).importArchive("total.cbz") { totalBytes.inputStream() }
        assertEquals(DownloadErrors.ARCHIVE_TOO_LARGE, errorDetail(totalResult))
        assertTrue(residualFiles().isEmpty())
    }

    @Test
    fun rejectsImageExtensionWithNonImageBytes() = runBlocking {
        val bytes = zipBytes(
            entries = listOf(
                "page_1.jpg" to jpegOne,
                "page_2.jpg" to "<html>not an image</html>".toByteArray(),
            ),
        )
        val result = importer().importArchive("fake.cbz") { bytes.inputStream() }
        assertEquals(DownloadErrors.ARCHIVE_INVALID_IMAGE, errorDetail(result))
        assertTrue(residualFiles().isEmpty())
    }

    @Test
    fun rejectsCorruptAndNonZipArchives() = runBlocking {
        val nonZip = "this is not a zip archive".toByteArray()
        val nonZipResult = importer().importArchive("broken.cbz") { nonZip.inputStream() }
        assertEquals(DownloadErrors.ARCHIVE_CORRUPT, errorDetail(nonZipResult))
        assertTrue(residualFiles().isEmpty())

        val valid = zipBytes(entries = listOf("page_1.jpg" to jpegOne, "page_2.jpg" to jpegTwo))
        val truncated = valid.copyOfRange(0, valid.size / 2)
        val truncatedResult = importer().importArchive("truncated.cbz") { truncated.inputStream() }
        assertEquals(DownloadErrors.ARCHIVE_CORRUPT, errorDetail(truncatedResult))
        assertTrue(residualFiles().isEmpty())
    }

    @Test
    fun rejectsArchiveWithoutImages() = runBlocking {
        val onlyText = zipBytes(entries = listOf("notes.txt" to "hello".toByteArray()))
        assertEquals(
            DownloadErrors.ARCHIVE_EMPTY,
            errorDetail(importer().importArchive("text.cbz") { onlyText.inputStream() }),
        )
        val empty = zipBytes(entries = emptyList())
        assertEquals(
            DownloadErrors.ARCHIVE_EMPTY,
            errorDetail(importer().importArchive("empty.cbz") { empty.inputStream() }),
        )
        assertTrue(residualFiles().isEmpty())
    }

    @Test
    fun cleansMovedDirectoryWhenRepositoryRejectsImport() = runBlocking {
        val failingRepo = FakeDownloadRepository().apply {
            onImportCompletedTask = { AppResult.Failure(AppError.Storage(detail = "import_failed")) }
        }
        val bytes = zipBytes(entries = listOf("page_1.jpg" to jpegOne))
        val result = importer(repo = failingRepo).importArchive("failed.cbz") { bytes.inputStream() }
        assertEquals("import_failed", errorDetail(result))
        assertTrue(residualFiles().isEmpty())
        assertEquals(0, db.downloadDao().getAllTasks().size)
    }

    @Test
    fun closesInputStreamAfterSuccessfulImport() = runBlocking {
        val bytes = zipBytes(entries = listOf("page_1.jpg" to jpegOne))
        var closed = false
        val result = importer().importArchive("cancelled.cbz") {
            object : java.io.InputStream() {
                private val delegate = bytes.inputStream()
                override fun read(): Int = delegate.read()
                override fun close() {
                    closed = true
                    delegate.close()
                }
            }
        }
        assertTrue(result is AppResult.Success)
        assertTrue(closed)
    }
}
