package com.emaki.feature.downloads

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.emaki.domain.download.DownloadTask
import java.io.File

enum class DownloadFileActionResult {
    OPENED,
    SHARED,
    UNAVAILABLE,
}

/**
 * Platform hand-off for the Expanded detail pane: opening a task's save directory and sharing
 * its downloaded page files. The Android implementation goes through the downloads FileProvider;
 * directory browsing depends on an installed file manager accepting content directory URIs and
 * falls back to a storage-path notice otherwise.
 */
interface DownloadFileActions {
    fun openDirectory(task: DownloadTask, pageFiles: List<String>): DownloadFileActionResult

    fun shareFiles(task: DownloadTask, pageFiles: List<String>): DownloadFileActionResult
}

class AndroidDownloadFileActions(
    private val context: Context,
    authority: String = "${context.packageName}.downloads.fileprovider",
    private val uriFactory: (File) -> Uri? = { file ->
        runCatching { FileProvider.getUriForFile(context, authority, file) }.getOrNull()
    },
    private val startActivity: (Intent) -> Boolean = { intent ->
        runCatching { context.startActivity(intent); true }.getOrDefault(false)
    },
) : DownloadFileActions {
    override fun openDirectory(
        task: DownloadTask,
        pageFiles: List<String>,
    ): DownloadFileActionResult {
        val directory = existingFiles(pageFiles).firstOrNull()?.parentFile
            ?: task.saveDir?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.isDirectory }
            ?: return DownloadFileActionResult.UNAVAILABLE
        val uri = uriFactory(directory) ?: return DownloadFileActionResult.UNAVAILABLE
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, DIRECTORY_MIME)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return if (startActivity(intent)) {
            DownloadFileActionResult.OPENED
        } else {
            DownloadFileActionResult.UNAVAILABLE
        }
    }

    override fun shareFiles(
        task: DownloadTask,
        pageFiles: List<String>,
    ): DownloadFileActionResult {
        val uris = existingFiles(pageFiles).mapNotNull(uriFactory).distinct()
        if (uris.isEmpty()) return DownloadFileActionResult.UNAVAILABLE
        val send = Intent(
            if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE,
        ).apply {
            type = "image/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newUri(context.contentResolver, "downloads", uris.first()).apply {
                uris.drop(1).forEach { uri -> addItem(ClipData.Item(uri)) }
            }
            if (uris.size == 1) {
                putExtra(Intent.EXTRA_STREAM, uris.first())
            } else {
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            }
        }
        val chooser = Intent.createChooser(send, null)
        return if (startActivity(chooser)) {
            DownloadFileActionResult.SHARED
        } else {
            DownloadFileActionResult.UNAVAILABLE
        }
    }

    private fun existingFiles(pageFiles: List<String>): List<File> =
        pageFiles.map(::File).filter { it.isFile }

    private companion object {
        const val DIRECTORY_MIME = "vnd.android.document/directory"
    }
}
