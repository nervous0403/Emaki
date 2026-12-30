package com.emaki.domain.download

import com.emaki.core.common.result.AppResult
import com.emaki.domain.gallery.ArchiveOption
import com.emaki.domain.gallery.ArchiveOptionKind
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/** In-memory lifecycle of a site archive request, from request submission through local import. */
enum class ArchiveDownloadStatus {
    QUEUED,
    REQUESTING,
    WAITING,
    DOWNLOADING,
    EXTRACTING,
    COMPLETED,
    FAILED,
    CANCELED,
    ;

    val isActive: Boolean
        get() = this == QUEUED || this == REQUESTING || this == WAITING ||
            this == DOWNLOADING || this == EXTRACTING

    val isTerminal: Boolean
        get() = this == COMPLETED || this == FAILED || this == CANCELED
}

data class ArchiveDownloadRequest(
    val gid: Long,
    val token: String,
    val title: String,
    val optionKey: String,
    val optionLabel: String,
    val optionKind: ArchiveOptionKind = ArchiveOptionKind.DIRECT,
    val optionSize: String? = null,
    val optionCost: String? = null,
    val labelId: Long = DownloadLabelRules.DEFAULT_LABEL_ID,
    val labelName: String? = null,
) {
    init {
        require(gid > 0) { "gid must be > 0" }
        require(token.isNotBlank()) { "token must not be blank" }
        require(title.isNotBlank()) { "title must not be blank" }
        require(optionKey.isNotBlank()) { "optionKey must not be blank" }
    }
}

data class ArchiveDownloadTask(
    val id: String,
    val gid: Long,
    val token: String,
    val title: String,
    val optionKey: String,
    val optionLabel: String,
    val optionKind: ArchiveOptionKind = ArchiveOptionKind.DIRECT,
    val optionSize: String? = null,
    val optionCost: String? = null,
    val labelId: Long = DownloadLabelRules.DEFAULT_LABEL_ID,
    val labelName: String? = null,
    val status: ArchiveDownloadStatus = ArchiveDownloadStatus.QUEUED,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long? = null,
    val errorCode: String? = null,
    val importedTaskId: Long? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    val progress: Float?
        get() {
            val total = totalBytes ?: return null
            if (total <= 0L) return null
            return (downloadedBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        }
}

data class ArchiveDownloadStartResult(
    val task: ArchiveDownloadTask,
    val alreadyActive: Boolean = false,
)

/** Domain-level result of an archive request/poll response from the site. */
sealed interface ArchiveRequestOutcome {
    data class Ready(val downloadUrl: String) : ArchiveRequestOutcome

    /** The archive server locator page: keep polling [pollUrl] until the download link appears. */
    data class Preparing(val pollUrl: String) : ArchiveRequestOutcome

    data object Queued : ArchiveRequestOutcome

    data object InsufficientFunds : ArchiveRequestOutcome

    data object LinkExpired : ArchiveRequestOutcome

    /** The account has no H@H client assigned, so H@H archive options are rejected by the site. */
    data object HathUnavailable : ArchiveRequestOutcome
}

/**
 * Site archive transport (request form POST, readiness polling and streamed file download).
 * Production lives in `:data`; it stays behind this contract so the archive workflow can live
 * next to the safe import pipeline in `:download`.
 */
interface ArchiveRemoteClient {
    suspend fun requestArchive(
        gid: Long,
        token: String,
        kind: ArchiveOptionKind,
        optionKey: String,
        optionLabel: String,
    ): AppResult<ArchiveRequestOutcome>

    /**
     * Polls for archive readiness. When [pollUrl] is present (archive server locator URL returned
     * by the site) it is polled directly instead of `archiver.php`.
     */
    suspend fun checkArchive(
        gid: Long,
        token: String,
        pollUrl: String? = null,
    ): AppResult<ArchiveRequestOutcome>

    /**
     * Streams the prepared archive to [target]. [onProgress] receives bytes written and the
     * optional Content-Length total. Returns the number of bytes written on success.
     */
    suspend fun downloadArchive(
        downloadUrl: String,
        target: File,
        onProgress: (Long, Long?) -> Unit = { _, _ -> },
    ): AppResult<Long>
}

/** Free space check used before downloading and extracting archive files. */
fun interface DiskSpaceProbe {
    fun availableBytes(directory: File): Long
}

/**
 * Single control surface for site archive downloads. The archive workflow is independent from the
 * gallery page queue but imports results as COMPLETED tasks into the shared downloads queue and
 * mirrors its state into the same notification channel.
 */
interface ArchiveDownloadController {
    val tasks: StateFlow<List<ArchiveDownloadTask>>

    suspend fun start(request: ArchiveDownloadRequest): AppResult<ArchiveDownloadStartResult>

    suspend fun cancel(taskId: String): AppResult<ArchiveDownloadTask>

    suspend fun retry(taskId: String): AppResult<ArchiveDownloadTask>

    fun dismiss(taskId: String)
}

object ArchiveDownloadRules {
    const val DEFAULT_ARCHIVE_BYTES = 64L * 1024L * 1024L
    const val SPACE_HEADROOM_BYTES = 64L * 1024L * 1024L
    const val MAX_RETRYABLE_POLL_FAILURES = 3

    private val SIZE_PATTERN = Regex(
        "^\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*(B|KiB|MiB|GiB|TiB|KB|MB|GB|TB)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val UNIT_FACTORS = mapOf(
        "b" to 1L,
        "kb" to 1024L,
        "kib" to 1024L,
        "mb" to 1024L * 1024L,
        "mib" to 1024L * 1024L,
        "gb" to 1024L * 1024L * 1024L,
        "gib" to 1024L * 1024L * 1024L,
        "tb" to 1024L * 1024L * 1024L * 1024L,
        "tib" to 1024L * 1024L * 1024L * 1024L,
    )

    /** Parses site size labels such as `145.5 MiB` or `6.79 GiB`; `Free`/`N/A` return null. */
    fun parseSizeBytes(text: String?): Long? {
        val raw = text?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val match = SIZE_PATTERN.find(raw) ?: return null
        val amount = match.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
        val factor = UNIT_FACTORS[match.groupValues[2].lowercase()] ?: return null
        if (amount < 0.0) return null
        return (amount * factor).toLong().coerceAtLeast(0L)
    }

    /**
     * Conservative space budget for requesting/downloading an archive plus extracting it into the
     * import directory: archive bytes + up to twice that for pages (bounded by the import limit)
     * + headroom for DB/journal overhead.
     */
    fun requiredSpaceBytes(optionSize: String?): Long {
        val archiveBytes = parseSizeBytes(optionSize)?.takeIf { it > 0 } ?: DEFAULT_ARCHIVE_BYTES
        return requiredExtractSpaceBytes(archiveBytes)
    }

    fun requiredExtractSpaceBytes(archiveBytes: Long): Long {
        val safe = archiveBytes.coerceAtLeast(0L)
        val extractionBudget = minOf(
            safe.toDouble() * 2.0,
            ArchiveImportRules.MAX_TOTAL_BYTES.toDouble(),
        ).toLong()
        return safe + extractionBudget + SPACE_HEADROOM_BYTES
    }

    /** Treats `Free`/`Free!`/`免费`/zero costs as no-cost; `N/A` or GP/Credits costs need confirm. */
    fun isFreeCost(cost: String?): Boolean {
        val normalized = cost?.trim()?.lowercase().orEmpty()
        if (normalized.isEmpty()) return true
        if (normalized.startsWith("free") || normalized.contains("免费")) return true
        return normalized == "0" || normalized == "0 gp" || normalized == "0 credits" ||
            normalized == "0 credit"
    }

    fun requiresCostConfirmation(option: ArchiveOption): Boolean =
        option.enabled && !isFreeCost(option.cost)

    /** Form fields posted to `archiver.php?gid=..&token=..` for the selected option. */
    fun requestForm(
        kind: ArchiveOptionKind,
        optionKey: String,
        optionLabel: String,
    ): List<Pair<String, String>> = when (kind) {
        ArchiveOptionKind.DIRECT -> listOf(
            "dltype" to optionKey.trim(),
            "dlcheck" to optionLabel.trim().ifEmpty { "Download Archive" },
        )
        ArchiveOptionKind.HATH -> listOf("hathdl_xres" to optionKey.trim())
    }

    fun hasZipSignature(header: ByteArray): Boolean =
        header.size >= 2 && header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()
}
