package com.emaki.core.parser

enum class ArchiveDirectType(val dltype: String) {
    ORIGINAL("org"),
    RESAMPLE("res"),
    ;

    companion object {
        fun fromDltype(value: String?): ArchiveDirectType? = entries.firstOrNull { it.dltype == value?.trim() }
    }
}

data class ArchiveDirectOption(
    val type: ArchiveDirectType,
    val label: String? = null,
    val cost: String? = null,
    val size: String? = null,
    val actionUrl: String? = null,
)

data class ArchiveHathOption(
    val resolutionKey: String? = null,
    val label: String,
    val size: String? = null,
    val cost: String? = null,
    val enabled: Boolean = false,
)

data class ArchivePageDto(
    val title: String? = null,
    val gid: Long? = null,
    val token: String? = null,
    val gp: Long? = null,
    val credits: Long? = null,
    val directOptions: List<ArchiveDirectOption> = emptyList(),
    val hathFormAction: String? = null,
    val hathOptions: List<ArchiveHathOption> = emptyList(),
)

data class TorrentEntry(
    val gtid: Long? = null,
    val title: String,
    val torrentUrl: String,
    val magnetUrl: String? = null,
    val postedAt: String? = null,
    val size: String? = null,
    val seeds: Int? = null,
    val peers: Int? = null,
    val downloads: Int? = null,
    val uploader: String? = null,
    val isOutdated: Boolean = false,
)

data class GalleryTorrentsPage(
    val title: String? = null,
    val torrents: List<TorrentEntry> = emptyList(),
)

/** Parsed outcome of requesting/polling a site archive (`archiver.php` / archive server URL). */
sealed interface ArchiveRequestState {
    data class Ready(val downloadUrl: String) : ArchiveRequestState

    /** The archive server locator page: keep polling [pollUrl] until the download link appears. */
    data class Preparing(val pollUrl: String) : ArchiveRequestState

    data object Queued : ArchiveRequestState

    data object InsufficientFunds : ArchiveRequestState

    data object LinkExpired : ArchiveRequestState

    /** The account has no H@H client assigned, so H@H archive options are rejected by the site. */
    data object HathUnavailable : ArchiveRequestState
}
