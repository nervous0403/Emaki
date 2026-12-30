package com.emaki.feature.downloads

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.emaki.domain.download.DownloadTask
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class DownloadFileActionsTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var task: DownloadTask
    private lateinit var dir: File
    private lateinit var pageOne: File
    private lateinit var pageTwo: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        task = DownloadTask(id = 1L, gid = 1L, token = "tok", title = "月下的图书馆")
        dir = tempFolder.newFolder("task_1")
        pageOne = File(dir, "page_0001.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        pageTwo = File(dir, "page_0002.jpg").apply { writeBytes(byteArrayOf(4, 5, 6)) }
    }

    private fun actions(
        started: MutableList<Intent>,
        startResult: Boolean = true,
        requested: MutableList<File> = mutableListOf(),
    ): AndroidDownloadFileActions = AndroidDownloadFileActions(
        context = context,
        uriFactory = { file ->
            requested += file
            Uri.parse("content://com.emaki.test/${file.name}")
        },
        startActivity = { intent ->
            started += intent
            startResult
        },
    )

    @Suppress("DEPRECATION")
    @Test
    fun shareMultipleFilesBuildsChooserWithSendMultipleClipDataAndGrant() {
        val started = mutableListOf<Intent>()
        val missing = File(dir, "missing.jpg")
        val result = actions(started).shareFiles(
            task,
            listOf(pageOne.absolutePath, pageTwo.absolutePath, missing.absolutePath),
        )

        assertEquals(DownloadFileActionResult.SHARED, result)
        assertEquals(1, started.size)
        val chooser = started.single()
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val send = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertNotNull(send)
        requireNotNull(send)
        assertEquals(Intent.ACTION_SEND_MULTIPLE, send.action)
        assertEquals("image/*", send.type)
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        val streams = send.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
        assertNotNull(streams)
        assertEquals(
            listOf("content://com.emaki.test/page_0001.jpg", "content://com.emaki.test/page_0002.jpg"),
            streams!!.map { it.toString() },
        )
        val clip = send.clipData
        assertNotNull(clip)
        assertEquals(2, clip!!.itemCount)
        assertEquals("content://com.emaki.test/page_0001.jpg", clip.getItemAt(0).uri.toString())
        assertEquals("content://com.emaki.test/page_0002.jpg", clip.getItemAt(1).uri.toString())
    }

    @Suppress("DEPRECATION")
    @Test
    fun shareSingleFileUsesSendAction() {
        val started = mutableListOf<Intent>()
        val result = actions(started).shareFiles(task, listOf(pageOne.absolutePath))

        assertEquals(DownloadFileActionResult.SHARED, result)
        val chooser = started.single()
        val send = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        requireNotNull(send)
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("image/*", send.type)
        val stream = send.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        assertEquals("content://com.emaki.test/page_0001.jpg", stream?.toString())
        assertEquals(1, send.clipData?.itemCount)
    }

    @Test
    fun shareWithoutExistingFilesIsUnavailableAndDoesNotLaunch() {
        val started = mutableListOf<Intent>()
        val result = actions(started).shareFiles(task, listOf(File(dir, "missing.jpg").absolutePath, "  "))

        assertEquals(DownloadFileActionResult.UNAVAILABLE, result)
        assertTrue(started.isEmpty())
    }

    @Test
    fun shareWhenLaunchFailsIsUnavailable() {
        val started = mutableListOf<Intent>()
        val result = actions(started, startResult = false).shareFiles(task, listOf(pageOne.absolutePath))

        assertEquals(DownloadFileActionResult.UNAVAILABLE, result)
        assertEquals(1, started.size)
    }

    @Test
    fun openDirectoryLaunchesViewWithDirectoryMimeAndReadGrant() {
        val started = mutableListOf<Intent>()
        val requested = mutableListOf<File>()
        val result = actions(started, requested = requested).openDirectory(task, listOf(pageOne.absolutePath))

        assertEquals(DownloadFileActionResult.OPENED, result)
        assertEquals(dir, requested.single())
        val intent = started.single()
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("vnd.android.document/directory", intent.type)
        assertEquals("content://com.emaki.test/${dir.name}", intent.data?.toString())
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun openDirectoryWithoutHandlerFallsBackToUnavailable() {
        val started = mutableListOf<Intent>()
        val result = actions(started, startResult = false).openDirectory(task, listOf(pageOne.absolutePath))

        assertEquals(DownloadFileActionResult.UNAVAILABLE, result)
        assertEquals(1, started.size)
    }

    @Test
    fun openDirectoryUsesSaveDirWhenNoPageFilesExist() {
        val started = mutableListOf<Intent>()
        val requested = mutableListOf<File>()
        val result = actions(started, requested = requested)
            .openDirectory(task.copy(saveDir = dir.absolutePath), emptyList())

        assertEquals(DownloadFileActionResult.OPENED, result)
        assertEquals(dir, requested.single())
        assertEquals(1, started.size)
    }

    @Test
    fun openDirectoryWithoutAnyLocationIsUnavailable() {
        val started = mutableListOf<Intent>()
        val requested = mutableListOf<File>()
        val result = actions(started, requested = requested)
            .openDirectory(task.copy(saveDir = null), emptyList())

        assertEquals(DownloadFileActionResult.UNAVAILABLE, result)
        assertTrue(started.isEmpty())
        assertTrue(requested.isEmpty())
    }
}
