package com.emaki.core.parser

data class HistoryEntryDto(
    val gid: Long,
    val token: String? = null,
    val title: String? = null,
    val titleJpn: String? = null,
    val category: GalleryCategory = GalleryCategory.UNKNOWN,
    val uploader: String? = null,
    val postedAt: String? = null,
    val thumbUrl: String? = null,
    val rating: Double? = null,
    val language: String? = null,
    val readPage: Int = 0,
    val totalPages: Int = 0,
    val lastReadAt: Long = 0L,
)

data class HistorySnapshot(
    val version: Int = HistoryParser.CURRENT_VERSION,
    val exportedAt: Long? = null,
    val entries: List<HistoryEntryDto>,
)
