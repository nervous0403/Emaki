package com.emaki.download

import com.emaki.domain.download.DownloadStorageNaming
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DownloadPageStorageTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val jpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())

    @Test
    fun writesPagesIntoShortUuidFolderByDefault() = runBlocking {
        val root = temp.newFolder("downloads")
        val storage = LocalDownloadPageStorage(root)

        val written = storage.writePage(taskId = 3L, pageIndex = 0, bytes = jpegBytes)

        val directory = File(written.path).parentFile
        assertEquals(DownloadStorageNaming.folderName(3L), directory?.name)
        assertFalse(File(root, "task_3").exists())
        assertTrue(File(written.path).isFile)
    }

    @Test
    fun reusesLegacyTaskFolderWhenItAlreadyExists() = runBlocking {
        val root = temp.newFolder("downloads-legacy")
        val legacy = File(root, "task_3").apply { mkdirs() }
        val storage = LocalDownloadPageStorage(root)

        val written = storage.writePage(taskId = 3L, pageIndex = 0, bytes = jpegBytes)

        assertEquals(legacy.absolutePath, File(written.path).parentFile?.absolutePath)
        assertFalse(File(root, DownloadStorageNaming.folderName(3L)).exists())
    }
}
