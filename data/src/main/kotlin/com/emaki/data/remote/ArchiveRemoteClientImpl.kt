package com.emaki.data.remote

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.parser.ArchiveRequestState
import com.emaki.core.parser.ArchiveTorrentParser
import com.emaki.core.parser.ParseResult
import com.emaki.domain.download.ArchiveDownloadRules
import com.emaki.domain.download.ArchiveRemoteClient
import com.emaki.domain.download.ArchiveRequestOutcome
import com.emaki.domain.download.DownloadErrors
import com.emaki.domain.gallery.ArchiveOptionKind
import java.io.File
import java.io.FileInputStream

/**
 * Archives transport over the live site stack: posts the archive request form, polls
 * `archiver.php` for readiness and streams the prepared archive file to disk.
 */
class ArchiveRemoteClientImpl(private val source: SiteContentSource) : ArchiveRemoteClient {
    override suspend fun requestArchive(
        gid: Long,
        token: String,
        kind: ArchiveOptionKind,
        optionKey: String,
        optionLabel: String,
    ): AppResult<ArchiveRequestOutcome> {
        val cleanToken = token.trim()
        if (gid <= 0 || cleanToken.isEmpty()) {
            return AppResult.Failure(
                AppError.Parse(pageType = "archive_request", missingFields = listOf("token")),
            )
        }
        val form = ArchiveDownloadRules.requestForm(kind, optionKey, optionLabel)
        val archiveUrl = source.urlBuilder.archive(gid, cleanToken)
        val html = when (val response = source.postFormText(archiveUrl, form)) {
            is AppResult.Failure -> return response
            is AppResult.Success -> response.value
        }
        return parseOutcome(html, baseUrl = archiveUrl)
    }

    override suspend fun checkArchive(
        gid: Long,
        token: String,
        pollUrl: String?,
    ): AppResult<ArchiveRequestOutcome> {
        val cleanToken = token.trim()
        if (gid <= 0 || cleanToken.isEmpty()) {
            return AppResult.Failure(
                AppError.Parse(pageType = "archive_request", missingFields = listOf("token")),
            )
        }
        val url = pollUrl?.trim()?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
            ?: source.urlBuilder.archive(gid, cleanToken)
        val html = when (val response = source.getText(url)) {
            is AppResult.Failure -> return response
            is AppResult.Success -> response.value
        }
        return parseOutcome(html, baseUrl = url)
    }

    override suspend fun downloadArchive(
        downloadUrl: String,
        target: File,
        onProgress: (Long, Long?) -> Unit,
    ): AppResult<Long> {
        val url = downloadUrl.trim()
        if (!url.startsWith("https://") && !url.startsWith("http://")) {
            return AppResult.Failure(
                AppError.Parse(pageType = "archive_download", missingFields = listOf("download_url")),
            )
        }
        val downloaded = when (
            val response = source.downloadToFile(url, target, onProgress = onProgress)
        ) {
            is AppResult.Failure -> return response
            is AppResult.Success -> response.value
        }
        val header = readHeader(target)
        if (ArchiveDownloadRules.hasZipSignature(header)) {
            return AppResult.Success(downloaded.sizeBytes)
        }
        target.delete()
        val text = String(header, Charsets.UTF_8)
        return when (val parsed = ArchiveTorrentParser.parseArchiveRequestState(text)) {
            is ParseResult.Success -> when (val state = parsed.value) {
                ArchiveRequestState.LinkExpired ->
                    AppResult.Failure(AppError.Storage(detail = DownloadErrors.ARCHIVE_LINK_EXPIRED))
                ArchiveRequestState.InsufficientFunds ->
                    AppResult.Failure(AppError.Storage(detail = DownloadErrors.ARCHIVE_INSUFFICIENT_FUNDS))
                ArchiveRequestState.Queued ->
                    AppResult.Failure(AppError.Storage(detail = DownloadErrors.ARCHIVE_NOT_READY))
                is ArchiveRequestState.Preparing ->
                    AppResult.Failure(AppError.Storage(detail = DownloadErrors.ARCHIVE_NOT_READY))
                ArchiveRequestState.HathUnavailable ->
                    AppResult.Failure(AppError.Storage(detail = DownloadErrors.ARCHIVE_HATH_UNAVAILABLE))
                is ArchiveRequestState.Ready ->
                    AppResult.Failure(AppError.Storage(detail = DownloadErrors.ARCHIVE_DOWNLOAD_FAILED))
            }
            is ParseResult.Restricted -> AppResult.Failure(parsed.toAppError())
            ParseResult.Empty, is ParseResult.Failure ->
                AppResult.Failure(AppError.Storage(detail = DownloadErrors.ARCHIVE_CORRUPT))
        }
    }

    private fun parseOutcome(html: String, baseUrl: String?): AppResult<ArchiveRequestOutcome> =
        when (val parsed = ArchiveTorrentParser.parseArchiveRequestState(html)) {
            is ParseResult.Success -> when (val state = parsed.value) {
                is ArchiveRequestState.Ready -> {
                    val link = resolveArchiveUrl(state.downloadUrl, baseUrl)
                    if (link != null) {
                        AppResult.Success(ArchiveRequestOutcome.Ready(link))
                    } else {
                        AppResult.Failure(
                            AppError.Parse(pageType = "archive_request", missingFields = listOf("download_url")),
                        )
                    }
                }
                is ArchiveRequestState.Preparing -> {
                    val link = resolveArchiveUrl(state.pollUrl, baseUrl)
                    if (link != null) {
                        AppResult.Success(ArchiveRequestOutcome.Preparing(link))
                    } else {
                        AppResult.Failure(
                            AppError.Parse(pageType = "archive_request", missingFields = listOf("poll_url")),
                        )
                    }
                }
                ArchiveRequestState.Queued -> AppResult.Success(ArchiveRequestOutcome.Queued)
                ArchiveRequestState.InsufficientFunds ->
                    AppResult.Success(ArchiveRequestOutcome.InsufficientFunds)
                ArchiveRequestState.LinkExpired -> AppResult.Success(ArchiveRequestOutcome.LinkExpired)
                ArchiveRequestState.HathUnavailable ->
                    AppResult.Success(ArchiveRequestOutcome.HathUnavailable)
            }
            ParseResult.Empty ->
                AppResult.Failure(AppError.Parse(pageType = "archive_request", missingFields = listOf("outcome")))
            is ParseResult.Restricted -> AppResult.Failure(parsed.toAppError())
            is ParseResult.Failure -> AppResult.Failure(parsed.toAppError())
        }

    private fun resolveArchiveUrl(raw: String, baseUrl: String?): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) {
            return trimmed
        }
        val base = baseUrl?.takeIf { it.isNotBlank() } ?: return null
        val resolved = runCatching { java.net.URI(base).resolve(trimmed).toString() }.getOrNull() ?: return null
        return resolved.takeIf {
            it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
        }
    }

    private fun readHeader(file: File): ByteArray {
        if (!file.exists()) return ByteArray(0)
        return runCatching {
            FileInputStream(file).use { input ->
                val buffer = ByteArray(HEADER_BYTES)
                val read = input.read(buffer)
                if (read <= 0) ByteArray(0) else buffer.copyOf(read)
            }
        }.getOrDefault(ByteArray(0))
    }

    private companion object {
        const val HEADER_BYTES = 64 * 1024
    }
}
