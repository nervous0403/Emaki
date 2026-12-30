package com.emaki.download

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.domain.download.ArchiveImportLimits
import com.emaki.domain.download.ArchiveImportRules
import com.emaki.domain.download.DownloadArchiveImporter
import com.emaki.domain.download.DownloadErrors
import com.emaki.domain.download.DownloadImportRequest
import com.emaki.domain.download.DownloadImportedPage
import com.emaki.domain.download.DownloadLabelRules
import com.emaki.domain.download.DownloadRepository
import com.emaki.domain.download.DownloadTask
import com.emaki.domain.download.DownloadTaskRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

/**
 * Safe zip/cbz importer: reads entries with strict name validation and byte/count limits into a
 * temporary directory, checks image magic bytes, orders pages naturally, then atomically moves the
 * validated files into a final directory under [rootDir] before persisting the COMPLETED task.
 * Any rejection or failure removes the temporary and final directories so no partial files remain.
 */
class ArchiveDownloadImporter(
    private val repository: DownloadRepository,
    private val rootDir: File,
    private val limits: ArchiveImportLimits = ArchiveImportLimits(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : DownloadArchiveImporter {
    override suspend fun importArchive(
        displayName: String,
        openInput: () -> InputStream,
    ): AppResult<DownloadTask> = importArchiveInternal(displayName, openInput, sourceGid = null, labelId = null)

    override suspend fun importArchiveWithOptions(
        displayName: String,
        openInput: () -> InputStream,
        sourceGid: Long?,
        labelId: Long?,
    ): AppResult<DownloadTask> = importArchiveInternal(displayName, openInput, sourceGid, labelId)

    private suspend fun importArchiveInternal(
        displayName: String,
        openInput: () -> InputStream,
        sourceGid: Long?,
        labelId: Long?,
    ): AppResult<DownloadTask> = withContext(ioDispatcher) {
        val fileName = displayName.substringAfterLast('/').substringAfterLast('\\')
        if (!ArchiveImportRules.isSupportedArchiveName(fileName)) {
            return@withContext rejected(DownloadErrors.ARCHIVE_UNSUPPORTED_FORMAT)
        }
        val token = UUID.randomUUID().toString().replace("-", "").take(16)
        val tempDir = File(rootDir, "$TEMP_PREFIX$token")
        val finalDir = File(rootDir, "$FINAL_PREFIX$token")
        var movedToFinal = false
        try {
            if (!tempDir.mkdirs() && !tempDir.isDirectory) {
                return@withContext rejected(DownloadErrors.IMPORT_FAILED)
            }
            val extracted = mutableListOf<ExtractedPage>()
            var totalBytes = 0L
            var entryCount = 0
            var comicInfo: String? = null
            try {
                openInput().use { raw ->
                    val stream = if (raw is BufferedInputStream) raw else BufferedInputStream(raw)
                    stream.mark(4)
                    val signature0 = stream.read()
                    val signature1 = stream.read()
                    if (signature0 != 'P'.code || signature1 != 'K'.code) {
                        throw ArchiveRejected(DownloadErrors.ARCHIVE_CORRUPT)
                    }
                    stream.reset()
                    ZipInputStream(stream).use { zip ->
                        while (true) {
                            val entry = zip.nextEntry ?: break
                            entryCount += 1
                            if (entryCount > limits.maxEntries) {
                                throw ArchiveRejected(DownloadErrors.ARCHIVE_TOO_MANY_ENTRIES)
                            }
                            val entryName = entry.name
                            if (!ArchiveImportRules.isSafeEntryName(entryName)) {
                                throw ArchiveRejected(DownloadErrors.ARCHIVE_PATH_TRAVERSAL)
                            }
                            if (entry.isDirectory) {
                                zip.closeEntry()
                                continue
                            }
                            val remaining = limits.maxTotalBytes - totalBytes
                            if (remaining <= 0L) {
                                throw ArchiveRejected(DownloadErrors.ARCHIVE_TOO_LARGE)
                            }
                            val maxForEntry = minOf(limits.maxEntryBytes, remaining)
                            val bytes = readBounded(zip, maxForEntry)
                            totalBytes += bytes.size
                            if (ArchiveImportRules.isComicInfoEntry(entryName)) {
                                comicInfo = String(bytes, Charsets.UTF_8)
                                zip.closeEntry()
                                continue
                            }
                            if (!ArchiveImportRules.isImageEntryName(entryName)) {
                                zip.closeEntry()
                                continue
                            }
                            val extension = ArchiveImportRules.detectImageExtension(bytes)
                                ?: throw ArchiveRejected(DownloadErrors.ARCHIVE_INVALID_IMAGE)
                            val rawFile = File(tempDir, "raw_${extracted.size + 1}.$extension")
                            rawFile.outputStream().use { it.write(bytes) }
                            extracted += ExtractedPage(
                                entryName = entryName,
                                rawName = rawFile.name,
                                extension = extension,
                                sizeBytes = bytes.size.toLong(),
                            )
                            zip.closeEntry()
                        }
                    }
                }
            } catch (e: ZipException) {
                return@withContext rejected(DownloadErrors.ARCHIVE_CORRUPT)
            } catch (e: IOException) {
                return@withContext rejected(DownloadErrors.ARCHIVE_CORRUPT)
            }
            if (extracted.isEmpty()) {
                return@withContext rejected(DownloadErrors.ARCHIVE_EMPTY)
            }
            val ordered = extracted.sortedWith { a, b ->
                ArchiveImportRules.comparePageNames(a.entryName, b.entryName)
            }
            if (!tempDir.renameTo(finalDir)) {
                tempDir.copyRecursively(finalDir, overwrite = true)
                tempDir.deleteRecursively()
            }
            movedToFinal = true
            val pages = ordered.mapIndexed { index, page ->
                val extension = page.extension
                val baseName = "page_" + (index + 1).toString().padStart(4, '0')
                val target = File(finalDir, "$baseName.$extension")
                val source = File(finalDir, page.rawName)
                if (source != target) {
                    if (target.exists()) target.delete()
                    if (!source.renameTo(target)) {
                        source.copyTo(target, overwrite = true)
                        source.delete()
                    }
                }
                DownloadImportedPage(
                    pageIndex = index,
                    filePath = target.absolutePath,
                    sizeBytes = page.sizeBytes,
                )
            }
            val metadata = ArchiveImportRules.parseComicInfo(comicInfo)
            val titleSource = metadata.title?.takeIf { it.isNotBlank() }
                ?: ArchiveImportRules.titleFromFileName(fileName)
            val title = DownloadTaskRules.normalizeTitle(titleSource)
                .take(DownloadTaskRules.MAX_TITLE_LENGTH)
                .ifEmpty { ArchiveImportRules.DEFAULT_IMPORT_TITLE }
            val request = DownloadImportRequest(
                title = title,
                uploader = metadata.writer?.trim()?.takeIf { it.isNotEmpty() },
                tags = metadata.genres,
                labelId = labelId ?: DownloadLabelRules.DEFAULT_LABEL_ID,
                pageCount = pages.size,
                totalBytes = pages.sumOf { it.sizeBytes },
                pages = pages,
                sourceGid = sourceGid,
            )
            when (val saved = repository.importCompletedTask(request)) {
                is AppResult.Success -> AppResult.Success(saved.value)
                is AppResult.Failure -> {
                    deleteQuietly(finalDir)
                    movedToFinal = false
                    rejected(saved.error)
                }
            }
        } catch (e: ArchiveRejected) {
            if (movedToFinal) deleteQuietly(finalDir)
            rejected(e.code)
        } catch (e: CancellationException) {
            if (movedToFinal) deleteQuietly(finalDir)
            throw e
        } catch (e: IOException) {
            if (movedToFinal) deleteQuietly(finalDir)
            rejected(DownloadErrors.ARCHIVE_CORRUPT)
        } catch (e: SecurityException) {
            if (movedToFinal) deleteQuietly(finalDir)
            rejected(DownloadErrors.ARCHIVE_CORRUPT)
        } finally {
            deleteQuietly(tempDir)
        }
    }

    private fun readBounded(zip: ZipInputStream, maxBytes: Long): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(READ_BUFFER_BYTES)
        var total = 0L
        while (true) {
            val read = zip.read(buffer)
            if (read < 0) break
            if (read == 0) continue
            total += read
            if (total > maxBytes) throw ArchiveRejected(DownloadErrors.ARCHIVE_TOO_LARGE)
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private fun deleteQuietly(dir: File) {
        runCatching { if (dir.exists()) dir.deleteRecursively() }
    }

    private fun rejected(error: AppError): AppResult.Failure = AppResult.Failure(error)

    private fun rejected(code: String): AppResult.Failure = AppResult.Failure(AppError.Storage(detail = code))

    private data class ExtractedPage(
        val entryName: String,
        val rawName: String,
        val extension: String,
        val sizeBytes: Long,
    )

    private class ArchiveRejected(val code: String) : Exception(code)

    private companion object {
        const val TEMP_PREFIX = ".import_"
        const val FINAL_PREFIX = "import_"
        const val READ_BUFFER_BYTES = 16 * 1024
    }
}
