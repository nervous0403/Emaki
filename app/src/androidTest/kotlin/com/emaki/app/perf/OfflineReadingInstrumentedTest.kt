package com.emaki.app.perf

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.database.EmakiDatabase
import com.emaki.data.reader.AndroidPageDecoder
import com.emaki.data.reader.DiskPageCacheImpl
import com.emaki.data.reader.MemoryPageCache
import com.emaki.data.reader.OfflineFirstReaderPageSource
import com.emaki.data.reader.ReaderPageLoaderImpl
import com.emaki.data.repository.DownloadRepositoryImpl
import com.emaki.domain.download.ArchiveImportRules
import com.emaki.domain.download.DownloadPageStatus
import com.emaki.domain.reader.PageBytesFetcher
import com.emaki.domain.reader.PageLoadOrigin
import com.emaki.domain.reader.PageLoadResult
import com.emaki.domain.reader.PageTargetSize
import com.emaki.domain.reader.ReaderGalleryRef
import com.emaki.domain.reader.ReaderOfflineInfo
import com.emaki.domain.reader.ReaderPage
import com.emaki.domain.reader.ReaderPageAddress
import com.emaki.domain.reader.ReaderPageList
import com.emaki.domain.reader.ReaderPageSource
import com.emaki.download.ArchiveDownloadImporter
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device E6-04 smoke: imports a real cbz through the production importer into Room +
 * app-private storage, then reads every page back through the offline reader source, the real
 * Android decoder and the downloads FileProvider without touching the network.
 */
@RunWith(AndroidJUnit4::class)
class OfflineReadingInstrumentedTest {
    @Test
    fun importsCbzThenReadsAndDecodesEveryPageOfflineWithoutNetwork() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val dbName = "emaki-e6-04-${System.nanoTime()}.db"
        val db = EmakiDatabase.create(context, dbName)
        val rootDir = File(context.filesDir, "downloads").apply { mkdirs() }
        val zipFile = File(context.cacheDir, "emaki_e6_04_${System.nanoTime()}.cbz")
        val cacheDir = File(context.cacheDir, "emaki_e6_04_cache_${System.nanoTime()}")
        zipFile.writeBytes(
            zipBytes(
                listOf(
                    "page_2.jpg" to jpegBytes(Color.rgb(200, 80, 60)),
                    "ComicInfo.xml" to "<ComicInfo><Title>离线测试漫画</Title><Writer>Aoi</Writer><Genre>Romance, Fantasy</Genre></ComicInfo>".toByteArray(),
                    "page_1.jpg" to jpegBytes(Color.rgb(40, 120, 200)),
                    "page_10.jpg" to jpegBytes(Color.rgb(60, 160, 90)),
                ),
            ),
        )
        val repository = DownloadRepositoryImpl(db.downloadDao())
        val importer = ArchiveDownloadImporter(repository = repository, rootDir = rootDir)
        val task = try {
            runBlocking {
                when (val result = importer.importArchive(zipFile.name) { zipFile.inputStream() }) {
                    is AppResult.Success -> result.value
                    is AppResult.Failure -> error("import failed: ${result.error}")
                }
            }
        } finally {
            zipFile.delete()
        }
        val finalDir = task.saveDir?.let(::File)
        try {
            assertTrue(task.gid >= ArchiveImportRules.LOCAL_GID_BASE)
            assertEquals("离线测试漫画", task.title)
            assertEquals("Aoi", task.uploader)
            assertEquals(listOf("Romance", "Fantasy"), task.tags)
            assertEquals(3, task.pageCount)

            val pages = runBlocking { db.downloadDao().getPages(task.id) }
            assertEquals(listOf(0, 1, 2), pages.map { it.pageIndex })
            assertTrue(pages.all { it.status == DownloadPageStatus.DONE.name })
            assertEquals(
                listOf("page_0001.jpg", "page_0002.jpg", "page_0003.jpg"),
                pages.map { File(it.filePath!!).name },
            )
            pages.forEach { page -> assertTrue(File(page.filePath!!).isFile) }

            val remote = object : ReaderPageSource {
                var calls = 0
                override suspend fun getPageList(gallery: ReaderGalleryRef): AppResult<ReaderPageList> {
                    calls += 1
                    return AppResult.Failure(AppError.Offline)
                }

                override suspend fun resolvePage(
                    gallery: ReaderGalleryRef,
                    page: ReaderPage,
                ): AppResult<ReaderPageAddress> {
                    calls += 1
                    return AppResult.Failure(AppError.Offline)
                }
            }
            val source = OfflineFirstReaderPageSource(remoteSource = remote, downloadRepository = repository)
            val gallery = ReaderGalleryRef(gid = task.gid, token = task.token, title = task.title)
            val list = runBlocking {
                (source.getPageList(gallery) as AppResult.Success<ReaderPageList>).value
            }
            assertEquals(3, list.pages.size)
            assertEquals(ReaderOfflineInfo(availablePages = 3, totalPages = 3), list.offline)

            val localReader = PageBytesFetcher { address ->
                when (address) {
                    is ReaderPageAddress.LocalFile -> AppResult.Success(File(address.path).readBytes())
                    is ReaderPageAddress.Remote -> AppResult.Failure(AppError.Offline)
                }
            }
            val loader = ReaderPageLoaderImpl(
                source = source,
                bytesFetcher = localReader,
                decoder = AndroidPageDecoder(),
                memoryCache = MemoryPageCache(maxBytes = 16L * 1024 * 1024),
                diskCache = DiskPageCacheImpl(directory = cacheDir, maxBytes = 16L * 1024 * 1024),
            )
            val target = PageTargetSize(width = 200, height = 300)
            list.pages.forEachIndexed { index, page ->
                val result = runBlocking { loader.loadPage(gallery, page, target) }
                assertTrue("page $index failed: $result", result is PageLoadResult.Success)
                val loaded = (result as PageLoadResult.Success).loaded
                assertTrue(loaded.page.width > 0 && loaded.page.height > 0)
                assertEquals(PageLoadOrigin.LOCAL_FILE, loaded.origin)
                assertTrue(loaded.page.width <= 200 && loaded.page.height <= 300)
            }
            assertEquals("offline reading must not touch the remote source", 0, remote.calls)

            val firstFile = File(pages[0].filePath!!)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.downloads.fileprovider",
                firstFile,
            )
            val readBack = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            assertNotNull("FileProvider could not serve the downloaded page", readBack)
            assertEquals(firstFile.length(), readBack!!.size.toLong())
        } finally {
            runBlocking { repository.deleteTasks(listOf(task.id)) }
            finalDir?.deleteRecursively()
            cacheDir.deleteRecursively()
            db.close()
            context.deleteDatabase(dbName)
        }
    }

    private fun jpegBytes(color: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(100, 150, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(color)
        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)
        bitmap.recycle()
        return output.toByteArray()
    }

    private fun zipBytes(entries: List<Pair<String, ByteArray>>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }
}
