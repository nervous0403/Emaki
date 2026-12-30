package com.emaki.data.reader

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.testing.FakeDownloadRepository
import com.emaki.core.testing.FakeReaderPageSource
import com.emaki.domain.download.DownloadPage
import com.emaki.domain.download.DownloadPageStatus
import com.emaki.domain.download.DownloadTask
import com.emaki.domain.download.DownloadTaskStatus
import com.emaki.domain.reader.ReaderGalleryRef
import com.emaki.domain.reader.ReaderOfflineInfo
import com.emaki.domain.reader.ReaderPage
import com.emaki.domain.reader.ReaderPageAddress
import com.emaki.domain.reader.ReaderPageList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineFirstReaderPageSourceTest {
    private val gallery = ReaderGalleryRef(gid = 42L, token = "tok", title = "Moon Library")

    private fun task(
        status: DownloadTaskStatus,
        pageCount: Int,
        id: Long = 7L,
        gid: Long = gallery.gid,
        token: String = gallery.token,
    ) = DownloadTask(
        id = id,
        gid = gid,
        token = token,
        title = gallery.title ?: "Gallery",
        pageCount = pageCount,
        status = status,
    )

    private fun page(
        taskId: Long = 7L,
        index: Int,
        status: DownloadPageStatus,
        path: String? = null,
    ) = DownloadPage(
        id = taskId * 100 + index,
        taskId = taskId,
        pageIndex = index,
        filePath = path,
        status = status,
    )

    private fun repoWith(
        tasks: List<DownloadTask>,
        pages: Map<Long, List<DownloadPage>>,
    ) = FakeDownloadRepository().apply {
        tasksFlow.value = tasks
        pagesFlow.value = pages
    }

    @Test
    fun completedTaskServesLocalPagesWithoutTouchingRemoteSource() = runTest {
        val localPages = listOf(
            page(index = 0, status = DownloadPageStatus.DONE, path = "/files/downloads/task_7/page_0001.jpg"),
            page(index = 1, status = DownloadPageStatus.DONE, path = "/files/downloads/task_7/page_0002.png"),
            page(index = 2, status = DownloadPageStatus.DONE, path = "/files/downloads/task_7/page_0003.jpg"),
        )
        val repo = repoWith(
            tasks = listOf(task(DownloadTaskStatus.COMPLETED, pageCount = 3)),
            pages = mapOf(7L to localPages),
        )
        val remote = FakeReaderPageSource()
        val source = OfflineFirstReaderPageSource(remoteSource = remote, downloadRepository = repo)

        val result = source.getPageList(gallery)
        val list = (result as AppResult.Success).value
        assertEquals(3, list.pages.size)
        assertEquals(listOf(0, 1, 2), list.pages.map { it.index })
        assertEquals(localPages.map { it.filePath }, list.pages.map { it.imageUrl })
        assertEquals(ReaderOfflineInfo(availablePages = 3, totalPages = 3), list.offline)
        assertFalse(list.offline!!.partial)
        assertTrue("remote page list must not be requested", remote.pageListRequests.isEmpty())

        val address = source.resolvePage(gallery, list.pages[1])
        assertEquals(
            ReaderPageAddress.LocalFile("/files/downloads/task_7/page_0002.png"),
            (address as AppResult.Success).value,
        )
        assertTrue("remote resolve must not be requested", remote.resolveRequests.isEmpty())
    }

    @Test
    fun trimmedTokenStillMatchesDownloadedTask() = runTest {
        val repo = repoWith(
            tasks = listOf(task(DownloadTaskStatus.COMPLETED, pageCount = 1)),
            pages = mapOf(
                7L to listOf(page(index = 0, status = DownloadPageStatus.DONE, path = "/files/downloads/task_7/page_0001.jpg")),
            ),
        )
        val remote = FakeReaderPageSource()
        val source = OfflineFirstReaderPageSource(remote, repo)

        val result = source.getPageList(gallery.copy(token = "  tok  "))
        assertTrue(result is AppResult.Success)
        assertTrue((result as AppResult.Success).value.offline != null)
        assertTrue(remote.pageListRequests.isEmpty())
    }

    @Test
    fun partialTaskOnlineUsesRemoteListAndRemoteResolve() = runTest {
        val repo = repoWith(
            tasks = listOf(task(DownloadTaskStatus.DOWNLOADING, pageCount = 4)),
            pages = mapOf(
                7L to listOf(
                    page(index = 0, status = DownloadPageStatus.DONE, path = "/files/downloads/task_7/page_0001.jpg"),
                    page(index = 1, status = DownloadPageStatus.PENDING),
                    page(index = 2, status = DownloadPageStatus.DONE, path = "/files/downloads/task_7/page_0003.jpg"),
                    page(index = 3, status = DownloadPageStatus.PENDING),
                ),
            ),
        )
        val remote = FakeReaderPageSource(
            onPageList = { ref ->
                AppResult.Success(
                    ReaderPageList(
                        gallery = ref,
                        pages = (0 until 4).map { ReaderPage(index = it, pageUrl = "https://e-hentai.org/s/x/$it") },
                    ),
                )
            },
            onResolvePage = { _, page ->
                AppResult.Success(
                    ReaderPageAddress.Remote(
                        imageUrl = "https://img.test/${page.index}.jpg",
                        referer = "https://e-hentai.org/s/x/${page.index}",
                    ),
                )
            },
        )
        val source = OfflineFirstReaderPageSource(remote, repo)

        val list = (source.getPageList(gallery) as AppResult.Success).value
        assertEquals(4, list.pages.size)
        assertEquals(null, list.offline)
        assertEquals(1, remote.pageListRequests.size)

        val address = source.resolvePage(gallery, list.pages[0])
        assertTrue((address as AppResult.Success).value is ReaderPageAddress.Remote)
        assertEquals(1, remote.resolveRequests.size)
    }

    @Test
    fun partialTaskOfflineFallsBackToDonePagesWithReadableRange() = runTest {
        val repo = repoWith(
            tasks = listOf(task(DownloadTaskStatus.DOWNLOADING, pageCount = 4)),
            pages = mapOf(
                7L to listOf(
                    page(index = 0, status = DownloadPageStatus.DONE, path = "/files/downloads/task_7/page_0001.jpg"),
                    page(index = 1, status = DownloadPageStatus.FAILED),
                    page(index = 2, status = DownloadPageStatus.DONE, path = "/files/downloads/task_7/page_0003.jpg"),
                    page(index = 3, status = DownloadPageStatus.PENDING),
                ),
            ),
        )
        val remote = FakeReaderPageSource(onPageList = { AppResult.Failure(AppError.Offline) })
        val source = OfflineFirstReaderPageSource(remote, repo)

        val list = (source.getPageList(gallery) as AppResult.Success).value
        assertEquals(2, list.pages.size)
        assertEquals(listOf(0, 1), list.pages.map { it.index })
        assertEquals(
            listOf("/files/downloads/task_7/page_0001.jpg", "/files/downloads/task_7/page_0003.jpg"),
            list.pages.map { it.imageUrl },
        )
        assertEquals(ReaderOfflineInfo(availablePages = 2, totalPages = 4), list.offline)
        assertTrue(list.offline!!.partial)
        assertEquals(1, remote.pageListRequests.size)

        val address = source.resolvePage(gallery, list.pages[1])
        assertEquals(
            ReaderPageAddress.LocalFile("/files/downloads/task_7/page_0003.jpg"),
            (address as AppResult.Success).value,
        )
        assertTrue("offline pages must not resolve through remote", remote.resolveRequests.isEmpty())
    }

    @Test
    fun offlineWithoutDonePagesReturnsRemoteOfflineError() = runTest {
        val repo = repoWith(
            tasks = listOf(task(DownloadTaskStatus.QUEUED, pageCount = 4)),
            pages = mapOf(7L to listOf(page(index = 0, status = DownloadPageStatus.PENDING))),
        )
        val remote = FakeReaderPageSource(onPageList = { AppResult.Failure(AppError.Offline) })
        val source = OfflineFirstReaderPageSource(remote, repo)

        val result = source.getPageList(gallery)
        assertEquals(AppError.Offline, (result as AppResult.Failure).error)
    }

    @Test
    fun remoteParseErrorDoesNotFallbackToPartialLocalPages() = runTest {
        val repo = repoWith(
            tasks = listOf(task(DownloadTaskStatus.PAUSED, pageCount = 4)),
            pages = mapOf(
                7L to listOf(page(index = 0, status = DownloadPageStatus.DONE, path = "/files/downloads/task_7/page_0001.jpg")),
            ),
        )
        val parseError = AppError.Parse(pageType = "reader_pages")
        val remote = FakeReaderPageSource(onPageList = { AppResult.Failure(parseError) })
        val source = OfflineFirstReaderPageSource(remote, repo)

        val result = source.getPageList(gallery)
        assertEquals(parseError, (result as AppResult.Failure).error)
    }

    @Test
    fun noDownloadTaskDelegatesToRemote() = runTest {
        val repo = repoWith(tasks = emptyList(), pages = emptyMap())
        val remote = FakeReaderPageSource()
        val source = OfflineFirstReaderPageSource(remote, repo)

        val list = (source.getPageList(gallery) as AppResult.Success).value
        assertEquals(3, list.pages.size)
        assertEquals(null, list.offline)
        assertEquals(1, remote.pageListRequests.size)
    }

    @Test
    fun completedTaskWithNoDonePagesFallsBackToRemote() = runTest {
        val repo = repoWith(
            tasks = listOf(task(DownloadTaskStatus.COMPLETED, pageCount = 2)),
            pages = mapOf(7L to listOf(page(index = 0, status = DownloadPageStatus.PENDING))),
        )
        val remote = FakeReaderPageSource()
        val source = OfflineFirstReaderPageSource(remote, repo)

        val list = (source.getPageList(gallery) as AppResult.Success).value
        assertEquals(3, list.pages.size)
        assertEquals(null, list.offline)
        assertEquals(1, remote.pageListRequests.size)
    }

    @Test
    fun partialOfflinePagesUseTaskPageCountOrHighestIndexForTotal() = runTest {
        val repo = repoWith(
            tasks = listOf(task(DownloadTaskStatus.PAUSED, pageCount = 0)),
            pages = mapOf(
                7L to listOf(
                    page(index = 0, status = DownloadPageStatus.DONE, path = "/files/downloads/task_7/page_0001.jpg"),
                    page(index = 4, status = DownloadPageStatus.DONE, path = "/files/downloads/task_7/page_0005.jpg"),
                ),
            ),
        )
        val remote = FakeReaderPageSource(onPageList = { AppResult.Failure(AppError.Offline) })
        val source = OfflineFirstReaderPageSource(remote, repo)

        val list = (source.getPageList(gallery) as AppResult.Success).value
        assertEquals(ReaderOfflineInfo(availablePages = 2, totalPages = 5), list.offline)
    }
}
