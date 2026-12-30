package com.emaki.download

import com.emaki.domain.download.DownloadStorageNaming
import com.emaki.domain.reader.PageImageMime
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class WrittenDownloadPage(
    val path: String,
    val sizeBytes: Long,
)

/** Writes encoded page bytes into app-private storage and reports the persisted file. */
interface DownloadPageStorage {
    suspend fun writePage(
        taskId: Long,
        pageIndex: Int,
        bytes: ByteArray,
        fallbackUrl: String? = null,
    ): WrittenDownloadPage

    suspend fun deleteFile(path: String)
}

class LocalDownloadPageStorage(
    private val rootDir: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : DownloadPageStorage {
    override suspend fun writePage(
        taskId: Long,
        pageIndex: Int,
        bytes: ByteArray,
        fallbackUrl: String?,
    ): WrittenDownloadPage = withContext(ioDispatcher) {
        require(bytes.isNotEmpty()) { "page bytes must not be empty" }
        val legacyDirectory = File(rootDir, "task_$taskId")
        val directory = if (legacyDirectory.isDirectory) {
            legacyDirectory
        } else {
            File(rootDir, DownloadStorageNaming.folderName(taskId))
        }
        if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
            error("download_dir_unavailable")
        }
        val baseName = "page_" + (pageIndex + 1).toString().padStart(4, '0')
        val extension = PageImageMime.extensionFor(PageImageMime.detect(bytes, fallbackUrl))
        val target = File(directory, "$baseName.$extension")
        val temp = File(directory, "$baseName.$extension.tmp")
        FileOutputStream(temp).use { output ->
            output.write(bytes)
            output.flush()
        }
        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        // Remove leftovers from an earlier attempt with a different detected extension.
        directory.listFiles()?.forEach { file ->
            if (file.isFile && file.name.startsWith("$baseName.") &&
                file != target && !file.name.endsWith(".tmp")
            ) {
                file.delete()
            }
        }
        WrittenDownloadPage(path = target.absolutePath, sizeBytes = bytes.size.toLong())
    }

    override suspend fun deleteFile(path: String) {
        withContext(ioDispatcher) {
            runCatching { File(path).delete() }
        }
    }
}
