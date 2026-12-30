package com.emaki.data.download

import com.emaki.domain.download.DownloadFileCleaner
import com.emaki.domain.download.DownloadFileFacts
import com.emaki.domain.download.DownloadFileProbe
import java.io.File

/** Filesystem probe used by startup consistency repair; missing paths are reported absent. */
class LocalDownloadFileProbe : DownloadFileProbe {
    override fun inspect(paths: List<String>): Map<String, DownloadFileFacts> =
        paths.distinct().associateWith { path ->
            val file = File(path)
            if (file.isFile) {
                DownloadFileFacts(exists = true, sizeBytes = file.length())
            } else {
                DownloadFileFacts(exists = false)
            }
        }
}

/** Best-effort cleanup for cancel/delete; missing files and delete failures are ignored. */
class LocalDownloadFileCleaner : DownloadFileCleaner {
    override suspend fun deleteFiles(paths: List<String>) {
        paths.distinct().forEach { path ->
            runCatching { File(path).delete() }
        }
    }
}
